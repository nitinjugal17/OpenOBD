package com.example.openobd.data.transport

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.openobd.domain.transport.HciLeAdvReport
import com.example.openobd.domain.transport.UsbBluetoothAdapterCatalog
import com.example.openobd.domain.transport.UsbBluetoothAdapterProfile
import com.example.openobd.domain.transport.UsbBluetoothHciCodec
import com.example.openobd.domain.transport.UsbBtAdapterState
import com.example.openobd.domain.transport.UsbBtDriverMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Zero-dependency user-space Android UsbManager Bluetooth HCI client.
 *
 * Detects TP-Link UB400/UB500, Mercusys, Realtek, CSR8510, Broadcom, Barrot, Actions,
 * Intel, MediaTek & generic E0:01:01 dongles over OTG. Sends real HCI Reset / Version /
 * BD_ADDR probes and runs live LE Advertising scans on ROM-ready adapters (e.g. UB400/CSR8510).
 * For firmware-patch dongles (e.g. TP-Link UB500 Realtek RTL8761BU on unrooted Android),
 * reports exact chipset & firmware requirement transparently without crashing or claiming root.
 */
class UsbBluetoothHciClient(private val context: Context) {

    companion object {
        private const val ACTION_USB_BT_PERMISSION = "com.example.openobd.USB_BT_PERMISSION"
        private const val REQ_TYPE_HCI_CMD = 0x20 // USB_TYPE_CLASS | USB_RECIP_DEVICE | USB_DIR_OUT
        private const val CTRL_TIMEOUT_MS = 1_500
        private const val EVENT_READ_TIMEOUT_MS = 220
    }

    private val usbManager: UsbManager? = context.getSystemService(UsbManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(UsbBtAdapterState())
    val state: StateFlow<UsbBtAdapterState> = _state.asStateFlow()

    private val _advReports = MutableSharedFlow<HciLeAdvReport>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val advReports: SharedFlow<HciLeAdvReport> = _advReports.asSharedFlow()

    @Volatile private var connection: UsbDeviceConnection? = null
    @Volatile private var claimedInterface: UsbInterface? = null
    @Volatile private var eventEndpoint: UsbEndpoint? = null
    @Volatile private var scanJob: Job? = null
    @Volatile private var probeJob: Job? = null

    fun detectAttachedAdapter(): Pair<UsbDevice, UsbBluetoothAdapterProfile>? {
        val mgr = usbManager ?: run {
            _state.value = UsbBtAdapterState(statusMessage = "USB Host service unavailable on this Android device.")
            return null
        }
        val list = runCatching { mgr.deviceList }.getOrDefault(emptyMap())
        for (dev in list.values) {
            val ifTriples = (0 until dev.interfaceCount).map { idx ->
                val intf = dev.getInterface(idx)
                Triple(intf.interfaceClass, intf.interfaceSubclass, intf.interfaceProtocol)
            }
            val profile = UsbBluetoothAdapterCatalog.identify(
                vendorId = dev.vendorId,
                productId = dev.productId,
                deviceClass = dev.deviceClass,
                deviceSubclass = dev.deviceSubclass,
                deviceProtocol = dev.deviceProtocol,
                interfaceTriples = ifTriples,
                productName = runCatching { dev.productName }.getOrNull(),
            )
            if (profile != null) {
                val cur = _state.value
                _state.value = cur.copy(
                    detected = true,
                    deviceName = profile.displayName,
                    vidPidHex = profile.vidPidHex,
                    chipset = profile.chipset,
                    btVersion = profile.btVersion,
                    driverMode = profile.driverMode,
                    requiredFirmwareFile = profile.requiredFirmwareFile,
                    statusMessage = when (profile.driverMode) {
                        UsbBtDriverMode.ROM_READY_USER_SPACE_HCI ->
                            "Detected ${profile.displayName} (${profile.vidPidHex}) — ROM ready! Tap Probe & Scan LE."
                        UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED ->
                            "Detected ${profile.displayName} (${profile.vidPidHex}) — requires ${profile.requiredFirmwareFile ?: "vendor fw"} on cold boot. Built-in Android BLE captures TPMS directly with zero driver."
                        UsbBtDriverMode.GENERIC_HCI_PROBE ->
                            "Detected ${profile.displayName} (${profile.vidPidHex}) — tap Probe to test HCI Reset & LE scan."
                    },
                )
                return dev to profile
            }
        }
        _state.value = UsbBtAdapterState(
            detected = false,
            statusMessage = "No USB OTG Bluetooth adapter detected. Plug in TP-Link UB400/UB500 (data OTG) or use built-in Android BLE (no driver needed).",
        )
        return null
    }

    fun probeAndStartLeScan(enableLeScan: Boolean = true) {
        probeJob?.cancel()
        probeJob = scope.launch {
            val found = detectAttachedAdapter() ?: return@launch
            val (usbDev, profile) = found
            val mgr = usbManager ?: return@launch

            if (!mgr.hasPermission(usbDev)) {
                val granted = requestPermission(mgr, usbDev)
                if (!granted) {
                    _state.value = _state.value.copy(
                        statusMessage = "USB permission denied for ${profile.displayName}. Tap Probe again and choose Allow.",
                    )
                    return@launch
                }
            }

            closeActive()
            try {
                val conn = mgr.openDevice(usbDev)
                    ?: throw IllegalStateException("Could not open ${profile.displayName} via UsbManager")
                if (usbDev.interfaceCount == 0) {
                    conn.close()
                    throw IllegalStateException("No USB interfaces exposed on ${profile.displayName}")
                }
                val intf = (0 until usbDev.interfaceCount)
                    .map { usbDev.getInterface(it) }
                    .firstOrNull { it.interfaceClass == 0xE0 && it.interfaceSubclass == 0x01 && it.interfaceProtocol == 0x01 }
                    ?: usbDev.getInterface(0)
                if (!conn.claimInterface(intf, true)) {
                    conn.close()
                    throw IllegalStateException("HCI interface busy on ${profile.displayName}")
                }
                var evEp: UsbEndpoint? = null
                for (i in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(i)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_INT && ep.direction == UsbConstants.USB_DIR_IN) {
                        evEp = ep
                        break
                    }
                }
                if (evEp == null) {
                    conn.releaseInterface(intf)
                    conn.close()
                    throw IllegalStateException("No HCI Interrupt-IN endpoint on ${profile.displayName}")
                }
                connection = conn
                claimedInterface = intf
                eventEndpoint = evEp

                // 1. HCI Reset
                val resetAck = sendHciAndWait(conn, evEp, UsbBluetoothHciCodec.resetCommand(), UsbBluetoothHciCodec.OPCODE_HCI_RESET)
                val resetOk = resetAck != null && resetAck.status == 0

                // 2. Read Local Version Information
                val verAck = sendHciAndWait(conn, evEp, UsbBluetoothHciCodec.readLocalVersionCommand(), UsbBluetoothHciCodec.OPCODE_READ_LOCAL_VERSION)
                val verInfo = verAck?.takeIf { it.status == 0 }?.let { UsbBluetoothHciCodec.parseLocalVersion(it.returnParams) }

                // 3. Read BD_ADDR
                val bdAck = sendHciAndWait(conn, evEp, UsbBluetoothHciCodec.readBdAddrCommand(), UsbBluetoothHciCodec.OPCODE_READ_BD_ADDR)
                val bdAddr = bdAck?.takeIf { it.status == 0 }?.let { UsbBluetoothHciCodec.parseBdAddr(it.returnParams) } ?: "—"

                _state.value = _state.value.copy(
                    hciProbeOk = resetOk,
                    hciVersionLabel = verInfo?.hciVersionLabel ?: if (resetOk) "HCI OK" else "No reply",
                    manufacturerName = verInfo?.manufacturerName ?: "—",
                    bdAddress = bdAddr,
                    statusMessage = when {
                        !resetOk -> "HCI Reset got no response from ${profile.displayName}. Check OTG power or use built-in Android BLE."
                        profile.driverMode == UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED && !enableLeScan ->
                            "HCI OK (${verInfo?.hciVersionLabel ?: "?"} · ${verInfo?.manufacturerName ?: "?"}). Needs ${profile.requiredFirmwareFile ?: "firmware"} for full LE stack; use built-in Android BLE or Linux btusb."
                        else -> "HCI OK (${verInfo?.hciVersionLabel ?: "?"} · $bdAddr) — probing LE advertising scan…"
                    },
                )

                if (enableLeScan && resetOk) {
                    sendHciAndWait(conn, evEp, UsbBluetoothHciCodec.setEventMaskCommand(), UsbBluetoothHciCodec.OPCODE_SET_EVENT_MASK)
                    sendHciAndWait(conn, evEp, UsbBluetoothHciCodec.leSetEventMaskCommand(), UsbBluetoothHciCodec.OPCODE_LE_SET_EVENT_MASK)
                    val pAck = sendHciAndWait(conn, evEp, UsbBluetoothHciCodec.leSetScanParametersCommand(), UsbBluetoothHciCodec.OPCODE_LE_SET_SCAN_PARAMS)
                    val eAck = sendHciAndWait(conn, evEp, UsbBluetoothHciCodec.leSetScanEnableCommand(true), UsbBluetoothHciCodec.OPCODE_LE_SET_SCAN_ENABLE)
                    if (pAck?.status == 0 && eAck?.status == 0) {
                        _state.value = _state.value.copy(
                            isScanningLe = true,
                            advReportsCount = 0,
                            statusMessage = "USB BT LE scan LIVE on ${profile.displayName} ($bdAddr) — streaming raw advertisements!",
                        )
                        startEventLoop(conn, evEp)
                    } else {
                        _state.value = _state.value.copy(
                            isScanningLe = false,
                            statusMessage = "LE scan rejected (status=${pAck?.status ?: eAck?.status ?: "timeout"}). ${profile.requiredFirmwareFile?.let { "Cold-boot dongle needs $it. " }.orEmpty()}Use built-in Android BLE for TPMS capture.",
                        )
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                closeActive()
                _state.value = _state.value.copy(
                    isScanningLe = false,
                    statusMessage = "USB BT error: ${t.localizedMessage ?: "failed to open HCI interface"}",
                )
            }
        }
    }

    fun stopLeScan() {
        probeJob?.cancel()
        probeJob = null
        scanJob?.cancel()
        scanJob = null
        val conn = connection
        if (conn != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val cmd = UsbBluetoothHciCodec.leSetScanEnableCommand(false)
                    conn.controlTransfer(REQ_TYPE_HCI_CMD, 0, 0, 0, cmd, cmd.size, 500)
                }
            }
        }
        _state.value = _state.value.copy(isScanningLe = false)
    }

    private fun startEventLoop(conn: UsbDeviceConnection, evEp: UsbEndpoint) {
        scanJob?.cancel()
        scanJob = scope.launch {
            val buf = ByteArray(260)
            var count = 0
            while (isActive) {
                val n = conn.bulkTransfer(evEp, buf, buf.size, EVENT_READ_TIMEOUT_MS)
                if (n < 0) {
                    _state.value = _state.value.copy(isScanningLe = false, statusMessage = "USB BT dongle disconnected.")
                    break
                }
                if (n >= 4) {
                    val eventBytes = buf.copyOf(n)
                    val reports = UsbBluetoothHciCodec.parseLeAdvertisingReports(eventBytes)
                    for (r in reports) {
                        count += 1
                        _advReports.tryEmit(r)
                    }
                    if (reports.isNotEmpty()) {
                        _state.value = _state.value.copy(advReportsCount = count)
                    }
                }
                delay(10L)
            }
        }
    }

    private fun sendHciAndWait(
        conn: UsbDeviceConnection,
        evEp: UsbEndpoint,
        cmd: ByteArray,
        expectedOpcode: Int,
    ) = run {
        val sent = conn.controlTransfer(REQ_TYPE_HCI_CMD, 0, 0, 0, cmd, cmd.size, CTRL_TIMEOUT_MS)
        if (sent < 0) return@run null
        val buf = ByteArray(260)
        val deadline = System.currentTimeMillis() + 1_200L
        while (System.currentTimeMillis() < deadline) {
            val n = conn.bulkTransfer(evEp, buf, buf.size, 180)
            if (n >= 6) {
                val cc = UsbBluetoothHciCodec.parseCommandComplete(buf.copyOf(n))
                if (cc != null && cc.opcode == expectedOpcode) return@run cc
            }
        }
        null
    }

    private suspend fun requestPermission(manager: UsbManager, target: UsbDevice): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != ACTION_USB_BT_PERMISSION) return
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
        ContextCompat.registerReceiver(context, receiver, IntentFilter(ACTION_USB_BT_PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED)
        return try {
            val intent = Intent(ACTION_USB_BT_PERMISSION).apply { setPackage(context.packageName) }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pi = PendingIntent.getBroadcast(context, target.deviceId + 9000, intent, flags)
            manager.requestPermission(target, pi)
            withTimeoutOrNull(30_000L) { deferred.await() } ?: false
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    private fun closeActive() {
        stopLeScan()
        claimedInterface?.let { intf -> runCatching { connection?.releaseInterface(intf) } }
        runCatching { connection?.close() }
        claimedInterface = null
        eventEndpoint = null
        connection = null
    }

    fun release() {
        closeActive()
        scope.cancel()
    }
}
