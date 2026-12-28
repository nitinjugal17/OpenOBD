package com.example.openobd.domain.egt

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import kotlin.math.pow

/**
 * Pure Kotlin thermodynamic calculator for Exhaust Gas Temperature (EGT),
 * mass exhaust flow, compressor work, and turbine efficiency estimation using
 * live OBD-II airflow, AFR/Lambda, fuel trims, MAP, and optional direct EGT PIDs.
 */
class EgtAndTurbineCalculator(
    private val maxHistoryPoints: Int = 180,
) {
    private var smoothedEgtC: Double? = null
    private val history = ArrayDeque<EgtTelemetrySample>(maxHistoryPoints + 2)
    private var maxEgtC = 0.0
    private var maxExhaustFlowGps = 0.0
    private var maxBoostPsi = 0.0
    private var maxCompressorWorkKw = 0.0
    private var effSum = 0.0
    private var effCount = 0

    fun reset() {
        smoothedEgtC = null
        history.clear()
        maxEgtC = 0.0
        maxExhaustFlowGps = 0.0
        maxBoostPsi = 0.0
        maxCompressorWorkKw = 0.0
        effSum = 0.0
        effCount = 0
    }

    fun historySnapshot(): List<EgtTelemetrySample> = history.toList()

    fun peakSummary(): EgtPeakSummary = EgtPeakSummary(
        maxEgtC = maxEgtC,
        maxExhaustFlowGps = maxExhaustFlowGps,
        maxBoostPsi = maxBoostPsi,
        maxCompressorWorkKw = maxCompressorWorkKw,
        avgTurbineEffPct = if (effCount > 0) effSum / effCount else null,
        sampleCount = history.size,
    )

    fun calculate(
        snapshot: VehicleHealthSnapshot,
        bundle: EgtObdSensorBundle,
        fuelType: EgtFuelType,
        config: TurbineCalculatorConfig,
        isSimulation: Boolean = false,
    ): EgtTelemetrySample {
        val cfg = config.normalized()
        val rpm = (snapshot.rpm?.takeIf { it.isFinite() } ?: 800.0).coerceIn(300.0, 9500.0)
        val loadPct = (snapshot.engineLoadPercent?.takeIf { it.isFinite() } ?: 25.0).coerceIn(0.0, 100.0)
        val throttlePct = (snapshot.throttlePercent?.takeIf { it.isFinite() } ?: 12.0).coerceIn(0.0, 100.0)
        val iatC = (snapshot.intakeAirTempC?.takeIf { it.isFinite() } ?: 30.0).coerceIn(-30.0, 110.0)
        val baroKpa = (bundle.baroKpa?.takeIf { it.isFinite() } ?: cfg.ambientPressureKpa).coerceIn(60.0, 110.0)
        val mapKpa = (snapshot.mapKpa?.takeIf { it.isFinite() } ?: (baroKpa * (0.32 + 0.68 * loadPct / 100.0))).coerceIn(15.0, 420.0)

        // 1) Airflow: prefer real MAF (0110), else Speed-Density estimate
        val rawMaf = snapshot.mafGramsPerSec?.takeIf { it.isFinite() && it > 0.2 }
        val (airflowGps, isAirflowEstimated) = if (rawMaf != null) {
            rawMaf to false
        } else {
            estimateSpeedDensityMafGps(
                rpm = rpm,
                mapKpa = mapKpa,
                iatC = iatC,
                displacementL = cfg.displacementL,
                volumetricEffPct = cfg.volumetricEfficiencyPct,
            ) to true
        }

        // 2) Lambda / AFR: prefer Mode 0144 (allowing lean diesel λ up to 3.6), else derive from STFT/LTFT + high-load enrichment
        val directLambda = bundle.commandedLambda?.takeIf { it in 0.55..3.6 }
        val (lambda, isLambdaEstimated) = if (directLambda != null) {
            directLambda to false
        } else {
            val trimPct = (snapshot.stftPercent ?: 0.0) + (snapshot.ltftPercent ?: 0.0)
            // Positive trim means ECU adds fuel (correcting lean condition); residual leans EGT slightly.
            val trimLambdaOffset = (trimPct / 100.0) * 0.25
            val wotEnrich = when {
                fuelType == EgtFuelType.DIESEL -> {
                    // Diesels always run lean (λ ~ 3.5 idle to ~1.25 full load)
                    (2.8 - 1.55 * (loadPct / 100.0)).coerceIn(1.18, 3.6) - 1.0
                }
                loadPct >= 75.0 || throttlePct >= 70.0 -> -0.14 * ((loadPct - 70.0).coerceAtLeast(0.0) / 30.0)
                else -> 0.0
            }
            (1.0 + wotEnrich + trimLambdaOffset).coerceIn(0.72, 3.5) to true
        }
        val afr = lambda * fuelType.stoichAfr
        val fuelFlowGps = (airflowGps / afr.coerceAtLeast(5.0)).coerceAtLeast(0.05)
        val exhaustMassFlowGps = airflowGps + fuelFlowGps

        // 3) EGT: direct PID 0178 > Cat 013C + manifold offset > airflow + AFR thermal model
        val (rawTargetEgtC, source) = when {
            isSimulation && bundle.egtBank1C != null -> bundle.egtBank1C to EgtDataSource.SIMULATION
            bundle.egtBank1C != null && bundle.egtBank1C in 50.0..1200.0 -> bundle.egtBank1C to EgtDataSource.OBD_DIRECT_0178
            bundle.catalystTempB1S1C != null && bundle.catalystTempB1S1C in 80.0..1150.0 -> {
                val offset = 15.0 + 35.0 * (loadPct / 100.0)
                (bundle.catalystTempB1S1C + offset) to EgtDataSource.CATALYST_013C
            }
            else -> estimateCombustionEgtC(
                fuelType = fuelType,
                airflowGps = airflowGps,
                rpm = rpm,
                loadPct = loadPct,
                lambda = lambda,
                iatC = iatC,
                timingAdvanceDeg = bundle.timingAdvanceDeg,
            ) to (if (isSimulation) EgtDataSource.SIMULATION else EgtDataSource.AIRFLOW_AFR_MODEL)
        }

        // Apply thermal inertia smoothing (exhaust manifold lags instantaneous PID jumps)
        val alpha = if (source == EgtDataSource.OBD_DIRECT_0178) 0.55 else 0.28
        val egtC = smoothedEgtC?.let { it + alpha * (rawTargetEgtC - it) } ?: rawTargetEgtC
        smoothedEgtC = egtC

        // 4) Turbocharger / Turbine thermodynamics
        val pressureRatio = (mapKpa / baroKpa).coerceAtLeast(1.0)
        val boostPsi = ((mapKpa - baroKpa) * 0.145038)
        val tInK = iatC + 273.15
        val tEgtK = egtC + 273.15
        val etaComp = (cfg.compressorEfficiencyPct / 100.0).coerceIn(0.45, 0.88)
        val etaMech = (cfg.mechanicalEfficiencyPct / 100.0).coerceIn(0.80, 0.99)

        val mAirKgS = airflowGps / 1000.0
        val mExhKgS = exhaustMassFlowGps / 1000.0
        val compExp = (GAMMA_AIR - 1.0) / GAMMA_AIR // ~0.2857
        val compIsentropicTerm = pressureRatio.pow(compExp) - 1.0

        val compressorOutletTempC = if (pressureRatio > 1.02) {
            iatC + (tInK * compIsentropicTerm / etaComp)
        } else {
            iatC
        }

        // W_comp (kW) = m_air * cp_air * T_in_K * (PR^0.2857 - 1) / η_c
        val compressorWorkKw = if (pressureRatio > 1.02) {
            (mAirKgS * CP_AIR_KJ_PER_KGK * tInK * compIsentropicTerm / etaComp).coerceAtLeast(0.0)
        } else {
            0.0
        }

        // Turbine expansion ratio approximates compressor PR + exhaust backpressure delta
        val expansionRatio = if (pressureRatio > 1.02) {
            (1.0 + (pressureRatio - 1.0) * 1.18 + (exhaustMassFlowGps / 250.0) * 0.22).coerceIn(1.02, 4.5)
        } else {
            1.0
        }
        val turbExp = (fuelType.gammaExhaust - 1.0) / fuelType.gammaExhaust
        val turbIdealPowerKw = if (expansionRatio > 1.02) {
            (mExhKgS * fuelType.cpExhaustKjPerKgK * tEgtK * (1.0 - (1.0 / expansionRatio).pow(turbExp)))
                .coerceAtLeast(0.0)
        } else {
            0.0
        }

        // Required turbine efficiency to drive compressor at current boost & exhaust enthalpy
        val turbineEfficiencyPct = if (pressureRatio > 1.05 && turbIdealPowerKw > 0.25) {
            ((compressorWorkKw / (etaMech * turbIdealPowerKw)) * 100.0).coerceIn(25.0, 92.0)
        } else {
            null
        }

        val turbineDeltaTC = if (mExhKgS > 0.002 && compressorWorkKw > 0.0) {
            compressorWorkKw / (etaMech * mExhKgS * fuelType.cpExhaustKjPerKgK)
        } else {
            0.0
        }

        val zone = classifyZone(egtC, fuelType)

        val sample = EgtTelemetrySample(
            timestampMs = snapshot.timestampMs,
            egtC = egtC,
            source = source,
            airflowGps = airflowGps,
            isAirflowEstimated = isAirflowEstimated,
            fuelFlowGps = fuelFlowGps,
            exhaustMassFlowGps = exhaustMassFlowGps,
            lambda = lambda,
            isLambdaEstimated = isLambdaEstimated,
            afr = afr,
            mapKpa = mapKpa,
            baroKpa = baroKpa,
            boostPsi = boostPsi,
            pressureRatio = pressureRatio,
            compressorOutletTempC = compressorOutletTempC,
            compressorWorkKw = compressorWorkKw,
            turbineIdealPowerKw = turbIdealPowerKw,
            turbineEfficiencyPct = turbineEfficiencyPct,
            turbineDeltaTC = turbineDeltaTC,
            alertZone = zone,
        )

        recordSample(sample)
        return sample
    }

    private fun recordSample(sample: EgtTelemetrySample) {
        if (sample.egtC > maxEgtC) maxEgtC = sample.egtC
        if (sample.exhaustMassFlowGps > maxExhaustFlowGps) maxExhaustFlowGps = sample.exhaustMassFlowGps
        if (sample.boostPsi > maxBoostPsi) maxBoostPsi = sample.boostPsi
        if (sample.compressorWorkKw > maxCompressorWorkKw) maxCompressorWorkKw = sample.compressorWorkKw
        sample.turbineEfficiencyPct?.let {
            effSum += it
            effCount++
        }
        history.addLast(sample)
        while (history.size > maxHistoryPoints) {
            history.removeFirst()
        }
    }

    companion object {
        private const val GAMMA_AIR = 1.4
        private const val CP_AIR_KJ_PER_KGK = 1.005
        private const val R_SPECIFIC_AIR = 0.28705 // kJ / (kg·K)

        /**
         * Speed-density airflow approximation (g/s) when Mode 0110 MAF is unavailable.
         */
        fun estimateSpeedDensityMafGps(
            rpm: Double,
            mapKpa: Double,
            iatC: Double,
            displacementL: Double,
            volumetricEffPct: Double,
        ): Double {
            val tempK = (iatC + 273.15).coerceAtLeast(220.0)
            val airDensityKgM3 = mapKpa / (R_SPECIFIC_AIR * tempK)
            val volumeFlowM3S = (displacementL / 1000.0) * (rpm / 120.0) * (volumetricEffPct / 100.0)
            return (airDensityKgM3 * volumeFlowM3S * 1000.0).coerceIn(0.5, 600.0)
        }

        /**
         * Physics-inspired steady-state EGT model from engine load, airflow, RPM, AFR/λ, and ignition timing.
         */
        fun estimateCombustionEgtC(
            fuelType: EgtFuelType,
            airflowGps: Double,
            rpm: Double,
            loadPct: Double,
            lambda: Double,
            iatC: Double,
            timingAdvanceDeg: Double?,
        ): Double {
            val loadFrac = (loadPct / 100.0).coerceIn(0.0, 1.0)
            val rpmFactor = ((rpm - 750.0) / 5750.0).coerceIn(0.0, 1.0)
            val flowFactor = (airflowGps / 160.0).coerceIn(0.0, 1.25)

            // Blend engine load with mass airflow so light-throttle revving stays realistic
            val thermalFactor = (0.58 * loadFrac + 0.24 * rpmFactor + 0.18 * flowFactor).coerceIn(0.0, 1.15)
            val baseTemp = fuelType.baseIdleEgtC + (fuelType.peakLoadEgtC - fuelType.baseIdleEgtC) * thermalFactor

            // AFR / Lambda effect:
            // - For spark-ignition fuels: lean (> 1.0) spikes EGT steeply; rich (< 1.0) cools via latent heat.
            // - For diesel: lower lambda (closer to 1.25) means more fuel injected -> higher EGT.
            val afrDeltaC = if (fuelType == EgtFuelType.DIESEL) {
                val richness = (1.9 - lambda).coerceIn(-0.8, 0.7)
                richness * 210.0
            } else {
                when {
                    lambda > 1.0 -> ((lambda - 1.0).coerceAtMost(0.25)) * 420.0
                    lambda < 0.98 -> ((lambda - 0.98).coerceAtLeast(-0.26)) * 310.0
                    else -> 0.0
                }
            }

            // Intake air heat soak propagates partially to exhaust gas temperature
            val iatDeltaC = (iatC - 25.0) * 0.65

            // Retarded ignition timing dumps unspent combustion heat into exhaust manifold
            val timingDeltaC = if (fuelType != EgtFuelType.DIESEL && timingAdvanceDeg != null) {
                ((14.0 - timingAdvanceDeg).coerceIn(-12.0, 22.0)) * 5.2
            } else {
                0.0
            }

            return (baseTemp + afrDeltaC + iatDeltaC + timingDeltaC)
                .coerceIn(120.0, fuelType.gaugeMaxC + 40.0)
        }

        fun classifyZone(egtC: Double, fuelType: EgtFuelType): EgtAlertZone = when {
            egtC >= fuelType.criticalTempC -> EgtAlertZone.CRITICAL
            egtC >= fuelType.warningTempC -> EgtAlertZone.WARM
            egtC >= fuelType.optimalMinC -> EgtAlertZone.OPTIMAL
            else -> EgtAlertZone.COOL
        }
    }
}
