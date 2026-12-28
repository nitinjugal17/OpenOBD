package com.example.openobd.domain.obd

import kotlinx.serialization.Serializable

@Serializable
data class DecodedVinInfo(
    val vin: String,
    val wmi: String,
    val manufacturer: String,
    val region: String,
    val modelYear: String?,
    val plantCode: String,
    val serialNumber: String,
    val checkDigitValid: Boolean?,
    val sourceCommand: String = "0902",
) {
    val shortSummary: String
        get() = listOfNotNull(modelYear, manufacturer).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { "VIN $vin" }
}

@Serializable
data class ReadinessMonitorStatus(
    val name: String,
    val supported: Boolean,
    val complete: Boolean,
    val isContinuous: Boolean,
)

@Serializable
data class MilAndReadinessSnapshot(
    val milOn: Boolean,
    val storedDtcCount: Int,
    val compressionIgnition: Boolean,
    val monitors: List<ReadinessMonitorStatus>,
    val rawHex: String = "",
) {
    val supportedCount: Int get() = monitors.count { it.supported }
    val completeCount: Int get() = monitors.count { it.supported && it.complete }
    val incompleteMonitors: List<ReadinessMonitorStatus> get() = monitors.filter { it.supported && !it.complete }
    val allReady: Boolean get() = supportedCount > 0 && incompleteMonitors.isEmpty()
}

@Serializable
data class EcuDeepInfo(
    val vinInfo: DecodedVinInfo? = null,
    val calibrationId: String? = null,
    val cvn: String? = null,
    val ecuName: String? = null,
    val protocolName: String = "AUTO",
    val protocolCode: String = "0",
    val adapterVersion: String = "ELM327",
    val batteryVoltageV: Double? = null,
    val obdStandardLabel: String? = null,
    val fuelTypeLabel: String? = null,
    val milReadiness: MilAndReadinessSnapshot? = null,
    val freezeFrameDtc: String? = null,
    val distanceWithMilKm: Double? = null,
    val distanceSinceClearKm: Double? = null,
    val warmupsSinceClear: Int? = null,
    val timeSinceClearMin: Double? = null,
    val runtimeSinceStartSec: Int? = null,
    val supportedMode01Pids: Set<Int> = emptySet(),
    val supportedMode09Pids: Set<Int> = emptySet(),
    val ethanolPct: Double? = null,
    val hybridBatteryPct: Double? = null,
    val detectedModules: List<String> = emptyList(),
    val hardwarePartNumber: String? = null,
    val softwareVersion: String? = null,
    val ecuArchitectureVersion: String? = null,
    val healthReport: EcuHealthReport? = null,
    val scannedAtMs: Long = 0L,
)

enum class CleanupStepStatus {
    PENDING,
    RUNNING,
    SUCCESS,
    WARNING,
    ERROR,
    SKIPPED,
}

enum class DtcCleanupOutcome {
    VERIFIED_CLEAN,
    PERMANENT_REMAIN,
    ACTIVE_FAULT_PERSISTED,
    LOCKED_BY_SAFETY,
    CLEAR_FAILED,
}

data class DtcCleanupStep(
    val title: String,
    val command: String,
    val status: CleanupStepStatus,
    val detail: String,
)

data class DtcCleanupReport(
    val outcome: DtcCleanupOutcome,
    val summary: String,
    val beforeStoredCount: Int,
    val beforePendingCount: Int,
    val beforePermanentCount: Int,
    val afterStoredCount: Int,
    val afterPendingCount: Int,
    val afterPermanentCount: Int,
    val milBeforeOn: Boolean?,
    val milAfterOn: Boolean?,
    val distanceSinceClearKmAfter: Double?,
    val freezeFrameCleared: Boolean,
    val steps: List<DtcCleanupStep>,
    val completedAtMs: Long = System.currentTimeMillis(),
)

enum class EcuLockCapability(val badge: String) {
    APP_SAFETY_LOCK("SAFETY LOCK"),
    SIMULATED("SIMULATED"),
    SUPPORTED_LIVE("SUPPORTED"),
    GATEWAY_READ_ONLY("READ-ONLY"),
    NOT_PROBED("NOT PROBED"),
}

data class VehicleLockState(
    val dtcClearLocked: Boolean = true,
    val ecuSettingsLocked: Boolean = true,
    val doorsLocked: Boolean? = null,
    val autoLockAtSpeed: Boolean? = null,
    val lockHornChirp: Boolean? = null,
    val bodyCapability: EcuLockCapability = EcuLockCapability.NOT_PROBED,
    val lastActionMessage: String? = null,
    val isBusy: Boolean = false,
)

/**
 * Standard ELM327 ATSP protocol options covering vehicles globally
 * (CAN 11/29-bit, ISO 14230-4 KWP2000, ISO 9141-2, SAE J1850 PWM/VPW).
 */
enum class ElmProtocolOption(val code: String, val label: String, val regionHint: String) {
    AUTO("0", "Auto Detect", "Recommended for all cars"),
    J1850_PWM("1", "J1850 PWM", "Ford pre-2008"),
    J1850_VPW("2", "J1850 VPW", "GM / Chrysler pre-2008"),
    ISO_9141("3", "ISO 9141-2", "Asian & Euro pre-2004"),
    KWP_5BAUD("4", "KWP2000 5-baud", "Euro & Asian 2001–2008"),
    KWP_FAST("5", "KWP2000 Fast", "Modern K-line vehicles"),
    CAN_11_500("6", "CAN 11-bit / 500k", "Most cars 2008+"),
    CAN_29_500("7", "CAN 29-bit / 500k", "Honda / Volvo / newer CAN"),
    CAN_11_250("8", "CAN 11-bit / 250k", "Heavy duty & select CAN"),
    CAN_29_250("9", "CAN 29-bit / 250k", "Commercial / select CAN"),
    ;

    companion object {
        fun fromAtdpn(raw: String): ElmProtocolOption {
            val cleaned = raw.trim().uppercase().removePrefix("A")
            return entries.firstOrNull { it.code == cleaned } ?: AUTO
        }
    }
}
