package com.example.openobd.domain.stack

import kotlinx.serialization.Serializable

/**
 * Cross-platform mapping between an Indian-market vehicle/engine family and its global
 * mechanical/electrical twin so OpenOBD AI can pivot cleanly into Operation CHARM (`charm.li`),
 * `commaai/opendbc`, `OBDb`, and `boodmo` OEM part references.
 */
@Serializable
data class IndianGlobalTwin(
    val id: String,
    val indianMake: String,
    val indianModels: List<String>,
    val engineCodes: List<String>,
    val chassisHints: List<String>,
    val globalTwinMake: String,
    val globalTwinModel: String,
    val charmYearHint: Int? = null,
    val opendbcKeywords: List<String> = emptyList(),
    val obdbKeywords: List<String> = emptyList(),
    val ecuFamilies: List<String> = emptyList(),
    val oesSuppliers: List<String> = emptyList(),
    val architectureNotes: String = "",
)

/**
 * Curated offline reference card for automotive-grade ECU microcontrollers, CAN/LIN transceivers,
 * smart power drivers, and sensor interface ICs. Always marked `isReferenceOnly = true` so
 * engineers verify absolute maximum ratings against official manufacturer PDF datasheets.
 */
@Serializable
data class AutomotiveIcSpec(
    val partNumber: String,
    val manufacturer: String,
    val category: String,
    val supplyVoltage: String,
    val packageType: String,
    val pinoutSummary: String,
    val typicalSystems: List<String>,
    val dtcPrefixes: List<String>,
    val complianceNote: String = "Automotive AEC-Q100/Q101; RoHS/REACH (verify official PDF)",
    val isReferenceOnly: Boolean = true,
)

@Serializable
data class AutomotiveMaterialPreset(
    val id: String,
    val label: String,
    val category: String,
    val pubChemName: String,
    val automotiveUse: String,
)

@Serializable
data class PubChemCompoundResult(
    val cid: Long,
    val queryName: String,
    val title: String,
    val molecularFormula: String,
    val molecularWeight: String,
    val iupacName: String = "",
    val xLogP: String = "",
    val safetySummary: String = "",
    val pubChemUrl: String = "",
    val imageUrl: String = "",
    val localImagePath: String = "",
    val fetchedAtMs: Long = 0L,
    val isFromCache: Boolean = false,
)

@Serializable
data class ElectronicPartQuote(
    val source: String,
    val mpn: String,
    val manufacturer: String,
    val description: String,
    val datasheetUrl: String = "",
    val lifecycleStatus: String = "",
    val keySpecs: List<String> = emptyList(),
    val rohsStatus: String = "",
)

data class StackExternalLinks(
    val boodmoHomeUrl: String,
    val boodmoVinUrl: String,
    val boodmoSearchUrl: String,
    val allDataSheetUrl: String,
    val samacSysUrl: String,
    val matWebUrl: String,
    val ovcsDbcUrl: String,
    val bogGyverOpendbcUrl: String,
    val charmTwinUrl: String,
    val cardiagnTwinUrl: String,
)

@Serializable
data class StackLiveBusContext(
    val opendbcMatchedCount: Int = 0,
    val opendbcSampleNames: List<String> = emptyList(),
    val obdbRepoCount: Int = 0,
    val caruspexEcuCount: Int = 0,
    val obdSocketLocation: String = "",
    val isHondaPlatform: Boolean = false,
    val activeDtcs: List<String> = emptyList(),
    val isLiveConnected: Boolean = false,
    val isSimulator: Boolean = false,
)

data class FederatedVehicleTrace(
    val vehicleLabel: String,
    val normalizedVin: String,
    val matchedTwin: IndianGlobalTwin?,
    val layer1ManualsSummary: String,
    val layer2BusSummary: String,
    val layer3PartsSummary: String,
    val layer4ElectronicsSummary: String,
    val relatedIcs: List<AutomotiveIcSpec>,
    val oesBySystem: Map<String, List<String>>,
    val externalLinks: StackExternalLinks,
    val liveBus: StackLiveBusContext,
    val dtcToIcChains: List<String>,
)

data class StackUiState(
    val isLoadingTrace: Boolean = false,
    val isLoadingMaterial: Boolean = false,
    val isLoadingPartApi: Boolean = false,
    val selectedPriority: SystemPriority = SystemPriority.ALL,
    val trace: FederatedVehicleTrace? = null,
    val dbSummary: FederatedDbSummary? = null,
    val oemPartRows: List<JoinedOemPartIcRow> = emptyList(),
    val collisions: List<StackCollisionFinding> = emptyList(),
    val materialResult: PubChemCompoundResult? = null,
    val cachedMaterials: List<PubChemCompoundResult> = emptyList(),
    val partQuotes: List<ElectronicPartQuote> = emptyList(),
    val partApiStatus: String = "",
    val error: String? = null,
    val customPartQuery: String = "",
    val customIcQuery: String = "",
    val customMaterialQuery: String = "ethylene glycol",
)
