package com.example.openobd.data.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.UsbAdapterProfile
import com.example.openobd.domain.transport.UsbElmCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * USB OTG Serial ELM327 / STN1110 / OBDLink / Vgate vLinker transport.
 *
 * Handles runtime USB permission (`PendingIntent.FLAG_MUTABLE` explicit intent for
 * Android 14+/SDK 34–37), chipset initialization, automatic baud-rate probing
 * (`38400 -> 115200 -> 9600 -> 57600 -> 230400 -> 500000`), FTDI status stripping,
 * and immediate cable-detach detection.
 */
class UsbObdTransport(
    private val context: Context,
    private val usbManager: UsbManager?,
    private val usbDevice: UsbDevice,
    private val profile: UsbAdapterProfile,
    override val device: ObdDevice,
    private val preferredBaudRate: Int = UsbElmCatalog.BAUD_AUTO,
    private val onLinkEvent: ((String, String) -> Unit)? = null,
) : ObdTransport {

    companion object {
        private const val ACTION_USB_PERMISSION = "com.example.openobd.USB_PERMISSION"
        private const val PERMISSION_TIMEOUT_MS = 30_000L
        private const val READ_TIMEOUT_MS = 180
        private const val PROBE_WINDOW_MS = 750L
        private const val MAX_CONSECUTIVE_READ_ERRORS = 4
    }

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingData = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val incomingData: Flow<String> = _incomingData.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Any()

    @Volatile private var driver: UsbSerialDriver? = null
    @Volatile private var readJob: Job? = null
    @Volatile var negotiatedBaudRate: Int? = null
        private set

    override suspend fun connect() = withContext(Dispatchers.IO) {
        val manager = usbManager ?: throw IOException("USB host service unavailable on this device")
        _connectionState.value = ConnectionState.CONNECTING

        try {
            if (!manager.hasPermission(usbDevice)) {
                val granted = requestUsbPermission(manager, usbDevice)
                if (!granted) {
                    throw IOException("USB permission denied for ${device.name}")
                }
            }

            val candidates = UsbElmCatalog.resolveBaudProbeOrder(preferredBaudRate)
            val opened = UsbSerialDriver.open(
                usbManager = manager,
                device = usbDevice,
                profile = profile,
                initialBaudRate = candidates.first(),
            )
            driver = opened

            val winningBaud = detectWorkingBaud(opened, candidates)
            negotiatedBaudRate = winningBaud
            onLinkEvent?.invoke("USB", "Opened ${profile.chipName} (${device.name}) @ $winningBaud baud")
            opened.purge()
            _connectionState.value = ConnectionState.CONNECTED
            startReaderLoop()
        } catch (t: Throwable) {
            onLinkEvent?.invoke("USB_ERR", "USB connect failed for ${device.name}: ${t.localizedMessage ?: t.javaClass.simpleName}")
            withContext(kotlinx.coroutines.NonCancellable) { disconnect() }
            if (t is CancellationException) throw t
            _connectionState.value = ConnectionState.ERROR
            throw t
        }
    }

    private suspend fun requestUsbPermission(manager: UsbManager, target: UsbDevice): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != ACTION_USB_PERMISSION) return
                val extraDevice: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                if (extraDevice == null || extraDevice.deviceName == target.deviceName) {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    deferred.complete(granted)
                }
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        return try {
            val permIntent = Intent(ACTION_USB_PERMISSION).apply {
                setPackage(context.packageName)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pi = PendingIntent.getBroadcast(context, target.deviceId, permIntent, flags)
            manager.requestPermission(target, pi)
            withTimeoutOrNull(PERMISSION_TIMEOUT_MS) { deferred.await() } ?: false
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    private suspend fun detectWorkingBaud(serial: UsbSerialDriver, candidates: List<Int>): Int {
        // Explicit fixed baud: set and probe briefly, still failing clearly only if completely dead.
        val probeBuf = ByteArray(256)
        for (baud in candidates) {
            if (serial.currentBaudRate != baud) {
                serial.setBaudRate(baud)
            }
            serial.purge()
            delay(80L)

            // 1. Fast non-destructive wake + identify probe (AT\r then ATI\r)
            val atiReply = probeCommand(serial, "ATI\r", probeBuf, PROBE_WINDOW_MS)
            if (UsbElmCatalog.isElm327VersionReply(atiReply) || UsbElmCatalog.isProbablePromptReply(atiReply)) {
                return baud
            }

            // 2. Some adapters only respond after reset when woken on a new baud rate
            if (candidates.size > 1 && baud in listOf(38400, 115200, 9600)) {
                val atzReply = probeCommand(serial, "ATZ\r", probeBuf, 950L)
                if (UsbElmCatalog.isElm327VersionReply(atzReply) || UsbElmCatalog.isProbablePromptReply(atzReply)) {
                    return baud
                }
            }
        }

        // Fallback: if the user chose a single fixed baud explicitly, allow protocol engine to run ATZ directly.
        if (candidates.size == 1) return candidates.first()

        // No candidate replied with ELM327 prompt/banner — report clear error for VehicleLinkStatusResolver.
        throw IOException(
            "USB ${profile.chipName} opened, but ELM327 gave no response at any baud (${candidates.joinToString("/")})"
        )
    }

    private fun probeCommand(serial: UsbSerialDriver, cmd: String, buf: ByteArray, windowMs: Long): String {
        runCatching { serial.write(cmd.toByteArray(Charsets.US_ASCII), 600) }.getOrElse { return "" }
        val acc = StringBuilder()
        val deadline = System.currentTimeMillis() + windowMs
        while (System.currentTimeMillis() < deadline) {
            val remaining = (deadline - System.currentTimeMillis()).coerceIn(20L, 180L).toInt()
            val n = serial.read(buf, remaining)
            if (n < 0) return ""
            if (n > 0) {
                acc.append(String(buf, 0, n, Charsets.US_ASCII))
                if (acc.indexOf('>') >= 0) break
            }
        }
        return acc.toString()
    }

    override suspend fun sendCommand(rawCommand: String) = withContext(Dispatchers.IO) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return@withContext
        val bytes = (trimmed + "\r").toByteArray(Charsets.US_ASCII)
        val active = driver ?: throw IOException("USB serial adapter not connected")
        active.write(bytes)
        Unit
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        readJob?.cancel()
        readJob = null
        // Close driver immediately without waiting on any in-flight bulkTransfer writeLock.
        val d = driver
        driver = null
        runCatching { d?.close() }
        negotiatedBaudRate = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private fun startReaderLoop() {
        readJob?.cancel()
        readJob = scope.launch {
            val buffer = ByteArray(512)
            var consecutiveErrors = 0
            try {
                while (isActive) {
                    val active = driver ?: break
                    val count = active.read(buffer, READ_TIMEOUT_MS)
                    when {
                        count > 0 -> {
                            consecutiveErrors = 0
                            _incomingData.tryEmit(String(buffer, 0, count, Charsets.US_ASCII))
                        }
                        count == 0 -> {
                            // Yield briefly on idle timeout/FTDI status packets to avoid burning CPU in tight ioctl loop.
                            delay(15L)
                        }
                        else -> {
                            consecutiveErrors += 1
                            if (consecutiveErrors >= MAX_CONSECUTIVE_READ_ERRORS ||
                                usbManager?.deviceList?.containsKey(usbDevice.deviceName) == false
                            ) {
                                break
                            }
                            delay(25L)
                        }
                    }
                }
            } catch (ioe: IOException) {
                onLinkEvent?.invoke("USB_DROP", "USB read ended for ${device.name}: ${ioe.localizedMessage ?: "IO error"}")
            } finally {
                if (_connectionState.value == ConnectionState.CONNECTED) {
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
        }
    }
}
