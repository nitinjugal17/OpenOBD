package com.example.openobd.domain.oil

import com.example.openobd.domain.obd.ObdPidRegistry
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToInt

enum class OilDrivingCondition(
    val label: String,
    val subtitle: String,
    val intervalFactor: Double,
) {
    HIGHWAY("Highway", "Steady cruising, warm trips", 1.05),
    NORMAL("Normal", "Mixed city & highway", 1.00),
    CITY_TRAFFIC("City / Short Trips", "Stop-and-go, cold starts", 0.80),
    SEVERE_HOT_DUSTY("Severe / Hot / Dusty", "Heavy load, heat, hills, dust", 0.70),
}

enum class OilFactorStatus {
    PASS,
    WARN,
    FAIL,
    UNAVAILABLE,
}

enum class OilCheckVerdict(val title: String, val shortLabel: String) {
    GOOD("Oil Healthy — No Change Needed", "HEALTHY"),
    SOON("Plan Oil Change Soon", "DUE SOON"),
    CHANGE_NEEDED("Engine Oil Change Needed Now", "CHANGE NOW"),
    CRITICAL_STOP("Critical — Check Oil Level & Pressure", "CRITICAL"),
}

@Serializable
data class OilServiceProfile(
    val selectedCarId: String = CarOilCapacityCatalog.defaultSpec().id,
    val useCustomCar: Boolean = false,
    val customMake: String = "",
    val customModel: String = "",
    val customEngine: String = "",
    val customCapacityWithFilterL: Double = 4.0,
    val customCapacityWithoutFilterL: Double = 3.7,
    val customViscosity: String = "0W-20",
    val customSpecStandard: String = "API SP / ILSAC GF-6",
    val customIntervalKm: Int = 10_000,
    val customIntervalMonths: Int = 12,
    val lastChangeOdometerKm: Int = 0,
    val currentOdometerKm: Int = 0,
    val lastChangeDateMs: Long = 0L,
    val drivingCondition: OilDrivingCondition = OilDrivingCondition.NORMAL,
    val lastOilTempPeakC: Double? = null,
    val totalSensorChecks: Int = 0,
) {
    fun resolveSpec(): CarOilSpec {
        if (useCustomCar && (customMake.isNotBlank() || customModel.isNotBlank())) {
            val safeWith = customCapacityWithFilterL.coerceIn(1.5, 16.0)
            val safeWithout = customCapacityWithoutFilterL.coerceIn(1.2, safeWith)
            return CarOilSpec(
                id = "custom",
                make = customMake.ifBlank { "Custom" },
                model = customModel.ifBlank { "Vehicle" },
                years = "Custom",
                engine = customEngine.ifBlank { "Custom Engine" },
                fuelType = OilFuelType.PETROL,
                capacityWithFilterL = safeWith,
                capacityWithoutFilterL = safeWithout,
                viscosity = customViscosity.ifBlank { "0W-20" },
                specStandard = customSpecStandard.ifBlank { "API SP" },
                normalIntervalKm = customIntervalKm.coerceIn(3_000, 30_000),
                normalIntervalMonths = customIntervalMonths.coerceIn(3, 24),
                notes = "Custom user-entered engine oil specification.",
            )
        }
        return CarOilCapacityCatalog.findById(selectedCarId) ?: CarOilCapacityCatalog.defaultSpec()
    }
}

data class OilSensorProbeResult(
    val oilTempC: Double? = null,
    val coolantTempC: Double? = null,
    val engineRunTimeSec: Long? = null,
    val distanceSinceClearKm: Double? = null,
    val distanceWithMilKm: Double? = null,
    val odometerKm: Double? = null,
    val ambientTempC: Double? = null,
    val fuelLevelPercent: Double? = null,
    val rpm: Double? = null,
    val engineLoadPercent: Double? = null,
    val stftPercent: Double? = null,
    val ltftPercent: Double? = null,
    val barometricKpa: Double? = null,
    val activeOilDtcs: List<String> = emptyList(),
    val criticalOilDtcs: List<String> = emptyList(),
    val oemOilLifePercent: Double? = null,
    val sourceLabel: String = "Offline / Manual",
    val readTimestampMs: Long = System.currentTimeMillis(),
) {
    val supportedSensorCount: Int
        get() = listOf(
            oilTempC,
            coolantTempC,
            engineRunTimeSec,
            distanceSinceClearKm,
            distanceWithMilKm,
            odometerKm,
            ambientTempC,
            fuelLevelPercent,
            rpm,
            engineLoadPercent,
            stftPercent,
            ltftPercent,
        ).count { it != null }

    val totalProbedCount: Int get() = 12
}

data class OilFactorResult(
    val id: String,
    val title: String,
    val status: OilFactorStatus,
    val measuredValue: String,
    val detail: String,
    val penaltyPoints: Int = 0,
)

data class OilHealthAssessment(
    val verdict: OilCheckVerdict,
    val remainingLifePercent: Int,
    val confidenceLabel: String,
    val spec: CarOilSpec,
    val effectiveIntervalKm: Int,
    val kmDrivenSinceChange: Int?,
    val kmRemaining: Int?,
    val daysSinceChange: Int?,
    val daysRemaining: Int?,
    val odometerSource: String,
    val factors: List<OilFactorResult>,
    val warnings: List<String>,
    val recommendations: List<String>,
    val refillWithFilterText: String,
    val refillWithoutFilterText: String,
)

/**
 * Mode 01 response parsers for oil-health-related OBD-II PIDs.
 * All methods reject ELM error words and negative 7F responses via ObdPidRegistry.
 */
object OilSensorParsers {
    private fun extractBytes(expectedPid: Int, rawResponse: String): List<Int>? {
        val header = String.format(Locale.US, "41%02X", expectedPid)
        val payload = ObdPidRegistry.extractAllPayloadsAfterHeader(rawResponse, header).firstOrNull()
            ?: return null
        if (payload.length < 2) return null
        val count = payload.length / 2
        return (0 until count).mapNotNull { i ->
            payload.substring(i * 2, i * 2 + 2).toIntOrNull(16)
        }
    }

    /** Mode 015C: Engine oil temperature (°C), A - 40. */
    fun parseOilTempC(raw: String): Double? {
        val b = extractBytes(0x5C, raw) ?: return null
        return (b[0] - 40).toDouble().takeIf { it in -40.0..210.0 }
    }

    /** Mode 0146: Ambient air temperature (°C), A - 40. */
    fun parseAmbientTempC(raw: String): Double? {
        val b = extractBytes(0x46, raw) ?: return null
        return (b[0] - 40).toDouble().takeIf { it in -40.0..90.0 }
    }

    /** Mode 011F: Run time since engine start (seconds), 256*A + B. */
    fun parseRunTimeSec(raw: String): Long? {
        val b = extractBytes(0x1F, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256L) + b[1]).takeIf { it in 0L..65_535L }
    }

    /** Mode 0131: Distance traveled since codes cleared (km), 256*A + B. */
    fun parseDistanceSinceClearKm(raw: String): Double? {
        val b = extractBytes(0x31, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]).toDouble()
    }

    /** Mode 0121: Distance traveled with MIL on (km), 256*A + B. */
    fun parseDistanceWithMilKm(raw: String): Double? {
        val b = extractBytes(0x21, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]).toDouble()
    }

    /** Mode 01A6: Odometer (km), (A*2^24 + B*2^16 + C*2^8 + D) / 10. */
    fun parseOdometerKm(raw: String): Double? {
        val b = extractBytes(0xA6, raw) ?: return null
        if (b.size < 4) return null
        val rawVal = (b[0].toLong() shl 24) or
            (b[1].toLong() shl 16) or
            (b[2].toLong() shl 8) or
            b[3].toLong()
        return (rawVal / 10.0).takeIf { it in 0.0..2_000_000.0 }
    }

    /** Mode 012F: Fuel tank level (%), 100 * A / 255. */
    fun parseFuelLevelPercent(raw: String): Double? {
        val b = extractBytes(0x2F, raw) ?: return null
        return ((b[0] * 100.0) / 255.0).takeIf { it in 0.0..100.0 }
    }

    /** Mode 0133: Barometric pressure (kPa), A. */
    fun parseBarometricKpa(raw: String): Double? {
        val b = extractBytes(0x33, raw) ?: return null
        return b[0].toDouble().takeIf { it in 40.0..120.0 }
    }
}

/**
 * Deterministic multi-factor engine oil life & change-readiness evaluator.
 * Combines live OBD-II sensor telemetry, DTC lubrication clues, car-specific OEM intervals,
 * driving severity, and age/distance tracking without ever inventing unsupported sensors.
 */
object OilHealthEngine {

    val CRITICAL_OIL_DTCS = setOf(
        "P0524", // Engine oil pressure too low
        "P0522", // Oil pressure sensor low
        "P0521", // Oil pressure sensor range/performance
        "P250F", // Engine oil level too low
        "P0217", // Engine coolant over temperature (thermal oil breakdown risk)
    )

    val RELATED_OIL_DTCS = setOf(
        "P0520", "P0523",
        "P0195", "P0196", "P0197", "P0198", "P0199", // Engine oil temperature sensor
        "P0010", "P0011", "P0012", "P0013", "P0014", "P0016", "P0017", "P0020", "P0021", // VVT / sludge
        "P1259", // Honda VTEC oil pressure switch
        "P242F", // DPF oil-ash restriction
        "P0172", "P0175", // Rich condition -> fuel dilution clue
    )

    fun assess(
        profile: OilServiceProfile,
        probe: OilSensorProbeResult,
        nowMs: Long = System.currentTimeMillis(),
    ): OilHealthAssessment {
        val spec = profile.resolveSpec()
        val effectiveIntervalKm = (spec.normalIntervalKm * profile.drivingCondition.intervalFactor)
            .roundToInt()
            .coerceAtLeast(3_000)
        val effectiveIntervalDays = (spec.normalIntervalMonths * 30.4 *
            if (profile.drivingCondition == OilDrivingCondition.SEVERE_HOT_DUSTY) 0.85 else 1.0)
            .roundToInt()
            .coerceAtLeast(90)

        val factors = mutableListOf<OilFactorResult>()
        val warnings = mutableListOf<String>()
        val recommendations = mutableListOf<String>()

        // 1. Lubrication & Oil Fault Codes (Safety-first!)
        val hasCriticalDtc = probe.criticalOilDtcs.isNotEmpty() ||
            probe.activeOilDtcs.any { it.uppercase(Locale.US) in CRITICAL_OIL_DTCS }
        val relatedDtcs = probe.activeOilDtcs.map { it.uppercase(Locale.US) }
            .filter { it in RELATED_OIL_DTCS || it in CRITICAL_OIL_DTCS }
            .distinct()
        if (hasCriticalDtc) {
            warnings += "Critical oil pressure/level fault active: ${relatedDtcs.joinToString(", ")}"
            recommendations += "Shut engine off safely and check the dipstick oil level before driving."
            factors += OilFactorResult(
                id = "dtc",
                title = "Lubrication Fault Codes",
                status = OilFactorStatus.FAIL,
                measuredValue = relatedDtcs.joinToString(", "),
                detail = "Active critical lubrication/overheat code detected. Immediate inspection required.",
                penaltyPoints = 60,
            )
        } else if (relatedDtcs.isNotEmpty()) {
            warnings += "Oil-related diagnostic code(s) present: ${relatedDtcs.joinToString(", ")}"
            recommendations += "Inspect oil level, VVT/OCV screens, and oil temp/pressure wiring."
            factors += OilFactorResult(
                id = "dtc",
                title = "Lubrication Fault Codes",
                status = OilFactorStatus.WARN,
                measuredValue = relatedDtcs.joinToString(", "),
                detail = "Related VVT, oil sensor, DPF ash, or rich fuel code may affect oil life.",
                penaltyPoints = 15,
            )
        } else {
            factors += OilFactorResult(
                id = "dtc",
                title = "Lubrication Fault Codes",
                status = OilFactorStatus.PASS,
                measuredValue = "No oil faults",
                detail = "Zero oil pressure, oil temp sensor, or low-level DTCs reported.",
            )
        }

        // 2. Distance driven since last oil change (ECU 01A6 odometer preferred over manual)
        val effectiveCurrentOdo = when {
            probe.odometerKm != null && probe.odometerKm > 0 -> probe.odometerKm.roundToInt()
            profile.currentOdometerKm > 0 -> profile.currentOdometerKm
            else -> null
        }
        val odometerSource = when {
            probe.odometerKm != null && probe.odometerKm > 0 -> "ECU Odometer (01A6)"
            profile.currentOdometerKm > 0 -> "Manual Odometer"
            else -> "Not set"
        }
        val kmDriven: Int? = if (effectiveCurrentOdo != null && profile.lastChangeOdometerKm > 0 &&
            effectiveCurrentOdo >= profile.lastChangeOdometerKm
        ) {
            effectiveCurrentOdo - profile.lastChangeOdometerKm
        } else null
        val kmRemaining: Int? = kmDriven?.let { effectiveIntervalKm - it }
        var lifeUsedByKm: Double? = null
        if (kmDriven != null) {
            val pctUsed = (kmDriven.toDouble() / effectiveIntervalKm.toDouble()) * 100.0
            lifeUsedByKm = pctUsed.coerceIn(0.0, 140.0)
            val status = when {
                pctUsed >= 95.0 -> OilFactorStatus.FAIL
                pctUsed >= 80.0 -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            if (status == OilFactorStatus.FAIL) {
                warnings += "Distance limit reached ($kmDriven / $effectiveIntervalKm km)."
            } else if (status == OilFactorStatus.WARN) {
                recommendations += "Only ${kmRemaining?.coerceAtLeast(0)} km left before your oil change."
            }
            factors += OilFactorResult(
                id = "distance",
                title = "Distance Since Last Change",
                status = status,
                measuredValue = String.format(Locale.US, "%,d / %,d km", kmDriven, effectiveIntervalKm),
                detail = "Adjusted for ${profile.drivingCondition.label} (${(profile.drivingCondition.intervalFactor * 100).roundToInt()}% factor). Source: $odometerSource.",
                penaltyPoints = 0,
            )
        } else {
            factors += OilFactorResult(
                id = "distance",
                title = "Distance Since Last Change",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "Enter odometer",
                detail = "Set your last change & current odometer (or connect a car supporting PID 01A6) for exact km remaining.",
            )
        }

        // 3. Time / Age since last change
        val daysSince: Int? = if (profile.lastChangeDateMs > 0L && nowMs >= profile.lastChangeDateMs) {
            ((nowMs - profile.lastChangeDateMs) / 86_400_000L).toInt()
        } else null
        val daysRemaining: Int? = daysSince?.let { effectiveIntervalDays - it }
        var lifeUsedByAge: Double? = null
        if (daysSince != null) {
            val pctUsed = (daysSince.toDouble() / effectiveIntervalDays.toDouble()) * 100.0
            lifeUsedByAge = pctUsed.coerceIn(0.0, 140.0)
            val months = daysSince / 30.4
            val status = when {
                pctUsed >= 95.0 -> OilFactorStatus.FAIL
                pctUsed >= 80.0 -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            if (status == OilFactorStatus.FAIL) {
                warnings += "Time limit reached (${String.format(Locale.US, "%.1f", months)} months old — oxidation & moisture risk)."
            }
            factors += OilFactorResult(
                id = "age",
                title = "Oil Age (Months)",
                status = status,
                measuredValue = String.format(Locale.US, "%.1f / %d mo", months, spec.normalIntervalMonths),
                detail = "Even low-mileage oil oxidizes and absorbs moisture over time.",
            )
        } else {
            factors += OilFactorResult(
                id = "age",
                title = "Oil Age (Months)",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "Set change date",
                detail = "Record your last oil change date to track calendar oxidation.",
            )
        }

        // 4. Live Engine Oil Temperature (Mode 015C)
        var sensorPenalty = 0
        val oilTemp = probe.oilTempC
        val coolant = probe.coolantTempC
        val runTime = probe.engineRunTimeSec
        if (oilTemp != null) {
            val status = when {
                oilTemp >= 125.0 -> OilFactorStatus.FAIL
                oilTemp >= 115.0 -> OilFactorStatus.WARN
                coolant != null && coolant >= 80.0 && (runTime ?: 0L) >= 600L && oilTemp < 70.0 -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            val penalty = when {
                oilTemp >= 125.0 -> 20
                oilTemp >= 115.0 -> 10
                status == OilFactorStatus.WARN -> 6
                else -> 0
            }
            sensorPenalty += penalty
            val detail = when {
                oilTemp >= 125.0 -> "Severe thermal breakdown (>125°C). Oil thins rapidly; shorten change interval."
                oilTemp >= 115.0 -> "Elevated oil heat (>115°C). Check cooling efficiency and oil level."
                status == OilFactorStatus.WARN -> "Oil stayed cool (<70°C) while warm coolant ran 10+ min — moisture/fuel condensation risk."
                else -> "Healthy operating oil temperature."
            }
            if (oilTemp >= 125.0) warnings += "Live oil temp is very high (${oilTemp.roundToInt()}°C) — accelerated oxidation."
            factors += OilFactorResult(
                id = "oil_temp",
                title = "Oil Temperature (015C)",
                status = status,
                measuredValue = String.format(Locale.US, "%.0f °C", oilTemp),
                detail = detail,
                penaltyPoints = penalty,
            )
        } else {
            factors += OilFactorResult(
                id = "oil_temp",
                title = "Oil Temperature (015C)",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "Unsupported by ECU",
                detail = "Using coolant temp & run time instead for thermal stress estimation.",
            )
        }

        // 5. Oil vs Coolant Thermal Delta
        if (oilTemp != null && coolant != null) {
            val delta = oilTemp - coolant
            val status = when {
                delta >= 28.0 -> OilFactorStatus.FAIL
                delta >= 18.0 -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            val penalty = when (status) {
                OilFactorStatus.FAIL -> 10
                OilFactorStatus.WARN -> 5
                else -> 0
            }
            sensorPenalty += penalty
            factors += OilFactorResult(
                id = "thermal_delta",
                title = "Oil − Coolant Delta",
                status = status,
                measuredValue = String.format(Locale.US, "%+.0f °C", delta),
                detail = when (status) {
                    OilFactorStatus.FAIL -> "Oil is running far hotter than coolant — sign of thinning/degraded oil or low level."
                    OilFactorStatus.WARN -> "Moderate thermal gap — monitor under highway load."
                    else -> "Normal thermal balance between oil and coolant."
                },
                penaltyPoints = penalty,
            )
        }

        // 6. Fuel Dilution Risk (LTFT / STFT)
        val ltft = probe.ltftPercent
        val stft = probe.stftPercent
        if (ltft != null || stft != null) {
            val trimValue = ltft ?: stft ?: 0.0
            val label = if (ltft != null) "LTFT" else "STFT"
            val status = when {
                trimValue <= -14.0 -> OilFactorStatus.FAIL
                trimValue <= -9.0 -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            val penalty = when (status) {
                OilFactorStatus.FAIL -> 12
                OilFactorStatus.WARN -> 5
                else -> 0
            }
            sensorPenalty += penalty
            if (status == OilFactorStatus.FAIL) {
                warnings += "Rich fuel trim ($label ${String.format(Locale.US, "%+.1f%%", trimValue)}) raises risk of fuel diluting the oil."
            }
            factors += OilFactorResult(
                id = "fuel_trim",
                title = "Fuel Dilution Clue ($label)",
                status = status,
                measuredValue = String.format(Locale.US, "%+.1f%%", trimValue),
                detail = when (status) {
                    OilFactorStatus.FAIL -> "Strong negative trim indicates excess fuel — check dipstick for fuel smell."
                    OilFactorStatus.WARN -> "Slightly rich running; monitor oil level for rising dipstick mark."
                    else -> "Fuel mixture balanced; low fuel-dilution stress."
                },
                penaltyPoints = penalty,
            )
        } else {
            factors += OilFactorResult(
                id = "fuel_trim",
                title = "Fuel Dilution Clue (Trims)",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "N/A",
                detail = "Connect to ECU for live STFT/LTFT fuel-dilution screening.",
            )
        }

        // 7. Ambient Heat & Coolant Stress
        if (coolant != null || probe.ambientTempC != null) {
            val highCoolant = (coolant ?: 0.0) >= 104.0
            val hotAmbient = (probe.ambientTempC ?: 0.0) >= 38.0
            val status = when {
                highCoolant -> OilFactorStatus.FAIL
                hotAmbient -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            val penalty = when {
                highCoolant -> 12
                hotAmbient -> 4
                else -> 0
            }
            sensorPenalty += penalty
            val measured = buildString {
                if (coolant != null) append("Coolant ${coolant.roundToInt()}°C")
                if (coolant != null && probe.ambientTempC != null) append(" · ")
                if (probe.ambientTempC != null) append("Air ${probe.ambientTempC.roundToInt()}°C")
            }
            factors += OilFactorResult(
                id = "heat_stress",
                title = "Cooling & Ambient Heat",
                status = status,
                measuredValue = measured,
                detail = when {
                    highCoolant -> "Overheating coolant accelerates oil varnish and viscosity breakdown."
                    hotAmbient -> "High ambient heat (≥38°C) increases oil oxidation rate."
                    else -> "Coolant and ambient temperatures within normal range."
                },
                penaltyPoints = penalty,
            )
        }

        // 8. Run-Time / Short-Trip Moisture Check
        if (runTime != null) {
            val minutes = runTime / 60
            val isShortCool = minutes < 10 && (coolant ?: 0.0) < 75.0
            factors += OilFactorResult(
                id = "runtime",
                title = "Trip Run Time (011F)",
                status = if (isShortCool) OilFactorStatus.WARN else OilFactorStatus.PASS,
                measuredValue = "${minutes}m ${runTime % 60}s",
                detail = if (isShortCool) {
                    "Short/cold trip detected. Frequent trips under 10 min trap water & fuel in oil."
                } else {
                    "Engine has run long enough to warm oil and boil off light condensation."
                },
            )
        }

        // Compute remaining oil life (0..100%)
        val baseUsedPct = listOfNotNull(
            lifeUsedByKm,
            lifeUsedByAge,
            probe.oemOilLifePercent?.let { (100.0 - it).coerceIn(0.0, 100.0) },
        ).maxOrNull()

        val dtcPenalty = if (hasCriticalDtc) 60 else if (relatedDtcs.isNotEmpty()) 15 else 0
        val rawRemaining = if (baseUsedPct != null) {
            (100.0 - baseUsedPct - sensorPenalty - dtcPenalty)
        } else {
            // No odometer/date entered yet: score strictly from live sensor stress & DTCs
            (100.0 - sensorPenalty - dtcPenalty)
        }
        val remainingPercent = rawRemaining.roundToInt().coerceIn(0, 100)

        val verdict = when {
            hasCriticalDtc -> OilCheckVerdict.CRITICAL_STOP
            remainingPercent <= 10 -> OilCheckVerdict.CHANGE_NEEDED
            remainingPercent <= 25 || (sensorPenalty >= 15 && baseUsedPct == null) -> OilCheckVerdict.SOON
            else -> OilCheckVerdict.GOOD
        }

        if (verdict == OilCheckVerdict.CHANGE_NEEDED && warnings.isEmpty()) {
            warnings += "Estimated oil life is exhausted (${remainingPercent}% left)."
        }
        recommendations += "Refill spec: ${spec.formatQuantityWithFilter()} of ${spec.viscosity} (${spec.specStandard}) with new filter."
        recommendations += "Always confirm level on the physical dipstick on level ground (between MIN and MAX, never overfill)."

        val confidenceLabel = when {
            (kmDriven != null || probe.oemOilLifePercent != null) && daysSince != null && probe.supportedSensorCount >= 4 -> "HIGH"
            probe.supportedSensorCount >= 3 || (kmDriven != null || daysSince != null) -> "MEDIUM"
            else -> "ESTIMATED"
        }

        return OilHealthAssessment(
            verdict = verdict,
            remainingLifePercent = remainingPercent,
            confidenceLabel = confidenceLabel,
            spec = spec,
            effectiveIntervalKm = effectiveIntervalKm,
            kmDrivenSinceChange = kmDriven,
            kmRemaining = kmRemaining,
            daysSinceChange = daysSince,
            daysRemaining = daysRemaining,
            odometerSource = odometerSource,
            factors = factors,
            warnings = warnings.distinct(),
            recommendations = recommendations.distinct(),
            refillWithFilterText = spec.formatQuantityWithFilter(),
            refillWithoutFilterText = spec.formatQuantityWithoutFilter(),
        )
    }
}

object OilServiceProfileCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(profile: OilServiceProfile): String =
        json.encodeToString(OilServiceProfile.serializer(), profile)

    fun decode(raw: String?): OilServiceProfile {
        if (raw.isNullOrBlank()) return OilServiceProfile()
        return runCatching {
            val decoded = json.decodeFromString(OilServiceProfile.serializer(), raw)
            decoded.copy(
                customIntervalKm = decoded.customIntervalKm.coerceIn(3_000, 30_000),
                customIntervalMonths = decoded.customIntervalMonths.coerceIn(3, 24),
                lastChangeOdometerKm = decoded.lastChangeOdometerKm.coerceAtLeast(0),
                currentOdometerKm = decoded.currentOdometerKm.coerceAtLeast(0),
                lastChangeDateMs = decoded.lastChangeDateMs.coerceAtLeast(0L),
                totalSensorChecks = decoded.totalSensorChecks.coerceAtLeast(0),
            )
        }.getOrDefault(OilServiceProfile())
    }
}
