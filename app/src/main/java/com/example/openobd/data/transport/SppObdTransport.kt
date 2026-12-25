package com.example.openobd.data.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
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
 * Bluetooth Classic RFCOMM SPP transport (UUID 00001101-0000-1000-8000-00805F9B34FB).
 */
class SppObdTransport(
    private val bluetoothAdapter: BluetoothAdapter?,
    override val device: ObdDevice,
) : ObdTransport {

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingData = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val incomingData: Flow<String> = _incomingData.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Any()
    @Volatile private var readJob: Job? = null
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var inputStream: InputStream? = null
    @Volatile private var outputStream: OutputStream? = null

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        val adapter = bluetoothAdapter ?: throw IOException("Bluetooth adapter unavailable")
        _connectionState.value = ConnectionState.CONNECTING

        try {
            runCatching { adapter.cancelDiscovery() }
            val remote = adapter.getRemoteDevice(device.address)
            val rfcomm = remote.createRfcommSocketToServiceRecord(SPP_UUID)
            rfcomm.connect()
            socket = rfcomm
            inputStream = rfcomm.inputStream
            outputStream = rfcomm.outputStream
            _connectionState.value = ConnectionState.CONNECTED
            startReaderLoop()
        } catch (t: Throwable) {
            disconnect()
            _connectionState.value = ConnectionState.ERROR
            throw t
        }
    }

    override suspend fun sendCommand(rawCommand: String) = withContext(Dispatchers.IO) {
        val bytes = (rawCommand.trim() + "\r").toByteArray(Charsets.US_ASCII)
        synchronized(writeLock) {
            val out = outputStream ?: throw IOException("SPP stream not connected")
            out.write(bytes)
            out.flush()
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        readJob?.cancel()
        readJob = null
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        inputStream = null
        outputStream = null
        socket = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private fun startReaderLoop() {
        readJob?.cancel()
        readJob = scope.launch {
            val buffer = ByteArray(256)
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
