package com.example.openobd.data.obdex

import android.content.Context
import com.example.openobd.domain.obdex.ObdexCause
import com.example.openobd.domain.obdex.ObdexCoverageStats
import com.example.openobd.domain.obdex.ObdexDetail
import com.example.openobd.domain.obdex.ObdexFilter
import com.example.openobd.domain.obdex.ObdexIndexEntry
import com.example.openobd.domain.obdex.ObdexMapper
import com.example.openobd.domain.obdex.ObdexPidSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/**
 * Ultra-low-RAM, zero-network lazy repository for `foerbsnavi/OBDex` (`CC0 1.0` data, `9ba1ffa`):
 * - Eagerly loads only `obdex_index.bin` (`97.1 KB` gz, 9,533 rows) + `obdex_pids.bin` (`2.8 KB` gz, 132 PIDs).
 * - Lazily loads & caches family prose shards (`obdex_P0.bin`, `obdex_P2.bin`, `obdex_P3.bin`,
 *   `obdex_B0.bin`, `obdex_C0.bin`, `obdex_U0.bin`, `obdex_U3.bin`) only when a code in that family is inspected!
 */
class ObdexRepository(
    private val openAsset: (String) -> InputStream,
) {
    constructor(context: Context) : this({ path -> context.applicationContext.assets.open(path) })

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    @Volatile private var loaded = false
    @Volatile private var indexList: List<ObdexIndexEntry> = emptyList()
    @Volatile private var indexByCode: Map<String, ObdexIndexEntry> = emptyMap()
    @Volatile private var pidSpecs: List<ObdexPidSpec> = emptyList()
    @Volatile private var pidSpecsByKey: Map<String, ObdexPidSpec> = emptyMap()

    // Family shards loaded lazily by prefix ("P0", "P2", "P3", "B0", "C0", "U0", "U3")
    private val shardCache = ConcurrentHashMap<String, Map<String, RawDetailPayload>>()

    private class RawDetailPayload(
        val description: String,
        val affectedComponents: List<String>,
        val causes: List<ObdexCause>,
        val symptoms: List<String>,
        val relatedCodes: List<String>,
        val sources: List<String>,
        val reviewedDate: String,
    )

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                loadIndex()
                loadPids()
                loaded = true
            }
        }
    }

    private fun loadIndex() {
        val text = readGzipText("obdex/obdex_index.bin") ?: return
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return
        val out = ArrayList<ObdexIndexEntry>(arr.size)
        for (el in arr) {
            val r = el.jsonArray
            if (r.size < 10) continue
            val cMin = r[5].jsonPrimitive.doubleOrNull?.takeIf { it >= 0.0 }
            val cMax = r[6].jsonPrimitive.doubleOrNull?.takeIf { it >= 0.0 }
            val hMin = r[7].jsonPrimitive.doubleOrNull?.takeIf { it >= 0.0 }
            val hMax = r[8].jsonPrimitive.doubleOrNull?.takeIf { it >= 0.0 }
            out.add(
                ObdexIndexEntry(
                    code = r[0].jsonPrimitive.content.uppercase(Locale.US),
                    categoryCode = r[1].jsonPrimitive.content,
                    title = r[2].jsonPrimitive.content,
                    difficulty = r[3].jsonPrimitive.content,
                    diyPossible = r[4].jsonPrimitive.int == 1,
                    costMinEur = cMin,
                    costMaxEur = cMax,
                    hoursMin = hMin,
                    hoursMax = hMax,
                    flagsMask = r[9].jsonPrimitive.int,
                )
            )
        }
        indexList = out
        indexByCode = out.associateBy { it.code }
    }

    private fun loadPids() {
        val text = readGzipText("obdex/obdex_pids.bin") ?: return
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return
        val out = ArrayList<ObdexPidSpec>(arr.size)
        for (el in arr) {
            val r = el.jsonArray
            if (r.size < 8) continue
            val minV = if (r[5] is JsonNull) null else r[5].jsonPrimitive.doubleOrNull
            val maxV = if (r[6] is JsonNull) null else r[6].jsonPrimitive.doubleOrNull
            out.add(
                ObdexPidSpec(
                    mode = r[0].jsonPrimitive.content.uppercase(Locale.US),
                    pid = r[1].jsonPrimitive.content.uppercase(Locale.US),
                    bytes = r[2].jsonPrimitive.int,
                    formula = r[3].jsonPrimitive.content,
                    unit = r[4].jsonPrimitive.content,
                    minValue = minV,
                    maxValue = maxV,
                    name = r[7].jsonPrimitive.content,
                )
            )
        }
        pidSpecs = out
        pidSpecsByKey = out.associateBy { it.key }
    }

    private suspend fun ensureShardLoaded(prefix: String): Map<String, RawDetailPayload> {
        shardCache[prefix]?.let { return it }
        return mutex.withLock {
            shardCache[prefix]?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                val text = readGzipText("obdex/obdex_${prefix}.bin") ?: return@withContext emptyMap()
                val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return@withContext emptyMap()
                val map = HashMap<String, RawDetailPayload>(obj.size)
                for ((k, v) in obj) {
                    val r = v.jsonArray
                    if (r.size < 7) continue
                    val causes = r[2].jsonArray.mapNotNull { cEl ->
                        val ca = cEl.jsonArray
                        if (ca.size < 2) null
                        else {
                            val lik = when (ca[0].jsonPrimitive.content) {
                                "h" -> "high"
                                "l" -> "low"
                                else -> "medium"
                            }
                            ObdexCause(lik, ca[1].jsonPrimitive.content)
                        }
                    }
                    map[k.uppercase(Locale.US)] = RawDetailPayload(
                        description = r[0].jsonPrimitive.content,
                        affectedComponents = r[1].jsonArray.map { it.jsonPrimitive.content },
                        causes = causes,
                        symptoms = r[3].jsonArray.map { it.jsonPrimitive.content },
                        relatedCodes = r[4].jsonArray.map { it.jsonPrimitive.content },
                        sources = r[5].jsonArray.map { it.jsonPrimitive.content },
                        reviewedDate = r[6].jsonPrimitive.content,
                    )
                }
                shardCache[prefix] = map
                map
            }
        }
    }

    private fun readGzipText(assetPath: String): String? = runCatching {
        openAsset(assetPath).use { raw ->
            GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }.getOrNull()

    fun isLoaded(): Boolean = loaded

    fun stats(): ObdexCoverageStats = ObdexCoverageStats(
        loaded = loaded,
        totalCodes = indexList.size,
        diyCodes = indexList.count { it.diyPossible },
        limpCodes = indexList.count { it.limpModePossible },
        pidCount = pidSpecs.size,
        loadedShards = shardCache.size,
    )

    fun lookupIndex(code: String): ObdexIndexEntry? =
        indexByCode[code.trim().uppercase(Locale.US)]

    suspend fun lookupDetail(code: String): ObdexDetail? {
        ensureLoaded()
        val clean = code.trim().uppercase(Locale.US)
        val idx = indexByCode[clean] ?: return null
        val prefix = ObdexMapper.shardPrefixForCode(clean) ?: return null
        val payload = ensureShardLoaded(prefix)[clean] ?: return null
        return ObdexDetail(
            index = idx,
            description = payload.description,
            affectedComponents = payload.affectedComponents,
            causes = payload.causes,
            symptoms = payload.symptoms,
            relatedCodes = payload.relatedCodes,
            sources = payload.sources,
            reviewedDate = payload.reviewedDate,
        )
    }

    fun searchIndex(
        query: String,
        filter: ObdexFilter = ObdexFilter.ALL,
        limit: Int = 100,
    ): List<ObdexIndexEntry> {
        val q = query.trim().lowercase(Locale.US)
        return indexList.asSequence()
            .filter { e ->
                when (filter) {
                    ObdexFilter.ALL -> true
                    ObdexFilter.DIY -> e.diyPossible
                    ObdexFilter.LIMP -> e.limpModePossible
                    ObdexFilter.POWERTRAIN -> e.categoryCode == "p"
                    ObdexFilter.CHASSIS -> e.categoryCode == "c"
                    ObdexFilter.BODY -> e.categoryCode == "b"
                    ObdexFilter.NETWORK -> e.categoryCode == "n"
                }
            }
            .filter { e ->
                q.isEmpty() ||
                    e.code.lowercase(Locale.US).contains(q) ||
                    e.title.lowercase(Locale.US).contains(q) ||
                    e.categoryLabel.lowercase(Locale.US).contains(q)
            }
            .take(limit)
            .toList()
    }

    fun allPidSpecs(): List<ObdexPidSpec> = pidSpecs

    fun pidSpecsMap(): Map<String, ObdexPidSpec> = pidSpecsByKey
}
