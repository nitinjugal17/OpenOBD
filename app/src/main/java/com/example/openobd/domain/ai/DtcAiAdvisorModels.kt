package com.example.openobd.domain.ai

import com.example.openobd.domain.obd.DtcCodeStructure
import com.example.openobd.domain.obd.DtcEntry
import com.example.openobd.domain.obd.DtcManufacturer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

data class DtcRepairCostEstimate(
    val diyLowUsd: Int,
    val diyHighUsd: Int,
    val shopLowUsd: Int,
    val shopHighUsd: Int,
    val partsBreakdown: String,
    val laborHours: String,
) {
    fun formatDiyRange(): String = "$${formatNumber(diyLowUsd)} – $${formatNumber(diyHighUsd)}"
    fun formatShopRange(): String = "$${formatNumber(shopLowUsd)} – $${formatNumber(shopHighUsd)}"

    private fun formatNumber(value: Int): String = String.format(Locale.US, "%,d", value.coerceAtLeast(0))
}

data class DtcAiRepairAdvice(
    val code: String,
    val plainEnglishSummary: String,
    val urgencyLabel: String,
    val urgencyLevel: DtcUrgencyLevel,
    val repairSuggestions: List<String>,
    val diyTip: String,
    val costEstimate: DtcRepairCostEstimate,
    val backend: ActiveAiBackend,
    val generatedAtMs: Long = System.currentTimeMillis(),
    val disclaimer: String = "Estimated USD costs vary by vehicle trim, region, and shop labor rates.",
) {
    fun formatSummaryText(): String = buildString {
        appendLine("AI Repair & Cost Guide ($code · ${backend.badgeLabel})")
        appendLine("Urgency: $urgencyLabel")
        appendLine(plainEnglishSummary)
        appendLine("DIY Parts Est.: ${costEstimate.formatDiyRange()}")
        appendLine("Shop Est. (Parts + Labor): ${costEstimate.formatShopRange()} (${costEstimate.laborHours})")
        if (costEstimate.partsBreakdown.isNotBlank()) {
            appendLine("Typical Parts: ${costEstimate.partsBreakdown}")
        }
        if (repairSuggestions.isNotEmpty()) {
            appendLine("Recommended Repairs:")
            repairSuggestions.forEachIndexed { idx, s -> appendLine("${idx + 1}. $s") }
        }
        if (diyTip.isNotBlank()) {
            appendLine("DIY Tip: $diyTip")
        }
        append(disclaimer)
    }
}

enum class DtcUrgencyLevel {
    LOW,
    MODERATE,
    URGENT,
}

sealed interface DtcAiAdvisorState {
    data object Idle : DtcAiAdvisorState
    data class Loading(val statusText: String) : DtcAiAdvisorState
    data class Success(val advice: DtcAiRepairAdvice) : DtcAiAdvisorState
    data class SetupRequired(val title: String, val message: String) : DtcAiAdvisorState
    data class Error(val message: String) : DtcAiAdvisorState
}

data class DtcAiLookupContext(
    val cacheKey: String,
    val code: String,
    val title: String,
    val description: String,
    val system: String,
    val manufacturerLabel: String,
    val vehicleLabel: String,
) {
    companion object {
        fun fromEntry(entry: DtcEntry, vehicleLabel: String): DtcAiLookupContext = DtcAiLookupContext(
            cacheKey = "${entry.code.uppercase(Locale.US)}:${entry.manufacturer.name}",
            code = entry.code.uppercase(Locale.US),
            title = entry.title,
            description = entry.description,
            system = entry.system,
            manufacturerLabel = if (entry.manufacturer == DtcManufacturer.GENERIC) {
                "Generic (SAE J2012)"
            } else {
                entry.manufacturer.displayName
            },
            vehicleLabel = vehicleLabel,
        )

        fun fromStructure(structure: DtcCodeStructure, vehicleLabel: String): DtcAiLookupContext = DtcAiLookupContext(
            cacheKey = "${structure.normalizedCode}:STRUCTURE",
            code = structure.normalizedCode,
            title = "Uncatalogued ${structure.scope.shortLabel} Code",
            description = "${structure.categoryLabel}; ${structure.scopeExplanation}; subsystem: ${structure.subsystemLabel}",
            system = structure.subsystemLabel,
            manufacturerLabel = structure.scope.label,
            vehicleLabel = vehicleLabel,
        )
    }
}

object DtcAiAdvisorParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    const val SYSTEM_INSTRUCTION: String = """
You are an ASE-certified master automotive technician translating OBD-II and OEM diagnostic trouble codes into friendly, plain-English guidance for everyday drivers and DIY mechanics.

Respond ONLY with a single valid JSON object (no markdown fences, no extra prose) matching this exact schema:
{
  "plainEnglishSummary": "2-3 clear sentences explaining what broke in everyday language and how it feels while driving.",
  "urgencyLevel": "LOW | MODERATE | URGENT",
  "urgencyLabel": "Short label like Safe short-term, Schedule soon, or Stop driving",
  "repairSuggestions": [
    "Actionable fix #1 ordered from most likely / cheapest check first",
    "Actionable fix #2",
    "Actionable fix #3"
  ],
  "diyTip": "1 concise sentence on whether a DIYer can safely inspect/fix this and the key pitfall to avoid.",
  "diyLowUsd": 25,
  "diyHighUsd": 120,
  "shopLowUsd": 150,
  "shopHighUsd": 420,
  "partsBreakdown": "Short summary of likely parts (e.g., MAF cleaner, intake boot, or O2 sensor)",
  "laborHours": "e.g., 0.5–1.5 hrs"
}

Keep cost ranges realistic in USD for typical passenger cars. Never invent exact dealer quotes.
"""

    fun buildPrompt(ctx: DtcAiLookupContext): String = buildString {
        appendLine("Diagnostic Trouble Code: ${ctx.code}")
        appendLine("Title: ${ctx.title}")
        appendLine("Scope / Make: ${ctx.manufacturerLabel}")
        appendLine("System: ${ctx.system}")
        appendLine("Known definition: ${ctx.description}")
        if (ctx.vehicleLabel.isNotBlank() && ctx.vehicleLabel != "Vehicle") {
            appendLine("Driver's Vehicle: ${ctx.vehicleLabel}")
        }
        append("Return the plain-English repair suggestions and estimated USD repair cost breakdown JSON.")
    }

    fun parseAdviceResponse(
        rawResponse: String,
        code: String,
        backend: ActiveAiBackend,
    ): DtcAiRepairAdvice? {
        val cleaned = rawResponse.trim()
        if (cleaned.isEmpty()) return null

        val jsonCandidate = extractJsonObject(cleaned)
        if (jsonCandidate != null) {
            val parsed = runCatching {
                val obj = json.parseToJsonElement(jsonCandidate).jsonObject
                val summary = obj["plainEnglishSummary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (summary.isBlank()) return@runCatching null

                val urgencyRaw = obj["urgencyLevel"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase(Locale.US)
                val urgencyLevel = when (urgencyRaw) {
                    "URGENT", "CRITICAL", "HIGH" -> DtcUrgencyLevel.URGENT
                    "LOW", "INFO" -> DtcUrgencyLevel.LOW
                    else -> DtcUrgencyLevel.MODERATE
                }
                val urgencyLabel = obj["urgencyLabel"]?.jsonPrimitive?.contentOrNull?.trim()
                    .takeUnless { it.isNullOrBlank() }
                    ?: when (urgencyLevel) {
                        DtcUrgencyLevel.URGENT -> "Inspect promptly"
                        DtcUrgencyLevel.LOW -> "Low urgency"
                        DtcUrgencyLevel.MODERATE -> "Schedule soon"
                    }

                val suggestions = obj["repairSuggestions"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                    ?.filter { it.isNotBlank() }
                    ?.take(6)
                    .orEmpty()

                val diyTip = obj["diyTip"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

                val rawDiyLow = obj["diyLowUsd"]?.jsonPrimitive?.intOrNull ?: 0
                val rawDiyHigh = obj["diyHighUsd"]?.jsonPrimitive?.intOrNull ?: rawDiyLow
                val rawShopLow = obj["shopLowUsd"]?.jsonPrimitive?.intOrNull ?: rawDiyLow
                val rawShopHigh = obj["shopHighUsd"]?.jsonPrimitive?.intOrNull ?: rawShopLow

                val diyLow = rawDiyLow.coerceAtLeast(0)
                val diyHigh = rawDiyHigh.coerceAtLeast(diyLow)
                val shopLow = rawShopLow.coerceAtLeast(0)
                val shopHigh = rawShopHigh.coerceAtLeast(shopLow)

                val partsBreakdown = obj["partsBreakdown"]?.jsonPrimitive?.contentOrNull?.trim()
                    .takeUnless { it.isNullOrBlank() } ?: "Parts vary by diagnosed root cause"
                val laborHours = obj["laborHours"]?.jsonPrimitive?.contentOrNull?.trim()
                    .takeUnless { it.isNullOrBlank() } ?: "0.5–2.0 hrs"

                DtcAiRepairAdvice(
                    code = code.uppercase(Locale.US),
                    plainEnglishSummary = summary,
                    urgencyLabel = urgencyLabel,
                    urgencyLevel = urgencyLevel,
                    repairSuggestions = suggestions,
                    diyTip = diyTip,
                    costEstimate = DtcRepairCostEstimate(
                        diyLowUsd = diyLow,
                        diyHighUsd = diyHigh,
                        shopLowUsd = shopLow,
                        shopHighUsd = shopHigh,
                        partsBreakdown = partsBreakdown,
                        laborHours = laborHours,
                    ),
                    backend = backend,
                )
            }.getOrNull()
            if (parsed != null) return parsed
        }

        // Fallback if a local model returned plain text prose instead of strict JSON
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() }
        val bulletSuggestions = lines
            .filter { it.startsWith("-") || it.startsWith("•") || Regex("^\\d+[.)]").containsMatchIn(it) }
            .map { it.replace(Regex("^([-•*]|\\d+[.)])\\s*"), "").trim() }
            .filter { it.length > 6 }
            .take(5)

        val prose = lines.filterNot { it.startsWith("-") || it.startsWith("•") }.joinToString(" ").take(360)
        return DtcAiRepairAdvice(
            code = code.uppercase(Locale.US),
            plainEnglishSummary = prose.ifBlank { cleaned.take(360) },
            urgencyLabel = "Review details",
            urgencyLevel = DtcUrgencyLevel.MODERATE,
            repairSuggestions = bulletSuggestions,
            diyTip = "Verify wiring, fuses, and live sensor readings before ordering parts.",
            costEstimate = DtcRepairCostEstimate(
                diyLowUsd = 20,
                diyHighUsd = 200,
                shopLowUsd = 150,
                shopHighUsd = 650,
                partsBreakdown = "Estimated range — use Cloud Gemini for structured cost breakdown",
                laborHours = "Varies",
            ),
            backend = backend,
        )
    }

    private fun extractJsonObject(text: String): String? {
        val unfenced = text
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return unfenced.substring(start, end + 1)
    }
}
