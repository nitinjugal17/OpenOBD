package com.example.openobd.domain.obd

import com.example.openobd.domain.bridge.VehicleMakeNormalizer
import com.example.openobd.domain.caruspex.CaruspexVinDecodeResult
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obdb.ObdbCatalogEntry
import com.example.openobd.domain.oil.OilFuelType
import com.example.openobd.domain.opendbc.DbcIndexEntry
import com.example.openobd.domain.opendbc.OpendbcFingerprintMatch
import com.example.openobd.domain.tpms.TpmsFuelType
import java.util.Locale

/**
 * Single unified fuel / powertrain taxonomy used across OBD decoding, Fuel Economy,
 * Dyno/WHP, EGT, Anomaly Detection, Oil Health, TPMS, DPF, One-Click Diagnosis,
 * Vehicle 360°, OBDb, Caruspex, and OpenDBC matching.
 */
enum class DetectedFuelType(
    val label: String,
    val shortBadge: String,
    val stoichAfr: Double,
    val densityGramsPerLiter: Double,
    val flowUnitMetric: String,
    val econUnitMetric: String,
    val isCompressionIgnition: Boolean,
    val isElectricDrive: Boolean,
    val isSparkIgnition: Boolean,
    val isHybrid: Boolean,
    val isBiFuel: Boolean,
    val recommendedRedlineRpm: Int,
    val coolantOverheatC: Double,
    val thermostatMinWarmC: Double,
    val thermostatWarmupMin: Long,
    val fuelTrimLimitPct: Double,
    val chargingMinV: Double,
    val chargingMaxV: Double,
) {
    UNKNOWN("Unknown / Detecting", "AUTO", 14.7, 745.0, "L/h", "L/100km", false, false, true, false, false, 6500, 105.0, 65.0, 8L, 15.0, 13.0, 15.0),
    PETROL("Petrol (Gasoline)", "PETROL", 14.7, 745.0, "L/h", "L/100km", false, false, true, false, false, 6500, 105.0, 65.0, 8L, 15.0, 13.2, 14.9),
    TURBO_PETROL("Turbo Petrol", "TURBO", 14.7, 745.0, "L/h", "L/100km", false, false, true, false, false, 6500, 106.0, 65.0, 8L, 15.0, 13.0, 15.0),
    DIESEL("Diesel (CRDi / CI)", "DIESEL", 14.5, 835.0, "L/h", "L/100km", true, false, false, false, false, 4800, 108.0, 58.0, 12L, 20.0, 13.0, 15.0),
    // CNG uses mass basis (1000.0 g/kg) so FuelEconomyEngine outputs kg/h and kg/100km consistently.
    CNG("CNG / Bi-Fuel", "CNG", 17.2, 1000.0, "kg/h", "kg/100km", false, false, true, false, true, 6200, 106.0, 65.0, 8L, 18.0, 13.2, 14.9),
    LPG("LPG / Bi-Fuel", "LPG", 15.5, 510.0, "L/h", "L/100km", false, false, true, false, true, 6200, 106.0, 65.0, 8L, 18.0, 13.2, 14.9),
    E85("Ethanol / Flex (E85)", "E85", 9.8, 785.0, "L/h", "L/100km", false, false, true, false, true, 6500, 105.0, 65.0, 8L, 18.0, 13.2, 14.9),
    HYBRID_PETROL("Hybrid (Petrol)", "HYBRID", 14.7, 745.0, "L/h", "L/100km", false, true, true, true, false, 6000, 105.0, 55.0, 14L, 15.0, 12.6, 15.2),
    HYBRID_DIESEL("Hybrid (Diesel)", "D-HYB", 14.5, 835.0, "L/h", "L/100km", true, true, false, true, false, 4600, 108.0, 55.0, 14L, 20.0, 12.6, 15.2),
    PHEV("Plug-in Hybrid (PHEV)", "PHEV", 14.7, 745.0, "L/h", "L/100km", false, true, true, true, false, 6000, 105.0, 55.0, 15L, 15.0, 12.6, 15.2),
    EV("Electric (BEV)", "EV", 0.0, 0.0, "kW", "kWh/100km", false, true, false, false, false, 0, 65.0, 0.0, 0L, 999.0, 12.6, 15.2),
    ;

    val isDpfRelevant: Boolean get() = this == DIESEL || this == HYBRID_DIESEL
    val isGasTrimRelevant: Boolean get() = this == CNG || this == LPG
    val isSparkCheckRelevant: Boolean get() = isSparkIgnition && this != EV
    val isHighVoltageRelevant: Boolean get() = isElectricDrive || isHybrid
    val isIceFuelFlowRelevant: Boolean get() = this != EV
    val fuelDensityKgPerL: Double get() = densityGramsPerLiter / 1000.0

    fun toPowerFuelProfile(): PowerFuelProfile = when (this) {
        DIESEL, HYBRID_DIESEL -> PowerFuelProfile.DIESEL
        TURBO_PETROL -> PowerFuelProfile.TURBO_PETROL
        E85 -> PowerFuelProfile.E85
        else -> PowerFuelProfile.GASOLINE
    }

    fun toEgtFuelType(): EgtFuelType = when (this) {
        DIESEL, HYBRID_DIESEL -> EgtFuelType.DIESEL
        E85 -> EgtFuelType.E85
        LPG, CNG -> EgtFuelType.LPG
        else -> EgtFuelType.GASOLINE
    }

    fun toOilFuelType(): OilFuelType = when (this) {
        DIESEL -> OilFuelType.DIESEL
        HYBRID_DIESEL -> OilFuelType.HYBRID_DIESEL
        TURBO_PETROL -> OilFuelType.TURBO_PETROL
        HYBRID_PETROL -> OilFuelType.HYBRID
        PHEV -> OilFuelType.PHEV
        CNG -> OilFuelType.CNG
        LPG -> OilFuelType.LPG
        E85 -> OilFuelType.E85
        EV -> OilFuelType.EV
        PETROL, UNKNOWN -> OilFuelType.PETROL
    }

    fun toTpmsFuelType(): TpmsFuelType = when (this) {
        DIESEL, HYBRID_DIESEL -> TpmsFuelType.DIESEL
        E85 -> TpmsFuelType.E85
        HYBRID_PETROL, PHEV -> TpmsFuelType.HYBRID
        EV -> TpmsFuelType.EV
        else -> TpmsFuelType.GASOLINE
    }

    fun hintTokens(): Set<String> = when (this) {
        DIESEL -> setOf("diesel", "tdi", "crdi", "ddis", "dtec", "mhawk", "kryotec")
        HYBRID_PETROL, HYBRID_DIESEL -> setOf("hybrid", "hev", "prius", "ehev")
        PHEV -> setOf("phev", "plug", "prime", "clarity", "e-tron")
        EV -> setOf("bev", "electric", "leaf", "tesla", "ioniq", "ev6", "bolt", "id4")
        CNG -> setOf("cng", "scng", "icng")
        LPG -> setOf("lpg")
        E85 -> setOf("e85", "flex", "ethanol")
        else -> emptySet()
    }

    fun recommendedChecks(): List<String> = when (this) {
        DIESEL -> listOf(
            "DPF soot & ash load (017A–017C) & regen history",
            "Exhaust Gas Temp B1S1 (0178) — keep below 750°C warning",
            "Rail pressure (0123), boost / MAP & EGR valve flow",
            "SCR / AdBlue level & NOx readiness monitor (0101 CI)",
            "Glow plugs & cold-start battery cranking voltage",
        )
        HYBRID_DIESEL -> listOf(
            "HV battery pack SOC (015B) & inverter/DC-DC 12V stability",
            "DPF soot/ash load & diesel EGT during ICE transitions",
            "Smart-alternator/DC-DC voltage (12.6–15.2V normal)",
        )
        HYBRID_PETROL, PHEV -> listOf(
            "HV battery pack state-of-charge (015B) & cell delta (UDS/OBDb)",
            "Engine stop/start thermostat warmup (slow warmup is normal)",
            "Fuel trims (STFT/LTFT), O2/catalyst & regenerative braking",
            "12V auxiliary battery health (DC-DC converter 12.6–15.2V)",
        )
        EV -> listOf(
            "High-voltage BMS SOC (015B), cell balance & isolation fault codes",
            "Pack/coolant temperature (keep under 65°C)",
            "12V auxiliary battery & DC-DC charger (12.6–15.2V)",
            "ICE checks skipped (fuel trims, O2, spark, DPF, EGT)",
        )
        CNG, LPG -> listOf(
            "Dual-fuel trim delta (gas vs petrol STFT+LTFT switchover)",
            "Injector/gas-rail pressure & misfire monitoring (P0300–P0304)",
            "Catalyst & O2 sensor stability on leaner/hotter gas burn",
            "Spark plug gap & ignition coil stress check",
        )
        E85 -> listOf(
            "Live Ethanol % sensor (0152) & stoich AFR scaling",
            "Long-term fuel trim compensation & cold-start enrichment",
            "Injector duty cycle headroom at WOT",
        )
        TURBO_PETROL -> listOf(
            "Boost/MAP peak, charge-air IAT & wastegate DTCs (P0299/P0234)",
            "Fuel trims (STFT/LTFT), high-pressure rail & AFR under load",
            "Misfire counters, knock/timing advance (010E) & EGT (<880°C)",
            "LSPI / oil dilution check on GDI turbo engines",
        )
        PETROL -> listOf(
            "Fuel trims (STFT+LTFT within ±15%) & O2 sensor switching",
            "Catalyst efficiency (013C / P0420) & EVAP readiness (0101 SI)",
            "Misfire counters, ignition timing (010E) & idle stability",
            "Coolant thermostat warmup (>65°C by 8 min) & charging voltage",
        )
        UNKNOWN -> listOf(
            "Run Deep ECU Scan (0101, 0151, 0152, 015B, 0902, 22F190)",
            "Or pick a Fuel Type override below for aftermarket CNG/LPG kits",
        )
    }

    companion object {
        /** Maps SAE J1979 Mode `0151` label string (from [VinAndEcuDecoder.decodeFuelType]) cleanly. */
        fun fromObdFuelLabel(label: String?): DetectedFuelType? {
            if (label.isNullOrBlank()) return null
            val l = label.trim().lowercase(Locale.US)
            return when {
                "bifuel" in l && "cng" in l -> CNG
                "bifuel" in l && "lpg" in l -> LPG
                "bifuel" in l && "propane" in l -> LPG
                "bifuel" in l && "ethanol" in l -> E85
                "bifuel" in l && "diesel" in l -> HYBRID_DIESEL
                "bifuel" in l && "electric" in l -> PHEV
                "plug-in" in l || "phev" in l -> PHEV
                "hybrid" in l && "diesel" in l -> HYBRID_DIESEL
                "hybrid" in l -> HYBRID_PETROL
                "electric" in l || l == "ev" || "bev" in l -> EV
                "diesel" in l -> DIESEL
                "cng" in l -> CNG
                "lpg" in l || "propane" in l -> LPG
                "ethanol" in l || "e85" in l || "methanol" in l -> E85
                "turbo" in l && ("petrol" in l || "gas" in l) -> TURBO_PETROL
                "gasoline" in l || "petrol" in l -> PETROL
                else -> null
            }
        }
    }
}

data class VehicleDetectionResult(
    val fuelType: DetectedFuelType = DetectedFuelType.UNKNOWN,
    val fuelConfidencePct: Int = 0,
    val fuelEvidence: List<String> = emptyList(),
    val isManualOverride: Boolean = false,
    val make: String = "",
    val model: String = "",
    val year: String = "",
    val vin: String = "",
    val engineHint: String = "",
    val vehicleTypeLabel: String = "Unknown Vehicle",
    val scanProfile: EcuScanProfile = EcuScanProfile.STANDARD_ISO,
    val matchedObdbRepo: String? = null,
    val matchedDbcName: String? = null,
    val dbcMatchSource: String? = null,
    val matchedCaruspexGen: String? = null,
    val isHondaPlatform: Boolean = false,
    val ethanolPct: Double? = null,
    val hybridBatteryPct: Double? = null,
    val obdStandard: String? = null,
    val protocolLabel: String? = null,
    val recommendedChecks: List<String> = DetectedFuelType.UNKNOWN.recommendedChecks(),
) {
    val displayTitle: String
        get() = listOf(year, make, model).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { if (vin.isNotBlank()) "VIN $vin" else "Undetected Vehicle" }
}

/**
 * Pure-Kotlin multi-source vehicle & fuel-type classifier.
 *
 * Fuses:
 * 1. Manual user override (highest priority — e.g. aftermarket CNG/LPG conversion)
 * 2. OBD-II Mode `0151` Fuel Type Coding (SAE J1979)
 * 3. Mode `0101` Compression-Ignition bit (universal Diesel vs Spark detection)
 * 4. Supported PID fingerprint (`0152` Ethanol, `015B` HV SOC, `017A-017C`/`018B` DPF/SCR, `010E` spark timing, `0114-011B` O2, `0178` EGT)
 * 5. Calibration ID / ECU Name / HW Part / Profile Engine strings (e.g. `i-DTEC`, `CRDi`, `mHawk`, `S-CNG`, `e:HEV`, `TSI`, `TDI`)
 * 6. Caruspex VIN & generation `powertrainMask` bitmask
 * 7. OBDb repo & OpenDBC name / live CAN-ID fingerprint match
 */
object VehicleAutoClassifier {

    private val DIESEL_TOKENS = listOf(
        "diesel", "crdi", "idtec", "i-dtec", "ddis", "mhawk", "m-hawk", "kryotec", "revotorq",
        "tdi", "cdi", "d4d", "d-4d", "multijet", "mjd", "dci", "hdi", "tdci", "jtd", "duratorq",
        "edc17", "edc16", "md1cs", "md1cp", "scr", "dpf", "bluetec", "skyactiv-d",
    )
    private val EV_TOKENS = listOf("bev", "ziptron", "acti.ev", "ev6", "leaf", "tesla", "zs ev", "comet ev", "nexon ev", "tiago ev", "punch ev", "xuv400", "byd", "electric", "ioniq electric", "ioniq 5", "ioniq 6")
    private val PHEV_TOKENS = listOf("phev", "plug-in", "prime", "e-tron", "clarity", "4xe")
    private val HYBRID_TOKENS = listOf("hybrid", "e:hev", "ehev", "hev", "ths", "shvs", "synergy drive", "prius", "hyryder", "invicto", "strong hybrid")
    private val CNG_TOKENS = listOf("cng", "s-cng", "icng", "hy-cng", "bi-fuel cng")
    private val LPG_TOKENS = listOf("lpg", "autogas", "bi-fuel lpg")
    private val E85_TOKENS = listOf("e85", "flex fuel", "flex-fuel", "ethanol")
    private val TURBO_PETROL_TOKENS = listOf("turbo", "vtec turbo", "tsi", "t-gdi", "tgdi", "ecoboost", "boosterjet", "revotron", "m-stallion", "mstallion", "tce", "tfsi", "gti", "t-jet")

    private fun containsToken(text: String, token: String): Boolean {
        val escaped = Regex.escape(token)
        return Regex("""(?<![a-z0-9])$escaped(?![a-z0-9])""").containsMatchIn(text)
    }

    private fun containsAnyToken(text: String, tokens: List<String>): Boolean =
        tokens.any { containsToken(text, it) }

    fun normalizeBrandName(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        val low = VehicleMakeNormalizer.normalizeDiacritics(clean).lowercase(Locale.US)
        return when {
            "maruti" in low || "suzuki" in low -> "Maruti Suzuki"
            "hyundai" in low -> "Hyundai"
            "kia" in low -> "Kia"
            "tata" in low -> "Tata"
            "mahindra" in low -> "Mahindra"
            "honda" in low && "motorcycle" !in low -> "Honda"
            "acura" in low -> "Acura"
            "toyota" in low -> "Toyota"
            "lexus" in low -> "Lexus"
            "skoda" in low -> "Škoda"
            "volkswagen" in low || low == "vw" -> "Volkswagen"
            "mg motor" in low || low == "mg" -> "MG"
            "renault" in low -> "Renault"
            "nissan" in low -> "Nissan"
            "ford" in low -> "Ford"
            "jeep" in low -> "Jeep"
            "fiat" in low -> "Fiat"
            "citroen" in low -> "Citroën"
            "mercedes" in low -> "Mercedes-Benz"
            "bmw" in low -> "BMW"
            "audi" in low -> "Audi"
            "isuzu" in low -> "Isuzu"
            "ashok leyland" in low -> "Ashok Leyland"
            "eicher" in low -> "Eicher"
            "volvo" in low -> "Volvo"
            "subaru" in low -> "Subaru"
            "mazda" in low -> "Mazda"
            "tesla" in low -> "Tesla"
            "byd" in low -> "BYD"
            "chevrolet" in low -> "Chevrolet"
            "unknown" in low -> ""
            else -> clean.substringBefore('/').substringBefore(',').trim()
        }
    }

    fun classify(
        ecuInfo: EcuDeepInfo?,
        supportedPids: Set<Int> = ecuInfo?.supportedMode01Pids.orEmpty(),
        caruspexResult: CaruspexVinDecodeResult? = null,
        savedProfile: VehicleProfile = VehicleProfile(),
        matchedObdbRepos: List<ObdbCatalogEntry> = emptyList(),
        matchedDbc: DbcIndexEntry? = null,
        fingerprintMatch: OpendbcFingerprintMatch? = null,
        manualFuelOverride: DetectedFuelType? = null,
        hasActiveDpfData: Boolean = false,
    ): VehicleDetectionResult {
        val vin = ecuInfo?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: savedProfile.vin.trim()
        val wmi = vin.take(3).uppercase(Locale.US)
        val gen = caruspexResult?.matchedGeneration
        val rawMake = gen?.brand?.takeIf { it.isNotBlank() }
            ?: caruspexResult?.brands?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
            ?: caruspexResult?.manufacturer?.takeIf { it.isNotBlank() }
            ?: ecuInfo?.vinInfo?.manufacturer?.takeIf { it.isNotBlank() && !it.startsWith("Unknown") }
            ?: savedProfile.make.trim()
        val make = normalizeBrandName(rawMake).ifBlank { savedProfile.make.trim() }
        val model = gen?.model?.takeIf { it.isNotBlank() } ?: savedProfile.model.trim()
        val year = caruspexResult?.modelYear?.toString()?.takeIf { it.isNotBlank() }
            ?: ecuInfo?.vinInfo?.modelYear?.takeIf { it.isNotBlank() }
            ?: savedProfile.year.trim()

        val textBlob = listOfNotNull(
            ecuInfo?.ecuName,
            ecuInfo?.calibrationId,
            ecuInfo?.hardwarePartNumber,
            ecuInfo?.softwareVersion,
            savedProfile.engine,
            model,
            gen?.generation,
            matchedObdbRepos.firstOrNull()?.repo,
            fingerprintMatch?.entry?.name ?: matchedDbc?.name,
        ).joinToString(" ").lowercase(Locale.US)

        val scores = mutableMapOf<DetectedFuelType, Int>()
        val evidence = mutableListOf<String>()
        fun addScore(type: DetectedFuelType, pts: Int, reason: String) {
            if (type == DetectedFuelType.UNKNOWN) return
            scores[type] = (scores[type] ?: 0) + pts
            if (reason !in evidence) evidence.add(reason)
        }

        // 1. Mode 0151 exact fuel type
        val m0151 = DetectedFuelType.fromObdFuelLabel(ecuInfo?.fuelTypeLabel)
        if (m0151 != null) {
            addScore(m0151, 90, "Mode 0151: ${ecuInfo?.fuelTypeLabel}")
        }

        // 2. Mode 0101 Compression Ignition bit (universal Diesel vs Spark)
        val ci = ecuInfo?.milReadiness?.compressionIgnition
        if (ci == true) {
            addScore(DetectedFuelType.DIESEL, 65, "Mode 0101: Compression Ignition (Diesel)")
        } else if (ci == false && m0151 == null) {
            addScore(DetectedFuelType.PETROL, 28, "Mode 0101: Spark Ignition (SI)")
        }

        // 3. Supported PID fingerprint + live Mode 0152 / 015B readings
        val hasDpfPids = hasActiveDpfData || supportedPids.any { it in setOf(0x7A, 0x7B, 0x7C, 0x8B, 0x8D) }
        if (hasDpfPids) {
            addScore(DetectedFuelType.DIESEL, 40, "DPF/SCR PIDs present (017A–017C/018B)")
        }
        val ethPct = ecuInfo?.ethanolPct
        if (ethPct != null && ethPct >= 15.0) {
            addScore(DetectedFuelType.E85, 55, "Mode 0152: Ethanol ${ethPct.toInt()}%")
        } else if (0x52 in supportedPids) {
            addScore(DetectedFuelType.E85, 25, "Mode 0152 supported (Flex-Fuel)")
        }
        val hvPct = ecuInfo?.hybridBatteryPct
        if (hvPct != null || 0x5B in supportedPids) {
            if (ci == true) addScore(DetectedFuelType.HYBRID_DIESEL, 45, "Mode 015B HV battery + CI")
            else if (0x0E !in supportedPids && 0x0C !in supportedPids && supportedPids.size in 1..10) {
                addScore(DetectedFuelType.EV, 65, "Mode 015B HV battery (no ICE PIDs)")
            } else {
                addScore(DetectedFuelType.HYBRID_PETROL, 45, "Mode 015B HV battery supported")
            }
        }
        // Only sparse PIDs with no RPM/spark/O2 and an EV/BMS token strongly suggests BEV
        val hasIceBasics = 0x0C in supportedPids || 0x0E in supportedPids || 0x14 in supportedPids
        if (!hasIceBasics && supportedPids.isNotEmpty() && containsAnyToken(textBlob, EV_TOKENS)) {
            addScore(DetectedFuelType.EV, 50, "Sparse ICE PIDs + EV signature")
        }
        val hasWidebandOrNarrowO2 = supportedPids.any { it in 0x14..0x1B || it in 0x24..0x2B }
        if (hasWidebandOrNarrowO2 && ci != true && m0151 == null && !hasDpfPids) {
            addScore(DetectedFuelType.PETROL, 15, "O2 sensor PIDs supported")
        }

        // 4. Engine / CalID / ECU / Model token clues (word-boundary matched so short tokens like "ev"/"scr"/"e85" don't false-hit)
        when {
            containsAnyToken(textBlob, PHEV_TOKENS) && ci != true -> addScore(DetectedFuelType.PHEV, 35, "PHEV model/ECU signature")
            containsAnyToken(textBlob, HYBRID_TOKENS) -> addScore(
                if (ci == true) DetectedFuelType.HYBRID_DIESEL else DetectedFuelType.HYBRID_PETROL,
                35,
                "Hybrid model/ECU hint",
            )
            containsAnyToken(textBlob, EV_TOKENS) && ci != true -> addScore(DetectedFuelType.EV, 40, "EV model/ECU signature")
            containsAnyToken(textBlob, CNG_TOKENS) -> addScore(DetectedFuelType.CNG, 45, "CNG engine/profile hint")
            containsAnyToken(textBlob, LPG_TOKENS) -> addScore(DetectedFuelType.LPG, 45, "LPG engine/profile hint")
            containsAnyToken(textBlob, E85_TOKENS) -> addScore(DetectedFuelType.E85, 35, "Flex-Fuel/E85 hint")
            containsAnyToken(textBlob, DIESEL_TOKENS) -> addScore(DetectedFuelType.DIESEL, 35, "Diesel engine/ECU hint")
            containsAnyToken(textBlob, TURBO_PETROL_TOKENS) -> addScore(DetectedFuelType.TURBO_PETROL, 32, "Turbo petrol engine hint")
        }

        // 5. Caruspex generation powertrainMask bitmask (1=Petrol,2=Diesel,4=Hybrid,8=PHEV,16=EV,32=LPG/CNG)
        if (gen != null && gen.powertrainMask > 0) {
            val mask = gen.powertrainMask
            val bits = Integer.bitCount(mask)
            val bonus = if (bits == 1) 45 else 15
            if ((mask and 16) != 0 && (bits == 1 || (supportedPids.isNotEmpty() && !hasIceBasics))) {
                addScore(DetectedFuelType.EV, bonus, "Caruspex powertrain: EV")
            }
            if ((mask and 8) != 0) addScore(DetectedFuelType.PHEV, bonus, "Caruspex powertrain: PHEV")
            if ((mask and 4) != 0) addScore(
                if (ci == true) DetectedFuelType.HYBRID_DIESEL else DetectedFuelType.HYBRID_PETROL,
                bonus,
                "Caruspex powertrain: Hybrid",
            )
            if ((mask and 2) != 0) addScore(DetectedFuelType.DIESEL, bonus, "Caruspex powertrain: Diesel")
            if ((mask and 32) != 0) addScore(DetectedFuelType.CNG, bonus, "Caruspex powertrain: CNG/LPG")
            if ((mask and 1) != 0 && bits == 1) addScore(DetectedFuelType.PETROL, bonus, "Caruspex powertrain: Petrol")
        }

        // 6. OBDb / OpenDBC name clue (when matched explicitly)
        val topObdbName = matchedObdbRepos.firstOrNull()?.repo?.lowercase(Locale.US).orEmpty()
        if ("phev" in topObdbName) addScore(DetectedFuelType.PHEV, 20, "OBDb pack: ${matchedObdbRepos.firstOrNull()?.repo}")
        else if ("hybrid" in topObdbName) addScore(DetectedFuelType.HYBRID_PETROL, 20, "OBDb pack: ${matchedObdbRepos.firstOrNull()?.repo}")

        val winningPair = scores.entries.maxWithOrNull(compareBy<Map.Entry<DetectedFuelType, Int>> { it.value }.thenBy { it.key.ordinal })
        val resolvedFuel: DetectedFuelType
        val confidencePct: Int
        val finalEvidence: List<String>
        val manualActive = manualFuelOverride != null && manualFuelOverride != DetectedFuelType.UNKNOWN

        if (manualActive) {
            resolvedFuel = manualFuelOverride
            confidencePct = 100
            finalEvidence = listOf("Manual override: ${resolvedFuel.label}") + evidence.take(3)
        } else if (winningPair != null && winningPair.value >= 20) {
            val winner = winningPair.key
            val turboUpgrade = winner == DetectedFuelType.PETROL &&
                (scores[DetectedFuelType.TURBO_PETROL] ?: 0) >= 28
            resolvedFuel = if (turboUpgrade) DetectedFuelType.TURBO_PETROL else winner
            val rawPts = if (turboUpgrade) (scores[DetectedFuelType.TURBO_PETROL] ?: 0) + 30 else winningPair.value
            confidencePct = rawPts.coerceIn(25, 99)
            finalEvidence = evidence.ifEmpty { listOf("Inferred from OBD telemetry") }
        } else {
            resolvedFuel = DetectedFuelType.UNKNOWN
            confidencePct = 0
            finalEvidence = listOf("No fuel PID (0151/0101), VIN match, or engine hint yet")
        }

        val scanProfile = EcuScanProfile.suggestForVehicle("$make $model", wmi = wmi)
        val isHonda = make.contains("honda", ignoreCase = true) || make.contains("acura", ignoreCase = true)
        val chosenDbc = fingerprintMatch?.entry?.name ?: matchedDbc?.name
        val dbcSrc = when {
            fingerprintMatch != null -> "CAN Fingerprint (${fingerprintMatch.confidencePct}% · ${fingerprintMatch.summary})"
            matchedDbc != null -> "Model/Make Match (${matchedDbc.make})"
            else -> null
        }

        val vehicleTypeLabel = when (resolvedFuel) {
            DetectedFuelType.EV -> "Battery Electric (BEV)"
            DetectedFuelType.PHEV -> "Plug-in Hybrid (PHEV)"
            DetectedFuelType.HYBRID_DIESEL -> "Diesel Hybrid"
            DetectedFuelType.HYBRID_PETROL -> "Petrol Hybrid"
            DetectedFuelType.DIESEL -> "Diesel ICE"
            DetectedFuelType.CNG -> "CNG / Bi-Fuel ICE"
            DetectedFuelType.LPG -> "LPG / Bi-Fuel ICE"
            DetectedFuelType.E85 -> "Flex-Fuel / E85 ICE"
            DetectedFuelType.TURBO_PETROL -> "Turbo Petrol ICE"
            DetectedFuelType.PETROL -> "Petrol ICE"
            DetectedFuelType.UNKNOWN -> if (make.isNotBlank()) "$make (Fuel Detecting)" else "Unknown Vehicle"
        }

        return VehicleDetectionResult(
            fuelType = resolvedFuel,
            fuelConfidencePct = confidencePct,
            fuelEvidence = finalEvidence.distinct(),
            isManualOverride = manualActive,
            make = make,
            model = model,
            year = year,
            vin = vin,
            engineHint = savedProfile.engine.ifBlank {
                gen?.engines?.let { if (resolvedFuel.isCompressionIgnition) it.diesel else it.petrol }.orEmpty()
            },
            vehicleTypeLabel = vehicleTypeLabel,
            scanProfile = scanProfile,
            matchedObdbRepo = matchedObdbRepos.firstOrNull()?.repo,
            matchedDbcName = chosenDbc,
            dbcMatchSource = dbcSrc,
            matchedCaruspexGen = gen?.let { "${it.brand} ${it.model} ${it.generation}".trim() },
            isHondaPlatform = isHonda,
            ethanolPct = ethPct,
            hybridBatteryPct = hvPct,
            obdStandard = ecuInfo?.obdStandardLabel,
            protocolLabel = ecuInfo?.protocolName,
            recommendedChecks = resolvedFuel.recommendedChecks(),
        )
    }
}
