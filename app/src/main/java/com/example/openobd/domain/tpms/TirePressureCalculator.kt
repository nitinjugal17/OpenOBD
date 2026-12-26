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

    /**
     * Formats calculation steps in the user's selected worldwide units.
     */
    fun formatCalculationSteps(
        config: TireLoadConfig,
        breakdown: TireLoadCalculationBreakdown,
        monitoringConfig: TpmsMonitoringConfig,
    ): List<String> {
        val pUnit = monitoringConfig.pressureUnit
        val tUnit = monitoringConfig.tempUnit
        val mUnit = monitoringConfig.massUnit
        val vUnit = monitoringConfig.volumeUnit

        val baseFront = config.curbWeightKg.coerceIn(600.0, 4500.0) * config.drivetrain.frontAxleShare
        val baseRear = config.curbWeightKg.coerceIn(600.0, 4500.0) * config.drivetrain.rearAxleShare
        val passengers = config.passengerCount.coerceIn(0, 9)
        val passFrontShare = when {
            passengers == 0 -> 0.50
            passengers == 1 -> 0.65
            passengers == 2 -> 0.62
            else -> 0.52
        }
        val tankL = config.fuelTankLiters.coerceIn(0.0, 180.0)
        val cargoKg = config.cargoKg.coerceIn(0.0, 1000.0)
        val roofKg = config.roofLoadKg.coerceIn(0.0, 200.0)
        val spec = TpmsUnitConverter.parseTireSizeSpec(config.tireSizeCode)

        return buildList {
            add("1. Curb axle split (${config.drivetrain.label}): F ${TpmsUnitConverter.formatMass(baseFront, mUnit)} / R ${TpmsUnitConverter.formatMass(baseRear, mUnit)}")
            add("2. Fuel (${config.fuelFillPct}% of ${TpmsUnitConverter.formatVolume(tankL, vUnit)} ${config.fuelType.name}): ${TpmsUnitConverter.formatMass(breakdown.fuelMassKg, mUnit)} (25% F / 75% R)")
            add("3. Occupants ($passengers × ${TpmsUnitConverter.formatMass(config.avgPassengerKg, mUnit)}): ${TpmsUnitConverter.formatMass(breakdown.passengerMassKg, mUnit)} (${(passFrontShare * 100).toInt()}% F / ${((1 - passFrontShare) * 100).toInt()}% R)")
            if (cargoKg > 0.0 || roofKg > 0.0) {
                add("4. Cargo ${TpmsUnitConverter.formatMass(cargoKg, mUnit)} (18/82) + Roof ${TpmsUnitConverter.formatMass(roofKg, mUnit)} (50/50)")
            }
            add("5. Load per tire: F ${TpmsUnitConverter.formatMass(breakdown.perWheelFrontKg, mUnit)} / R ${TpmsUnitConverter.formatMass(breakdown.perWheelRearKg, mUnit)} (LI ${config.tireLoadIndex} max ${TpmsUnitConverter.formatMass(breakdown.maxTireLoadKg.toDouble(), mUnit)})")
            add("6. TRA power law P = P_ref × (L/L_ref)^1.25 → F ${TpmsUnitConverter.formatPressure(breakdown.coldBaseFrontPsi, pUnit)} / R ${TpmsUnitConverter.formatPressure(breakdown.coldBaseRearPsi, pUnit)} cold")
            if (abs(config.ambientTempC - REFERENCE_TEMP_C) >= 2.0) {
                val ambStr = TpmsUnitConverter.formatTemp(config.ambientTempC, tUnit)
                val refStr = TpmsUnitConverter.formatTemp(REFERENCE_TEMP_C, tUnit)
                val gasNote = if (config.nitrogenFilled) " (N₂ reduces moisture drift)" else ""
                add("7. Ambient $ambStr vs $refStr shifts sealed gauge by ${TpmsUnitConverter.formatPressureSignedDelta(breakdown.tempDeltaPsi, pUnit)}$gasNote.")
            }
            if (config.tiresAreWarm) {
                add("8. Warm tire mode ON: +${TpmsUnitConverter.formatPressure(WARM_TIRE_OFFSET_PSI, pUnit)} allowance added.")
            }
            if (spec != null) {
                add("9. Tire ${spec.normalizedCode} ${config.speedRating.code}: OD ${"%.0f".format(Locale.US, spec.overallDiameterMm)} mm · ${"%.0f".format(Locale.US, spec.revsPerKm)} rev/km")
            }
            if (breakdown.isClampedToMax) {
                add("⚠ Calculated pressure exceeded sidewall max (${TpmsUnitConverter.formatPressure(config.maxSidewallColdPsi, pUnit)}); clamped for safety.")
            }
        }
    }

    fun evaluateWheels(
        readings: Map<TirePosition, TpmsSensorReading>,
        breakdown: TireLoadCalculationBreakdown,
        monitoringConfig: TpmsMonitoringConfig = TpmsMonitoringConfig(),
        nowMs: Long = System.currentTimeMillis(),
        savedSensors: List<SavedTpmsSensor> = emptyList(),
    ): List<WheelRecommendation> {
        val positions = if (monitoringConfig.spareEnabled) TirePosition.entries else TirePosition.ROAD_WHEELS
        val staleMs = monitoringConfig.staleTimeoutSec.coerceIn(15, 3600) * 1000L
        val pUnit = monitoringConfig.pressureUnit
        val tUnit = monitoringConfig.tempUnit
        val maxTempC = monitoringConfig.maxTireTempC.coerceIn(45.0, 110.0)
        val lowWarn = monitoringConfig.lowPressureWarnDeltaPsi.coerceIn(1.5, 20.0)
        val highWarn = monitoringConfig.highPressureWarnDeltaPsi.coerceIn(1.5, 20.0)
        val wheelMappingsByPos = savedSensors.filter { !it.isReceiverGatt }.groupBy { it.position }

        return positions.map { pos ->
            val target = when {
                pos.isSpare -> monitoringConfig.spareTargetPsi.coerceIn(20.0, 80.0)
                pos.isFront -> breakdown.recommendedFrontPsi
                else -> breakdown.recommendedRearPsi
            }
            val mappedForPos = wheelMappingsByPos[pos].orEmpty()
            val hasEnabledMapping = mappedForPos.any { it.enabled }
            val isPausedOnly = mappedForPos.isNotEmpty() && !hasEnabledMapping
            val rawReading = readings[pos]
            val reading = if (rawReading != null && rawReading.sourceLabel == "BLE-ADV" && !hasEnabledMapping) {
                null
            } else {
                rawReading
            }
            if (reading == null) {
                val (label, sev, mapped, paused) = when {
                    isPausedOnly -> Quad("PAUSED", WheelActionSeverity.OK, true, true)
                    hasEnabledMapping -> Quad("AWAITING", WheelActionSeverity.ADJUST, true, false)
                    pos.isSpare -> Quad("NO SPARE", WheelActionSeverity.OK, false, false)
                    else -> Quad("UNMAPPED", WheelActionSeverity.OK, false, false)
                }
                WheelRecommendation(
                    position = pos,
                    targetPsi = target,
                    actualPsi = null,
                    deltaPsi = null,
                    actionLabel = label,
                    severity = sev,
                    tempWarning = false,
                    lowBatteryWarning = false,
                    isStale = false,
                    isMapped = mapped,
                    isPaused = paused,
                )
            } else {
                val isStale = reading.sourceLabel != "SIM" && (nowMs - reading.timestampMs) > staleMs
                val delta = reading.pressurePsi - target
                val tempWarn = reading.temperatureC >= maxTempC
                val battWarn = (reading.batteryPct ?: 100) <= monitoringConfig.lowBatteryThresholdPct
                val absDeltaStr = TpmsUnitConverter.formatPressure(abs(delta), pUnit)
                val (label, severity) = when {
                    reading.isFastLeak -> "FAST LEAK" to WheelActionSeverity.CRITICAL
                    reading.isLeaking -> "SLOW LEAK" to WheelActionSeverity.CRITICAL
                    isStale -> "STALE (${((nowMs - reading.timestampMs) / 1000L)}s)" to WheelActionSeverity.WARNING
                    delta <= -lowWarn -> "ADD +$absDeltaStr" to WheelActionSeverity.CRITICAL
                    delta <= -1.2 -> "ADD +$absDeltaStr" to WheelActionSeverity.ADJUST
                    delta >= highWarn -> "RELEASE -$absDeltaStr" to WheelActionSeverity.WARNING
                    delta >= 1.5 -> "RELEASE -$absDeltaStr" to WheelActionSeverity.ADJUST
                    tempWarn -> "HOT (${TpmsUnitConverter.formatTemp(reading.temperatureC, tUnit)})" to WheelActionSeverity.WARNING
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
                    isStale = isStale,
                    isMapped = true,
                    isPaused = false,
                )
            }
        }
    }

    private data class Quad(
        val label: String,
        val severity: WheelActionSeverity,
        val mapped: Boolean,
        val paused: Boolean,
    )

    /**
     * Continuously checks live readings, saved mappings, load config, and OBD vehicle telemetry
     * for safety discrepancies formatted in the user's configured worldwide units.
     */
    fun detectDiscrepancies(
        readings: Map<TirePosition, TpmsSensorReading>,
        savedSensors: List<SavedTpmsSensor>,
        wheelRecs: List<WheelRecommendation>,
        breakdown: TireLoadCalculationBreakdown,
        monitoringConfig: TpmsMonitoringConfig = TpmsMonitoringConfig(),
        nowMs: Long = System.currentTimeMillis(),
        loadConfig: TireLoadConfig? = null,
        obdVehicleContext: TpmsObdVehicleContext? = null,
    ): List<TpmsDiscrepancy> {
        val out = mutableListOf<TpmsDiscrepancy>()
        val recByPos = wheelRecs.associateBy { it.position }
        val staleMs = monitoringConfig.staleTimeoutSec.coerceIn(15, 3600) * 1000L
        val pUnit = monitoringConfig.pressureUnit
        val tUnit = monitoringConfig.tempUnit
        val mUnit = monitoringConfig.massUnit
        val maxTempC = monitoringConfig.maxTireTempC.coerceIn(45.0, 110.0)
        val lowWarn = monitoringConfig.lowPressureWarnDeltaPsi.coerceIn(1.5, 20.0)
        val highWarn = monitoringConfig.highPressureWarnDeltaPsi.coerceIn(1.5, 20.0)
        val imperialSpeed = mUnit == TpmsMassUnit.LB

        val mappedEnabledPositions = savedSensors
            .filter { !it.isReceiverGatt && it.enabled }
            .map { it.position }
            .toSet()
        // Never emit discrepancies for unmapped BLE-ADV frames.
        val effectiveReadings = readings.filter { (pos, r) ->
            r.sourceLabel != "BLE-ADV" || pos in mappedEnabledPositions
        }
        val activeWheelSensors = savedSensors.filter { it.enabled && !it.isReceiverGatt }

        fun fmtP(psi: Double) = TpmsUnitConverter.formatPressure(psi, pUnit)
        fun fmtT(c: Double) = TpmsUnitConverter.formatTemp(c, tUnit)
        fun fmtTD(dc: Double) = TpmsUnitConverter.formatTempDelta(dc, tUnit)

        // 1. Leak & pressure/temp/battery warnings per wheel
        for (rec in wheelRecs) {
            val r = effectiveReadings[rec.position] ?: continue
            if (r.isFastLeak || r.isLeaking) {
                out.add(
                    TpmsDiscrepancy(
                        id = "leak_${rec.position.shortLabel}",
                        severity = WheelActionSeverity.CRITICAL,
                        category = TpmsDiscrepancyCategory.LEAK,
                        title = "${rec.position.fullLabel}: ${if (r.isFastLeak) "Fast leak" else "Slow leak"}",
                        detail = "Currently ${fmtP(r.pressurePsi)} vs target ${fmtP(rec.targetPsi)}. Inspect valve & tread immediately.",
                        affectedPositions = listOf(rec.position),
                    )
                )
            }
            val d = rec.deltaPsi
            if (d != null && !r.isFastLeak && !r.isLeaking) {
                if (d <= -lowWarn) {
                    out.add(
                        TpmsDiscrepancy(
                            id = "low_${rec.position.shortLabel}",
                            severity = WheelActionSeverity.CRITICAL,
                            category = if (rec.position.isSpare) TpmsDiscrepancyCategory.SPARE_ALERT else TpmsDiscrepancyCategory.LOW_PRESSURE,
                            title = "${rec.position.fullLabel} critically low (${fmtP(r.pressurePsi)})",
                            detail = "${fmtP(abs(d))} below target ${fmtP(rec.targetPsi)}. Inflate before driving.",
                            affectedPositions = listOf(rec.position),
                        )
                    )
                } else if (d >= highWarn) {
                    out.add(
                        TpmsDiscrepancy(
                            id = "high_${rec.position.shortLabel}",
                            severity = WheelActionSeverity.WARNING,
                            category = if (rec.position.isSpare) TpmsDiscrepancyCategory.SPARE_ALERT else TpmsDiscrepancyCategory.OVER_PRESSURE,
                            title = "${rec.position.fullLabel} over-inflated (${fmtP(r.pressurePsi)})",
                            detail = "${fmtP(d)} above target ${fmtP(rec.targetPsi)}. Check when tires are cold.",
                            affectedPositions = listOf(rec.position),
                        )
                    )
                }
            }
            if (rec.tempWarning || r.temperatureC >= maxTempC) {
                val n2Note = if (loadConfig?.nitrogenFilled == true) " Nitrogen reduces moisture expansion, but high carcass heat remains unsafe." else ""
                out.add(
                    TpmsDiscrepancy(
                        id = "hot_${rec.position.shortLabel}",
                        severity = if (r.temperatureC >= maxTempC + 10.0) WheelActionSeverity.CRITICAL else WheelActionSeverity.WARNING,
                        category = TpmsDiscrepancyCategory.THERMAL_LIMIT,
                        title = "${rec.position.fullLabel} over temperature (${fmtT(r.temperatureC)} / max ${fmtT(maxTempC)})",
                        detail = "High tire temperature can indicate under-inflation, dragging brake, or heavy load.$n2Note",
                        affectedPositions = listOf(rec.position),
                    )
                )
            }
            if (rec.lowBatteryWarning && r.batteryPct != null) {
                out.add(
                    TpmsDiscrepancy(
                        id = "batt_${rec.position.shortLabel}",
                        severity = WheelActionSeverity.ADJUST,
                        category = TpmsDiscrepancyCategory.LOW_BATTERY,
                        title = "${rec.position.fullLabel} sensor battery low (${r.batteryPct}%)",
                        detail = "Replace CR1632/CR2032 cell soon to avoid missing pressure alerts.",
                        affectedPositions = listOf(rec.position),
                    )
                )
            }
        }

        // 2. Left vs Right axle pressure & temperature discrepancies
        val axles = listOf(
            Triple("Front", TirePosition.FL, TirePosition.FR),
            Triple("Rear", TirePosition.RL, TirePosition.RR),
        )
        for ((axleName, leftPos, rightPos) in axles) {
            val l = effectiveReadings[leftPos] ?: continue
            val r = effectiveReadings[rightPos] ?: continue
            val staleLeft = l.sourceLabel != "SIM" && (nowMs - l.timestampMs) > staleMs
            val staleRight = r.sourceLabel != "SIM" && (nowMs - r.timestampMs) > staleMs
            if (staleLeft || staleRight) continue
            val pDiff = abs(l.pressurePsi - r.pressurePsi)
            if (pDiff >= monitoringConfig.maxPressureDeltaPsi) {
                val sev = if (pDiff >= monitoringConfig.maxPressureDeltaPsi * 2.0) WheelActionSeverity.CRITICAL else WheelActionSeverity.WARNING
                val lowerSide = if (l.pressurePsi < r.pressurePsi) leftPos else rightPos
                out.add(
                    TpmsDiscrepancy(
                        id = "axle_p_$axleName",
                        severity = sev,
                        category = TpmsDiscrepancyCategory.AXLE_IMBALANCE,
                        title = "$axleName axle pressure mismatch (Δ${fmtP(pDiff)})",
                        detail = "${leftPos.shortLabel} ${fmtP(l.pressurePsi)} vs ${rightPos.shortLabel} ${fmtP(r.pressurePsi)}. ${lowerSide.fullLabel} is lower — may cause pull or uneven wear.",
                        affectedPositions = listOf(leftPos, rightPos),
                    )
                )
            }
            val tDiff = abs(l.temperatureC - r.temperatureC)
            if (tDiff >= monitoringConfig.maxTempDeltaC) {
                val hotter = if (l.temperatureC > r.temperatureC) leftPos else rightPos
                out.add(
                    TpmsDiscrepancy(
                        id = "axle_t_$axleName",
                        severity = WheelActionSeverity.WARNING,
                        category = TpmsDiscrepancyCategory.TEMP_IMBALANCE,
                        title = "$axleName axle temp mismatch (Δ${fmtTD(tDiff)})",
                        detail = "${hotter.fullLabel} is ${fmtTD(tDiff)} hotter than the opposite wheel — check for brake drag or bearing wear.",
                        affectedPositions = listOf(leftPos, rightPos),
                    )
                )
            }
        }

        // 3. Cold weather pressure-drop advisory (only when sensors or readings are active)
        val hasMonitoredWheels = effectiveReadings.isNotEmpty() || activeWheelSensors.isNotEmpty()
        val effAmbientC = obdVehicleContext?.effectiveAmbientTempC ?: loadConfig?.ambientTempC
        if (hasMonitoredWheels && effAmbientC != null && effAmbientC <= 4.0) {
            val underTargetRoad = wheelRecs.filter { !it.position.isSpare && it.actualPsi != null && (it.deltaPsi ?: 0.0) <= -2.0 }
            if (underTargetRoad.isNotEmpty() || (effAmbientC <= 0.0 && effectiveReadings.isNotEmpty())) {
                val src = if (obdVehicleContext?.liveAmbientTempC != null) "OBD ambient" else "ambient"
                val lossPer5C = TpmsUnitConverter.formatPressure(1.0, pUnit)
                val affected = underTargetRoad.map { it.position }
                out.add(
                    TpmsDiscrepancy(
                        id = "cold_weather_advisory",
                        severity = if (effAmbientC <= 0.0 && underTargetRoad.isNotEmpty()) WheelActionSeverity.WARNING else WheelActionSeverity.ADJUST,
                        category = TpmsDiscrepancyCategory.COLD_WEATHER,
                        title = "Cold weather advisory (${fmtT(effAmbientC)})",
                        detail = "Low $src temperature drops tire pressure ~${lossPer5C} per ${fmtTD(5.6)}. Recheck cold inflation before highway trips.",
                        affectedPositions = affected,
                    )
                )
            }
        }

        // 4. Live OBD speed vs configured tire speed rating
        if (monitoringConfig.checkSpeedRatingLimit && loadConfig != null) {
            val liveSpeedKmh = obdVehicleContext?.liveSpeedKmh
            if (liveSpeedKmh != null && liveSpeedKmh > 10.0) {
                val rating = loadConfig.speedRating
                val limitKmh = rating.maxKmh.toDouble()
                if (liveSpeedKmh >= limitKmh) {
                    out.add(
                        TpmsDiscrepancy(
                            id = "speed_rating_exceeded",
                            severity = WheelActionSeverity.CRITICAL,
                            category = TpmsDiscrepancyCategory.SPEED_RATING,
                            title = "Speed exceeds tire rating ${rating.code} (${TpmsUnitConverter.formatSpeed(liveSpeedKmh, imperialSpeed)})",
                            detail = "Max rated speed for '${rating.code}' tires is ${TpmsUnitConverter.formatSpeed(limitKmh, imperialSpeed)}. Slow down to prevent overheating/failure.",
                        )
                    )
                } else if (liveSpeedKmh >= limitKmh * 0.90) {
                    out.add(
                        TpmsDiscrepancy(
                            id = "speed_rating_near",
                            severity = WheelActionSeverity.WARNING,
                            category = TpmsDiscrepancyCategory.SPEED_RATING,
                            title = "Approaching tire speed rating ${rating.code} (${TpmsUnitConverter.formatSpeed(liveSpeedKmh, imperialSpeed)})",
                            detail = "Rated limit is ${TpmsUnitConverter.formatSpeed(limitKmh, imperialSpeed)} (${rating.description}). Maintain safe margin.",
                        )
                    )
                }
            }
        }

        // 5. Tread depth check
        val treadMm = loadConfig?.measuredTreadDepthMm
        if (treadMm != null) {
            val warnMm = loadConfig.minTreadDepthMm.coerceAtLeast(1.7)
            if (treadMm <= 1.6) {
                out.add(
                    TpmsDiscrepancy(
                        id = "tread_depth_critical",
                        severity = WheelActionSeverity.CRITICAL,
                        category = TpmsDiscrepancyCategory.TREAD_DEPTH,
                        title = "Tread depth critical (${"%.1f".format(Locale.US, treadMm)} mm)",
                        detail = "At or below the 1.6 mm legal minimum. Replace tires promptly for wet-weather braking safety.",
                    )
                )
            } else if (treadMm <= warnMm) {
                out.add(
                    TpmsDiscrepancy(
                        id = "tread_depth_warn",
                        severity = WheelActionSeverity.WARNING,
                        category = TpmsDiscrepancyCategory.TREAD_DEPTH,
                        title = "Tread depth low (${"%.1f".format(Locale.US, treadMm)} mm)",
                        detail = "At or below your configured minimum (${"%.1f".format(Locale.US, warnMm)} mm). Plan tire replacement soon.",
                    )
                )
            }
        }

        // 6. Spare / Stepney readiness check
        if (monitoringConfig.spareEnabled) {
            val spareRec = recByPos[TirePosition.SPARE]
            val spareRead = effectiveReadings[TirePosition.SPARE]
            val spareSaved = savedSensors.firstOrNull { it.position == TirePosition.SPARE && it.enabled && !it.isReceiverGatt }
            if (spareRead != null && spareRec != null) {
                val roadAvg = TirePosition.ROAD_WHEELS.mapNotNull { effectiveReadings[it]?.pressurePsi }.average()
                if (!roadAvg.isNaN() && !monitoringConfig.isSpaceSaverSpare && spareRead.pressurePsi < roadAvg - 4.0) {
                    out.add(
                        TpmsDiscrepancy(
                            id = "spare_below_road",
                            severity = WheelActionSeverity.WARNING,
                            category = TpmsDiscrepancyCategory.SPARE_ALERT,
                            title = "Spare (Stepney) below road tires",
                            detail = "Stepney ${fmtP(spareRead.pressurePsi)} vs road avg ${fmtP(roadAvg)}. Keep spare topped up for emergencies.",
                            affectedPositions = listOf(TirePosition.SPARE),
                        )
                    )
                }
            } else if (spareSaved != null && (effectiveReadings.isNotEmpty() || spareSaved.lastSeenMs != null)) {
                out.add(
                    TpmsDiscrepancy(
                        id = "spare_missing",
                        severity = WheelActionSeverity.ADJUST,
                        category = TpmsDiscrepancyCategory.STALE_SENSOR,
                        title = "Spare (Stepney) sensor not reporting",
                        detail = "${spareSaved.name} (${spareSaved.address}) has no live signal yet. Trunk shielding can delay broadcasts.",
                        affectedPositions = listOf(TirePosition.SPARE),
                    )
                )
            }
        }

        // 7. Stale / silent saved sensors
        for (saved in activeWheelSensors) {
            if (saved.position == TirePosition.SPARE && !monitoringConfig.spareEnabled) continue
            val live = effectiveReadings[saved.position]
            if (live != null && live.sourceLabel == "SIM") continue
            val ageMs = live?.let { nowMs - it.timestampMs }
            if (ageMs != null && ageMs > staleMs) {
                out.add(
                    TpmsDiscrepancy(
                        id = "stale_${saved.position.shortLabel}",
                        severity = WheelActionSeverity.WARNING,
                        category = TpmsDiscrepancyCategory.STALE_SENSOR,
                        title = "${saved.position.fullLabel} signal stale (${ageMs / 1000L}s)",
                        detail = "No packet from ${saved.name} (${saved.address}) recently. Some valve sensors sleep until wheels spin.",
                        affectedPositions = listOf(saved.position),
                    )
                )
            }
        }

        // 8. Duplicate mapping conflicts (same wheel assigned twice or same sensor ID mapped twice)
        val nonReceiver = savedSensors.filter { !it.isReceiverGatt && it.enabled }
        val dupPositions = nonReceiver.groupBy { it.position }.filter { it.value.size > 1 }
        for ((pos, list) in dupPositions) {
            out.add(
                TpmsDiscrepancy(
                    id = "dup_pos_${pos.shortLabel}",
                    severity = WheelActionSeverity.WARNING,
                    category = TpmsDiscrepancyCategory.DUPLICATE_SENSOR,
                    title = "Duplicate sensors on ${pos.fullLabel}",
                    detail = "${list.size} sensors assigned to ${pos.shortLabel}: ${list.joinToString { it.name }}. Reassign or remove extras.",
                    affectedPositions = listOf(pos),
                )
            )
        }
        val dupIds = nonReceiver
            .filter { it.sensorId.isNotBlank() }
            .groupBy { it.sensorId.uppercase(Locale.US) }
            .filter { it.value.size > 1 }
        for ((sid, list) in dupIds) {
            out.add(
                TpmsDiscrepancy(
                    id = "dup_id_$sid",
                    severity = WheelActionSeverity.WARNING,
                    category = TpmsDiscrepancyCategory.DUPLICATE_SENSOR,
                    title = "Duplicate sensor ID $sid",
                    detail = "Mapped to ${list.joinToString { it.position.shortLabel }}. Each tire needs a unique ID.",
                    affectedPositions = list.map { it.position },
                )
            )
        }

        // 9. Overload vs tire load index
        if (breakdown.isFrontOverloaded || breakdown.isRearOverloaded) {
            val impacted = buildList {
                if (breakdown.isFrontOverloaded) { add(TirePosition.FL); add(TirePosition.FR) }
                if (breakdown.isRearOverloaded) { add(TirePosition.RL); add(TirePosition.RR) }
            }
            out.add(
                TpmsDiscrepancy(
                    id = "load_index_overload",
                    severity = WheelActionSeverity.CRITICAL,
                    category = TpmsDiscrepancyCategory.OVERLOAD,
                    title = "Vehicle load exceeds tire rating",
                    detail = "Axle load exceeds max ${TpmsUnitConverter.formatMass(breakdown.maxTireLoadKg.toDouble(), mUnit)} per tire. Reduce cargo or confirm Load Index.",
                    affectedPositions = impacted,
                )
            )
        }

        val severityRank = mapOf(
            WheelActionSeverity.CRITICAL to 0,
            WheelActionSeverity.WARNING to 1,
            WheelActionSeverity.ADJUST to 2,
            WheelActionSeverity.OK to 3,
        )
        return out.sortedWith(compareBy({ severityRank[it.severity] ?: 9 }, { it.category.ordinal }))
    }

    fun psiToBar(psi: Double): Double = TpmsUnitConverter.fromPsi(psi, TpmsPressureUnit.BAR)
    fun psiToKpa(psi: Double): Double = TpmsUnitConverter.fromPsi(psi, TpmsPressureUnit.KPA)

    private fun roundHalfPsi(v: Double): Double = (v * 2.0).roundToInt() / 2.0
    private fun fmtKg(v: Double): String = "${"%.0f".format(Locale.US, v)} kg"
    private fun fmtPsi(v: Double): String = "${"%.1f".format(Locale.US, v)} PSI"
}
