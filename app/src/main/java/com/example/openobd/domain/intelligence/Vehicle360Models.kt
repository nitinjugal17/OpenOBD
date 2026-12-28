package com.example.openobd.domain.intelligence

import com.example.openobd.domain.ai.ExternalAiSavedResult
import com.example.openobd.domain.caruspex.CaruspexEcuAddress
import com.example.openobd.domain.caruspex.CaruspexGeneration
import com.example.openobd.domain.caruspex.CaruspexPidPack
import com.example.openobd.domain.caruspex.CaruspexRecall
import com.example.openobd.domain.caruspex.CaruspexServiceGuide
import com.example.openobd.domain.caruspex.CaruspexTriageItem
import com.example.openobd.domain.caruspex.CaruspexVinDecodeResult
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.honda.HondaSystem
import com.example.openobd.domain.obdb.ObdbCatalogEntry
import com.example.openobd.domain.opendbc.DbcIndexEntry

enum class Vehicle360ToolTarget {
    HONDA_HDS,
    OBDB_BROWSER,
    OPENDBC,
    CARUSPEX_VEHICLES,
    CARUSPEX_DTC_SAFETY,
    CARUSPEX_RECALLS,
    CARUSPEX_ECUS,
    CARUSPEX_SERVICE,
    RACE_ENGINEER_DTC,
    PERF_WALL,
    DYNO,
    DRAG,
    GFORCE,
    EGT,
    ACOUSTICS,
    BATTERY,
    TPMS,
    DPF,
    FULL_SCAN,
    ECU_CONTROLS,
    MANUALS,
    WIRING,
    AI_MECHANIC,
    EXTERNAL_AI,
}

data class SourceCoverageItem(
    val name: String,
    val active: Boolean,
    val hitCount: Int,
    val detail: String,
)

data class Vehicle360ActionItem(
    val priority: String, // URGENT | RECOMMENDED | EXPLORE
    val title: String,
    val detail: String,
    val target: Vehicle360ToolTarget,
    val argument: String = "",
)

data class Vehicle360ObdbPidSummary(
    val repo: String,
    val signalName: String,
    val requestHex: String,
    val unit: String,
)

data class Vehicle360DbcLinkSummary(
    val entry: DbcIndexEntry,
    val sampleMessages: List<String>,
)

data class Vehicle360ToolSnapshot(
    val isObdConnected: Boolean = false,
    val isSimulator: Boolean = false,
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val coolantTempC: Double? = null,
    val voltageV: Double? = null,
    val stftPercent: Double? = null,
    val ltftPercent: Double? = null,
    val mafGramsPerSec: Double? = null,
    val instantLPer100km: Double? = null,
    val anomalyCount: Int = 0,
    val anomalySummary: String = "",
    val dynoPeakWhp: Double? = null,
    val dynoPeakTqNm: Double? = null,
    val dragBestZeroTo100Sec: Double? = null,
    val dragBestQuarterSec: Double? = null,
    val gForcePeakG: Double? = null,
    val egtPeakC: Double? = null,
    val egtBoostPsi: Double? = null,
    val acousticSplDb: Double? = null,
    val acousticFindingsCount: Int = 0,
    val batterySohPct: Double? = null,
    val batteryVerdict: String = "",
    val tpmsAvgPsi: Double? = null,
    val tpmsLowCount: Int = 0,
    val dpfSootPct: Double? = null,
    val dpfAshGrams: Double? = null,
    val fullScanModulesCount: Int = 0,
    val fullScanHealthScore: Int? = null,
)

data class Vehicle360Dossier(
    val generatedAtMs: Long,
    val vehicleLabel: String,
    val makeHint: String,
    val vin: String,
    val vinDecode: CaruspexVinDecodeResult?,
    val generation: CaruspexGeneration?,
    val dlcSocketLocation: String,
    val engineSummary: String,
    val dimensionsSummary: String,
    val overallHealthScore: Int, // 0..100
    val pitWallFlag: PitWallFlag,
    val plainSummary: String,
    val activeDtcCount: Int,
    val triageItems: List<CaruspexTriageItem>,
    val recalls: List<Pair<String, CaruspexRecall>>,
    val doNotDriveRecallCount: Int,
    val ecuAddresses: List<CaruspexEcuAddress>,
    val hondaMatchedSystems: List<HondaSystem>,
    val hondaDtcMatches: List<String>,
    val hondaCanRuleCount: Int,
    val obdbMatches: List<ObdbCatalogEntry>,
    val obdbRecommendedPids: List<Vehicle360ObdbPidSummary>,
    val dbcMatches: List<Vehicle360DbcLinkSummary>,
    val caruspexPidPacks: List<CaruspexPidPack>,
    val serviceGuides: List<CaruspexServiceGuide>,
    val manualQuotes: List<String>,
    val liveToolSnapshot: Vehicle360ToolSnapshot,
    val savedExternalAiCount: Int,
    val latestExternalAiHeadline: String,
    val sourceCoverage: List<SourceCoverageItem>,
    val nextActions: List<Vehicle360ActionItem>,
) {
    /**
     * Compact, grounded cross-library text package injected into External AI prompts so
     * ChatGPT / Perplexity / Claude / Gemini Web / Grok receive full vehicle context
     * even when the user has zero API keys or local models configured.
     */
    fun buildExternalAiContextBlock(focusDtc: String = ""): String = buildString {
        appendLine("Health Score: $overallHealthScore/100 · Status: ${pitWallFlag.label}")
        if (generation != null) {
            appendLine("Generation: ${generation.displayTitle} (${generation.yearSpan}) · Bus: ${generation.busLabel} · Connector: ${generation.connectorLabel} · Tool: ${generation.toolHint}")
        }
        if (vinDecode != null && vinDecode.manufacturer.isNotBlank()) {
            appendLine("VIN Decode: ${vinDecode.manufacturer} · Country: ${vinDecode.country} · MY: ${vinDecode.modelYear ?: "?"} · ValidCheck: ${vinDecode.checkDigitValid ?: "n/a"}")
        }
        if (engineSummary.isNotBlank()) appendLine("Engine(s): $engineSummary")
        if (dimensionsSummary.isNotBlank()) appendLine("Specs: $dimensionsSummary")
        if (dlcSocketLocation.isNotBlank()) appendLine("OBD DLC Socket: $dlcSocketLocation")

        if (triageItems.isNotEmpty()) {
            appendLine("Active DTC Triage (${triageItems.size}):")
            triageItems.take(8).forEach {
                appendLine("  - ${it.code} [${it.bucket.label}, sev ${it.severity}] ${it.description} (${it.costLabel})")
            }
        } else if (focusDtc.isNotBlank()) {
            appendLine("Focus DTC: $focusDtc")
        }

        if (hondaDtcMatches.isNotEmpty()) {
            appendLine("Honda HDS 36K Hits: ${hondaDtcMatches.take(3).joinToString(" | ")}")
        }
        if (recalls.isNotEmpty()) {
            appendLine("Matched Official Recalls (${recalls.size}, $doNotDriveRecallCount DO NOT DRIVE):")
            recalls.take(3).forEach { (_, r) ->
                appendLine("  - ${r.authorityLabel} ${r.number} (${r.date}): ${r.text.take(120)}")
            }
        }

        val t = liveToolSnapshot
        val liveParts = buildList {
            t.rpm?.let { add("RPM=${it.toInt()}") }
            t.speedKmh?.let { add("Speed=${it.toInt()}km/h") }
            t.coolantTempC?.let { add("ECT=${it.toInt()}°C") }
            t.voltageV?.let { add("Volt=${String.format(java.util.Locale.US, "%.2fV", it)}") }
            t.stftPercent?.let { add("STFT=${String.format(java.util.Locale.US, "%+.1f%%", it)}") }
            t.ltftPercent?.let { add("LTFT=${String.format(java.util.Locale.US, "%+.1f%%", it)}") }
            t.mafGramsPerSec?.let { add("MAF=${String.format(java.util.Locale.US, "%.1fg/s", it)}") }
            t.instantLPer100km?.let { add("Fuel=${String.format(java.util.Locale.US, "%.1fL/100km", it)}") }
        }
        if (liveParts.isNotEmpty()) appendLine("Live OBD: ${liveParts.joinToString(", ")}")
        if (t.anomalySummary.isNotBlank()) appendLine("Live Anomalies (${t.anomalyCount}): ${t.anomalySummary}")

        val perfParts = buildList {
            t.dynoPeakWhp?.let { add("DynoPk=${it.toInt()}WHP") }
            t.dragBestZeroTo100Sec?.let { add("0-100=${String.format(java.util.Locale.US, "%.2fs", it)}") }
            t.gForcePeakG?.let { add("PeakG=${String.format(java.util.Locale.US, "%.2fG", it)}") }
            t.egtPeakC?.let { add("EGT=${it.toInt()}°C") }
            t.egtBoostPsi?.let { add("Boost=${String.format(java.util.Locale.US, "%+.1fpsi", it)}") }
            t.acousticSplDb?.let { add("NVH=${String.format(java.util.Locale.US, "%.1fdB", it)}") }
            t.batterySohPct?.let { add("BattSOH=${it.toInt()}%(${t.batteryVerdict})") }
            t.tpmsAvgPsi?.let { add("TPMS=${String.format(java.util.Locale.US, "%.1fpsi", it)} low=${t.tpmsLowCount}") }
            t.dpfSootPct?.let { add("DPF=${it.toInt()}%soot/${t.dpfAshGrams?.toInt() ?: 0}g") }
        }
        if (perfParts.isNotEmpty()) appendLine("Workshop & Perf Telemetry: ${perfParts.joinToString(", ")}")

        if (obdbMatches.isNotEmpty()) {
            appendLine("OBDb Repos: ${obdbMatches.take(3).joinToString(", ") { it.repo }}")
        }
        if (obdbRecommendedPids.isNotEmpty()) {
            appendLine("OBDb PIDs: ${obdbRecommendedPids.take(4).joinToString(", ") { "${it.signalName}[${it.requestHex}]" }}")
        }
        if (dbcMatches.isNotEmpty()) {
            appendLine("opendbc CAN: ${dbcMatches.take(2).joinToString(", ") { "${it.entry.name} (${it.entry.msgCount} msgs)" }}")
        }
        if (ecuAddresses.isNotEmpty()) {
            appendLine("Brand UDS ECUs (${ecuAddresses.size}): ${ecuAddresses.take(5).joinToString(", ") { "${it.name}(${it.requestHex})" }}")
        }
        if (manualQuotes.isNotEmpty()) {
            appendLine("User Manual Excerpts: ${manualQuotes.take(2).joinToString(" | ").take(500)}")
        }
    }.trimEnd()
}

data class Vehicle360BundleInput(
    val vehicleLabel: String,
    val vin: String = "",
    val activeDtcs: List<com.example.openobd.domain.obd.DtcRecord> = emptyList(),
    val isMilFlashing: Boolean = false,
    val hasRedWarningLight: Boolean = false,
    val manualChunks: List<com.example.openobd.domain.manual.ManualChunkItem> = emptyList(),
    val liveToolSnapshot: Vehicle360ToolSnapshot = Vehicle360ToolSnapshot(),
    val savedExternalAi: List<ExternalAiSavedResult> = emptyList(),
)
