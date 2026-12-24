package com.example.openobd.domain.anomaly

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class UnitSystem(val displayName: String) {
    METRIC("Metric (km/h, °C)"),
    IMPERIAL("Imperial (mph, °F)"),
}

object UnitFormatter {
    fun formatSpeed(kmh: Double?, units: UnitSystem): Pair<String, String> = when {
        kmh == null -> "--" to if (units == UnitSystem.METRIC) "km/h" else "mph"
        units == UnitSystem.METRIC -> "${kmh.roundToInt()}" to "km/h"
        else -> "${(kmh * 0.621371).roundToInt()}" to "mph"
    }

    fun formatTemp(celsius: Double?, units: UnitSystem): Pair<String, String> = when {
        celsius == null -> "--" to if (units == UnitSystem.METRIC) "°C" else "°F"
        units == UnitSystem.METRIC -> "${celsius.roundToInt()}" to "°C"
        else -> "${((celsius * 9.0 / 5.0) + 32.0).roundToInt()}" to "°F"
    }

    fun formatPressure(kpa: Double?, units: UnitSystem): Pair<String, String> = when {
        kpa == null -> "--" to if (units == UnitSystem.METRIC) "kPa" else "psi"
        units == UnitSystem.METRIC -> "${kpa.roundToInt()}" to "kPa"
        else -> String.format(java.util.Locale.US, "%.1f", kpa * 0.145038) to "psi"
    }
}

data class VehicleHealthSnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val coolantTempC: Double? = null,
    val intakeAirTempC: Double? = null,
    val mafGramsPerSec: Double? = null,
    val throttlePercent: Double? = null,
    val engineLoadPercent: Double? = null,
    val stftPercent: Double? = null,
    val ltftPercent: Double? = null,
    val mapKpa: Double? = null,
    val voltageV: Double? = null,
) {
    val combinedFuelTrimPercent: Double?
        get() = if (stftPercent != null && ltftPercent != null) stftPercent + ltftPercent else null
}

data class MetricStats(
    val min: Double,
    val max: Double,
    val avg: Double,
) {
    fun format(decimals: Int = 1): String {
        val pattern = "%.${decimals}f"
        return "min ${pattern.format(java.util.Locale.US, min)} / avg ${pattern.format(java.util.Locale.US, avg)} / max ${pattern.format(java.util.Locale.US, max)}"
    }
}

data class TelemetryTrendSummary(
    val sampleCount: Int,
    val windowSeconds: Long,
    val rpm: MetricStats? = null,
    val speedKmh: MetricStats? = null,
    val coolantC: MetricStats? = null,
    val iatC: MetricStats? = null,
    val stft: MetricStats? = null,
    val ltft: MetricStats? = null,
    val voltage: MetricStats? = null,
    val maf: MetricStats? = null,
    val load: MetricStats? = null,
    val throttle: MetricStats? = null,
    val mapKpa: MetricStats? = null,
) {
    fun toPromptBlock(units: UnitSystem): String {
        if (sampleCount == 0) return "No live telemetry samples recorded yet."
        val sb = StringBuilder()
        sb.appendLine("Window: ${windowSeconds}s ($sampleCount samples, units: ${units.displayName})")
        rpm?.let { sb.appendLine("- RPM: ${it.format(0)} rpm") }
        speedKmh?.let {
            val factor = if (units == UnitSystem.METRIC) 1.0 else 0.621371
            val unit = if (units == UnitSystem.METRIC) "km/h" else "mph"
            sb.appendLine("- Speed: ${MetricStats(it.min * factor, it.max * factor, it.avg * factor).format(0)} $unit")
        }
        coolantC?.let {
            val conv: (Double) -> Double = { c -> if (units == UnitSystem.METRIC) c else (c * 9.0 / 5.0) + 32.0 }
            val unit = if (units == UnitSystem.METRIC) "°C" else "°F"
            sb.appendLine("- Coolant Temp: ${MetricStats(conv(it.min), conv(it.max), conv(it.avg)).format(1)} $unit")
        }
        iatC?.let {
            val conv: (Double) -> Double = { c -> if (units == UnitSystem.METRIC) c else (c * 9.0 / 5.0) + 32.0 }
            val unit = if (units == UnitSystem.METRIC) "°C" else "°F"
            sb.appendLine("- Intake Air Temp: ${MetricStats(conv(it.min), conv(it.max), conv(it.avg)).format(1)} $unit")
        }
        stft?.let { sb.appendLine("- STFT Bank 1: ${it.format(1)} %") }
        ltft?.let { sb.appendLine("- LTFT Bank 1: ${it.format(1)} %") }
        voltage?.let { sb.appendLine("- Battery/Module Voltage: ${it.format(2)} V") }
        maf?.let { sb.appendLine("- MAF Air Flow: ${it.format(2)} g/s") }
        load?.let { sb.appendLine("- Engine Load: ${it.format(1)} %") }
        throttle?.let { sb.appendLine("- Throttle Position: ${it.format(1)} %") }
        mapKpa?.let { sb.appendLine("- Intake MAP: ${it.format(0)} kPa") }
        return sb.toString().trimEnd()
    }
}
