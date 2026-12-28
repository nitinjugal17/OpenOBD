package com.example.openobd.data.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Hardened Bluetooth Classic RFCOMM SPP transport (UUID 00001101-0000-1000-8000-00805F9B34FB).
 * Tries secure RFCOMM -> insecure RFCOMM -> reflection channel-1 fallback for broad
 * compatibility with Konnwei KW90x/SK201 and ELM327 Classic BT adapters.
 */
class SppObdTransport(
    private val bluetoothAdapter: BluetoothAdapter?,
    override val device: ObdDevice,
    private val onLinkEvent: ((String, String) -> Unit)? = null,
) : ObdTransport {

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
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
    private val socketLock = Any()
    @Volatile private var readJob: Job? = null
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var pendingSocket: BluetoothSocket? = null
    @Volatile private var inputStream: InputStream? = null
    @Volatile private var outputStream: OutputStream? = null

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        val adapter = bluetoothAdapter ?: throw IOException("Bluetooth adapter unavailable")
        val enabled = try {
            adapter.isEnabled
        } catch (se: SecurityException) {
            _connectionState.value = ConnectionState.ERROR
            throw IOException("Bluetooth Connect permission required. Grant Nearby Devices permission.", se)
        }
        if (!enabled) {
            _connectionState.value = ConnectionState.ERROR
            throw IOException("Bluetooth is turned off. Enable Bluetooth and try again.")
        }
        _connectionState.value = ConnectionState.CONNECTING

        try {
            runCatching { adapter.cancelDiscovery() }
            kotlinx.coroutines.delay(200L) // Let BT controller settle after inquiry cancel before RFCOMM
            val remote = try {
                adapter.getRemoteDevice(device.address)
            } catch (se: SecurityException) {
                throw IOException("Bluetooth Connect permission required", se)
            }
            val rfcomm = openResilientRfcommSocket(remote)
            synchronized(socketLock) {
                if (!isActive) {
                    runCatching { rfcomm.close() }
                    throw kotlinx.coroutines.CancellationException("SPP connect cancelled")
                }
                socket = rfcomm
                inputStream = rfcomm.inputStream
                outputStream = rfcomm.outputStream
            }
            _connectionState.value = ConnectionState.CONNECTED
            startReaderLoop()
        } catch (t: Throwable) {
            withContext(kotlinx.coroutines.NonCancellable) { disconnect() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            _connectionState.value = ConnectionState.ERROR
            throw t
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun openResilientRfcommSocket(remote: BluetoothDevice): BluetoothSocket =
        withContext(Dispatchers.IO) {
            val isBonded = runCatching { remote.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
            val secureFactory: () -> BluetoothSocket = { remote.createRfcommSocketToServiceRecord(SPP_UUID) }
            val insecureFactory: () -> BluetoothSocket = { remote.createInsecureRfcommSocketToServiceRecord(SPP_UUID) }
            val reflectionFactory: () -> BluetoothSocket = {
                val method = remote.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                method.invoke(remote, 1) as BluetoothSocket
            }
            val attempts = if (isBonded) {
                listOf("secure" to secureFactory, "insecure" to insecureFactory, "ch1" to reflectionFactory)
            } else {
                listOf("insecure" to insecureFactory, "secure" to secureFactory, "ch1" to reflectionFactory)
            }
            var lastError: Throwable? = null
            for ((idx, pair) in attempts.withIndex()) {
                val (label, factory) = pair
                if (!isActive) throw kotlinx.coroutines.CancellationException("SPP connect cancelled")
                val candidate = runCatching(factory).getOrElse {
                    lastError = it
                    onLinkEvent?.invoke("SPP_ERR", "RFCOMM $label create failed: ${it.localizedMessage ?: it.javaClass.simpleName}")
                    continue
                }
                synchronized(socketLock) { pendingSocket = candidate }
                onLinkEvent?.invoke("SPP", "RFCOMM $label connect → ${device.name} (${device.address})")
                // Guard blocking BluetoothSocket.connect() so sleeping/out-of-range adapters cannot hang forever
                val timedOut = java.util.concurrent.atomic.AtomicBoolean(false)
                val watchdog = scope.launch {
                    kotlinx.coroutines.delay(5_000L)
                    if (timedOut.compareAndSet(false, true)) {
                        runCatching { candidate.close() }
                    }
                }
                try {
                    candidate.connect()
                    watchdog.cancel()
                    synchronized(socketLock) { if (pendingSocket === candidate) pendingSocket = null }
                    if (timedOut.get()) {
                        runCatching { candidate.close() }
                        throw IOException("Classic BT ($label) timed out after 5s for ${device.name}")
                    }
                    if (!isActive) {
                        runCatching { candidate.close() }
                        throw kotlinx.coroutines.CancellationException("SPP connect cancelled")
                    }
                    onLinkEvent?.invoke("SPP", "RFCOMM $label connected OK to ${device.name}")
                    return@withContext candidate
                } catch (t: Throwable) {
                    watchdog.cancel()
                    synchronized(socketLock) { if (pendingSocket === candidate) pendingSocket = null }
                    runCatching { candidate.close() }
                    if (t is kotlinx.coroutines.CancellationException && t !is kotlinx.coroutines.TimeoutCancellationException) throw t
                    lastError = if (timedOut.get()) {
                        IOException("Classic BT ($label) timed out after 5s for ${device.name}", t)
                    } else {
                        t
                    }
                    onLinkEvent?.invoke("SPP_ERR", "RFCOMM $label failed: ${lastError.localizedMessage ?: lastError.javaClass.simpleName}")
                    if (t is SecurityException) {
                        throw IOException("Bluetooth Connect permission required", t)
                    }
                    if (idx < attempts.lastIndex) {
                        kotlinx.coroutines.delay(220L)
                    }
                }
            }
            throw lastError ?: IOException("Classic BT RFCOMM connect failed for ${device.name}")
        }

    private val txMutex = kotlinx.coroutines.sync.Mutex()

    override suspend fun sendCommand(rawCommand: String) = withContext(Dispatchers.IO) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return@withContext
        val bytes = (trimmed + "\r").toByteArray(Charsets.US_ASCII)
        txMutex.lock()
        try {
            val out = outputStream ?: throw IOException("SPP stream not connected")
            out.write(bytes)
            out.flush()
        } finally {
            txMutex.unlock()
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        readJob?.cancel()
        readJob = null
        // Close socket (including any in-flight connect socket) immediately without waiting on txMutex.
        val oldPending: BluetoothSocket?
        val oldSocket: BluetoothSocket?
        val oldIn: InputStream?
        val oldOut: OutputStream?
        synchronized(socketLock) {
            oldPending = pendingSocket
            oldSocket = socket
            oldIn = inputStream
            oldOut = outputStream
            pendingSocket = null
            socket = null
            inputStream = null
            outputStream = null
        }
        runCatching { oldPending?.close() }
        runCatching { oldSocket?.close() }
        runCatching { oldIn?.close() }
        runCatching { oldOut?.close() }
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private fun startReaderLoop() {
        readJob?.cancel()
        readJob = scope.launch {
            val buffer = ByteArray(512)
            val stream = inputStream ?: return@launch
            try {
                while (isActive) {
                    val count = stream.read(buffer)
                    if (count <= 0) break
                    _incomingData.tryEmit(String(buffer, 0, count, Charsets.US_ASCII))
                }
            } catch (_: IOException) {
                // Socket closed or dropped
            } finally {
                if (_connectionState.value == ConnectionState.CONNECTED) {
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
        }
    }
}
