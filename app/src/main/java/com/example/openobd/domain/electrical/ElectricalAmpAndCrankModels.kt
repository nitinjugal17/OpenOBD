package com.example.openobd.domain.electrical

import kotlinx.serialization.Serializable

/**
 * Explicitly communicates whether current/ampere figures come from real shunt/clamp hardware
 * (`MEASURED`), physics-based modeling from live OBD voltage/RPM/loads (`ESTIMATED`),
 * virtual simulator (`SIMULATED`), or no connected source (`OFFLINE`).
 */
@Serializable
enum class AmpMeasurementBasis(val badge: String, val description: String) {
    MEASURED("MEAS", "Measured directly by BLE current clamp / shunt / BMS sensor."),
    ESTIMATED("EST", "Physics-modeled from live OBD voltage, RPM, battery spec & active module loads."),
    SIMULATED("SIM", "Synthetic bench simulator waveform — not a real vehicle."),
    OFFLINE("OFF", "No vehicle or battery clamp connected."),
}

@Serializable
enum class AlternatorHealthState(val label: String) {
    OFFLINE("OFFLINE"),
    BATTERY_ONLY("BATTERY ONLY"),
    CRANKING("CRANKING"),
    CHARGING_HEALTHY("CHARGING OK"),
    CHARGING_HIGH_LOAD("HEAVY LOAD"),
    IDLE_DEFICIT("IDLE DEFICIT"),
    LOW_OUTPUT("LOW OUTPUT"),
    OVER_VOLTAGE("OVER-VOLTAGE"),
}

@Serializable
enum class CrankBreakoutCause(val label: String, val isFault: Boolean) {
    PENDING("Analyzing…", false),
    CLEAN_CRANK("Clean Crank", false),
    LOW_BATTERY_SAG("Low Battery Sag", true),
    STARTER_EXCESS_DRAW("Heavy Starter Draw", true),
    ADAPTER_BROWNOUT("Adapter Brownout", true),
    ECU_BUS_RESET("ECU / ELM Reset", true),
    LINK_DROP_DURING_CRANK("Crank Link Drop", true),
    REGULATOR_DELAY("Slow Alt Recovery", true),
    LINK_DROP_OUTSIDE_CRANK("Unexpected Link Drop", true),
}

@Serializable
data class CrankWaveformPoint(
    val offsetMs: Long,
    val voltageV: Double,
    val rpm: Double? = null,
    val ampsDrawnA: Double = 0.0,
    val ampsGeneratedA: Double = 0.0,
    val ampsUsedA: Double = 0.0,
    val eventTag: String = "", // PRE | SAG | DROP | RESET | REC | CHG | OK
)

@Serializable
data class LiveElectricalTrendPoint(
    val timestampMs: Long,
    val voltageV: Double,
    val ampsUsedA: Double,
    val ampsGeneratedA: Double,
    val netBatteryA: Double,
    val rpm: Double? = null,
)

@Serializable
data class LiveElectricalSnapshot(
    val timestampMs: Long = 0L,
    val busVoltageV: Double? = null,
    val pin16VoltageV: Double? = null,
    val ecuModuleVoltageV: Double? = null,
    val harnessDropV: Double? = null,
    val busVoltageSource: String = "Offline",
    val rpm: Double? = null,
    val ampsUsedA: Double? = null,
    val ampsGeneratedA: Double? = null,
    val netBatteryCurrentA: Double? = null, // + charging battery, - discharging battery
    val batteryDischargeDrawA: Double? = null, // positive magnitude taken out of battery when net < 0
    val alternatorCapacityA: Double = 110.0,
    val alternatorAvailableAtRpmA: Double = 0.0,
    val alternatorUtilizationPct: Double? = null,
    val headroomA: Double? = null,
    val headroomPct: Double? = null,
    val wattsUsedW: Double? = null,
    val wattsGeneratedW: Double? = null,
    val rechargeAbsorptionA: Double = 0.0,
    val tripAhUsed: Double = 0.0,
    val tripAhGenerated: Double = 0.0,
    val tripNetAh: Double = 0.0,
    val tripWhUsed: Double = 0.0,
    val tripWhGenerated: Double = 0.0,
    val peakLoadA: Double = 0.0,
    val peakGeneratedA: Double = 0.0,
    val peakBatteryDischargeA: Double = 0.0,
    val peakCrankAmpsA: Double? = null,
    val lastCrankMinV: Double? = null,
    val lastCrankCause: CrankBreakoutCause? = null,
    val minVoltageV: Double? = null,
    val maxVoltageV: Double? = null,
    val tripElapsedSec: Long = 0L,
    val crankCount: Int = 0,
    val breakoutCount: Int = 0,
    val sampleCount: Int = 0,
    val crankWatchStatus: String = "IDLE", // IDLE | ARMED | CRANKING | RECOVERING | RECOVERED | BROWNOUT
    val basis: AmpMeasurementBasis = AmpMeasurementBasis.OFFLINE,
    val altState: AlternatorHealthState = AlternatorHealthState.OFFLINE,
    val statusHeadline: String = "Connect a vehicle or BLE clamp to monitor live amps.",
    val isEngineRunning: Boolean = false,
    val isCranking: Boolean = false,
    val hasLiveVehicle: Boolean = false,
    val isSimulated: Boolean = false,
    val recentTrend: List<LiveElectricalTrendPoint> = emptyList(),
)

@Serializable
data class CrankBreakoutEventRecord(
    val id: Long = 0L,
    val sessionKey: String,
    val vehicleKey: String,
    val vehicleLabel: String,
    val vin: String = "",
    val adapterName: String = "",
    val protocolName: String = "",
    val triggerSource: String = "AUTO_CONNECT", // AUTO_CONNECT | AUTO_LIVE | MANUAL_TEST | LINK_DROP
    val cause: CrankBreakoutCause = CrankBreakoutCause.CLEAN_CRANK,
    val startedAtMs: Long,
    val recoveredAtMs: Long? = null,
    val outageMs: Long = 0L,
    val crankDurationMs: Long = 0L,
    val riseToChargeMs: Long? = null,
    val preCrankVoltageV: Double,
    val minVoltageV: Double,
    val recoveryVoltageV: Double,
    val postChargeVoltageV: Double? = null,
    val sagDropV: Double,
    val assumedResistanceMohm: Double,
    val peakCrankAmpsA: Double,
    val avgCrankAmpsA: Double,
    val crankAmpSeconds: Double,
    val crankMahUsed: Double,
    val postAltGenAmpsA: Double? = null,
    val postLoadUsedAmpsA: Double? = null,
    val postNetAmpsA: Double? = null,
    val linkDropCount: Int = 0,
    val emptyPollCount: Int = 0,
    val resetBannerSeen: Boolean = false,
    val basis: AmpMeasurementBasis = AmpMeasurementBasis.ESTIMATED,
    val isSimulated: Boolean = false,
    val headline: String = "",
    val recommendation: String = "",
    val notes: String = "",
    val waveform: List<CrankWaveformPoint> = emptyList(),
)

@Serializable
data class ElectricalTripSummaryRecord(
    val id: Long = 0L,
    val sessionKey: String,
    val vehicleKey: String,
    val vehicleLabel: String,
    val vin: String = "",
    val adapterName: String = "",
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val durationSec: Long = 0L,
    val sampleCount: Int = 0,
    val ahUsed: Double = 0.0,
    val ahGenerated: Double = 0.0,
    val netAh: Double = 0.0,
    val whUsed: Double = 0.0,
    val whGenerated: Double = 0.0,
    val peakLoadA: Double = 0.0,
    val peakGenA: Double = 0.0,
    val minVoltageV: Double? = null,
    val maxVoltageV: Double? = null,
    val avgVoltageV: Double? = null,
    val crankCount: Int = 0,
    val breakoutCount: Int = 0,
    val basis: AmpMeasurementBasis = AmpMeasurementBasis.ESTIMATED,
    val isSimulated: Boolean = false,
)
