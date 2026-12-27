package com.example.openobd.domain.ai

import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Zero-API-key External AI handoff & structured result import bridge.
 *
 * When a user has NO configured cloud API key, NO local Gemma model, or is temporarily
 * quota-limited/offline, this module:
 * 1. Packages full grounded multi-library vehicle context (Core DB, Caruspex, Honda HDS,
 *    OBDb, opendbc, Manuals RAG, Live OBD, Workshop Suites, and VIN/Recall data) with a
 *    compact JSON return contract (`openobd_ext_ai_v1`).
 * 2. Builds safe launch URLs / share text for ChatGPT, Perplexity, Claude, Gemini Web,
 *    Grok, Google Search, NHTSA Recalls, or any installed AI app via Android Share Sheet.
 * 3. Parses whatever the user shares or pastes back (strict JSON v1 OR freeform Markdown
 *    prose from any AI/search engine) into a structured, persistent, checklist-ready result.
 */
enum class ExternalAiTarget(
    val displayName: String,
    val shortLabel: String,
    val baseUrl: String,
    val supportsQueryParam: Boolean,
    val usesConciseWebQuery: Boolean = false,
) {
    SHARE_SHEET("Share to AI App", "Share App", "", false),
    PERPLEXITY("Perplexity", "Perplexity", "https://www.perplexity.ai/search?q=", true),
    CHATGPT("ChatGPT", "ChatGPT", "https://chatgpt.com/?q=", true),
    CLAUDE("Claude", "Claude", "https://claude.ai/new?q=", true),
    GEMINI_WEB("Gemini Web", "Gemini", "https://gemini.google.com/app", false),
    GROK("Grok", "Grok", "https://grok.com/?q=", true),
    GOOGLE_SEARCH("Google Search", "Google", "https://www.google.com/search?q=", true, usesConciseWebQuery = true),
    NHTSA_RECALLS("NHTSA Recalls", "NHTSA", "https://www.nhtsa.gov/recalls", false, usesConciseWebQuery = true);

    /**
     * Returns a safe HTTPS launch URL whose encoded query never exceeds browser/intent limits.
     * Note: the full dossier prompt should ALWAYS be copied to the clipboard as well so the user
     * can paste the complete grounded context whenever a site truncates or omits `?q=`.
     */
    fun buildLaunchUrl(fullPrompt: String, conciseQuery: String): String {
        if (!supportsQueryParam) return baseUrl
        val candidate = if (usesConciseWebQuery) conciseQuery else fullPrompt
        val safeText = ExternalAiPromptBuilder.capForUrlParam(candidate, maxEncodedLength = 1800)
        return baseUrl + URLEncoder.encode(safeText, "UTF-8")
    }
}

enum class ExternalAiSearchMode(
    val label: String,
    val defaultQuestion: String,
) {
    FULL_VEHICLE_HEALTH(
        label = "Full 360° Health",
        defaultQuestion = "Give me a complete plain-English assessment of this vehicle's current condition, biggest risks, immediate priorities, and what live logs/tests to run next.",
    ),
    DIAGNOSE_DTC(
        label = "Deep DTC Fix",
        defaultQuestion = "Identify the exact root cause hierarchy, test specs, tools required, and confirm whether it is safe to drive right now.",
    ),
    SYMPTOM_CHECK(
        label = "Symptom / NVH",
        defaultQuestion = "Match the symptoms, live telemetry, and acoustic/vibration clues to the most likely mechanical or electrical faults and quick DIY elimination tests.",
    ),
    PART_AND_COST(
        label = "Parts & Cost",
        defaultQuestion = "List exact component names, OEM/aftermarket replacement options to double-check, common pitfalls during swap, and realistic DIY vs shop cost ranges.",
    ),
    RECALL_AND_TSB(
        label = "Recalls & TSBs",
        defaultQuestion = "Check known official recalls, Technical Service Bulletins (TSBs), and generation-specific common failure points relevant to this vehicle and faults.",
    ),
    BUYER_PRE_INSPECTION(
        label = "Track / Pre-Buy",
        defaultQuestion = "Produce a prioritized pre-purchase or track-day safety inspection checklist tailored to this exact generation, recalls, and live readings.",
    ),
    CUSTOM_QUESTION(
        label = "Custom Search",
        defaultQuestion = "",
    ),
}

@Serializable
enum class ExternalAiVerdict(val label: String) {
    BOX_NOW("CRITICAL · STOP / BOX NOW"),
    CAUTION("CAUTION · INSPECT SOON"),
    OK("OK · NORMAL / SAFE"),
    INFO("RESEARCH / GUIDANCE"),
}

@Serializable
data class ExternalAiFixItem(
    val title: String,
    val likelihood: String = "LIKELY", // PRIMARY | LIKELY | CHECK_NEXT
    val explanation: String = "",
    val targetSpec: String = "",
    val tools: String = "",
)

@Serializable
data class ExternalAiSourceLink(
    val title: String,
    val url: String,
)

@Serializable
data class ExternalAiParsedResult(
    val schema: String = "openobd_ext_ai_v1",
    val parseFormat: String = "MARKDOWN_FALLBACK", // JSON_V1 | MARKDOWN_FALLBACK
    val verdict: ExternalAiVerdict = ExternalAiVerdict.INFO,
    val headline: String = "",
    val summary: String = "",
    val causes: List<ExternalAiFixItem> = emptyList(),
    val checks: List<String> = emptyList(),
    val parts: List<String> = emptyList(),
    val pidsToLog: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val mentionedDtcs: List<String> = emptyList(),
    val sources: List<ExternalAiSourceLink> = emptyList(),
    val sourceApp: String = "External AI",
) {
    fun buildShareText(vehicleLabel: String, dtcCode: String): String = buildString {
        appendLine("OPENOBD AI · EXTERNAL AI RESULT")
        if (vehicleLabel.isNotBlank()) appendLine("Vehicle: $vehicleLabel")
        if (dtcCode.isNotBlank()) appendLine("DTC: $dtcCode")
        appendLine("Source: $sourceApp ($parseFormat)")
        appendLine("Verdict: ${verdict.label}")
        if (headline.isNotBlank()) appendLine("Headline: $headline")
        if (summary.isNotBlank()) {
            appendLine()
            appendLine(summary)
        }
        if (warnings.isNotEmpty()) {
            appendLine()
            appendLine("WARNINGS:")
            warnings.forEach { appendLine("⚠ $it") }
        }
        if (causes.isNotEmpty()) {
            appendLine()
            appendLine("CAUSES & FIXES:")
            causes.forEachIndexed { idx, c ->
                appendLine("${idx + 1}. [${c.likelihood}] ${c.title}")
                if (c.explanation.isNotBlank()) appendLine("   ${c.explanation}")
                if (c.targetSpec.isNotBlank()) appendLine("   Spec: ${c.targetSpec}")
                if (c.tools.isNotBlank()) appendLine("   Tools: ${c.tools}")
            }
        }
        if (checks.isNotEmpty()) {
            appendLine()
            appendLine("CHECKS:")
            checks.forEach { appendLine("- [ ] $it") }
        }
        if (parts.isNotEmpty()) {
            appendLine()
            appendLine("PARTS: ${parts.joinToString(", ")}")
        }
        if (sources.isNotEmpty()) {
            appendLine()
            appendLine("SOURCES:")
            sources.forEach { appendLine("- ${it.title}: ${it.url}") }
        }
    }.trimEnd()
}

data class ExternalAiSavedResult(
    val id: Long,
    val timestampMs: Long,
    val vehicleLabel: String,
    val vinPrefix: String,
    val dtcCode: String,
    val searchMode: String,
    val sourceApp: String,
    val userQuery: String,
    val rawResponse: String,
    val parsed: ExternalAiParsedResult,
    val checkedSteps: Set<Int>,
    val pinnedToVehicle: Boolean,
)

object ExternalAiPromptBuilder {

    const val SCHEMA_ID = "openobd_ext_ai_v1"

    /**
     * Masks the 6-digit vehicle serial portion of a 17-character VIN while preserving
     * WMI, attributes, check digit, and model year so privacy-sensitive users do not
     * broadcast their exact personal VIN to external AI websites unless they choose to.
     */
    fun maskVin(rawVin: String, maskSerial: Boolean = true): String {
        val clean = rawVin.trim().uppercase(Locale.US)
        if (!maskSerial || clean.length < 12) return clean
        return if (clean.length == 17) clean.take(11) + "XXXXXX"
        else clean.dropLast(minOf(6, clean.length / 2)) + "XXXXXX"
    }

    /** Ensures URL-encoded query parameters never overflow mobile browser / intent limits. */
    fun capForUrlParam(text: String, maxEncodedLength: Int = 1800): String {
        val trimmed = text.trim()
        if (URLEncoder.encode(trimmed, "UTF-8").length <= maxEncodedLength) return trimmed
        var lo = 0
        var hi = trimmed.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (URLEncoder.encode(trimmed.take(mid), "UTF-8").length <= maxEncodedLength - 3) {
                lo = mid
            } else {
                hi = mid - 1
            }
        }
        return trimmed.take(lo).trimEnd() + "..."
    }

    fun buildConciseSearchQuery(
        vehicleLabel: String,
        dtcCode: String,
        mode: ExternalAiSearchMode,
        customQuestion: String,
    ): String = buildString {
        if (vehicleLabel.isNotBlank()) append(vehicleLabel.trim()).append(' ')
        if (dtcCode.isNotBlank()) append(dtcCode.trim().uppercase(Locale.US)).append(' ')
        val q = customQuestion.trim()
        when {
            q.isNotEmpty() -> append(q.take(140))
            mode == ExternalAiSearchMode.RECALL_AND_TSB -> append("recall TSB common failure")
            mode == ExternalAiSearchMode.PART_AND_COST -> append("OEM part replacement cost DIY")
            mode == ExternalAiSearchMode.SYMPTOM_CHECK -> append("symptom noise vibration diagnosis")
            mode == ExternalAiSearchMode.BUYER_PRE_INSPECTION -> append("common problems pre purchase inspection")
            mode == ExternalAiSearchMode.DIAGNOSE_DTC -> append("root cause diagnosis repair test spec")
            else -> append("OBD diagnostic health checklist")
        }
    }.trim()

    fun buildGroundedPrompt(
        vehicleLabel: String,
        rawVin: String,
        maskVinSerial: Boolean,
        dtcCode: String,
        mode: ExternalAiSearchMode,
        customQuestion: String,
        dossierContextBlock: String,
    ): String {
        val question = customQuestion.trim().ifBlank { mode.defaultQuestion }
        val vinDisplay = maskVin(rawVin, maskVinSerial)
        return buildString {
            appendLine("You are an expert automotive diagnostic & motorsport race engineer.")
            appendLine("Mode: ${mode.label}")
            appendLine("Vehicle: ${vehicleLabel.ifBlank { "Unspecified vehicle" }}")
            if (vinDisplay.isNotBlank()) appendLine("VIN / Frame: $vinDisplay")
            if (dtcCode.isNotBlank()) appendLine("Focus DTC: ${dtcCode.trim().uppercase(Locale.US)}")
            appendLine()
            appendLine("TASK:")
            appendLine(question)
            appendLine()
            if (dossierContextBlock.isNotBlank()) {
                appendLine("=== OFFLINE OPENOBD AI VEHICLE 360° DOSSIER ===")
                appendLine(dossierContextBlock.trim().take(9000))
                appendLine()
            }
            appendLine("RESPONSE INSTRUCTIONS:")
            appendLine("1. Give a clear plain-English explanation first (zero fluff, safety hazards highlighted).")
            appendLine("2. Cite exact official sources/TSBs/recall numbers with https URLs when known.")
            appendLine("3. End your reply with ONE compact fenced JSON block matching this exact schema so OpenOBD AI can import your answer back automatically:")
            appendLine("```json")
            appendLine("{")
            appendLine("  \"schema\": \"$SCHEMA_ID\",")
            appendLine("  \"verdict\": \"BOX_NOW | CAUTION | OK | INFO\",")
            appendLine("  \"headline\": \"max 12 words summary\",")
            appendLine("  \"summary\": \"2-4 plain sentences\",")
            appendLine("  \"causes\": [{\"title\": \"...\", \"likelihood\": \"PRIMARY | LIKELY | CHECK_NEXT\", \"explanation\": \"...\", \"targetSpec\": \"...\", \"tools\": \"...\"}],")
            appendLine("  \"checks\": [\"step 1\", \"step 2\"],")
            appendLine("  \"parts\": [\"part 1\"],")
            appendLine("  \"pidsToLog\": [\"PID/channel\"],")
            appendLine("  \"warnings\": [\"safety warning if any\"],")
            appendLine("  \"sources\": [{\"title\": \"Source Name\", \"url\": \"https://...\"}]")
            appendLine("}")
            appendLine("```")
        }.trimEnd()
    }
}

object ExternalAiResultParser {

    private val FENCED_BLOCK_REGEX = Regex("""```(?:json)?\s*(\{[\s\S]*?\})\s*```""", RegexOption.IGNORE_CASE)
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]{2,100})]\((https?://[^\s)]+)\)""")
    private val BARE_URL_REGEX = Regex("""https?://[^\s<>"')\]}]+""")
    private val DTC_CODE_REGEX = Regex("""\b[PCBU][0-9A-F]{4}\b""", RegexOption.IGNORE_CASE)
    private val TRAILING_COMMA_REGEX = Regex(""",\s*([}\]])""")
    private val LIST_PREFIX_REGEX = Regex("""^(?:[-*•+]|\d+[.)])\s*(?:\[[ xX]\]\s*)?""")

    fun parse(
        rawText: String,
        queryHint: String = "",
        vehicleLabel: String = "",
        sourceAppHint: String = "External AI",
    ): Result<ExternalAiParsedResult> {
        val cleaned = normalizeQuotes(rawText).trim()
        if (cleaned.length < 10) {
            return Result.failure(IllegalArgumentException("Paste or share at least a short answer (10+ characters) to import."))
        }

        val allDtcs = DTC_CODE_REGEX.findAll("$cleaned $queryHint")
            .map { it.value.uppercase(Locale.US) }
            .distinct()
            .take(12)
            .toList()
        val extractedUrls = extractUrls(cleaned)

        // 1. Prefer structured JSON block (openobd_ext_ai_v1 or compatible diagnostic JSON)
        extractCandidateJsonObject(cleaned)?.let { jsonObj ->
            val fromJson = parseJsonResult(jsonObj, allDtcs, extractedUrls, sourceAppHint)
            if (fromJson != null) return Result.success(fromJson)
        }

        // 2. Fallback: resilient freeform Markdown / plain-text parser
        return Result.success(parseMarkdownFallback(cleaned, queryHint, vehicleLabel, allDtcs, extractedUrls, sourceAppHint))
    }

    private fun normalizeQuotes(input: String): String =
        input
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace('\u2018', '\'')
            .replace('\u2019', '\'')

    private fun extractCandidateJsonObject(text: String): JSONObject? {
        val candidates = mutableListOf<String>()
        FENCED_BLOCK_REGEX.findAll(text).forEach { m -> candidates.add(m.groupValues[1]) }
        if (text.startsWith("{") && text.endsWith("}")) {
            candidates.add(text)
        } else {
            val schemaIdx = text.indexOf("openobd_ext_ai_v1", ignoreCase = true)
            if (schemaIdx >= 0) {
                val start = text.lastIndexOf('{', schemaIdx)
                val end = findMatchingBraceEnd(text, start)
                if (start >= 0 && end > start) {
                    candidates.add(text.substring(start, end + 1))
                }
            }
        }
        for (raw in candidates) {
            val fixed = TRAILING_COMMA_REGEX.replace(raw.trim(), "$1")
            val obj = runCatching { JSONObject(fixed) }.getOrNull() ?: continue
            val looksValid = safeStr(obj, "schema").equals(ExternalAiPromptBuilder.SCHEMA_ID, ignoreCase = true) ||
                obj.has("causes") || obj.has("headline") || obj.has("summary")
            if (looksValid) return obj
        }
        return null
    }

    private fun findMatchingBraceEnd(text: String, start: Int): Int {
        if (start < 0 || start >= text.length || text[start] != '{') return -1
        var depth = 0
        var inString = false
        var escape = false
        for (i in start until text.length) {
            val ch = text[i]
            if (escape) {
                escape = false
                continue
            }
            if (ch == '\\') {
                escape = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun parseJsonResult(
        obj: JSONObject,
        allDtcs: List<String>,
        fallbackUrls: List<ExternalAiSourceLink>,
        sourceAppHint: String,
    ): ExternalAiParsedResult? {
        val summary = safeStr(obj, "summary")
        val headline = safeStr(obj, "headline").take(140)
        val verdict = parseVerdict(safeStr(obj, "verdict"), "$headline $summary")
        val causesArr = obj.optJSONArray("causes") ?: JSONArray()
        val causes = buildList {
            for (i in 0 until causesArr.length()) {
                when (val item = causesArr.opt(i)) {
                    is JSONObject -> {
                        val title = safeStr(item, "title")
                        if (title.isNotEmpty()) {
                            add(
                                ExternalAiFixItem(
                                    title = title,
                                    likelihood = normalizeLikelihood(safeStr(item, "likelihood")),
                                    explanation = safeStr(item, "explanation"),
                                    targetSpec = safeStr(item, "targetSpec"),
                                    tools = safeStr(item, "tools"),
                                )
                            )
                        }
                    }
                    is String -> if (item.isNotBlank()) add(ExternalAiFixItem(title = item.trim()))
                }
            }
        }.take(12)

        val checks = readStringArray(obj.optJSONArray("checks")).take(12)
        val parts = readStringArray(obj.optJSONArray("parts")).take(15)
        val pids = readStringArray(obj.optJSONArray("pidsToLog")).take(12)
        val warnings = readStringArray(obj.optJSONArray("warnings")).take(8)

        val sourcesArr = obj.optJSONArray("sources") ?: JSONArray()
        val jsonSources = buildList {
            for (i in 0 until sourcesArr.length()) {
                when (val item = sourcesArr.opt(i)) {
                    is JSONObject -> {
                        val url = sanitizeUrl(safeStr(item, "url"))
                        if (url != null) {
                            add(ExternalAiSourceLink(safeStr(item, "title").ifBlank { hostOf(url) }, url))
                        }
                    }
                    is String -> {
                        sanitizeUrl(item)?.let { url -> add(ExternalAiSourceLink(hostOf(url), url)) }
                    }
                }
            }
        }
        val mergedSources = (jsonSources + fallbackUrls).distinctBy { it.url }.take(12)

        if (summary.isBlank() && headline.isBlank() && causes.isEmpty() && checks.isEmpty()) return null
        return ExternalAiParsedResult(
            schema = ExternalAiPromptBuilder.SCHEMA_ID,
            parseFormat = "JSON_V1",
            verdict = verdict,
            headline = headline.ifBlank { summary.substringBefore('.').take(100) },
            summary = summary,
            causes = causes,
            checks = checks,
            parts = parts,
            pidsToLog = pids,
            warnings = warnings,
            mentionedDtcs = allDtcs,
            sources = mergedSources,
            sourceApp = sourceAppHint,
        )
    }

    private fun parseMarkdownFallback(
        text: String,
        queryHint: String,
        vehicleLabel: String,
        allDtcs: List<String>,
        urls: List<ExternalAiSourceLink>,
        sourceAppHint: String,
    ): ExternalAiParsedResult {
        val sections = linkedMapOf<String, MutableList<String>>()
        var current = "overview"
        sections[current] = mutableListOf()
        for (rawLine in text.lines()) {
            val t = rawLine.trim()
            if (t.isEmpty()) continue
            val isHeading = t.startsWith("#") ||
                (t.startsWith("**") && t.endsWith("**") && t.length in 5..60 && !t.contains(". ")) ||
                (t.endsWith(":") && t.length in 4..40 && t.all { it.isLetterOrDigit() || it in " /&-:()" })
            if (isHeading) {
                current = t.trim('#', '*', ':', ' ').lowercase(Locale.US)
                sections.getOrPut(current) { mutableListOf() }
            } else {
                sections.getValue(current).add(t)
            }
        }

        val causes = mutableListOf<ExternalAiFixItem>()
        val checks = mutableListOf<String>()
        val parts = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val pids = mutableListOf<String>()
        val summaryParts = mutableListOf<String>()

        for ((key, lines) in sections) {
            when {
                key.contains("warn") || key.contains("safety") || key.contains("caution") -> {
                    lines.forEach { warnings.add(stripListPrefix(it)) }
                }
                key.contains("cause") || key.contains("fix") || key.contains("repair") || key.contains("solution") || key.contains("recommend") -> {
                    lines.forEach { ln ->
                        val clean = stripListPrefix(ln).replace("**", "").trim()
                        if (clean.length < 4) return@forEach
                        val sepIdx = listOf(" — ", " – ", ": ", " - ").map { clean.indexOf(it) }.filter { it in 3..70 }.minOrNull()
                        val title = if (sepIdx != null) clean.substring(0, sepIdx).trim() else clean.take(72)
                        val expl = if (sepIdx != null) clean.substring(sepIdx).trimStart(' ', '—', '–', ':', '-') else ""
                        causes.add(ExternalAiFixItem(title = title, likelihood = if (causes.isEmpty()) "PRIMARY" else "LIKELY", explanation = expl))
                    }
                }
                key.contains("check") || key.contains("step") || key.contains("test") || key.contains("inspect") -> {
                    lines.forEach { ln ->
                        val clean = stripListPrefix(ln).replace("**", "").trim()
                        if (clean.length >= 4) checks.add(clean)
                    }
                }
                Regex("\\bparts?\\b").containsMatchIn(key) || key.contains("component") -> {
                    lines.flatMap { stripListPrefix(it).split(',') }
                        .map { it.replace("**", "").trim() }
                        .filter { it.length in 2..60 }
                        .forEach { parts.add(it) }
                }
                key.contains("pid") || key.contains("log") || key.contains("monitor") -> {
                    lines.forEach { ln -> pids.add(stripListPrefix(ln).replace("**", "").trim()) }
                }
                key.contains("source") || key.contains("reference") || key.contains("link") -> Unit
                else -> {
                    lines.forEach { ln ->
                        val clean = ln.replace("**", "").trim()
                        if (LIST_PREFIX_REGEX.containsMatchIn(ln) && checks.size < 10 && clean.length in 6..180) {
                            checks.add(stripListPrefix(ln).replace("**", "").trim())
                        } else if (summaryParts.size < 4 && !clean.startsWith("http")) {
                            summaryParts.add(clean)
                        }
                    }
                }
            }
        }

        val summary = summaryParts.joinToString(" ").ifBlank { text.replace(Regex("\\s+"), " ").take(450) }
        val headline = text.lines().firstOrNull { it.trim().length in 8..110 }
            ?.trim()?.trim('#', '*', ' ')
            ?: listOf(vehicleLabel, allDtcs.firstOrNull().orEmpty(), queryHint.take(40))
                .filter { it.isNotBlank() }.joinToString(" · ")
                .ifBlank { "External AI Diagnostic Result" }
        val verdict = parseVerdict("", text)

        return ExternalAiParsedResult(
            schema = ExternalAiPromptBuilder.SCHEMA_ID,
            parseFormat = "MARKDOWN_FALLBACK",
            verdict = verdict,
            headline = headline.take(120),
            summary = summary.take(900),
            causes = causes.take(10),
            checks = checks.distinct().take(10),
            parts = parts.distinct().take(12),
            pidsToLog = pids.distinct().take(10),
            warnings = warnings.distinct().take(6),
            mentionedDtcs = allDtcs,
            sources = urls.take(12),
            sourceApp = sourceAppHint,
        )
    }

    private fun parseVerdict(raw: String, fallbackText: String): ExternalAiVerdict {
        val u = raw.uppercase(Locale.US)
        when {
            "BOX" in u || "STOP" in u || "CRIT" in u || "RED" in u -> return ExternalAiVerdict.BOX_NOW
            "CAUTION" in u || "WARN" in u || "SOON" in u || "YELLOW" in u -> return ExternalAiVerdict.CAUTION
            "OK" in u || "SAFE" in u || "NORMAL" in u || "GREEN" in u -> return ExternalAiVerdict.OK
            "INFO" in u -> return ExternalAiVerdict.INFO
        }
        val lower = fallbackText.lowercase(Locale.US)
        return when {
            listOf("do not drive", "stop driving", "box now", "red flag", "critical", "fire risk", "catastrophic", "flashing mil").any { it in lower } ->
                ExternalAiVerdict.BOX_NOW
            listOf("caution", "short-shift", "inspect soon", "workshop soon", "limp mode", "overheat", "lean mixture", "misfire", "recall").any { it in lower } ->
                ExternalAiVerdict.CAUTION
            listOf("safe to drive", "normal", "minor", "no immediate risk", "low severity").any { it in lower } ->
                ExternalAiVerdict.OK
            else -> ExternalAiVerdict.INFO
        }
    }

    private fun normalizeLikelihood(raw: String): String = when (raw.uppercase(Locale.US).trim()) {
        "PRIMARY", "HIGH", "MOST LIKELY" -> "PRIMARY"
        "CHECK_NEXT", "CHECK NEXT", "LOW", "POSSIBLE" -> "CHECK_NEXT"
        else -> "LIKELY"
    }

    private fun safeStr(obj: JSONObject, key: String): String =
        if (obj.isNull(key)) "" else obj.optString(key, "").trim()

    private fun readStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                if (arr.isNull(i)) continue
                val s = arr.optString(i, "").trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }

    private fun stripListPrefix(line: String): String = LIST_PREFIX_REGEX.replace(line.trim(), "").trim()

    private fun extractUrls(text: String): List<ExternalAiSourceLink> {
        val out = linkedMapOf<String, ExternalAiSourceLink>()
        MARKDOWN_LINK_REGEX.findAll(text).forEach { m ->
            val url = sanitizeUrl(m.groupValues[2]) ?: return@forEach
            val title = m.groupValues[1].trim().ifBlank { hostOf(url) }
            out.putIfAbsent(url, ExternalAiSourceLink(title, url))
        }
        BARE_URL_REGEX.findAll(text).forEach { m ->
            val url = sanitizeUrl(m.value) ?: return@forEach
            out.putIfAbsent(url, ExternalAiSourceLink(hostOf(url), url))
        }
        return out.values.toList()
    }

    private fun sanitizeUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('.', ',', ';', ':', ')', ']', '}')
        return if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            trimmed
        } else null
    }

    private fun hostOf(url: String): String =
        url.substringAfter("://").substringBefore('/').removePrefix("www.").ifBlank { "Source" }
}
