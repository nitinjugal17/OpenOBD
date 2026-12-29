package com.example.openobd.domain.obscura

import com.example.openobd.domain.vault.OfflineAssetVaultHelper
import com.example.openobd.domain.vault.VaultAssetKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure-Kotlin domain models, URL planners, MCP JSON-RPC codecs, gate detectors, and resource
 * extractors for **Obscura** (`https://github.com/h4ckf0r0day/obscura`, Apache-2.0) companion
 * headless-browser automation.
 *
 * Ethics & policy contract:
 *  - Never enables `--stealth`, fingerprint spoofing, or anti-bot/CAPTCHA evasion.
 *  - Stops immediately on `HTTP 403`, `401`, `429`, Cloudflare/Turnstile/CAPTCHA, or login gates
 *    and routes the user to visible browser + `ACTION_SEND` Share-Back into Offline Asset Vault.
 */
@Serializable
data class ObscuraConfig(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val bearerToken: String = "",
    val enabled: Boolean = true,
    val autoPreferObscura: Boolean = true,
    val capturePdf: Boolean = true,
    val captureScreenshot: Boolean = false,
    val pullDiscoveredAssets: Boolean = true,
    val maxAutoAssetsPerSite: Int = 3,
    val timeoutSeconds: Int = 25,
) {
    fun normalized(): ObscuraConfig = copy(
        serverUrl = ObscuraUrlPolicy.normalizeMcpEndpoint(serverUrl),
        bearerToken = bearerToken.trim(),
        maxAutoAssetsPerSite = maxAutoAssetsPerSite.coerceIn(0, 10),
        timeoutSeconds = timeoutSeconds.coerceIn(10, 60),
    )

    companion object {
        const val DEFAULT_SERVER_URL = "http://127.0.0.1:3000/mcp"
    }
}

object ObscuraConfigCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(config: ObscuraConfig): String = json.encodeToString(config.normalized())

    fun decode(raw: String?): ObscuraConfig {
        if (raw.isNullOrBlank()) return ObscuraConfig()
        return runCatching { json.decodeFromString<ObscuraConfig>(raw).normalized() }
            .getOrDefault(ObscuraConfig())
    }
}

enum class ObscuraTargetCategory(val label: String) {
    MANUALS("Manuals"),
    WIRING_DIAGRAMS("Wiring"),
    OEM_PARTS("OEM Parts"),
    IC_DATASHEETS("IC Chips"),
    FLUIDS_MSDS("Fluids/MSDS"),
    CAN_DBC("CAN DBC"),
    REPAIR_GUIDES("Repair Guides"),
    CUSTOM("Custom URL"),
}

enum class ObscuraExecutionEngine(val label: String) {
    EMBEDDED_MCP("EMBEDDED MCP"),
    OBSCURA_MCP("OBSCURA MCP"),
    ANDROID_DIRECT("ANDROID DIRECT"),
    BROWSER_HANDOFF("SHARE-BACK"),
}

enum class ObscuraGateStatus(val label: String, val isBlocked: Boolean) {
    NOT_CHECKED("PENDING", false),
    OPEN("OPEN", false),
    BLOCKED_403("HTTP 403", true),
    BLOCKED_CAPTCHA("CAPTCHA / BOT GATE", true),
    LOGIN_REQUIRED("LOGIN REQUIRED", true),
    SKIPPED_SSRF("BLOCKED HOST", true),
    ERROR("FAILED", true),
}

data class ObscuraTargetPlan(
    val id: String,
    val siteName: String,
    val category: ObscuraTargetCategory,
    val url: String,
    val description: String,
    val prefersRenderedBrowser: Boolean,
    val selected: Boolean = true,
)

data class ObscuraDiscoveredResource(
    val title: String,
    val url: String,
    val kind: VaultAssetKind,
    val sourceSite: String,
    val selected: Boolean = true,
)

data class ObscuraCheckResult(
    val target: ObscuraTargetPlan,
    val engineUsed: ObscuraExecutionEngine,
    val gateStatus: ObscuraGateStatus,
    val httpStatus: Int? = null,
    val pageTitle: String = "",
    val finalUrl: String = target.url,
    val markdownPreview: String = "",
    val discoveredResources: List<ObscuraDiscoveredResource> = emptyList(),
    val savedVaultAssetIds: List<String> = emptyList(),
    val savedVaultSummary: String = "",
    val durationMs: Long = 0L,
    val note: String = "",
)

data class ObscuraSearchHit(
    val title: String,
    val url: String,
    val snippet: String = "",
)

data class ObscuraServerStatus(
    val connected: Boolean = false,
    val serverUrl: String = ObscuraConfig.DEFAULT_SERVER_URL,
    val serverName: String = "",
    val serverVersion: String = "",
    val protocolVersion: String = "",
    val tools: List<String> = emptyList(),
    val latencyMs: Long = 0L,
    val lastCheckedMs: Long = 0L,
    val error: String? = null,
) {
    val hasPdfTool: Boolean get() = tools.contains("browser_pdf")
    val hasScreenshotTool: Boolean get() = tools.contains("browser_screenshot")
    val hasWebSearchTool: Boolean get() = tools.contains("web_search")
    val hasMarkdownTool: Boolean get() = tools.contains("browser_markdown")
    val hasLinksTool: Boolean get() = tools.contains("browser_links")
}

data class ObscuraUiState(
    val isRunning: Boolean = false,
    val isProbing: Boolean = false,
    val isPullingAssets: Boolean = false,
    val isSearching: Boolean = false,
    val progressLabel: String = "",
    val progressFraction: Float = 0f,
    val serverStatus: ObscuraServerStatus = ObscuraServerStatus(),
    val targets: List<ObscuraTargetPlan> = emptyList(),
    val results: List<ObscuraCheckResult> = emptyList(),
    val searchHits: List<ObscuraSearchHit> = emptyList(),
    val activeEngineLabel: String = "IDLE",
    val totalVaultedCount: Int = 0,
    val lastSummary: String = "",
    val error: String? = null,
)

/** URL validation enforcing HTTPS on public hosts and scoped loopback HTTP for `adb reverse`. */
object ObscuraUrlPolicy {
    private val LOOPBACK_HOSTS = setOf("127.0.0.1", "localhost", "10.0.2.2")

    fun normalizeMcpEndpoint(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ObscuraConfig.DEFAULT_SERVER_URL
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val parsed = runCatching { URI(withScheme) }.getOrNull() ?: return withScheme
        val path = parsed.rawPath.orEmpty()
        val finalPath = if (path.isEmpty() || path == "/") "/mcp" else path
        return runCatching {
            URI(parsed.scheme, parsed.userInfo, parsed.host, parsed.port, finalPath, null, null).toString()
        }.getOrDefault(withScheme)
    }

    fun isLoopbackHost(host: String): Boolean = host.trim().lowercase(Locale.US) in LOOPBACK_HOSTS

    /**
     * Validates the user-configured Obscura MCP companion server URL:
     *  - `https://` allowed for remote/VPS/Tailscale/Caddy hosts
     *  - `http://` allowed ONLY for loopback (`127.0.0.1`, `localhost`, `10.0.2.2`) via `adb reverse`.
     */
    fun validateServerUrl(raw: String): Result<String> {
        val normalized = normalizeMcpEndpoint(raw)
        val uri = runCatching { URI(normalized) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid server URL."))
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (host.isEmpty()) {
            return Result.failure(IllegalArgumentException("Server URL is missing a host."))
        }
        if (scheme == "https") return Result.success(normalized)
        if (scheme == "http" && isLoopbackHost(host)) return Result.success(normalized)
        if (scheme == "http") {
            return Result.failure(
                IllegalArgumentException(
                    "Cleartext HTTP is restricted to localhost / 127.0.0.1 (adb reverse tcp:3000 tcp:3000). " +
                        "Use HTTPS (e.g. Caddy or Tailscale Serve) for remote servers."
                )
            )
        }
        return Result.failure(IllegalArgumentException("Only https:// or loopback http:// URLs are allowed."))
    }

    /** Validates an external resource URL before fetching (strict HTTPS + non-private SSRF guard). */
    fun validateTargetUrl(raw: String): Result<String> {
        val clean = raw.trim()
        val uri = runCatching { URI(clean) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid target URL."))
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "https") {
            return Result.failure(IllegalArgumentException("Target URL must use https://."))
        }
        val host = uri.host.orEmpty()
        if (OfflineAssetVaultHelper.isBlockedDownloadHost(host)) {
            return Result.failure(IllegalArgumentException("Blocked private or loopback target host: $host"))
        }
        return Result.success(clean)
    }
}

/** Exact JSON-RPC 2.0 builders & parsers matching `h4ckf0r0day/obscura/crates/obscura-mcp`. */
object ObscuraJsonRpc {
    private val json = Json { ignoreUnknownKeys = true }

    fun buildInitializeBody(id: Int = 1): String = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("method", "initialize")
        put("params", buildJsonObject {
            put("protocolVersion", "2024-11-05")
            put("capabilities", buildJsonObject {})
            put("clientInfo", buildJsonObject {
                put("name", "OpenOBD AI")
                put("version", "1.0.0")
            })
        })
    }.toString()

    fun buildToolsListBody(id: Int = 2): String = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("method", "tools/list")
        put("params", buildJsonObject {})
    }.toString()

    fun buildToolCallBody(
        id: Int,
        toolName: String,
        arguments: JsonObject,
    ): String = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("method", "tools/call")
        put("params", buildJsonObject {
            put("name", toolName)
            put("arguments", arguments)
        })
    }.toString()

    /** Unwraps either plain JSON-RPC HTTP body or SSE `data: {...}` line framing. */
    fun unwrapMcpHttpBody(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return trimmed
        val dataLines = trimmed.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("data:") }
            .map { it.removePrefix("data:").trim() }
            .filter { it.startsWith("{") }
            .toList()
        return dataLines.lastOrNull() ?: trimmed
    }

    fun parseInitializeInfo(rawBody: String): Triple<String, String, String>? {
        val root = parseEnvelopeResult(rawBody).getOrNull() ?: return null
        val protocol = root["protocolVersion"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val info = root["serverInfo"]?.jsonObject
        val name = info?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
        val version = info?.get("version")?.jsonPrimitive?.contentOrNull.orEmpty()
        return Triple(name, version, protocol)
    }

    fun parseToolNames(rawBody: String): List<String> {
        val root = parseEnvelopeResult(rawBody).getOrNull() ?: return emptyList()
        val arr = root["tools"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
    }

    fun parseToolTextResult(rawBody: String): Result<String> {
        val root = parseEnvelopeResult(rawBody).getOrElse { return Result.failure(it) }
        val isError = root["isError"]?.jsonPrimitive?.booleanOrNull == true
        val content = root["content"]?.jsonArray ?: JsonArray(emptyList())
        val text = content.mapNotNull { el ->
            el.jsonObject["text"]?.jsonPrimitive?.contentOrNull
        }.joinToString("\n").trim()
        return if (isError) {
            Result.failure(IllegalStateException(text.ifBlank { "Obscura tool call returned an error." }))
        } else {
            Result.success(text)
        }
    }

    /** Extracts PNG base64 from `browser_screenshot` (`content[0].type=="image"`). */
    fun parseToolImageBase64(rawBody: String): Result<String> {
        val root = parseEnvelopeResult(rawBody).getOrElse { return Result.failure(it) }
        if (root["isError"]?.jsonPrimitive?.booleanOrNull == true) {
            return Result.failure(IllegalStateException(extractErrorText(root, "Screenshot failed.")))
        }
        val content = root["content"]?.jsonArray ?: return Result.failure(IllegalStateException("Missing image content."))
        val data = content.firstOrNull {
            val obj = it.jsonObject
            obj["type"]?.jsonPrimitive?.contentOrNull == "image" &&
                obj["data"]?.jsonPrimitive?.contentOrNull?.isNotBlank() == true
        }?.jsonObject?.get("data")?.jsonPrimitive?.contentOrNull
        return if (!data.isNullOrBlank()) Result.success(data)
        else Result.failure(IllegalStateException("No PNG data returned by browser_screenshot."))
    }

    /** Extracts PDF base64 from `browser_pdf` (`content[0].resource.blob`). */
    fun parseToolPdfBase64(rawBody: String): Result<String> {
        val root = parseEnvelopeResult(rawBody).getOrElse { return Result.failure(it) }
        if (root["isError"]?.jsonPrimitive?.booleanOrNull == true) {
            return Result.failure(IllegalStateException(extractErrorText(root, "PDF render failed.")))
        }
        val content = root["content"]?.jsonArray ?: return Result.failure(IllegalStateException("Missing PDF content."))
        val blob = content.firstOrNull {
            val obj = it.jsonObject
            obj["type"]?.jsonPrimitive?.contentOrNull == "resource" &&
                obj["resource"]?.jsonObject?.get("mimeType")?.jsonPrimitive?.contentOrNull
                    ?.contains("pdf", ignoreCase = true) == true
        }?.jsonObject?.get("resource")?.jsonObject?.get("blob")?.jsonPrimitive?.contentOrNull
        return if (!blob.isNullOrBlank()) Result.success(blob)
        else Result.failure(IllegalStateException("No PDF blob returned by browser_pdf."))
    }

    /** Parses `browser_links` output (NDJSON `{"url","text"}` or tab-separated `url\ttext`). */
    fun parseLinksOutput(rawText: String): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        for (rawLine in rawText.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("{")) {
                runCatching {
                    val obj = json.parseToJsonElement(line).jsonObject
                    val url = obj["url"]?.jsonPrimitive?.contentOrNull
                        ?: obj["href"]?.jsonPrimitive?.contentOrNull
                        ?: ""
                    val label = obj["text"]?.jsonPrimitive?.contentOrNull
                        ?: obj["title"]?.jsonPrimitive?.contentOrNull
                        ?: ""
                    if (url.startsWith("https://", ignoreCase = true)) {
                        out.putIfAbsent(url, label.trim())
                    }
                }
            } else if (line.startsWith("https://", ignoreCase = true)) {
                val parts = line.split('\t', limit = 2)
                val url = parts[0].trim()
                val label = parts.getOrNull(1)?.trim().orEmpty()
                out.putIfAbsent(url, label)
            }
        }
        return out.entries.map { (u, t) -> u to t }
    }

    /** Parses `web_search` NDJSON (`title`, `url`, `snippet` per line). */
    fun parseWebSearchNdjson(rawText: String): List<ObscuraSearchHit> {
        val hits = mutableListOf<ObscuraSearchHit>()
        for (rawLine in rawText.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("{")) continue
            runCatching {
                val obj = json.parseToJsonElement(line).jsonObject
                val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                val snippet = obj["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                    hits += ObscuraSearchHit(title = title.ifBlank { url }, url = url, snippet = snippet)
                }
            }
        }
        return hits
    }

    private fun parseEnvelopeResult(rawBody: String): Result<JsonObject> {
        val payload = unwrapMcpHttpBody(rawBody)
        return runCatching {
            val obj = json.parseToJsonElement(payload).jsonObject
            obj["error"]?.jsonObject?.let { err ->
                val msg = err["message"]?.jsonPrimitive?.contentOrNull ?: "JSON-RPC error"
                return Result.failure(IllegalStateException(msg))
            }
            obj["result"]?.jsonObject ?: return Result.failure(IllegalStateException("Missing JSON-RPC result."))
        }
    }

    private fun extractErrorText(root: JsonObject, fallback: String): String =
        root["content"]?.jsonArray?.mapNotNull {
            it.jsonObject["text"]?.jsonPrimitive?.contentOrNull
        }?.joinToString(" ")?.trim().orEmpty().ifBlank { fallback }
}

/** Classifies whether a response is open content or blocked by 403/CAPTCHA/login (stops immediately). */
object ObscuraGateDetector {
    fun detect(httpStatus: Int?, title: String, bodySample: String): ObscuraGateStatus {
        if (httpStatus == 403) return ObscuraGateStatus.BLOCKED_403
        if (httpStatus == 401) return ObscuraGateStatus.LOGIN_REQUIRED
        if (httpStatus == 429) return ObscuraGateStatus.BLOCKED_CAPTCHA

        val t = title.lowercase(Locale.US)
        val b = bodySample.take(12_000).lowercase(Locale.US)
        val captchaMarkers = listOf(
            "just a moment...",
            "attention required! | cloudflare",
            "cf-browser-verification",
            "challenges.cloudflare.com/turnstile",
            "__cf_chl_",
            "checking your browser before accessing",
            "verify you are human",
            "g-recaptcha",
            "hcaptcha.com",
            "px-captcha",
        )
        if (captchaMarkers.any { t.contains(it) || b.contains(it) }) {
            return ObscuraGateStatus.BLOCKED_CAPTCHA
        }

        val forbiddenTitle = t.contains("403 forbidden") || t.contains("access denied") || t == "forbidden"
        if (forbiddenTitle && b.length < 6000) return ObscuraGateStatus.BLOCKED_403
        if (b.contains("error 1020") && b.contains("cloudflare")) return ObscuraGateStatus.BLOCKED_403

        val isLoginForm = b.contains("type=\"password\"") || b.contains("type='password'")
        val loginTitle = t.contains("sign in") || t.contains("log in") || t == "login"
        if (isLoginForm && loginTitle && b.length < 15_000) return ObscuraGateStatus.LOGIN_REQUIRED

        return ObscuraGateStatus.OPEN
    }
}

/** Builds clean automated check plans from the connected vehicle so users never hunt menus/URLs. */
object ObscuraTargetPlanner {
    fun buildTargets(
        vehicleLabel: String,
        make: String,
        year: Int?,
        model: String,
        dtcCode: String,
        partOrIcQuery: String,
        materialQuery: String,
        customUrl: String = "",
    ): List<ObscuraTargetPlan> {
        val cleanMake = normalizeArchiveMake(make.ifBlank { vehicleLabel })
        val resolvedYear = year?.takeIf { it in 1960..2026 }
        val qVehicle = listOf(year?.toString().orEmpty(), make, model)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { vehicleLabel.ifBlank { "automotive" } }
        val qPart = partOrIcQuery.trim().ifBlank { dtcCode.trim().ifBlank { "TJA1050" } }
        val qMaterial = materialQuery.trim().ifBlank { "ethylene glycol" }
        val qRepair = listOf(qVehicle, dtcCode.trim()).filter { it.isNotBlank() }.joinToString(" ")

        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

        val list = mutableListOf<ObscuraTargetPlan>()

        // 1. LEMON Manuals (1960–2025, live HTTP 200)
        val lemonUrl = if (cleanMake.isNotBlank() && resolvedYear != null) {
            "https://lemon-manuals.la/${enc(cleanMake).replace("+", "%20")}/$resolvedYear/"
        } else {
            "https://lemon-manuals.la/"
        }
        list += ObscuraTargetPlan(
            id = "lemon_manuals",
            siteName = "LEMON Manuals (1960–2025)",
            category = ObscuraTargetCategory.MANUALS,
            url = lemonUrl,
            description = "Open factory repair procedures, DTC troubleshooting & wiring schematics.",
            prefersRenderedBrowser = false,
            selected = true,
        )

        // 2. Operation CHARM (1982–2013/2014)
        val charmUrl = if (cleanMake.isNotBlank() && resolvedYear != null && resolvedYear <= 2014) {
            "https://charm.li/${enc(cleanMake).replace("+", "%20")}/$resolvedYear/"
        } else {
            "https://charm.li/"
        }
        list += ObscuraTargetPlan(
            id = "operation_charm",
            siteName = "Operation CHARM (charm.li)",
            category = ObscuraTargetCategory.WIRING_DIAGRAMS,
            url = charmUrl,
            description = "Classic factory electrical diagrams, pinouts & torque specs.",
            prefersRenderedBrowser = false,
            selected = true,
        )

        // 3. PubChem PUG REST (free NIH API — fluids, refrigerants, polymers)
        list += ObscuraTargetPlan(
            id = "pubchem_material",
            siteName = "PubChem (NIH Fluids & MSDS)",
            category = ObscuraTargetCategory.FLUIDS_MSDS,
            url = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/name/${enc(qMaterial).replace("+", "%20")}/property/MolecularFormula,MolecularWeight,IUPACName/JSON",
            description = "Open chemical specs & GHS safety for '$qMaterial'.",
            prefersRenderedBrowser = false,
            selected = true,
        )

        // 4. OVCS MIT CAN DBC (GitHub raw)
        list += ObscuraTargetPlan(
            id = "ovcs_dbc",
            siteName = "OVCS CAN DBC (MIT GitHub)",
            category = ObscuraTargetCategory.CAN_DBC,
            url = "https://raw.githubusercontent.com/open-vehicle-control-system/dbc/master/honda_bosch_radarless.dbc",
            description = "Public MIT `.dbc` bus signal definitions pulled straight to Vault.",
            prefersRenderedBrowser = false,
            selected = false,
        )

        // 5. iFixit Repair Guides API (open JSON)
        list += ObscuraTargetPlan(
            id = "ifixit_guides",
            siteName = "iFixit / Repair Guides API",
            category = ObscuraTargetCategory.REPAIR_GUIDES,
            url = "https://www.ifixit.com/api/2.0/suggest/${enc(qRepair).replace("+", "%20")}?doctypes=guide",
            description = "Open DIY repair walkthroughs for '$qRepair'.",
            prefersRenderedBrowser = false,
            selected = true,
        )

        // 6. boodmo OEM Catalog (JS catalog — great fit for Obscura MCP, Share-Back if gated)
        list += ObscuraTargetPlan(
            id = "boodmo_oem",
            siteName = "boodmo OEM Parts Catalog",
            category = ObscuraTargetCategory.OEM_PARTS,
            url = "https://boodmo.com/search/${enc(qVehicle).replace("+", "%20")}/",
            description = "JS-rendered Indian OEM part numbers & exploded views (auto-stops if gated).",
            prefersRenderedBrowser = true,
            selected = false,
        )

        // 7. CardiagN (checks gate; stops cleanly on 403/CAPTCHA → Share-Back)
        list += ObscuraTargetPlan(
            id = "cardiagn",
            siteName = "CardiagN Workshop Manuals",
            category = ObscuraTargetCategory.MANUALS,
            url = "https://cardiagn.com/?s=${enc(qVehicle)}",
            description = "Modern OEM PDF/HTML archive (stops cleanly on HTTP 403 → Share-Back).",
            prefersRenderedBrowser = true,
            selected = false,
        )

        // 8. AllDataSheet (IC datasheet check; stops on 403 → Share-Back)
        list += ObscuraTargetPlan(
            id = "alldatasheet",
            siteName = "AllDataSheet IC Lookup",
            category = ObscuraTargetCategory.IC_DATASHEETS,
            url = "https://www.alldatasheet.com/view.jsp?Searchword=${enc(qPart)}",
            description = "ECU/sensor IC datasheets for '$qPart' (stops on 403 → Share-Back).",
            prefersRenderedBrowser = true,
            selected = false,
        )

        // 9. SamacSys / Component Search Engine
        list += ObscuraTargetPlan(
            id = "samacsys",
            siteName = "Component Search Engine (SamacSys)",
            category = ObscuraTargetCategory.IC_DATASHEETS,
            url = "https://componentsearchengine.com/search?term=${enc(qPart)}",
            description = "PCB symbols, footprints & IC pinouts for '$qPart' (stops on 403 → Share-Back).",
            prefersRenderedBrowser = true,
            selected = false,
        )

        // 10. MatWeb Material Specs
        list += ObscuraTargetPlan(
            id = "matweb",
            siteName = "MatWeb Polymer & Alloy Specs",
            category = ObscuraTargetCategory.FLUIDS_MSDS,
            url = "https://www.matweb.com/search/QuickText.aspx?SearchText=${enc(qMaterial)}",
            description = "Thermal & alloy limits for '$qMaterial' (stops on 403 → Share-Back).",
            prefersRenderedBrowser = true,
            selected = false,
        )

        val trimmedCustom = customUrl.trim()
        if (trimmedCustom.isNotEmpty()) {
            list.add(
                0,
                ObscuraTargetPlan(
                    id = "custom_url",
                    siteName = "Custom Target URL",
                    category = ObscuraTargetCategory.CUSTOM,
                    url = trimmedCustom,
                    description = "User-supplied web resource to inspect & pull into Vault.",
                    prefersRenderedBrowser = true,
                    selected = true,
                ),
            )
        }
        return list
    }

    private fun normalizeArchiveMake(raw: String): String {
        val low = raw.lowercase(Locale.US)
        return when {
            low.contains("honda") -> "Honda"
            low.contains("maruti") || low.contains("suzuki") -> "Suzuki"
            low.contains("hyundai") -> "Hyundai"
            low.contains("kia") -> "Kia"
            low.contains("toyota") -> "Toyota"
            low.contains("lexus") -> "Lexus"
            low.contains("nissan") -> "Nissan"
            low.contains("ford") -> "Ford"
            low.contains("volkswagen") || low.contains(" vw") -> "Volkswagen"
            low.contains("skoda") -> "Skoda"
            low.contains("mazda") -> "Mazda"
            low.contains("subaru") -> "Subaru"
            low.contains("bmw") -> "BMW"
            low.contains("mercedes") -> "Mercedes-Benz"
            low.contains("mitsubishi") -> "Mitsubishi"
            else -> ""
        }
    }
}

/** Extracts & ranks downloadable PDF, diagram image, and `.dbc` resources from pages or MCP links. */
object ObscuraResourceExtractor {
    private val HREF_REGEX = Regex(
        """<a\s+[^>]*href\s*=\s*["']([^"'#]+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val IMG_REGEX = Regex(
        """<img\s+[^>]*src\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE,
    )
    private val TAG_STRIP = Regex("""<[^>]+>""")
    private val ICON_NOISE = Regex("""/(icons?|favicon|logo|sprite|pixel|tracking|ads?)/|\.ico(\?|$)|\.svg(\?|$)""", RegexOption.IGNORE_CASE)

    fun fromLinks(
        links: List<Pair<String, String>>,
        sourceSite: String,
        keywords: List<String> = emptyList(),
        maxItems: Int = 25,
    ): List<ObscuraDiscoveredResource> {
        val kw = keywords.map { it.trim().lowercase(Locale.US) }.filter { it.length >= 2 }
        val dedup = LinkedHashMap<String, ObscuraDiscoveredResource>()
        for ((rawUrl, rawLabel) in links) {
            val url = rawUrl.trim()
            if (!url.startsWith("https://", ignoreCase = true)) continue
            if (ICON_NOISE.containsMatchIn(url)) continue
            val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
            if (OfflineAssetVaultHelper.isBlockedDownloadHost(host)) continue
            val pathLow = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
            val isDirectAsset = pathLow.endsWith(".pdf") ||
                pathLow.endsWith(".png") ||
                pathLow.endsWith(".jpg") ||
                pathLow.endsWith(".jpeg") ||
                pathLow.endsWith(".webp") ||
                pathLow.endsWith(".dbc")
            if (!isDirectAsset) continue
            val kind = OfflineAssetVaultHelper.detectKind("", pathLow)
            val title = OfflineAssetVaultHelper.sanitizeTitle(
                rawLabel.replace(TAG_STRIP, " "),
                url.substringAfterLast('/').substringBefore('?').ifBlank { "Resource" },
            )
            dedup.putIfAbsent(
                url,
                ObscuraDiscoveredResource(
                    title = title,
                    url = url,
                    kind = kind,
                    sourceSite = sourceSite,
                    selected = kind != VaultAssetKind.DOCUMENT_TEXT,
                ),
            )
        }
        return dedup.values
            .sortedByDescending { res ->
                var score = when (res.kind) {
                    VaultAssetKind.DATASHEET_PDF -> 30
                    VaultAssetKind.CAN_DBC -> 28
                    VaultAssetKind.DIAGRAM_IMAGE -> 20
                    VaultAssetKind.DOCUMENT_TEXT -> 5
                }
                val hay = "${res.title} ${res.url}".lowercase(Locale.US)
                for (k in kw) if (hay.contains(k)) score += 10
                if (hay.contains("wiring") || hay.contains("schematic") || hay.contains("diagram") || hay.contains("pinout")) {
                    score += 8
                }
                score
            }
            .take(maxItems)
    }

    fun fromHtml(
        baseUrl: String,
        html: String,
        sourceSite: String,
        keywords: List<String> = emptyList(),
        maxItems: Int = 25,
    ): List<ObscuraDiscoveredResource> {
        val base = runCatching { URI(baseUrl) }.getOrNull() ?: return emptyList()
        val found = mutableListOf<Pair<String, String>>()
        for (m in HREF_REGEX.findAll(html)) {
            val href = m.groupValues[1].trim()
            val label = m.groupValues[2].replace(TAG_STRIP, " ").trim()
            val abs = runCatching { base.resolve(href).normalize().toString() }.getOrNull() ?: continue
            found += abs to label
        }
        for (m in IMG_REGEX.findAll(html)) {
            val src = m.groupValues[1].trim()
            if (src.startsWith("data:", ignoreCase = true)) continue
            val abs = runCatching { base.resolve(src).normalize().toString() }.getOrNull() ?: continue
            found += abs to abs.substringAfterLast('/').substringBefore('?')
        }
        return fromLinks(found, sourceSite, keywords, maxItems)
    }

    fun extractTitle(html: String): String {
        val m = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html) ?: return ""
        return m.groupValues[1].replace(TAG_STRIP, " ").replace(Regex("\\s+"), " ").trim().take(120)
    }

    fun htmlToPlainPreview(html: String, maxChars: Int = 1800): String =
        html.replace(Regex("""<(script|style|noscript)[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<(br|/p|/div|/li|/tr|/h[1-6])\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(TAG_STRIP, " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("""[ \t]+"""), " ")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
            .take(maxChars)
}

/** Ready-to-copy companion setup commands (zero `--stealth` / anti-bot bypass flags). */
object ObscuraSetupSnippets {
    const val DOCKER_CMD =
        "export OBSCURA_MCP_TOKEN=\"${'$'}(openssl rand -hex 32)\"\n" +
            "docker run -d --name obscura-mcp -p 127.0.0.1:3000:3000 \\\n" +
            "  -e OBSCURA_MCP_TOKEN \\\n" +
            "  -e OBSCURA_WEB_SEARCH=keenable \\\n" +
            "  h4ckf0r0day/obscura mcp --http --host 0.0.0.0 --port 3000"

    const val WINDOWS_CMD =
        "${'$'}env:OBSCURA_WEB_SEARCH = 'keenable'\n" +
            ".\\obscura.exe mcp --http --port 3000"

    const val LINUX_MAC_CMD =
        "OBSCURA_WEB_SEARCH=keenable obscura mcp --http --port 3000"

    const val ADB_REVERSE_CMD =
        "adb reverse tcp:3000 tcp:3000"

    const val CADDY_HTTPS_SNIPPET =
        "obscura.yourdomain.com {\n" +
            "    reverse_proxy 127.0.0.1:3000\n" +
            "}"

    const val REPO_URL = "https://github.com/h4ckf0r0day/obscura"
}
