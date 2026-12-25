package com.example.openobd.domain.intelligence

import com.example.openobd.domain.ai.ExternalAiSavedResult
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.ObdBatterySnapshot
import com.example.openobd.domain.battery.SavedBatteryTest
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.EcuScanProfile
import com.example.openobd.domain.obd.FullVehicleScanReport
import com.example.openobd.domain.pro.CanFrame
import com.example.openobd.domain.tpms.TpmsUiState
import com.example.openobd.domain.wiring.WiringCheckReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagStageStatus(val label: String) {
    QUEUED("QUEUED"),
    RUNNING("RUNNING"),
    PASS("PASS"),
    WARN("WARN"),
    FAIL("FAIL"),
    INFO("INFO"),
    SKIPPED("SKIPPED"),
}

enum class DiagStageCategory(val label: String) {
    CORE("Core / OBD"),
    LIBRARY("Libs (UDS/HDS/OBDb/DBC)"),
    HARDWARE("Hardware (Wiring/TPMS/Batt)"),
    PERFORMANCE("Perf / NVH / AI"),
}

enum class DiagStageId(
    val order: Int,
    val title: String,
    val shortBadge: String,
    val category: DiagStageCategory,
    val defaultTarget: Vehicle360ToolTarget,
) {
    IDENTITY_VIN(1, "Vehicle Identity, VIN & Profile", "VIN", DiagStageCategory.CORE, Vehicle360ToolTarget.CARUSPEX_VEHICLES),
    OBD_LIVE_DTC(2, "OBD-II Live Telemetry & DTCs", "OBD-II", DiagStageCategory.CORE, Vehicle360ToolTarget.RACE_ENGINEER_DTC),
    UDS_MULTI_ECU(3, "Multi-ECU UDS & Kali Companion", "UDS", DiagStageCategory.LIBRARY, Vehicle360ToolTarget.FULL_SCAN),
    HONDA_HDS(4, "Honda / Acura HDS 36K Suite", "HDS", DiagStageCategory.LIBRARY, Vehicle360ToolTarget.HONDA_HDS),
    OBDB_SIGNALS(5, "OBDb Live v3 Signalsets", "OBDb", DiagStageCategory.LIBRARY, Vehicle360ToolTarget.OBDB_BROWSER),
    OPENDBC_CAN(6, "opendbc Passive CAN Decode", "DBC", DiagStageCategory.LIBRARY, Vehicle360ToolTarget.OPENDBC),
    CARUSPEX_INTEL(7, "Caruspex Recalls, Triage & Service", "CPX", DiagStageCategory.LIBRARY, Vehicle360ToolTarget.CARUSPEX_RECALLS),
    DPF_EMISSIONS(8, "DPF & Aftertreatment Health", "DPF", DiagStageCategory.HARDWARE, Vehicle360ToolTarget.DPF),
    BATTERY_ELECTRICAL(9, "Battery, Starter & Alternator", "BATT", DiagStageCategory.HARDWARE, Vehicle360ToolTarget.BATTERY),
    TPMS_PRESSURE(10, "TPMS & Tire Load Physics", "TPMS", DiagStageCategory.HARDWARE, Vehicle360ToolTarget.TPMS),
    PERF_EGT_THERMAL(11, "Dyno, Drag, G-G & EGT / Turbine", "EGT", DiagStageCategory.PERFORMANCE, Vehicle360ToolTarget.PERF_WALL),
    ACOUSTICS_NVH(12, "Acoustics & NVH Fault Scan", "NVH", DiagStageCategory.PERFORMANCE, Vehicle360ToolTarget.ACOUSTICS),
    WIRING_CONTINUITY(13, "Wiring, J1962 Pinout & 5V Rail", "WIRE", DiagStageCategory.HARDWARE, Vehicle360ToolTarget.WIRING),
    SYNTHESIS_RAG_AI(14, "Manuals RAG, Race Engineer & AI", "AI/RAG", DiagStageCategory.PERFORMANCE, Vehicle360ToolTarget.EXTERNAL_AI),
}

data class OneClickStageResult(
    val id: DiagStageId,
    val status: DiagStageStatus = DiagStageStatus.QUEUED,
    val headline: String = "Waiting in queue",
    val detailLines: List<String> = emptyList(),
    val durationMs: Long = 0L,
    val jumpTarget: Vehicle360ToolTarget = id.defaultTarget,
    val jumpArg: String = "",
    val jumpLabel: String = "Inspect",
)

data class OneClickActionItem(
    val priority: String, // URGENT | WARN | RECOMMENDED | INFO
    val title: String,
    val detail: String,
    val stageId: DiagStageId,
    val jumpTarget: Vehicle360ToolTarget,
    val jumpArg: String = "",
)

data class OneClickDiagnosisInput(
    val vehicleProfile: VehicleProfile = VehicleProfile(),
    val isObdConnected: Boolean = false,
    val isSimulator: Boolean = false,
    val protocolName: String = "AUTO",
    val supportedPids: Set<Int> = emptySet(),
    val currentSnapshot: VehicleHealthSnapshot? = null,
    val currentDtcs: List<DtcRecord> = emptyList(),
    val currentEcuInfo: EcuDeepInfo? = null,
    val currentFullScanReport: FullVehicleScanReport? = null,
    val selectedScanProfile: EcuScanProfile? = null,
    val currentDpfSnapshot: DpfSnapshot? = null,
    val latestBatteryTest: SavedBatteryTest? = null,
    val obdBatterySnapshot: ObdBatterySnapshot? = null,
    val tpmsUiState: TpmsUiState = TpmsUiState(),
    val egtUiState: EgtMonitorUiState = EgtMonitorUiState(),
    val egtFuelType: EgtFuelType = EgtFuelType.GASOLINE,
    val dynoPeakWhp: Double? = null,
    val dynoPeakTqNm: Double? = null,
    val dragBestZeroTo100Sec: Double? = null,
    val dragBestQuarterSec: Double? = null,
    val gForcePeakG: Double? = null,
    val acousticSplDb: Double? = null,
    val acousticDomFreqHz: Double? = null,
    val acousticZoneCount: Int = 0,
    val acousticFindings: List<com.example.openobd.domain.acoustics.AcousticFaultFinding> = emptyList(),
    val savedDmmValues: Map<String, Double> = emptyMap(),
    val continuityStepReadings: Map<String, Double> = emptyMap(),
    val continuityBranchReadings: Map<String, Double> = emptyMap(),
    val capturedCanFrames: List<CanFrame> = emptyList(),
    val manualChunks: List<ManualChunkItem> = emptyList(),
    val savedExternalAiResults: List<ExternalAiSavedResult> = emptyList(),
    val anomalyTitles: List<String> = emptyList(),
    val isMilFlashing: Boolean = false,
    val hasRedWarningLight: Boolean = false,
)

data class OneClickDiagnosisReport(
    val startedAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null,
    val isRunning: Boolean = false,
    val progressFraction: Float = 0f,
    val currentStageTitle: String = "",
    val vehicleLabel: String = "Vehicle",
    val vin: String = "",
    val scanProfile: EcuScanProfile = EcuScanProfile.STANDARD_ISO,
    val isObdConnected: Boolean = false,
    val isSimulator: Boolean = false,
    val masterScore: Int = 100,
    val pitWallFlag: PitWallFlag = PitWallFlag.STAY_OUT,
    val plainSummary: String = "",
    val stages: List<OneClickStageResult> = DiagStageId.entries.map { OneClickStageResult(id = it) },
    val topActions: List<OneClickActionItem> = emptyList(),
    val wiringSummary: String = "",
    val wiringReport: WiringCheckReport? = null,
    val tpmsSummary: String = "",
    val batterySummary: String = "",
    val dpfSummary: String = "",
    val canDecodedCount: Int = 0,
    val canIsPreview: Boolean = false,
    val obdbReadSummary: String = "",
    val hondaSummary: String = "",
    val udsSummary: String = "",
    val manualQuotes: List<String> = emptyList(),
    val raceEngineerVerdict: String = "",
    val matchedDtcCodes: List<String> = emptyList(),
    val recallCount: Int = 0,
    val doNotDriveRecallCount: Int = 0,
    val refreshedEcuInfo: EcuDeepInfo? = null,
    val refreshedDtcs: List<DtcRecord>? = null,
    val refreshedFullScanReport: FullVehicleScanReport? = null,
    val refreshedDpfSnapshot: DpfSnapshot? = null,
) {
    val completedCount: Int
        get() = stages.count { it.status != DiagStageStatus.QUEUED && it.status != DiagStageStatus.RUNNING }

    val passCount: Int get() = stages.count { it.status == DiagStageStatus.PASS }
    val warnCount: Int get() = stages.count { it.status == DiagStageStatus.WARN }
    val failCount: Int get() = stages.count { it.status == DiagStageStatus.FAIL }
    val infoCount: Int get() = stages.count { it.status == DiagStageStatus.INFO }
    val skippedCount: Int get() = stages.count { it.status == DiagStageStatus.SKIPPED }

    val durationSec: Double
        get() = completedAtMs?.let { ((it - startedAtMs) / 1000.0).coerceAtLeast(0.0) } ?: 0.0

    fun buildShareReport(): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(completedAtMs ?: startedAtMs))
        return buildString {
            appendLine("=== OPENOBD AI · ONE-CLICK 14-STAGE MASTER DIAGNOSIS ===")
            appendLine("Vehicle : $vehicleLabel")
            if (vin.isNotBlank()) appendLine("VIN     : $vin")
            appendLine("Date    : $dateStr")
            appendLine("Mode    : ${if (isSimulator) "SIMULATOR" else if (isObdConnected) "LIVE OBD" else "OFFLINE ALL-LIBS"}")
            appendLine("Profile : ${scanProfile.label}")
            appendLine("Score   : $masterScore / 100 · ${pitWallFlag.label}")
            appendLine("Counts  : Pass $passCount | Warn $warnCount | Fail $failCount | Info $infoCount | Skip $skippedCount")
            if (plainSummary.isNotBlank()) {
                appendLine()
                appendLine(plainSummary)
            }
            if (topActions.isNotEmpty()) {
                appendLine()
                appendLine("--- PRIORITIZED ACTION PLAN ---")
                topActions.forEachIndexed { idx, a ->
                    appendLine("${idx + 1}. [${a.priority}] ${a.title}")
                    if (a.detail.isNotBlank()) appendLine("   ${a.detail}")
                }
            }
            appendLine()
            appendLine("--- 14-STAGE EVIDENCE ---")
            stages.forEach { st ->
                appendLine("[${st.id.order}/14] ${st.id.title}: ${st.status.label} (${st.durationMs} ms)")
                appendLine("  ${st.headline}")
                st.detailLines.take(5).forEach { ln -> appendLine("   • $ln") }
            }
        }.trimEnd()
    }

    /**
     * Compact grounded 14-stage dossier fed straight into External AI (ChatGPT, Claude,
     * Perplexity, Gemini Web, Grok) with zero API key needed.
     */
    fun buildExternalAiContextBlock(): String = buildString {
        appendLine("One-Click Master Diagnosis: $masterScore/100 · ${pitWallFlag.label}")
        appendLine("Vehicle: $vehicleLabel · Profile: ${scanProfile.label} · Mode: ${if (isSimulator) "SIMULATOR" else if (isObdConnected) "LIVE" else "OFFLINE"}")
        appendLine("Summary: Pass=$passCount Warn=$warnCount Fail=$failCount Info=$infoCount Skip=$skippedCount")
        if (matchedDtcCodes.isNotEmpty()) {
            appendLine("Active DTCs: ${matchedDtcCodes.joinToString(", ")}")
        }
        if (topActions.isNotEmpty()) {
            appendLine("Top Priority Issues:")
            topActions.take(6).forEach { a -> appendLine("  - [${a.priority}] ${a.title}: ${a.detail.take(110)}") }
        }
        stages.filter { it.status != DiagStageStatus.SKIPPED }.forEach { st ->
            val topDetail = st.detailLines.take(2).joinToString(" | ").take(140)
            appendLine("[${st.id.shortBadge}] ${st.status.label}: ${st.headline}" + if (topDetail.isNotBlank()) " — $topDetail" else "")
        }
        if (manualQuotes.isNotEmpty()) {
            appendLine("Manual Excerpts: ${manualQuotes.take(2).joinToString(" | ").take(350)}")
        }
    }.trimEnd()
}
