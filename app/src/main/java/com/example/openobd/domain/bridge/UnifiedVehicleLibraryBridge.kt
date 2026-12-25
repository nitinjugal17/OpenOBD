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

object UnifiedVehicleLibraryBridge {

    fun matchVehicle(
        vehicleLabel: String,
        obdbCatalog: List<ObdbCatalogEntry>,
        dbcEntries: List<DbcIndexEntry>,
        caruspexGenerations: List<CaruspexGeneration> = emptyList(),
        caruspexPidPacks: List<CaruspexPidPack> = emptyList(),
        obdbAliases: List<CaruspexObdbAlias> = emptyList(),
        maxPerLibrary: Int = 5,
    ): UnifiedVehicleMatches {
        val norm = vehicleLabel.trim().lowercase(Locale.US)
        val isHonda = norm.contains("honda") || norm.contains("acura")
        val rawTokens = norm.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        val nonYearTokens = rawTokens.filterNot { it.matches(Regex("^\\d{4}$")) }
        val tokens = nonYearTokens.ifEmpty { rawTokens }
        if (tokens.isEmpty()) {
            return UnifiedVehicleMatches(vehicleLabel, isHonda, emptyList(), emptyList(), emptyList(), emptyList())
        }
        val primaryMakeToken = tokens.firstOrNull().orEmpty()

        // Expand search tokens via Caruspex's obdb_aliases.csv (e.g. Audi-A3-e-tron <-> Audi A3)
        val expandedAliasRepos = obdbAliases.filter { a ->
            val hay = "${a.brand} ${a.model} ${a.repo}".lowercase(Locale.US)
            tokens.all { hay.contains(it) } || (tokens.size >= 2 && hay.contains(tokens[0]) && hay.contains(tokens[1]))
        }.map { it.repo.lowercase(Locale.US) }.toSet()

        val obdbHits = obdbCatalog.mapNotNull { entry ->
            val hay = "${entry.make} ${entry.model} ${entry.repo}".lowercase(Locale.US)
            val hits = tokens.count { hay.contains(it) }
            val aliasBonus = if (entry.repo.lowercase(Locale.US) in expandedAliasRepos) 50 else 0
            if (hits == 0 && aliasBonus == 0) null else entry to (hits * 100 + aliasBonus + if (hay.contains(tokens.first())) 15 else 0)
        }
            .sortedWith(compareByDescending<Pair<ObdbCatalogEntry, Int>> { it.second }.thenByDescending { it.first.sizeKb })
            .take(maxPerLibrary)
            .map { it.first }

        val dbcHits = dbcEntries.mapNotNull { entry ->
            val hay = "${entry.make} ${entry.title} ${entry.name}".lowercase(Locale.US)
            val hayWords = hay.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
            val hits = tokens.count { tok -> tok in hayWords || (tok.length >= 4 && hay.contains(tok)) }
            val makeHit = primaryMakeToken.isNotEmpty() && (primaryMakeToken in hayWords || hay.contains(primaryMakeToken))
            if (hits == 0 || (!makeHit && hits == 1 && nonYearTokens.size >= 2)) null
            else entry to (hits * 100 + if (makeHit) 25 else 0)
        }
            .sortedWith(compareByDescending<Pair<DbcIndexEntry, Int>> { it.second }.thenByDescending { it.first.sigCount })
            .take(maxPerLibrary)
            .map { it.first }

        val cpxGenHits = caruspexGenerations.mapNotNull { gen ->
            val hay = "${gen.brand} ${gen.model} ${gen.generation} ${gen.aliases}".lowercase(Locale.US)
            val hits = tokens.count { hay.contains(it) }
            if (hits == 0) null else gen to (hits * 100 + (if (gen.socketSpot != null) 20 else 0) + (if (gen.yearTo >= 2020 || gen.yearTo == 0) 5 else 0))
        }
            .sortedWith(compareByDescending<Pair<CaruspexGeneration, Int>> { it.second }.thenByDescending { it.first.yearFrom })
            .take(maxPerLibrary)
            .map { it.first }

        val cpxPidHits = caruspexPidPacks.mapNotNull { pack ->
            val hay = "${pack.title} ${pack.id} ${pack.matches.joinToString(" ")}".lowercase(Locale.US)
            val hits = tokens.count { hay.contains(it) }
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
