package com.example.openobd.data.transport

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
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Wi-Fi ELM327 TCP socket transport (default 192.168.0.10:35000).
 */
class WifiObdTransport(
    override val device: ObdDevice,
    private val host: String = DEFAULT_HOST,
    private val port: Int = DEFAULT_PORT,
    private val connectTimeoutMs: Int = 5_000,
) : ObdTransport {

    companion object {
        const val DEFAULT_HOST = "192.168.0.10"
        const val DEFAULT_PORT = 35000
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
    @Volatile private var readJob: Job? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var inputStream: InputStream? = null
    @Volatile private var outputStream: OutputStream? = null

    override suspend fun connect() = withContext(Dispatchers.IO) {
        if (host.isBlank()) throw IOException("Wi-Fi OBD host IP is empty")
        if (port !in 1..65535) throw IOException("Wi-Fi OBD port must be between 1 and 65535")
        _connectionState.value = ConnectionState.CONNECTING
        val tcp = Socket()
        try {
            tcp.tcpNoDelay = true
            tcp.keepAlive = true
            tcp.connect(InetSocketAddress(host.trim(), port), connectTimeoutMs)
            socket = tcp
            inputStream = tcp.getInputStream()
            outputStream = tcp.getOutputStream()
            _connectionState.value = ConnectionState.CONNECTED
            startReaderLoop()
        } catch (t: Throwable) {
            runCatching { tcp.close() }
            withContext(kotlinx.coroutines.NonCancellable) { disconnect() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            _connectionState.value = ConnectionState.ERROR
            throw t
        }
    }

    override suspend fun sendCommand(rawCommand: String) = withContext(Dispatchers.IO) {
        val bytes = (rawCommand.trim() + "\r").toByteArray(Charsets.US_ASCII)
        synchronized(writeLock) {
            val out = outputStream ?: throw IOException("Wi-Fi OBD socket not connected")
            out.write(bytes)
            out.flush()
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        readJob?.cancel()
        readJob = null
        val oldIn: InputStream?
        val oldOut: OutputStream?
        val oldSocket: Socket?
        synchronized(writeLock) {
            oldIn = inputStream
            oldOut = outputStream
            oldSocket = socket
            inputStream = null
            outputStream = null
            socket = null
        }
        runCatching { oldIn?.close() }
        runCatching { oldOut?.close() }
        runCatching { oldSocket?.close() }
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
                // Closed remotely or disconnected
            } finally {
                if (_connectionState.value == ConnectionState.CONNECTED) {
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
        }
    }
}
