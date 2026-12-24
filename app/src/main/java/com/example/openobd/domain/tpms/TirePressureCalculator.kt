package com.example.openobd.domain.tpms

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Physics-based Tire Load & Inflation Pressure calculator following the
 * TRA / ETRTO load-inflation power law:
 *
 *   P_req = P_ref * (L_actual / L_ref) ^ 1.25
 *
 * Factors curb weight, drivetrain axle split, fuel mass (density * tank * fill %),
 * passengers, cargo, roof load, tire load index safety limits, Gay-Lussac ambient
 * temperature compensation, and warm-tire allowance.
 */
object TirePressureCalculator {

    private const val REFERENCE_TEMP_C = 20.0
    private const val ATM_PSI = 14.696
    private const val WARM_TIRE_OFFSET_PSI = 3.5
    private const val MIN_SAFE_PSI = 24.0
    private const val POWER_LAW_EXP = 1.25 // TRA/ETRTO passenger/LT exponent (1/0.80)
    private const val REF_DRIVER_KG = 75.0
    private const val REF_FUEL_FRACTION = 0.90

    // Standard ISO / ETRTO Load Index → max load per tire (kg)
    private val LOAD_INDEX_KG = mapOf(
        82 to 475, 83 to 487, 84 to 500, 85 to 515, 86 to 530, 87 to 545, 88 to 560, 89 to 580,
        90 to 600, 91 to 615, 92 to 630, 93 to 650, 94 to 670, 95 to 690, 96 to 710, 97 to 730,
        98 to 750, 99 to 775, 100 to 800, 101 to 825, 102 to 850, 103 to 875, 104 to 900,
        105 to 925, 106 to 950, 107 to 975, 108 to 1000, 109 to 1030, 110 to 1060,
        111 to 1090, 112 to 1120, 113 to 1150, 114 to 1180, 115 to 1215, 116 to 1250,
        117 to 1285, 118 to 1320, 119 to 1360, 120 to 1400,
    )

    fun maxLoadKgForIndex(loadIndex: Int): Int {
        val clamped = loadIndex.coerceIn(82, 120)
        return LOAD_INDEX_KG[clamped] ?: 670
    }

    fun calculate(config: TireLoadConfig): TireLoadCalculationBreakdown {
        val curb = config.curbWeightKg.coerceIn(600.0, 4500.0)
        val tankL = config.fuelTankLiters.coerceIn(0.0, 180.0)
        val fillFrac = config.fuelFillPct.coerceIn(0, 100) / 100.0
        val density = config.fuelType.densityKgPerLiter

        val fuelMassKg = tankL * fillFrac * density
        val refFuelMassKg = tankL * REF_FUEL_FRACTION * density

        val passengers = config.passengerCount.coerceIn(0, 9)
        val avgPassKg = config.avgPassengerKg.coerceIn(20.0, 150.0)
        val passengerMassKg = passengers * avgPassKg
        val cargoKg = config.cargoKg.coerceIn(0.0, 1000.0)
        val roofKg = config.roofLoadKg.coerceIn(0.0, 200.0)

        // Axle distributions
        val baseFront = curb * config.drivetrain.frontAxleShare
        val baseRear = curb * config.drivetrain.rearAxleShare

        // Reference state matching door-jamb placard (curb + 90% fuel + 1 driver front-biased)
        val refFront = baseFront + refFuelMassKg * 0.25 + REF_DRIVER_KG * 0.65
        val refRear = baseRear + refFuelMassKg * 0.75 + REF_DRIVER_KG * 0.35

        // Actual passenger axle bias (single driver sits forward; multi-passenger spreads 55/45)
        val passFrontShare = when {
            passengers == 0 -> 0.50
            passengers == 1 -> 0.65
            passengers == 2 -> 0.62
            else -> 0.52
        }
        val actualFront = baseFront + fuelMassKg * 0.25 + passengerMassKg * passFrontShare + cargoKg * 0.18 + roofKg * 0.50
        val actualRear = baseRear + fuelMassKg * 0.75 + passengerMassKg * (1.0 - passFrontShare) + cargoKg * 0.82 + roofKg * 0.50

        val frontWheelKg = actualFront / 2.0
        val rearWheelKg = actualRear / 2.0
        val maxWheelKg = maxLoadKgForIndex(config.tireLoadIndex)

        val rawFrontPsi = config.placardFrontPsi * (actualFront / refFront).pow(POWER_LAW_EXP)
        val rawRearPsi = config.placardRearPsi * (actualRear / refRear).pow(POWER_LAW_EXP)

        // Temperature compensation (Gay-Lussac / Ideal Gas Law at constant tire volume)
        // Gives the cold pressure delta relative to 20°C reference
        val avgColdRef = (config.placardFrontPsi + config.placardRearPsi) / 2.0
        val tempDeltaPsi = ((avgColdRef + ATM_PSI) * ((config.ambientTempC + 273.15) / (REFERENCE_TEMP_C + 273.15))) - (avgColdRef + ATM_PSI)
        val warmOffset = if (config.tiresAreWarm) WARM_TIRE_OFFSET_PSI else 0.0

        val maxAllowed = config.maxSidewallColdPsi.coerceIn(32.0, 80.0)
        // Never allow cold base to fall below safe floor or exceed sidewall max
        val coldFrontClamped = rawFrontPsi.coerceIn(MIN_SAFE_PSI, maxAllowed)
        val coldRearClamped = rawRearPsi.coerceIn(MIN_SAFE_PSI, maxAllowed)

        // Final target adjusts slightly if user is measuring warm tires so they don't under-inflate
        val adjFront = (coldFrontClamped + warmOffset).coerceIn(MIN_SAFE_PSI, maxAllowed + if (config.tiresAreWarm) 5.0 else 0.0)
        val adjRear = (coldRearClamped + warmOffset).coerceIn(MIN_SAFE_PSI, maxAllowed + if (config.tiresAreWarm) 5.0 else 0.0)

        val recFront = roundHalfPsi(adjFront)
        val recRear = roundHalfPsi(adjRear)
        val clamped = rawFrontPsi > maxAllowed || rawRearPsi > maxAllowed

        val steps = buildList {
            add("1. Curb axle split (${config.drivetrain.label}): F ${fmtKg(baseFront)} / R ${fmtKg(baseRear)}")
            add("2. Fuel (${config.fuelFillPct}% of ${tankL.toInt()}L ${config.fuelType.name}): ${fmtKg(fuelMassKg)} (25% F / 75% R)")
            add("3. Occupants ($passengers × ${avgPassKg.toInt()} kg): ${fmtKg(passengerMassKg)} (${(passFrontShare * 100).toInt()}% F / ${((1 - passFrontShare) * 100).toInt()}% R)")
            if (cargoKg > 0.0 || roofKg > 0.0) {
                add("4. Cargo ${fmtKg(cargoKg)} (18/82 split) + Roof ${fmtKg(roofKg)} (50/50 split)")
            }
            add("5. Load per tire: F ${fmtKg(frontWheelKg)} / R ${fmtKg(rearWheelKg)} (LI ${config.tireLoadIndex} max ${maxWheelKg} kg)")
            add("6. TRA power law P = P_ref × (L/L_ref)^1.25 → F ${fmtPsi(rawFrontPsi)} / R ${fmtPsi(rawRearPsi)} cold")
            if (abs(config.ambientTempC - REFERENCE_TEMP_C) >= 2.0) {
                add("7. Ambient ${config.ambientTempC.toInt()}°C vs 20°C shifts sealed gauge by ${"%+.1f".format(Locale.US, tempDeltaPsi)} PSI (set cold to spec).")
            }
            if (config.tiresAreWarm) {
                add("8. Warm tire mode ON: +${fmtPsi(WARM_TIRE_OFFSET_PSI)} allowance added so hot tires aren't over-deflated.")
            }
            if (clamped) {
                add("⚠ Calculated pressure exceeded sidewall max (${fmtPsi(maxAllowed)}); clamped for safety.")
            }
        }

        return TireLoadCalculationBreakdown(
            recommendedFrontPsi = recFront,
            recommendedRearPsi = recRear,
            coldBaseFrontPsi = roundHalfPsi(coldFrontClamped),
            coldBaseRearPsi = roundHalfPsi(coldRearClamped),
            actualFrontAxleKg = actualFront,
            actualRearAxleKg = actualRear,
            refFrontAxleKg = refFront,
            refRearAxleKg = refRear,
            perWheelFrontKg = frontWheelKg,
            perWheelRearKg = rearWheelKg,
            maxTireLoadKg = maxWheelKg,
            fuelMassKg = fuelMassKg,
            passengerMassKg = passengerMassKg,
            cargoAndRoofMassKg = cargoKg + roofKg,
            totalVehicleMassKg = actualFront + actualRear,
            tempDeltaPsi = tempDeltaPsi,
            warmTireOffsetPsi = warmOffset,
            isFrontOverloaded = frontWheelKg > maxWheelKg,
            isRearOverloaded = rearWheelKg > maxWheelKg,
            isClampedToMax = clamped,
            calculationSteps = steps,
        )
    }

    fun evaluateWheels(
        readings: Map<TirePosition, TpmsSensorReading>,
        breakdown: TireLoadCalculationBreakdown,
    ): List<WheelRecommendation> = TirePosition.entries.map { pos ->
        val target = if (pos.isFront) breakdown.recommendedFrontPsi else breakdown.recommendedRearPsi
        val reading = readings[pos]
        if (reading == null) {
            WheelRecommendation(
                position = pos,
                targetPsi = target,
                actualPsi = null,
                deltaPsi = null,
                actionLabel = "NO SENSOR",
                severity = WheelActionSeverity.WARNING,
                tempWarning = false,
                lowBatteryWarning = false,
            )
        } else {
            val delta = reading.pressurePsi - target
            val tempWarn = reading.temperatureC >= 70.0
            val battWarn = (reading.batteryPct ?: 100) <= 20
            val (label, severity) = when {
                reading.isFastLeak -> "FAST LEAK" to WheelActionSeverity.CRITICAL
                reading.isLeaking -> "SLOW LEAK" to WheelActionSeverity.CRITICAL
                delta <= -5.0 -> "ADD +${fmtPsi(abs(delta))}" to WheelActionSeverity.CRITICAL
                delta <= -1.2 -> "ADD +${fmtPsi(abs(delta))}" to WheelActionSeverity.ADJUST
                delta >= 5.0 -> "RELEASE -${fmtPsi(abs(delta))}" to WheelActionSeverity.WARNING
                delta >= 1.5 -> "RELEASE -${fmtPsi(abs(delta))}" to WheelActionSeverity.ADJUST
                tempWarn -> "HOT (${reading.temperatureC.toInt()}°C)" to WheelActionSeverity.WARNING
                else -> "OK" to WheelActionSeverity.OK
            }
            WheelRecommendation(
                position = pos,
                targetPsi = target,
                actualPsi = reading.pressurePsi,
                deltaPsi = delta,
                actionLabel = label,
                severity = severity,
                tempWarning = tempWarn,
                lowBatteryWarning = battWarn,
            )
        }
    }

    fun psiToBar(psi: Double): Double = psi * 0.0689476
    fun psiToKpa(psi: Double): Double = psi * 6.89476

    private fun roundHalfPsi(v: Double): Double = (v * 2.0).roundToInt() / 2.0
    private fun fmtKg(v: Double): String = "${"%.0f".format(Locale.US, v)} kg"
    private fun fmtPsi(v: Double): String = "${"%.1f".format(Locale.US, v)} PSI"
}
