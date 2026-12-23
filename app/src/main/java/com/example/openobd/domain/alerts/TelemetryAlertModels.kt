package com.example.openobd.domain.alerts

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.TelemetryMetric
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Serializable
enum class AlertDirection(val label: String, val symbol: String) {
    ABOVE("Exceeds Max", ">"),
    BELOW("Drops Below Min", "<"),
}

@Serializable
enum class AlertToneStyle(val label: String) {
    SIREN("Urgent"),
    BEEP("Beep"),
    CHIME("Chime"),
    NONE("Visual Only"),
}

/**
 * Custom audio/visual threshold rule for a live telemetry parameter.
 * [thresholdMetricValue] is always stored canonically in Metric units (kPa, °C, km/h, RPM, V, %).
 */
@Serializable
data class TelemetryAlertRule(
    val id: String = UUID.randomUUID().toString().take(8),
    val metric: TelemetryMetric,
    val label: String,
    val direction: AlertDirection = AlertDirection.ABOVE,
    val thresholdMetricValue: Double,
    val enabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val visualFlashEnabled: Boolean = true,
    val hapticEnabled: Boolean = true,
    val toneStyle: AlertToneStyle = AlertToneStyle.SIREN,
    val cooldownSeconds: Int = 5,
)

@Serializable
data class TelemetryAlertConfig(
    val rules: List<TelemetryAlertRule> = defaultRules(),
    val masterMute: Boolean = false,
    val visualPulseEnabled: Boolean = true,
) {
    companion object {
        val DEFAULT = TelemetryAlertConfig()

        fun defaultRules(): List<TelemetryAlertRule> = listOf(
            TelemetryAlertRule(
                id = "alert_max_boost",
                metric = TelemetryMetric.MAP,
                label = "Max Boost / MAP",
                direction = AlertDirection.ABOVE,
                thresholdMetricValue = 200.0, // ~29.0 psi abs
                toneStyle = AlertToneStyle.SIREN,
                cooldownSeconds = 4,
            ),
            TelemetryAlertRule(
                id = "alert_coolant_high",
                metric = TelemetryMetric.COOLANT_TEMP,
                label = "Coolant Overheat",
                direction = AlertDirection.ABOVE,
                thresholdMetricValue = 102.0, // ~216 °F
                toneStyle = AlertToneStyle.SIREN,
                cooldownSeconds = 6,
            ),
            TelemetryAlertRule(
                id = "alert_iat_high",
                metric = TelemetryMetric.IAT,
                label = "High Intake Air Temp",
                direction = AlertDirection.ABOVE,
                thresholdMetricValue = 60.0, // 140 °F
                toneStyle = AlertToneStyle.BEEP,
                cooldownSeconds = 8,
            ),
            TelemetryAlertRule(
                id = "alert_rpm_high",
                metric = TelemetryMetric.RPM,
                label = "High RPM Shift Alert",
                direction = AlertDirection.ABOVE,
                thresholdMetricValue = 6200.0,
                toneStyle = AlertToneStyle.BEEP,
                cooldownSeconds = 3,
            ),
            TelemetryAlertRule(
                id = "alert_volt_low",
                metric = TelemetryMetric.BATTERY_VOLT,
                label = "Low Battery Voltage",
                direction = AlertDirection.BELOW,
                thresholdMetricValue = 11.8,
                toneStyle = AlertToneStyle.CHIME,
                cooldownSeconds = 12,
            ),
            TelemetryAlertRule(
                id = "alert_load_high",
                metric = TelemetryMetric.ENGINE_LOAD,
                label = "High Engine Load",
                direction = AlertDirection.ABOVE,
                thresholdMetricValue = 92.0,
                enabled = false,
                toneStyle = AlertToneStyle.BEEP,
                cooldownSeconds = 6,
            ),
        )
    }
}

object TelemetryAlertConfigCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(config: TelemetryAlertConfig): String =
        runCatching { json.encodeToString(config) }.getOrDefault("")

    fun decode(raw: String?): TelemetryAlertConfig {
        if (raw.isNullOrBlank()) return TelemetryAlertConfig.DEFAULT
        return runCatching { json.decodeFromString<TelemetryAlertConfig>(raw) }
            .getOrDefault(TelemetryAlertConfig.DEFAULT)
    }
}

data class TriggeredTelemetryAlert(
    val rule: TelemetryAlertRule,
    val currentMetricValue: Double,
    val triggeredAtMs: Long,
    val shouldPlayAudio: Boolean,
    val shouldVibrate: Boolean,
) {
    fun formattedCurrent(units: UnitSystem): String =
        TelemetryAlertUnits.formatMetricValue(rule.metric, currentMetricValue, units)

    fun formattedThreshold(units: UnitSystem): String =
        TelemetryAlertUnits.formatMetricValue(rule.metric, rule.thresholdMetricValue, units)
}

object TelemetryAlertUnits {
    val SUPPORTED_METRICS: List<TelemetryMetric> = listOf(
        TelemetryMetric.MAP,
        TelemetryMetric.COOLANT_TEMP,
        TelemetryMetric.IAT,
        TelemetryMetric.RPM,
        TelemetryMetric.SPEED,
        TelemetryMetric.BATTERY_VOLT,
        TelemetryMetric.ENGINE_LOAD,
        TelemetryMetric.THROTTLE,
        TelemetryMetric.STFT,
        TelemetryMetric.LTFT,
    )

    fun extractMetricValue(metric: TelemetryMetric, snapshot: VehicleHealthSnapshot): Double? = when (metric) {
        TelemetryMetric.MAP -> snapshot.mapKpa
        TelemetryMetric.COOLANT_TEMP -> snapshot.coolantTempC
        TelemetryMetric.IAT -> snapshot.intakeAirTempC
        TelemetryMetric.RPM -> snapshot.rpm
        TelemetryMetric.SPEED -> snapshot.speedKmh
        TelemetryMetric.BATTERY_VOLT -> snapshot.voltageV
        TelemetryMetric.ENGINE_LOAD -> snapshot.engineLoadPercent
        TelemetryMetric.THROTTLE -> snapshot.throttlePercent
        TelemetryMetric.STFT -> snapshot.stftPercent
        TelemetryMetric.LTFT -> snapshot.ltftPercent
        TelemetryMetric.MAF -> snapshot.mafGramsPerSec
        TelemetryMetric.COMBINED_TRIM -> snapshot.combinedFuelTrimPercent
        else -> null
    }

    fun unitLabel(metric: TelemetryMetric, units: UnitSystem): String = when (metric) {
        TelemetryMetric.MAP -> if (units == UnitSystem.METRIC) "kPa" else "psi"
        TelemetryMetric.COOLANT_TEMP, TelemetryMetric.IAT -> if (units == UnitSystem.METRIC) "°C" else "°F"
        TelemetryMetric.SPEED -> if (units == UnitSystem.METRIC) "km/h" else "mph"
        TelemetryMetric.RPM -> "RPM"
        TelemetryMetric.BATTERY_VOLT -> "V"
        TelemetryMetric.ENGINE_LOAD, TelemetryMetric.THROTTLE,
        TelemetryMetric.STFT, TelemetryMetric.LTFT, TelemetryMetric.COMBINED_TRIM -> "%"
        TelemetryMetric.MAF -> "g/s"
        else -> ""
    }

    fun metricToDisplay(metric: TelemetryMetric, metricValue: Double, units: UnitSystem): Double {
        if (units == UnitSystem.METRIC) return metricValue
        return when (metric) {
            TelemetryMetric.MAP -> metricValue * 0.145038
            TelemetryMetric.COOLANT_TEMP, TelemetryMetric.IAT -> metricValue * 9.0 / 5.0 + 32.0
            TelemetryMetric.SPEED -> metricValue * 0.621371
            else -> metricValue
        }
    }

    fun displayToMetric(metric: TelemetryMetric, displayValue: Double, units: UnitSystem): Double {
        if (units == UnitSystem.METRIC) return displayValue
        return when (metric) {
            TelemetryMetric.MAP -> displayValue / 0.145038
            TelemetryMetric.COOLANT_TEMP, TelemetryMetric.IAT -> (displayValue - 32.0) * 5.0 / 9.0
            TelemetryMetric.SPEED -> displayValue / 0.621371
            else -> displayValue
        }
    }

    fun formatMetricValue(metric: TelemetryMetric, metricValue: Double, units: UnitSystem): String {
        val display = metricToDisplay(metric, metricValue, units)
        val unit = unitLabel(metric, units)
        val num = when (metric) {
            TelemetryMetric.BATTERY_VOLT, TelemetryMetric.STFT, TelemetryMetric.LTFT ->
                String.format(Locale.US, "%.1f", display)
            TelemetryMetric.MAP -> if (units == UnitSystem.IMPERIAL) String.format(Locale.US, "%.1f", display) else "${display.roundToInt()}"
            else -> "${display.roundToInt()}"
        }
        return if (unit.isBlank()) num else "$num $unit"
    }
}

/**
 * Stateful evaluator that checks every live VehicleHealthSnapshot against user-configured
 * audio/visual thresholds and enforces per-rule cooldowns so audio tones don't buzz continuously.
 */
class TelemetryAlertEvaluator {
    private val lastNotifyMs = mutableMapOf<String, Long>()

    fun evaluate(
        snapshot: VehicleHealthSnapshot,
        config: TelemetryAlertConfig,
        nowMs: Long = snapshot.timestampMs,
    ): List<TriggeredTelemetryAlert> {
        val active = mutableListOf<TriggeredTelemetryAlert>()
        for (rule in config.rules) {
            if (!rule.enabled) {
                lastNotifyMs.remove(rule.id)
                continue
            }
            val current = TelemetryAlertUnits.extractMetricValue(rule.metric, snapshot) ?: continue
            val breached = when (rule.direction) {
                AlertDirection.ABOVE -> current >= rule.thresholdMetricValue
                AlertDirection.BELOW -> current <= rule.thresholdMetricValue
            }
            if (!breached) {
                // Reset cooldown once reading returns safely below/above limit so next spike alerts right away
                lastNotifyMs.remove(rule.id)
                continue
            }
            val lastMs = lastNotifyMs[rule.id] ?: 0L
            val cooldownMs = rule.cooldownSeconds.coerceAtLeast(1) * 1000L
            val due = (nowMs - lastMs) >= cooldownMs
            val playAudio = due && !config.masterMute && rule.audioEnabled && rule.toneStyle != AlertToneStyle.NONE
            val vibrate = due && !config.masterMute && rule.hapticEnabled
            if (due) lastNotifyMs[rule.id] = nowMs
            active.add(
                TriggeredTelemetryAlert(
                    rule = rule,
                    currentMetricValue = current,
                    triggeredAtMs = nowMs,
                    shouldPlayAudio = playAudio,
                    shouldVibrate = vibrate,
                )
            )
        }
        return active
    }

    fun reset() {
        lastNotifyMs.clear()
    }
}
