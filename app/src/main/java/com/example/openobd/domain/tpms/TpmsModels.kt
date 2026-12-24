package com.example.openobd.domain.tpms

import kotlinx.serialization.Serializable

@Serializable
enum class TirePosition(val shortLabel: String, val fullLabel: String, val isFront: Boolean) {
    FL("FL", "Front Left", true),
    FR("FR", "Front Right", true),
    RL("RL", "Rear Left", false),
    RR("RR", "Rear Right", false),
}

@Serializable
enum class DrivetrainLayout(
    val label: String,
    val frontAxleShare: Double,
    val rearAxleShare: Double,
) {
    FWD("FWD (60/40)", 0.60, 0.40),
    RWD("RWD (52/48)", 0.52, 0.48),
    AWD("AWD (55/45)", 0.55, 0.45),
    EV("EV (50/50)", 0.50, 0.50),
}

@Serializable
enum class TpmsFuelType(
    val label: String,
    val densityKgPerLiter: Double,
) {
    GASOLINE("Gasoline (0.745 kg/L)", 0.745),
    DIESEL("Diesel (0.835 kg/L)", 0.835),
    E85("E85 Flex (0.785 kg/L)", 0.785),
    HYBRID("Hybrid Gas (0.745 kg/L)", 0.745),
    EV("Electric (0 kg/L)", 0.0),
}

enum class TpmsConnectionStatus {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED_BLE,
    CONNECTED_OBD,
    SIMULATING,
    ERROR,
}

@Serializable
data class TpmsSensorReading(
    val position: TirePosition,
    val sensorId: String,
    val pressurePsi: Double,
    val temperatureC: Double,
    val batteryPct: Int? = null,
    val isLeaking: Boolean = false,
    val isFastLeak: Boolean = false,
    val sourceLabel: String = "BLE",
    val rawFrame: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
)

@Serializable
data class DiscoveredTpmsDevice(
    val id: String,
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isAdvertisementSensor: Boolean = false,
    val isReceiverGatt: Boolean = false,
)

@Serializable
data class TireLoadConfig(
    val curbWeightKg: Double = 1480.0,
    val drivetrain: DrivetrainLayout = DrivetrainLayout.FWD,
    val placardFrontPsi: Double = 33.0,
    val placardRearPsi: Double = 32.0,
    val tireLoadIndex: Int = 94,
    val maxSidewallColdPsi: Double = 51.0,
    val fuelType: TpmsFuelType = TpmsFuelType.GASOLINE,
    val fuelTankLiters: Double = 55.0,
    val fuelFillPct: Int = 75,
    val passengerCount: Int = 1,
    val avgPassengerKg: Double = 75.0,
    val cargoKg: Double = 15.0,
    val roofLoadKg: Double = 0.0,
    val ambientTempC: Double = 20.0,
    val tiresAreWarm: Boolean = false,
)

data class TireLoadCalculationBreakdown(
    val recommendedFrontPsi: Double,
    val recommendedRearPsi: Double,
    val coldBaseFrontPsi: Double,
    val coldBaseRearPsi: Double,
    val actualFrontAxleKg: Double,
    val actualRearAxleKg: Double,
    val refFrontAxleKg: Double,
    val refRearAxleKg: Double,
    val perWheelFrontKg: Double,
    val perWheelRearKg: Double,
    val maxTireLoadKg: Int,
    val fuelMassKg: Double,
    val passengerMassKg: Double,
    val cargoAndRoofMassKg: Double,
    val totalVehicleMassKg: Double,
    val tempDeltaPsi: Double,
    val warmTireOffsetPsi: Double,
    val isFrontOverloaded: Boolean,
    val isRearOverloaded: Boolean,
    val isClampedToMax: Boolean,
    val calculationSteps: List<String>,
)

enum class WheelActionSeverity {
    OK,
    ADJUST,
    WARNING,
    CRITICAL,
}

data class WheelRecommendation(
    val position: TirePosition,
    val targetPsi: Double,
    val actualPsi: Double?,
    val deltaPsi: Double?,
    val actionLabel: String,
    val severity: WheelActionSeverity,
    val tempWarning: Boolean,
    val lowBatteryWarning: Boolean,
)

data class TpmsObdProbeResult(
    val checkedAtMs: Long = System.currentTimeMillis(),
    val ecuResponded: Boolean,
    val summary: String,
    val moduleName: String = "",
    val decodedWheelPressuresPsi: Map<TirePosition, Double> = emptyMap(),
    val rawDetails: List<String> = emptyList(),
)

data class TpmsUiState(
    val connectionStatus: TpmsConnectionStatus = TpmsConnectionStatus.DISCONNECTED,
    val statusMessage: String? = null,
    val isScanning: Boolean = false,
    val isProbingObd: Boolean = false,
    val discoveredDevices: List<DiscoveredTpmsDevice> = emptyList(),
    val readings: Map<TirePosition, TpmsSensorReading> = emptyMap(),
    val loadConfig: TireLoadConfig = TireLoadConfig(),
    val obdProbeResult: TpmsObdProbeResult? = null,
    val rawLogLines: List<String> = emptyList(),
)
