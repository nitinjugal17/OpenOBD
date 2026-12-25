package com.example.openobd.domain.dyno

import com.example.openobd.domain.drag.DragRunSnapshot
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.drag.TelemetryLogSample
import kotlin.math.atan
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin motorsport virtual dynamometer physics engine.
 *
 * Computes tractive wheel force, wheel horsepower (WHP/kW), estimated crank HP (BHP),
 * and wheel/crank torque (Nm / lb-ft) from time-series vehicle acceleration curves
 * plus aerodynamic drag, rolling resistance, road grade, rotational inertia, and
 * SAE J1349 atmospheric correction.
 */
object VirtualDynoEngine {

    private const val GRAVITY_MS2 = 9.80665
    private const val WATTS_PER_HP = 745.699872
    private const val HP_TORQUE_CONST = 5252.0
    private const val FTLB_TO_NM = 1.355818
    private const val R_AIR = 287.05
    private const val SEA_LEVEL_KPA = 101.325
    private const val KMH_TO_MS = 1.0 / 3.6
    private const val KMH_TO_MPH = 0.621371192
    private const val KG_TO_LB = 2.20462262
    private const val MIN_SPEED_KMH = 12.0
    private const val MIN_ACCEL_G = 0.02
    private const val MIN_RPM_FOR_TORQUE = 600.0
    private const val ROTATIONAL_INERTIA_FACTOR = 1.06

    fun estimateBarometricKpa(elevationM: Double): Double {
        val h = elevationM.coerceIn(-100.0, 5000.0)
        return SEA_LEVEL_KPA * (1.0 - 2.25577e-5 * h).pow(5.25588)
    }

    fun computeAirDensity(tempC: Double, barometricKpa: Double): Double {
        val tempK = (tempC + 273.15).coerceAtLeast(220.0)
        return (barometricKpa * 1000.0) / (R_AIR * tempK)
    }

    /**
     * SAE J1349 dry-air atmospheric correction factor (simplified dry barometric approximation).
     */
    fun computeSaeCorrectionFactor(tempC: Double, barometricKpa: Double, enabled: Boolean): Double {
        if (!enabled) return 1.0
        val tempK = (tempC + 273.15).coerceAtLeast(220.0)
        val pDry = barometricKpa.coerceIn(50.0, 115.0)
        val cf = 1.18 * (99.0 / pDry) * sqrt(tempK / 298.15) - 0.18
        return cf.coerceIn(0.85, 1.30)
    }

    fun analyzeSavedDragRun(
        run: SavedDragRun,
        config: DynoVehicleConfig,
    ): DynoRunResult = analyzeSamples(
        samples = run.samples,
        config = config,
        label = "Run #${run.id}${if (run.isSimulated) " (Sim)" else ""}",
        vehicleLabel = run.vehicleLabel,
        timestampMs = run.timestampMs,
        isSimulated = run.isSimulated,
        sourceLabel = run.sourceMode.label,
        slopePercent = run.slopePercent,
        quarterMileSec = run.quarterMileSec,
        quarterMileTrapKmh = run.quarterMileTrapKmh,
        zeroTo100KmhSec = run.zeroTo100KmhSec,
    )

    fun analyzeLiveSnapshot(
        snapshot: DragRunSnapshot,
        vehicleLabel: String,
        config: DynoVehicleConfig,
    ): DynoRunResult = analyzeSamples(
        samples = snapshot.samples,
        config = config,
        label = if (snapshot.isSimulated) "Live Sim Pull" else "Live Dyno Pull",
        vehicleLabel = vehicleLabel,
        timestampMs = System.currentTimeMillis(),
        isSimulated = snapshot.isSimulated,
        sourceLabel = snapshot.activeSourceLabel,
        slopePercent = snapshot.slopePercent,
        quarterMileSec = snapshot.splits.quarterMileSec,
        quarterMileTrapKmh = snapshot.splits.quarterMileTrapKmh,
        zeroTo100KmhSec = snapshot.splits.zeroTo100KmhSec,
    )

    fun estimateFromDragMetrics(
        config: DynoVehicleConfig,
        quarterMileSec: Double?,
        quarterMileTrapKmh: Double?,
        zeroTo100KmhSec: Double?,
    ): DynoDragEstimate {
        val norm = config.normalized()
        val weightLb = norm.totalWeightLb
        val lossFactor = (1.0 - norm.effectiveLossPct / 100.0).coerceAtLeast(0.55)
        val baro = estimateBarometricKpa(norm.elevationM)
        val rho = computeAirDensity(norm.ambientTempC, baro)
        val sae = computeSaeCorrectionFactor(norm.ambientTempC, baro, norm.useSaeCorrection)

        // Roger Huntington / Patrick Hale quarter-mile trap speed formula: WHP = W_lb * (V_mph / 234)^3
        val trapWhp = quarterMileTrapKmh?.takeIf { it > 60.0 }?.let { kmh ->
            val mph = kmh * KMH_TO_MPH
            (weightLb * (mph / 234.0).pow(3.0)) * sae
        }
        // Quarter-mile elapsed time formula: WHP = W_lb / (ET / 5.825)^3
        val etWhp = quarterMileSec?.takeIf { it in 6.0..35.0 }?.let { et ->
            (weightLb / (et / 5.825).pow(3.0)) * sae
        }
        // 0-100 km/h work-energy + aerodynamic/rolling loss average power estimate
        val z100AvgWhp = zeroTo100KmhSec?.takeIf { it in 1.5..35.0 }?.let { sec ->
            val vEnd = 100.0 * KMH_TO_MS
            val vMid = vEnd * 0.55
            val m = norm.totalWeightKg
            val mEff = m * if (norm.includeRotationalInertia) ROTATIONAL_INERTIA_FACTOR else 1.0
            val pKinetic = (0.5 * mEff * vEnd * vEnd) / sec
            val fAero = 0.5 * rho * norm.dragCoefficientCd * norm.frontalAreaM2 * vMid * vMid
            val fRoll = norm.rollingResistanceCrr * m * GRAVITY_MS2
            val pLoss = (fAero + fRoll) * vMid
            ((pKinetic + pLoss) / WATTS_PER_HP) * sae
        }
        // Peak WHP during a full pull is typically ~1.18x higher than average power from 0-100 km/h
        val z100PeakWhp = z100AvgWhp?.let { it * 1.18 }

        return DynoDragEstimate(
            quarterMileTrapWhp = trapWhp,
            quarterMileTrapBhp = trapWhp?.div(lossFactor),
            quarterMileEtWhp = etWhp,
            quarterMileEtBhp = etWhp?.div(lossFactor),
            zeroTo100AvgWhp = z100AvgWhp,
            zeroTo100PeakEstWhp = z100PeakWhp,
        )
    }

    fun analyzeSamples(
        samples: List<TelemetryLogSample>,
        config: DynoVehicleConfig,
        label: String = "Dyno Pull",
        vehicleLabel: String = "Vehicle",
        timestampMs: Long = System.currentTimeMillis(),
        isSimulated: Boolean = false,
        sourceLabel: String = "OBD",
        slopePercent: Double? = null,
        quarterMileSec: Double? = null,
        quarterMileTrapKmh: Double? = null,
        zeroTo100KmhSec: Double? = null,
    ): DynoRunResult {
        val norm = config.normalized()
        val m = norm.totalWeightKg
        val mEff = m * if (norm.includeRotationalInertia) ROTATIONAL_INERTIA_FACTOR else 1.0
        val lossFactor = (1.0 - norm.effectiveLossPct / 100.0).coerceAtLeast(0.55)
        val baroKpa = estimateBarometricKpa(norm.elevationM)
        val airDensity = computeAirDensity(norm.ambientTempC, baroKpa)
        val saeCf = computeSaeCorrectionFactor(norm.ambientTempC, baroKpa, norm.useSaeCorrection)
        val gradeForceN = slopePercent?.let {
            val clampedSlope = it.coerceIn(-15.0, 15.0)
            m * GRAVITY_MS2 * sin(atan(clampedSlope / 100.0))
        } ?: 0.0

        val dragEst = estimateFromDragMetrics(norm, quarterMileSec, quarterMileTrapKmh, zeroTo100KmhSec)

        if (samples.size < 3) {
            return emptyResult(
                label = label,
                vehicleLabel = vehicleLabel,
                timestampMs = timestampMs,
                isSimulated = isSimulated,
                sourceLabel = sourceLabel,
                slopePercent = slopePercent,
                config = norm,
                airDensity = airDensity,
                baroKpa = baroKpa,
                saeCf = saeCf,
                dragEst = dragEst,
                note = "At least 3 telemetry samples required to plot a dyno curve.",
            )
        }

        val sorted = samples.sortedBy { it.timeSec }

        // Derive smoothed acceleration (m/s^2) using central finite differences where available
        val rawAccelsMs2 = DoubleArray(sorted.size) { i ->
            when {
                i == 0 -> {
                    val dt = (sorted[1].timeSec - sorted[0].timeSec).coerceAtLeast(0.02)
                    ((sorted[1].speedKmh - sorted[0].speedKmh) * KMH_TO_MS) / dt
                }
                i == sorted.lastIndex -> {
                    val dt = (sorted[i].timeSec - sorted[i - 1].timeSec).coerceAtLeast(0.02)
                    ((sorted[i].speedKmh - sorted[i - 1].speedKmh) * KMH_TO_MS) / dt
                }
                else -> {
                    val dt = (sorted[i + 1].timeSec - sorted[i - 1].timeSec).coerceAtLeast(0.04)
                    ((sorted[i + 1].speedKmh - sorted[i - 1].speedKmh) * KMH_TO_MS) / dt
                }
            }.coerceIn(-15.0, 20.0)
        }

        val smoothedAccels = movingAverage(rawAccelsMs2, norm.smoothingWindow)

        val curve = ArrayList<DynoCurvePoint>(sorted.size)
        for (i in sorted.indices) {
            val s = sorted[i]
            val aMs2 = smoothedAccels[i]
            val accelG = aMs2 / GRAVITY_MS2
            if (s.speedKmh < MIN_SPEED_KMH || accelG < MIN_ACCEL_G) continue

            val vMs = s.speedKmh * KMH_TO_MS
            val fAccel = mEff * aMs2
            val fAero = 0.5 * airDensity * norm.dragCoefficientCd * norm.frontalAreaM2 * vMs * vMs
            val fRoll = norm.rollingResistanceCrr * m * GRAVITY_MS2
            val fTotal = (fAccel + fAero + fRoll + gradeForceN).coerceAtLeast(0.0)

            val pWheelW = fTotal * vMs
            val wheelHp = ((pWheelW / WATTS_PER_HP) * saeCf).coerceIn(0.0, 2500.0)
            val crankHp = wheelHp / lossFactor
            val wheelKw = ((pWheelW / 1000.0) * saeCf).coerceIn(0.0, 1900.0)
            val crankKw = wheelKw / lossFactor
            val aeroLossHp = ((fAero * vMs) / WATTS_PER_HP) * saeCf
            val rollLossHp = ((fRoll * vMs) / WATTS_PER_HP) * saeCf

            val validRpm = s.rpm?.takeIf { it >= MIN_RPM_FOR_TORQUE }
            val wtqFtLb = validRpm?.let { (wheelHp * HP_TORQUE_CONST) / it }
            val ctqFtLb = wtqFtLb?.div(lossFactor)
            val wtqNm = wtqFtLb?.times(FTLB_TO_NM)
            val ctqNm = ctqFtLb?.times(FTLB_TO_NM)

            curve.add(
                DynoCurvePoint(
                    timeSec = s.timeSec,
                    speedKmh = s.speedKmh,
                    rpm = validRpm,
                    accelG = accelG,
                    wheelHp = wheelHp,
                    crankHp = crankHp,
                    wheelKw = wheelKw,
                    crankKw = crankKw,
                    wheelTorqueFtLb = wtqFtLb,
                    crankTorqueFtLb = ctqFtLb,
                    wheelTorqueNm = wtqNm,
                    crankTorqueNm = ctqNm,
                    aeroLossHp = aeroLossHp,
                    rollingLossHp = rollLossHp,
                )
            )
        }

        if (curve.isEmpty()) {
            return emptyResult(
                label = label,
                vehicleLabel = vehicleLabel,
                timestampMs = timestampMs,
                isSimulated = isSimulated,
                sourceLabel = sourceLabel,
                slopePercent = slopePercent,
                config = norm,
                airDensity = airDensity,
                baroKpa = baroKpa,
                saeCf = saeCf,
                dragEst = dragEst,
                note = "No accelerating segment above 12 km/h found in this run.",
            )
        }

        // Smooth final power curve slightly to tame sensor spikes
        val smoothCurve = smoothCurvePower(curve, window = if (norm.smoothingWindow >= 3) 3 else 1, lossFactor = lossFactor)

        // Bin points into 250-RPM buckets (taking upper 75th percentile / peak per bucket) for clean RPM dyno plots
        val rpmPoints = buildRpmBucketCurve(smoothCurve)
        val peakHpPt = smoothCurve.maxBy { it.wheelHp }
        val peakTqPt = smoothCurve.mapNotNull { pt -> pt.wheelTorqueNm?.let { pt to it } }
            .maxByOrNull { it.second }?.first

        val powerToWeight = peakHpPt.wheelHp / (norm.totalWeightKg / 1000.0)
        val qualityNote = buildString {
            append("${smoothCurve.size} valid accel pts")
            if (slopePercent != null) {
                append(String.format(java.util.Locale.US, " · grade %+.1f%% compensated", slopePercent))
            } else {
                append(" · flat road assumed")
            }
            if (rpmPoints.size < 3) {
                append(" · limited RPM data (use vs Speed)")
            }
            if (isSimulated) {
                append(" · simulated pull")
            }
        }

        return DynoRunResult(
            label = label,
            vehicleLabel = vehicleLabel,
            timestampMs = timestampMs,
            isSimulated = isSimulated,
            sourceLabel = sourceLabel,
            slopePercent = slopePercent,
            config = norm,
            airDensityKgM3 = airDensity,
            barometricKpa = baroKpa,
            saeCorrectionFactor = saeCf,
            curvePoints = smoothCurve,
            rpmPoints = rpmPoints,
            peakWheelHp = peakHpPt.wheelHp,
            peakWheelHpRpm = peakHpPt.rpm,
            peakWheelHpSpeedKmh = peakHpPt.speedKmh,
            peakCrankHp = peakHpPt.crankHp,
            peakWheelKw = peakHpPt.wheelKw,
            peakWheelTorqueNm = peakTqPt?.wheelTorqueNm,
            peakWheelTorqueFtLb = peakTqPt?.wheelTorqueFtLb,
            peakWheelTorqueRpm = peakTqPt?.rpm,
            peakWheelTorqueSpeedKmh = peakTqPt?.speedKmh,
            peakCrankTorqueNm = peakTqPt?.crankTorqueNm,
            peakCrankTorqueFtLb = peakTqPt?.crankTorqueFtLb,
            powerToWeightHpPerTon = powerToWeight,
            dragEstimate = dragEst,
            hasRpmData = rpmPoints.size >= 3,
            dataQualityNote = qualityNote,
        )
    }

    private fun movingAverage(values: DoubleArray, window: Int): DoubleArray {
        val w = window.coerceAtLeast(1)
        if (w == 1 || values.size < 3) return values
        val half = w / 2
        return DoubleArray(values.size) { i ->
            val start = (i - half).coerceAtLeast(0)
            val end = (i + half).coerceAtMost(values.lastIndex)
            var sum = 0.0
            for (j in start..end) sum += values[j]
            sum / (end - start + 1)
        }
    }

    private fun smoothCurvePower(
        raw: List<DynoCurvePoint>,
        window: Int,
        lossFactor: Double,
    ): List<DynoCurvePoint> {
        if (window <= 1 || raw.size < 4) return raw
        val wHp = movingAverage(raw.map { it.wheelHp }.toDoubleArray(), window)
        return raw.mapIndexed { i, p ->
            val hp = wHp[i].coerceAtLeast(0.0)
            val bhp = hp / lossFactor
            val kw = hp * WATTS_PER_HP / 1000.0
            val ckw = kw / lossFactor
            val wtqFtLb = p.rpm?.let { (hp * HP_TORQUE_CONST) / it }
            val ctqFtLb = wtqFtLb?.div(lossFactor)
            p.copy(
                wheelHp = hp,
                crankHp = bhp,
                wheelKw = kw,
                crankKw = ckw,
                wheelTorqueFtLb = wtqFtLb,
                crankTorqueFtLb = ctqFtLb,
                wheelTorqueNm = wtqFtLb?.times(FTLB_TO_NM),
                crankTorqueNm = ctqFtLb?.times(FTLB_TO_NM),
            )
        }
    }

    private fun buildRpmBucketCurve(points: List<DynoCurvePoint>): List<DynoCurvePoint> {
        val withRpm = points.mapNotNull { pt ->
            val r = pt.rpm
            if (r != null && r >= MIN_RPM_FOR_TORQUE) pt to r else null
        }
        if (withRpm.size < 3) return emptyList()
        val bucketSize = 250.0
        return withRpm
            .groupBy { (_, r) -> ((r / bucketSize).toInt() * bucketSize).toInt() }
            .toSortedMap()
            .mapNotNull { (_, bucketPairs) ->
                val bucket = bucketPairs.map { it.first }
                // Take the strongest WOT sample in each RPM bucket (ignoring gear-shift dips)
                bucket.maxByOrNull { it.wheelHp }
            }
    }

    private fun emptyResult(
        label: String,
        vehicleLabel: String,
        timestampMs: Long,
        isSimulated: Boolean,
        sourceLabel: String,
        slopePercent: Double?,
        config: DynoVehicleConfig,
        airDensity: Double,
        baroKpa: Double,
        saeCf: Double,
        dragEst: DynoDragEstimate,
        note: String,
    ) = DynoRunResult(
        label = label,
        vehicleLabel = vehicleLabel,
        timestampMs = timestampMs,
        isSimulated = isSimulated,
        sourceLabel = sourceLabel,
        slopePercent = slopePercent,
        config = config,
        airDensityKgM3 = airDensity,
        barometricKpa = baroKpa,
        saeCorrectionFactor = saeCf,
        curvePoints = emptyList(),
        rpmPoints = emptyList(),
        peakWheelHp = 0.0,
        peakWheelHpRpm = null,
        peakWheelHpSpeedKmh = null,
        peakCrankHp = 0.0,
        peakWheelKw = 0.0,
        peakWheelTorqueNm = null,
        peakWheelTorqueFtLb = null,
        peakWheelTorqueRpm = null,
        peakWheelTorqueSpeedKmh = null,
        peakCrankTorqueNm = null,
        peakCrankTorqueFtLb = null,
        powerToWeightHpPerTon = 0.0,
        dragEstimate = dragEst,
        hasRpmData = false,
        dataQualityNote = note,
    )
}
