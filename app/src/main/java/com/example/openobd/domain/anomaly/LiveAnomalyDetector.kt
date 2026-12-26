package com.example.openobd.domain.anomaly

import java.util.Locale
import kotlin.math.abs

/**
 * Deterministic rule-based anomaly detector evaluating a rolling 30-second window of
 * VehicleHealthSnapshot readings to flag developing mechanical faults BEFORE a MIL illuminates.
 */
class LiveAnomalyDetector(
    private val windowMs: Long = 30_000L,
    private val thermostatMinRuntimeMs: Long = 8L * 60L * 1000L,
    private val fuelTrimSustainedMs: Long = 10_000L,
) {
    private val samples = ArrayDeque<VehicleHealthSnapshot>()
    private var engineStartTimestampMs: Long? = null
    private var highTrimSinceMs: Long? = null
    private var simulatedRuntimeOverrideMs: Long? = null

    fun setSimulatedRuntimeOverride(runtimeMs: Long?) {
        simulatedRuntimeOverrideMs = runtimeMs
    }

    fun reset() {
        samples.clear()
        engineStartTimestampMs = null
        highTrimSinceMs = null
        simulatedRuntimeOverrideMs = null
    }

    fun ingest(snapshot: VehicleHealthSnapshot): List<AnomalyAlert> {
        samples.addLast(snapshot)
        val cutoff = snapshot.timestampMs - windowMs
        while (samples.isNotEmpty() && samples.first().timestampMs < cutoff) {
            samples.removeFirst()
        }

        // Track continuous engine runtime without resetting on a single missed RPM poll (null)
        val rawRpm = snapshot.rpm
        if (rawRpm != null) {
            if (rawRpm > 400.0) {
                if (engineStartTimestampMs == null) engineStartTimestampMs = snapshot.timestampMs
            } else {
                engineStartTimestampMs = null
            }
        }

        // Track sustained |STFT + LTFT| > 15%
        val combinedTrim = snapshot.combinedFuelTrimPercent
        if (combinedTrim != null && abs(combinedTrim) > 15.0) {
            if (highTrimSinceMs == null) highTrimSinceMs = snapshot.timestampMs
        } else {
            highTrimSinceMs = null
        }

        val trends = buildTrendSummary()
        val alerts = mutableListOf<AnomalyAlert>()

        evaluateCoolingSystem(snapshot, trends)?.let(alerts::add)
        evaluateFuelTrim(snapshot, trends)?.let(alerts::add)
        evaluateChargingSystem(snapshot, trends)?.let(alerts::add)
        evaluateIdleInstability(snapshot, trends)?.let(alerts::add)
        evaluateMafPlausibility(snapshot, trends)?.let(alerts::add)

        return alerts.sortedByDescending { it.severity == AnomalySeverity.CRITICAL }
    }

    fun buildTrendSummary(): TelemetryTrendSummary {
        if (samples.isEmpty()) return TelemetryTrendSummary(sampleCount = 0, windowSeconds = 0)
        val spanSec = ((samples.last().timestampMs - samples.first().timestampMs) / 1000L).coerceAtLeast(1L)
        return TelemetryTrendSummary(
            sampleCount = samples.size,
            windowSeconds = spanSec,
            rpm = statsOf { it.rpm },
            speedKmh = statsOf { it.speedKmh },
            coolantC = statsOf { it.coolantTempC },
            iatC = statsOf { it.intakeAirTempC },
            stft = statsOf { it.stftPercent },
            ltft = statsOf { it.ltftPercent },
            voltage = statsOf { it.voltageV },
            maf = statsOf { it.mafGramsPerSec },
            load = statsOf { it.engineLoadPercent },
            throttle = statsOf { it.throttlePercent },
            mapKpa = statsOf { it.mapKpa },
        )
    }

    private fun evaluateCoolingSystem(
        latest: VehicleHealthSnapshot,
        trends: TelemetryTrendSummary,
    ): AnomalyAlert? {
        val coolant = latest.coolantTempC ?: return null
        if (coolant > 105.0) {
            return AnomalyAlert(
                ruleId = "COOLANT_OVERHEAT",
                severity = AnomalySeverity.CRITICAL,
                title = "Engine Overheating",
                summary = "Coolant exceeded 105°C. Safely pull over to inspect radiator fan, coolant level, and thermostat.",
                evidenceReading = "ECT ${"%.1f".format(Locale.US, coolant)}°C (threshold > 105°C)",
                triggeredAtMs = latest.timestampMs,
                trendSummary = trends,
            )
        }

        val elapsedMs = simulatedRuntimeOverrideMs
            ?: engineStartTimestampMs?.let { latest.timestampMs - it }
            ?: 0L

        if (elapsedMs >= thermostatMinRuntimeMs && coolant < 65.0) {
            return AnomalyAlert(
                ruleId = "THERMOSTAT_STUCK_OPEN",
                severity = AnomalySeverity.WARNING,
                title = "Thermostat May Be Stuck Open",
                summary = "Engine has run > 8 minutes but coolant remains below 65°C, causing rich running and poor heater output.",
                evidenceReading = "ECT ${"%.1f".format(Locale.US, coolant)}°C after ${elapsedMs / 60_000L}m runtime",
                triggeredAtMs = latest.timestampMs,
                trendSummary = trends,
            )
        }
        return null
    }

    private fun evaluateFuelTrim(
        latest: VehicleHealthSnapshot,
        trends: TelemetryTrendSummary,
    ): AnomalyAlert? {
        val combined = latest.combinedFuelTrimPercent ?: return null
        val since = highTrimSinceMs ?: return null
        val sustainedMs = latest.timestampMs - since
        if (abs(combined) > 15.0 && sustainedMs >= fuelTrimSustainedMs) {
            val isLean = combined > 15.0
            return AnomalyAlert(
                ruleId = if (isLean) "FUEL_TRIM_LEAN" else "FUEL_TRIM_RICH",
                severity = AnomalySeverity.WARNING,
                title = if (isLean) "Sustained Lean Mixture" else "Sustained Rich Mixture",
                summary = if (isLean) {
                    "Combined fuel trim > +15% for ${sustainedMs / 1000L}s — check for vacuum leaks, cracked PCV hoses, weak fuel pump, or dirty MAF."
                } else {
                    "Combined fuel trim < -15% for ${sustainedMs / 1000L}s — check for leaking injector, stuck EVAP purge valve, or skewed MAF sensor."
                },
                evidenceReading = "STFT ${"%.1f".format(Locale.US, latest.stftPercent ?: 0.0)}% + LTFT ${"%.1f".format(Locale.US, latest.ltftPercent ?: 0.0)}% = ${"%.1f".format(Locale.US, combined)}%",
                triggeredAtMs = latest.timestampMs,
                trendSummary = trends,
            )
        }
        return null
    }

    private fun evaluateChargingSystem(
        latest: VehicleHealthSnapshot,
        trends: TelemetryTrendSummary,
    ): AnomalyAlert? {
        val voltage = latest.voltageV ?: return null
        val rpm = latest.rpm
        if (rpm == 0.0 && voltage < 12.1) {
            return AnomalyAlert(
                ruleId = "BATTERY_LOW_OFF",
                severity = AnomalySeverity.WARNING,
                title = "Weak Battery Voltage",
                summary = "Resting battery voltage below 12.1V with engine off — battery may be discharged or aging.",
                evidenceReading = "${"%.2f".format(Locale.US, voltage)} V at 0 RPM",
                triggeredAtMs = latest.timestampMs,
                trendSummary = trends,
            )
        }
        if (rpm != null && rpm > 600.0 && (voltage < 13.2 || voltage > 14.9)) {
            val low = voltage < 13.2
            return AnomalyAlert(
                ruleId = if (low) "CHARGING_UNDER" else "CHARGING_OVER",
                severity = AnomalySeverity.CRITICAL,
                title = if (low) "Failing Alternator / Undercharge" else "Overcharging Voltage Regulator",
                summary = if (low) {
                    "Charging voltage dropped below 13.2V while engine is running — check alternator belt, ground straps, and alternator output."
                } else {
                    "Charging voltage exceeded 14.9V while running — risk of boiling battery or damaging ECU modules."
                },
                evidenceReading = "${"%.2f".format(Locale.US, voltage)} V at ${rpm.toInt()} RPM",
                triggeredAtMs = latest.timestampMs,
                trendSummary = trends,
            )
        }
        return null
    }

    private fun evaluateIdleInstability(
        latest: VehicleHealthSnapshot,
        trends: TelemetryTrendSummary,
    ): AnomalyAlert? {
        val speed = latest.speedKmh ?: return null
        val coolant = latest.coolantTempC ?: return null
        val throttle = latest.throttlePercent ?: return null
        if (speed != 0.0 || coolant <= 75.0 || throttle >= 15.0) return null

        val idleSamples = samples.filter {
            (it.speedKmh ?: 1.0) == 0.0 &&
                (it.coolantTempC ?: 0.0) > 75.0 &&
                (it.throttlePercent ?: 100.0) < 15.0 &&
                it.rpm != null
        }.mapNotNull { it.rpm }

        if (idleSamples.size < 3) return null
        val minRpm = idleSamples.minOrNull() ?: return null
        val maxRpm = idleSamples.maxOrNull() ?: return null
        val swingHalf = (maxRpm - minRpm) / 2.0

        if (swingHalf > 120.0 || minRpm < 550.0) {
            return AnomalyAlert(
                ruleId = "IDLE_INSTABILITY",
                severity = AnomalySeverity.WARNING,
                title = "Idle Instability / Misfire Risk",
                summary = "Warm idle fluctuates > ±120 RPM or dipped below 550 RPM — inspect ignition coils, spark plugs, throttle body, and vacuum lines.",
                evidenceReading = "Idle ${minRpm.toInt()}–${maxRpm.toInt()} RPM (±${swingHalf.toInt()})",
                triggeredAtMs = latest.timestampMs,
                trendSummary = trends,
            )
        }
        return null
    }

    private fun evaluateMafPlausibility(
        latest: VehicleHealthSnapshot,
        trends: TelemetryTrendSummary,
    ): AnomalyAlert? {
        val rpm = latest.rpm ?: return null
        val load = latest.engineLoadPercent ?: return null
        val maf = latest.mafGramsPerSec ?: return null
        if (rpm > 2000.0 && load > 40.0 && maf < 3.0) {
            return AnomalyAlert(
                ruleId = "MAF_PLAUSIBILITY",
                severity = AnomalySeverity.WARNING,
                title = "Implausible MAF Reading",
                summary = "High RPM and engine load with MAF below 3.0 g/s — sensor may be contaminated, unplugged, or failing.",
                evidenceReading = "MAF ${"%.2f".format(Locale.US, maf)} g/s @ ${rpm.toInt()} RPM / ${"%.0f".format(Locale.US, load)}% load",
                triggeredAtMs = latest.timestampMs,
                trendSummary = trends,
            )
        }
        return null
    }

    private fun statsOf(selector: (VehicleHealthSnapshot) -> Double?): MetricStats? {
        val vals = samples.mapNotNull(selector)
        if (vals.isEmpty()) return null
        return MetricStats(
            min = vals.minOrNull() ?: 0.0,
            max = vals.maxOrNull() ?: 0.0,
            avg = vals.average(),
        )
    }
}
