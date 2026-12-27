package com.example.openobd.domain.dtc

import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.AiDiagnosticRequest
import com.example.openobd.domain.ai.AiDiagnosticResult
import com.example.openobd.domain.ai.AiDiagnosticRouter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcRecord

/**
 * Reuses OpenOBD AI's existing [AiDiagnosticRouter] (Gemini / OpenAI / Local MediaPipe Gemma)
 * to upgrade an offline multi-library [MotorsportDtcReport] with grounded AI synthesis.
 * Zero extra network stacks or API key storage — everything stays centralized.
 */
object MotorsportAiEnhancer {

    private val FIX_LINE_REGEX = Regex(
        """^\s*\d+[.)]\s*(?:\[([A-Za-z_ ]+)\]\s*)?(.+?)(?:\s+[—–-]\s+(.+))?$""",
        RegexOption.IGNORE_CASE,
    )

    suspend fun enhance(
        baseReport: MotorsportDtcReport,
        router: AiDiagnosticRouter,
        vehicleProfile: VehicleProfile,
        unitSystem: UnitSystem,
        activeDtcs: List<DtcRecord>,
        snapshot: VehicleHealthSnapshot?,
        onStatus: (String) -> Unit = {},
    ): Pair<MotorsportDtcReport, MotorsportAiState> {
        val req = AiDiagnosticRequest(
            userMessage = baseReport.buildAiPromptText(),
            vehicleProfile = vehicleProfile,
            unitSystem = unitSystem,
            latestSnapshot = snapshot,
            trendSummary = null,
            dtcs = activeDtcs,
            anomalies = emptyList(),
            manualCitations = emptyList(),
            checkOfficialSources = false,
        )
        return when (val result = router.diagnose(req, onStatus)) {
            is AiDiagnosticResult.Success -> {
                val merged = mergeAiResponse(baseReport, result.text, result.backend)
                merged to MotorsportAiState.Success(result.backend)
            }
            is AiDiagnosticResult.SetupRequired -> {
                baseReport to MotorsportAiState.Notice(result.title, result.message)
            }
            is AiDiagnosticResult.Error -> {
                baseReport to MotorsportAiState.Notice("AI Unavailable — Using Offline Libs", result.message)
            }
        }
    }

    /** Pure-Kotlin parser exposed for deterministic JVM unit testing. */
    fun mergeAiResponse(
        base: MotorsportDtcReport,
        aiText: String,
        backend: ActiveAiBackend,
    ): MotorsportDtcReport {
        val trimmed = aiText.trim()
        if (trimmed.isEmpty()) return base

        val sections = parseMarkdownSections(trimmed)
        val headline = sections.entries.firstOrNull { it.key.contains("headline") }?.value?.lines()?.firstOrNull { it.isNotBlank() }
            ?.removePrefix("- ")?.trim()?.take(120).orEmpty()
        val trackTalk = sections.entries.firstOrNull { it.key.contains("plain track talk") || it.key.contains("track talk") }?.value?.trim()
            ?.takeIf { it.isNotBlank() } ?: base.plainMotorsportSummary

        val parsedFixes = sections.entries.firstOrNull { it.key.contains("ranked fix") }?.value?.lines()
            ?.mapNotNull { rawLine ->
                val ln = rawLine.trim()
                if (ln.isEmpty() || (!ln[0].isDigit())) return@mapNotNull null
                val parts = ln.split('|').map { it.trim() }
                val mainMatch = FIX_LINE_REGEX.matchEntire(parts[0]) ?: return@mapNotNull null
                val likelihoodStr = mainMatch.groupValues[1].uppercase(java.util.Locale.US).replace(' ', '_')
                val likelihood = when (likelihoodStr) {
                    "PRIMARY" -> FixLikelihood.PRIMARY
                    "LIKELY" -> FixLikelihood.LIKELY
                    else -> FixLikelihood.CHECK_NEXT
                }
                val title = mainMatch.groupValues[2].trim().trim('`', '*')
                val expl = mainMatch.groupValues[3].trim().ifBlank { "Verify directly against live data." }
                val spec = parts.firstOrNull { it.startsWith("Spec:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim().orEmpty()
                val tools = parts.firstOrNull { it.startsWith("Tools:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim().orEmpty()
                PreciseFixStep(
                    rank = 0,
                    title = title,
                    likelihood = likelihood,
                    motorsportExplanation = expl,
                    targetSpec = spec,
                    toolsNeeded = tools,
                    sourceTag = "AI · ${backend.badgeLabel}",
                )
            }
            ?.mapIndexed { idx, f -> f.copy(rank = idx + 1) }
            .orEmpty()

        val parsedChecks = sections["pit-wall checks"]?.lines()
            ?.map { it.trim() }
            ?.filter { it.startsWith("-") || it.startsWith("*") || it.firstOrNull()?.isDigit() == true }
            ?.map {
                it.replace(Regex("""^(?:[-*]|\d+[.)])\s*(?:\[[ xX]\]\s*)?"""), "").trim()
            }
            ?.filter { it.isNotBlank() }
            ?.take(8)
            .orEmpty()

        val parsedParts = sections["parts to inspect"]?.lines()
            ?.joinToString(",")
            ?.split(',')
            ?.map { it.trim().trim('-', '*', ' ') }
            ?.filter { it.length >= 2 }
            ?.distinct()
            ?.take(10)
            .orEmpty()

        val updatedBadges = base.sourceBadges.filterNot { it.label == "AI" } +
            LocalLibSourceBadge("AI", 1, backend.badgeLabel)

        return base.copy(
            plainMotorsportSummary = trackTalk,
            preciseFixes = if (parsedFixes.isNotEmpty()) parsedFixes else base.preciseFixes,
            pitWallChecklist = if (parsedChecks.isNotEmpty()) parsedChecks else base.pitWallChecklist,
            partsToInspect = if (parsedParts.isNotEmpty()) parsedParts else base.partsToInspect,
            sourceBadges = updatedBadges,
            aiEnhanced = true,
            aiBackend = backend,
            aiHeadline = headline,
            aiRawNote = if (parsedFixes.isEmpty()) trimmed.take(900) else "",
        )
    }

    private fun parseMarkdownSections(text: String): Map<String, String> {
        val map = linkedMapOf<String, StringBuilder>()
        var currentKey: String? = null
        for (line in text.lines()) {
            val t = line.trim()
            if (t.startsWith("##")) {
                currentKey = t.trimStart('#').trim().lowercase(java.util.Locale.US)
                map.getOrPut(currentKey) { StringBuilder() }
            } else if (currentKey != null) {
                map.getValue(currentKey).appendLine(line)
            }
        }
        return map.mapValues { it.value.toString().trim() }
    }
}
