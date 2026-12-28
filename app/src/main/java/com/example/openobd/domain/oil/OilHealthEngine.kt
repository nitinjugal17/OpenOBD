package com.example.openobd.domain.oil

import com.example.openobd.domain.caruspex.CaruspexServiceGuide
import com.example.openobd.domain.obd.ObdPidRegistry
import com.example.openobd.domain.obd.VinAndEcuDecoder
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

enum class OilDecisionSeverity {
    CRITICAL,
    HIGH,
    MEDIUM,
    INFO,
}

data class OilDecisionPoint(
    val title: String,
    val evidence: String,
    val severity: OilDecisionSeverity = OilDecisionSeverity.INFO,
)

enum class OilCheckVerdict(val title: String, val shortLabel: String) {
    GOOD("Oil Healthy — Keep Current Oil", "HEALTHY"),
    SOON("Plan Oil Change Soon", "DUE SOON"),
    CHANGE_NEEDED("Engine Oil Change Needed Now", "CHANGE NOW"),
    CRITICAL_STOP("Critical — Check Oil Level & Pressure", "CRITICAL"),
    EV_NOT_APPLICABLE("EV — No Engine Oil Required", "NO OIL (EV)"),
}

@Serializable
data class OilServiceProfile(
    val selectedCarId: String = CarOilCapacityCatalog.defaultSpec().id,
    val useCustomCar: Boolean = false,
    val customMake: String = "",
    val customModel: String = "",
    val customEngine: String = "",
    val customFuelType: OilFuelType = OilFuelType.PETROL,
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
            val isEv = !customFuelType.hasEngineOil
            val safeWith = if (isEv) 0.0 else customCapacityWithFilterL.coerceIn(1.5, 16.0)
            val safeWithout = if (isEv) 0.0 else customCapacityWithoutFilterL.coerceIn(1.2, safeWith)
            return CarOilSpec(
                id = "custom",
                make = customMake.ifBlank { "Custom" },
                model = customModel.ifBlank { "Vehicle" },
                years = "Custom",
                engine = customEngine.ifBlank { if (isEv) "BEV Drive Unit" else "Custom Engine" },
                fuelType = customFuelType,
                capacityWithFilterL = safeWith,
                capacityWithoutFilterL = safeWithout,
                viscosity = customViscosity.ifBlank { if (isEv) "EV Gear Fluid" else "0W-20" },
                specStandard = customSpecStandard.ifBlank { if (isEv) "OEM EV Fluid" else "API SP" },
                normalIntervalKm = customIntervalKm.coerceIn(3_000, if (isEv) 150_000 else 30_000),
                normalIntervalMonths = customIntervalMonths.coerceIn(3, if (isEv) 120 else 24),
                notes = "Custom user-entered specification.",
            )
        }
        return CarOilCapacityCatalog.findById(selectedCarId) ?: CarOilCapacityCatalog.defaultSpec()
    }
}

data class OilSensorProbeResult(
    val oilTempC: Double? = null,
    val oilTempSource: String = "015C",
    val coolantTempC: Double? = null,
    val engineRunTimeSec: Long? = null,
    val minutesSinceClear: Int? = null,
    val minutesWithMil: Int? = null,
    val distanceSinceClearKm: Double? = null,
    val distanceWithMilKm: Double? = null,
    val odometerKm: Double? = null,
    val ambientTempC: Double? = null,
    val fuelLevelPercent: Double? = null,
    val fuelTypeLabel: String? = null,
    val ethanolPercent: Double? = null,
    val hybridBatteryPercent: Double? = null,
    val egtTempC: Double? = null,
    val controlModuleVoltageV: Double? = null,
    val rpm: Double? = null,
    val engineLoadPercent: Double? = null,
    val stftPercent: Double? = null,
    val ltftPercent: Double? = null,
    val barometricKpa: Double? = null,
    val dpfSootLoadPct: Double? = null,
    val dpfAshLoadPct: Double? = null,
    val dpfRegenActive: Boolean = false,
    val dpfDiffPressureKpa: Double? = null,
    val activeOilDtcs: List<String> = emptyList(),
    val criticalOilDtcs: List<String> = emptyList(),
    val misfireDtcs: List<String> = emptyList(),
    val thermostatDtcs: List<String> = emptyList(),
    val dpfDtcs: List<String> = emptyList(),
    val oemOilLifePercent: Double? = null,
    val sourceLabel: String = "Offline / Manual",
    val libSources: List<String> = emptyList(),
    val readTimestampMs: Long = System.currentTimeMillis(),
) {
    val supportedSensorCount: Int
        get() = listOf(
            oilTempC,
            coolantTempC,
            engineRunTimeSec,
            minutesSinceClear,
            distanceSinceClearKm,
            distanceWithMilKm,
            odometerKm,
            ambientTempC,
            fuelLevelPercent,
            fuelTypeLabel,
            ethanolPercent,
            hybridBatteryPercent,
            egtTempC,
            controlModuleVoltageV,
            rpm,
            engineLoadPercent,
            stftPercent,
            ltftPercent,
            dpfSootLoadPct,
            dpfAshLoadPct,
        ).count { it != null }

    val totalProbedCount: Int get() = 20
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
    val matchSource: OilSpecMatchSource,
    val matchDetail: String,
    val fuelProfile: FuelOilScienceProfile,
    val effectiveIntervalKm: Int,
    val effectiveIntervalMonths: Int,
    val kmDrivenSinceChange: Int?,
    val kmRemaining: Int?,
    val daysSinceChange: Int?,
    val daysRemaining: Int?,
    val odometerSource: String,
    val decisionHeadline: String,
    val decisionSummary: String,
    val reasonsToChange: List<OilDecisionPoint>,
    val reasonsToKeep: List<OilDecisionPoint>,
    val unknownChecks: List<String>,
    val factors: List<OilFactorResult>,
    val warnings: List<String>,
    val recommendations: List<String>,
    val refillWithFilterText: String,
    val refillWithoutFilterText: String,
    val caruspexResetGuide: CaruspexServiceGuide? = null,
    val dataSources: List<String> = emptyList(),
) {
    val isEvNoEngineOil: Boolean get() = verdict == OilCheckVerdict.EV_NOT_APPLICABLE
}

/**
 * Mode 01 & verified read-only Mode 22 response parsers for oil-health-related OBD-II PIDs.
 * All methods reject ELM error words and negative 7F responses via ObdPidRegistry.
 */
object OilSensorParsers {
    private fun extractBytes(expectedHeader: String, rawResponse: String): List<Int>? {
        val payload = ObdPidRegistry.extractAllPayloadsAfterHeader(rawResponse, expectedHeader).firstOrNull()
            ?: return null
        if (payload.length < 2) return null
        val count = payload.length / 2
        return (0 until count).mapNotNull { i ->
            payload.substring(i * 2, i * 2 + 2).toIntOrNull(16)
        }
    }

    private fun extractMode01Bytes(expectedPid: Int, rawResponse: String): List<Int>? =
        extractBytes(String.format(Locale.US, "41%02X", expectedPid), rawResponse)

    /** Mode 015C: Engine oil temperature (°C), A - 40. */
    fun parseOilTempC(raw: String): Double? {
        val b = extractMode01Bytes(0x5C, raw) ?: return null
        return (b[0] - 40).toDouble().takeIf { it in -40.0..210.0 }
    }

    /** Ford enhanced read-only Mode 22F45C: Engine oil temp mirror (°C), A - 40. */
    fun parseFordMode22OilTempC(raw: String): Double? {
        val b = extractBytes("62F45C", raw) ?: return null
        return (b[0] - 40).toDouble().takeIf { it in -40.0..210.0 }
    }

    /** Mode 0146: Ambient air temperature (°C), A - 40. */
    fun parseAmbientTempC(raw: String): Double? {
        val b = extractMode01Bytes(0x46, raw) ?: return null
        return (b[0] - 40).toDouble().takeIf { it in -40.0..90.0 }
    }

    /** Mode 011F: Run time since engine start (seconds), 256*A + B. */
    fun parseRunTimeSec(raw: String): Long? {
        val b = extractMode01Bytes(0x1F, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256L) + b[1]).takeIf { it in 0L..65_535L }
    }

    /** Mode 014D: Time run with MIL on (minutes), 256*A + B. */
    fun parseMinutesWithMil(raw: String): Int? {
        val b = extractMode01Bytes(0x4D, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]).takeIf { it in 0..65_535 }
    }

    /** Mode 014E: Time since trouble codes cleared (minutes), 256*A + B. */
    fun parseMinutesSinceClear(raw: String): Int? {
        val b = extractMode01Bytes(0x4E, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]).takeIf { it in 0..65_535 }
    }

    /** Mode 0131: Distance traveled since codes cleared (km), 256*A + B. */
    fun parseDistanceSinceClearKm(raw: String): Double? {
        val b = extractMode01Bytes(0x31, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]).toDouble()
    }

    /** Mode 0121: Distance traveled with MIL on (km), 256*A + B. */
    fun parseDistanceWithMilKm(raw: String): Double? {
        val b = extractMode01Bytes(0x21, raw) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]).toDouble()
    }

    /** Mode 01A6: Odometer (km), (A*2^24 + B*2^16 + C*2^8 + D) / 10. */
    fun parseOdometerKm(raw: String): Double? {
        val b = extractMode01Bytes(0xA6, raw) ?: return null
        if (b.size < 4) return null
        val rawVal = (b[0].toLong() shl 24) or
            (b[1].toLong() shl 16) or
            (b[2].toLong() shl 8) or
            b[3].toLong()
        return (rawVal / 10.0).takeIf { it in 0.0..2_000_000.0 }
    }

    /** Mode 012F: Fuel tank level (%), 100 * A / 255. */
    fun parseFuelLevelPercent(raw: String): Double? {
        val b = extractMode01Bytes(0x2F, raw) ?: return null
        return ((b[0] * 100.0) / 255.0).takeIf { it in 0.0..100.0 }
    }

    /** Mode 0151: Fuel type coding string. */
    fun parseFuelTypeLabel(raw: String): String? = VinAndEcuDecoder.decodeFuelType(raw)

    /** Mode 0152: Ethanol fuel percentage (%), 100 * A / 255. */
    fun parseEthanolPercent(raw: String): Double? {
        val b = extractMode01Bytes(0x52, raw) ?: return null
        return ((b[0] * 100.0) / 255.0).takeIf { it in 0.0..100.0 }
    }

    /** Mode 015B: Hybrid / EV battery pack remaining life (%), 100 * A / 255. */
    fun parseHybridBatteryPercent(raw: String): Double? {
        val b = extractMode01Bytes(0x5B, raw) ?: return null
        return ((b[0] * 100.0) / 255.0).takeIf { it in 0.0..100.0 }
    }

    /** Mode 0178: Exhaust gas temperature Bank 1 Sensor 1 (°C). */
    fun parseEgtTempC(raw: String): Double? {
        val b = extractMode01Bytes(0x78, raw) ?: return null
        if (b.size < 3) return null
        // Byte 0 is sensor-supported bitfield; bytes 1..2 are Sensor 1 when bit 0 set.
        if ((b[0] and 0x01) == 0) return null
        return (((b[1] * 256) + b[2]) / 10.0 - 40.0).takeIf { it in -40.0..1200.0 }
    }

    /** Mode 0142: Control module voltage (V), (256*A + B) / 1000. */
    fun parseControlModuleVoltageV(raw: String): Double? {
        val b = extractMode01Bytes(0x42, raw) ?: return null
        if (b.size < 2) return null
        return (((b[0] * 256) + b[1]) / 1000.0).takeIf { it in 6.0..20.0 }
    }

    /** Mode 0133: Barometric pressure (kPa), A. */
    fun parseBarometricKpa(raw: String): Double? {
        val b = extractMode01Bytes(0x33, raw) ?: return null
        return b[0].toDouble().takeIf { it in 40.0..120.0 }
    }
}

/**
 * Deterministic, research-backed, fuel-aware multi-factor engine oil life & change-decision engine.
 * Synthesizes live OBD-II PIDs, DTC lubrication/thermostat/misfire/DPF clues, DPF soot/regen data,
 * Caruspex service reset guides, driving severity, and fuel-specific oil degradation chemistry.
 * Always explicitly lists BOTH why to change AND why NOT to change yet — plus OBD blind spots.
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
        "P0010", "P0011", "P0012", "P0013", "P0014", "P0016", "P0017", "P0020", "P0021", "P0024", // VVT / sludge
        "P1259", // Honda VTEC oil pressure switch
        "P242F", "P2002", "P2452", "P2453", "P2458", "P2459", "P2463", // DPF oil-ash / regen / soot
        "P0172", "P0175", // Rich condition -> fuel dilution clue
        "P0128", // Thermostat stuck open -> oil never warms up -> moisture/fuel dilution
        "P0300", "P0301", "P0302", "P0303", "P0304", "P0305", "P0306", "P0307", "P0308", // Misfire -> fuel wash
    )

    val MISFIRE_DTCS = setOf("P0300", "P0301", "P0302", "P0303", "P0304", "P0305", "P0306", "P0307", "P0308")
    val THERMOSTAT_DTCS = setOf("P0128")
    val DPF_OIL_DTCS = setOf("P242F", "P2002", "P2452", "P2453", "P2458", "P2459", "P2463")

    fun assess(
        profile: OilServiceProfile,
        probe: OilSensorProbeResult,
        nowMs: Long = System.currentTimeMillis(),
        specOverride: CarOilSpec? = null,
        matchSource: OilSpecMatchSource = if (profile.useCustomCar) OilSpecMatchSource.MANUAL_CUSTOM else OilSpecMatchSource.MANUAL_SELECTION,
        matchDetail: String = "",
        caruspexResetGuide: CaruspexServiceGuide? = null,
        extraDataSources: List<String> = emptyList(),
    ): OilHealthAssessment {
        val spec = specOverride ?: profile.resolveSpec()
        val fuelProfile = OilFuelScienceCatalog.forFuel(spec.fuelType)
        val reasonsToChange = mutableListOf<OilDecisionPoint>()
        val reasonsToKeep = mutableListOf<OilDecisionPoint>()
        val warnings = mutableListOf<String>()
        val recommendations = mutableListOf<String>()
        val factors = mutableListOf<OilFactorResult>()

        val dataSources = buildList {
            add(probe.sourceLabel)
            addAll(probe.libSources)
            addAll(extraDataSources)
            if (caruspexResetGuide != null) add("Caruspex Reset Guide")
        }.distinct()

        // --- Special Path: Battery Electric Vehicles (BEVs) have NO engine oil ---
        if (!spec.fuelType.hasEngineOil) {
            return buildEvAssessment(
                spec = spec,
                profile = profile,
                probe = probe,
                nowMs = nowMs,
                fuelProfile = fuelProfile,
                matchSource = matchSource,
                matchDetail = matchDetail,
                caruspexResetGuide = caruspexResetGuide,
                dataSources = dataSources,
            )
        }

        // Compute fuel-aware effective interval (km & months)
        val condFactor = when (profile.drivingCondition) {
            OilDrivingCondition.HIGHWAY -> 1.05
            OilDrivingCondition.NORMAL -> 1.00
            OilDrivingCondition.CITY_TRAFFIC -> fuelProfile.severeIntervalFactor.coerceAtMost(0.85)
            OilDrivingCondition.SEVERE_HOT_DUSTY -> (fuelProfile.severeIntervalFactor * 0.90).coerceIn(0.60, 0.75)
        }
        // Extra ethanol reduction when live 0152 confirms high alcohol content on non-E85-labeled spec
        val ethanolFactor = when {
            (probe.ethanolPercent ?: 0.0) >= 50.0 && spec.fuelType != OilFuelType.E85 -> 0.70
            (probe.ethanolPercent ?: 0.0) >= 15.0 && spec.fuelType == OilFuelType.PETROL &&
                profile.drivingCondition != OilDrivingCondition.HIGHWAY -> 0.85
            else -> 1.0
        }
        val effectiveIntervalKm = (spec.normalIntervalKm * condFactor * ethanolFactor)
            .roundToInt()
            .coerceAtLeast(3_000)
        val effectiveIntervalMonths = when {
            fuelProfile.timeLimitDominates -> spec.normalIntervalMonths.coerceAtMost(12)
            profile.drivingCondition == OilDrivingCondition.SEVERE_HOT_DUSTY -> (spec.normalIntervalMonths * 0.85).roundToInt().coerceAtLeast(6)
            else -> spec.normalIntervalMonths
        }
        val effectiveIntervalDays = (effectiveIntervalMonths * 30.4).roundToInt().coerceAtLeast(90)

        // 1. Lubrication & Critical Fault Codes (Safety-first!)
        val upperDtcs = (probe.activeOilDtcs + probe.criticalOilDtcs + probe.misfireDtcs + probe.thermostatDtcs + probe.dpfDtcs)
            .map { it.trim().uppercase(Locale.US) }
            .distinct()
        val criticalList = upperDtcs.filter { it in CRITICAL_OIL_DTCS }
        val misfireList = upperDtcs.filter { it in MISFIRE_DTCS }
        val thermostatList = upperDtcs.filter { it in THERMOSTAT_DTCS }
        val dpfList = upperDtcs.filter { it in DPF_OIL_DTCS }
        val otherOilList = upperDtcs.filter { it in RELATED_OIL_DTCS && it !in criticalList && it !in misfireList && it !in thermostatList && it !in dpfList }

        val hasCriticalDtc = criticalList.isNotEmpty()
        var dtcPenalty = 0

        if (hasCriticalDtc) {
            dtcPenalty = 60
            warnings += "Critical lubrication/overheat DTC active: ${criticalList.joinToString(", ")}"
            reasonsToChange += OilDecisionPoint(
                title = "Critical oil pressure/level/overheat fault",
                evidence = "Active ${criticalList.joinToString(", ")} — stop safely & check dipstick immediately before driving.",
                severity = OilDecisionSeverity.CRITICAL,
            )
            recommendations += "Shut engine off safely and inspect dipstick oil level & leaks before restarting."
            factors += OilFactorResult(
                id = "dtc",
                title = "Lubrication Fault Codes",
                status = OilFactorStatus.FAIL,
                measuredValue = criticalList.joinToString(", "),
                detail = "Active critical lubrication or overheat fault. Do not ignore.",
                penaltyPoints = 60,
            )
        } else if (otherOilList.isNotEmpty() || misfireList.isNotEmpty() || thermostatList.isNotEmpty() || dpfList.isNotEmpty()) {
            val allRel = (otherOilList + misfireList + thermostatList + dpfList).distinct()
            dtcPenalty = when {
                dpfList.any { it == "P2463" || it == "P242F" } -> 20
                misfireList.isNotEmpty() || thermostatList.isNotEmpty() -> 14
                else -> 12
            }
            if (dpfList.isNotEmpty()) {
                reasonsToChange += OilDecisionPoint(
                    title = "DPF soot/regen fault (${dpfList.joinToString(", ")})",
                    evidence = "Frequent or blocked regens raise diesel fuel dilution & oil-ash load.",
                    severity = OilDecisionSeverity.HIGH,
                )
            }
            if (misfireList.isNotEmpty()) {
                reasonsToChange += OilDecisionPoint(
                    title = "Active misfire fuel-wash risk (${misfireList.joinToString(", ")})",
                    evidence = "Unburned fuel washes past piston rings into crankcase oil and strips viscosity.",
                    severity = OilDecisionSeverity.HIGH,
                )
            }
            if (thermostatList.isNotEmpty()) {
                reasonsToChange += OilDecisionPoint(
                    title = "Stuck-open thermostat (${thermostatList.joinToString(", ")})",
                    evidence = "Engine runs too cold to boil off water & fuel condensation from the sump.",
                    severity = OilDecisionSeverity.MEDIUM,
                )
            }
            if (otherOilList.isNotEmpty()) {
                reasonsToChange += OilDecisionPoint(
                    title = "Oil/VVT/rich-trim code (${otherOilList.joinToString(", ")})",
                    evidence = "May indicate sludge, worn oil switch, or excess fuel diluting the oil.",
                    severity = OilDecisionSeverity.MEDIUM,
                )
            }
            warnings += "Related fault code(s) affecting oil life: ${allRel.joinToString(", ")}"
            factors += OilFactorResult(
                id = "dtc",
                title = "Lubrication & Combustion DTCs",
                status = OilFactorStatus.WARN,
                measuredValue = allRel.joinToString(", "),
                detail = "Indirect oil-degradation fault(s) active — address root cause alongside oil check.",
                penaltyPoints = dtcPenalty,
            )
        } else {
            reasonsToKeep += OilDecisionPoint(
                title = "Zero oil, VVT, thermostat or misfire DTCs",
                evidence = "ECU reports no lubrication pressure, level, overheat, or fuel-wash codes.",
                severity = OilDecisionSeverity.INFO,
            )
            factors += OilFactorResult(
                id = "dtc",
                title = "Lubrication Fault Codes",
                status = OilFactorStatus.PASS,
                measuredValue = "Clean (0 faults)",
                detail = "No active oil pressure, level, temp, VVT, misfire, thermostat, or DPF-ash faults.",
            )
        }

        // 2. Distance since last change (ECU 01A6 odometer preferred over manual)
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
            when (status) {
                OilFactorStatus.FAIL -> {
                    warnings += "Distance limit reached ($kmDriven / $effectiveIntervalKm km)."
                    reasonsToChange += OilDecisionPoint(
                        title = "Mileage interval exhausted",
                        evidence = String.format(Locale.US, "%,d / %,d km driven (adjusted for %s & %s).", kmDriven, effectiveIntervalKm, profile.drivingCondition.label, spec.fuelType.shortLabel),
                        severity = OilDecisionSeverity.HIGH,
                    )
                }
                OilFactorStatus.WARN -> {
                    reasonsToChange += OilDecisionPoint(
                        title = "Approaching mileage limit",
                        evidence = String.format(Locale.US, "Only %,d km left before %,d km interval.", kmRemaining?.coerceAtLeast(0) ?: 0, effectiveIntervalKm),
                        severity = OilDecisionSeverity.MEDIUM,
                    )
                    recommendations += "Schedule oil service within the next ${kmRemaining?.coerceAtLeast(0)} km."
                }
                else -> {
                    reasonsToKeep += OilDecisionPoint(
                        title = "Plenty of mileage life remaining",
                        evidence = String.format(Locale.US, "Only %,d / %,d km used (%,d km left).", kmDriven, effectiveIntervalKm, kmRemaining?.coerceAtLeast(0) ?: 0),
                    )
                }
            }
            factors += OilFactorResult(
                id = "distance",
                title = "Distance Since Last Change",
                status = status,
                measuredValue = String.format(Locale.US, "%,d / %,d km", kmDriven, effectiveIntervalKm),
                detail = "Adjusted for ${profile.drivingCondition.label} & ${spec.fuelType.shortLabel}. Source: $odometerSource.",
            )
        } else {
            factors += OilFactorResult(
                id = "distance",
                title = "Distance Since Last Change",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "Enter odometer",
                detail = "Enter last-change & current km (or connect a car supporting PID 01A6) for exact distance remaining.",
            )
        }

        // 3. Time / Calendar Age since last change (critical for HEV/PHEV/E85!)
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
            when (status) {
                OilFactorStatus.FAIL -> {
                    val ageNote = if (fuelProfile.timeLimitDominates) {
                        "Time limit dominates on ${spec.fuelType.shortLabel} due to condensation & acid buildup."
                    } else {
                        "Calendar oxidation & moisture limit reached even if mileage looks low."
                    }
                    warnings += "Oil age limit reached (${String.format(Locale.US, "%.1f", months)} / $effectiveIntervalMonths mo)."
                    reasonsToChange += OilDecisionPoint(
                        title = "Oil age limit reached (${String.format(Locale.US, "%.1f", months)} mo)",
                        evidence = ageNote,
                        severity = OilDecisionSeverity.HIGH,
                    )
                }
                OilFactorStatus.WARN -> {
                    reasonsToChange += OilDecisionPoint(
                        title = "Approaching calendar limit",
                        evidence = "${daysRemaining?.coerceAtLeast(0)} days left out of $effectiveIntervalMonths mo (${spec.fuelType.shortLabel}).",
                        severity = OilDecisionSeverity.MEDIUM,
                    )
                }
                else -> {
                    reasonsToKeep += OilDecisionPoint(
                        title = "Oil age is fresh (${String.format(Locale.US, "%.1f", months)} / $effectiveIntervalMonths mo)",
                        evidence = "${daysRemaining?.coerceAtLeast(0)} days remaining before oxidation/moisture time cap.",
                    )
                }
            }
            factors += OilFactorResult(
                id = "age",
                title = "Oil Age (Months)",
                status = status,
                measuredValue = String.format(Locale.US, "%.1f / %d mo", months, effectiveIntervalMonths),
                detail = if (fuelProfile.timeLimitDominates) {
                    "Calendar cap strictly dominates on ${spec.fuelType.shortLabel} (cold starts trap water & fuel)."
                } else {
                    "Even low-mileage oil oxidizes and absorbs moisture over time."
                },
            )
        } else {
            factors += OilFactorResult(
                id = "age",
                title = "Oil Age (Months)",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "Set change date",
                detail = "Set your last oil change date to track oxidation & condensation age.",
            )
        }

        // 4. OEM Oil Life % (when supplied by vehicle)
        val safeOemOilLife = probe.oemOilLifePercent?.takeIf { it.isFinite() }
        if (safeOemOilLife != null) {
            val left = safeOemOilLife.roundToInt().coerceIn(0, 100)
            val status = when {
                left <= 10 -> OilFactorStatus.FAIL
                left <= 25 -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            if (status != OilFactorStatus.PASS) {
                reasonsToChange += OilDecisionPoint(
                    title = "ECU Oil Life Monitor low ($left%)",
                    evidence = "Vehicle's own PCM algorithm factors revs, temps, cold starts & load.",
                    severity = if (status == OilFactorStatus.FAIL) OilDecisionSeverity.HIGH else OilDecisionSeverity.MEDIUM,
                )
            } else {
                reasonsToKeep += OilDecisionPoint(
                    title = "ECU Oil Life Monitor healthy ($left%)",
                    evidence = "Manufacturer algorithm still shows ample remaining additive life.",
                )
            }
            factors += OilFactorResult(
                id = "oem_olm",
                title = "OEM Oil Life Monitor",
                status = status,
                measuredValue = "$left%",
                detail = "Direct reading reported by vehicle ECU.",
            )
        }

        // 5. Live Engine Oil Temperature (015C or verified Ford 22F45C)
        var sensorPenalty = 0
        val oilTemp = probe.oilTempC
        val coolant = probe.coolantTempC
        val runTime = probe.engineRunTimeSec
        if (oilTemp != null) {
            val isColdTrap = coolant != null && coolant >= 80.0 && (runTime ?: 0L) >= 600L && oilTemp < 70.0
            val status = when {
                oilTemp >= 125.0 -> OilFactorStatus.FAIL
                oilTemp >= 115.0 || isColdTrap -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            val penalty = when {
                oilTemp >= 125.0 -> 20
                oilTemp >= 115.0 -> 10
                isColdTrap -> 6
                else -> 0
            }
            sensorPenalty += penalty
            when {
                oilTemp >= 125.0 -> {
                    warnings += "Live oil temp is very high (${oilTemp.roundToInt()}°C) — accelerated oxidation."
                    reasonsToChange += OilDecisionPoint(
                        title = "Severe oil overheating (${oilTemp.roundToInt()}°C)",
                        evidence = "Sustained >125°C rapidly breaks down viscosity modifiers & causes varnish.",
                        severity = OilDecisionSeverity.HIGH,
                    )
                }
                oilTemp >= 115.0 -> reasonsToChange += OilDecisionPoint(
                    title = "Elevated oil temperature (${oilTemp.roundToInt()}°C)",
                    evidence = "Running warm (>115°C) speeds up thermal aging; check coolant & oil level.",
                    severity = OilDecisionSeverity.MEDIUM,
                )
                isColdTrap -> reasonsToChange += OilDecisionPoint(
                    title = "Oil staying too cool (${oilTemp.roundToInt()}°C)",
                    evidence = "Below 70°C after 10+ min warm coolant — condensation & fuel stay trapped.",
                    severity = OilDecisionSeverity.MEDIUM,
                )
                else -> reasonsToKeep += OilDecisionPoint(
                    title = "Oil temperature normal (${oilTemp.roundToInt()}°C)",
                    evidence = "Optimal range reduces oxidation without moisture buildup (${probe.oilTempSource}).",
                )
            }
            factors += OilFactorResult(
                id = "oil_temp",
                title = "Oil Temperature (${probe.oilTempSource})",
                status = status,
                measuredValue = String.format(Locale.US, "%.0f °C", oilTemp),
                detail = when {
                    oilTemp >= 125.0 -> "Severe thermal breakdown (>125°C). Shorten change interval."
                    oilTemp >= 115.0 -> "Elevated oil heat (>115°C). Check cooling & level."
                    isColdTrap -> "Cool oil (<70°C) while warm coolant ran 10+ min — condensation risk."
                    else -> "Healthy operating oil temperature."
                },
                penaltyPoints = penalty,
            )
        } else {
            factors += OilFactorResult(
                id = "oil_temp",
                title = "Oil Temperature (015C)",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "Unsupported by ECU",
                detail = "Estimated from coolant temperature, ambient heat, and run time instead.",
            )
        }

        // 6. Oil vs Coolant Thermal Delta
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
            if (status == OilFactorStatus.FAIL) {
                reasonsToChange += OilDecisionPoint(
                    title = "Large oil-to-coolant gap (${String.format(Locale.US, "%+.0f °C", delta)})",
                    evidence = "Oil running far hotter than coolant signals thinning oil, heavy load, or low level.",
                    severity = OilDecisionSeverity.MEDIUM,
                )
            }
            factors += OilFactorResult(
                id = "thermal_delta",
                title = "Oil − Coolant Delta",
                status = status,
                measuredValue = String.format(Locale.US, "%+.0f °C", delta),
                detail = when (status) {
                    OilFactorStatus.FAIL -> "Oil running far hotter than coolant — check level & thinning."
                    OilFactorStatus.WARN -> "Moderate thermal gap — monitor under load."
                    else -> "Normal thermal balance between oil and coolant."
                },
                penaltyPoints = penalty,
            )
        }

        // 7. Fuel Dilution Clue (STFT / LTFT + Diesel DPF / E85 sensitivity)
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
            when (status) {
                OilFactorStatus.FAIL -> {
                    warnings += "Rich fuel trim ($label ${String.format(Locale.US, "%+.1f%%", trimValue)}) raises oil fuel-dilution risk."
                    reasonsToChange += OilDecisionPoint(
                        title = "Strong rich fuel trim ($label ${String.format(Locale.US, "%+.1f%%", trimValue)})",
                        evidence = "Excess fuel can wash cylinder walls and dilute engine oil viscosity.",
                        severity = OilDecisionSeverity.HIGH,
                    )
                }
                OilFactorStatus.WARN -> reasonsToChange += OilDecisionPoint(
                    title = "Slightly rich running ($label ${String.format(Locale.US, "%+.1f%%", trimValue)})",
                    evidence = "Monitor dipstick for rising level or petrol/diesel smell.",
                    severity = OilDecisionSeverity.MEDIUM,
                )
                else -> {
                    val isSlightlyLean = trimValue >= 8.0
                    reasonsToKeep += OilDecisionPoint(
                        title = if (isSlightlyLean) {
                            "No rich fuel-dilution clue ($label ${String.format(Locale.US, "%+.1f%%", trimValue)})"
                        } else {
                            "Balanced fuel trims ($label ${String.format(Locale.US, "%+.1f%%", trimValue)})"
                        },
                        evidence = if (isSlightlyLean) {
                            "Mixture is slightly lean rather than rich — low fuel-wash dilution risk (check lean trim separately)."
                        } else {
                            "Low fuel-dilution stress detected on the ECU air-fuel mixture."
                        },
                    )
                }
            }
            factors += OilFactorResult(
                id = "fuel_trim",
                title = "Fuel Dilution Clue ($label)",
                status = status,
                measuredValue = String.format(Locale.US, "%+.1f%%", trimValue),
                detail = when (status) {
                    OilFactorStatus.FAIL -> "Strong negative trim indicates excess fuel — check dipstick smell."
                    OilFactorStatus.WARN -> "Slightly rich running; monitor oil level for creeping rise."
                    else -> if (trimValue >= 8.0) {
                        "Slightly lean trim — low raw-fuel dilution risk (check vacuum/intake if >+10%)."
                    } else {
                        "Balanced fuel mixture; low fuel-dilution risk."
                    }
                },
                penaltyPoints = penalty,
            )
        } else {
            factors += OilFactorResult(
                id = "fuel_trim",
                title = "Fuel Dilution Clue (Trims)",
                status = OilFactorStatus.UNAVAILABLE,
                measuredValue = "N/A",
                detail = "Connect to ECU for live STFT/LTFT screening.",
            )
        }

        // 8. Live Ethanol % (Mode 0152) — huge for E20/E85 flex-fuel!
        val ethPct = probe.ethanolPercent
        if (ethPct != null) {
            val status = when {
                ethPct >= 50.0 -> OilFactorStatus.WARN
                ethPct >= 15.0 && profile.drivingCondition == OilDrivingCondition.CITY_TRAFFIC -> OilFactorStatus.WARN
                else -> OilFactorStatus.PASS
            }
            val penalty = if (ethPct >= 50.0) 8 else if (ethPct >= 15.0 && profile.drivingCondition == OilDrivingCondition.CITY_TRAFFIC) 4 else 0
            sensorPenalty += penalty
            if (ethPct >= 50.0) {
                reasonsToChange += OilDecisionPoint(
                    title = "High ethanol blend detected (${ethPct.roundToInt()}%)",
                    evidence = "High ethanol accelerates moisture absorption, acid formation & fuel dilution (~30% shorter interval).",
                    severity = OilDecisionSeverity.MEDIUM,
                )
            } else if (ethPct >= 15.0) {
                reasonsToKeep += OilDecisionPoint(
                    title = "Moderate E20-range blend (${ethPct.roundToInt()}%)",
                    evidence = "BS6 Ph-2 engines handle E20 well on warm trips; take a 20–30 km highway drive weekly.",
                )
            }
            factors += OilFactorResult(
                id = "ethanol",
                title = "Ethanol Content (0152)",
                status = status,
                measuredValue = "${ethPct.roundToInt()}%",
                detail = if (ethPct >= 50.0) {
                    "High-ethanol flex fuel — shorten interval ~30% and use corrosion-inhibited synthetic."
                } else {
                    "Low/moderate ethanol blend; avoid frequent cold short trips to prevent condensation."
                },
                penaltyPoints = penalty,
            )
        }

        // 9. Diesel DPF Soot / Ash / Active Regen Dilution Check (huge for CRDi/mHawk/TDI/BS6!)
        if (spec.fuelType.isCompressionIgnition || probe.dpfSootLoadPct != null || probe.dpfAshLoadPct != null) {
            val soot = probe.dpfSootLoadPct
            val ash = probe.dpfAshLoadPct
            val regen = probe.dpfRegenActive || (probe.egtTempC ?: 0.0) >= 560.0
            when {
                soot != null || ash != null || regen -> {
                    val highSoot = (soot ?: 0.0) >= 75.0
                    val highAsh = (ash ?: 0.0) >= 70.0
                    val status = when {
                        highSoot || highAsh -> OilFactorStatus.FAIL
                        (soot ?: 0.0) >= 50.0 || regen -> OilFactorStatus.WARN
                        else -> OilFactorStatus.PASS
                    }
                    val penalty = when {
                        highSoot -> 12
                        highAsh -> 8
                        regen -> 4
                        else -> 0
                    }
                    sensorPenalty += penalty
                    if (highSoot) {
                        reasonsToChange += OilDecisionPoint(
                            title = "High DPF soot load (${soot?.roundToInt()}%)",
                            evidence = "Repeated regenerations inject extra diesel that dilutes crankcase oil.",
                            severity = OilDecisionSeverity.HIGH,
                        )
                    } else if (regen) {
                        recommendations += "Active DPF regen detected — finish driving until complete so unburned diesel does not dilute the oil."
                    } else if (soot != null && soot < 50.0) {
                        reasonsToKeep += OilDecisionPoint(
                            title = "DPF soot healthy (${soot.roundToInt()}%)",
                            evidence = "Low regen pressure minimizes diesel fuel-dilution stress on the oil.",
                        )
                    }
                    if (highAsh) {
                        warnings += "High DPF ash (${ash?.roundToInt()}%) — strictly use ACEA C2/C3 Low-SAPS oil only."
                    }
                    val measured = buildString {
                        soot?.let { append("Soot ${it.roundToInt()}%") }
                        if (soot != null && ash != null) append(" · ")
                        ash?.let { append("Ash ${it.roundToInt()}%") }
                        if (regen) append(if (isNotEmpty()) " · REGEN" else "REGEN ACTIVE")
                    }.ifBlank { "Monitoring" }
                    factors += OilFactorResult(
                        id = "dpf_oil",
                        title = "Diesel DPF / Regen Dilution",
                        status = status,
                        measuredValue = measured,
                        detail = "Use Low/Mid-SAPS ACEA C2/C3 oil; aborted regens accelerate oil fuel dilution.",
                        penaltyPoints = penalty,
                    )
                }
                spec.fuelType.isCompressionIgnition -> {
                    factors += OilFactorResult(
                        id = "dpf_oil",
                        title = "Diesel DPF / Regen Dilution",
                        status = OilFactorStatus.UNAVAILABLE,
                        measuredValue = "Run DPF Scan",
                        detail = "Open DPF Monitor or tap Auto-Fetch while connected to include soot/ash load.",
                    )
                }
            }
        }

        // 10. Cooling & Ambient Heat Stress + Control Voltage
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
            if (highCoolant) {
                reasonsToChange += OilDecisionPoint(
                    title = "Engine coolant running hot (${coolant?.roundToInt()}°C)",
                    evidence = "Overheating accelerates oil varnish, oxidation & head-gasket risks.",
                    severity = OilDecisionSeverity.HIGH,
                )
            } else if (coolant != null && coolant in 78.0..99.0 && !hotAmbient) {
                reasonsToKeep += OilDecisionPoint(
                    title = "Cooling & ambient temps steady (${coolant.roundToInt()}°C)",
                    evidence = "Normal operating window keeps thermal oil degradation low.",
                )
            }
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
                    highCoolant -> "Overheating coolant accelerates oil varnish and thinning."
                    hotAmbient -> "High ambient heat (≥38°C) speeds up oxidation."
                    else -> "Coolant and ambient temperatures within healthy range."
                },
                penaltyPoints = penalty,
            )
        }

        // 11. Run-Time / Short-Trip Moisture + Engine-Hours Proxy (011F / 014E)
        if (runTime != null) {
            val minutes = runTime / 60
            val isShortCool = minutes < 10 && (coolant ?: 0.0) < 75.0
            if (isShortCool && spec.fuelType.isHybridIce) {
                reasonsToChange += OilDecisionPoint(
                    title = "Cold short-trip moisture (${spec.fuelType.shortLabel})",
                    evidence = "Hybrid ICE ran ${minutes}m below 75°C — take a 20–30 km highway drive to evaporate water.",
                    severity = OilDecisionSeverity.INFO,
                )
            }
            val hoursText = probe.minutesSinceClear?.let { " · ${it / 60}h since reset" }.orEmpty()
            factors += OilFactorResult(
                id = "runtime",
                title = "Trip Run Time (011F/014E)",
                status = if (isShortCool) OilFactorStatus.WARN else OilFactorStatus.PASS,
                measuredValue = "${minutes}m ${runTime % 60}s$hoursText",
                detail = if (isShortCool) {
                    "Short/cold trip. Repeated trips under 10 min trap moisture & fuel in oil."
                } else {
                    "Long enough to warm oil and boil off light condensation."
                },
            )
        }

        // 12. EGT / Thermal Load (0178) & System Voltage (0142)
        if (probe.egtTempC != null) {
            val hotEgt = probe.egtTempC >= 820.0
            factors += OilFactorResult(
                id = "egt",
                title = "Exhaust Gas Temp (0178)",
                status = if (hotEgt) OilFactorStatus.WARN else OilFactorStatus.PASS,
                measuredValue = "${probe.egtTempC.roundToInt()} °C",
                detail = if (probe.egtTempC >= 560.0 && spec.fuelType.isCompressionIgnition) {
                    "Elevated EGT — active or recent DPF regeneration heat detected."
                } else if (hotEgt) {
                    "High exhaust heat stresses turbo bearings & oil cooling."
                } else {
                    "Exhaust thermal load within normal limits."
                },
            )
        }

        // 13. Fuel-Specific Advisory Notes (especially CNG/LPG clear-oil trap & Diesel black-oil trap!)
        if (spec.fuelType.isGaseousBiFuel) {
            reasonsToKeep += OilDecisionPoint(
                title = "${spec.fuelType.shortLabel} burns clean (low soot)",
                evidence = "Clear/honey oil color is normal on ${spec.fuelType.shortLabel}, but STILL obey km/month cap due to nitration & TBN depletion.",
            )
        }
        if (spec.fuelType.isCompressionIgnition) {
            recommendations += "Do NOT change diesel oil purely because it looks black — soot suspension turns fresh diesel oil dark within 300–500 km."
        }
        if (matchSource == OilSpecMatchSource.ECU_ESTIMATE || matchSource == OilSpecMatchSource.CATALOG_DEFAULT) {
            recommendations += "Verify exact refill quantity (${spec.formatQuantityWithFilter()}) in your owner's manual or dipstick — current spec is ${matchSource.badge.lowercase(Locale.US)}."
        }

        // Honest blind spots standard OBD-II cannot measure
        val unknownChecks = listOf(
            "Exact dipstick oil level (minimum / maximum mark) & leaks",
            "Physical viscosity / fuel-smell / coolant milkiness (head-gasket emulsion)",
            "Metal shavings or soot/TBN lab chemistry (requires oil lab analysis)",
            "Whether previous owner actually replaced oil filter & grade correctly",
        )

        // Compute remaining oil life (0..100%)
        val baseUsedPct = listOfNotNull(
            lifeUsedByKm,
            lifeUsedByAge,
            probe.oemOilLifePercent?.takeIf { it.isFinite() }?.let { (100.0 - it).coerceIn(0.0, 100.0) },
        ).maxOrNull()

        val rawRemaining = if (baseUsedPct != null) {
            (100.0 - baseUsedPct - sensorPenalty - dtcPenalty)
        } else {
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
            warnings += "Estimated oil life is exhausted (${remainingPercent}% remaining)."
        }

        // If user hasn't entered odometer/date AND everything else passed, keep expectations honest
        if (kmDriven == null && daysSince == null) {
            reasonsToKeep += OilDecisionPoint(
                title = "No live sensor alarm triggered",
                evidence = "Live OBD sensors show no severe stress — add odometer & last-change date for full certainty.",
            )
        }

        val decisionHeadline = when (verdict) {
            OilCheckVerdict.CRITICAL_STOP -> "STOP & CHECK OIL NOW"
            OilCheckVerdict.CHANGE_NEEDED -> "YES — Change Engine Oil"
            OilCheckVerdict.SOON -> "PLAN CHANGE SOON ($remainingPercent% left)"
            OilCheckVerdict.GOOD -> "NO — Keep Current Oil ($remainingPercent% left)"
            OilCheckVerdict.EV_NOT_APPLICABLE -> "NO ENGINE OIL (EV)"
        }
        val decisionSummary = when (verdict) {
            OilCheckVerdict.CRITICAL_STOP -> "${reasonsToChange.count { it.severity == OilDecisionSeverity.CRITICAL }} critical warning(s) active. Verify dipstick level & leaks before driving."
            OilCheckVerdict.CHANGE_NEEDED -> "${reasonsToChange.size} reason(s) say change now vs ${reasonsToKeep.size} healthy check(s). Use ${spec.viscosity} (${spec.specStandard})."
            OilCheckVerdict.SOON -> "Still safe briefly, but ${reasonsToChange.size} factor(s) are approaching limits — book oil + filter soon."
            OilCheckVerdict.GOOD -> "${reasonsToKeep.size} check(s) support keeping your current oil. Changing early would waste good ${spec.viscosity} oil."
            OilCheckVerdict.EV_NOT_APPLICABLE -> "This vehicle is electric — no motor oil change needed."
        }

        recommendations += "Refill spec: ${spec.formatQuantityWithFilter()} of ${spec.viscosity} (${spec.specStandard}) with a new oil filter."
        recommendations += "Confirm final oil level on the physical dipstick or vehicle menu on flat ground (between MIN and MAX — never overfill)."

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
            matchSource = matchSource,
            matchDetail = matchDetail.ifBlank { matchSource.description },
            fuelProfile = fuelProfile,
            effectiveIntervalKm = effectiveIntervalKm,
            effectiveIntervalMonths = effectiveIntervalMonths,
            kmDrivenSinceChange = kmDriven,
            kmRemaining = kmRemaining,
            daysSinceChange = daysSince,
            daysRemaining = daysRemaining,
            odometerSource = odometerSource,
            decisionHeadline = decisionHeadline,
            decisionSummary = decisionSummary,
            reasonsToChange = reasonsToChange.distinctBy { it.title },
            reasonsToKeep = reasonsToKeep.distinctBy { it.title },
            unknownChecks = unknownChecks,
            factors = factors,
            warnings = warnings.distinct(),
            recommendations = recommendations.distinct(),
            refillWithFilterText = spec.formatQuantityWithFilter(),
            refillWithoutFilterText = spec.formatQuantityWithoutFilter(),
            caruspexResetGuide = caruspexResetGuide,
            dataSources = dataSources,
        )
    }

    private fun buildEvAssessment(
        spec: CarOilSpec,
        profile: OilServiceProfile,
        probe: OilSensorProbeResult,
        nowMs: Long,
        fuelProfile: FuelOilScienceProfile,
        matchSource: OilSpecMatchSource,
        matchDetail: String,
        caruspexResetGuide: CaruspexServiceGuide?,
        dataSources: List<String>,
    ): OilHealthAssessment {
        val currentOdo = probe.odometerKm?.roundToInt()?.takeIf { it > 0 } ?: profile.currentOdometerKm.takeIf { it > 0 }
        val gearIntervalKm = spec.normalIntervalKm.coerceAtLeast(50_000)
        val kmRemaining = currentOdo?.let { gearIntervalKm - (it % gearIntervalKm) }
        val daysSince = if (profile.lastChangeDateMs > 0L && nowMs >= profile.lastChangeDateMs) {
            ((nowMs - profile.lastChangeDateMs) / 86_400_000L).toInt()
        } else null
        val reasonsToKeep = listOf(
            OilDecisionPoint(
                title = "No internal combustion engine or oil sump",
                evidence = "BEVs produce zero combustion soot, zero fuel dilution, and zero blow-by acids.",
            ),
            OilDecisionPoint(
                title = "No oil filter or dipstick required",
                evidence = "Do NOT pay for an engine oil change service on ${spec.make} ${spec.model}.",
            ),
        )
        val reasonsToChange = buildList {
            if (currentOdo != null && currentOdo >= gearIntervalKm) {
                add(
                    OilDecisionPoint(
                        title = "Check reduction-gear / transaxle fluid",
                        evidence = String.format(Locale.US, "Odometer %,d km exceeds %,d km EV gear-fluid check window.", currentOdo, gearIntervalKm),
                        severity = OilDecisionSeverity.MEDIUM,
                    ),
                )
            }
        }
        val factors = buildList {
            add(
                OilFactorResult(
                    id = "ev_no_oil",
                    title = "Engine Oil Requirement",
                    status = OilFactorStatus.PASS,
                    measuredValue = "NONE (BEV)",
                    detail = "Battery electric drive uses reduction gear fluid (~1.0–2.6 L), NOT motor oil.",
                ),
            )
            probe.hybridBatteryPercent?.let { soc ->
                add(
                    OilFactorResult(
                        id = "ev_soc",
                        title = "HV Battery SOC (015B)",
                        status = if (soc < 15.0) OilFactorStatus.WARN else OilFactorStatus.PASS,
                        measuredValue = "${soc.roundToInt()}%",
                        detail = "Check Battery/HV tab & thermal coolant instead of engine oil.",
                    ),
                )
            }
            probe.coolantTempC?.let { temp ->
                add(
                    OilFactorResult(
                        id = "ev_coolant",
                        title = "EV Coolant Temp",
                        status = if (temp >= 65.0) OilFactorStatus.WARN else OilFactorStatus.PASS,
                        measuredValue = "${temp.roundToInt()} °C",
                        detail = "Monitor HV pack/inverter coolant level every 20,000–30,000 km.",
                    ),
                )
            }
        }
        return OilHealthAssessment(
            verdict = OilCheckVerdict.EV_NOT_APPLICABLE,
            remainingLifePercent = 100,
            confidenceLabel = if (matchSource == OilSpecMatchSource.LIVE_VIN_CARUSPEX || matchSource == OilSpecMatchSource.CONNECTED_PROFILE) "HIGH" else "MEDIUM",
            spec = spec,
            matchSource = matchSource,
            matchDetail = matchDetail.ifBlank { matchSource.description },
            fuelProfile = fuelProfile,
            effectiveIntervalKm = gearIntervalKm,
            effectiveIntervalMonths = spec.normalIntervalMonths,
            kmDrivenSinceChange = currentOdo,
            kmRemaining = kmRemaining,
            daysSinceChange = daysSince,
            daysRemaining = null,
            odometerSource = if (probe.odometerKm != null && probe.odometerKm > 0) "ECU Odometer (01A6)" else if (profile.currentOdometerKm > 0) "Manual Odometer" else "Not set",
            decisionHeadline = "NO ENGINE OIL NEEDED (BEV)",
            decisionSummary = "Electric vehicles have no engine oil or filter. Check reduction-gear fluid every ${String.format(Locale.US, "%,d", gearIntervalKm)} km & HV coolant instead.",
            reasonsToChange = reasonsToChange,
            reasonsToKeep = reasonsToKeep,
            unknownChecks = listOf(
                "Reduction gearbox fluid level & magnetic plug wear debris",
                "HV battery & inverter coolant reservoir level / conductivity",
                "Brake fluid moisture (regenerative braking ages brake fluid quietly)",
            ),
            factors = factors,
            warnings = emptyList(),
            recommendations = listOf(
                "Skip engine oil changes — there is no ICE crankcase.",
                "Inspect reduction gear fluid (${spec.viscosity}) around ${String.format(Locale.US, "%,d", gearIntervalKm)} km.",
                "Check HV thermal coolant, brake fluid & cabin air filter periodically.",
            ),
            refillWithFilterText = "None (BEV)",
            refillWithoutFilterText = "Gear Fluid Only",
            caruspexResetGuide = caruspexResetGuide,
            dataSources = dataSources,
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
                customIntervalKm = decoded.customIntervalKm.coerceIn(3_000, 150_000),
                customIntervalMonths = decoded.customIntervalMonths.coerceIn(3, 120),
                lastChangeOdometerKm = decoded.lastChangeOdometerKm.coerceAtLeast(0),
                currentOdometerKm = decoded.currentOdometerKm.coerceAtLeast(0),
                lastChangeDateMs = decoded.lastChangeDateMs.coerceAtLeast(0L),
                totalSensorChecks = decoded.totalSensorChecks.coerceAtLeast(0),
            )
        }.getOrDefault(OilServiceProfile())
    }
}
