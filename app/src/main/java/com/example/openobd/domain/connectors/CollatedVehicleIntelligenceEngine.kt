package com.example.openobd.domain.connectors

import com.example.openobd.domain.bridge.VehicleMakeNormalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Kotlin intelligence engine that collates connected/profile vehicle details across:
 * - `Wal33D/dtc-database` (make-aware OEM DTC definitions & collision detection)
 * - `gor3a/vehicle-makes-models` (factory engine, HP/Nm, curb weight, dimensions, 0–100, fuel economy)
 * - `MeterApp/vehicle-db` (global make/model/year registry, 7 vehicle types, 24 national/OEM sources)
 * alongside already-loaded OpenOBD AI sources (`NHTSA vPIC`, `Caruspex`, `Core DB`, `Honda HDS`,
 * `Open-Mechanic`, `OBDium`, `OBDb`, `opendbc`, and live/SIM OBD telemetry).
 */
object CollatedVehicleIntelligenceEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "from", "circuit", "sensor", "bank", "signal",
        "range", "malfunction", "system", "input", "output", "high", "low", "control",
        "error", "fault", "code", "performance", "engine", "module", "detected",
    )

    private val SUBSIDIARY_NOISE = listOf(
        "cars india", "motor india", "motors india", "india pvt ltd", "private limited",
        "pvt ltd", "motor corp", "corporation", "co ltd", "limited", "india", "motors", "motor", "inc",
    )

    /**
     * Strips regional/corporate subsidiary suffixes for lookup keys without altering display labels.
     * Example: `("Honda Cars India", "")` -> `("Honda", "")`, `("Honda", "Cars India")` -> `("Honda", "")`.
     */
    fun normalizeQueryMakeAndModel(rawMake: String, rawModel: String): Pair<String, String> {
        var mk = VehicleMakeNormalizer.normalizeDiacritics(rawMake).trim()
        var md = VehicleMakeNormalizer.normalizeDiacritics(rawModel).trim()
        val mkLower = mk.lowercase(Locale.US)
        for (noise in SUBSIDIARY_NOISE) {
            if (mkLower.endsWith(" $noise")) {
                mk = mk.substring(0, mk.length - noise.length - 1).trim()
                break
            }
        }
        val mdLower = md.lowercase(Locale.US)
        if (SUBSIDIARY_NOISE.any { mdLower == it }) {
            md = ""
        } else {
            for (noise in SUBSIDIARY_NOISE) {
                if (mdLower.endsWith(" $noise")) {
                    md = md.substring(0, md.length - noise.length - 1).trim()
                    break
                }
            }
        }
        // Special preservation for "Maruti Suzuki" so canonical alias stays intact
        if (rawMake.contains("maruti", ignoreCase = true) && mk.equals("maruti", ignoreCase = true)) {
            mk = "Maruti Suzuki"
        }
        return mk to md
    }

    /** Normalizes brand aliases across Indian, US, EU & Asian datasets. */
    fun makeAliases(rawMake: String): Set<String> {
        val clean = VehicleMakeNormalizer.normalizeDiacritics(rawMake).trim().lowercase(Locale.US)
        if (clean.isEmpty()) return emptySet()
        val aliases = linkedSetOf(clean)
        when {
            clean.contains("maruti") -> {
                aliases += "maruti suzuki"
                aliases += "maruti"
                aliases += "suzuki"
            }
            clean.contains("suzuki") -> {
                aliases += "suzuki"
                aliases += "maruti suzuki"
                aliases += "maruti"
            }
            clean.contains("honda") -> {
                aliases += "honda"
                aliases += "honda cars india"
            }
            clean.contains("acura") -> aliases += "acura"
            clean.contains("tata") -> {
                aliases += "tata"
                aliases += "tata motors"
                aliases += "tata telco"
            }
            clean.contains("mahindra") -> aliases += "mahindra"
            clean.contains("chevrolet") || clean == "chevy" -> {
                aliases += "chevrolet"
                aliases += "chevy"
                aliases += "gm"
            }
            clean.contains("mercedes") -> {
                aliases += "mercedes"
                aliases += "mercedes-benz"
                aliases += "mercedes benz"
                aliases += "mercedes-amg"
            }
            clean == "vw" || clean.contains("volkswagen") -> {
                aliases += "volkswagen"
                aliases += "vw"
            }
            clean.contains("mg") -> {
                aliases += "mg"
                aliases += "mg motor"
            }
            clean.contains("skoda") -> aliases += "skoda"
            clean.contains("hyundai") -> aliases += "hyundai"
            clean.contains("toyota") -> aliases += "toyota"
            clean.contains("kia") -> aliases += "kia"
            clean.contains("ford") -> aliases += "ford"
            clean.contains("bmw") -> aliases += "bmw"
            clean.contains("nissan") -> aliases += "nissan"
            clean.contains("renault") -> aliases += "renault"
        }
        return aliases
    }

    /** Maps arbitrary vehicle make string to canonical `Wal33D` manufacturer bucket. */
    fun mapToWal33dManufacturer(makeHint: String): String {
        val m = VehicleMakeNormalizer.normalizeDiacritics(makeHint).trim().lowercase(Locale.US)
        return when {
            m.isEmpty() -> ""
            m.contains("acura") -> "ACURA"
            m.contains("honda") -> "HONDA"
            m.contains("vw") || m.contains("volkswagen") || m.contains("audi") || m.contains("skoda") || m.contains("seat") -> "VOLKSWAGEN"
            m.contains("bmw") || m.contains("mini") -> "BMW"
            m.contains("ford") -> "FORD"
            m.contains("lincoln") -> "LINCOLN"
            m.contains("mercury") -> "MERCURY"
            m.contains("chevy") || m.contains("chevrolet") -> "CHEVY"
            m.contains("buick") -> "BUICK"
            m.contains("cadillac") -> "CADILLAC"
            m.contains("gmc") -> "GMC"
            m.contains("pontiac") -> "PONTIAC"
            m.contains("saturn") -> "SATURN"
            m.contains("oldsmobile") -> "OLDSMOBILE"
            m == "gm" || m.contains("general motors") -> "GM"
            m.contains("mazda") -> "MAZDA"
            m.contains("jaguar") -> "JAGUAR"
            m.contains("dodge") -> "DODGE"
            m.contains("chrysler") -> "CHRYSLER"
            m.contains("jeep") -> "JEEP"
            m.contains("plymouth") -> "PLYMOUTH"
            m.contains("subaru") -> "SUBARU"
            m.contains("kia") -> "KIA"
            m.contains("infiniti") -> "INFINITI"
            m.contains("nissan") || m.contains("datsun") -> "NISSAN"
            m.contains("lexus") -> "LEXUS"
            m.contains("toyota") -> "TOYOTA"
            m.contains("mitsubishi") -> "MITSUBISHI"
            m.contains("mercedes") -> "MERCEDES"
            m.contains("suzuki") || m.contains("maruti") -> "SUZUKI"
            m.contains("geo") -> "GEO"
            else -> m.uppercase(Locale.US)
        }
    }

    /** Scores how well a `gor3a` engine spec matches the target vehicle + live OBD hints. */
    fun scoreGor3aEngine(
        spec: Gor3aEngineSpec,
        makeAliases: Set<String>,
        modelTokens: List<String>,
        year: Int?,
        fuelHint: String = "",
        displacementCcHint: Int? = null,
        cylindersHint: Int? = null,
    ): Int {
        val specMake = VehicleMakeNormalizer.normalizeDiacritics(spec.make).trim().lowercase(Locale.US)
        val specModel = VehicleMakeNormalizer.normalizeDiacritics(spec.model).trim().lowercase(Locale.US)
        var score = 0
        if (specMake in makeAliases) score += 45
        else if (makeAliases.any { it.length >= 3 && (specMake.contains(it) || it.contains(specMake)) }) score += 25
        else return 0

        if (modelTokens.isNotEmpty()) {
            val cleanedModel = specModel.replace("motors ", "").trim()
            val modelWords = cleanedModel.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
            var matched = 0
            for (tok in modelTokens) {
                if (tok in modelWords) {
                    matched++
                    score += 35
                } else if (tok.length >= 3 && cleanedModel.contains(tok)) {
                    matched++
                    score += 20
                }
            }
            if (matched == 0) return 0
        }

        if (year != null) {
            val ys = spec.yearStart
            val ye = spec.yearEnd ?: 2030
            if (ys != null && year in ys..ye) score += 30
            else if (ys != null && year in (ys - 1)..(ye + 1)) score += 12
        }

        val fh = fuelHint.lowercase(Locale.US)
        val sf = spec.fuelType.lowercase(Locale.US)
        if (fh.isNotBlank() && sf.isNotBlank()) {
            val match = (fh.contains("diesel") && sf.contains("diesel")) ||
                ((fh.contains("petrol") || fh.contains("gasoline")) && (sf.contains("gasoline") || sf.contains("petrol"))) ||
                (fh.contains("hybrid") && sf.contains("hybrid")) ||
                ((fh.contains("ev") || fh.contains("electric")) && sf.contains("electric")) ||
                (fh.contains("cng") && sf.contains("cng"))
            if (match) score += 18
        }

        if (displacementCcHint != null && displacementCcHint > 0 && spec.displacementCc != null) {
            val diff = abs(spec.displacementCc - displacementCcHint)
            when {
                diff <= 60 -> score += 28
                diff <= 150 -> score += 14
            }
        }
        if (cylindersHint != null && cylindersHint > 0 && spec.cylinders == cylindersHint) {
            score += 14
        }
        // Prefer richer specs on tie
        if (spec.powerHp != null) score += 2
        if (spec.torqueNm != null) score += 2
        if (spec.curbWeightKg != null) score += 2
        if (spec.fuelEconomyCombinedL100 != null) score += 1
        return score
    }

    /** Computes token-based semantic divergence across two DTC descriptions (ignoring generic boilerplate). */
    fun areDescriptionsDivergent(descA: String, descB: String): Boolean {
        val ta = contentTokens(descA)
        val tb = contentTokens(descB)
        if (ta.size < 2 || tb.size < 2) return false
        val inter = ta.intersect(tb).size
        val union = ta.union(tb).size.coerceAtLeast(1)
        val jaccard = inter.toDouble() / union.toDouble()
        return jaccard < 0.18
    }

    private fun contentTokens(text: String): Set<String> =
        text.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()

    /** Collates multiple offline DTC libraries into one agreement/divergence analysis card. */
    fun collateDtc(
        code: String,
        sourceLines: List<CollatedDtcSourceLine>,
        wal33dResult: Wal33dLookupResult?,
        severityLabel: String = "",
    ): CollatedDtcAnalysis {
        val allLines = sourceLines.filter { it.description.isNotBlank() }.toMutableList()
        if (wal33dResult != null) {
            wal33dResult.oemExact?.let { oem ->
                if (allLines.none { it.sourceName == "Wal33D OEM" }) {
                    allLines += CollatedDtcSourceLine("Wal33D OEM", oem.description, oem.manufacturer)
                }
            }
            wal33dResult.generic?.let { gen ->
                if (allLines.none { it.sourceName == "Wal33D Generic" }) {
                    allLines += CollatedDtcSourceLine("Wal33D Generic", gen.description, "GENERIC")
                }
            }
        }
        val oemCollision = wal33dResult?.hasManufacturerDivergence == true
        var textConflict = oemCollision
        if (!textConflict && allLines.size >= 2) {
            outer@ for (i in allLines.indices) {
                for (j in i + 1 until allLines.size) {
                    if (areDescriptionsDivergent(allLines[i].description, allLines[j].description)) {
                        textConflict = true
                        break@outer
                    }
                }
            }
        }

        val hasOemLine = allLines.any {
            it.sourceName.contains("OEM", ignoreCase = true) ||
                it.sourceName.contains("HDS", ignoreCase = true)
        }
        val status = when {
            textConflict -> DtcAgreementStatus.CONFLICT_REVIEW
            hasOemLine && allLines.size >= 2 -> DtcAgreementStatus.OEM_PRIORITY
            allLines.size >= 2 -> DtcAgreementStatus.CONSENSUS
            else -> DtcAgreementStatus.SINGLE_SOURCE
        }
        val primary = allLines.firstOrNull { it.sourceName.contains("Caruspex") }?.description
            ?: allLines.firstOrNull { it.sourceName.contains("HDS") }?.description
            ?: allLines.firstOrNull { it.sourceName.contains("Wal33D OEM") }?.description
            ?: allLines.firstOrNull { it.sourceName.contains("Core DB") }?.description
            ?: allLines.firstOrNull()?.description
            ?: "No offline description found for $code"

        val collisionNote = if (oemCollision) {
            val samples = wal33dResult.allMatches
                .filter { !it.isGeneric && it.manufacturer != "OTHER" }
                .distinctBy { it.description.lowercase(Locale.US) }
                .take(3)
                .joinToString(" | ") { "${it.manufacturer}: ${it.description.take(48)}" }
            "Code varies by OEM — $samples"
        } else if (textConflict) {
            "Sources emphasize different phrasing or subsystems — verify against vehicle make/FSM."
        } else ""

        return CollatedDtcAnalysis(
            code = code.uppercase(Locale.US),
            primaryTitle = primary,
            agreementStatus = status,
            hasOemCollision = oemCollision,
            sourceLines = allLines,
            collisionNote = collisionNote,
            severityLabel = severityLabel,
        )
    }

    /** Generates engineering comparisons between connected/live telemetry and factory `gor3a` / `vPIC` benchmarks. */
    fun buildSpecComparisons(
        primaryEngine: Gor3aEngineSpec?,
        telemetry: CollatedTelemetryInput,
    ): List<CollatedSpecComparison> {
        val rows = mutableListOf<CollatedSpecComparison>()
        if (primaryEngine == null && telemetry.vpicEngineSummary.isBlank()) return rows

        // 1. Fuel type check
        if (primaryEngine != null && primaryEngine.fuelType.isNotBlank()) {
            val liveFuel = telemetry.detectedFuelLabel.trim().takeUnless {
                it.isBlank() || it.contains("unknown", ignoreCase = true) || it.contains("detecting", ignoreCase = true)
            }.orEmpty()
            val status = when {
                liveFuel.isBlank() -> SpecComparisonStatus.UNAVAILABLE
                fuelFamiliesMatch(primaryEngine.fuelType, liveFuel) -> SpecComparisonStatus.MATCH
                else -> SpecComparisonStatus.DELTA
            }
            val note = when (status) {
                SpecComparisonStatus.MATCH -> "Detected OBD/profile fuel aligns with factory catalog."
                SpecComparisonStatus.DELTA -> "Verify engine variant — live fuel ($liveFuel) differs from ${primaryEngine.fuelType}."
                else -> "Connect adapter (PID 0151) or run auto-detect to cross-check live fuel."
            }
            rows += CollatedSpecComparison("Fuel System", primaryEngine.fuelType, liveFuel.ifBlank { "—" }, status, note, "gor3a (ODbL)")
        }

        // 2. Displacement & Cylinders
        val fDisp = primaryEngine?.displacementLiters
        if (primaryEngine != null && fDisp != null) {
            val fStr = String.format(
                Locale.US,
                "%.1fL%s",
                fDisp,
                primaryEngine.cylinders?.let { " · ${it}-cyl" }.orEmpty(),
            )
            val lStr = telemetry.displacementLitersHint?.let {
                String.format(Locale.US, "%.1fL%s", it, telemetry.cylinderCountHint?.let { c -> " · ${c}-cyl" }.orEmpty())
            }.orEmpty()
            val status = when {
                telemetry.displacementLitersHint == null -> SpecComparisonStatus.INFO
                abs(fDisp - telemetry.displacementLitersHint) <= 0.15 -> SpecComparisonStatus.MATCH
                else -> SpecComparisonStatus.DELTA
            }
            rows += CollatedSpecComparison(
                "Displacement",
                fStr,
                lStr.ifBlank { telemetry.vpicEngineSummary.ifBlank { "—" } },
                status,
                if (status == SpecComparisonStatus.DELTA) "Different displacement variant selected — pick the matching trim in gor3a Engines." else "Reference geometry for MAF load & dyno airflow estimation.",
                "gor3a (ODbL)",
            )
        }

        // 3. Horsepower / Torque (WHP vs Factory Crank HP)
        if (primaryEngine?.powerHp != null && primaryEngine.powerHp > 0) {
            val fHp = primaryEngine.powerHp
            val lowWhp = (fHp * 0.78).roundToInt()
            val hiWhp = (fHp * 0.88).roundToInt()
            val dyno = telemetry.dynoPeakWhp
            val status = when {
                dyno == null -> SpecComparisonStatus.UNAVAILABLE
                dyno >= lowWhp * 0.90 && dyno <= hiWhp * 1.15 -> SpecComparisonStatus.MATCH
                else -> SpecComparisonStatus.DELTA
            }
            val note = when {
                dyno == null -> "Typical wheel output band: ~${lowWhp}–${hiWhp} WHP (12–22% drivetrain loss). Run Live Dyno to compare."
                dyno < lowWhp * 0.90 -> "Measured WHP is below expected ~${lowWhp}–${hiWhp} WHP band — check boost leak, air filter, fuel trim or weight."
                dyno > hiWhp * 1.15 -> "Measured WHP exceeds stock crank band — check curb weight input or tune/modifications."
                else -> "Measured wheel output sits inside normal ~${lowWhp}–${hiWhp} WHP band for $fHp HP crank."
            }
            rows += CollatedSpecComparison(
                "Power Output",
                "$fHp HP crank" + (primaryEngine.torqueNm?.let { " / $it Nm" }.orEmpty()),
                dyno?.let { "${it.roundToInt()} WHP" + (telemetry.dynoPeakTorqueNm?.let { t -> " / ${t.roundToInt()} Nm" }.orEmpty()) } ?: "No dyno run",
                status,
                note,
                "gor3a (ODbL)",
            )
        }

        // 4. 0–100 km/h benchmark
        if (primaryEngine?.zeroTo100Sec != null && primaryEngine.zeroTo100Sec > 0) {
            val fSec = primaryEngine.zeroTo100Sec
            val liveSec = telemetry.bestZeroTo100Sec
            val status = when {
                liveSec == null -> SpecComparisonStatus.UNAVAILABLE
                liveSec <= fSec * 1.18 -> SpecComparisonStatus.MATCH
                else -> SpecComparisonStatus.DELTA
            }
            val note = when {
                liveSec == null -> "Factory claim: ${String.format(Locale.US, "%.1f s", fSec)}. Capture a Drag pull to benchmark real traction/power."
                liveSec > fSec * 1.18 -> "Slower than factory by ${String.format(Locale.US, "+%.2f s", liveSec - fSec)} — inspect tires, heat-soak, fuel or fault codes."
                else -> "Within expected tolerance vs factory ${String.format(Locale.US, "%.1f s", fSec)} benchmark."
            }
            rows += CollatedSpecComparison(
                "0–100 km/h",
                String.format(Locale.US, "%.1f s", fSec),
                liveSec?.let { String.format(Locale.US, "%.2f s", it) } ?: "No drag run",
                status,
                note,
                "gor3a (ODbL)",
            )
        }

        // 5. Fuel Economy benchmark
        if (primaryEngine?.fuelEconomyCombinedL100 != null && primaryEngine.fuelEconomyCombinedL100 > 0) {
            val fEcon = primaryEngine.fuelEconomyCombinedL100
            val liveEcon = telemetry.liveFuelLPer100km
            val status = when {
                liveEcon == null -> SpecComparisonStatus.UNAVAILABLE
                liveEcon <= fEcon * 1.25 -> SpecComparisonStatus.MATCH
                else -> SpecComparisonStatus.DELTA
            }
            val note = when {
                liveEcon == null -> "Factory combined: ${String.format(Locale.US, "%.1f L/100km", fEcon)}. Connect OBD to measure live consumption."
                liveEcon > fEcon * 1.25 -> "Live fuel draw exceeds combined spec by >25% — check city traffic, O2/LTFT trims, dragging brake or tire PSI."
                else -> "Consistent with factory combined cycle (${String.format(Locale.US, "%.1f L/100km", fEcon)})."
            }
            rows += CollatedSpecComparison(
                "Fuel Economy",
                String.format(Locale.US, "%.1f L/100km", fEcon),
                liveEcon?.let { String.format(Locale.US, "%.1f L/100km", it) } ?: "No live flow",
                status,
                note,
                "gor3a (ODbL)",
            )
        }

        // 6. Curb Weight & Dimensions
        if (primaryEngine?.curbWeightKg != null && primaryEngine.curbWeightKg > 0) {
            rows += CollatedSpecComparison(
                "Curb Weight & Size",
                primaryEngine.dimensionsLabel,
                telemetry.vpicGvwr.ifBlank { "Use for Dyno/Drag" },
                SpecComparisonStatus.INFO,
                "Exact curb mass (${primaryEngine.curbWeightKg} kg) improves wheel horsepower & drag-force accuracy.",
                "gor3a (ODbL)",
            )
        }

        return rows
    }

    private fun fuelFamiliesMatch(a: String, b: String): Boolean {
        val x = a.lowercase(Locale.US)
        val y = b.lowercase(Locale.US)
        return (x.contains("diesel") && y.contains("diesel")) ||
            ((x.contains("gasoline") || x.contains("petrol")) && (y.contains("gasoline") || y.contains("petrol"))) ||
            (x.contains("hybrid") && y.contains("hybrid")) ||
            (x.contains("electric") && (y.contains("electric") || y == "ev" || y.contains("bev"))) ||
            (x.contains("cng") && y.contains("cng")) ||
            (x.contains("lpg") && y.contains("lpg"))
    }

    /** Builds the complete collated report combining all 3 connector libs + active app context. */
    fun buildReport(
        vehicleLabel: String,
        vin: String,
        telemetry: CollatedTelemetryInput,
        meterAppMatches: List<MeterAppVehicleRecord>,
        gor3aVariants: List<Gor3aEngineSpec>,
        collatedDtcs: List<CollatedDtcAnalysis>,
        stats: ConnectorCoverageStats,
        nowMs: Long = System.currentTimeMillis(),
    ): CollatedVehicleReport {
        val (make, model) = VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel)
        val year = VehicleMakeNormalizer.extractYear(vehicleLabel)
        val primaryMeter = meterAppMatches.firstOrNull()
        val primaryEngine = gor3aVariants.firstOrNull()
        val comparisons = buildSpecComparisons(primaryEngine, telemetry)

        val matchedSources = buildList {
            if (primaryEngine != null) add("gor3a (ODbL)")
            if (primaryMeter != null) add("MeterApp (ISC)")
            if (collatedDtcs.any { it.sourceLines.any { l -> l.sourceName.startsWith("Wal33D") } }) add("Wal33D (MIT)")
            if (telemetry.obdexDtcHits > 0 || telemetry.obdexTotalCodes > 0) add("OBDex (CC0)")
            if (telemetry.vpicTitle.isNotBlank()) add("NHTSA vPIC")
            if (telemetry.caruspexGenTitle.isNotBlank() || telemetry.caruspexRecallCount > 0 || telemetry.caruspexEcuCount > 0 || telemetry.caruspexVinSummary.isNotBlank()) add("Caruspex")
            if (telemetry.hondaMatchedSystemCount > 0) add("Honda HDS")
            if (telemetry.obdbMatchedRepos.isNotEmpty() || telemetry.obdbRepo.isNotBlank()) add("OBDb")
            if (telemetry.opendbcMatchedDbcs.isNotEmpty() || telemetry.dbcName.isNotBlank()) add("opendbc")
            if (telemetry.mechObdiumUnionDtcs > 0) add("Open-Mech+OBDium")
            if (telemetry.cachedDiyGuideCount > 0) add("iFixit API 2.0")
            if (telemetry.manualChunkCount > 0) add("PDF Manuals")
            if (telemetry.vitalTripCount > 0) add("Vital Trips")
            if (telemetry.isConnected) add("OBD ${telemetry.dataModeLabel}")
        }

        val hasCaruspex = telemetry.caruspexGenTitle.isNotBlank() || telemetry.caruspexRecallCount > 0 || telemetry.caruspexEcuCount > 0 || telemetry.caruspexVinSummary.isNotBlank()
        val hasObdb = telemetry.obdbMatchedRepos.isNotEmpty() || telemetry.obdbRepo.isNotBlank()
        val hasDbc = telemetry.opendbcMatchedDbcs.isNotEmpty() || telemetry.dbcName.isNotBlank()
        val score = (
            (if (primaryEngine != null) 22 else 0) +
                (if (primaryMeter != null) 18 else 0) +
                (if (hasCaruspex) 18 else 0) +
                (if (telemetry.vpicTitle.isNotBlank()) 10 else 0) +
                (if (hasObdb) 8 else 0) +
                (if (hasDbc) 8 else 0) +
                (if (telemetry.hondaMatchedSystemCount > 0) 6 else 0) +
                (if (telemetry.isConnected) 10 else 0)
            ).coerceIn(0, 100)
        val confidence = when {
            score >= 70 -> "HIGH"
            score >= 40 -> "MEDIUM"
            score > 0 -> "LOW"
            else -> "UNMATCHED"
        }

        val isIndianMarketHint = vin.uppercase(Locale.US).let {
            it.startsWith("MA") || it.startsWith("MB") || it.startsWith("MC") || it.startsWith("MD") || it.startsWith("ME") || it.startsWith("MZ")
        } || make.contains("maruti", ignoreCase = true) || make.contains("tata", ignoreCase = true) ||
            make.contains("mahindra", ignoreCase = true) || make.contains("honda cars india", ignoreCase = true)

        val indiaNote = if (isIndianMarketHint) {
            "Indian-market note: MeterApp's India catalog focuses on recent manufacturer/sales snapshots (older pre-2020 trims may list under global parent makes like SUZUKI or HONDA), and NHTSA vPIC omits non-US trims. Caruspex offline VIN + HDS + gor3a bridge gaps where present."
        } else ""

        val (qMake, _) = normalizeQueryMakeAndModel(make, model)
        val primaryObdb = telemetry.obdbMatchedRepos.firstOrNull() ?: telemetry.obdbRepo
        val primaryDbc = telemetry.opendbcMatchedDbcs.firstOrNull()?.substringBefore(" (") ?: telemetry.dbcName
        val topDtc = collatedDtcs.firstOrNull()?.code.orEmpty()
        val moduleLinks = listOf(
            CollatedModuleLink(
                title = "Caruspex Hub",
                badge = if (hasCaruspex) "${telemetry.caruspexEcuCount} ECU · ${telemetry.caruspexRecallCount} RCL" else "OFFLINE",
                active = hasCaruspex,
                target = CollatedModuleTarget.CARUSPEX_VEHICLES,
                argument = qMake,
                detail = telemetry.caruspexGenTitle.ifBlank { telemetry.caruspexVinSummary.ifBlank { "8,751 gens, recalls, sockets & UDS ECUs" } },
            ),
            CollatedModuleLink(
                title = "OBDb Signalsets",
                badge = if (hasObdb) "${telemetry.obdbRecommendedPids.size} PIDs" else "CATALOG",
                active = hasObdb,
                target = CollatedModuleTarget.OBDB_BROWSER,
                argument = primaryObdb,
                detail = primaryObdb.ifBlank { "940 vehicle catalog + live v3 PIDs" },
            ),
            CollatedModuleLink(
                title = "commaai/opendbc",
                badge = if (hasDbc) "${telemetry.opendbcMatchedDbcs.size} DBC" else "92 DBCs",
                active = hasDbc,
                target = CollatedModuleTarget.OPENDBC,
                argument = primaryDbc,
                detail = primaryDbc.ifBlank { "Raw CAN frame & signal maps" },
            ),
            CollatedModuleLink(
                title = "Honda HDS 36K",
                badge = if (telemetry.hondaMatchedSystemCount > 0) "${telemetry.hondaMatchedSystemCount} SYS" else "OFFLINE",
                active = telemetry.hondaMatchedSystemCount > 0,
                target = CollatedModuleTarget.HONDA_HDS,
                argument = topDtc,
                detail = if (telemetry.hondaMatchedSystemCount > 0) "${telemetry.hondaSystemText()}" else "Honda/Acura 36,000 DTCs & help",
            ),
            CollatedModuleLink(
                title = "Master Report & Manual",
                badge = "ALL-17",
                active = telemetry.obdexTotalCodes > 0,
                target = CollatedModuleTarget.MASTER_REPORT,
                detail = "OBDex ${telemetry.obdexTotalCodes} DTCs · DIY Repair Manual",
            ),
            CollatedModuleLink(
                title = "3D Car X-Ray",
                badge = "3D",
                active = telemetry.isConnected,
                target = CollatedModuleTarget.CAR_3D,
                detail = "Interactive hardware, cables & noise map",
            ),
            CollatedModuleLink(
                title = "Vehicle 360°",
                badge = "DOSSIER",
                active = true,
                target = CollatedModuleTarget.VEHICLE_360,
                detail = "Unified dossier & External AI prompt",
            ),
            CollatedModuleLink(
                title = "1-Click Full Scan",
                badge = "14-STAGE",
                active = telemetry.isConnected,
                target = CollatedModuleTarget.ONE_CLICK,
                detail = "Multi-ECU sweep + all offline libraries",
            ),
            CollatedModuleLink(
                title = "NHTSA vPIC & iFixit",
                badge = if (telemetry.vpicTitle.isNotBlank() || telemetry.cachedDiyGuideCount > 0) "${telemetry.cachedDiyGuideCount} DIY" else "API",
                active = telemetry.vpicTitle.isNotBlank() || telemetry.cachedDiyGuideCount > 0,
                target = CollatedModuleTarget.VPIC_GUIDES,
                detail = telemetry.vpicTitle.ifBlank { "Gov VIN API + step-by-step guides" },
            ),
            CollatedModuleLink(
                title = "Open-Mech + OBDium",
                badge = "51 KB",
                active = telemetry.mechObdiumUnionDtcs > 0,
                target = CollatedModuleTarget.MECH_OBDIUM,
                argument = topDtc,
                detail = "${telemetry.mechObdiumUnionDtcs} DTCs · ${telemetry.mechObdiumGmePids} GME PIDs",
            ),
            CollatedModuleLink(
                title = "Vital Trips",
                badge = "${telemetry.vitalTripCount} TRIPS",
                active = telemetry.vitalTripCount > 0,
                target = CollatedModuleTarget.VITAL_SNAPSHOTS,
                detail = "Multi-trip regressive drift logs",
            ),
            CollatedModuleLink(
                title = "Crank & Live Amps",
                badge = "${telemetry.crankEventCount} CRANK",
                active = telemetry.isConnected || telemetry.crankEventCount > 0,
                target = CollatedModuleTarget.CRANK_AMPS,
                detail = "Starter draw & alternator balance",
            ),
        )

        val recommendations = buildList {
            if (telemetry.caruspexDoNotDriveCount > 0) {
                add("URGENT: ${telemetry.caruspexDoNotDriveCount} DO NOT DRIVE recall(s) matched in Caruspex — check before driving.")
            }
            if (telemetry.obdexPidOutOfRangeCount > 0) {
                add("OBDex flagged ${telemetry.obdexPidOutOfRangeCount} live Mode-01 PID(s) outside physical spec range — inspect sensor/scaling.")
            }
            if (collatedDtcs.any { it.hasOemCollision }) {
                add("Review OEM-divergent DTCs — Wal33D found multiple brand definitions for the same code.")
            }
            comparisons.filter { it.status == SpecComparisonStatus.DELTA }.forEach { d ->
                add("${d.metric}: ${d.analysisNote}")
            }
            if (primaryEngine?.curbWeightKg != null) {
                add("Use gor3a curb weight (${primaryEngine.curbWeightKg} kg) in Dyno / Drag runs for realistic power numbers.")
            }
            if (!telemetry.isConnected) {
                add("Connect your OBD adapter (or Demo Mode) to replace offline factory placeholders with live telemetry comparisons.")
            }
            if (primaryEngine == null && make.isNotBlank()) {
                add("Search the gor3a Specs tab manually (try global parent make, e.g. Suzuki instead of Maruti Suzuki) to pick a trim.")
            }
        }

        val mechSummary = if (telemetry.mechObdiumUnionDtcs > 0) {
            "${telemetry.mechObdiumUnionDtcs} DTCs · ${telemetry.mechObdiumGmePids} GME PIDs"
        } else ""

        val baseReport = CollatedVehicleReport(
            generatedAtMs = nowMs,
            vehicleLabel = vehicleLabel.ifBlank { "Unidentified Vehicle" },
            vin = vin.trim().uppercase(Locale.US),
            make = make,
            model = model,
            modelYear = year,
            dataModeLabel = telemetry.dataModeLabel,
            consensusConfidence = confidence,
            consensusScore = score,
            matchedSources = matchedSources,
            vehicleTypeLabel = primaryMeter?.vehicleTypeName ?: "Unknown Class",
            meterAppMatch = primaryMeter,
            meterAppAlternates = meterAppMatches.drop(1).take(4),
            primaryEngine = primaryEngine,
            engineVariants = gor3aVariants,
            telemetryComparisons = comparisons,
            collatedDtcs = collatedDtcs,
            recommendations = recommendations,
            indiaCoverageNote = indiaNote,
            caruspexVinSummary = telemetry.caruspexVinSummary,
            caruspexGenTitle = telemetry.caruspexGenTitle,
            caruspexBusConnector = telemetry.caruspexBusConnector,
            caruspexSocketSpot = telemetry.caruspexSocketSpot,
            caruspexEcuCount = telemetry.caruspexEcuCount,
            caruspexEcuSamples = telemetry.caruspexEcuSamples,
            caruspexRecallCount = telemetry.caruspexRecallCount,
            caruspexDoNotDriveCount = telemetry.caruspexDoNotDriveCount,
            caruspexRecallSamples = telemetry.caruspexRecallSamples,
            caruspexPidPackCount = telemetry.caruspexPidPackCount,
            caruspexServiceResets = telemetry.caruspexServiceResets,
            obdbMatchedRepos = telemetry.obdbMatchedRepos,
            obdbRecommendedPids = telemetry.obdbRecommendedPids,
            opendbcMatchedDbcs = telemetry.opendbcMatchedDbcs,
            opendbcSampleMessages = telemetry.opendbcSampleMessages,
            hondaMatchedSystemCount = telemetry.hondaMatchedSystemCount,
            hondaCanRuleCount = telemetry.hondaCanRuleCount,
            obdexTotalCodes = telemetry.obdexTotalCodes,
            obdexDtcHits = telemetry.obdexDtcHits,
            obdexPidOutOfRangeCount = telemetry.obdexPidOutOfRangeCount,
            mechObdiumSummary = mechSummary,
            cachedDiyGuideCount = telemetry.cachedDiyGuideCount,
            manualChunkCount = telemetry.manualChunkCount,
            vitalTripCount = telemetry.vitalTripCount,
            crankEventCount = telemetry.crankEventCount,
            moduleLinks = moduleLinks,
            markdownReport = "",
            stats = stats,
        )
        return baseReport.copy(markdownReport = buildMarkdownReport(baseReport, telemetry))
    }

    private fun CollatedTelemetryInput.hondaSystemText(): String =
        "$hondaMatchedSystemCount sys · $hondaCanRuleCount CAN rules"

    fun buildMarkdownReport(report: CollatedVehicleReport, telemetry: CollatedTelemetryInput): String = buildString {
        appendLine("# OpenOBD AI — Collated Vehicle Report")
        appendLine("Vehicle: ${report.vehicleLabel}" + (if (report.vin.isNotBlank()) " · VIN: ${report.vin}" else ""))
        appendLine("Mode: ${report.dataModeLabel} · Consensus: ${report.consensusConfidence} (${report.consensusScore}/100)")
        appendLine("Vehicle Class: ${report.vehicleTypeLabel}")
        appendLine("Sources: ${report.matchedSources.joinToString(", ").ifBlank { "None" }}")
        if (report.caruspexVinSummary.isNotBlank() || report.caruspexGenTitle.isNotBlank() || report.caruspexEcuCount > 0 || report.caruspexRecallCount > 0) {
            appendLine()
            appendLine("## Caruspex Offline Intelligence")
            if (report.caruspexVinSummary.isNotBlank()) appendLine("- VIN Decode: ${report.caruspexVinSummary}")
            if (report.caruspexGenTitle.isNotBlank()) appendLine("- Generation: ${report.caruspexGenTitle}" + (if (report.caruspexBusConnector.isNotBlank()) " · ${report.caruspexBusConnector}" else ""))
            if (report.caruspexSocketSpot.isNotBlank()) appendLine("- OBD DLC Socket: ${report.caruspexSocketSpot}")
            if (report.caruspexEcuCount > 0) appendLine("- UDS ECUs (${report.caruspexEcuCount}): ${report.caruspexEcuSamples.joinToString(", ")}")
            if (report.caruspexRecallCount > 0) appendLine("- Recalls (${report.caruspexRecallCount}, ${report.caruspexDoNotDriveCount} DO NOT DRIVE): ${report.caruspexRecallSamples.take(3).joinToString(" | ")}")
            if (report.caruspexServiceResets.isNotEmpty()) appendLine("- Service Resets: ${report.caruspexServiceResets.joinToString(" · ")}")
        }
        if (report.obdbMatchedRepos.isNotEmpty() || report.opendbcMatchedDbcs.isNotEmpty()) {
            appendLine()
            appendLine("## OBDb & opendbc Protocol Links")
            if (report.obdbMatchedRepos.isNotEmpty()) appendLine("- OBDb Repos: ${report.obdbMatchedRepos.joinToString(", ")}")
            if (report.obdbRecommendedPids.isNotEmpty()) appendLine("- OBDb Live v3 PIDs: ${report.obdbRecommendedPids.joinToString(", ")}")
            if (report.opendbcMatchedDbcs.isNotEmpty()) appendLine("- opendbc DBCs: ${report.opendbcMatchedDbcs.joinToString(", ")}")
            if (report.opendbcSampleMessages.isNotEmpty()) appendLine("- CAN Frames: ${report.opendbcSampleMessages.joinToString(", ")}")
        }
        if (report.hondaMatchedSystemCount > 0 || report.obdexTotalCodes > 0 || report.mechObdiumSummary.isNotBlank()) {
            appendLine()
            appendLine("## Extended Offline Libraries")
            if (report.hondaMatchedSystemCount > 0) appendLine("- Honda HDS 36K: ${report.hondaMatchedSystemCount} systems · ${report.hondaCanRuleCount} CAN rules")
            if (report.obdexTotalCodes > 0) appendLine("- OBDex CC0: ${report.obdexTotalCodes} DTCs (${report.obdexDtcHits} hit(s), ${report.obdexPidOutOfRangeCount} live PID alerts)")
            if (report.mechObdiumSummary.isNotBlank()) appendLine("- Open-Mechanic + OBDium: ${report.mechObdiumSummary}")
            if (telemetry.vpicTitle.isNotBlank()) appendLine("- NHTSA vPIC: ${telemetry.vpicTitle} (${telemetry.vpicEngineSummary})")
            if (report.cachedDiyGuideCount > 0) appendLine("- iFixit API 2.0: ${report.cachedDiyGuideCount} cached DIY guide(s)")
            if (report.manualChunkCount > 0) appendLine("- User PDF Manuals: ${report.manualChunkCount} RAG chunk(s)")
            if (report.vitalTripCount > 0 || report.crankEventCount > 0) appendLine("- Saved History: ${report.vitalTripCount} vital trip(s) · ${report.crankEventCount} crank event(s)")
        }
        report.meterAppMatch?.let { m ->
            appendLine()
            appendLine("## Global Registry (MeterApp / ISC)")
            appendLine("- ${m.makeName} ${m.modelName} (${m.yearSpanLabel}) · ${m.vehicleTypeName}")
            appendLine("- Sources: ${m.sourceIds.joinToString(", ")}")
            if (m.regions.isNotEmpty()) appendLine("- Regions: ${m.regions.joinToString(", ")}")
        }
        report.primaryEngine?.let { e ->
            appendLine()
            appendLine("## Factory Engine Benchmark (gor3a / ODbL 1.0)")
            appendLine("- ${e.make} ${e.model} — ${e.generation} (${e.yearSpanLabel})")
            appendLine("- ${e.engineLabel}: ${e.shortSummary}")
            if (e.dimensionsLabel.isNotBlank()) appendLine("- Dimensions: ${e.dimensionsLabel}")
            e.zeroTo100Sec?.let { appendLine("- 0–100 km/h: ${String.format(Locale.US, "%.1f s", it)}") }
            e.fuelEconomyCombinedL100?.let { appendLine("- Combined Economy: ${String.format(Locale.US, "%.1f L/100km", it)}") }
        }
        if (report.telemetryComparisons.isNotEmpty()) {
            appendLine()
            appendLine("## Live vs. Factory Benchmarks")
            report.telemetryComparisons.forEach { c ->
                appendLine("- [${c.status.label}] ${c.metric}: Factory=${c.factoryValue} | Actual=${c.liveOrDetectedValue} — ${c.analysisNote}")
            }
        }
        if (report.collatedDtcs.isNotEmpty()) {
            appendLine()
            appendLine("## Collated DTC Analysis (${report.collatedDtcs.size})")
            report.collatedDtcs.forEach { d ->
                appendLine("- ${d.code} [${d.agreementStatus.label}]: ${d.primaryTitle}")
                d.sourceLines.forEach { l ->
                    appendLine("  - ${l.sourceName}${if (l.tag.isNotBlank()) " (${l.tag})" else ""}: ${l.description}")
                }
                if (d.collisionNote.isNotBlank()) appendLine("  - Note: ${d.collisionNote}")
            }
        }
        if (report.recommendations.isNotEmpty()) {
            appendLine()
            appendLine("## Recommended Next Steps")
            report.recommendations.forEach { appendLine("- $it") }
        }
        if (report.indiaCoverageNote.isNotBlank()) {
            appendLine()
            appendLine("> ${report.indiaCoverageNote}")
        }
        appendLine()
        appendLine("Attribution: Wal33D/dtc-database (MIT) · gor3a/vehicle-makes-models (ODbL 1.0 data / MIT code) · MeterApp/vehicle-db (ISC) · foerbsnavi/OBDex (CC0 1.0) · Caruspex · OBDb · commaai/opendbc · HondaDiagnosticSuite · Open-Mechanic (MIT) · OBDium (GPL-3.0).")
    }.trimEnd()
}
