package com.example.openobd.domain.dyno

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.pow

enum class PowerFuelProfile(
    val label: String,
    val shortLabel: String,
    val cruiseAfr: Double,
    val wotAfr: Double,
    val bsfcLbPerHpHr: Double,
) {
    GASOLINE("Gasoline (NA)", "Petrol", 14.7, 12.8, 0.48),
    TURBO_PETROL("Turbo Petrol", "Turbo", 14.7, 11.8, 0.54),
    DIESEL("Diesel (CRDi)", "Diesel", 28.0, 18.5, 0.36),
    E85("E85 Flex", "E85", 9.8, 8.2, 0.68),
}

enum class PowerEstimationMode(val label: String) {
    MAF_RPM("MAF + RPM"),
    BLENDED("Weight Blend"),
}

enum class LivePowerAxisMode(val label: String) {
    TIME("Time"),
    RPM("vs RPM"),
}

data class LivePowerSample(
    val timestampMs: Long,
    val rpm: Double,
    val mafGramsPerSec: Double,
    val speedKmh: Double?,
    val throttlePercent: Double?,
    val engineLoadPercent: Double?,
    val vehicleWeightKg: Double,
    val crankHp: Double,
    val wheelHp: Double,
    val wheelKw: Double,
    val crankTorqueNm: Double,
    val wheelTorqueNm: Double,
    val crankTorqueFtLb: Double,
    val wheelTorqueFtLb: Double,
    val accelCrossCheckWhp: Double?,
    val powerToWeightWhpPerTon: Double,
    val powerToWeightLbPerWhp: Double?,
    val drivetrainLossPct: Double,
    val saeFactor: Double,
    val effectiveAfr: Double,
    val isBlendedWithAccel: Boolean,
)

data class LivePowerPeakSummary(
    val peakWheelHp: Double = 0.0,
    val peakWheelHpRpm: Double? = null,
    val peakCrankHp: Double = 0.0,
    val peakWheelTorqueNm: Double = 0.0,
    val peakWheelTorqueFtLb: Double = 0.0,
    val peakWheelTorqueRpm: Double? = null,
    val peakMafGramsPerSec: Double = 0.0,
    val peakWhpPerTon: Double = 0.0,
)

/**
 * Pure-Kotlin real-time horsepower & torque estimator combining:
 * 1. Live Mass Air Flow (OBD-II PID 0110) with AFR/BSFC thermodynamic conversion
 * 2. Live Engine RPM (PID 010C) via exact T = (HP * 5252) / RPM physics
 * 3. Configured Vehicle Weight (curb + occupants/cargo) for live power-to-weight ratios
 *    and longitudinal road-load acceleration power cross-checking (PID 010D delta).
 */
object LivePowerEstimator {

    private const val GRAMS_PER_LB = 453.59237
    private const val SECONDS_PER_HOUR = 3600.0
    private const val HP_TORQUE_CONST = 5252.0
    private const val FTLB_TO_NM = 1.355818
    private const val HP_TO_KW = 0.745699872
    private const val WATTS_PER_HP = 745.699872
    private const val GRAVITY_MS2 = 9.80665
    private const val KMH_TO_MS = 1.0 / 3.6
    private const val KG_TO_LB = 2.20462262
    private const val ROTATIONAL_INERTIA_FACTOR = 1.06
    private const val MIN_RPM_FOR_TORQUE = 400.0

    fun estimateEffectiveAfr(
        profile: PowerFuelProfile,
        throttlePercent: Double?,
        engineLoadPercent: Double?,
    ): Double {
        val loadFrac = when {
            throttlePercent != null && engineLoadPercent != null ->
                maxOf(throttlePercent, engineLoadPercent) / 100.0
            engineLoadPercent != null -> engineLoadPercent / 100.0
            throttlePercent != null -> throttlePercent / 100.0
            else -> 0.45
        }.coerceIn(0.0, 1.0)
        // Smooth enrichment ramp from cruise (>25% load) toward WOT (>=85% load)
        val enrich = ((loadFrac - 0.25) / 0.60).coerceIn(0.0, 1.0)
        return profile.cruiseAfr + (profile.wotAfr - profile.cruiseAfr) * enrich
    }

    /**
     * Converts live Mass Air Flow (g/s) to estimated crank horsepower using AFR and BSFC,
     * scaled by the configured SAE J1349 atmospheric correction factor.
     */
    fun estimateCrankHpFromMaf(
        mafGramsPerSec: Double,
        profile: PowerFuelProfile,
        effectiveAfr: Double,
        saeFactor: Double,
    ): Double {
        if (mafGramsPerSec <= 0.0 || effectiveAfr <= 0.0 || profile.bsfcLbPerHpHr <= 0.0) return 0.0
        val fuelGramsPerSec = mafGramsPerSec / effectiveAfr
        val fuelLbPerHr = (fuelGramsPerSec * SECONDS_PER_HOUR) / GRAMS_PER_LB
        val rawHp = fuelLbPerHr / profile.bsfcLbPerHpHr
        return (rawHp * saeFactor).coerceIn(0.0, 2000.0)
    }

    /**
     * Estimates wheel HP from longitudinal speed delta, vehicle weight, aerodynamic drag,
     * and rolling resistance. Returns null when the vehicle is stationary, coasting, or
     * timing deltas are outside reliable OBD polling bounds.
     */
    fun estimateAccelCrossCheckWhp(
        prevSpeedKmh: Double?,
        prevTimestampMs: Long?,
        currSpeedKmh: Double?,
        currTimestampMs: Long,
        config: DynoVehicleConfig,
    ): Double? {
        if (prevSpeedKmh == null || prevTimestampMs == null || currSpeedKmh == null) return null
        val dtSec = (currTimestampMs - prevTimestampMs) / 1000.0
        if (dtSec !in 0.15..3.5) return null
        val v0 = prevSpeedKmh * KMH_TO_MS
        val v1 = currSpeedKmh * KMH_TO_MS
        val vMid = (v0 + v1) * 0.5
        if (vMid < 2.0) return null // Below ~7 km/h speed PID quantization dominates

        val accelMs2 = (v1 - v0) / dtSec
        if (accelMs2 < 0.18) return null // Ignore steady cruise or deceleration noise

        val norm = config.normalized()
        val m = norm.totalWeightKg
        val mEff = m * if (norm.includeRotationalInertia) ROTATIONAL_INERTIA_FACTOR else 1.0
        val baro = VirtualDynoEngine.estimateBarometricKpa(norm.elevationM)
        val rho = VirtualDynoEngine.computeAirDensity(norm.ambientTempC, baro)
        val sae = VirtualDynoEngine.computeSaeCorrectionFactor(norm.ambientTempC, baro, norm.useSaeCorrection)

        val fInertia = mEff * accelMs2
        val fAero = 0.5 * rho * norm.dragCoefficientCd * norm.frontalAreaM2 * vMid * vMid
        val fRoll = norm.rollingResistanceCrr * m * GRAVITY_MS2
        val pWatts = (fInertia + fAero + fRoll) * vMid
        val whp = (pWatts / WATTS_PER_HP) * sae
        return whp.takeIf { it in 2.0..1800.0 }
    }

    fun computeSample(
        snapshot: VehicleHealthSnapshot,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile = PowerFuelProfile.GASOLINE,
        mode: PowerEstimationMode = PowerEstimationMode.MAF_RPM,
        prevSpeedKmh: Double? = null,
        prevTimestampMs: Long? = null,
    ): LivePowerSample? {
        val rpm = snapshot.rpm?.takeIf { it >= 0.0 } ?: return null
        val maf = snapshot.mafGramsPerSec?.takeIf { it >= 0.0 } ?: return null

        val norm = config.normalized()
        val weightKg = norm.totalWeightKg
        val lossPct = norm.effectiveLossPct
        val driveEfficiency = (1.0 - lossPct / 100.0).coerceIn(0.55, 1.0)

        val baro = VirtualDynoEngine.estimateBarometricKpa(norm.elevationM)
        val sae = VirtualDynoEngine.computeSaeCorrectionFactor(
            tempC = snapshot.intakeAirTempC ?: norm.ambientTempC,
            barometricKpa = baro,
            enabled = norm.useSaeCorrection,
        )

        val afr = estimateEffectiveAfr(fuelProfile, snapshot.throttlePercent, snapshot.engineLoadPercent)
        val mafCrankHp = estimateCrankHpFromMaf(maf, fuelProfile, afr, sae)
        val mafWheelHp = mafCrankHp * driveEfficiency

        val accelWhp = estimateAccelCrossCheckWhp(
            prevSpeedKmh = prevSpeedKmh,
            prevTimestampMs = prevTimestampMs,
            currSpeedKmh = snapshot.speedKmh,
            currTimestampMs = snapshot.timestampMs,
            config = norm,
        )

        val useBlend = mode == PowerEstimationMode.BLENDED && accelWhp != null
        val wheelHp = if (useBlend) {
            (mafWheelHp * 0.65) + (accelWhp!! * 0.35)
        } else {
            mafWheelHp
        }.coerceIn(0.0, 2000.0)

        val crankHp = (wheelHp / driveEfficiency).coerceIn(0.0, 2500.0)
        val wheelKw = wheelHp * HP_TO_KW

        val safeRpm = rpm.takeIf { it >= MIN_RPM_FOR_TORQUE }
        val wheelTorqueFtLb = if (safeRpm != null) (wheelHp * HP_TORQUE_CONST) / safeRpm else 0.0
        val crankTorqueFtLb = if (safeRpm != null) (crankHp * HP_TORQUE_CONST) / safeRpm else 0.0
        val wheelTorqueNm = wheelTorqueFtLb * FTLB_TO_NM
        val crankTorqueNm = crankTorqueFtLb * FTLB_TO_NM

        val whpPerTon = wheelHp / (weightKg / 1000.0)
        val lbPerWhp = if (wheelHp >= 1.0) (weightKg * KG_TO_LB) / wheelHp else null

        return LivePowerSample(
            timestampMs = snapshot.timestampMs,
            rpm = rpm,
            mafGramsPerSec = maf,
            speedKmh = snapshot.speedKmh,
            throttlePercent = snapshot.throttlePercent,
            engineLoadPercent = snapshot.engineLoadPercent,
            vehicleWeightKg = weightKg,
            crankHp = crankHp,
            wheelHp = wheelHp,
            wheelKw = wheelKw,
            crankTorqueNm = crankTorqueNm,
            wheelTorqueNm = wheelTorqueNm,
            crankTorqueFtLb = crankTorqueFtLb,
            wheelTorqueFtLb = wheelTorqueFtLb,
            accelCrossCheckWhp = accelWhp,
            powerToWeightWhpPerTon = whpPerTon,
            powerToWeightLbPerWhp = lbPerWhp,
            drivetrainLossPct = lossPct,
            saeFactor = sae,
            effectiveAfr = afr,
            isBlendedWithAccel = useBlend,
        )
    }

    /**
     * Re-evaluates existing buffered samples immediately when the user changes vehicle weight,
     * drivetrain loss, fuel profile, or estimation mode.
     */
    fun recalculateSample(
        sample: LivePowerSample,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        mode: PowerEstimationMode,
    ): LivePowerSample {
        val norm = config.normalized()
        val weightKg = norm.totalWeightKg
        val lossPct = norm.effectiveLossPct
        val driveEfficiency = (1.0 - lossPct / 100.0).coerceIn(0.55, 1.0)
        val afr = estimateEffectiveAfr(fuelProfile, sample.throttlePercent, sample.engineLoadPercent)
        val mafCrankHp = estimateCrankHpFromMaf(sample.mafGramsPerSec, fuelProfile, afr, sample.saeFactor)
        val mafWheelHp = mafCrankHp * driveEfficiency

        // Rescale previous road-load accel cross-check proportionally to updated mass when present.
        val scaledAccel = sample.accelCrossCheckWhp?.let { prev ->
            if (sample.vehicleWeightKg > 0.0) prev * (weightKg / sample.vehicleWeightKg) else prev
        }
        val useBlend = mode == PowerEstimationMode.BLENDED && scaledAccel != null
        val wheelHp = (if (useBlend) mafWheelHp * 0.65 + scaledAccel!! * 0.35 else mafWheelHp)
            .coerceIn(0.0, 2000.0)
        val crankHp = (wheelHp / driveEfficiency).coerceIn(0.0, 2500.0)
        val safeRpm = sample.rpm.takeIf { it >= MIN_RPM_FOR_TORQUE }
        val wheelTorqueFtLb = if (safeRpm != null) (wheelHp * HP_TORQUE_CONST) / safeRpm else 0.0
        val crankTorqueFtLb = if (safeRpm != null) (crankHp * HP_TORQUE_CONST) / safeRpm else 0.0
        val whpPerTon = wheelHp / (weightKg / 1000.0)
        val lbPerWhp = if (wheelHp >= 1.0) (weightKg * KG_TO_LB) / wheelHp else null

        return sample.copy(
            vehicleWeightKg = weightKg,
            crankHp = crankHp,
            wheelHp = wheelHp,
            wheelKw = wheelHp * HP_TO_KW,
            crankTorqueNm = crankTorqueFtLb * FTLB_TO_NM,
            wheelTorqueNm = wheelTorqueFtLb * FTLB_TO_NM,
            crankTorqueFtLb = crankTorqueFtLb,
            wheelTorqueFtLb = wheelTorqueFtLb,
            accelCrossCheckWhp = scaledAccel,
            powerToWeightWhpPerTon = whpPerTon,
            powerToWeightLbPerWhp = lbPerWhp,
            drivetrainLossPct = lossPct,
            effectiveAfr = afr,
            isBlendedWithAccel = useBlend,
        )
    }

    fun computePeaks(samples: List<LivePowerSample>): LivePowerPeakSummary {
        if (samples.isEmpty()) return LivePowerPeakSummary()
        val maxHp = samples.maxBy { it.wheelHp }
        val maxTq = samples.maxBy { it.wheelTorqueNm }
        val maxMaf = samples.maxOf { it.mafGramsPerSec }
        val maxPw = samples.maxOf { it.powerToWeightWhpPerTon }
        return LivePowerPeakSummary(
            peakWheelHp = maxHp.wheelHp,
            peakWheelHpRpm = maxHp.rpm.takeIf { it >= MIN_RPM_FOR_TORQUE },
            peakCrankHp = maxHp.crankHp,
            peakWheelTorqueNm = maxTq.wheelTorqueNm,
            peakWheelTorqueFtLb = maxTq.wheelTorqueFtLb,
            peakWheelTorqueRpm = maxTq.rpm.takeIf { it >= MIN_RPM_FOR_TORQUE },
            peakMafGramsPerSec = maxMaf,
            peakWhpPerTon = maxPw,
        )
    }

    fun nearestIndexForTimestamp(samples: List<LivePowerSample>, targetTs: Long): Int? {
        if (samples.isEmpty()) return null
        var best = 0
        var bestDiff = abs(samples[0].timestampMs - targetTs)
        for (i in 1 until samples.size) {
            val diff = abs(samples[i].timestampMs - targetTs)
            if (diff < bestDiff) {
                bestDiff = diff
                best = i
            }
        }
        return best
    }

    fun nearestIndexForRpm(samples: List<LivePowerSample>, targetRpm: Double): Int? {
        if (samples.isEmpty()) return null
        var best = 0
        var bestDiff = abs(samples[0].rpm - targetRpm)
        for (i in 1 until samples.size) {
            val diff = abs(samples[i].rpm - targetRpm)
            if (diff < bestDiff) {
                bestDiff = diff
                best = i
            }
        }
        return best
    }

    /**
     * Builds an RPM-sorted curve by averaging samples inside 150 RPM buckets so revving up and
     * down produces a clean, readable real-time dyno plot.
     */
    fun buildRpmCurve(samples: List<LivePowerSample>, bucketRpm: Int = 150): List<LivePowerSample> {
        if (samples.isEmpty()) return emptyList()
        return samples
            .filter { it.rpm >= MIN_RPM_FOR_TORQUE }
            .groupBy { ((it.rpm / bucketRpm).toInt()) * bucketRpm }
            .toSortedMap()
            .values
            .map { bucket ->
                val count = bucket.size.toDouble()
                val last = bucket.last()
                last.copy(
                    rpm = bucket.sumOf { it.rpm } / count,
                    mafGramsPerSec = bucket.sumOf { it.mafGramsPerSec } / count,
                    crankHp = bucket.sumOf { it.crankHp } / count,
                    wheelHp = bucket.sumOf { it.wheelHp } / count,
                    wheelKw = bucket.sumOf { it.wheelKw } / count,
                    crankTorqueNm = bucket.sumOf { it.crankTorqueNm } / count,
                    wheelTorqueNm = bucket.sumOf { it.wheelTorqueNm } / count,
                    crankTorqueFtLb = bucket.sumOf { it.crankTorqueFtLb } / count,
                    wheelTorqueFtLb = bucket.sumOf { it.wheelTorqueFtLb } / count,
                    powerToWeightWhpPerTon = bucket.sumOf { it.powerToWeightWhpPerTon } / count,
                )
            }
    }
}

class LivePowerBuffer(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxSamples: Int = MAX_SAMPLES,
) {
    private val buffer = ArrayDeque<LivePowerSample>()
    private var lastSpeedKmh: Double? = null
    private var lastTimestampMs: Long? = null

    fun reset() {
        buffer.clear()
        lastSpeedKmh = null
        lastTimestampMs = null
    }

    fun ingest(
        snapshot: VehicleHealthSnapshot,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        mode: PowerEstimationMode,
    ): List<LivePowerSample> {
        val sample = LivePowerEstimator.computeSample(
            snapshot = snapshot,
            config = config,
            fuelProfile = fuelProfile,
            mode = mode,
            prevSpeedKmh = lastSpeedKmh,
            prevTimestampMs = lastTimestampMs,
        )
        lastSpeedKmh = snapshot.speedKmh
        lastTimestampMs = snapshot.timestampMs

        if (sample != null) {
            buffer.addLast(sample)
            val cutoff = snapshot.timestampMs - windowMs
            while (buffer.isNotEmpty() && buffer.first().timestampMs < cutoff) {
                buffer.removeFirst()
            }
            while (buffer.size > maxSamples) {
                buffer.removeFirst()
            }
        }
        return buffer.toList()
    }

    fun recalculateAll(
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        mode: PowerEstimationMode,
    ): List<LivePowerSample> {
        if (buffer.isEmpty()) return emptyList()
        val updated = buffer.map {
            LivePowerEstimator.recalculateSample(it, config, fuelProfile, mode)
        }
        buffer.clear()
        updated.forEach { buffer.addLast(it) }
        return buffer.toList()
    }

    fun snapshot(): List<LivePowerSample> = buffer.toList()

    companion object {
        const val DEFAULT_WINDOW_MS = 60_000L
        const val MAX_SAMPLES = 360
    }
}
