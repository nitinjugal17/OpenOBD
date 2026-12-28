package com.example.openobd.domain.bridge

import com.example.openobd.domain.caruspex.CaruspexGeneration
import com.example.openobd.domain.caruspex.CaruspexObdbAlias
import com.example.openobd.domain.caruspex.CaruspexPidPack
import com.example.openobd.domain.obdb.ObdbCatalogEntry
import com.example.openobd.domain.opendbc.DbcIndexEntry
import java.util.Locale

/**
 * Pure Kotlin 4-way cross-library bridge uniting ALL offline vehicle libraries in OpenOBD AI:
 * 1. HondaDiagnosticSuite (HDS 3.105.12 — 36K DTCs, 182 systems, 25.8K signals)
 * 2. OBDb (940 vehicle catalog + dynamic GitHub sync — UDS/OBD-II v3 signalsets)
 * 3. commaai/opendbc (92 vehicle DBCs — 5.6K CAN messages, 43.4K raw bus signals)
 * 4. SenseiIssei/Caruspex (8,751 generations, 16,121 DTCs, 12,949 recalls, 35 ECU maps, 35 EV/brand PID packs, 86 OBDb aliases)
 */
data class UnifiedVehicleMatches(
    val query: String,
    val isHondaOrAcura: Boolean,
    val obdbMatches: List<ObdbCatalogEntry>,
    val dbcMatches: List<DbcIndexEntry>,
    val caruspexGenerations: List<CaruspexGeneration> = emptyList(),
    val caruspexPidPacks: List<CaruspexPidPack> = emptyList(),
) {
    val hasAnyMatch: Boolean
        get() = isHondaOrAcura || obdbMatches.isNotEmpty() || dbcMatches.isNotEmpty() ||
            caruspexGenerations.isNotEmpty() || caruspexPidPacks.isNotEmpty()
}

/**
 * Shared make/model normalizer removing year prefixes, preserving multi-word makes
 * (e.g., "Maruti Suzuki", "Land Rover", "Alfa Romeo", "MG Motor", "Tata Motors"),
 * and normalizing diacritics / brand aliases across all offline libraries.
 */
object VehicleMakeNormalizer {
    private val MULTI_WORD_MAKES = listOf(
        "maruti suzuki", "land rover", "range rover", "alfa romeo", "aston martin",
        "rolls royce", "mg motor", "tata motors", "ashok leyland", "mercedes benz",
        "great wall", "force motors", "hindustan motors", "mini cooper",
    )

    fun normalizeDiacritics(raw: String): String = raw
        .replace("š", "s").replace("Š", "S")
        .replace("ë", "e").replace("Ë", "E")
        .replace("é", "e").replace("É", "E")
        .replace("ü", "u").replace("Ü", "U")
        .replace("ä", "a").replace("Ä", "A")
        .replace("ö", "o").replace("Ö", "O")

    fun extractYear(vehicleLabel: String): Int? =
        Regex("\\b(19\\d{2}|20\\d{2})\\b").find(vehicleLabel)?.groupValues?.getOrNull(1)?.toIntOrNull()

    /** Returns `(makeHint, modelHint)` with leading/embedded 4-digit model years stripped cleanly. */
    fun splitMakeAndModel(vehicleLabel: String): Pair<String, String> {
        val clean = normalizeDiacritics(vehicleLabel).trim()
            .replace(Regex("\\b(19\\d{2}|20\\d{2})\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty()) return "" to ""
        val lower = clean.lowercase(Locale.US)
        for (mw in MULTI_WORD_MAKES) {
            if (lower == mw || lower.startsWith("$mw ")) {
                val make = clean.substring(0, mw.length).trim()
                val model = clean.substring(mw.length).trim()
                return make to model
            }
        }
        val first = clean.substringBefore(' ').trim()
        val rest = clean.substringAfter(' ', "").trim()
        return first to rest
    }

    fun canonicalRecallBrand(make: String): String {
        val k = normalizeDiacritics(make).trim().lowercase(Locale.US)
        return when {
            k.contains("maruti") -> "Suzuki"
            k.contains("tata") -> "Tata"
            k.contains("mahindra") -> "Mahindra"
            k.contains("mini") -> "BMW"
            k.contains("ram") -> "Dodge"
            k.contains("gmc") -> "Chevrolet"
            k.contains("lincoln") -> "Ford"
            k.contains("datsun") -> "Nissan"
            k.contains("skoda") -> "Skoda"
            k.contains("mg motor") -> "MG"
            else -> make.trim()
        }
    }
}

object UnifiedVehicleLibraryBridge {

    fun matchVehicle(
        vehicleLabel: String,
        obdbCatalog: List<ObdbCatalogEntry>,
        dbcEntries: List<DbcIndexEntry>,
        caruspexGenerations: List<CaruspexGeneration> = emptyList(),
        caruspexPidPacks: List<CaruspexPidPack> = emptyList(),
        obdbAliases: List<CaruspexObdbAlias> = emptyList(),
        modelYear: Int? = VehicleMakeNormalizer.extractYear(vehicleLabel),
        fuelHintTokens: Set<String> = emptySet(),
        maxPerLibrary: Int = 5,
    ): UnifiedVehicleMatches {
        val norm = VehicleMakeNormalizer.normalizeDiacritics(vehicleLabel).trim().lowercase(Locale.US)
        val isHonda = norm.contains("honda") || norm.contains("acura")
        val rawTokens = norm.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 || (it.length == 1 && (it[0].isDigit() || it == "y" || it == "s" || it == "x")) }
        val nonYearTokens = rawTokens.filterNot { it.matches(Regex("^\\d{4}$")) }
        val hasMultiCharToken = nonYearTokens.any { it.length >= 2 }
        val tokens = if (hasMultiCharToken) nonYearTokens.ifEmpty { rawTokens } else nonYearTokens.filter { it.length >= 2 }.ifEmpty { rawTokens }
        if (tokens.isEmpty()) {
            return UnifiedVehicleMatches(vehicleLabel, isHonda, emptyList(), emptyList(), emptyList(), emptyList())
        }
        val (makeHint, _) = VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel)
        val primaryMakeToken = makeHint.lowercase(Locale.US).split(Regex("[^a-z0-9]+"))
            .firstOrNull { it.length >= 2 } ?: tokens.firstOrNull().orEmpty()
        val makeAlias = VehicleMakeNormalizer.canonicalRecallBrand(makeHint).lowercase(Locale.US)

        fun matchesToken(hay: String, hayWords: Set<String>, tok: String): Boolean =
            tok in hayWords || (tok.length >= 4 && hay.contains(tok))

        // Expand search tokens via Caruspex's obdb_aliases.csv (e.g. Audi-A3-e-tron <-> Audi A3)
        val expandedAliasRepos = obdbAliases.filter { a ->
            val hay = VehicleMakeNormalizer.normalizeDiacritics("${a.brand} ${a.model} ${a.repo}").lowercase(Locale.US)
            val hayWords = hay.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
            tokens.all { matchesToken(hay, hayWords, it) } ||
                (tokens.size >= 2 && matchesToken(hay, hayWords, tokens[0]) && matchesToken(hay, hayWords, tokens[1]))
        }.map { it.repo.lowercase(Locale.US) }.toSet()

        val obdbHits = obdbCatalog.mapNotNull { entry ->
            val hay = VehicleMakeNormalizer.normalizeDiacritics("${entry.make} ${entry.model} ${entry.repo}").lowercase(Locale.US)
            val hayWords = hay.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
            val hits = tokens.count { matchesToken(hay, hayWords, it) }
            val aliasBonus = if (entry.repo.lowercase(Locale.US) in expandedAliasRepos) 50 else 0
            val makeBonus = if (matchesToken(hay, hayWords, primaryMakeToken) || (makeAlias.length >= 2 && matchesToken(hay, hayWords, makeAlias))) 15 else 0
            val fuelBonus = if (fuelHintTokens.isNotEmpty() && fuelHintTokens.any { matchesToken(hay, hayWords, it) }) 25 else 0
            if (hits == 0 && aliasBonus == 0) null else entry to (hits * 100 + aliasBonus + makeBonus + fuelBonus)
        }
            .sortedWith(compareByDescending<Pair<ObdbCatalogEntry, Int>> { it.second }.thenByDescending { it.first.sizeKb })
            .take(maxPerLibrary)
            .map { it.first }

        val dbcHits = dbcEntries.filter { com.example.openobd.domain.opendbc.OpendbcFingerprinter.isVehicleDbc(it) }.mapNotNull { entry ->
            val hay = VehicleMakeNormalizer.normalizeDiacritics("${entry.make} ${entry.title} ${entry.name}").lowercase(Locale.US)
            val hayWords = hay.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
            val hits = tokens.count { matchesToken(hay, hayWords, it) }
            val makeHit = primaryMakeToken.isNotEmpty() &&
                (matchesToken(hay, hayWords, primaryMakeToken) || (makeAlias.length >= 2 && matchesToken(hay, hayWords, makeAlias)))
            val fuelBonus = if (fuelHintTokens.isNotEmpty() && fuelHintTokens.any { matchesToken(hay, hayWords, it) }) 20 else 0
            if (hits == 0 || (!makeHit && hits == 1 && nonYearTokens.size >= 2)) null
            else entry to (hits * 100 + (if (makeHit) 25 else 0) + fuelBonus)
        }
            .sortedWith(compareByDescending<Pair<DbcIndexEntry, Int>> { it.second }.thenByDescending { it.first.sigCount })
            .take(maxPerLibrary)
            .map { it.first }

        val cpxGenHits = caruspexGenerations.mapNotNull { gen ->
            val hay = VehicleMakeNormalizer.normalizeDiacritics("${gen.brand} ${gen.model} ${gen.generation} ${gen.aliases}").lowercase(Locale.US)
            val hayWords = hay.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
            val hits = tokens.count { matchesToken(hay, hayWords, it) }
            val yearBonus = when {
                modelYear != null && gen.yearFrom > 0 && modelYear in gen.yearFrom..(if (gen.yearTo == 0) 2099 else gen.yearTo) -> 60
                modelYear == null && (gen.yearTo >= 2020 || gen.yearTo == 0) -> 5
                else -> 0
            }
            if (hits == 0) null else gen to (hits * 100 + yearBonus + if (gen.socketSpot != null) 20 else 0)
        }
            .sortedWith(compareByDescending<Pair<CaruspexGeneration, Int>> { it.second }.thenByDescending { it.first.yearFrom })
            .take(maxPerLibrary)
            .map { it.first }

        val cpxPidHits = caruspexPidPacks.mapNotNull { pack ->
            val hay = VehicleMakeNormalizer.normalizeDiacritics("${pack.title} ${pack.id} ${pack.matches.joinToString(" ")}").lowercase(Locale.US)
            val hayWords = hay.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
            val hits = tokens.count { matchesToken(hay, hayWords, it) }
            if (hits == 0) null else pack to (hits * 100 + pack.pids.size)
        }
            .sortedByDescending { it.second }
            .take(maxPerLibrary)
            .map { it.first }

        return UnifiedVehicleMatches(
            query = vehicleLabel,
            isHondaOrAcura = isHonda,
            obdbMatches = obdbHits,
            dbcMatches = dbcHits,
            caruspexGenerations = cpxGenHits,
            caruspexPidPacks = cpxPidHits,
        )
    }
}
