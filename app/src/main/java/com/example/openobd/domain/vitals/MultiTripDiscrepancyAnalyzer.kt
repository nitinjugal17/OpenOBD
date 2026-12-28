package com.example.openobd.domain.vitals

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-Kotlin multi-trip vehicle discrepancy analyzer.
 * Compares vital sensor snapshots between two trips OR against a vehicle's prior trip baseline
 * to surface battery/charging degradation, cooling drift, vacuum/fuel-trim leaks, MAF/MAP shifts,
 * DPF soot accumulation, EGT spikes, TPMS pressure loss, and newly appearing / cleared DTCs.
 */
object MultiTripDiscrepancyAnalyzer {

    fun compareTrips(
        baselineTrip: VitalTripRecord,
        baselineSamples: List<VehicleVitalSnapshot>,
        targetTrip: VitalTripRecord,
        targetSamples: List<VehicleVitalSnapshot>,
    ): TripComparisonReport {
        val bLabel = formatTripShortLabel(baselineTrip)
        val tLabel = formatTripShortLabel(targetTrip)
        val deltas = buildDeltas(
            baselineStats = aggregateSamples(baselineTrip, baselineSamples),
            targetStats = aggregateSamples(targetTrip, targetSamples),
        )
        val bDtcs = baselineTrip.allDtcCodes + extractDtcCodes(baselineSamples)
        val tDtcs = targetTrip.allDtcCodes + extractDtcCodes(targetSamples)
        val newDtcs = (tDtcs - bDtcs).sorted()
        val clearedDtcs = (bDtcs - tDtcs).sorted()
        return finalizeReport(
            baselineLabel = bLabel,
            targetLabel = tLabel,
            isHistoryBaseline = false,
            baselineTripId = baselineTrip.id,
            targetTripId = targetTrip.id,
            vehicleLabel = targetTrip.vehicleLabel,
            baselineSampleCount = maxOf(baselineSamples.size, baselineTrip.sampleCount),
            targetSampleCount = maxOf(targetSamples.size, targetTrip.sampleCount),
            deltas = deltas,
            newDtcs = newDtcs,
            clearedDtcs = clearedDtcs,
        )
    }

    fun compareAgainstVehicleHistory(
        targetTrip: VitalTripRecord,
        targetSamples: List<VehicleVitalSnapshot>,
        priorTrips: List<VitalTripRecord>,
        priorSamplesByTripId: Map<Long, List<VehicleVitalSnapshot>> = emptyMap(),
    ): TripComparisonReport {
        val sameVehicle = priorTrips.filter { it.id != targetTrip.id && it.vehicleKey == targetTrip.vehicleKey }
        val pool = if (sameVehicle.isNotEmpty()) sameVehicle else priorTrips.filter { it.id != targetTrip.id }
        val targetStats = aggregateSamples(targetTrip, targetSamples)
        if (pool.isEmpty()) {
            return finalizeReport(
                baselineLabel = "No Prior Trip",
                targetLabel = formatTripShortLabel(targetTrip),
                isHistoryBaseline = true,
                baselineTripId = null,
                targetTripId = targetTrip.id,
                vehicleLabel = targetTrip.vehicleLabel,
                baselineSampleCount = 0,
                targetSampleCount = maxOf(targetSamples.size, targetTrip.sampleCount),
                deltas = emptyList(),
                newDtcs = targetTrip.allDtcCodes.sorted(),
                clearedDtcs = emptyList(),
            )
        }

        val perTripAggs = pool.map { t -> aggregateSamples(t, priorSamplesByTripId[t.id].orEmpty()) }
        val baselineStats = AggregatedVitals(
            avgVoltage = avgOf(perTripAggs.mapNotNull { it.avgVoltage }),
            minVoltage = avgOf(perTripAggs.mapNotNull { it.minVoltage }),
            peakCoolantC = avgOf(perTripAggs.mapNotNull { it.peakCoolantC }),
            avgCoolantC = avgOf(perTripAggs.mapNotNull { it.avgCoolantC }),
            avgIatC = avgOf(perTripAggs.mapNotNull { it.avgIatC }),
            avgStftPct = avgOf(perTripAggs.mapNotNull { it.avgStftPct }),
            avgLtftPct = avgOf(perTripAggs.mapNotNull { it.avgLtftPct }),
            avgCombinedTrimPct = avgOf(perTripAggs.mapNotNull { it.avgCombinedTrimPct }),
            avgMafGs = avgOf(perTripAggs.mapNotNull { it.avgMafGs }),
            avgMapKpa = avgOf(perTripAggs.mapNotNull { it.avgMapKpa }),
            avgLoadPct = avgOf(perTripAggs.mapNotNull { it.avgLoadPct }),
            avgThrottlePct = avgOf(perTripAggs.mapNotNull { it.avgThrottlePct }),
            peakEgtC = avgOf(perTripAggs.mapNotNull { it.peakEgtC }),
            peakDpfSootPct = avgOf(perTripAggs.mapNotNull { it.peakDpfSootPct }),
            minTpmsPsi = avgOf(perTripAggs.mapNotNull { it.minTpmsPsi }),
        )
        val bDtcs = pool.flatMap { it.allDtcCodes }.toSet()
        val tDtcs = targetTrip.allDtcCodes + extractDtcCodes(targetSamples)
        return finalizeReport(
            baselineLabel = "Avg (${pool.size} prior trips)",
            targetLabel = formatTripShortLabel(targetTrip),
            isHistoryBaseline = true,
            baselineTripId = null,
            targetTripId = targetTrip.id,
            vehicleLabel = targetTrip.vehicleLabel,
            baselineSampleCount = pool.sumOf { maxOf(it.sampleCount, priorSamplesByTripId[it.id]?.size ?: 0) },
            targetSampleCount = maxOf(targetSamples.size, targetTrip.sampleCount),
            deltas = buildDeltas(baselineStats, targetStats),
            newDtcs = (tDtcs - bDtcs).sorted(),
            clearedDtcs = (bDtcs - tDtcs).sorted(),
        )
    }

    private data class AggregatedVitals(
        val avgVoltage: Double? = null,
        val minVoltage: Double? = null,
        val peakCoolantC: Double? = null,
        val avgCoolantC: Double? = null,
        val avgIatC: Double? = null,
        val avgStftPct: Double? = null,
        val avgLtftPct: Double? = null,
        val avgCombinedTrimPct: Double? = null,
        val avgMafGs: Double? = null,
        val avgMapKpa: Double? = null,
        val avgLoadPct: Double? = null,
        val avgThrottlePct: Double? = null,
        val peakEgtC: Double? = null,
        val peakDpfSootPct: Double? = null,
        val minTpmsPsi: Double? = null,
    )

    private fun aggregateSamples(trip: VitalTripRecord, samples: List<VehicleVitalSnapshot>): AggregatedVitals {
        val avgStft = avgOf(samples.mapNotNull { it.stftPercent }) ?: trip.avgStftPct
        val avgLtft = avgOf(samples.mapNotNull { it.ltftPercent }) ?: trip.avgLtftPct
        val avgCombined = avgOf(samples.mapNotNull { it.combinedFuelTrimPct })
            ?: if (avgStft != null && avgLtft != null) avgStft + avgLtft else null
        return AggregatedVitals(
            avgVoltage = avgOf(samples.mapNotNull { it.voltageV }) ?: trip.avgVoltageV,
            minVoltage = samples.mapNotNull { it.voltageV }.minOrNull() ?: trip.minVoltageV,
            peakCoolantC = samples.mapNotNull { it.coolantTempC }.maxOrNull() ?: trip.peakCoolantC,
            avgCoolantC = avgOf(samples.mapNotNull { it.coolantTempC }),
            avgIatC = avgOf(samples.mapNotNull { it.intakeAirTempC }),
            avgStftPct = avgStft,
            avgLtftPct = avgLtft,
            avgCombinedTrimPct = avgCombined,
            avgMafGs = avgOf(samples.mapNotNull { it.mafGramsPerSec }),
            avgMapKpa = avgOf(samples.mapNotNull { it.mapKpa }),
            avgLoadPct = avgOf(samples.mapNotNull { it.engineLoadPercent }),
            avgThrottlePct = avgOf(samples.mapNotNull { it.throttlePercent }),
            peakEgtC = samples.mapNotNull { it.egtTempC }.maxOrNull() ?: trip.peakEgtC,
            peakDpfSootPct = samples.mapNotNull { it.dpfSootPct }.maxOrNull() ?: trip.peakDpfSootPct,
            minTpmsPsi = samples.mapNotNull { it.tpmsMinPsi }.minOrNull(),
        )
    }

    private fun buildDeltas(baselineStats: AggregatedVitals, targetStats: AggregatedVitals): List<VitalMetricDelta> {
        val out = mutableListOf<VitalMetricDelta>()

        fun addMetric(
            id: String,
            label: String,
            unit: String,
            agg: String,
            base: Double?,
            target: Double?,
            evaluator: (b: Double?, t: Double?, d: Double?) -> Pair<DiscrepancySeverity, String>,
        ) {
            if (base == null && target == null) return
            val delta = if (base != null && target != null) target - base else null
            val pct = if (base != null && target != null && abs(base) > 0.01) ((target - base) / abs(base)) * 100.0 else null
            val (sev, insight) = evaluator(base, target, delta)
            out.add(VitalMetricDelta(id, label, unit, agg, base, target, delta, pct, sev, insight))
        }

        addMetric("voltage_avg", "System Voltage", "V", "avg", baselineStats.avgVoltage, targetStats.avgVoltage) { _, t, d ->
            when {
                t != null && t < 11.8 -> DiscrepancySeverity.CRITICAL to "Below 11.8V — check battery health or charging fault."
                d != null && d <= -0.8 -> DiscrepancySeverity.CRITICAL to "Major voltage drop vs baseline — inspect alternator & grounds."
                d != null && d <= -0.4 -> DiscrepancySeverity.WARNING to "Lower average voltage than baseline — monitor charging output."
                d != null && d >= 1.2 -> DiscrepancySeverity.WARNING to "Higher voltage spike — inspect regulator (overcharging risk)."
                else -> DiscrepancySeverity.OK to "Charging voltage consistent."
            }
        }
        addMetric("voltage_min", "Minimum Voltage", "V", "min", baselineStats.minVoltage, targetStats.minVoltage) { _, t, d ->
            when {
                t != null && t < 11.2 -> DiscrepancySeverity.CRITICAL to "Severe voltage sag — weak battery / heavy load."
                d != null && d <= -0.7 -> DiscrepancySeverity.WARNING to "Deeper voltage dip than baseline trip."
                else -> DiscrepancySeverity.OK to "Voltage floor stable."
            }
        }
        addMetric("coolant_peak", "Coolant Temp", "°C", "max", baselineStats.peakCoolantC, targetStats.peakCoolantC) { _, t, d ->
            when {
                t != null && t >= 103.0 -> DiscrepancySeverity.CRITICAL to "Overheating threshold (≥103°C) — check fan, thermostat & coolant."
                d != null && d >= 10.0 -> DiscrepancySeverity.CRITICAL to "Ran ≥10°C hotter than baseline — inspect cooling efficiency."
                d != null && d >= 5.0 -> DiscrepancySeverity.WARNING to "Coolant peak crept up vs baseline — watch thermostat/radiator."
                d != null && d <= -15.0 && (t ?: 90.0) < 70.0 -> DiscrepancySeverity.WARNING to "Much cooler peak — possible thermostat stuck open or short trip."
                else -> DiscrepancySeverity.OK to "Thermal behavior stable."
            }
        }
        addMetric("fuel_trim_combined", "Combined Fuel Trim", "%", "avg", baselineStats.avgCombinedTrimPct, targetStats.avgCombinedTrimPct) { _, t, d ->
            when {
                t != null && abs(t) >= 12.0 -> DiscrepancySeverity.CRITICAL to "Excessive ${if (t > 0) "lean" else "rich"} trim — vacuum leak, MAF, injector, or O2 issue."
                d != null && abs(d) >= 10.0 -> DiscrepancySeverity.CRITICAL to "Large fuel trim shift (≥10%) since baseline trip."
                d != null && abs(d) >= 6.0 -> DiscrepancySeverity.WARNING to "Noticeable trim drift — check intake hoses, air filter & fuel pressure."
                else -> DiscrepancySeverity.OK to "Air/fuel trim balanced."
            }
        }
        addMetric("stft", "STFT Bank 1", "%", "avg", baselineStats.avgStftPct, targetStats.avgStftPct) { _, _, d ->
            when {
                d != null && abs(d) >= 8.0 -> DiscrepancySeverity.WARNING to "Short-term fuel correction shifted significantly."
                else -> DiscrepancySeverity.OK to "Short-term correction steady."
            }
        }
        addMetric("ltft", "LTFT Bank 1", "%", "avg", baselineStats.avgLtftPct, targetStats.avgLtftPct) { _, t, d ->
            when {
                t != null && abs(t) >= 10.0 -> DiscrepancySeverity.CRITICAL to "Learned LTFT out of ideal band — mechanical/sensor drift."
                d != null && abs(d) >= 5.0 -> DiscrepancySeverity.WARNING to "ECU re-learned fuel trim offset since baseline."
                else -> DiscrepancySeverity.OK to "Long-term trim consistent."
            }
        }
        addMetric("iat", "Intake Air Temp", "°C", "avg", baselineStats.avgIatC, targetStats.avgIatC) { _, _, d ->
            when {
                d != null && d >= 22.0 -> DiscrepancySeverity.CRITICAL to "Strong intake heat soak — check intercooler/ambient conditions."
                d != null && d >= 12.0 -> DiscrepancySeverity.WARNING to "Higher IAT than baseline (ambient or intake heat soak)."
                else -> DiscrepancySeverity.OK to "Intake temp normal."
            }
        }
        addMetric("maf", "MAF Airflow", "g/s", "avg", baselineStats.avgMafGs, targetStats.avgMafGs) { b, _, d ->
            val pct = if (b != null && d != null && abs(b) > 0.5) abs(d) / abs(b) * 100.0 else null
            when {
                pct != null && pct >= 40.0 -> DiscrepancySeverity.WARNING to "Large airflow shift (compare similar RPM/speed trips)."
                pct != null && pct >= 25.0 -> DiscrepancySeverity.INFO to "Moderate airflow difference — may reflect traffic or load."
                else -> DiscrepancySeverity.OK to "Airflow tracking baseline."
            }
        }
        addMetric("map", "MAP / Boost", "kPa", "avg", baselineStats.avgMapKpa, targetStats.avgMapKpa) { _, _, d ->
            when {
                d != null && abs(d) >= 25.0 -> DiscrepancySeverity.WARNING to "Large intake pressure delta — check boost leaks or drive load."
                d != null && abs(d) >= 15.0 -> DiscrepancySeverity.INFO to "Moderate MAP difference between trips."
                else -> DiscrepancySeverity.OK to "Intake pressure steady."
            }
        }
        addMetric("load", "Engine Load", "%", "avg", baselineStats.avgLoadPct, targetStats.avgLoadPct) { _, _, d ->
            when {
                d != null && abs(d) >= 15.0 -> DiscrepancySeverity.INFO to "Different driving load profile (hills/AC/traffic)."
                else -> DiscrepancySeverity.OK to "Load comparable."
            }
        }
        addMetric("throttle", "Throttle", "%", "avg", baselineStats.avgThrottlePct, targetStats.avgThrottlePct) { _, _, _ ->
            DiscrepancySeverity.OK to "Driver demand context."
        }
        addMetric("dpf_soot", "DPF Soot Load", "%", "max", baselineStats.peakDpfSootPct, targetStats.peakDpfSootPct) { _, t, d ->
            when {
                t != null && t >= 75.0 -> DiscrepancySeverity.CRITICAL to "DPF soot ≥75% — highway regen recommended soon."
                d != null && d >= 25.0 -> DiscrepancySeverity.CRITICAL to "Rapid soot buildup vs baseline — check short trips/EGR."
                d != null && d >= 12.0 -> DiscrepancySeverity.WARNING to "DPF soot climbing vs baseline trip."
                d != null && d <= -15.0 -> DiscrepancySeverity.INFO to "Active/passive regeneration reduced DPF soot."
                else -> DiscrepancySeverity.OK to "DPF loading steady."
            }
        }
        addMetric("egt_peak", "Peak EGT", "°C", "max", baselineStats.peakEgtC, targetStats.peakEgtC) { _, _, d ->
            when {
                d != null && d >= 120.0 -> DiscrepancySeverity.CRITICAL to "Exhaust temp spiked ≥120°C vs baseline — check boost/AFR/DPF regen."
                d != null && d >= 60.0 -> DiscrepancySeverity.WARNING to "Warmer exhaust peak than baseline."
                else -> DiscrepancySeverity.OK to "Exhaust thermal range steady."
            }
        }
        addMetric("tpms_min", "Min Tire Pressure", "psi", "min", baselineStats.minTpmsPsi, targetStats.minTpmsPsi) { _, _, d ->
            when {
                d != null && d <= -6.0 -> DiscrepancySeverity.CRITICAL to "Major tire pressure drop (≥6 psi) — inspect for puncture!"
                d != null && d <= -3.0 -> DiscrepancySeverity.WARNING to "Tire pressure dropped ≥3 psi since baseline trip."
                else -> DiscrepancySeverity.OK to "Tire pressures consistent."
            }
        }
        return out
    }

    private fun finalizeReport(
        baselineLabel: String,
        targetLabel: String,
        isHistoryBaseline: Boolean,
        baselineTripId: Long?,
        targetTripId: Long,
        vehicleLabel: String,
        baselineSampleCount: Int,
        targetSampleCount: Int,
        deltas: List<VitalMetricDelta>,
        newDtcs: List<String>,
        clearedDtcs: List<String>,
    ): TripComparisonReport {
        val worstMetric = deltas.maxOfOrNull { it.severity.rank } ?: 0
        val overallRank = maxOf(
            worstMetric,
            if (newDtcs.isNotEmpty()) DiscrepancySeverity.CRITICAL.rank else 0,
            if (clearedDtcs.isNotEmpty() && worstMetric == 0) DiscrepancySeverity.INFO.rank else 0,
        )
        val overall = DiscrepancySeverity.entries.firstOrNull { it.rank == overallRank } ?: DiscrepancySeverity.OK
        val criticalCount = deltas.count { it.severity == DiscrepancySeverity.CRITICAL }
        val warnCount = deltas.count { it.severity == DiscrepancySeverity.WARNING }

        val headline = when {
            baselineSampleCount == 0 && !isHistoryBaseline -> "Waiting for more samples in baseline trip."
            baselineSampleCount == 0 -> "Baseline saved — record a second trip to compare trends."
            newDtcs.isNotEmpty() -> "${newDtcs.size} new fault code(s) + $criticalCount critical / $warnCount drift metric(s)."
            criticalCount > 0 -> "$criticalCount critical discrepancy & $warnCount drift warning(s) vs baseline."
            warnCount > 0 -> "$warnCount metric(s) drifted from baseline — review details below."
            clearedDtcs.isNotEmpty() -> "No vital drift — ${clearedDtcs.size} previous DTC(s) cleared."
            else -> "All compared vitals match baseline within healthy tolerances."
        }
        val recommendation = when (overall) {
            DiscrepancySeverity.CRITICAL -> "Run 1-Click Full Diagnosis / check highlighted sensors before long highway runs."
            DiscrepancySeverity.WARNING -> "Keep recording next 2 trips to confirm if drift persists under similar ambient temp & load."
            DiscrepancySeverity.INFO -> "Informational shift noted — likely ambient temperature, traffic, or active regen."
            DiscrepancySeverity.OK -> "Vehicle vitals are consistent across trips."
        }
        return TripComparisonReport(
            baselineLabel = baselineLabel,
            targetLabel = targetLabel,
            isHistoryBaseline = isHistoryBaseline,
            baselineTripId = baselineTripId,
            targetTripId = targetTripId,
            vehicleLabel = vehicleLabel,
            baselineSampleCount = baselineSampleCount,
            targetSampleCount = targetSampleCount,
            deltas = deltas.sortedByDescending { it.severity.rank },
            newDtcs = newDtcs,
            clearedDtcs = clearedDtcs,
            overallSeverity = overall,
            headlineSummary = headline,
            recommendation = recommendation,
        )
    }

    private fun extractDtcCodes(samples: List<VehicleVitalSnapshot>): Set<String> =
        samples.flatMap { it.dtcCodesCsv.split(',') }
            .map { it.trim().uppercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun avgOf(values: List<Double>): Double? =
        if (values.isEmpty()) null else values.average()

    fun formatTripShortLabel(trip: VitalTripRecord): String {
        val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.US)
        val simTag = if (trip.isSimulated) " [SIM]" else ""
        return "${fmt.format(Date(trip.startedAtMs))} · ${trip.sampleCount} pts$simTag"
    }
}
