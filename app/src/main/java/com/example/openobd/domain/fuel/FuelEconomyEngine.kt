package com.example.openobd.domain.fuel

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class EfficiencyGrade(val label: String) {
    S("S"),
    A("A"),
    B("B"),
    C("C"),
    D("D"),
    WAIT("--"),
}

data class FuelEconomySnapshot(
    val instantLPer100km: Double? = null,
    val instantMpgUs: Double? = null,
    val fuelFlowLph: Double? = null,
    val fuelFlowGph: Double? = null,
    val tripAvgLPer100km: Double? = null,
    val tripAvgMpgUs: Double? = null,
    val tripDistanceKm: Double = 0.0,
    val tripFuelLiters: Double = 0.0,
    val tripDurationSec: Double = 0.0,
    val idleSeconds: Double = 0.0,
    val efficiencyScore: Int = 0,
    val grade: EfficiencyGrade = EfficiencyGrade.WAIT,
    val economyFactor: Float = 0f,
    val smoothnessFactor: Float = 0f,
    val rpmFactor: Float = 0f,
    val idleFactor: Float = 0f,
    val coachingTip: String = "Start driving to calculate real-time fuel economy & trip score.",
    val isEstimatedFromMap: Boolean = false,
    val isStationary: Boolean = true,
    val hasValidSample: Boolean = false,
) {
    fun formatInstant(units: UnitSystem): Pair<String, String> = when {
        !hasValidSample -> "--" to if (units == UnitSystem.METRIC) "L/100km" else "MPG"
        isStationary -> {
            if (units == UnitSystem.METRIC) {
                (fuelFlowLph?.let { String.format(Locale.US, "%.2f", it) } ?: "--") to "L/h"
            } else {
                (fuelFlowGph?.let { String.format(Locale.US, "%.2f", it) } ?: "--") to "gal/h"
            }
        }
        units == UnitSystem.METRIC -> {
            (instantLPer100km?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "L/100km"
        }
        else -> {
            (instantMpgUs?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "MPG"
        }
    }

    fun formatTripAvg(units: UnitSystem): Pair<String, String> = when {
        units == UnitSystem.METRIC -> {
            (tripAvgLPer100km?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "L/100km"
        }
        else -> {
            (tripAvgMpgUs?.let { String.format(Locale.US, "%.1f", it) } ?: "--") to "MPG"
        }
    }

    fun formatDistance(units: UnitSystem): Pair<String, String> = if (units == UnitSystem.METRIC) {
        String.format(Locale.US, "%.2f", tripDistanceKm) to "km"
    } else {
        String.format(Locale.US, "%.2f", tripDistanceKm * KM_TO_MILES) to "mi"
    }

    fun formatFuelUsed(units: UnitSystem): Pair<String, String> = if (units == UnitSystem.METRIC) {
        String.format(Locale.US, "%.2f", tripFuelLiters) to "L"
    } else {
        String.format(Locale.US, "%.2f", tripFuelLiters * LITERS_TO_US_GAL) to "gal"
    }

    fun formatIdlePercent(): String {
        if (tripDurationSec < 1.0) return "0%"
        val pct = ((idleSeconds / tripDurationSec) * 100.0).coerceIn(0.0, 100.0).roundToInt()
        return "$pct%"
    }

    companion object {
        const val MPG_L100_FACTOR = 235.214583
        const val KM_TO_MILES = 0.621371
        const val LITERS_TO_US_GAL = 0.264172
    }
}

/**
 * Deterministic real-time fuel economy (MPG / L/100km) & trip efficiency scoring engine.
 *
 * Uses SAE J1979 stoichiometric gasoline calculation from live MAF (0110), falling back to
 * speed-density estimation from MAP (010B), IAT (010F), and RPM (010C) when MAF is absent.
 */
class FuelEconomyEngine(
    @Volatile private var stoichAfr: Double = 14.7,
    @Volatile private var fuelDensityGramsPerLiter: Double = 745.0,
    @Volatile private var fallbackDisplacementLiters: Double = 1.8,
) {
    @Volatile private var isDieselMode: Boolean = false
    @Volatile private var isElectricMode: Boolean = false
    @Volatile private var isHybridMode: Boolean = false

    /** Dynamically adapts AFR, fuel density, displacement, and RPM scoring to the detected vehicle fuel type. */
    fun configureForFuel(
        stoichAfr: Double,
        fuelDensityGramsPerLiter: Double,
        displacementLiters: Double = fallbackDisplacementLiters,
        isDiesel: Boolean = false,
        isElectric: Boolean = false,
        isHybrid: Boolean = false,
    ) {
        this.stoichAfr = stoichAfr.coerceAtLeast(0.0)
        this.fuelDensityGramsPerLiter = fuelDensityGramsPerLiter.coerceAtLeast(0.0)
        if (displacementLiters in 0.5..8.5) {
            this.fallbackDisplacementLiters = displacementLiters
        }
        this.isDieselMode = isDiesel
        this.isElectricMode = isElectric
        this.isHybridMode = isHybrid
    }
    private var lastTimestampMs: Long? = null
    private var lastThrottle: Double? = null
    private var tripDistanceKm: Double = 0.0
    private var tripFuelLiters: Double = 0.0
    private var tripDurationSec: Double = 0.0
    private var idleSeconds: Double = 0.0
    private var sampleCount: Int = 0
    private var smoothnessSum: Double = 0.0
    private var rpmScoreSum: Double = 0.0
    private var latestSnapshot: FuelEconomySnapshot = FuelEconomySnapshot()

    fun reset() {
        lastTimestampMs = null
        lastThrottle = null
        tripDistanceKm = 0.0
        tripFuelLiters = 0.0
        tripDurationSec = 0.0
        idleSeconds = 0.0
        sampleCount = 0
        smoothnessSum = 0.0
        rpmScoreSum = 0.0
        latestSnapshot = FuelEconomySnapshot()
    }

    fun current(): FuelEconomySnapshot = latestSnapshot

    fun ingest(snapshot: VehicleHealthSnapshot): FuelEconomySnapshot {
        val rawMaf = snapshot.mafGramsPerSec?.takeIf { it.isFinite() && it >= 0.0 }
        val rpm = (snapshot.rpm?.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)
        val speedKmh = (snapshot.speedKmh?.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)

        var estimatedFromMap = false
        val effectiveMafGps: Double? = when {
            isHybridMode && rpm < 150.0 -> 0.0
            rawMaf != null -> rawMaf
            snapshot.mapKpa?.isFinite() == true && snapshot.intakeAirTempC?.isFinite() == true && rpm > 0.0 -> {
                estimatedFromMap = true
                estimateMafFromSpeedDensity(
                    mapKpa = snapshot.mapKpa,
                    iatC = snapshot.intakeAirTempC,
                    rpm = rpm,
                )
            }
            else -> null
        }

        if (isElectricMode) {
            latestSnapshot = FuelEconomySnapshot(
                isStationary = speedKmh < STATIONARY_SPEED_KMH,
                coachingTip = "Electric drive detected — ICE fuel-flow math disabled (monitor kWh/100km via BMS).",
                hasValidSample = false,
            )
            return latestSnapshot
        }

        if (effectiveMafGps == null || stoichAfr <= 0.1 || fuelDensityGramsPerLiter <= 1.0) {
            return latestSnapshot
        }

        // Adjust AFR for diesel excess-air lean burn (λ ~2.8 idle -> ~1.25 full load)
        val effectiveAfr = if (isDieselMode) {
            val loadFrac = ((snapshot.engineLoadPercent ?: 25.0) / 100.0).coerceIn(0.0, 1.0)
            val dieselLambda = (2.8 - 1.55 * loadFrac).coerceIn(1.22, 3.5)
            stoichAfr * dieselLambda
        } else {
            stoichAfr
        }
        val fuelFlowLph = if (isHybridMode && rpm < 150.0) {
            0.0
        } else {
            ((effectiveMafGps / effectiveAfr) * (3600.0 / fuelDensityGramsPerLiter))
                .takeIf { it.isFinite() }?.coerceIn(0.0, 120.0) ?: 0.0
        }
        val fuelFlowGph = fuelFlowLph * FuelEconomySnapshot.LITERS_TO_US_GAL

        val isStationary = speedKmh < STATIONARY_SPEED_KMH
        val instantL100 = if (!isStationary) {
            ((fuelFlowLph / speedKmh) * 100.0).coerceIn(0.0, 99.9)
        } else null
        val instantMpg = instantL100?.let {
            if (it > 0.05) (FuelEconomySnapshot.MPG_L100_FACTOR / it).coerceIn(0.0, 150.0) else 150.0
        }

        // Integrate Δt safely (cap at 5s so reconnect pauses do not distort trip totals)
        val prevTs = lastTimestampMs
        val dtSec = if (prevTs != null && snapshot.timestampMs > prevTs) {
            ((snapshot.timestampMs - prevTs) / 1000.0).coerceIn(0.0, 5.0)
        } else {
            0.0
        }
        lastTimestampMs = snapshot.timestampMs

        if (dtSec > 0.0) {
            tripDurationSec += dtSec
            tripDistanceKm += (speedKmh / 3600.0) * dtSec
            tripFuelLiters += (fuelFlowLph / 3600.0) * dtSec
            if (isStationary && rpm > 300.0) {
                idleSeconds += dtSec
            }
        }

        // Throttle smoothness sample (0..1)
        val throttle = snapshot.throttlePercent
        val throttleRateScore = if (throttle != null) {
            val prevThrottle = lastThrottle
            lastThrottle = throttle
            val deltaPenalty = if (prevThrottle != null && dtSec > 0.05) {
                val ratePerSec = abs(throttle - prevThrottle) / dtSec
                ((ratePerSec - 12.0) / 40.0).coerceIn(0.0, 0.7)
            } else {
                0.0
            }
            val loadPenalty = if (throttle > 60.0) ((throttle - 60.0) / 40.0) * 0.45 else 0.0
            (1.0 - deltaPenalty - loadPenalty).coerceIn(0.0, 1.0)
        } else {
            0.8
        }

        // RPM discipline sample adapted for diesel vs petrol redlines
        val rpmBestMax = if (isDieselMode) 2200.0 else 2800.0
        val rpmMidMax = if (isDieselMode) 3100.0 else 4000.0
        val rpmHighMax = if (isDieselMode) 4300.0 else 6000.0
        val rpmSampleScore = when {
            rpm <= 300.0 -> 1.0
            rpm in 301.0..rpmBestMax -> 1.0
            rpm in rpmBestMax..rpmMidMax -> 1.0 - ((rpm - rpmBestMax) / (rpmMidMax - rpmBestMax)) * 0.35
            rpm in rpmMidMax..rpmHighMax -> 0.65 - ((rpm - rpmMidMax) / (rpmHighMax - rpmMidMax)) * 0.45
            else -> 0.15
        }.coerceIn(0.0, 1.0)

        sampleCount++
        smoothnessSum += throttleRateScore
        rpmScoreSum += rpmSampleScore

        val tripAvgL100 = if (tripDistanceKm >= MIN_TRIP_DISTANCE_KM) {
            ((tripFuelLiters / tripDistanceKm) * 100.0).coerceIn(0.0, 99.9)
        } else null
        val tripAvgMpg = tripAvgL100?.let {
            if (it > 0.05) (FuelEconomySnapshot.MPG_L100_FACTOR / it).coerceIn(0.0, 150.0) else 150.0
        }

        val referenceL100 = tripAvgL100 ?: instantL100
        val economyFactor = when {
            referenceL100 == null -> if (fuelFlowLph <= 1.2) 0.75f else if (fuelFlowLph <= 2.5) 0.5f else 0.25f
            referenceL100 <= 5.5 -> 1.0f
            referenceL100 >= 16.0 -> 0.12f
            else -> (1.0 - ((referenceL100 - 5.5) / 10.5) * 0.88).toFloat().coerceIn(0.12f, 1.0f)
        }
        val smoothnessFactor = (smoothnessSum / sampleCount).toFloat().coerceIn(0f, 1f)
        val rpmFactor = (rpmScoreSum / sampleCount).toFloat().coerceIn(0f, 1f)
        val idleRatio = if (tripDurationSec >= 5.0) (idleSeconds / tripDurationSec).coerceIn(0.0, 1.0) else 0.0
        val idleFactor = when {
            idleRatio <= 0.10 -> 1.0f
            idleRatio >= 0.75 -> 0.15f
            else -> (1.0 - ((idleRatio - 0.10) / 0.65) * 0.85).toFloat().coerceIn(0.15f, 1.0f)
        }

        val score = (
            economyFactor * 40f +
                smoothnessFactor * 25f +
                rpmFactor * 20f +
                idleFactor * 15f
            ).roundToInt().coerceIn(0, 100)

        val grade = when {
            sampleCount == 0 -> EfficiencyGrade.WAIT
            score >= 90 -> EfficiencyGrade.S
            score >= 78 -> EfficiencyGrade.A
            score >= 65 -> EfficiencyGrade.B
            score >= 50 -> EfficiencyGrade.C
            else -> EfficiencyGrade.D
        }

        val tip = resolveCoachingTip(
            isStationary = isStationary,
            idleRatio = idleRatio,
            smoothnessFactor = smoothnessFactor,
            rpmFactor = rpmFactor,
            economyFactor = economyFactor,
            score = score,
        )

        latestSnapshot = FuelEconomySnapshot(
            instantLPer100km = instantL100,
            instantMpgUs = instantMpg,
            fuelFlowLph = fuelFlowLph,
            fuelFlowGph = fuelFlowGph,
            tripAvgLPer100km = tripAvgL100,
            tripAvgMpgUs = tripAvgMpg,
            tripDistanceKm = tripDistanceKm,
            tripFuelLiters = tripFuelLiters,
            tripDurationSec = tripDurationSec,
            idleSeconds = idleSeconds,
            efficiencyScore = score,
            grade = grade,
            economyFactor = economyFactor,
            smoothnessFactor = smoothnessFactor,
            rpmFactor = rpmFactor,
            idleFactor = idleFactor,
            coachingTip = tip,
            isEstimatedFromMap = estimatedFromMap,
            isStationary = isStationary,
            hasValidSample = true,
        )
        return latestSnapshot
    }

    private fun estimateMafFromSpeedDensity(
        mapKpa: Double,
        iatC: Double,
        rpm: Double,
    ): Double {
        val tempKelvin = (iatC + 273.15).coerceAtLeast(200.0)
        // Ideal gas air density (kg/m^3)
        val airDensity = (mapKpa.coerceAtLeast(10.0) * 1000.0) / (287.05 * tempKelvin)
        val volumetricEfficiency = 0.85
        // 4-stroke engine inhales displacement / 2 per revolution
        return (airDensity * (rpm / 120.0) * fallbackDisplacementLiters * volumetricEfficiency)
            .coerceIn(0.5, 250.0)
    }

    private fun resolveCoachingTip(
        isStationary: Boolean,
        idleRatio: Double,
        smoothnessFactor: Float,
        rpmFactor: Float,
        economyFactor: Float,
        score: Int,
    ): String = when {
        idleRatio > 0.35 && isStationary -> "High idle ratio — shutting off at long stops saves fuel."
        rpmFactor < 0.6f -> "High RPM usage detected — upshift earlier to boost MPG."
        smoothnessFactor < 0.65f -> "Sharp throttle inputs — smooth acceleration improves efficiency."
        economyFactor < 0.45f -> "Elevated burn rate — ease off throttle or check fuel trims."
        isStationary -> "Measuring idle burn rate — roll out to track live MPG / L/100km."
        score >= 85 -> "Optimal cruise efficiency — steady throttle & RPM."
        else -> "Moderate efficiency — maintain steady speed where safe."
    }

    companion object {
        const val STATIONARY_SPEED_KMH = 3.0
        const val MIN_TRIP_DISTANCE_KM = 0.01
    }
}
