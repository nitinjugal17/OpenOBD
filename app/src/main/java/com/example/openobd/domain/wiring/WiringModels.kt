package com.example.openobd.domain.wiring

import kotlinx.serialization.Serializable

@Serializable
enum class WireCheckStatus {
    PASS,
    WARN,
    FAULT,
    UNKNOWN,
}

@Serializable
enum class WiringCircuitTag(val label: String) {
    DLC("OBD DLC"),
    CAN_BUS("CAN Bus"),
    CHARGING("Charging"),
    GROUND("Grounds"),
    ENGINE("Engine / Sensors"),
    IGNITION("Ignition"),
    FUSE_BOX("Fuse Box"),
    BODY("Body / Lighting"),
    CUSTOM("Custom"),
}

data class ObdPinDefinition(
    val number: Int,
    val shortName: String,
    val signalName: String,
    val protocolGroup: String,
    val typicalWireColor: String,
    val expectedSpec: String,
    val description: String,
)

data class ObdPinState(
    val definition: ObdPinDefinition,
    val status: WireCheckStatus,
    val liveNote: String,
    val relatedDtcs: List<String> = emptyList(),
)

data class VehicleCircuitNode(
    val id: String,
    val label: String,
    val shortTag: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val protocolLabel: String,
    val status: WireCheckStatus,
    val summary: String,
    val linkedNodeIds: List<String> = emptyList(),
    val relatedDtcs: List<String> = emptyList(),
)

data class CircuitFaultCheck(
    val id: String,
    val title: String,
    val circuitTag: WiringCircuitTag,
    val status: WireCheckStatus,
    val measuredText: String,
    val expectedText: String,
    val diagnosisHint: String,
    val relatedPins: List<Int> = emptyList(),
    val relatedDtcs: List<String> = emptyList(),
)

@Serializable
data class DmmCheckStep(
    val id: String,
    val title: String,
    val probePoints: String,
    val modeLabel: String,
    val unit: String,
    val minPass: Double,
    val maxPass: Double,
    val warnMargin: Double,
    val keyHint: String,
    val measuredValue: Double? = null,
) {
    fun evaluate(): WireCheckStatus {
        val v = measuredValue ?: return WireCheckStatus.UNKNOWN
        return when {
            v in minPass..maxPass -> WireCheckStatus.PASS
            v in (minPass - warnMargin)..(maxPass + warnMargin) -> WireCheckStatus.WARN
            else -> WireCheckStatus.FAULT
        }
    }
}

data class OpenDiagramSource(
    val id: String,
    val name: String,
    val subtitle: String,
    val badge: String,
    val url: String,
)

@Serializable
data class WiringDiagramItem(
    val id: String,
    val title: String,
    val uriOrUrl: String,
    val thumbnailUrl: String? = null,
    val sourceName: String,
    val license: String? = null,
    val attribution: String? = null,
    val circuitTag: WiringCircuitTag = WiringCircuitTag.DLC,
    val note: String = "",
    val isRemote: Boolean = false,
    val savedAtMs: Long = System.currentTimeMillis(),
)

data class WiringSearchResult(
    val title: String,
    val imageUrl: String,
    val thumbnailUrl: String,
    val sourcePageUrl: String,
    val license: String,
    val author: String,
    val description: String,
)

data class WiringCheckReport(
    val healthScore: Int,
    val overallStatus: WireCheckStatus,
    val summaryHeadline: String,
    val activeProtocolLabel: String,
    val pinStates: List<ObdPinState>,
    val topologyNodes: List<VehicleCircuitNode>,
    val circuitChecks: List<CircuitFaultCheck>,
    val dmmSteps: List<DmmCheckStep>,
    val suggestedSearchQuery: String,
    val openSourceLinks: List<OpenDiagramSource>,
)

@Serializable
data class PersistedWiringBoard(
    val savedDiagrams: List<WiringDiagramItem> = emptyList(),
    val dmmValues: Map<String, Double> = emptyMap(),
    val continuity: PersistedContinuityState = PersistedContinuityState(),
)

data class WiringUiState(
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val searchResults: List<WiringSearchResult> = emptyList(),
    val savedDiagrams: List<WiringDiagramItem> = emptyList(),
    val dmmValues: Map<String, Double> = emptyMap(),
    val continuity: PersistedContinuityState = PersistedContinuityState(),
    val lastExportMessage: String? = null,
)
