package com.example.openobd.data.obscura

import android.content.Context
import com.example.openobd.domain.obscura.EmbeddedMcpDispatcher
import com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol
import com.example.openobd.domain.obscura.EmbeddedObscuraConfig
import com.example.openobd.domain.obscura.EmbeddedObscuraStatus
import com.example.openobd.domain.obscura.EmbeddedServerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import java.net.BindException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Application-scoped, loopback-only (`127.0.0.1`) **Embedded Obscura-Compatible MCP Server**
 * running right inside OpenOBD AI (toggleable ON/OFF at runtime with zero external PC/Docker needed).
 *
 * Security & reliability features:
 *  - Binds exclusively to `127.0.0.1` (never public Wi-Fi/LAN).
 *  - Mandatory 32-byte cryptographic Bearer token checked in constant time (`MessageDigest.isEqual`).
 *  - Rejects browser `Origin` headers (HTTP 403) and oversized/slowloris requests.
 *  - Smart port fallback (`port`, `port+1`, `port+2`, ephemeral `0`) if default port is busy.
 *  - Full clean teardown on `stop()` (closes socket, cancels workers, destroys offscreen WebView).
 */
class EmbeddedObscuraMcpServer private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val webViewEngine = EmbeddedWebViewEngine(appContext)
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycleMutex = Mutex()

    @Volatile
    private var activeConfig: EmbeddedObscuraConfig = EmbeddedObscuraConfig()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptJob: Job? = null

    private val activeConns = AtomicInteger(0)
    private val reqServed = AtomicLong(0L)
    private val reqRejected = AtomicLong(0L)

    private val _status = MutableStateFlow(EmbeddedObscuraStatus())
    val status: StateFlow<EmbeddedObscuraStatus> = _status.asStateFlow()

    private val dispatcher = EmbeddedMcpDispatcher(
        bridge = webViewEngine,
        allowJsEvalProvider = { activeConfig.allowJsEval },
        navigationTimeoutProvider = { activeConfig.navigationTimeoutSec },
        onToolEvent = { tool, target ->
            _status.update {
                it.copy(
                    lastToolCalled = tool,
                    lastTargetUrl = target.ifBlank { it.lastTargetUrl },
                    lastEvent = if (target.isNotBlank()) "$tool → $target" else "Called $tool",
                )
            }
        },
    )

    suspend fun start(config: EmbeddedObscuraConfig): EmbeddedObscuraStatus = lifecycleMutex.withLock {
        val norm = config.normalized()
        if (!EmbeddedMcpHttpProtocol.isValidToken(norm.bearerToken)) {
            val err = "Embedded server requires a Bearer token of at least 32 characters."
            _status.value = EmbeddedObscuraStatus(
                state = EmbeddedServerState.ERROR,
                lastEvent = "Refused to start (missing token)",
                lastError = err,
                webViewAvailable = webViewEngine.webViewAvailable,
            )
            return@withLock _status.value
        }

        stopLocked()
        activeConfig = norm
        _status.update {
            it.copy(
                state = EmbeddedServerState.STARTING,
                lastEvent = "Binding 127.0.0.1:${if (norm.port == 0) "auto" else norm.port}…",
                lastError = null,
            )
        }

        val (socket, usedFallback) = bindLoopbackWithFallback(norm.port)
        if (socket == null) {
            _status.value = EmbeddedObscuraStatus(
                state = EmbeddedServerState.ERROR,
                lastEvent = "Port bind failed",
                lastError = "Unable to bind any loopback port on 127.0.0.1.",
                webViewAvailable = webViewEngine.webViewAvailable,
            )
            return@withLock _status.value
        }

        serverSocket = socket
        reqServed.set(0L)
        reqRejected.set(0L)
        val boundPort = socket.localPort
        val startedAt = System.currentTimeMillis()
        val connSlots = Semaphore(norm.maxConcurrentConnections)

        _status.value = EmbeddedObscuraStatus(
            state = EmbeddedServerState.RUNNING,
            host = "127.0.0.1",
            boundPort = boundPort,
            startedAtMs = startedAt,
            requestsServed = 0L,
            requestsRejected = 0L,
            activeConnections = 0,
            lastEvent = if (usedFallback) "Running on fallback port $boundPort" else "Running on 127.0.0.1:$boundPort/mcp",
            lastError = null,
            webViewAvailable = webViewEngine.webViewAvailable,
            fallbackPortUsed = usedFallback,
        )

        acceptJob = serverScope.launch {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: CancellationException) {
                    break
                } catch (t: Throwable) {
                    _status.update { it.copy(lastError = t.message) }
                    continue
                }
                if (!connSlots.tryAcquire()) {
                    reqRejected.incrementAndGet()
                    runCatching {
                        client.getOutputStream().write(
                            EmbeddedMcpHttpProtocol.buildHttpResponse(
                                503, "Service Unavailable", "application/json",
                                """{"error":"server busy"}""".toByteArray(Charsets.UTF_8),
                            )
                        )
                    }
                    runCatching { client.close() }
                    updateMetrics()
                    continue
                }
                serverScope.launch {
                    val current = activeConns.incrementAndGet()
                    _status.update { it.copy(activeConnections = current) }
                    try {
                        handleClient(client)
                    } finally {
                        val rem = activeConns.decrementAndGet().coerceAtLeast(0)
                        _status.update { it.copy(activeConnections = rem) }
                        connSlots.release()
                        runCatching { client.close() }
                    }
                }
            }
        }
        _status.value
    }

    suspend fun stop(): EmbeddedObscuraStatus = lifecycleMutex.withLock {
        stopLocked()
        _status.value
    }

    fun updateRuntimeFlags(config: EmbeddedObscuraConfig) {
        val norm = config.normalized()
        activeConfig = activeConfig.copy(
            bearerToken = norm.bearerToken,
            allowJsEval = norm.allowJsEval,
            navigationTimeoutSec = norm.navigationTimeoutSec,
            autoUseWhenRunning = norm.autoUseWhenRunning,
        )
    }

    private suspend fun stopLocked() {
        val oldJob = acceptJob
        acceptJob = null
        val oldSocket = serverSocket
        serverSocket = null
        runCatching { oldSocket?.close() }
        oldJob?.cancel()
        runCatching { webViewEngine.closePage() }
        activeConns.set(0)
        _status.update {
            EmbeddedObscuraStatus(
                state = EmbeddedServerState.STOPPED,
                lastEvent = "Server stopped",
                webViewAvailable = webViewEngine.webViewAvailable,
            )
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.soTimeout = 30_000
        val out = socket.getOutputStream()
        when (val parsed = EmbeddedMcpHttpProtocol.parseRequest(socket.getInputStream())) {
            is EmbeddedMcpHttpProtocol.ParseResult.Closed -> return
            is EmbeddedMcpHttpProtocol.ParseResult.Error -> {
                reqRejected.incrementAndGet()
                updateMetrics()
                writeJson(out, parsed.statusCode, "Bad Request", """{"error":"${parsed.message.replace("\"", "'")}"}""")
            }
            is EmbeddedMcpHttpProtocol.ParseResult.Ok -> {
                val req = parsed.request
                if (req.method == "GET" && req.path == "/health") {
                    writeJson(out, 200, "OK", """{"status":"ok","engine":"openobd-embedded-obscura-mcp"}""")
                    return
                }
                if (req.path != "/mcp") {
                    reqRejected.incrementAndGet()
                    updateMetrics()
                    writeJson(out, 404, "Not Found", """{"error":"not found"}""")
                    return
                }
                if (EmbeddedMcpHttpProtocol.isOriginBlocked(req.header("origin"))) {
                    reqRejected.incrementAndGet()
                    updateMetrics()
                    writeJson(out, 403, "Forbidden", """{"error":"origin not allowed"}""")
                    return
                }
                if (req.method == "OPTIONS") {
                    val resp = "HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n"
                    runCatching { out.write(resp.toByteArray(Charsets.US_ASCII)); out.flush() }
                    return
                }
                if (!EmbeddedMcpHttpProtocol.constantTimeBearerAuthorized(req.header("authorization"), activeConfig.bearerToken)) {
                    reqRejected.incrementAndGet()
                    updateMetrics()
                    writeJson(out, 401, "Unauthorized", """{"error":"authentication required"}""")
                    return
                }
                if (req.method != "POST") {
                    reqRejected.incrementAndGet()
                    updateMetrics()
                    writeJson(out, 405, "Method Not Allowed", """{"error":"use POST /mcp"}""")
                    return
                }
                val contentType = req.header("content-type").orEmpty().lowercase()
                if (!contentType.startsWith("application/json")) {
                    reqRejected.incrementAndGet()
                    updateMetrics()
                    writeJson(out, 415, "Unsupported Media Type", """{"error":"application/json required"}""")
                    return
                }
                val responseJson = dispatcher.dispatchRawJson(req.body.toString(Charsets.UTF_8))
                reqServed.incrementAndGet()
                updateMetrics()
                writeJson(out, 200, "OK", responseJson)
            }
        }
    }

    private fun writeJson(out: java.io.OutputStream, code: Int, statusText: String, json: String) {
        val bytes = EmbeddedMcpHttpProtocol.buildHttpResponse(
            code, statusText, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8)
        )
        runCatching {
            out.write(bytes)
            out.flush()
        }
    }

    private fun updateMetrics() {
        _status.update {
            it.copy(
                requestsServed = reqServed.get(),
                requestsRejected = reqRejected.get(),
            )
        }
    }

    private fun bindLoopbackWithFallback(requestedPort: Int): Pair<ServerSocket?, Boolean> {
        val loopback = InetAddress.getByName("127.0.0.1")
        val candidates = if (requestedPort == 0) {
            listOf(0)
        } else {
            listOf(requestedPort, requestedPort + 1, requestedPort + 2, 0)
                .filter { it == 0 || it in 1024..65535 }
        }
        candidates.forEachIndexed { idx, candidate ->
            try {
                val s = ServerSocket().apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress(loopback, candidate), 16)
                }
                return s to (idx > 0 && requestedPort != 0)
            } catch (_: BindException) {
                // try next port candidate
            } catch (_: Throwable) {
                // try next port candidate
            }
        }
        return null to false
    }

    companion object {
        @Volatile
        private var INSTANCE: EmbeddedObscuraMcpServer? = null

        fun getInstance(context: Context): EmbeddedObscuraMcpServer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: EmbeddedObscuraMcpServer(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
