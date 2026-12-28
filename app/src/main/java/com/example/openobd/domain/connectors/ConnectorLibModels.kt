package com.example.openobd.domain.connectors

import kotlinx.serialization.Serializable

/**
 * Data models for the three offline connector libraries collated by OpenOBD AI:
 * 1. `Wal33D/dtc-database` (`MIT`, commit `a39716f`) — 18,655 OEM-aware DTC rows / 12,122 unique codes / 33 brands.
 * 2. `gor3a/vehicle-makes-models` (`ODbL 1.0` data / `MIT` code, commit `91d1a6a`) — 31,520 engine/dimension/perf specs across 161 makes.
 * 3. `MeterApp/vehicle-db` (`ISC`, commit `3287463`) — 1,649 makes, 40,452 model names, 228,513 model-year rows across 24 national/OEM sources & 7 vehicle types.
 */

@Serializable
data class Wal33dDtcEntry(
    val code: String,
    val manufacturer: String,
    val description: String,
    val isGeneric: Boolean,
)

data class Wal33dLookupResult(
    val code: String,
    val makeHint: String,
    val oemExact: Wal33dDtcEntry?,
    val generic: Wal33dDtcEntry?,
    val allMatches: List<Wal33dDtcEntry>,
) {
    /** True when the same DTC code carries different OEM-specific meanings across brands. */
    val hasManufacturerDivergence: Boolean
        get() = allMatches.filter { !it.isGeneric && it.manufacturer != "OTHER" }
            .map { it.description.trim().lowercase(java.util.Locale.US) }
            .distinct().size > 1

    val bestEntry: Wal33dDtcEntry?
        get() = oemExact ?: generic ?: allMatches.firstOrNull()
}

data class Gor3aEngineSpec(
    val make: String,
    val model: String,
    val generation: String,
    val yearStart: Int?,
    val yearEnd: Int?,
    val bodyType: String,
    val engineLabel: String,
    val fuelType: String,
    val cylinders: Int?,
    val displacementCc: Int?,
    val powerHp: Int?,
    val torqueNm: Int?,
    val transmission: String,
    val drivetrain: String,
    val zeroTo100Sec: Double?,
    val topSpeedKmh: Int?,
    val fuelEconomyCombinedL100: Double?,
    val lengthMm: Int?,
    val widthMm: Int?,
    val heightMm: Int?,
    val wheelbaseMm: Int?,
    val curbWeightKg: Int?,
) {
    val yearSpanLabel: String
        get() = when {
            yearStart != null && yearEnd != null -> "$yearStart–$yearEnd"
            yearStart != null -> "$yearStart–present"
            else -> "n/a"
        }

    val displacementLiters: Double?
        get() = displacementCc?.takeIf { it > 0 }?.let { it / 1000.0 }

    val shortSummary: String
        get() = buildList {
            displacementLiters?.let { add(String.format(java.util.Locale.US, "%.1fL", it)) }
            cylinders?.takeIf { it > 0 }?.let { add("${it}-cyl") }
            powerHp?.takeIf { it > 0 }?.let { add("$it HP") }
            torqueNm?.takeIf { it > 0 }?.let { add("$it Nm") }
            if (fuelType.isNotBlank()) add(fuelType)
            if (drivetrain.isNotBlank()) add(drivetrain)
        }.joinToString(" · ")

    val dimensionsLabel: String
        get() = buildList {
            if (lengthMm != null && widthMm != null && heightMm != null) {
                add("${lengthMm}×${widthMm}×${heightMm} mm")
            }
            wheelbaseMm?.takeIf { it > 0 }?.let { add("WB ${it} mm") }
            curbWeightKg?.takeIf { it > 0 }?.let { add("${it} kg") }
        }.joinToString(" · ")
}

data class MeterAppSourceInfo(
    val id: String,
    val name: String,
    val region: String,
)

data class MeterAppVehicleRecord(
    val makeName: String,
    val modelName: String,
    val vehicleTypeId: Int,
    val vehicleTypeName: String,
    val yearStart: Int,
    val yearEnd: Int,
    val sourceIds: List<String>,
    val regions: List<String>,
    val isIndianCatalogListed: Boolean,
) {
    val yearSpanLabel: String
        get() = if (yearStart == yearEnd) "$yearStart" else "$yearStart–$yearEnd"
}

data class ConnectorCoverageStats(
    val loaded: Boolean = false,
    val wal33dRowCount: Int = 0,
    val wal33dUniqueCodes: Int = 0,
    val wal33dManufacturers: Int = 0,
    val gor3aEngineCount: Int = 0,
    val gor3aMakeCount: Int = 0,
    val meterAppMakeCount: Int = 0,
    val meterAppModelNameCount: Int = 0,
    val meterAppGroupedEntries: Int = 0,
    val meterAppExpandedRowCount: Int = 0,
    val meterAppSourceCount: Int = 0,
)

enum class SpecComparisonStatus(val label: String) {
    MATCH("MATCH"),
    INFO("BENCHMARK"),
    DELTA("DRIFT"),
    UNAVAILABLE("NO LIVE"),
}

data class CollatedSpecComparison(
    val metric: String,
    val factoryValue: String,
    val liveOrDetectedValue: String,
    val status: SpecComparisonStatus,
    val analysisNote: String,
    val sourceTag: String,
)

enum class DtcAgreementStatus(val label: String) {
    CONSENSUS("CONSENSUS"),
    OEM_PRIORITY("OEM PRIORITY"),
    CONFLICT_REVIEW("OEM DIVERGENCE"),
    SINGLE_SOURCE("SINGLE LIB"),
}

data class CollatedDtcSourceLine(
    val sourceName: String,
    val description: String,
    val tag: String = "",
)

data class CollatedDtcAnalysis(
    val code: String,
    val primaryTitle: String,
    val agreementStatus: DtcAgreementStatus,
    val hasOemCollision: Boolean,
    val sourceLines: List<CollatedDtcSourceLine>,
    val collisionNote: String = "",
    val severityLabel: String = "",
)

enum class CollatedModuleTarget {
    CARUSPEX_VEHICLES,
    CARUSPEX_RECALLS,
    CARUSPEX_ECUS,
    CARUSPEX_SERVICE,
    OBDB_BROWSER,
    OPENDBC,
    HONDA_HDS,
    MECH_OBDIUM,
    VPIC_GUIDES,
    MASTER_REPORT,
    CAR_3D,
    VEHICLE_360,
    ONE_CLICK,
    VITAL_SNAPSHOTS,
    CRANK_AMPS,
    DYNO,
    RACE_ENGINEER,
}

data class CollatedModuleLink(
    val title: String,
    val badge: String,
    val active: Boolean,
    val target: CollatedModuleTarget,
    val argument: String = "",
    val detail: String = "",
)

/** Live / cached telemetry inputs supplied to the collation engine (never fabricated when offline). */
data class CollatedTelemetryInput(
    val isConnected: Boolean = false,
    val isSimulator: Boolean = false,
    val detectedFuelLabel: String = "",
    val displacementLitersHint: Double? = null,
    val cylinderCountHint: Int? = null,
    val liveRpm: Double? = null,
    val liveFuelLPer100km: Double? = null,
    val dynoPeakWhp: Double? = null,
    val dynoPeakTorqueNm: Double? = null,
    val bestZeroTo100Sec: Double? = null,
    val vpicTitle: String = "",
    val vpicEngineSummary: String = "",
    val vpicPlantSummary: String = "",
    val vpicGvwr: String = "",
    val caruspexVinSummary: String = "",
    val caruspexGenTitle: String = "",
    val caruspexBusConnector: String = "",
    val caruspexSocketSpot: String = "",
    val caruspexEcuCount: Int = 0,
    val caruspexEcuSamples: List<String> = emptyList(),
    val caruspexRecallCount: Int = 0,
    val caruspexDoNotDriveCount: Int = 0,
    val caruspexRecallSamples: List<String> = emptyList(),
    val caruspexPidPackCount: Int = 0,
    val caruspexServiceResets: List<String> = emptyList(),
    val hondaMatchedSystemCount: Int = 0,
    val hondaCanRuleCount: Int = 0,
    val obdbRepo: String = "",
    val obdbMatchedRepos: List<String> = emptyList(),
    val obdbRecommendedPids: List<String> = emptyList(),
    val dbcName: String = "",
    val opendbcMatchedDbcs: List<String> = emptyList(),
    val opendbcSampleMessages: List<String> = emptyList(),
    val obdexTotalCodes: Int = 0,
    val obdexDtcHits: Int = 0,
    val obdexPidOutOfRangeCount: Int = 0,
    val mechObdiumUnionDtcs: Int = 0,
    val mechObdiumGmePids: Int = 0,
    val cachedDiyGuideCount: Int = 0,
    val manualChunkCount: Int = 0,
    val vitalTripCount: Int = 0,
    val crankEventCount: Int = 0,
    val savedExternalAiCount: Int = 0,
) {
    val dataModeLabel: String
        get() = when {
            isSimulator -> "SIM"
            isConnected -> "LIVE"
            else -> "OFFLINE"
        }
}

data class CollatedVehicleReport(
    val generatedAtMs: Long,
    val vehicleLabel: String,
    val vin: String,
    val make: String,
    val model: String,
    val modelYear: Int?,
    val dataModeLabel: String, // LIVE | SIM | OFFLINE
    val consensusConfidence: String, // HIGH | MEDIUM | LOW | UNMATCHED
    val consensusScore: Int, // 0..100
    val matchedSources: List<String>,
    val vehicleTypeLabel: String,
    val meterAppMatch: MeterAppVehicleRecord?,
    val meterAppAlternates: List<MeterAppVehicleRecord>,
    val primaryEngine: Gor3aEngineSpec?,
    val engineVariants: List<Gor3aEngineSpec>,
    val telemetryComparisons: List<CollatedSpecComparison>,
    val collatedDtcs: List<CollatedDtcAnalysis>,
    val recommendations: List<String>,
    val indiaCoverageNote: String,
    val caruspexVinSummary: String = "",
    val caruspexGenTitle: String = "",
    val caruspexBusConnector: String = "",
    val caruspexSocketSpot: String = "",
    val caruspexEcuCount: Int = 0,
    val caruspexEcuSamples: List<String> = emptyList(),
    val caruspexRecallCount: Int = 0,
    val caruspexDoNotDriveCount: Int = 0,
    val caruspexRecallSamples: List<String> = emptyList(),
    val caruspexPidPackCount: Int = 0,
    val caruspexServiceResets: List<String> = emptyList(),
    val obdbMatchedRepos: List<String> = emptyList(),
    val obdbRecommendedPids: List<String> = emptyList(),
    val opendbcMatchedDbcs: List<String> = emptyList(),
    val opendbcSampleMessages: List<String> = emptyList(),
    val hondaMatchedSystemCount: Int = 0,
    val hondaCanRuleCount: Int = 0,
    val obdexTotalCodes: Int = 0,
    val obdexDtcHits: Int = 0,
    val obdexPidOutOfRangeCount: Int = 0,
    val mechObdiumSummary: String = "",
    val cachedDiyGuideCount: Int = 0,
    val manualChunkCount: Int = 0,
    val vitalTripCount: Int = 0,
    val crankEventCount: Int = 0,
    val moduleLinks: List<CollatedModuleLink> = emptyList(),
    val markdownReport: String,
    val stats: ConnectorCoverageStats,
)
