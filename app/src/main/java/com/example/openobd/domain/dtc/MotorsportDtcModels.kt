package com.example.openobd.domain.dtc

import com.example.openobd.domain.ai.ActiveAiBackend

enum class PitWallFlag(
    val label: String,
    val radioCall: String,
    val trackRule: String,
) {
    BOX_NOW(
        label = "RED FLAG · BOX NOW",
        radioCall = "Box this lap — protect the hardware.",
        trackRule = "Shut down or idle off-line immediately. No full throttle.",
    ),
    CAUTION_LIMP(
        label = "YELLOW · SHORT-SHIFT",
        radioCall = "Ease off boost, short-shift, bring it to the pits.",
        trackRule = "Drive gently off-pace to diagnose before pushing again.",
    ),
    STAY_OUT(
        label = "GREEN · LOG & FINISH",
        radioCall = "Keep circulating gently and log the channel.",
        trackRule = "Safe to return to paddock; inspect at next service stop.",
    ),
}

enum class FixLikelihood(val label: String) {
    PRIMARY("PRIMARY"),
    LIKELY("LIKELY"),
    CHECK_NEXT("CHECK NEXT"),
}

data class PreciseFixStep(
    val rank: Int,
    val title: String,
    val likelihood: FixLikelihood,
    val motorsportExplanation: String,
    val targetSpec: String,
    val toolsNeeded: String,
    val sourceTag: String,
)

data class LocalLibSourceBadge(
    val label: String,
    val hitCount: Int,
    val detail: String,
)

data class RelatedObdbPid(
    val repo: String,
    val signalName: String,
    val requestHex: String,
    val unit: String,
)

data class RelatedDbcMessage(
    val dbcName: String,
    val addressHex: String,
    val messageName: String,
    val signalPreview: String,
)

data class MotorsportDtcReport(
    val code: String,
    val vehicleLabel: String,
    val officialTitle: String,
    val systemLabel: String,
    val flag: PitWallFlag,
    val severityScore: Int, // 0..4
    val isMilFlashing: Boolean,
    val hasRedWarningLight: Boolean,
    val plainMotorsportSummary: String,
    val trackImpact: String,
    val correlationNotes: List<String>,
    val telemetryEvidence: List<String>,
    val preciseFixes: List<PreciseFixStep>,
    val pitWallChecklist: List<String>,
    val partsToInspect: List<String>,
    val estimatedCostLabel: String,
    val socketLocationHint: String,
    val hondaHdsSummary: String,
    val hondaHdsHelpExcerpt: String,
    val caruspexWarningNote: String,
    val relatedRecallSummary: String,
    val relatedObdbPids: List<RelatedObdbPid>,
    val relatedDbcMessages: List<RelatedDbcMessage>,
    val manualQuotes: List<String>,
    val sourceBadges: List<LocalLibSourceBadge>,
    val aiEnhanced: Boolean = false,
    val aiBackend: ActiveAiBackend = ActiveAiBackend.UNAVAILABLE,
    val aiHeadline: String = "",
    val aiRawNote: String = "",
) {
    fun buildShareReport(): String = buildString {
        appendLine("OPENOBD AI · RACE ENGINEER DTC REPORT")
        appendLine("Code: $code — $officialTitle")
        if (vehicleLabel.isNotBlank()) appendLine("Vehicle: $vehicleLabel")
        appendLine("Verdict: ${flag.label} — ${flag.radioCall}")
        appendLine("Est. Cost: $estimatedCostLabel")
        appendLine()
        appendLine("PLAIN TRACK TALK:")
        appendLine(plainMotorsportSummary)
        if (correlationNotes.isNotEmpty()) {
            appendLine()
            appendLine("ACTIVE CODE CORRELATION:")
            correlationNotes.forEach { appendLine("• $it") }
        }
        if (telemetryEvidence.isNotEmpty()) {
            appendLine()
            appendLine("LIVE TELEMETRY CHECK:")
            telemetryEvidence.forEach { appendLine("• $it") }
        }
        appendLine()
        appendLine("RANKED PRECISE FIXES:")
        preciseFixes.forEach { fix ->
            appendLine("${fix.rank}. [${fix.likelihood.label}] ${fix.title} (${fix.sourceTag})")
            appendLine("   ${fix.motorsportExplanation}")
            if (fix.targetSpec.isNotBlank()) appendLine("   Spec: ${fix.targetSpec}")
        }
        if (pitWallChecklist.isNotEmpty()) {
            appendLine()
            appendLine("PIT-WALL CHECKLIST:")
            pitWallChecklist.forEachIndexed { idx, s -> appendLine("${idx + 1}. [ ] $s") }
        }
        if (relatedObdbPids.isNotEmpty()) {
            appendLine()
            appendLine("OBDb PIDs to Log: " + relatedObdbPids.joinToString(", ") { "${it.signalName} (${it.requestHex})" })
        }
        if (relatedDbcMessages.isNotEmpty()) {
            appendLine("opendbc CAN IDs: " + relatedDbcMessages.joinToString(", ") { "${it.addressHex} ${it.messageName}" })
        }
        if (socketLocationHint.isNotBlank()) {
            appendLine("DLC Socket: $socketLocationHint")
        }
        if (aiEnhanced) {
            appendLine("AI Synthesis: ${aiBackend.badgeLabel}")
        }
    }.trimEnd()

    fun buildAiPromptText(): String = buildString {
        appendLine("You are a veteran motorsport race engineer speaking over pit radio in crisp, plain track terminology.")
        appendLine("Analyze DTC $code ($officialTitle) for ${vehicleLabel.ifBlank { "an unspecified vehicle" }}.")
        appendLine("Current pit-wall flag from offline libs: ${flag.label} (MIL flashing=$isMilFlashing, red lamp=$hasRedWarningLight).")
        appendLine()
        appendLine("=== VERIFIED LOCAL LIBRARY EVIDENCE ===")
        appendLine("System: $systemLabel · Offline Cost Class: $estimatedCostLabel")
        appendLine("Offline Track Summary: $plainMotorsportSummary")
        if (caruspexWarningNote.isNotBlank()) appendLine("Caruspex Safety Note: $caruspexWarningNote")
        if (hondaHdsSummary.isNotBlank()) appendLine("Honda HDS Match: $hondaHdsSummary")
        if (hondaHdsHelpExcerpt.isNotBlank()) appendLine("Honda HDS Repair Help: ${hondaHdsHelpExcerpt.take(800)}")
        if (relatedRecallSummary.isNotBlank()) appendLine("Recall Check: $relatedRecallSummary")
        if (socketLocationHint.isNotBlank()) appendLine("OBD Socket: $socketLocationHint")
        if (correlationNotes.isNotEmpty()) appendLine("Correlated Active DTCs: ${correlationNotes.joinToString(" | ")}")
        if (telemetryEvidence.isNotEmpty()) appendLine("Live Telemetry: ${telemetryEvidence.joinToString(" | ")}")
        if (relatedObdbPids.isNotEmpty()) appendLine("OBDb PIDs: ${relatedObdbPids.joinToString(", ") { "${it.signalName} [${it.requestHex}]" }}")
        if (relatedDbcMessages.isNotEmpty()) appendLine("opendbc CAN Frames: ${relatedDbcMessages.joinToString(", ") { "${it.addressHex} ${it.messageName}" }}")
        if (manualQuotes.isNotEmpty()) appendLine("Manual PDF Excerpts: ${manualQuotes.joinToString(" | ").take(700)}")
        appendLine()
        appendLine("Respond using these exact markdown headings (concise, plain motorsport language, NO generic filler):")
        appendLine("## Headline")
        appendLine("One punchy pit-radio headline (max 12 words).")
        appendLine("## Plain Track Talk")
        appendLine("2-3 sentences translating what broke in race-engineer plain English and what risks detonation, overheating, braking, or lap loss.")
        appendLine("## Ranked Fixes")
        appendLine("3 to 5 numbered items formatted strictly as: `1. [PRIMARY|LIKELY|CHECK_NEXT] Fix title — explanation | Spec: target spec | Tools: tools`.")
        appendLine("## Pit-Wall Checks")
        appendLine("3 to 5 quick checkbox steps: `- [ ] step`.")
        appendLine("## Parts to Inspect")
        appendLine("Comma-separated list of concrete parts/connectors/seals.")
    }.trimEnd()
}

sealed class MotorsportAiState {
    data object Idle : MotorsportAiState()
    data class Loading(val status: String) : MotorsportAiState()
    data class Success(val backend: ActiveAiBackend) : MotorsportAiState()
    data class Notice(val title: String, val message: String) : MotorsportAiState()
}
