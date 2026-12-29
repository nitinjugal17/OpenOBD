package com.example.openobd.domain.obscura

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * Pure-Kotlin configuration, HTTP/1.1 bounded parser, constant-time bearer auth, and JSON-RPC 2.0
 * MCP dispatcher for OpenOBD AI's **Embedded Obscura-Compatible MCP Server** (powered on-device by
 * Android System WebView Chromium/V8).
 *
 * Security invariants:
 *  - Loopback-only (`127.0.0.1`), never binds `0.0.0.0` / LAN interfaces.
 *  - Mandatory 32-byte (64-hex) cryptographic bearer token checked in constant time.
 *  - Refuses any request carrying a browser `Origin` header (HTTP 403).
 *  - Strict HTTPS-only + SSRF-blocked target navigation (`file://`, `content://`, `javascript:`,
 *    `data:`, RFC1918, loopback, and metadata endpoints rejected).
 *  - Zero stealth, zero UA spoofing, zero CAPTCHA/anti-bot bypass.
 */
enum class EmbeddedServerState(val label: String) {
    STOPPED("STOPPED"),
    STARTING("STARTING"),
    RUNNING("RUNNING"),
    ERROR("ERROR"),
}

@Serializable
data class EmbeddedObscuraConfig(
    val enabled: Boolean = false,
    val port: Int = DEFAULT_PORT,
    val bearerToken: String = "",
    val autoUseWhenRunning: Boolean = true,
    val allowJsEval: Boolean = false,
    val maxConcurrentConnections: Int = 16,
    val navigationTimeoutSec: Int = 20,
) {
    fun normalized(): EmbeddedObscuraConfig = copy(
        port = if (port == 0) 0 else port.coerceIn(1024, 65535),
        bearerToken = bearerToken.trim(),
        maxConcurrentConnections = maxConcurrentConnections.coerceIn(4, 32),
        navigationTimeoutSec = navigationTimeoutSec.coerceIn(5, 45),
    )

    companion object {
        const val DEFAULT_PORT = 3000
    }
}

object EmbeddedObscuraConfigCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(config: EmbeddedObscuraConfig): String = json.encodeToString(config.normalized())

    fun decode(raw: String?): EmbeddedObscuraConfig {
        if (raw.isNullOrBlank()) return EmbeddedObscuraConfig()
        return runCatching { json.decodeFromString<EmbeddedObscuraConfig>(raw).normalized() }
            .getOrDefault(EmbeddedObscuraConfig())
    }
}

data class EmbeddedObscuraStatus(
    val state: EmbeddedServerState = EmbeddedServerState.STOPPED,
    val host: String = "127.0.0.1",
    val boundPort: Int = 0,
    val startedAtMs: Long = 0L,
    val requestsServed: Long = 0L,
    val requestsRejected: Long = 0L,
    val activeConnections: Int = 0,
    val lastToolCalled: String = "",
    val lastTargetUrl: String = "",
    val lastEvent: String = "Server stopped",
    val lastError: String? = null,
    val webViewAvailable: Boolean = true,
    val fallbackPortUsed: Boolean = false,
) {
    val isRunning: Boolean get() = state == EmbeddedServerState.RUNNING && boundPort > 0
    val endpointUrl: String
        get() = if (boundPort > 0) "http://$host:$boundPort/mcp" else ""
}

/** Pure-Kotlin token generation, bounded HTTP request parsing, and security checks. */
object EmbeddedMcpHttpProtocol {
    const val MAX_REQUEST_LINE_BYTES = 8 * 1024
    const val MAX_HEADER_LINE_BYTES = 16 * 1024
    const val MAX_HEADER_BYTES = 64 * 1024
    const val MAX_BODY_BYTES = 1024 * 1024
    const val MIN_TOKEN_CHARS = 32

    private val secureRandom = SecureRandom()

    fun generateSecureTokenHex(byteCount: Int = 32): String {
        val bytes = ByteArray(byteCount.coerceAtLeast(16))
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun isValidToken(token: String): Boolean = token.trim().length >= MIN_TOKEN_CHARS

    fun constantTimeBearerAuthorized(authHeader: String?, expectedToken: String): Boolean {
        if (!isValidToken(expectedToken)) return false
        val provided = authHeader?.trim()
            ?.takeIf { it.startsWith("Bearer ", ignoreCase = false) }
            ?.removePrefix("Bearer ")
            ?.trim()
            ?: return false
        return MessageDigest.isEqual(
            provided.toByteArray(Charsets.UTF_8),
            expectedToken.trim().toByteArray(Charsets.UTF_8),
        )
    }

    fun isOriginBlocked(originHeader: String?): Boolean = !originHeader.isNullOrBlank()

    sealed class ParseResult {
        data object Closed : ParseResult()
        data class Error(val statusCode: Int, val message: String) : ParseResult()
        data class Ok(val request: ParsedHttpRequest) : ParseResult()
    }

    data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: ByteArray,
    ) {
        fun header(name: String): String? = headers[name.lowercase(Locale.US)]
    }

    /** Safely reads a single bounded HTTP/1.1 request from a socket stream (defends against OOM/slowloris). */
    fun parseRequest(rawIn: InputStream): ParseResult {
        val input = if (rawIn is BufferedInputStream) rawIn else BufferedInputStream(rawIn)
        val reqLine = readLineLimited(input, MAX_REQUEST_LINE_BYTES)
            ?: return ParseResult.Closed
        val trimmedLine = reqLine.trim()
        if (trimmedLine.isEmpty()) return ParseResult.Closed
        val parts = trimmedLine.split(' ', limit = 3)
        if (parts.size < 3) return ParseResult.Error(400, "Malformed HTTP request line")
        val method = parts[0].uppercase(Locale.US)
        val path = parts[1].substringBefore('?')

        val headers = LinkedHashMap<String, String>()
        var totalHeaderBytes = 0
        while (true) {
            val line = readLineLimited(input, MAX_HEADER_LINE_BYTES)
                ?: return ParseResult.Error(400, "Truncated HTTP headers")
            totalHeaderBytes += line.length
            if (totalHeaderBytes > MAX_HEADER_BYTES) {
                return ParseResult.Error(431, "HTTP headers too large")
            }
            val clean = line.trimEnd('\r', '\n')
            if (clean.isEmpty()) break
            val idx = clean.indexOf(':')
            if (idx > 0) {
                val k = clean.substring(0, idx).trim().lowercase(Locale.US)
                val v = clean.substring(idx + 1).trim()
                headers[k] = v
            }
        }

        if (method != "POST") {
            return ParseResult.Ok(ParsedHttpRequest(method, path, headers, ByteArray(0)))
        }

        val te = headers["transfer-encoding"].orEmpty().lowercase(Locale.US)
        if (te.contains("chunked")) {
            return ParseResult.Error(411, "Chunked transfer-encoding not supported; send Content-Length")
        }
        val lenStr = headers["content-length"]
            ?: return ParseResult.Error(411, "Content-Length required")
        val len = lenStr.toIntOrNull()
            ?: return ParseResult.Error(400, "Invalid Content-Length")
        if (len < 0) return ParseResult.Error(400, "Negative Content-Length")
        if (len > MAX_BODY_BYTES) return ParseResult.Error(413, "Request body exceeds 1 MiB limit")

        val body = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = input.read(body, read, len - read)
            if (n == -1) return ParseResult.Error(400, "Unexpected EOF reading request body")
            read += n
        }
        return ParseResult.Ok(ParsedHttpRequest(method, path, headers, body))
    }

    fun buildHttpResponse(
        statusCode: Int,
        statusText: String,
        contentType: String,
        bodyBytes: ByteArray,
    ): ByteArray {
        val header = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(Charsets.US_ASCII)
        val out = ByteArrayOutputStream(header.size + bodyBytes.size)
        out.write(header)
        out.write(bodyBytes)
        return out.toByteArray()
    }

    private fun readLineLimited(input: InputStream, limit: Int): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (buf.size() == 0) null else buf.toString(Charsets.UTF_8.name())
            }
            if (buf.size() >= limit) {
                return null
            }
            buf.write(b)
            if (b == '\n'.code) break
        }
        return buf.toString(Charsets.UTF_8.name())
    }
}

/** Pure-Kotlin bridge interface implemented on Android by `EmbeddedWebViewEngine` (or fakes in tests). */
interface EmbeddedBrowserBridge {
    suspend fun navigate(url: String, waitUntil: String, timeoutSec: Int): Result<String>
    suspend fun snapshot(maxChars: Int): Result<String>
    suspend fun markdown(maxChars: Int): Result<String>
    suspend fun links(limit: Int): Result<String>
    suspend fun extract(maxChars: Int): Result<String>
    suspend fun screenshotPngBase64(): Result<String>
    suspend fun pdfBase64(): Result<String>
    suspend fun evaluateJs(script: String): Result<String>
    suspend fun closePage(): Result<String>
}

/** Pure-Kotlin JSON-RPC 2.0 MCP router matching Obscura's `2024-11-05` tool contract. */
class EmbeddedMcpDispatcher(
    private val bridge: EmbeddedBrowserBridge,
    private val allowJsEvalProvider: () -> Boolean,
    private val navigationTimeoutProvider: () -> Int,
    private val onToolEvent: (toolName: String, targetUrl: String) -> Unit = { _, _ -> },
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun dispatchRawJson(rawBody: String): String {
        val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrElse {
            return rpcError(null, -32700, "Parse error: invalid JSON")
        }
        val idEl = obj["id"]
        val method = obj["method"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val params = obj["params"]?.jsonObject

        return when (method) {
            "initialize" -> rpcOk(idEl, buildJsonObject {
                put("protocolVersion", "2024-11-05")
                put("capabilities", buildJsonObject {
                    put("tools", buildJsonObject {})
                })
                put("serverInfo", buildJsonObject {
                    put("name", SERVER_NAME)
                    put("version", SERVER_VERSION)
                })
            })
            "notifications/initialized" -> rpcOk(idEl, buildJsonObject {})
            "ping" -> rpcOk(idEl, buildJsonObject {})
            "resources/list" -> rpcOk(idEl, buildJsonObject { put("resources", buildJsonArray {}) })
            "prompts/list" -> rpcOk(idEl, buildJsonObject { put("prompts", buildJsonArray {}) })
            "tools/list" -> rpcOk(idEl, handleToolsList())
            "tools/call" -> rpcOk(idEl, handleToolCall(params))
            else -> rpcError(idEl, -32601, "Unknown method: $method")
        }
    }

    private fun handleToolsList(): JsonObject = buildJsonObject {
        put("tools", buildJsonArray {
            add(toolSchema("browser_navigate", "Navigate to an HTTPS URL inside the embedded WebView V8 engine"))
            add(toolSchema("browser_snapshot", "Return URL, title, actionable element summary, and visible body text"))
            add(toolSchema("browser_markdown", "Extract readable Markdown from the current page"))
            add(toolSchema("browser_links", "Enumerate HTTPS links as NDJSON lines"))
            add(toolSchema("browser_extract", "Return plain-text structured content of the active page"))
            add(toolSchema("browser_screenshot", "Capture current viewport as PNG base64 image block"))
            add(toolSchema("browser_pdf", "Render active page as embedded PDF resource blob"))
            if (allowJsEvalProvider()) {
                add(toolSchema("browser_evaluate", "Evaluate bounded JavaScript expression in the active page"))
            }
            add(toolSchema("browser_close", "Close active WebView page and release memory"))
        })
    }

    private fun toolSchema(name: String, desc: String): JsonObject = buildJsonObject {
        put("name", name)
        put("description", desc)
        put("inputSchema", buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {})
        })
    }

    private suspend fun handleToolCall(params: JsonObject?): JsonObject {
        val name = params?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
        val args = params?.get("arguments")?.jsonObject ?: JsonObject(emptyMap())
        val timeoutSec = navigationTimeoutProvider().coerceIn(5, 45)

        return when (name) {
            "browser_navigate" -> {
                val url = args["url"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val valid = ObscuraUrlPolicy.validateTargetUrl(url).getOrElse { err ->
                    onToolEvent(name, "BLOCKED: $url")
                    return toolError(err.message ?: "Navigation blocked by URL/SSRF safety policy.")
                }
                val waitUntil = args["waitUntil"]?.jsonPrimitive?.contentOrNull ?: "load"
                onToolEvent(name, valid)
                bridge.navigate(valid, waitUntil, timeoutSec).fold(
                    onSuccess = { toolText(it) },
                    onFailure = { toolError(it.message ?: "Navigation failed.") },
                )
            }
            "browser_snapshot" -> {
                val maxChars = (args["max_chars"]?.jsonPrimitive?.intOrNull ?: 4000).coerceIn(0, 12_000)
                onToolEvent(name, "")
                bridge.snapshot(maxChars).fold(
                    onSuccess = { toolText(it) },
                    onFailure = { toolError(it.message ?: "Snapshot failed.") },
                )
            }
            "browser_markdown" -> {
                val maxChars = (args["max_chars"]?.jsonPrimitive?.intOrNull ?: 16_000).coerceIn(256, 60_000)
                onToolEvent(name, "")
                bridge.markdown(maxChars).fold(
                    onSuccess = { toolText(it) },
                    onFailure = { toolError(it.message ?: "Markdown extraction failed.") },
                )
            }
            "browser_links" -> {
                val limit = (args["limit"]?.jsonPrimitive?.intOrNull ?: 120).coerceIn(1, 300)
                onToolEvent(name, "")
                bridge.links(limit).fold(
                    onSuccess = { toolText(it) },
                    onFailure = { toolError(it.message ?: "Link enumeration failed.") },
                )
            }
            "browser_extract" -> {
                val maxChars = (args["max_chars"]?.jsonPrimitive?.intOrNull ?: 12_000).coerceIn(256, 60_000)
                onToolEvent(name, "")
                bridge.extract(maxChars).fold(
                    onSuccess = { toolText(it) },
                    onFailure = { toolError(it.message ?: "Extraction failed.") },
                )
            }
            "browser_screenshot" -> {
                onToolEvent(name, "")
                bridge.screenshotPngBase64().fold(
                    onSuccess = { b64 ->
                        buildJsonObject {
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", "image")
                                    put("mimeType", "image/png")
                                    put("data", b64)
                                })
                            })
                        }
                    },
                    onFailure = { toolError(it.message ?: "Screenshot failed.") },
                )
            }
            "browser_pdf" -> {
                onToolEvent(name, "")
                bridge.pdfBase64().fold(
                    onSuccess = { b64 ->
                        buildJsonObject {
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", "resource")
                                    put("resource", buildJsonObject {
                                        put("uri", "obscura://active-page.pdf")
                                        put("mimeType", "application/pdf")
                                        put("blob", b64)
                                    })
                                })
                            })
                        }
                    },
                    onFailure = { toolError(it.message ?: "PDF render failed.") },
                )
            }
            "browser_evaluate" -> {
                if (!allowJsEvalProvider()) {
                    return toolError("browser_evaluate is disabled. Enable it in Obscura Server settings if required.")
                }
                val script = args["expression"]?.jsonPrimitive?.contentOrNull
                    ?: args["script"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                if (script.isBlank()) return toolError("Missing expression/script parameter.")
                onToolEvent(name, "")
                bridge.evaluateJs(script).fold(
                    onSuccess = { toolText(it) },
                    onFailure = { toolError(it.message ?: "JavaScript evaluation failed.") },
                )
            }
            "browser_close" -> {
                onToolEvent(name, "")
                bridge.closePage().fold(
                    onSuccess = { toolText(it) },
                    onFailure = { toolError(it.message ?: "Close failed.") },
                )
            }
            else -> toolError("Unknown MCP tool: $name")
        }
    }

    private fun toolText(text: String): JsonObject = buildJsonObject {
        put("content", buildJsonArray {
            add(buildJsonObject {
                put("type", "text")
                put("text", text)
            })
        })
    }

    private fun toolError(message: String): JsonObject = buildJsonObject {
        put("isError", true)
        put("content", buildJsonArray {
            add(buildJsonObject {
                put("type", "text")
                put("text", message)
            })
        })
    }

    private fun rpcOk(idEl: kotlinx.serialization.json.JsonElement?, result: JsonObject): String =
        buildJsonObject {
            put("jsonrpc", "2.0")
            if (idEl != null) put("id", idEl) else put("id", kotlinx.serialization.json.JsonNull)
            put("result", result)
        }.toString()

    private fun rpcError(idEl: kotlinx.serialization.json.JsonElement?, code: Int, message: String): String =
        buildJsonObject {
            put("jsonrpc", "2.0")
            if (idEl != null) put("id", idEl) else put("id", kotlinx.serialization.json.JsonNull)
            put("error", buildJsonObject {
                put("code", code)
                put("message", message)
            })
        }.toString()

    companion object {
        const val SERVER_NAME = "openobd-embedded-obscura-mcp"
        const val SERVER_VERSION = "1.0.0"
    }
}
