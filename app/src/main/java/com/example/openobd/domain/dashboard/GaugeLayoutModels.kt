package com.example.openobd.domain.dashboard

import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
enum class TelemetryCategory(val label: String) {
    POWERTRAIN("Powertrain"),
    AIR_FUEL("Air & Fuel"),
    THERMAL("Thermal"),
    ELECTRICAL("Electrical"),
}

@Serializable
enum class GaugeTileStyle(val label: String) {
    MINI_ARC("Arc"),
    DIGITAL_BAR("Bar"),
}

/**
 * Primary selectable OBD-II telemetry metrics for the customizable racing dashboard.
 */
@Serializable
enum class TelemetryMetric(
    val shortLabel: String,
    val displayName: String,
    val pidHint: String,
    val category: TelemetryCategory,
    val minValue: Double,
    val maxValue: Double,
    val warningStart: Double? = null,
    val redlineStart: Double? = null,
    val isBipolar: Boolean = false,
) {
    RPM(
        shortLabel = "RPM",
        displayName = "Engine RPM",
        pidHint = "010C",
        category = TelemetryCategory.POWERTRAIN,
        minValue = 0.0,
        maxValue = 8000.0,
        warningStart = 5400.0,
        redlineStart = 6200.0,
    ),
    SPEED(
        shortLabel = "SPEED",
        displayName = "Vehicle Speed",
        pidHint = "010D",
        category = TelemetryCategory.POWERTRAIN,
        minValue = 0.0,
        maxValue = 260.0,
        warningStart = 180.0,
        redlineStart = 220.0,
    ),
    COOLANT_TEMP(
        shortLabel = "COOLANT",
        displayName = "Coolant Temp",
        pidHint = "0105",
        category = TelemetryCategory.THERMAL,
        minValue = 40.0,
        maxValue = 130.0,
        warningStart = 100.0,
        redlineStart = 105.0,
    ),
    BATTERY_VOLT(
        shortLabel = "VOLTS",
        displayName = "Battery Volt",
        pidHint = "0142",
        category = TelemetryCategory.ELECTRICAL,
        minValue = 10.0,
        maxValue = 16.0,
    ),
    THROTTLE(
        shortLabel = "THROTTLE",
        displayName = "Throttle Pos",
        pidHint = "0111",
        category = TelemetryCategory.POWERTRAIN,
        minValue = 0.0,
        maxValue = 100.0,
        warningStart = 85.0,
        redlineStart = 95.0,
    ),
    ENGINE_LOAD(
        shortLabel = "LOAD",
        displayName = "Engine Load",
        pidHint = "0104",
        category = TelemetryCategory.POWERTRAIN,
        minValue = 0.0,
        maxValue = 100.0,
        warningStart = 80.0,
        redlineStart = 92.0,
    ),
    MAP(
        shortLabel = "MAP",
        displayName = "Intake MAP",
        pidHint = "010B",
        category = TelemetryCategory.AIR_FUEL,
        minValue = 0.0,
        maxValue = 255.0,
        warningStart = 180.0,
        redlineStart = 220.0,
    ),
    MAF(
        shortLabel = "MAF",
        displayName = "MAF Air Flow",
        pidHint = "0110",
        category = TelemetryCategory.AIR_FUEL,
        minValue = 0.0,
        maxValue = 120.0,
    ),
    IAT(
        shortLabel = "IAT",
        displayName = "Intake Air Temp",
        pidHint = "010F",
        category = TelemetryCategory.THERMAL,
        minValue = -10.0,
        maxValue = 90.0,
        warningStart = 50.0,
        redlineStart = 65.0,
    ),
    STFT(
        shortLabel = "STFT B1",
        displayName = "STFT Bank 1",
        pidHint = "0106",
        category = TelemetryCategory.AIR_FUEL,
        minValue = -25.0,
        maxValue = 25.0,
        isBipolar = true,
    ),
    LTFT(
        shortLabel = "LTFT B1",
        displayName = "LTFT Bank 1",
        pidHint = "0107",
        category = TelemetryCategory.AIR_FUEL,
        minValue = -25.0,
        maxValue = 25.0,
        isBipolar = true,
    ),
    COMBINED_TRIM(
        shortLabel = "TRIM S+L",
        displayName = "Combined Trim",
        pidHint = "S+L",
        category = TelemetryCategory.AIR_FUEL,
        minValue = -30.0,
        maxValue = 30.0,
        isBipolar = true,
    ),
    FUEL_ECONOMY(
        shortLabel = "FUEL ECON",
        displayName = "Fuel Economy",
        pidHint = "CALC",
        category = TelemetryCategory.AIR_FUEL,
        minValue = 0.0,
        maxValue = 50.0,
    ),
    FUEL_FLOW(
        shortLabel = "BURN RATE",
        displayName = "Fuel Burn Rate",
        pidHint = "FLOW",
        category = TelemetryCategory.AIR_FUEL,
        minValue = 0.0,
        maxValue = 25.0,
    ),
    EFFICIENCY_SCORE(
        shortLabel = "ECO SCORE",
        displayName = "Trip Efficiency",
        pidHint = "TRIP",
        category = TelemetryCategory.POWERTRAIN,
        minValue = 0.0,
        maxValue = 100.0,
    );

    fun extractRaw(snapshot: VehicleHealthSnapshot?): Double? {
        if (snapshot == null) return null
        return when (this) {
            RPM -> snapshot.rpm
            SPEED -> snapshot.speedKmh
            COOLANT_TEMP -> snapshot.coolantTempC
            BATTERY_VOLT -> snapshot.voltageV
            THROTTLE -> snapshot.throttlePercent
            ENGINE_LOAD -> snapshot.engineLoadPercent
            MAP -> snapshot.mapKpa
            MAF -> snapshot.mafGramsPerSec
            IAT -> snapshot.intakeAirTempC
            STFT -> snapshot.stftPercent
            LTFT -> snapshot.ltftPercent
            COMBINED_TRIM -> snapshot.combinedFuelTrimPercent
            FUEL_ECONOMY, FUEL_FLOW, EFFICIENCY_SCORE -> null
        }
    }

    fun isWarning(snapshot: VehicleHealthSnapshot?): Boolean {
        val raw = extractRaw(snapshot) ?: return false
        return when (this) {
            RPM -> raw >= (warningStart ?: Double.MAX_VALUE) && raw < (redlineStart ?: Double.MAX_VALUE)
            COOLANT_TEMP -> raw in 100.0..105.0
            IAT -> raw in 50.0..65.0
            STFT, LTFT, COMBINED_TRIM -> abs(raw) in 10.0..15.0
            else -> warningStart != null && redlineStart != null && raw >= warningStart && raw < redlineStart
        }
    }

    fun isAlert(snapshot: VehicleHealthSnapshot?): Boolean {
        val raw = extractRaw(snapshot) ?: return false
        return when (this) {
            RPM -> raw >= (redlineStart ?: Double.MAX_VALUE)
            COOLANT_TEMP -> raw > 105.0
            BATTERY_VOLT -> {
                val rpm = snapshot?.rpm
                (rpm != null && rpm > 600.0 && (raw < 13.2 || raw > 14.9)) || (rpm == 0.0 && raw < 12.1)
            }
            STFT, LTFT, COMBINED_TRIM -> abs(raw) > 15.0
            else -> redlineStart != null && raw >= redlineStart
        }
    }

    fun normalizeFraction(
        raw: Double?,
        maxRpmOverride: Int = 8000,
    ): Float {
        if (raw == null) return 0f
        val effectiveMax = if (this == RPM) maxRpmOverride.toDouble() else maxValue
        return ((raw - minValue) / (effectiveMax - minValue)).toFloat().coerceIn(0f, 1f)
    }

    fun redlineFraction(
        maxRpmOverride: Int = 8000,
        redlineRpmOverride: Int = 6200,
    ): Float? {
        return when (this) {
            RPM -> ((redlineRpmOverride.toDouble() - minValue) / (maxRpmOverride.toDouble() - minValue))
                .toFloat().coerceIn(0.1f, 0.98f)
            BATTERY_VOLT, STFT, LTFT, COMBINED_TRIM, MAF -> null
            else -> redlineStart?.let {
                ((it - minValue) / (maxValue - minValue)).toFloat().coerceIn(0.1f, 0.98f)
            }
        }
    }

    fun formatValueOnly(raw: Double?, unitSystem: UnitSystem): Pair<String, String> {
        return when (this) {
            RPM -> (raw?.roundToInt()?.toString() ?: "--") to "rpm"
            SPEED -> UnitFormatter.formatSpeed(raw, unitSystem)
            COOLANT_TEMP, IAT -> UnitFormatter.formatTemp(raw, unitSystem)
            BATTERY_VOLT -> (raw?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "V"
            THROTTLE -> (raw?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "%"
            ENGINE_LOAD -> (raw?.let { String.format(Locale.US, "%.0f", it) } ?: "--") to "%"
            MAP -> UnitFormatter.formatPressure(raw, unitSystem)
            MAF -> (raw?.let { String.format(Locale.US, "%.2f", it) } ?: "--") to "g/s"
            STFT, LTFT, COMBINED_TRIM -> (raw?.let { String.format(Locale.US, "%+.1f", it) } ?: "--") to "%"
            FUEL_ECONOMY -> if (unitSystem == UnitSystem.METRIC) {
                (raw?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "L/100km"
            } else {
                (raw?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "MPG"
            }
            FUEL_FLOW -> if (unitSystem == UnitSystem.METRIC) {
                (raw?.let { String.format(Locale.US, "%.2f", it) } ?: "--") to "L/h"
            } else {
                (raw?.let { String.format(Locale.US, "%.2f", it) } ?: "--") to "gal/h"
            }
            EFFICIENCY_SCORE -> (raw?.roundToInt()?.toString() ?: "--") to "pts"
        }
    }

    fun formatMetric(
        snapshot: VehicleHealthSnapshot?,
        unitSystem: UnitSystem,
        peakRaw: Double? = null,
        usesAtrvFallback: Boolean = false,
        maxRpmOverride: Int = 8000,
        redlineRpmOverride: Int = 6200,
        fuelEconomy: FuelEconomySnapshot? = null,
    ): FormattedTelemetryValue {
        if (this == FUEL_ECONOMY || this == FUEL_FLOW || this == EFFICIENCY_SCORE) {
            return formatComputedFuelMetric(unitSystem, fuelEconomy)
        }
        val raw = extractRaw(snapshot)
        val (valueText, unitText) = formatValueOnly(raw, unitSystem)
        val peakText = peakRaw?.let { formatValueOnly(it, unitSystem).first }
        val resolvedHint = if (this == BATTERY_VOLT && usesAtrvFallback) "ATRV" else pidHint
        val alert = if (this == RPM && raw != null) raw >= redlineRpmOverride else isAlert(snapshot)
        val warn = if (this == RPM && raw != null) {
            raw >= (redlineRpmOverride - 800).coerceAtLeast(1000) && raw < redlineRpmOverride
        } else {
            isWarning(snapshot)
        }
        return FormattedTelemetryValue(
            metric = this,
            valueText = valueText,
            unitText = unitText,
            pidHint = resolvedHint,
            rawValue = raw,
            fraction = normalizeFraction(raw, maxRpmOverride),
            peakValueText = peakText,
            peakFraction = peakRaw?.let { normalizeFraction(it, maxRpmOverride) },
            isWarning = warn,
            isAlert = alert,
        )
    }

    private fun formatComputedFuelMetric(
        unitSystem: UnitSystem,
        economy: FuelEconomySnapshot?,
    ): FormattedTelemetryValue {
        if (economy == null || !economy.hasValidSample) {
            val emptyUnit = when (this) {
                FUEL_ECONOMY -> if (unitSystem == UnitSystem.METRIC) "L/100km" else "MPG"
                FUEL_FLOW -> if (unitSystem == UnitSystem.METRIC) "L/h" else "gal/h"
                else -> "pts"
            }
            return FormattedTelemetryValue(
                metric = this,
                valueText = "--",
                unitText = emptyUnit,
                pidHint = pidHint,
                rawValue = null,
                fraction = 0f,
                peakValueText = null,
                peakFraction = null,
                isWarning = false,
                isAlert = false,
            )
        }
        return when (this) {
            FUEL_ECONOMY -> {
                val (valText, unitText) = economy.formatInstant(unitSystem)
                val fraction = if (economy.isStationary) {
                    ((economy.fuelFlowLph ?: 0.0) / 6.0).toFloat().coerceIn(0f, 1f)
                } else if (unitSystem == UnitSystem.METRIC) {
                    ((economy.instantLPer100km ?: 0.0) / 20.0).toFloat().coerceIn(0f, 1f)
                } else {
                    ((economy.instantMpgUs ?: 0.0) / 50.0).toFloat().coerceIn(0f, 1f)
                }
                val avgText = economy.formatTripAvg(unitSystem).first.takeIf { it != "--" }
                FormattedTelemetryValue(
                    metric = this,
                    valueText = valText,
                    unitText = unitText,
                    pidHint = if (economy.isEstimatedFromMap) "EST" else "CALC",
                    rawValue = if (unitSystem == UnitSystem.METRIC) economy.instantLPer100km else economy.instantMpgUs,
                    fraction = fraction,
                    peakValueText = avgText,
                    peakFraction = null,
                    isWarning = (economy.instantLPer100km ?: 0.0) in 12.0..16.0,
                    isAlert = (economy.instantLPer100km ?: 0.0) > 16.0,
                )
            }
            FUEL_FLOW -> {
                val raw = if (unitSystem == UnitSystem.METRIC) economy.fuelFlowLph else economy.fuelFlowGph
                val (valText, unitText) = formatValueOnly(raw, unitSystem)
                FormattedTelemetryValue(
                    metric = this,
                    valueText = valText,
                    unitText = unitText,
                    pidHint = if (economy.isEstimatedFromMap) "EST" else "FLOW",
                    rawValue = raw,
                    fraction = ((economy.fuelFlowLph ?: 0.0) / 25.0).toFloat().coerceIn(0f, 1f),
                    peakValueText = null,
                    peakFraction = null,
                    isWarning = (economy.fuelFlowLph ?: 0.0) in 12.0..18.0,
                    isAlert = (economy.fuelFlowLph ?: 0.0) > 18.0,
                )
            }
            else -> FormattedTelemetryValue(
                metric = this,
                valueText = "${economy.efficiencyScore}",
                unitText = economy.grade.label,
                pidHint = "TRIP",
                rawValue = economy.efficiencyScore.toDouble(),
                fraction = (economy.efficiencyScore / 100f).coerceIn(0f, 1f),
                peakValueText = null,
                peakFraction = null,
                isWarning = economy.efficiencyScore in 50..64,
                isAlert = economy.efficiencyScore < 50,
            )
        }
    }

    /**
     * Tracks a meaningful session peak: largest absolute deviation for bipolar trims,
     * otherwise the highest observed value.
     */
    fun mergePeak(existing: Double?, incoming: Double): Double {
        if (existing == null) return incoming
        return if (isBipolar) {
            if (abs(incoming) >= abs(existing)) incoming else existing
        } else {
            maxOf(existing, incoming)
        }
    }
}

data class FormattedTelemetryValue(
    val metric: TelemetryMetric,
    val valueText: String,
    val unitText: String,
    val pidHint: String,
    val rawValue: Double?,
    val fraction: Float,
    val peakValueText: String?,
    val peakFraction: Float?,
    val isWarning: Boolean,
    val isAlert: Boolean,
)

@Serializable
data class DashboardLayoutConfig(
    val heroMetric: TelemetryMetric = TelemetryMetric.RPM,
    val heroSecondaryLeft: TelemetryMetric = TelemetryMetric.SPEED,
    val heroSecondaryRight: TelemetryMetric = TelemetryMetric.BATTERY_VOLT,
    val pinnedMetrics: List<TelemetryMetric> = listOf(
        TelemetryMetric.COOLANT_TEMP,
        TelemetryMetric.BATTERY_VOLT,
        TelemetryMetric.STFT,
        TelemetryMetric.LTFT,
        TelemetryMetric.MAF,
        TelemetryMetric.ENGINE_LOAD,
        TelemetryMetric.THROTTLE,
        TelemetryMetric.MAP,
        TelemetryMetric.IAT,
        TelemetryMetric.COMBINED_TRIM,
    ),
    val tileStyle: GaugeTileStyle = GaugeTileStyle.DIGITAL_BAR,
    val skinTheme: GaugeSkinTheme = GaugeSkinTheme.MOTORSPORT,
    val showShiftLights: Boolean = true,
    val maxRpm: Int = 8000,
    val redlineRpm: Int = 6200,
    val activePresetId: String? = DashboardPreset.STREET.id,
) {
    fun normalized(): DashboardLayoutConfig {
        val safeMaxRpm = maxRpm.coerceIn(5000, 12000)
        val safeRedline = redlineRpm.coerceIn(3000, safeMaxRpm - 500)
        val uniquePinned = pinnedMetrics.distinct().ifEmpty { DEFAULT.pinnedMetrics }
        return copy(
            pinnedMetrics = uniquePinned,
            maxRpm = safeMaxRpm,
            redlineRpm = safeRedline,
        )
    }

    fun movePinned(fromIndex: Int, toIndex: Int): DashboardLayoutConfig {
        if (fromIndex !in pinnedMetrics.indices || toIndex !in pinnedMetrics.indices || fromIndex == toIndex) {
            return this
        }
        val mutable = pinnedMetrics.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return copy(pinnedMetrics = mutable, activePresetId = null)
    }

    fun togglePinned(metric: TelemetryMetric): DashboardLayoutConfig {
        val current = pinnedMetrics.toMutableList()
        if (metric in current) {
            if (current.size <= 1) return this
            current.remove(metric)
        } else {
            current.add(metric)
        }
        return copy(pinnedMetrics = current, activePresetId = null)
    }

    fun promoteToHero(metric: TelemetryMetric): DashboardLayoutConfig {
        if (metric == heroMetric) return this
        val previousHero = heroMetric
        val updatedPinned = pinnedMetrics.map { if (it == metric) previousHero else it }.distinct()
        return copy(
            heroMetric = metric,
            pinnedMetrics = updatedPinned,
            activePresetId = null,
        )
    }

    companion object {
        val DEFAULT = DashboardLayoutConfig()
    }
}

enum class DashboardPreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val config: DashboardLayoutConfig,
) {
    STREET(
        id = "street",
        displayName = "Street",
        subtitle = "Full 10-PID diagnostic overview",
        config = DashboardLayoutConfig.DEFAULT,
    ),
    TRACK_ATTACK(
        id = "track",
        displayName = "Track",
        subtitle = "Arc gauges + shift lights for racing",
        config = DashboardLayoutConfig(
            heroMetric = TelemetryMetric.RPM,
            heroSecondaryLeft = TelemetryMetric.SPEED,
            heroSecondaryRight = TelemetryMetric.COOLANT_TEMP,
            pinnedMetrics = listOf(
                TelemetryMetric.THROTTLE,
                TelemetryMetric.ENGINE_LOAD,
                TelemetryMetric.COOLANT_TEMP,
                TelemetryMetric.IAT,
                TelemetryMetric.MAP,
                TelemetryMetric.BATTERY_VOLT,
            ),
            tileStyle = GaugeTileStyle.MINI_ARC,
            showShiftLights = true,
            maxRpm = 8000,
            redlineRpm = 6500,
            activePresetId = "track",
        ),
    ),
    FUEL_TUNE(
        id = "fuel_tune",
        displayName = "Fuel Trim",
        subtitle = "Airflow, load & lambda trim bars",
        config = DashboardLayoutConfig(
            heroMetric = TelemetryMetric.MAP,
            heroSecondaryLeft = TelemetryMetric.RPM,
            heroSecondaryRight = TelemetryMetric.COMBINED_TRIM,
            pinnedMetrics = listOf(
                TelemetryMetric.STFT,
                TelemetryMetric.LTFT,
                TelemetryMetric.COMBINED_TRIM,
                TelemetryMetric.MAF,
                TelemetryMetric.THROTTLE,
                TelemetryMetric.ENGINE_LOAD,
                TelemetryMetric.IAT,
                TelemetryMetric.COOLANT_TEMP,
            ),
            tileStyle = GaugeTileStyle.DIGITAL_BAR,
            showShiftLights = false,
            activePresetId = "fuel_tune",
        ),
    ),
    THERMAL(
        id = "thermal",
        displayName = "Thermal",
        subtitle = "Coolant, intake temp & charging",
        config = DashboardLayoutConfig(
            heroMetric = TelemetryMetric.COOLANT_TEMP,
            heroSecondaryLeft = TelemetryMetric.RPM,
            heroSecondaryRight = TelemetryMetric.BATTERY_VOLT,
            pinnedMetrics = listOf(
                TelemetryMetric.IAT,
                TelemetryMetric.BATTERY_VOLT,
                TelemetryMetric.ENGINE_LOAD,
                TelemetryMetric.RPM,
                TelemetryMetric.SPEED,
                TelemetryMetric.THROTTLE,
            ),
            tileStyle = GaugeTileStyle.MINI_ARC,
            showShiftLights = false,
            activePresetId = "thermal",
        ),
    ),
    ECO_TRIP(
        id = "eco_trip",
        displayName = "Eco Trip",
        subtitle = "MPG / L/100km & efficiency scoring",
        config = DashboardLayoutConfig(
            heroMetric = TelemetryMetric.EFFICIENCY_SCORE,
            heroSecondaryLeft = TelemetryMetric.FUEL_ECONOMY,
            heroSecondaryRight = TelemetryMetric.FUEL_FLOW,
            pinnedMetrics = listOf(
                TelemetryMetric.FUEL_ECONOMY,
                TelemetryMetric.FUEL_FLOW,
                TelemetryMetric.SPEED,
                TelemetryMetric.THROTTLE,
                TelemetryMetric.ENGINE_LOAD,
                TelemetryMetric.RPM,
            ),
            tileStyle = GaugeTileStyle.MINI_ARC,
            showShiftLights = false,
            activePresetId = "eco_trip",
        ),
    ),
}

object DashboardLayoutCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(config: DashboardLayoutConfig): String =
        json.encodeToString(DashboardLayoutConfig.serializer(), config.normalized())

    fun decode(raw: String?): DashboardLayoutConfig {
        if (raw.isNullOrBlank()) return DashboardLayoutConfig.DEFAULT
        return runCatching {
            json.decodeFromString(DashboardLayoutConfig.serializer(), raw).normalized()
        }.getOrDefault(DashboardLayoutConfig.DEFAULT)
    }
}
