package com.example.openobd.domain.unified

import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.connectors.CollatedDtcAnalysis
import com.example.openobd.domain.connectors.CollatedModuleTarget
import com.example.openobd.domain.connectors.CollatedSpecComparison
import com.example.openobd.domain.connectors.Gor3aEngineSpec
import com.example.openobd.domain.connectors.MeterAppVehicleRecord
import java.util.Locale

enum class UnifiedLibGroup(val label: String) {
    LIVE_BUS("Live Vehicle & Bus"),
    DIAG_DBS("DTC & OEM Libraries"),
    SPECS_SAFETY("Specs, Recalls & VIN"),
    HARDWARE_HISTORY("Hardware, DIY & History"),
}

enum class UnifiedLibId(
    val order: Int,
    val title: String,
    val shortCode: String,
    val group: UnifiedLibGroup,
    val requiresLiveBus: Boolean,
    val description: String,
    val licenseOrMode: String,
    val target: CollatedModuleTarget,
) {
    OBD_LIVE_DTC(1, "Live OBD-II & DTCs", "OBD", UnifiedLibGroup.LIVE_BUS, true, "Reads live Mode 01 telemetry and Mode 03/07/0A fault codes", "LIVE BUS", CollatedModuleTarget.ONE_CLICK),
    UDS_MULTI_ECU(2, "Multi-ECU UDS Scan", "UDS", UnifiedLibGroup.LIVE_BUS, true, "Sweeps ABS, BCM, SRS, IPC & TCM modules (0x7E0/0x760/0x720/0x7A0)", "UDS ISO", CollatedModuleTarget.ONE_CLICK),
    HONDA_HDS(3, "Honda / Acura HDS 36K", "HDS", UnifiedLibGroup.DIAG_DBS, false, "36,000+ Honda/Acura system DTCs, CAN rules & FSM repair help", "OFFLINE", CollatedModuleTarget.HONDA_HDS),
    OBDB_SIGNALSETS(4, "OBDb v3 Signalsets", "OBDb", UnifiedLibGroup.LIVE_BUS, false, "940-repo community PIDs, formulas & read-only vehicle commands", "CATALOG", CollatedModuleTarget.OBDB_BROWSER),
    OPENDBC_CAN(5, "commaai/opendbc CAN", "DBC", UnifiedLibGroup.LIVE_BUS, false, "92 reverse-engineered CAN signal maps (steering, radar, wheel speed)", "MIT DBC", CollatedModuleTarget.OPENDBC),
    CARUSPEX_INTEL(6, "Caruspex Hub", "CPX", UnifiedLibGroup.SPECS_SAFETY, false, "ISO 3779 VIN decode, DLC socket spot, UDS ECUs, recalls & resets", "MIT/CC", CollatedModuleTarget.CARUSPEX_VEHICLES),
    OBDEX_CC0(7, "OBDex Reviewed DTCs", "OBDex", UnifiedLibGroup.DIAG_DBS, false, "9,533 DTCs with DIY/cost/limp flags + 132 Mode-01/09 PID range bounds", "CC0 1.0", CollatedModuleTarget.MASTER_REPORT),
    WAL33D_DTC(8, "Wal33D OEM DTCs", "W33D", UnifiedLibGroup.DIAG_DBS, false, "18,655 OEM-aware rows across 33 brands + collision detection", "MIT", CollatedModuleTarget.MASTER_REPORT),
    GOR3A_SPECS(9, "gor3a Factory Engines", "gor3a", UnifiedLibGroup.SPECS_SAFETY, false, "31,520 engines, HP/Nm, curb weight, 0–100 & fuel economy specs", "ODbL 1.0", CollatedModuleTarget.DYNO),
    METERAPP_DB(10, "MeterApp Global DB", "MApp", UnifiedLibGroup.SPECS_SAFETY, false, "228,513 model-years, 7 vehicle classes & 24 global/India sources", "ISC", CollatedModuleTarget.VEHICLE_360),
    MECH_OBDIUM(11, "Open-Mech + OBDium", "MO", UnifiedLibGroup.DIAG_DBS, false, "4,730 union DTCs, J2012 structure, 127 GME Mode-22 PIDs & replay", "MIT/GPL", CollatedModuleTarget.MECH_OBDIUM),
    VPIC_OFFLINE(12, "NHTSA vPIC Cache/DB", "vPIC", UnifiedLibGroup.SPECS_SAFETY, false, "Cached 17-digit gov VIN decode & optional local SQLite dump", "GOV API", CollatedModuleTarget.VPIC_GUIDES),
    IFIXIT_DIY(13, "iFixit API 2.0 DIY", "DIY", UnifiedLibGroup.HARDWARE_HISTORY, false, "Cached step-by-step repair guides with tools, parts & warnings", "API 2.0", CollatedModuleTarget.VPIC_GUIDES),
    DPF_BATTERY_TPMS(14, "DPF, Battery & TPMS", "HW", UnifiedLibGroup.HARDWARE_HISTORY, false, "Diesel soot/ash, battery SOH/crank/alternator & tire pressure alerts", "SENSORS", CollatedModuleTarget.CRANK_AMPS),
    PERF_EGT_NOISE(15, "Dyno, EGT & Acoustics", "PERF", UnifiedLibGroup.HARDWARE_HISTORY, false, "Live WHP/torque peak, 0–100, peak G, turbo EGT & NVH sound findings", "SENSORS", CollatedModuleTarget.CAR_3D),
    WIRING_PINOUT(16, "Wiring & 5V Continuity", "WIRE", UnifiedLibGroup.HARDWARE_HISTORY, false, "J1962 DLC pinout, DMM readings & guided ground/5V rail checks", "DMM", CollatedModuleTarget.VEHICLE_360),
    VITAL_CRANK_HISTORY(17, "Vital Trips & Cranks", "HIST", UnifiedLibGroup.HARDWARE_HISTORY, false, "Multi-trip regressive drift & starter/alternator breakout history", "ROOM DB", CollatedModuleTarget.VITAL_SNAPSHOTS),
    MANUALS_EXT_AI(18, "PDF Manuals & Ext AI", "RAG", UnifiedLibGroup.HARDWARE_HISTORY, false, "Local PDF/TXT FSM excerpts & saved external AI repair analyses", "LOCAL", CollatedModuleTarget.VEHICLE_360),
}

enum class UnifiedRunPreset(val label: String) {
    ALL("All 18"),
    OFFLINE_LIBS("Offline Only"),
    SAFETY("Safety & Recalls"),
    LIVE_BUS("Live Bus + UDS"),
    NONE("Clear All"),
}

enum class UnifiedCheckStatus(val label: String) {
    QUEUED("QUEUED"),
    RUNNING("RUNNING"),
    PASS("OK"),
    WARN("WARN"),
    FAIL("ALERT"),
    INFO("READY"),
    OFFLINE("OFFLINE"),
    SKIPPED("SKIPPED"),
}

data class UnifiedLibCheckResult(
    val id: UnifiedLibId,
    val status: UnifiedCheckStatus,
    val headline: String,
    val details: List<String> = emptyList(),
    val hitCount: Int = 0,
    val durationMs: Long = 0L,
    val jumpArg: String = "",
    val jumpLabel: String = "Open",
)

data class UnifiedDtcConsensus(
    val code: String,
    val title: String,
    val severityBadge: String, // CRITICAL | HIGH | WARNING | CHECK
    val diyBadge: String = "",
    val costHoursLabel: String = "",
    val flagsSummary: String = "",
    val hasOemDivergence: Boolean = false,
    val sources: List<String> = emptyList(),
    val affectedParts: List<Car3dPartId> = emptyList(),
    val topCause: String = "",
    val topStep: String = "",
    val conflictNote: String = "",
)

enum class CleanupOptionId(
    val title: String,
    val subtitle: String,
    val requiresLiveBus: Boolean,
    val destructiveOnVehicle: Boolean,
    val defaultEnabled: Boolean,
) {
    BACKUP_REPORT(
        title = "Save Pre-Clear Backup Report",
        subtitle = "Stores full DTC & collated snapshot to offline Repair Manuals before clearing",
        requiresLiveBus = false,
        destructiveOnVehicle = false,
        defaultEnabled = true,
    ),
    OBD_MODE_04(
        title = "OBD-II Mode 04 Engine Clear",
        subtitle = "Clears confirmed/pending MIL codes and resets readiness monitors (key ON, engine OFF)",
        requiresLiveBus = true,
        destructiveOnVehicle = true,
        defaultEnabled = true,
    ),
    UDS_ALL_ECUS(
        title = "UDS 0x14 Multi-ECU Module Clear",
        subtitle = "Clears fault memory across each responding ABS/BCM/SRS/TCM module found in scan",
        requiresLiveBus = true,
        destructiveOnVehicle = true,
        defaultEnabled = true,
    ),
    RESET_APP_TELEMETRY(
        title = "Reset Stale App Anomalies & Peaks",
        subtitle = "Clears in-app anomaly alerts, session peaks & stale report caches after cleanup",
        requiresLiveBus = false,
        destructiveOnVehicle = false,
        defaultEnabled = true,
    ),
    POST_CLEAR_VERIFY(
        title = "Post-Clear Verification Rescan",
        subtitle = "Re-reads Mode 03/07/0A + live snapshot and re-checks selected libraries after clearing",
        requiresLiveBus = true,
        destructiveOnVehicle = false,
        defaultEnabled = true,
    ),
    CLEAR_OFFLINE_CACHES(
        title = "Prune Temp vPIC & iFixit Search Caches",
        subtitle = "Frees cached API JSON responses (never deletes saved Repair Manuals or PDFs)",
        requiresLiveBus = false,
        destructiveOnVehicle = false,
        defaultEnabled = false,
    ),
}

enum class CleanupReadiness(val label: String) {
    READY("READY"),
    CAUTION("CAUTION — REVIEW FIRST"),
    BLOCKED_LOCKED("LOCKED (SAFETY ON)"),
    OFFLINE_APP_ONLY("OFFLINE · APP-ONLY CLEANUP"),
}

data class CleanupSafetyAssessment(
    val readiness: CleanupReadiness,
    val blockers: List<String>,
    val cautions: List<String>,
    val prerequisites: List<String>,
    val canRunVehicleClear: Boolean,
    val canRunAppOnlyCleanup: Boolean,
    val faultedUdsModuleCount: Int,
    val activeDtcCount: Int,
    val driveCycleDtcCount: Int,
)

enum class CleanupRunStepStatus(val label: String) {
    OK("OK"),
    WARN("WARN"),
    SKIPPED("SKIP"),
    FAILED("FAIL"),
}

data class CleanupRunStep(
    val title: String,
    val detail: String,
    val status: CleanupRunStepStatus,
)

data class CleanupExecutionReport(
    val executedAtMs: Long,
    val outcomeLabel: String,
    val summary: String,
    val steps: List<CleanupRunStep>,
    val backupPath: String = "",
    val remainingDtcCount: Int? = null,
    val verifiedClean: Boolean = false,
    val wasOfflineOnly: Boolean = false,
)

data class UnifiedHelpAction(
    val priority: String, // URGENT | SAFETY | FIX | CLEANUP | VERIFY | LEARN
    val title: String,
    val whyItMatters: String,
    val whatToDo: String,
    val target: CollatedModuleTarget? = null,
    val targetArg: String = "",
    val ctaLabel: String = "Open",
    val goToCleanupTab: Boolean = false,
)

data class LibraryCheatSheetItem(
    val libId: UnifiedLibId,
    val whenToUse: String,
    val whatItGives: String,
)

data class AllLibsUnifiedReport(
    val generatedAtMs: Long = System.currentTimeMillis(),
    val vehicleLabel: String = "Unidentified Vehicle",
    val normalizedMake: String = "",
    val normalizedModel: String = "",
    val modelYear: Int? = null,
    val vin: String = "",
    val fuelLabel: String = "",
    val isHondaPlatform: Boolean = false,
    val isConnected: Boolean = false,
    val isSimulator: Boolean = false,
    val selectedLibs: Set<UnifiedLibId> = UnifiedLibId.entries.toSet(),
    val results: List<UnifiedLibCheckResult> = emptyList(),
    val dtcConsensus: List<UnifiedDtcConsensus> = emptyList(),
    val specComparisons: List<CollatedSpecComparison> = emptyList(),
    val primaryEngine: Gor3aEngineSpec? = null,
    val meterMatch: MeterAppVehicleRecord? = null,
    val dlcSocketHint: String = "",
    val obdbMatchedRepos: List<String> = emptyList(),
    val opendbcMatchedDbcs: List<String> = emptyList(),
    val recallCount: Int = 0,
    val doNotDriveRecallCount: Int = 0,
    val score: Int? = null, // null when offline with no active DTCs/live data so we stay honest!
    val verdictLabel: String = "OFFLINE BASELINE",
    val executiveSummary: String = "",
    val cleanupSafety: CleanupSafetyAssessment = CleanupSafetyAssessment(
        readiness = CleanupReadiness.OFFLINE_APP_ONLY,
        blockers = emptyList(),
        cautions = emptyList(),
        prerequisites = emptyList(),
        canRunVehicleClear = false,
        canRunAppOnlyCleanup = true,
        faultedUdsModuleCount = 0,
        activeDtcCount = 0,
        driveCycleDtcCount = 0,
    ),
    val helpActions: List<UnifiedHelpAction> = emptyList(),
    val dtcAnalyses: List<CollatedDtcAnalysis> = emptyList(),
    val markdownReport: String = "",
) {
    val dataModeLabel: String
        get() = when {
            isSimulator -> "SIM"
            isConnected -> "LIVE"
            else -> "OFFLINE"
        }

    val ranCount: Int get() = results.count { it.status != UnifiedCheckStatus.QUEUED && it.status != UnifiedCheckStatus.RUNNING && it.status != UnifiedCheckStatus.SKIPPED }
    val warnCount: Int get() = results.count { it.status == UnifiedCheckStatus.WARN }
    val alertCount: Int get() = results.count { it.status == UnifiedCheckStatus.FAIL }
    val okCount: Int get() = results.count { it.status == UnifiedCheckStatus.PASS || it.status == UnifiedCheckStatus.INFO }
    val oemConflictCount: Int get() = dtcConsensus.count { it.hasOemDivergence }

    val shortTimestamp: String
        get() = String.format(Locale.US, "%d/%d libs · %s", ranCount, results.size, dataModeLabel)
}
