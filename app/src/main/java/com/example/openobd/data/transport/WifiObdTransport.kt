package com.example.openobd.data.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
    private val context: Context? = null,
    private val onLinkEvent: ((String, String) -> Unit)? = null,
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
    private val socketLock = Any()
    private val txMutex = kotlinx.coroutines.sync.Mutex()
    @Volatile private var readJob: Job? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var inputStream: InputStream? = null
    @Volatile private var outputStream: OutputStream? = null

    override suspend fun connect() = withContext(Dispatchers.IO) {
        if (host.isBlank()) throw IOException("Wi-Fi OBD host IP is empty")
        if (port !in 1..65535) throw IOException("Wi-Fi OBD port must be between 1 and 65535")
        _connectionState.value = ConnectionState.CONNECTING
        val tcp = Socket()
        synchronized(socketLock) { socket = tcp }
        try {
            // Bind to active Wi-Fi network so no-internet ELM327 Wi-Fi APs are not routed over cellular.
            bindToWifiNetworkIfAvailable(tcp)
            tcp.tcpNoDelay = true
            tcp.keepAlive = true
            tcp.soTimeout = 5_000
            onLinkEvent?.invoke("WIFI", "TCP connect → ${host.trim()}:$port")
            tcp.connect(InetSocketAddress(host.trim(), port), connectTimeoutMs)
            synchronized(socketLock) {
                inputStream = tcp.getInputStream()
                outputStream = tcp.getOutputStream()
            }
            onLinkEvent?.invoke("WIFI", "TCP connected OK to ${host.trim()}:$port")
            _connectionState.value = ConnectionState.CONNECTED
            startReaderLoop()
        } catch (t: Throwable) {
            onLinkEvent?.invoke("WIFI_ERR", "TCP connect failed (${host.trim()}:$port): ${t.localizedMessage ?: t.javaClass.simpleName}")
            runCatching { tcp.close() }
            withContext(kotlinx.coroutines.NonCancellable) { disconnect() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            _connectionState.value = ConnectionState.ERROR
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun bindToWifiNetworkIfAvailable(tcp: Socket) {
        val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            val wifiNet = cm.allNetworks.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            wifiNet?.bindSocket(tcp)
        }
    }

    override suspend fun sendCommand(rawCommand: String) = withContext(Dispatchers.IO) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return@withContext
        val bytes = (trimmed + "\r").toByteArray(Charsets.US_ASCII)
        txMutex.lock()
        try {
            val out = outputStream ?: throw IOException("Wi-Fi OBD socket not connected")
            out.write(bytes)
            out.flush()
        } finally {
            txMutex.unlock()
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        readJob?.cancel()
        readJob = null
        // Close socket FIRST without waiting on txMutex so blocked I/O unblocks immediately.
        val oldSocket: Socket?
        val oldIn: InputStream?
        val oldOut: OutputStream?
        synchronized(socketLock) {
            oldSocket = socket
            oldIn = inputStream
            oldOut = outputStream
            socket = null
            inputStream = null
            outputStream = null
        }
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
                    val count = try {
                        stream.read(buffer)
                    } catch (_: java.net.SocketTimeoutException) {
                        // Idle SO_TIMEOUT wake-up keeps the reader cooperative with cancellation
                        // without tearing down an idle Wi-Fi OBD-II link every 5 seconds.
                        continue
                    }
                    if (count <= 0) break
                    _incomingData.tryEmit(String(buffer, 0, count, Charsets.US_ASCII))
                }
            } catch (ioe: IOException) {
                onLinkEvent?.invoke("WIFI_DROP", "TCP read ended (${host.trim()}:$port): ${ioe.localizedMessage ?: "IO error"}")
            } finally {
                if (_connectionState.value == ConnectionState.CONNECTED) {
                    _connectionState.value = ConnectionState.DISCONNECTED
                }
            }
        }
    }
}
