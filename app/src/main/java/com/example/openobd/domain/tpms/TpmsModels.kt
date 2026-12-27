package com.example.openobd.domain.tpms

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
enum class TirePosition(
    val shortLabel: String,
    val fullLabel: String,
    val isFront: Boolean,
    val isSpare: Boolean = false,
) {
    FL("FL", "Front Left", isFront = true),
    FR("FR", "Front Right", isFront = true),
    RL("RL", "Rear Left", isFront = false),
    RR("RR", "Rear Right", isFront = false),
    SPARE("SP", "Spare (Stepney)", isFront = false, isSpare = true);

    companion object {
        val ROAD_WHEELS: List<TirePosition> = listOf(FL, FR, RL, RR)
    }
}

@Serializable
enum class TpmsDecoderProfile(val label: String, val description: String) {
    AUTO("Auto Detect", "Tries JK Treel, BR 16/18B, Sysgration, Generic 6–12B & Open-HW"),
    JK_TREEL_SMART("JK Treel / Smart Tyre", "B1M4-4 & TR414 kits (0x0001/0x0100 80:EA:CA, 0xFBB0 & unencrypted iBeacon)"),
    BR_16_18B_LE("BR / Jansite 16–18B", "Little-endian Pa & °C×100 (BR, SYST, Jansite, S2)"),
    SYST_BE_KPA_X10("BE Valve 7–15B", "Big-endian kPa×10 / kPa (Sensy, valve clones)"),
    GENERIC_6B_KPA_X10("Compact 6B kPa×10", "6–10 byte [pos, pHi, pLo, temp+40, batt, flags]"),
    OPEN_HW_TEXT("Open-HW Text", "ESP32 JSON / KV / CSV UTF-8 packets"),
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
    val deviceAddress: String = "",
    val decoderUsed: String = "",
    val rssi: Int? = null,
    val isStale: Boolean = false,
)

@Serializable
data class DiscoveredTpmsDevice(
    val id: String,
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val isAdvertisementSensor: Boolean = false,
    val isReceiverGatt: Boolean = false,
    val serviceUuids: List<String> = emptyList(),
    val mfgCompanyIds: List<Int> = emptyList(),
    val rawPreviewHex: String = "",
    val isLikelyTpms: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis(),
    val previewPsi: Double? = null,
    val previewTempC: Double? = null,
    val previewBatteryPct: Int? = null,
    val previewSensorId: String = "",
    val previewDecoder: String = "",
    val packetCount: Int = 1,
    val previewCompanyId: Int? = null,
    val rawAdHex: String = "",
)

/**
 * Live BLE advertising / GATT packet snapshot captured for the debugging HUD.
 * Keeps both the raw bytes and decoded/calibrated values side-by-side.
 */
data class TpmsDebugPacket(
    val id: Long,
    val timestampMs: Long,
    val sourceType: String,
    val deviceName: String,
    val deviceAddress: String,
    val rssi: Int?,
    val companyId: Int?,
    val serviceUuids: List<String>,
    val payloadHex: String,
    val rawAdHex: String = "",
    val byteCount: Int = 0,
    val mappedPosition: TirePosition? = null,
    val mappedName: String? = null,
    val profileUsed: TpmsDecoderProfile = TpmsDecoderProfile.AUTO,
    val decodedOk: Boolean = false,
    val decoderUsed: String = "",
    val rawPsi: Double? = null,
    val rawTempC: Double? = null,
    val calibratedPsi: Double? = null,
    val calibratedTempC: Double? = null,
    val batteryPct: Int? = null,
    val sensorId: String = "",
    val isLeaking: Boolean = false,
    val note: String = "",
)

@Serializable
data class SavedTpmsSensor(
    val address: String,
    val name: String,
    val sensorId: String = "",
    val position: TirePosition,
    val isReceiverGatt: Boolean = false,
    val lastSeenMs: Long? = null,
    val lastPressurePsi: Double? = null,
    val lastTempC: Double? = null,
    val lastBatteryPct: Int? = null,
    val decoderProfile: TpmsDecoderProfile = TpmsDecoderProfile.AUTO,
    val pressureOffsetPsi: Double = 0.0,
    val tempOffsetC: Double = 0.0,
    val notes: String = "",
    val enabled: Boolean = true,
    val lastRssi: Int? = null,
    val lastRawHex: String = "",
    val lastDecoderUsed: String = "",
    val lastMfgCompanyId: Int? = null,
    val lastServiceUuids: List<String> = emptyList(),
    val aesKeyHex: String = "",
)

@Serializable
data class TpmsMonitoringConfig(
    val spareEnabled: Boolean = true,
    val spareTargetPsi: Double = 36.0,
    val isSpaceSaverSpare: Boolean = false,
    val maxPressureDeltaPsi: Double = 3.0,
    val maxTempDeltaC: Double = 10.0,
    val maxTireTempC: Double = 70.0,
    val lowPressureWarnDeltaPsi: Double = 5.0,
    val highPressureWarnDeltaPsi: Double = 5.0,
    val staleTimeoutSec: Int = 120,
    val lowBatteryThresholdPct: Int = 20,
    val continuousMonitorEnabled: Boolean = true,
    val autoIncludeAllBleSensors: Boolean = true,
    val pressureUnit: TpmsPressureUnit = TpmsPressureUnit.PSI,
    val tempUnit: TpmsTempUnit = TpmsTempUnit.CELSIUS,
    val massUnit: TpmsMassUnit = TpmsMassUnit.KG,
    val volumeUnit: TpmsVolumeUnit = TpmsVolumeUnit.LITERS,
    val autoSyncObdVehicleDetails: Boolean = true,
    val checkSpeedRatingLimit: Boolean = true,
)

@Serializable
data class TpmsBackupBundle(
    val version: Int = 2,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val sensors: List<SavedTpmsSensor> = emptyList(),
    val monitoringConfig: TpmsMonitoringConfig = TpmsMonitoringConfig(),
    val loadConfig: TireLoadConfig? = null,
)

object SavedTpmsSensorsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encode(list: List<SavedTpmsSensor>): String =
        runCatching { json.encodeToString(ListSerializer(SavedTpmsSensor.serializer()), list) }
            .getOrDefault("[]")

    fun decode(raw: String?): List<SavedTpmsSensor> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(SavedTpmsSensor.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun encodeMonitoringConfig(config: TpmsMonitoringConfig): String =
        runCatching { json.encodeToString(TpmsMonitoringConfig.serializer(), config) }
            .getOrDefault("{}")

    fun decodeMonitoringConfig(raw: String?): TpmsMonitoringConfig {
        if (raw.isNullOrBlank()) return TpmsMonitoringConfig()
        return runCatching {
            json.decodeFromString(TpmsMonitoringConfig.serializer(), raw)
        }.getOrDefault(TpmsMonitoringConfig())
    }

    fun encodeLoadConfig(config: TireLoadConfig): String =
        runCatching { json.encodeToString(TireLoadConfig.serializer(), config) }
            .getOrDefault("{}")

    fun decodeLoadConfig(raw: String?): TireLoadConfig? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(TireLoadConfig.serializer(), raw)
        }.getOrNull()
    }

    fun encodeBackup(
        sensors: List<SavedTpmsSensor>,
        config: TpmsMonitoringConfig,
        loadConfig: TireLoadConfig? = null,
    ): String =
        runCatching {
            json.encodeToString(
                TpmsBackupBundle.serializer(),
                TpmsBackupBundle(
                    sensors = sensors,
                    monitoringConfig = config,
                    loadConfig = loadConfig,
                ),
            )
        }.getOrDefault("{}")

    fun decodeBackup(raw: String?): TpmsBackupBundle? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(TpmsBackupBundle.serializer(), raw.trim())
        }.getOrNull()
    }
}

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
    val tireSizeCode: String = "",
    val speedRating: TireSpeedRating = TireSpeedRating.H,
    val nitrogenFilled: Boolean = false,
    val minTreadDepthMm: Double = 3.0,
    val measuredTreadDepthMm: Double? = null,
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

enum class TpmsDiscrepancyCategory(val label: String) {
    LEAK("Leak Alert"),
    AXLE_IMBALANCE("Axle Pressure Δ"),
    TEMP_IMBALANCE("Axle Temp Δ"),
    LOW_PRESSURE("Low Pressure"),
    OVER_PRESSURE("High Pressure"),
    SPARE_ALERT("Spare / Stepney"),
    STALE_SENSOR("Signal Lost / Stale"),
    LOW_BATTERY("Sensor Battery"),
    DUPLICATE_SENSOR("Mapping Conflict"),
    OVERLOAD("Load Rating"),
    THERMAL_LIMIT("Overheat Alert"),
    COLD_WEATHER("Cold Weather"),
    SPEED_RATING("Speed Rating"),
    TREAD_DEPTH("Tread Depth"),
}

data class TpmsDiscrepancy(
    val id: String,
    val severity: WheelActionSeverity,
    val category: TpmsDiscrepancyCategory,
    val title: String,
    val detail: String,
    val affectedPositions: List<TirePosition> = emptyList(),
)

data class WheelRecommendation(
    val position: TirePosition,
    val targetPsi: Double,
    val actualPsi: Double?,
    val deltaPsi: Double?,
    val actionLabel: String,
    val severity: WheelActionSeverity,
    val tempWarning: Boolean,
    val lowBatteryWarning: Boolean,
    val isStale: Boolean = false,
    val isMapped: Boolean = true,
    val isPaused: Boolean = false,
)

data class TpmsObdProbeResult(
    val checkedAtMs: Long = System.currentTimeMillis(),
    val ecuResponded: Boolean,
    val summary: String,
    val moduleName: String = "",
    val decodedWheelPressuresPsi: Map<TirePosition, Double> = emptyMap(),
    val rawDetails: List<String> = emptyList(),
)

enum class TpmsRadioMode(val label: String) {
    BUILTIN_BLE("Built-in BLE"),
    USB_BT_OTG("USB BT OTG"),
}

data class TpmsLiveTestState(
    val running: Boolean = false,
    val completed: Boolean = false,
    val durationSec: Int = 60,
    val refreshIntervalSec: Int = 0,
    val startedAtMs: Long = 0L,
    val elapsedSec: Int = 0,
    val radioMode: TpmsRadioMode = TpmsRadioMode.BUILTIN_BLE,
    val gattProbeTargetMac: String? = null,
    val gattProbeMessage: String? = null,
)

data class TpmsUiState(
    val connectionStatus: TpmsConnectionStatus = TpmsConnectionStatus.DISCONNECTED,
    val statusMessage: String? = null,
    val isScanning: Boolean = false,
    val isProbingObd: Boolean = false,
    val discoveredDevices: List<DiscoveredTpmsDevice> = emptyList(),
    val savedSensors: List<SavedTpmsSensor> = emptyList(),
    val monitoringConfig: TpmsMonitoringConfig = TpmsMonitoringConfig(),
    val showAllNearbyBle: Boolean = true,
    val autoRelinkEnabled: Boolean = true,
    val linkedReceiverAddress: String? = null,
    val readings: Map<TirePosition, TpmsSensorReading> = emptyMap(),
    val loadConfig: TireLoadConfig = TireLoadConfig(),
    val obdProbeResult: TpmsObdProbeResult? = null,
    val discrepancies: List<TpmsDiscrepancy> = emptyList(),
    val isStorageEncrypted: Boolean = true,
    val lastMonitorTickMs: Long = 0L,
    val obdVehicleContext: TpmsObdVehicleContext = TpmsObdVehicleContext(),
    val isSyncingObdVehicle: Boolean = false,
    val rawLogLines: List<String> = emptyList(),
    val debugPackets: List<TpmsDebugPacket> = emptyList(),
    val gattServices: List<GattServiceSnapshot> = emptyList(),
    val usbBtState: com.example.openobd.domain.transport.UsbBtAdapterState = com.example.openobd.domain.transport.UsbBtAdapterState(),
    val liveTestState: TpmsLiveTestState = TpmsLiveTestState(),
)
