package com.example.openobd.data.vpic

import android.content.Context
import com.example.openobd.domain.vpic.RepairGuideDetail
import com.example.openobd.domain.vpic.RepairGuideParser
import com.example.openobd.domain.vpic.RepairGuideSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Offline-first repository for step-by-step automotive repair guides via **iFixit API 2.0**
 * (`https://www.ifixit.com/api/2.0/`, optional Bearer key, optional custom HTTPS base URL
 * for self-hosted FixIt-compatible backends).
 *
 * Every viewed guide and search result is cached atomically under `filesDir/repair_guides/`
 * so repair instructions remain accessible completely offline in the garage.
 */
class RepairGuideRepository(
    context: Context,
    private val apiKeyProvider: () -> String = { "" },
    private val baseUrlProvider: () -> String = { RepairGuideParser.DEFAULT_IFIXIT_BASE_URL },
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val baseDir = File(appContext.filesDir, "repair_guides")
    private val searchCacheFile = File(baseDir, "search_cache.json")

    suspend fun searchGuides(
        rawQuery: String,
        forceRefresh: Boolean = false,
        limit: Int = 20,
    ): Result<List<RepairGuideSummary>> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Enter at least 2 characters to search repair guides."))
        }
        val key = query.lowercase(Locale.US)
        val cached = mutex.withLock { readSearchCache()[key] }
        if (!cached.isNullOrEmpty() && !forceRefresh) {
            return@withContext Result.success(cached.map { it.copy(sourceLabel = "OFFLINE CACHE") })
        }
        try {
            val base = RepairGuideParser.sanitizeBaseUrl(baseUrlProvider())
            val enc = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
            val url = "$base/suggest/$enc?doctypes=guide&limit=${limit.coerceIn(5, 30)}"
            val body = httpGet(url)
            val sourceLabel = if (base == RepairGuideParser.DEFAULT_IFIXIT_BASE_URL) "iFixit API 2.0" else "Custom Guide API"
            val parsed = RepairGuideParser.parseSuggestResults(body, sourceLabel).getOrThrow()
            mutex.withLock {
                val map = readSearchCache().toMutableMap()
                map[key] = parsed
                while (map.size > MAX_SEARCH_ENTRIES) {
                    val first = map.keys.firstOrNull() ?: break
                    map.remove(first)
                }
                writeAtomic(searchCacheFile, json.encodeToString(map))
            }
            Result.success(parsed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (!cached.isNullOrEmpty()) {
                Result.success(cached.map { it.copy(sourceLabel = "OFFLINE CACHE (API unreachable)") })
            } else {
                Result.failure(t)
            }
        }
    }

    suspend fun getGuideDetail(
        guideId: Long,
        forceRefresh: Boolean = false,
    ): Result<RepairGuideDetail> = withContext(Dispatchers.IO) {
        val file = File(baseDir, "guide_$guideId.json")
        val cached = mutex.withLock {
            if (file.exists()) {
                runCatching { json.decodeFromString<RepairGuideDetail>(file.readText(Charsets.UTF_8)) }.getOrNull()
            } else {
                null
            }
        }
        if (cached != null && !forceRefresh) {
            return@withContext Result.success(cached.copy(isFromCache = true))
        }
        try {
            val base = RepairGuideParser.sanitizeBaseUrl(baseUrlProvider())
            val url = "$base/guides/$guideId"
            val body = httpGet(url)
            val sourceLabel = if (base == RepairGuideParser.DEFAULT_IFIXIT_BASE_URL) "iFixit API 2.0" else "Custom Guide API"
            val detail = RepairGuideParser.parseGuideDetail(body, sourceLabel = sourceLabel).getOrThrow()
            mutex.withLock {
                writeAtomic(file, json.encodeToString(detail))
            }
            Result.success(detail)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (cached != null) Result.success(cached.copy(isFromCache = true)) else Result.failure(t)
        }
    }

    suspend fun listCachedGuides(): List<RepairGuideDetail> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!baseDir.exists()) return@withLock emptyList()
            baseDir.listFiles { f -> f.name.startsWith("guide_") && f.name.endsWith(".json") }
                .orEmpty()
                .mapNotNull { f ->
                    runCatching { json.decodeFromString<RepairGuideDetail>(f.readText(Charsets.UTF_8)) }.getOrNull()
                }
                .sortedByDescending { it.fetchedAtMs }
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { searchCacheFile.delete() }
            baseDir.listFiles { f -> f.name.startsWith("guide_") && f.name.endsWith(".json") }
                ?.forEach { runCatching { it.delete() } }
        }
    }

    private fun readSearchCache(): Map<String, List<RepairGuideSummary>> =
        runCatching {
            if (searchCacheFile.exists()) {
                json.decodeFromString<Map<String, List<RepairGuideSummary>>>(searchCacheFile.readText(Charsets.UTF_8))
            } else {
                emptyMap()
            }
        }.getOrDefault(emptyMap())

    private fun writeAtomic(target: File, content: String) {
        runCatching {
            baseDir.mkdirs()
            val tmp = File(baseDir, "${target.name}.tmp")
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun httpGet(url: String): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "OpenOBD-AI/1.0")
            .header("Accept", "application/json")
        val token = apiKeyProvider().trim()
        if (token.isNotEmpty()) {
            builder.header("Authorization", "Bearer $token")
        }
        httpClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Repair Guide API HTTP ${resp.code}: ${resp.message}")
            }
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        private const val MAX_SEARCH_ENTRIES = 60

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
