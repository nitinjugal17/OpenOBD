package com.example.openobd.data.connectors

import android.content.Context
import com.example.openobd.domain.bridge.VehicleMakeNormalizer
import com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
import com.example.openobd.domain.connectors.ConnectorCoverageStats
import com.example.openobd.domain.connectors.Gor3aEngineSpec
import com.example.openobd.domain.connectors.MeterAppSourceInfo
import com.example.openobd.domain.connectors.MeterAppVehicleRecord
import com.example.openobd.domain.connectors.Wal33dDtcEntry
import com.example.openobd.domain.connectors.Wal33dLookupResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Zero-network, lazy `Mutex`-guarded offline repository loading the three compact gzipped `.bin`
 * connector bundles in `assets/connectors/` (`1.19 MB` total):
 * - `wal33d_dtcs.bin` (`132.4 KB` gz) — `18,655` OEM-aware DTC rows across `33` brands (`MIT`)
 * - `gor3a_engines.bin` (`612.9 KB` gz) — `31,520` engine/perf/dimension specs (`ODbL 1.0` data)
 * - `meterapp_meta.bin` + `meterapp_models.bin` (`476.9 KB` gz) — `228,513` global year/make/model rows (`ISC`)
 */
class ConnectorLibsRepository(
    private val openAsset: (String) -> InputStream,
) {
    constructor(context: Context) : this({ path -> context.applicationContext.assets.open(path) })

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    @Volatile private var loaded = false

    // Wal33D
    @Volatile private var walMfrs: List<String> = emptyList()
    @Volatile private var walRows: List<Wal33dDtcEntry> = emptyList()
    @Volatile private var walByCode: Map<String, List<Wal33dDtcEntry>> = emptyMap()

    // gor3a
    @Volatile private var gorEngines: List<Gor3aEngineSpec> = emptyList()
    @Volatile private var gorByMake: Map<String, List<Gor3aEngineSpec>> = emptyMap()

    // MeterApp (compact parallel storage for low RAM footprint)
    private class CompactMeterRow(
        val makeIdx: Int,
        val nameIdx: Int,
        val typeId: Int,
        val yearStart: Int,
        val yearEnd: Int,
        val segsRaw: String,
    )

    @Volatile private var meterSources: List<MeterAppSourceInfo> = emptyList()
    @Volatile private var meterTypes: Map<Int, String> = emptyMap()
    @Volatile private var meterMakes: List<String> = emptyList()
    @Volatile private var meterModelNames: List<String> = emptyList()
    @Volatile private var meterRows: List<CompactMeterRow> = emptyList()
    @Volatile private var meterRowsByMake: Map<String, List<CompactMeterRow>> = emptyMap()
    @Volatile private var cachedStats = ConnectorCoverageStats()

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                loadWal33d()
                loadGor3a()
                loadMeterApp()
                cachedStats = ConnectorCoverageStats(
                    loaded = true,
                    wal33dRowCount = walRows.size,
                    wal33dUniqueCodes = walByCode.size,
                    wal33dManufacturers = walMfrs.size,
                    gor3aEngineCount = gorEngines.size,
                    gor3aMakeCount = gorByMake.size,
                    meterAppMakeCount = meterMakes.size,
                    meterAppModelNameCount = meterModelNames.size,
                    meterAppGroupedEntries = meterRows.size,
                    meterAppExpandedRowCount = cachedStats.meterAppExpandedRowCount,
                    meterAppSourceCount = meterSources.size,
                )
                loaded = true
            }
        }
    }

    private fun loadWal33d() {
        val text = readGzipText("connectors/wal33d_dtcs.bin") ?: return
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val mfrs = root["mfrs"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        val rawRows = root["rows"]?.jsonArray.orEmpty()
        val parsed = ArrayList<Wal33dDtcEntry>(rawRows.size)
        for (el in rawRows) {
            val arr = el.jsonArray
            if (arr.size < 4) continue
            val code = arr[0].jsonPrimitive.content.uppercase(Locale.US)
            val mfrIdx = arr[1].jsonPrimitive.int
            val desc = arr[2].jsonPrimitive.content
            val isGen = arr[3].jsonPrimitive.int == 1
            val mfr = mfrs.getOrElse(mfrIdx) { "GENERIC" }
            parsed.add(Wal33dDtcEntry(code, mfr, desc, isGen))
        }
        walMfrs = mfrs
        walRows = parsed
        walByCode = parsed.groupBy { it.code }
    }

    private fun loadGor3a() {
        val lines = ArrayList<Gor3aEngineSpec>(32_000)
        runCatching {
            openAsset("connectors/gor3a_engines.bin").use { raw ->
                GZIPInputStream(raw).use { gz ->
                    BufferedReader(InputStreamReader(gz, Charsets.UTF_8)).use { br ->
                        while (true) {
                            val line = br.readLine() ?: break
                            if (line.isBlank()) continue
                            val c = line.split('\t')
                            if (c.size < 22) continue
                            lines.add(
                                Gor3aEngineSpec(
                                    make = c[0],
                                    model = c[1],
                                    generation = c[2],
                                    yearStart = c[3].toIntOrNull(),
                                    yearEnd = c[4].toIntOrNull(),
                                    bodyType = c[5],
                                    engineLabel = c[6],
                                    fuelType = c[7],
                                    cylinders = c[8].toIntOrNull(),
                                    displacementCc = c[9].toIntOrNull(),
                                    powerHp = c[10].toIntOrNull(),
                                    torqueNm = c[11].toIntOrNull(),
                                    transmission = c[12],
                                    drivetrain = c[13],
                                    zeroTo100Sec = c[14].toDoubleOrNull(),
                                    topSpeedKmh = c[15].toIntOrNull(),
                                    fuelEconomyCombinedL100 = c[16].toDoubleOrNull(),
                                    lengthMm = c[17].toIntOrNull(),
                                    widthMm = c[18].toIntOrNull(),
                                    heightMm = c[19].toIntOrNull(),
                                    wheelbaseMm = c[20].toIntOrNull(),
                                    curbWeightKg = c[21].toIntOrNull(),
                                )
                            )
                        }
                    }
                }
            }
        }
        gorEngines = lines
        gorByMake = lines.groupBy { VehicleMakeNormalizer.normalizeDiacritics(it.make).trim().lowercase(Locale.US) }
    }

    private fun loadMeterApp() {
        val metaText = readGzipText("connectors/meterapp_meta.bin") ?: return
        val meta = runCatching { json.parseToJsonElement(metaText).jsonObject }.getOrNull() ?: return
        val sources = meta["sources"]?.jsonArray?.mapNotNull { el ->
            val arr = el.jsonArray
            if (arr.size < 3) null
            else MeterAppSourceInfo(arr[0].jsonPrimitive.content, arr[1].jsonPrimitive.content, arr[2].jsonPrimitive.content)
        }.orEmpty()
        val types = meta["types"]?.jsonArray?.mapNotNull { el ->
            val arr = el.jsonArray
            if (arr.size < 2) null else arr[0].jsonPrimitive.int to arr[1].jsonPrimitive.content
        }?.toMap().orEmpty()
        val makes = meta["makes"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
        val names = meta["names"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()

        val rows = ArrayList<CompactMeterRow>(50_000)
        var expandedCount = 0
        runCatching {
            openAsset("connectors/meterapp_models.bin").use { raw ->
                GZIPInputStream(raw).use { gz ->
                    BufferedReader(InputStreamReader(gz, Charsets.UTF_8)).use { br ->
                        while (true) {
                            val line = br.readLine() ?: break
                            if (line.isBlank()) continue
                            val p = line.split('\t')
                            if (p.size < 4) continue
                            val mkIdx = p[0].toIntOrNull() ?: continue
                            val nIdx = p[1].toIntOrNull() ?: continue
                            val tid = p[2].toIntOrNull() ?: continue
                            val segs = p[3]
                            var minY = Int.MAX_VALUE
                            var maxY = Int.MIN_VALUE
                            for (seg in segs.split(',')) {
                                val yrPart = seg.substringBefore(':')
                                if (yrPart.contains('-')) {
                                    val ys = yrPart.substringBefore('-').toIntOrNull() ?: continue
                                    val ye = yrPart.substringAfter('-').toIntOrNull() ?: ys
                                    if (ys < minY) minY = ys
                                    if (ye > maxY) maxY = ye
                                    expandedCount += (ye - ys + 1).coerceAtLeast(1)
                                } else {
                                    val y = yrPart.toIntOrNull() ?: continue
                                    if (y < minY) minY = y
                                    if (y > maxY) maxY = y
                                    expandedCount += 1
                                }
                            }
                            if (minY == Int.MAX_VALUE) continue
                            rows.add(CompactMeterRow(mkIdx, nIdx, tid, minY, maxY, segs))
                        }
                    }
                }
            }
        }
        meterSources = sources
        meterTypes = types
        meterMakes = makes
        meterModelNames = names
        meterRows = rows
        meterRowsByMake = rows.groupBy { r ->
            VehicleMakeNormalizer.normalizeDiacritics(makes.getOrElse(r.makeIdx) { "" }).trim().lowercase(Locale.US)
        }
        cachedStats = cachedStats.copy(meterAppExpandedRowCount = expandedCount)
    }

    private fun readGzipText(assetPath: String): String? = runCatching {
        openAsset(assetPath).use { raw ->
            GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }.getOrNull()

    fun isLoaded(): Boolean = loaded

    fun stats(): ConnectorCoverageStats = cachedStats

    fun wal33dManufacturers(): List<String> = walMfrs

    fun meterAppVehicleTypes(): List<String> = meterTypes.values.sorted()

    fun lookupWal33d(code: String, makeHint: String = ""): Wal33dLookupResult? {
        val cleanCode = code.trim().uppercase(Locale.US)
        val matches = walByCode[cleanCode].orEmpty()
        if (matches.isEmpty()) return null
        val targetMfr = CollatedVehicleIntelligenceEngine.mapToWal33dManufacturer(makeHint)
        val oemExact = if (targetMfr.isNotBlank()) {
            matches.firstOrNull { it.manufacturer == targetMfr }
                ?: if (targetMfr == "HONDA") matches.firstOrNull { it.manufacturer == "ACURA" }
                else if (targetMfr == "ACURA") matches.firstOrNull { it.manufacturer == "HONDA" }
                else if (targetMfr == "TOYOTA") matches.firstOrNull { it.manufacturer == "LEXUS" }
                else if (targetMfr == "NISSAN") matches.firstOrNull { it.manufacturer == "INFINITI" }
                else if (targetMfr == "CHEVY") matches.firstOrNull { it.manufacturer == "GM" }
                else null
        } else null
        val generic = matches.firstOrNull { it.isGeneric || it.manufacturer == "GENERIC" }
        return Wal33dLookupResult(cleanCode, makeHint, oemExact, generic, matches)
    }

    fun searchWal33d(
        query: String,
        manufacturerFilter: String = "ALL",
        limit: Int = 120,
    ): List<Wal33dDtcEntry> {
        val q = query.trim().lowercase(Locale.US)
        val mfr = manufacturerFilter.trim().uppercase(Locale.US)
        return walRows.asSequence()
            .filter { row -> mfr == "ALL" || row.manufacturer == mfr }
            .filter { row ->
                q.isEmpty() ||
                    row.code.lowercase(Locale.US).contains(q) ||
                    row.description.lowercase(Locale.US).contains(q) ||
                    row.manufacturer.lowercase(Locale.US).contains(q)
            }
            .take(limit)
            .toList()
    }

    fun findGor3aEngines(
        makeHint: String,
        modelHint: String,
        year: Int? = null,
        fuelHint: String = "",
        displacementCcHint: Int? = null,
        cylindersHint: Int? = null,
        limit: Int = 12,
    ): List<Gor3aEngineSpec> {
        val aliases = CollatedVehicleIntelligenceEngine.makeAliases(makeHint)
        if (aliases.isEmpty()) return emptyList()
        val modelTokens = VehicleMakeNormalizer.normalizeDiacritics(modelHint)
            .lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
        val candidates = aliases.flatMap { gorByMake[it].orEmpty() }.distinct()
        if (candidates.isEmpty()) return emptyList()
        return candidates.asSequence()
            .map { spec ->
                spec to CollatedVehicleIntelligenceEngine.scoreGor3aEngine(
                    spec = spec,
                    makeAliases = aliases,
                    modelTokens = modelTokens,
                    year = year,
                    fuelHint = fuelHint,
                    displacementCcHint = displacementCcHint,
                    cylindersHint = cylindersHint,
                )
            }
            .filter { it.second >= if (modelTokens.isEmpty()) 40 else 60 }
            .sortedWith(compareByDescending<Pair<Gor3aEngineSpec, Int>> { it.second }.thenByDescending { it.first.yearStart ?: 0 })
            .take(limit)
            .map { it.first }
            .toList()
    }

    fun searchGor3a(query: String, limit: Int = 80): List<Gor3aEngineSpec> {
        val tokens = VehicleMakeNormalizer.normalizeDiacritics(query).trim().lowercase(Locale.US)
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return gorEngines.asSequence().filter { it.powerHp != null && it.curbWeightKg != null }.take(limit).toList()
        }
        return gorEngines.asSequence()
            .filter { spec ->
                val hay = "${spec.make} ${spec.model} ${spec.generation} ${spec.engineLabel} ${spec.fuelType} ${spec.yearStart ?: ""}".lowercase(Locale.US)
                tokens.all { hay.contains(it) }
            }
            .take(limit)
            .toList()
    }

    private fun decodeMeterRecord(row: CompactMeterRow): MeterAppVehicleRecord {
        var maskUnion = 0
        for (seg in row.segsRaw.split(',')) {
            val sm = seg.substringAfter(':', "0").toIntOrNull() ?: 0
            maskUnion = maskUnion or sm
        }
        val activeSources = buildList {
            for (i in meterSources.indices) {
                if ((maskUnion and (1 shl i)) != 0) add(meterSources[i])
            }
        }
        val sourceIds = activeSources.map { it.id }
        val regions = activeSources.map { s ->
            when {
                s.id.startsWith("india-") || s.id == "bajaj-manufacturer-catalog" || s.id == "atul-auto-catalog" -> "India"
                s.region.contains(",") -> s.region.substringBefore(",").trim()
                else -> s.region.trim()
            }
        }.filter { it.isNotBlank() }.distinct()
        val isIndian = sourceIds.any { it.startsWith("india-") || it == "bajaj-manufacturer-catalog" || it == "atul-auto-catalog" }
        return MeterAppVehicleRecord(
            makeName = meterMakes.getOrElse(row.makeIdx) { "" },
            modelName = meterModelNames.getOrElse(row.nameIdx) { "" },
            vehicleTypeId = row.typeId,
            vehicleTypeName = meterTypes[row.typeId] ?: "Vehicle",
            yearStart = row.yearStart,
            yearEnd = row.yearEnd,
            sourceIds = sourceIds,
            regions = regions.take(5),
            isIndianCatalogListed = isIndian,
        )
    }

    fun matchMeterApp(
        makeHint: String,
        modelHint: String,
        year: Int? = null,
        limit: Int = 8,
    ): List<MeterAppVehicleRecord> {
        val aliases = CollatedVehicleIntelligenceEngine.makeAliases(makeHint)
        if (aliases.isEmpty()) return emptyList()
        val modelTokens = VehicleMakeNormalizer.normalizeDiacritics(modelHint)
            .lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
        val candidates = aliases.flatMap { meterRowsByMake[it].orEmpty() }
        if (candidates.isEmpty()) return emptyList()
        return candidates.asSequence()
            .mapNotNull { row ->
                val modelName = meterModelNames.getOrElse(row.nameIdx) { "" }.lowercase(Locale.US)
                val modelWords = modelName.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
                var score = 0
                val mkName = meterMakes.getOrElse(row.makeIdx) { "" }.lowercase(Locale.US)
                if (mkName == makeHint.trim().lowercase(Locale.US)) score += 30 else score += 20
                if (modelTokens.isNotEmpty()) {
                    var matched = 0
                    for (tok in modelTokens) {
                        if (tok in modelWords) {
                            matched++
                            score += 40
                        } else if (tok.length >= 3 && modelName.contains(tok)) {
                            matched++
                            score += 20
                        }
                    }
                    if (matched == 0) return@mapNotNull null
                    // Exact single-model name bonus (prefer "Accord" over "Accord Crosstour")
                    if (modelWords.size == modelTokens.size && matched == modelTokens.size) score += 25
                }
                if (year != null) {
                    if (year in row.yearStart..row.yearEnd) score += 28
                    else if (year in (row.yearStart - 2)..(row.yearEnd + 2)) score += 10
                }
                // Prefer passenger cars/MPVs over niche entries when scores tie
                if (row.typeId == 2 || row.typeId == 7) score += 4
                row to score
            }
            .sortedWith(compareByDescending<Pair<CompactMeterRow, Int>> { it.second }.thenByDescending { it.first.yearEnd })
            .take(limit)
            .map { decodeMeterRecord(it.first) }
            .toList()
    }

    fun searchMeterApp(
        query: String,
        vehicleTypeFilter: String = "ALL",
        limit: Int = 80,
    ): List<MeterAppVehicleRecord> {
        val tokens = VehicleMakeNormalizer.normalizeDiacritics(query).trim().lowercase(Locale.US)
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
        val tf = vehicleTypeFilter.trim()
        return meterRows.asSequence()
            .filter { row ->
                tf.equals("ALL", ignoreCase = true) ||
                    (meterTypes[row.typeId] ?: "").equals(tf, ignoreCase = true)
            }
            .filter { row ->
                if (tokens.isEmpty()) true
                else {
                    val mk = meterMakes.getOrElse(row.makeIdx) { "" }
                    val md = meterModelNames.getOrElse(row.nameIdx) { "" }
                    val hay = "$mk $md ${row.yearStart} ${row.yearEnd}".lowercase(Locale.US)
                    tokens.all { hay.contains(it) }
                }
            }
            .take(limit)
            .map { decodeMeterRecord(it) }
            .toList()
    }
}
