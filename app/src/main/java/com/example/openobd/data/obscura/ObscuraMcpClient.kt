package com.example.openobd.data.obscura

import android.util.Base64
import com.example.openobd.domain.obscura.ObscuraConfig
import com.example.openobd.domain.obscura.ObscuraJsonRpc
import com.example.openobd.domain.obscura.ObscuraSearchHit
import com.example.openobd.domain.obscura.ObscuraServerStatus
import com.example.openobd.domain.obscura.ObscuraUrlPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * OkHttp Streamable HTTP JSON-RPC 2.0 client for a user-hosted **Obscura** MCP server
 * (`https://github.com/h4ckf0r0day/obscura`, `POST /mcp`, `Authorization: Bearer <OBSCURA_MCP_TOKEN>`).
 *
 * Security notes:
 *  - Sends zero `Origin` header (native non-browser client).
 *  - Enforces HTTPS for all remote hosts; permits cleartext HTTP solely for loopback (`adb reverse`).
 *  - Never logs bearer tokens or raw cookies.
 */
class ObscuraMcpClient(
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val nextId = AtomicInteger(1)

    suspend fun probeServer(config: ObscuraConfig): ObscuraServerStatus = withContext(Dispatchers.IO) {
        val checkedAt = System.currentTimeMillis()
        val url = ObscuraUrlPolicy.validateServerUrl(config.serverUrl).getOrElse { err ->
            return@withContext ObscuraServerStatus(
                connected = false,
                serverUrl = config.serverUrl,
                lastCheckedMs = checkedAt,
                error = err.message,
            )
        }
        val t0 = System.currentTimeMillis()
        val initBody = postRpc(url, config, ObscuraJsonRpc.buildInitializeBody(nextId.getAndIncrement()))
            .getOrElse { err ->
                return@withContext ObscuraServerStatus(
                    connected = false,
                    serverUrl = url,
                    latencyMs = System.currentTimeMillis() - t0,
                    lastCheckedMs = checkedAt,
                    error = err.message,
                )
            }
        val (name, version, protocol) = ObscuraJsonRpc.parseInitializeInfo(initBody)
            ?: return@withContext ObscuraServerStatus(
                connected = false,
                serverUrl = url,
                latencyMs = System.currentTimeMillis() - t0,
                lastCheckedMs = checkedAt,
                error = "Invalid MCP initialize response (is Obscura running at $url?).",
            )
        val toolsRaw = postRpc(url, config, ObscuraJsonRpc.buildToolsListBody(nextId.getAndIncrement()))
            .getOrDefault("")
        val tools = if (toolsRaw.isNotBlank()) ObscuraJsonRpc.parseToolNames(toolsRaw) else emptyList()
        ObscuraServerStatus(
            connected = true,
            serverUrl = url,
            serverName = name.ifBlank { "obscura-mcp" },
            serverVersion = version,
            protocolVersion = protocol,
            tools = tools,
            latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L),
            lastCheckedMs = checkedAt,
        )
    }

    suspend fun navigate(
        config: ObscuraConfig,
        targetUrl: String,
        waitUntil: String = "load",
    ): Result<String> = callTextTool(
        config = config,
        toolName = "browser_navigate",
        arguments = buildJsonObject {
            put("url", targetUrl)
            put("waitUntil", waitUntil)
        },
    )

    suspend fun snapshot(config: ObscuraConfig, maxChars: Int = 4000): Result<String> = callTextTool(
        config = config,
        toolName = "browser_snapshot",
        arguments = buildJsonObject { put("max_chars", maxChars.coerceIn(0, 12_000)) },
    )

    suspend fun markdown(config: ObscuraConfig, maxChars: Int = 12_000): Result<String> = callTextTool(
        config = config,
        toolName = "browser_markdown",
        arguments = buildJsonObject { put("max_chars", maxChars.coerceIn(256, 60_000)) },
    )

    suspend fun links(
        config: ObscuraConfig,
        limit: Int = 120,
        internalOnly: Boolean = false,
    ): Result<List<Pair<String, String>>> = callTextTool(
        config = config,
        toolName = "browser_links",
        arguments = buildJsonObject {
            put("limit", limit.coerceIn(1, 300))
            put("internal_only", internalOnly)
        },
    ).map { ObscuraJsonRpc.parseLinksOutput(it) }

    suspend fun screenshotPng(config: ObscuraConfig): Result<ByteArray> = withContext(Dispatchers.IO) {
        val url = ObscuraUrlPolicy.validateServerUrl(config.serverUrl).getOrElse { return@withContext Result.failure(it) }
        val payload = ObscuraJsonRpc.buildToolCallBody(
            id = nextId.getAndIncrement(),
            toolName = "browser_screenshot",
            arguments = buildJsonObject {
                put("width", 1280)
                put("height", 800)
            },
        )
        val raw = postRpc(url, config, payload).getOrElse { return@withContext Result.failure(it) }
        val b64 = ObscuraJsonRpc.parseToolImageBase64(raw).getOrElse { return@withContext Result.failure(it) }
        runCatching { Base64.decode(b64, Base64.DEFAULT) }
    }

    suspend fun pdfBytes(config: ObscuraConfig): Result<ByteArray> = withContext(Dispatchers.IO) {
        val url = ObscuraUrlPolicy.validateServerUrl(config.serverUrl).getOrElse { return@withContext Result.failure(it) }
        val payload = ObscuraJsonRpc.buildToolCallBody(
            id = nextId.getAndIncrement(),
            toolName = "browser_pdf",
            arguments = buildJsonObject {
                put("print_background", true)
            },
        )
        val raw = postRpc(url, config, payload).getOrElse { return@withContext Result.failure(it) }
        val b64 = ObscuraJsonRpc.parseToolPdfBase64(raw).getOrElse { return@withContext Result.failure(it) }
        runCatching { Base64.decode(b64, Base64.DEFAULT) }
    }

    suspend fun webSearch(
        config: ObscuraConfig,
        query: String,
        limit: Int = 8,
    ): Result<List<ObscuraSearchHit>> = callTextTool(
        config = config,
        toolName = "web_search",
        arguments = buildJsonObject {
            put("query", query.trim())
            put("limit", limit.coerceIn(1, 20))
        },
    ).map { ObscuraJsonRpc.parseWebSearchNdjson(it) }

    suspend fun closePage(config: ObscuraConfig): Result<String> = callTextTool(
        config = config,
        toolName = "browser_close",
        arguments = buildJsonObject {},
    )

    private suspend fun callTextTool(
        config: ObscuraConfig,
        toolName: String,
        arguments: JsonObject,
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = ObscuraUrlPolicy.validateServerUrl(config.serverUrl).getOrElse { return@withContext Result.failure(it) }
        val payload = ObscuraJsonRpc.buildToolCallBody(
            id = nextId.getAndIncrement(),
            toolName = toolName,
            arguments = arguments,
        )
        val raw = postRpc(url, config, payload).getOrElse { return@withContext Result.failure(it) }
        ObscuraJsonRpc.parseToolTextResult(raw)
    }

    private fun postRpc(
        url: String,
        config: ObscuraConfig,
        jsonBody: String,
    ): Result<String> {
        return try {
            val client = httpClient.newBuilder()
                .callTimeout(config.timeoutSeconds.coerceIn(10, 60).toLong(), TimeUnit.SECONDS)
                .readTimeout(config.timeoutSeconds.coerceIn(10, 60).toLong(), TimeUnit.SECONDS)
                .build()
            val reqBuilder = Request.Builder()
                .url(url)
                .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "application/json, text/event-stream")
                .header("Content-Type", "application/json")
                .header("User-Agent", USER_AGENT)
            if (config.bearerToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${config.bearerToken}")
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    return Result.failure(IllegalStateException("Obscura MCP authentication required (HTTP 401). Set Bearer token."))
                }
                if (resp.code == 403) {
                    return Result.failure(IllegalStateException("Obscura MCP refused request (HTTP 403 origin policy)."))
                }
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("Obscura MCP HTTP ${resp.code} from $url"))
                }
                val stream = resp.body?.byteStream()
                    ?: return Result.failure(IllegalStateException("Empty MCP response body."))
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = stream.read(buf)
                    if (n == -1) break
                    total += n
                    if (total > MAX_RESPONSE_BYTES) {
                        return Result.failure(IllegalStateException("MCP response exceeded 12 MB safety limit."))
                    }
                    out.write(buf, 0, n)
                }
                Result.success(out.toString(Charsets.UTF_8.name()))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(t.message ?: "Failed to connect to Obscura MCP server.", t))
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val MAX_RESPONSE_BYTES = 12 * 1024 * 1024
        const val USER_AGENT = "OpenOBD-AI/1.0 (+https://github.com/nitinjugal17/OpenOBD)"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }
}
