package com.example.openobd.domain.battery

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Computes professional 12V automotive battery diagnostics:
 * - Temperature-compensated State of Charge (SOC %) by chemistry
 * - Internal resistance (mΩ) & State of Health (SOH %) / estimated CCA
 * - Cranking voltage sag analysis
 * - Alternator charging & diode ripple evaluation
 */
object BatteryTestAnalyzer {

    /**
     * Lead-acid OCV shifts slightly with temperature (~-0.012 V per +10°C above 25°C for 12V nominal).
     */
    fun estimateSocPercent(
        restingVoltageV: Double,
        chemistry: BatteryChemistry,
        ambientTempC: Double = 25.0,
    ): Double {
        val tempOffsetV = if (chemistry == BatteryChemistry.LIFEPO4) 0.0 else (ambientTempC - 25.0) * 0.0012
        val compensatedV = restingVoltageV + tempOffsetV

        val curve: List<Pair<Double, Double>> = when (chemistry) {
            BatteryChemistry.FLOODED -> listOf(
                11.89 to 0.0, 12.06 to 25.0, 12.24 to 50.0, 12.45 to 75.0, 12.66 to 100.0
            )
            BatteryChemistry.AGM_FLAT, BatteryChemistry.AGM_SPIRAL -> listOf(
                11.92 to 0.0, 12.10 to 25.0, 12.30 to 50.0, 12.55 to 75.0, 12.82 to 100.0
            )
            BatteryChemistry.EFB -> listOf(
                11.90 to 0.0, 12.08 to 25.0, 12.28 to 50.0, 12.50 to 75.0, 12.74 to 100.0
            )
            BatteryChemistry.GEL -> listOf(
                11.96 to 0.0, 12.16 to 25.0, 12.38 to 50.0, 12.62 to 75.0, 12.85 to 100.0
            )
            BatteryChemistry.LIFEPO4 -> listOf(
                12.00 to 0.0, 12.80 to 15.0, 13.00 to 30.0, 13.15 to 50.0, 13.28 to 75.0, 13.40 to 100.0
            )
        }

        if (compensatedV <= curve.first().first) return 0.0
        if (compensatedV >= curve.last().first) return 100.0

        for (i in 0 until curve.lastIndex) {
            val (v0, s0) = curve[i]
            val (v1, s1) = curve[i + 1]
            if (compensatedV in v0..v1) {
                val t = (compensatedV - v0) / (v1 - v0)
                return (s0 + t * (s1 - s0)).coerceIn(0.0, 100.0)
            }
        }
        return 50.0
    }

    /**
     * Estimates internal resistance (mΩ) for a healthy battery of the specified chemistry & CCA rating.
     * Higher CCA ratings correspond to lower internal resistance (~2,600 / CCA baseline).
     */
    fun baselineHealthyResistanceMohm(config: BatteryConfig): Double {
        val cca = config.ratedCcaEquivalent.toDouble().coerceAtLeast(150.0)
        val scaleByChemistry = when (config.chemistry) {
            BatteryChemistry.AGM_SPIRAL -> 0.85
            BatteryChemistry.AGM_FLAT -> 0.92
            BatteryChemistry.EFB -> 0.98
            BatteryChemistry.FLOODED -> 1.08
            BatteryChemistry.GEL -> 1.12
            BatteryChemistry.LIFEPO4 -> 0.65
        }
        return (2650.0 / cca * scaleByChemistry).coerceIn(1.8, 16.0)
    }

    /**
     * Calculates resistance via Kelvin slope (ΔV / ΔI) when open-hardware provides both voltage & current samples.
     */
    fun estimateResistanceFromLoad(samples: List<BatteryWaveformSample>): Double? {
        val withCurrent = samples.mapNotNull { s ->
            val c = s.currentA
            if (c != null && abs(c) >= 0.5) s to c else null
        }
        if (withCurrent.size < 2) return null
        val (lowLoad, lowI) = withCurrent.minByOrNull { abs(it.second) } ?: return null
        val (highLoad, highI) = withCurrent.maxByOrNull { abs(it.second) } ?: return null
        val dI = abs(highI - lowI)
        val dV = abs(lowLoad.voltageV - highLoad.voltageV)
        if (dI < 1.5 || dV < 0.01) return null
        val rMohm = (dV / dI) * 1000.0
        return rMohm.takeIf { it in 1.0..120.0 }
    }

    fun evaluateBatteryHealth(
        samples: List<BatteryWaveformSample>,
        config: BatteryConfig,
        reportedResistanceMohm: Double? = null,
        reportedCca: Int? = null,
        reportedSohPct: Double? = null,
        reportedSocPct: Double? = null,
    ): BatteryHealthResult {
        val restingV = if (samples.isNotEmpty()) {
            // Use upper-median / steady samples to ignore brief ripple spikes
            val sorted = samples.map { it.voltageV }.sorted()
            sorted[sorted.size / 2]
        } else {
            config.chemistry.nominalFullV
        }

        val soc = (reportedSocPct ?: estimateSocPercent(restingV, config.chemistry, config.ambientTempC))
            .coerceIn(0.0, 100.0)

        val baselineR = baselineHealthyResistanceMohm(config)
        val measuredR = reportedResistanceMohm
            ?: estimateResistanceFromLoad(samples)
            ?: inferResistanceFromVoltageAndChem(restingV, config, baselineR)

        val computedSoh = reportedSohPct ?: ((baselineR / measuredR.coerceAtLeast(baselineR * 0.85)) * 100.0)
        val soh = computedSoh.coerceIn(10.0, 100.0)

        val ratedCca = config.ratedCcaEquivalent
        val measuredCca = reportedCca ?: ((ratedCca * (soh / 100.0)).roundToInt()).coerceIn(50, 3000)

        val verdict: BatteryOverallVerdict
        val recommendation: String
        when {
            restingV < 10.8 && config.chemistry != BatteryChemistry.LIFEPO4 -> {
                verdict = BatteryOverallVerdict.BAD_CELL
                recommendation = "Severe voltage drop indicates a shorted/sulfated cell. Replace battery before charging."
            }
            soh < 50.0 -> {
                verdict = BatteryOverallVerdict.REPLACE
                recommendation = "High internal resistance (${"%.1f".format(Locale.US, measuredR)} mΩ) and low CCA capacity. Replace soon."
            }
            soh in 50.0..69.9 && soc < 65.0 -> {
                verdict = BatteryOverallVerdict.CHARGE_RETEST
                recommendation = "Battery is deeply discharged (${soc.toInt()}% SOC). Fully charge and retest conductance."
            }
            soh < 70.0 -> {
                verdict = BatteryOverallVerdict.REPLACE
                recommendation = "State of Health below 70% (${soh.toInt()}%). Weak cold-crank margin; plan replacement."
            }
            soc < 70.0 -> {
                verdict = BatteryOverallVerdict.GOOD_RECHARGE
                recommendation = "Battery plates are healthy (${soh.toInt()}% SOH), but state of charge is low. Recharge battery."
            }
            else -> {
                verdict = BatteryOverallVerdict.GOOD
                recommendation = "Healthy battery with strong cold-cranking reserve and normal internal resistance."
            }
        }

        return BatteryHealthResult(
            restingVoltageV = restingV,
            socPct = soc,
            sohPct = soh,
            measuredCca = measuredCca,
            internalResistanceMohm = measuredR,
            verdict = verdict,
            recommendation = recommendation,
        )
    }

    fun evaluateCrankingTest(samples: List<BatteryWaveformSample>): CrankingTestResult {
        if (samples.isEmpty()) {
            return CrankingTestResult(
                minVoltageV = 0.0,
                recoveryVoltageV = 0.0,
                sagDropV = 0.0,
                durationMs = 0L,
                verdictLabel = "No waveform captured",
                isHealthy = false,
            )
        }
        val startV = samples.first().voltageV
        val minSample = samples.minByOrNull { it.voltageV } ?: samples.first()
        val endV = samples.last().voltageV
        val dipThreshold = startV - 0.6
        val dipSamples = samples.filter { it.voltageV < dipThreshold }
        val durationMs = if (dipSamples.size >= 2) {
            (dipSamples.last().offsetMs - dipSamples.first().offsetMs).coerceAtLeast(100L)
        } else {
            (samples.last().offsetMs - samples.first().offsetMs).coerceAtLeast(100L)
        }
        val sagDrop = (startV - minSample.voltageV).coerceAtLeast(0.0)

        val (verdict, healthy) = when {
            minSample.voltageV >= 10.2 -> "CRANKING NORMAL" to true
            minSample.voltageV >= 9.6 -> "MARGINAL SAG — MONITOR" to true
            minSample.voltageV >= 8.5 -> "CRANKING LOW — WEAK BATTERY" to false
            else -> "CRANKING FAILED — REPLACE" to false
        }

        return CrankingTestResult(
            minVoltageV = minSample.voltageV,
            recoveryVoltageV = endV,
            sagDropV = sagDrop,
            durationMs = durationMs,
            verdictLabel = verdict,
            isHealthy = healthy,
        )
    }

    fun evaluateChargingTest(
        idleSamples: List<BatteryWaveformSample>,
        loadedSamples: List<BatteryWaveformSample>,
        config: BatteryConfig,
    ): ChargingTestResult {
        val idleV = idleSamples.map { it.voltageV }.average().takeIf { !it.isNaN() } ?: 0.0
        val loadedV = loadedSamples.map { it.voltageV }.average().takeIf { !it.isNaN() } ?: idleV
        val combined = if (loadedSamples.size >= 3) loadedSamples else idleSamples
        val rippleMv = if (combined.size >= 3) {
            val maxV = combined.maxOf { it.voltageV }
            val minV = combined.minOf { it.voltageV }
            ((maxV - minV) * 1000.0).coerceIn(0.0, 2500.0)
        } else {
            0.0
        }

        val (verdict, healthy) = when {
            loadedV > config.chemistry.maxChargeV + 0.15 -> "OVERCHARGING — CHECK REGULATOR" to false
            loadedV < config.chemistry.minChargeV - 0.15 -> "LOW OUTPUT — CHECK ALTERNATOR" to false
            rippleMv > 450.0 -> "HIGH RIPPLE — CHECK DIODES" to false
            else -> "CHARGING NORMAL" to true
        }

        return ChargingTestResult(
            idleVoltageV = idleV,
            loadedVoltageV = loadedV,
            rippleMv = rippleMv,
            verdictLabel = verdict,
            isHealthy = healthy,
        )
    }

    private fun inferResistanceFromVoltageAndChem(
        restingV: Double,
        config: BatteryConfig,
        baselineR: Double,
    ): Double {
        val deficit = (config.chemistry.nominalFullV - restingV).coerceAtLeast(0.0)
        // Heuristic estimate when hardware only streams voltage without conductance/load current
        return (baselineR * (1.0 + deficit * 0.85)).coerceIn(baselineR, 45.0)
    }

    /**
     * Evaluates key-off parasitic sleep drain (mA). Most modern vehicles settle below 50 mA
     * once CAN/infotainment modules enter sleep (typically 20–45 minutes after key off).
     */
    fun evaluateParasiticDraw(
        measuredDrawMa: Double,
        estimatedAhCapacity: Double = 70.0,
    ): ParasiticDrawResult {
        val draw = measuredDrawMa.coerceAtLeast(0.0)
        val usableAh = (estimatedAhCapacity.coerceIn(20.0, 220.0)) * 0.5 // down to 50% SOC
        val daysToHalf = if (draw <= 1.0) 999.0 else (usableAh / (draw / 1000.0)) / 24.0

        val (verdict, healthy, guidance) = when {
            draw <= 50.0 -> Triple(
                "NORMAL SLEEP DRAW",
                true,
                "Within typical OEM specification (≤ 50 mA). Safe for multi-week parking.",
            )
            draw <= 100.0 -> Triple(
                "ELEVATED DRAW",
                false,
                "Slightly above normal (50–100 mA). Wait 30 min for ECU sleep, then check trunk/glovebox lights or aftermarket trackers.",
            )
            else -> Triple(
                "EXCESSIVE DRAIN",
                false,
                "High parasitic draw (> 100 mA). Perform a fuse-box millivolt drop test to isolate the awake circuit.",
            )
        }
        return ParasiticDrawResult(
            drawMa = draw,
            estDaysToFiftyPct = daysToHalf.coerceAtMost(365.0),
            verdictLabel = verdict,
            isHealthy = healthy,
            guidance = guidance,
        )
    }

    /**
     * Evaluates starter/ground cable voltage drop under load (typical SAE limit: ≤ 0.15–0.20 V per leg).
     */
    fun evaluateCableVoltageDrop(
        dropVoltageV: Double,
        loadCurrentA: Double? = null,
    ): CableVoltageDropResult {
        val drop = dropVoltageV.coerceAtLeast(0.0)
        val (verdict, healthy, guidance) = when {
            drop <= 0.15 -> Triple(
                "CABLES HEALTHY",
                true,
                "Low resistance path (≤ 0.15 V). Terminals and ground straps are clean.",
            )
            drop <= 0.30 -> Triple(
                "MARGINAL DROP",
                false,
                "Mild voltage drop (0.16–0.30 V). Clean battery posts, clamps, and chassis ground eyelet.",
            )
            else -> Triple(
                "HIGH RESISTANCE",
                false,
                "Excessive drop (> 0.30 V). Inspect corroded braided ground strap, loose starter lug, or internal cable green rot.",
            )
        }
        return CableVoltageDropResult(
            dropVoltageV = drop,
            loadCurrentA = loadCurrentA,
            verdictLabel = verdict,
            isHealthy = healthy,
            guidance = guidance,
        )
    }

    fun convertRatingStandard(
        value: Int,
        from: BatteryRatingStandard,
        to: BatteryRatingStandard,
    ): Int {
        val ccaEq = value * from.ccaFactor
        return (ccaEq / to.ccaFactor).roundToInt().coerceIn(50, 3500)
    }

    /**
     * Approximate available cold-cranking percentage vs 25°C baseline (BCI / SAE rule of thumb).
     */
    fun availableCapacityPercentAtTemp(tempC: Double, chemistry: BatteryChemistry): Double {
        val pct = if (chemistry == BatteryChemistry.LIFEPO4) {
            when {
                tempC >= 20 -> 100.0
                tempC >= 0 -> 82.0 + (tempC / 20.0) * 18.0
                tempC >= -20 -> 48.0 + ((tempC + 20.0) / 20.0) * 34.0
                else -> 38.0
            }
        } else {
            when {
                tempC >= 27 -> 100.0
                tempC >= 0 -> 65.0 + (tempC / 27.0) * 35.0
                tempC >= -18 -> 40.0 + ((tempC + 18.0) / 18.0) * 25.0
                else -> 30.0
            }
        }
        return pct.coerceIn(25.0, 100.0)
    }

    fun estimateReserveCapacityMinutes(config: BatteryConfig): Int {
        val cca = config.ratedCcaEquivalent.toDouble()
        val chemFactor = when (config.chemistry) {
            BatteryChemistry.AGM_FLAT, BatteryChemistry.AGM_SPIRAL -> 1.08
            BatteryChemistry.EFB -> 1.04
            BatteryChemistry.GEL -> 1.15
            BatteryChemistry.LIFEPO4 -> 1.45
            BatteryChemistry.FLOODED -> 1.0
        }
        return ((cca / 5.4) * chemFactor).roundToInt().coerceIn(30, 360)
    }

    fun compareWithPrevious(
        current: BatteryHealthResult,
        previous: SavedBatteryTest?,
    ): BatteryDeltaComparison? {
        previous ?: return null
        return BatteryDeltaComparison(
            deltaSohPct = current.sohPct - previous.sohPct,
            deltaResistanceMohm = current.internalResistanceMohm - previous.internalResistanceMohm,
            deltaVoltageV = current.restingVoltageV - previous.restingVoltageV,
            previousDateMs = previous.timestampMs,
        )
    }

    fun bmsReplacementChecklist(chemistry: BatteryChemistry): List<BmsChecklistItem> = listOf(
        BmsChecklistItem(
            id = "memory_saver",
            title = "Connect OBD/12V memory saver",
            detail = "Prevents radio presets, steering angle, and throttle adaptations from resetting while battery is disconnected.",
        ),
        BmsChecklistItem(
            id = "clean_terminals",
            title = "Wire-brush clamps & check ground strap",
            detail = "Confirm zero green corrosion and tighten terminal clamp nuts snugly (typically 5–7 N·m — do not overtighten lead posts).",
        ),
        BmsChecklistItem(
            id = "match_spec",
            title = "Verify chemistry (${chemistry.displayName}) & vent tube",
            detail = "Ensure replacement matches AGM/EFB/Flooded OEM requirement; reconnect trunk/cabin vent hose if equipped.",
            critical = true,
        ),
        BmsChecklistItem(
            id = "bms_reset",
            title = "Register new battery in BMS (Start-Stop vehicles)",
            detail = "Use OEM scan tool/coding (BMW ISTA, VAG 19-Gateway, Ford BMS Reset) so the alternator resets aging charge curves.",
            critical = chemistry == BatteryChemistry.AGM_FLAT || chemistry == BatteryChemistry.AGM_SPIRAL || chemistry == BatteryChemistry.EFB,
        ),
        BmsChecklistItem(
            id = "post_test",
            title = "Re-run Cranking & Charging Ripple test",
            detail = "Confirm resting voltage ≥ 12.6 V, crank min ≥ 10.2 V, and alternator ripple < 450 mV after installation.",
        ),
    )
}
