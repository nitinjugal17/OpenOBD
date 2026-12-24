package com.example.openobd.domain.dyno

import kotlin.math.PI

private const val FTLB_TO_NM = 1.355818
private const val HP_TO_KW = 0.745699872
private const val HP_TORQUE_CONST = 5252.0

enum class DrumDynoInputMode(val label: String) {
    LIVE_OBD("Live RPM/Load"),
    SIM_SWEEP("Sim Sweep"),
    BENCH_SLIDERS("Manual Bench"),
}

enum class DrumDynoSweepPreset(
    val label: String,
    val subtitle: String,
    val startRpm: Double,
    val endRpm: Double,
    val baseLoadPct: Double,
    val peakLoadPct: Double,
) {
    WOT_PULL("WOT Pull", "3rd gear 1.2k–6.8k @ 100%", 1200.0, 6800.0, 52.0, 100.0),
    TURBO_SPOOL("Turbo Spool", "Boost ramp 1.5k–6.5k", 1500.0, 6500.0, 38.0, 100.0),
    CITY_CRUISE("City Load", "Part-throttle 1.1k–3.8k", 1100.0, 3800.0, 24.0, 68.0),
    TRACK_REDLINE("Track Sweep", "High-band 2.8k–7.2k", 2800.0, 7200.0, 82.0, 100.0),
}

data class DrumDynoCurvePoint(
    val rpm: Double,
    val loadPct: Double,
    val wheelHp: Double,
    val crankHp: Double,
    val wheelKw: Double,
    val wheelTorqueNm: Double,
    val crankTorqueNm: Double,
    val wheelTorqueFtLb: Double,
    val crankTorqueFtLb: Double,
    val vePct: Double,
)

data class DrumDynoCurveSummary(
    val points: List<DrumDynoCurvePoint>,
    val peakWheelHp: Double,
    val peakWheelHpRpm: Double,
    val peakCrankHp: Double,
    val peakWheelTorqueNm: Double,
    val peakWheelTorqueFtLb: Double,
    val peakWheelTorqueRpm: Double,
    val avgLoadPct: Double,
    val crossoverRpm: Double?,
    val isSimulated: Boolean,
)

/**
 * Pure-Kotlin simulated chassis/drum dynamometer engine producing live and swept
 * horsepower & torque curves from engine RPM, OBD-II Engine Load (PID 0104),
 * displacement, fuel profile, drivetrain loss, and SAE J1349 atmospheric correction.
 */
object SimulatedDrumDynoEngine {

    fun buildPointAt(
        rpm: Double,
        loadPct: Double,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
    ): DrumDynoCurvePoint {
        val norm = config.normalized()
        val safeRpm = rpm.coerceIn(500.0, 8500.0)
        val safeLoad = loadPct.coerceIn(5.0, 105.0)
        val baro = VirtualDynoEngine.estimateBarometricKpa(norm.elevationM)
        val sae = VirtualDynoEngine.computeSaeCorrectionFactor(norm.ambientTempC, baro, norm.useSaeCorrection)
        val efficiency = (1.0 - norm.effectiveLossPct / 100.0).coerceIn(0.55, 1.0)

        val ve = LivePowerEstimator.estimateVolumetricEfficiency(safeRpm, fuelProfile)
        val crankNm = LivePowerEstimator.estimateCrankTorqueNmFromRpmLoad(
            rpm = safeRpm,
            engineLoadPercent = safeLoad,
            displacementL = norm.engineDisplacementL,
            profile = fuelProfile,
            saeFactor = sae,
        )
        val wheelNm = crankNm * efficiency
        val crankFtLb = crankNm / FTLB_TO_NM
        val wheelFtLb = wheelNm / FTLB_TO_NM
        val crankHp = (crankFtLb * safeRpm) / HP_TORQUE_CONST
        val wheelHp = (wheelFtLb * safeRpm) / HP_TORQUE_CONST

        return DrumDynoCurvePoint(
            rpm = safeRpm,
            loadPct = safeLoad,
            wheelHp = wheelHp,
            crankHp = crankHp,
            wheelKw = wheelHp * HP_TO_KW,
            wheelTorqueNm = wheelNm,
            crankTorqueNm = crankNm,
            wheelTorqueFtLb = wheelFtLb,
            crankTorqueFtLb = crankFtLb,
            vePct = ve * 100.0,
        )
    }

    /**
     * Generates a complete virtual dyno curve for the given preset sweep,
     * optionally clipped to [progress] (0.05..1.0) for animated roller pulls.
     */
    fun buildSweepCurve(
        preset: DrumDynoSweepPreset,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        progress: Float = 1f,
        steps: Int = 36,
    ): DrumDynoCurveSummary {
        val clampedSteps = steps.coerceIn(10, 80)
        val endStep = (clampedSteps * progress.coerceIn(0.08f, 1f)).toInt().coerceAtLeast(2)
        val points = (0..endStep).map { i ->
            val frac = i.toDouble() / clampedSteps.toDouble()
            val rpm = preset.startRpm + (preset.endRpm - preset.startRpm) * frac
            val load = when (preset) {
                DrumDynoSweepPreset.TURBO_SPOOL -> {
                    val spool = (frac / 0.34).coerceIn(0.0, 1.0)
                    val eased = spool * spool * (3.0 - 2.0 * spool)
                    preset.baseLoadPct + (preset.peakLoadPct - preset.baseLoadPct) * eased
                }
                else -> {
                    val ramp = (frac / 0.20).coerceIn(0.0, 1.0)
                    preset.baseLoadPct + (preset.peakLoadPct - preset.baseLoadPct) * ramp
                }
            }
            buildPointAt(rpm, load, config, fuelProfile)
        }
        return summarize(points, isSimulated = true)
    }

    /**
     * Generates a full-band static bench curve for a user-selected Engine Load % slider.
     */
    fun buildBenchCurve(
        loadPct: Double,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        startRpm: Double = 1000.0,
        endRpm: Double = 6800.0,
        steps: Int = 36,
    ): DrumDynoCurveSummary {
        val safeEnd = endRpm.coerceAtLeast(startRpm + 500.0)
        val n = steps.coerceIn(10, 80)
        val points = (0..n).map { i ->
            val frac = i.toDouble() / n.toDouble()
            val rpm = startRpm + (safeEnd - startRpm) * frac
            buildPointAt(rpm, loadPct, config, fuelProfile)
        }
        return summarize(points, isSimulated = true)
    }

    /**
     * Converts live recorded OBD-II RPM & Load samples into a smooth sorted drum curve.
     */
    fun buildCurveFromLiveSamples(
        samples: List<LivePowerSample>,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        bucketRpm: Int = 200,
    ): DrumDynoCurveSummary {
        val valid = samples.filter { it.rpm >= 500.0 && (it.engineLoadPercent != null || it.throttlePercent != null) }
        if (valid.isEmpty()) return summarize(emptyList(), isSimulated = false)

        val points = valid
            .groupBy { (it.rpm / bucketRpm).toInt() * bucketRpm }
            .toSortedMap()
            .values
            .map { bucket ->
                val avgRpm = bucket.sumOf { it.rpm } / bucket.size
                val avgLoad = bucket.sumOf { it.engineLoadPercent ?: it.throttlePercent ?: 45.0 } / bucket.size
                buildPointAt(avgRpm, avgLoad, config, fuelProfile)
            }
        return summarize(points, isSimulated = false)
    }

    fun summarize(points: List<DrumDynoCurvePoint>, isSimulated: Boolean): DrumDynoCurveSummary {
        if (points.isEmpty()) {
            return DrumDynoCurveSummary(
                points = emptyList(),
                peakWheelHp = 0.0,
                peakWheelHpRpm = 0.0,
                peakCrankHp = 0.0,
                peakWheelTorqueNm = 0.0,
                peakWheelTorqueFtLb = 0.0,
                peakWheelTorqueRpm = 0.0,
                avgLoadPct = 0.0,
                crossoverRpm = null,
                isSimulated = isSimulated,
            )
        }
        val peakHpPt = points.maxBy { it.wheelHp }
        val peakTqPt = points.maxBy { it.wheelTorqueNm }
        val hasCrossover = points.first().rpm <= HP_TORQUE_CONST && points.last().rpm >= HP_TORQUE_CONST
        return DrumDynoCurveSummary(
            points = points,
            peakWheelHp = peakHpPt.wheelHp,
            peakWheelHpRpm = peakHpPt.rpm,
            peakCrankHp = peakHpPt.crankHp,
            peakWheelTorqueNm = peakTqPt.wheelTorqueNm,
            peakWheelTorqueFtLb = peakTqPt.wheelTorqueFtLb,
            peakWheelTorqueRpm = peakTqPt.rpm,
            avgLoadPct = points.sumOf { it.loadPct } / points.size,
            crossoverRpm = if (hasCrossover) HP_TORQUE_CONST else null,
            isSimulated = isSimulated,
        )
    }
}
