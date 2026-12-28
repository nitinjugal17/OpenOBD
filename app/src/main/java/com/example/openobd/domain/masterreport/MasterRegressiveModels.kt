package com.example.openobd.domain.masterreport

import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.connectors.CollatedVehicleReport
import com.example.openobd.domain.obdex.ObdexCoverageStats
import com.example.openobd.domain.obdex.ObdexDetail
import com.example.openobd.domain.obdex.ObdexPidValidationFinding
import com.example.openobd.domain.vitals.TripComparisonReport
import com.example.openobd.domain.vpic.RepairGuideDetail

/**
 * Data models for the unified **Master Regressive Vehicle Report & DIY Repair Manual**,
 * pulling EVERY library & live tool in OpenOBD AI into one place.
 */

data class MasterSourceRow(
    val name: String,
    val active: Boolean,
    val summary: String,
    val licenseOrMode: String,
)

data class MasterToolDigestItem(
    val label: String,
    val value: String,
    val status: String, // OK | WARN | CRIT | OFF
    val detail: String,
)

data class RepairManualDtcChapter(
    val code: String,
    val title: String,
    val severityBadge: String,
    val diyBadge: String,
    val costHoursLabel: String,
    val flagsSummary: String,
    val affectedParts: List<Car3dPartId>,
    val overview: String,
    val rankedCauses: List<String>,
    val symptoms: List<String>,
    val diagnosticSteps: List<String>,
    val hondaHdsHelp: String,
    val wal33dOemNote: String,
    val obdiumJ2012Summary: String,
    val relatedCodes: List<String>,
    val sourceRefs: List<String>,
)

data class RepairManualServiceReset(
    val title: String,
    val stepsSummary: String,
    val sourceLabel: String,
)

data class GeneratedRepairManual(
    val generatedAtMs: Long,
    val vehicleLabel: String,
    val vin: String,
    val safetyWarnings: List<String>,
    val vehicleSpecLines: List<String>,
    val serviceResets: List<RepairManualServiceReset>,
    val dtcChapters: List<RepairManualDtcChapter>,
    val diyGuides: List<RepairGuideDetail>,
    val userManualExcerpts: List<String>,
    val externalAiHeadline: String,
    val markdownContent: String,
)

data class SavedRepairManualFile(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

data class MasterRegressiveReport(
    val generatedAtMs: Long,
    val vehicleLabel: String,
    val vin: String,
    val dataModeLabel: String, // LIVE | SIM | OFFLINE
    val overallHealthScore: Int, // 0..100
    val healthLabel: String, // HEALTHY | WATCH | ACTION | CRITICAL
    val executiveSummary: String,
    val sourceMatrix: List<MasterSourceRow>,
    val regressionReport: TripComparisonReport?,
    val tripCountForVehicle: Int,
    val obdexStats: ObdexCoverageStats,
    val obdexLivePidFindings: List<ObdexPidValidationFinding>,
    val obdexDtcDetails: List<ObdexDetail>,
    val toolDigest: List<MasterToolDigestItem>,
    val collatedConnectorReport: CollatedVehicleReport?,
    val repairManual: GeneratedRepairManual,
    val markdownReport: String,
)
