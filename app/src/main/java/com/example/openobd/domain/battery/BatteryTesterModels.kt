package com.example.openobd.domain.battery

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToInt

@Serializable
enum class BatteryChemistry(
    val displayName: String,
    val nominalFullV: Double,
    val nominalEmptyV: Double,
    val maxChargeV: Double,
    val minChargeV: Double,
    val idealResistanceMohm: Double,
) {
    FLOODED("Flooded / Wet", 12.66, 11.89, 14.70, 13.50, 4.5),
    AGM_FLAT("AGM Flat Plate", 12.82, 11.92, 14.80, 13.60, 3.6),
    AGM_SPIRAL("AGM Spiral", 12.86, 11.95, 14.80, 13.60, 3.2),
    EFB("EFB (Start-Stop)", 12.74, 11.90, 14.75, 13.55, 4.0),
    GEL("GEL Deep Cycle", 12.85, 11.96, 14.40, 13.40, 4.2),
    LIFEPO4("LiFePO4 12V", 13.40, 12.00, 14.60, 13.60, 2.5),
}

@Serializable
enum class BatteryRatingStandard(
    val label: String,
    val ccaFactor: Double,
) {
    CCA("CCA", 1.0),
    SAE("SAE", 1.0),
    EN("EN", 0.94),
    DIN("DIN", 1.65),
    IEC("IEC", 1.48),
    CA("CA", 0.80),
    MCA("MCA", 0.77),
    JIS("JIS (eq.)", 1.0),
}

@Serializable
enum class BatteryProtocolKind(val label: String, val shortLabel: String) {
    KONNWEI_BLE("Konnwei BLE (BK/KW)", "KONNWEI"),
    BM2_BM6_BLE("BM2 / BM6 BLE Monitor", "BM2/BM6"),
    OPEN_HW_JSON_CSV("Open Hardware (ESP32/INA226)", "OPEN-HW"),
    STANDARD_BLE_BAS("Standard BLE Battery (0x180F)", "BLE-BAS"),
    OBD_ADAPTER_FEED("OBD-II Adapter Voltage Feed", "OBD-V"),
    SIMULATION("Bench Safety Simulation", "SIM"),
}

@Serializable
enum class BatteryTestType(val label: String) {
    FULL_SUITE("Full Suite"),
    HEALTH("Battery Health"),
    CRANKING("Cranking Test"),
    CHARGING("Charging & Ripple"),
    LIVE_LOG("Live Log"),
}

@Serializable
enum class BatteryOverallVerdict(val label: String) {
    GOOD("GOOD BATTERY"),
    GOOD_RECHARGE("GOOD — RECHARGE"),
    CHARGE_RETEST("CHARGE & RETEST"),
    REPLACE("REPLACE BATTERY"),
    BAD_CELL("BAD CELL — REPLACE"),
    PENDING("READY TO TEST"),
}

@Serializable
data class BatteryConfig(
    val chemistry: BatteryChemistry = BatteryChemistry.AGM_FLAT,
    val standard: BatteryRatingStandard = BatteryRatingStandard.CCA,
    val ratedValue: Int = 680,
    val ambientTempC: Double = 22.0,
) {
    val ratedCcaEquivalent: Int
        get() = (ratedValue * standard.ccaFactor).roundToInt().coerceIn(50, 3000)
}

@Serializable
data class BatteryWaveformSample(
    val offsetMs: Long,
    val voltageV: Double,
    val currentA: Double? = null,
    val temperatureC: Double? = null,
    val resistanceMohm: Double? = null,
)

data class DiscoveredBatteryDevice(
    val id: String,
    val name: String,
    val address: String,
    val rssi: Int? = null,
    val protocolHint: BatteryProtocolKind,
    val isSignatureMatch: Boolean = false,
)

data class LiveBatteryReading(
    val voltageV: Double,
    val currentA: Double? = null,
    val temperatureC: Double? = null,
    val resistanceMohm: Double? = null,
    val reportedCca: Int? = null,
    val reportedSocPct: Double? = null,
    val reportedSohPct: Double? = null,
    val protocolKind: BatteryProtocolKind = BatteryProtocolKind.OPEN_HW_JSON_CSV,
    val rawFrame: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
)

data class BatteryHealthResult(
    val restingVoltageV: Double,
    val socPct: Double,
    val sohPct: Double,
    val measuredCca: Int,
    val internalResistanceMohm: Double,
    val verdict: BatteryOverallVerdict,
    val recommendation: String,
)

data class CrankingTestResult(
    val minVoltageV: Double,
    val recoveryVoltageV: Double,
    val sagDropV: Double,
    val durationMs: Long,
    val verdictLabel: String,
    val isHealthy: Boolean,
    val peakCrankAmpsA: Double? = null,
    val avgCrankAmpsA: Double? = null,
    val crankMahUsed: Double? = null,
    val ampBasisBadge: String = "EST",
)

data class ChargingTestResult(
    val idleVoltageV: Double,
    val loadedVoltageV: Double,
    val rippleMv: Double,
    val verdictLabel: String,
    val isHealthy: Boolean,
)

@Serializable
data class SavedBatteryTest(
    val id: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val vehicleLabel: String = "",
    val hardwareName: String = "",
    val protocolKind: BatteryProtocolKind = BatteryProtocolKind.OPEN_HW_JSON_CSV,
    val testType: BatteryTestType = BatteryTestType.FULL_SUITE,
    val chemistry: BatteryChemistry = BatteryChemistry.AGM_FLAT,
    val standard: BatteryRatingStandard = BatteryRatingStandard.CCA,
    val ratedCca: Int = 680,
    val ambientTempC: Double = 22.0,
    val restingVoltageV: Double = 0.0,
    val socPct: Double = 0.0,
    val sohPct: Double = 0.0,
    val measuredCca: Int = 0,
    val internalResistanceMohm: Double = 0.0,
    val crankingMinV: Double? = null,
    val crankingDurationMs: Long? = null,
    val crankingVerdict: String = "",
    val chargingIdleV: Double? = null,
    val chargingLoadedV: Double? = null,
    val rippleMv: Double? = null,
    val chargingVerdict: String = "",
    val overallVerdict: BatteryOverallVerdict = BatteryOverallVerdict.PENDING,
    val notes: String = "",
    val isSimulated: Boolean = false,
    val waveform: List<BatteryWaveformSample> = emptyList(),
) {
    fun formatShareReportText(): String = buildString {
        appendLine("OpenOBD AI — Battery Diagnostic Report")
        if (isSimulated) appendLine("[SAFETY SIMULATION MODE — NOT LIVE HARDWARE]")
        appendLine("Vehicle: ${vehicleLabel.ifBlank { "Unspecified" }}")
        appendLine("Hardware: $hardwareName (${protocolKind.label})")
        appendLine("Battery Spec: ${chemistry.displayName} · $ratedCca ${standard.label} · ${"%.1f".format(Locale.US, ambientTempC)}°C")
        appendLine("Verdict: ${overallVerdict.label}")
        appendLine()
        appendLine("--- Battery Health ---")
        appendLine("Resting Voltage: ${"%.2f".format(Locale.US, restingVoltageV)} V")
        appendLine("State of Charge (SOC): ${"%.0f".format(Locale.US, socPct)}%")
        appendLine("State of Health (SOH): ${"%.0f".format(Locale.US, sohPct)}%")
        appendLine("Measured CCA: $measuredCca CCA")
        appendLine("Internal Resistance: ${"%.2f".format(Locale.US, internalResistanceMohm)} mΩ")
        if (crankingMinV != null) {
            appendLine()
            appendLine("--- Cranking / Starter Test ---")
            appendLine("Minimum Voltage: ${"%.2f".format(Locale.US, crankingMinV)} V")
            crankingDurationMs?.let { appendLine("Crank Duration: $it ms") }
            if (crankingVerdict.isNotBlank()) appendLine("Result: $crankingVerdict")
        }
        if (chargingIdleV != null || chargingLoadedV != null) {
            appendLine()
            appendLine("--- Charging / Alternator Test ---")
            chargingIdleV?.let { appendLine("Idle Voltage: ${"%.2f".format(Locale.US, it)} V") }
            chargingLoadedV?.let { appendLine("Loaded (2.5k RPM): ${"%.2f".format(Locale.US, it)} V") }
            rippleMv?.let { appendLine("Diode Ripple: ${"%.0f".format(Locale.US, it)} mV p-p") }
            if (chargingVerdict.isNotBlank()) appendLine("Result: $chargingVerdict")
        }
        if (notes.isNotBlank()) {
            appendLine()
            appendLine("Notes: $notes")
        }
    }.trimEnd()

    fun toCsvRow(): String {
        val safeVehicle = vehicleLabel.replace(",", " ")
        val safeHw = hardwareName.replace(",", " ")
        return listOf(
            id,
            timestampMs,
            safeVehicle,
            safeHw,
            protocolKind.name,
            testType.name,
            chemistry.name,
            standard.name,
            ratedCca,
            "%.1f".format(Locale.US, ambientTempC),
            "%.2f".format(Locale.US, restingVoltageV),
            "%.1f".format(Locale.US, socPct),
            "%.1f".format(Locale.US, sohPct),
            measuredCca,
            "%.2f".format(Locale.US, internalResistanceMohm),
            crankingMinV?.let { "%.2f".format(Locale.US, it) } ?: "",
            crankingDurationMs ?: "",
            crankingVerdict.replace(",", " "),
            chargingIdleV?.let { "%.2f".format(Locale.US, it) } ?: "",
            chargingLoadedV?.let { "%.2f".format(Locale.US, it) } ?: "",
            rippleMv?.let { "%.0f".format(Locale.US, it) } ?: "",
            chargingVerdict.replace(",", " "),
            overallVerdict.name,
            isSimulated,
        ).joinToString(",")
    }

    companion object {
        const val CSV_HEADER =
            "id,timestampMs,vehicle,hardware,protocol,testType,chemistry,standard,ratedCca,tempC," +
                "restingV,socPct,sohPct,measuredCca,resistanceMohm,crankingMinV,crankingMs,crankingVerdict," +
                "chargingIdleV,chargingLoadedV,rippleMv,chargingVerdict,overallVerdict,isSimulated"
    }
}

enum class BatteryConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    SIMULATING,
    OBD_FEED,
    ERROR,
}

data class ParasiticDrawResult(
    val drawMa: Double,
    val estDaysToFiftyPct: Double,
    val verdictLabel: String,
    val isHealthy: Boolean,
    val guidance: String,
)

data class CableVoltageDropResult(
    val dropVoltageV: Double,
    val loadCurrentA: Double?,
    val verdictLabel: String,
    val isHealthy: Boolean,
    val guidance: String,
)

data class BatteryDeltaComparison(
    val deltaSohPct: Double,
    val deltaResistanceMohm: Double,
    val deltaVoltageV: Double,
    val previousDateMs: Long,
)

data class BmsChecklistItem(
    val id: String,
    val title: String,
    val detail: String,
    val critical: Boolean = false,
)

data class BatteryTesterUiState(
    val connectionStatus: BatteryConnectionStatus = BatteryConnectionStatus.DISCONNECTED,
    val connectedDeviceName: String = "",
    val connectedDeviceAddress: String = "",
    val activeProtocol: BatteryProtocolKind = BatteryProtocolKind.KONNWEI_BLE,
    val statusMessage: String? = null,
    val isScanning: Boolean = false,
    val discoveredDevices: List<DiscoveredBatteryDevice> = emptyList(),
    val config: BatteryConfig = BatteryConfig(),
    val liveReading: LiveBatteryReading? = null,
    val liveWaveform: List<BatteryWaveformSample> = emptyList(),
    val healthResult: BatteryHealthResult? = null,
    val crankingResult: CrankingTestResult? = null,
    val chargingResult: ChargingTestResult? = null,
    val parasiticDrawResult: ParasiticDrawResult? = null,
    val cableDropResult: CableVoltageDropResult? = null,
    val obdBatterySnapshot: ObdBatterySnapshot? = null,
    val bmsChecklistDoneIds: Set<String> = emptySet(),
    val activeTestProgress: String? = null,
    val isRunningTest: Boolean = false,
    val rawLogLines: List<String> = emptyList(),
    val lastSavedTestId: Long? = null,
)
