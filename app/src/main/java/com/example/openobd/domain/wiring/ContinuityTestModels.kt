package com.example.openobd.domain.wiring

import kotlinx.serialization.Serializable

@Serializable
enum class ContinuityTestScenario(
    val id: String,
    val shortLabel: String,
    val title: String,
    val subtitle: String,
) {
    SENSOR_REF_5V(
        id = "sensor_ref_5v",
        shortLabel = "5V Ref Drop",
        title = "5V Sensor Reference Voltage Drop",
        subtitle = "Pinpoint sagging or shorted shared 5V rails (P0641 / P0651 / P01xx)",
    ),
    SENSOR_GROUND_RETURN(
        id = "sensor_ground_return",
        shortLabel = "Ground Return",
        title = "Sensor Ground Return Offset",
        subtitle = "Detect high-resistance low-reference return skewing sensor readings",
    ),
    POWER_FEED_DROP(
        id = "power_feed_drop",
        shortLabel = "12V Feed Drop",
        title = "12V Supply & Relay Drop Test",
        subtitle = "Loaded voltage-drop trace from battery through fuse & relay to ECU/DLC",
    ),
    CAN_CONTINUITY(
        id = "can_continuity",
        shortLabel = "CAN Integrity",
        title = "CAN Bus Continuity & Termination",
        subtitle = "Check Pin 6 / 14 twisted-pair ohms, shorts, and bias voltages",
    );

    companion object {
        fun fromId(id: String?): ContinuityTestScenario =
            entries.firstOrNull { it.id == id } ?: SENSOR_REF_5V
    }
}

enum class ProbeMeterMode(
    val badge: String,
    val dialLabel: String,
    val safetyNote: String,
) {
    DC_VOLTS("V⎓", "DC VOLTS (20V)", "Power ON · Back-probe gently, never spread pin terminals"),
    VOLTAGE_DROP("ΔV", "DC VOLT DROP (2V)", "Circuit LOADED · Keep parallel with wire under test"),
    OHMS("Ω", "OHMS (200 Ω)", "KEY OFF & WAIT 2 MIN · Never probe energized wires in Ω mode"),
    CONTINUITY("((•))", "CONTINUITY BEEP", "KEY OFF · Confirm < 0.5 Ω beep for solid wire path"),
}

data class ContinuityStepDefinition(
    val id: String,
    val order: Int,
    val title: String,
    val meterMode: ProbeMeterMode,
    val redProbe: String,
    val blackProbe: String,
    val keyPosition: String,
    val instruction: String,
    val unit: String,
    val minPass: Double,
    val maxPass: Double,
    val warnMargin: Double,
    val passHint: String,
    val failHint: String,
    val quickPresets: List<Pair<String, Double>> = emptyList(),
    val isVoltageDropTest: Boolean = false,
)

enum class BranchIsolationStatus {
    UNTESTED,
    RAIL_STILL_LOW,
    RAIL_RECOVERED_CULPRIT,
    RAIL_NORMAL,
}

data class SensorBranchIsolationState(
    val sensorName: String,
    val measuredRefV: Double?,
    val status: BranchIsolationStatus,
    val note: String,
)

data class LiveObdSensorCue(
    val id: String,
    val label: String,
    val valueText: String,
    val status: WireCheckStatus,
    val note: String,
    val rawValue: Double? = null,
)

data class ContinuityDiagnosticVerdict(
    val severity: WireCheckStatus,
    val headline: String,
    val rootCause: String,
    val recommendedAction: String,
    val culpritSensor: String? = null,
    val computedDropV: Double? = null,
    val completedCount: Int = 0,
    val totalSteps: Int = 0,
    val obdCorrelations: List<String> = emptyList(),
)

@Serializable
data class PersistedContinuityState(
    val activeScenarioId: String = ContinuityTestScenario.SENSOR_REF_5V.id,
    val stepReadings: Map<String, Double> = emptyMap(),
    val branchReadings: Map<String, Double> = emptyMap(),
    val completedStepIds: List<String> = emptyList(),
)
