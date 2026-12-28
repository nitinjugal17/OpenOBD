package com.example.openobd.data.vpic

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.openobd.domain.vpic.NhtsaModelEntry
import com.example.openobd.domain.vpic.NhtsaOfflineDbStatus
import com.example.openobd.domain.vpic.NhtsaVpicParser
import com.example.openobd.domain.vpic.NhtsaVpicVinResult
import com.example.openobd.domain.vpic.NhtsaWmiResult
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
 * Offline-first repository for the completely free, zero-key **NHTSA vPIC REST API**
 * (`https://vpic.nhtsa.dot.gov/api/`):
 * - Caches every decoded 17-digit VIN & 3-char WMI persistently on-device (`filesDir/nhtsa_vpic/`).
 * - Optionally accepts a user-imported standalone vPIC SQLite `.db` dump (converted from NHTSA's
 *   official MS SQL / PostgreSQL releases, e.g. via `vpic-dl`) so the APK stays lean without
 *   bundling a 67 MB dump.
 */
class NhtsaVpicRepository(
    context: Context,
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val baseDir = File(appContext.filesDir, "nhtsa_vpic")
    private val vinCacheFile = File(baseDir, "vin_cache.json")
    private val wmiCacheFile = File(baseDir, "wmi_cache.json")
    private val localDbFile = File(baseDir, "vpic_local.db")

    private var vinCache: MutableMap<String, NhtsaVpicVinResult>? = null
    private var wmiCache: MutableMap<String, List<NhtsaWmiResult>>? = null

    suspend fun decodeVin(
        rawVin: String,
        forceRefresh: Boolean = false,
    ): Result<NhtsaVpicVinResult> = withContext(Dispatchers.IO) {
        val vin = NhtsaVpicParser.normalizeVin(rawVin)
        if (!NhtsaVpicParser.isValidVinFormat(vin)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid 17-character VIN (no I, O, or Q)."))
        }
        val cached = mutex.withLock { ensureCachesLoaded(); vinCache?.get(vin) }
        if (cached != null && !forceRefresh) {
            return@withContext Result.success(cached.copy(sourceLabel = "OFFLINE CACHE"))
        }
        try {
            val url = "$BASE_URL/vehicles/DecodeVinValuesExtended/${URLEncoder.encode(vin, "UTF-8")}?format=json"
            val body = httpGet(url)
            val parsed = NhtsaVpicParser.parseDecodeVinValuesExtended(body, vin).getOrThrow()
            mutex.withLock {
                ensureCachesLoaded()
                val map = vinCache ?: linkedMapOf<String, NhtsaVpicVinResult>().also { vinCache = it }
                map[vin] = parsed
                while (map.size > MAX_CACHE_ENTRIES) {
                    val oldest = map.entries.minByOrNull { it.value.fetchedAtMs }?.key ?: break
                    map.remove(oldest)
                }
                persistAtomic(vinCacheFile, json.encodeToString(map.toMap()))
            }
            Result.success(parsed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (cached != null) {
                Result.success(cached.copy(sourceLabel = "OFFLINE CACHE (API unreachable)"))
            } else {
                // Attempt optional local SQLite WMI/make fallback before returning network error
                val offlineHint = queryLocalSqliteWmi(vin.take(3))
                if (offlineHint != null) {
                    Result.success(
                        NhtsaVpicVinResult(
                            vin = vin,
                            make = offlineHint.make,
                            manufacturer = offlineHint.manufacturerName,
                            vehicleType = offlineHint.vehicleType,
                            note = "Matched WMI from local standalone vPIC SQLite dump (API offline).",
                            fetchedAtMs = System.currentTimeMillis(),
                            sourceLabel = "LOCAL SQLITE",
                        ),
                    )
                } else {
                    Result.failure(t)
                }
            }
        }
    }

    suspend fun decodeWmi(
        rawWmi: String,
        forceRefresh: Boolean = false,
    ): Result<List<NhtsaWmiResult>> = withContext(Dispatchers.IO) {
        val wmi = NhtsaVpicParser.normalizeVin(rawWmi).take(3)
        if (wmi.length < 3) {
            return@withContext Result.failure(IllegalArgumentException("Enter a 3-character WMI (first 3 characters of VIN)."))
        }
        val cached = mutex.withLock { ensureCachesLoaded(); wmiCache?.get(wmi) }
        if (!cached.isNullOrEmpty() && !forceRefresh) {
            return@withContext Result.success(cached.map { it.copy(sourceLabel = "OFFLINE CACHE") })
        }
        try {
            val url = "$BASE_URL/vehicles/DecodeWMI/${URLEncoder.encode(wmi, "UTF-8")}?format=json"
            val body = httpGet(url)
            val parsed = NhtsaVpicParser.parseDecodeWmi(body, wmi).getOrThrow()
            if (parsed.isNotEmpty()) {
                mutex.withLock {
                    ensureCachesLoaded()
                    val map = wmiCache ?: linkedMapOf<String, List<NhtsaWmiResult>>().also { wmiCache = it }
                    map[wmi] = parsed
                    while (map.size > MAX_CACHE_ENTRIES) {
                        val first = map.keys.firstOrNull() ?: break
                        map.remove(first)
                    }
                    persistAtomic(wmiCacheFile, json.encodeToString(map.toMap()))
                }
            }
            Result.success(parsed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (!cached.isNullOrEmpty()) {
                Result.success(cached.map { it.copy(sourceLabel = "OFFLINE CACHE (API unreachable)") })
            } else {
                val local = queryLocalSqliteWmi(wmi)
                if (local != null) Result.success(listOf(local)) else Result.failure(t)
            }
        }
    }

    suspend fun getModelsForMakeYear(make: String, year: Int): Result<List<NhtsaModelEntry>> =
        withContext(Dispatchers.IO) {
            val cleanMake = make.trim()
            if (cleanMake.length < 2) {
                return@withContext Result.failure(IllegalArgumentException("Enter a vehicle make (e.g. Honda, Toyota, Ford)."))
            }
            if (year !in 1981..2030) {
                return@withContext Result.failure(IllegalArgumentException("Enter a model year between 1981 and 2030."))
            }
            try {
                val encMake = URLEncoder.encode(cleanMake, "UTF-8").replace("+", "%20")
                val url = "$BASE_URL/vehicles/GetModelsForMakeYear/make/$encMake/modelyear/$year?format=json"
                val body = httpGet(url)
                NhtsaVpicParser.parseModelsForMakeYear(body)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    suspend fun listCachedVins(): List<NhtsaVpicVinResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureCachesLoaded()
            vinCache?.values?.sortedByDescending { it.fetchedAtMs }.orEmpty()
        }
    }

    suspend fun lookupCachedVin(rawVin: String): NhtsaVpicVinResult? = withContext(Dispatchers.IO) {
        val vin = NhtsaVpicParser.normalizeVin(rawVin)
        mutex.withLock {
            ensureCachesLoaded()
            vinCache?.get(vin)
        }
    }

    suspend fun importOfflineSqliteDb(uri: Uri): Result<NhtsaOfflineDbStatus> = withContext(Dispatchers.IO) {
        val tmp = File(baseDir, "vpic_local.db.tmp")
        try {
            baseDir.mkdirs()
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalArgumentException("Unable to open selected SQLite file")

            // Validate readable SQLite schema before replacing any existing DB
            val tables = inspectSqliteTables(tmp)
            if (tables.isEmpty()) {
                throw IllegalArgumentException("Selected file is not a valid SQLite database or contains no tables.")
            }
            mutex.withLock {
                if (!tmp.renameTo(localDbFile)) {
                    tmp.copyTo(localDbFile, overwrite = true)
                    tmp.delete()
                }
            }
            Result.success(
                NhtsaOfflineDbStatus(
                    isInstalled = true,
                    fileName = localDbFile.name,
                    sizeBytes = localDbFile.length(),
                    detectedTables = tables,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    suspend fun removeOfflineSqliteDb() = withContext(Dispatchers.IO) {
        runCatching { localDbFile.delete() }
    }

    suspend fun offlineDbStatus(): NhtsaOfflineDbStatus = withContext(Dispatchers.IO) {
        if (!localDbFile.exists() || localDbFile.length() == 0L) {
            return@withContext NhtsaOfflineDbStatus(isInstalled = false)
        }
        val tables = runCatching { inspectSqliteTables(localDbFile) }.getOrDefault(emptyList())
        NhtsaOfflineDbStatus(
            isInstalled = tables.isNotEmpty(),
            fileName = localDbFile.name,
            sizeBytes = localDbFile.length(),
            detectedTables = tables,
        )
    }

    private fun inspectSqliteTables(file: File): List<String> {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return db.use {
            val out = mutableListOf<String>()
            it.rawQuery("SELECT name FROM sqlite_master WHERE type='table' ORDER BY name LIMIT 30", null).use { cur ->
                while (cur.moveToNext()) out.add(cur.getString(0))
            }
            out
        }
    }

    /** Best-effort read-only lookup across common standalone vPIC SQLite dump schemas (`wmi` / `WMI` / `Manufacturer`). */
    private fun queryLocalSqliteWmi(wmi: String): NhtsaWmiResult? {
        if (!localDbFile.exists() || wmi.length < 3) return null
        return runCatching {
            val db = SQLiteDatabase.openDatabase(localDbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            db.use { conn ->
                val tables = mutableListOf<String>()
                conn.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cur ->
                    while (cur.moveToNext()) tables.add(cur.getString(0))
                }
                val wmiTable = tables.firstOrNull { it.equals("wmi", ignoreCase = true) } ?: return null
                conn.rawQuery("SELECT * FROM \"$wmiTable\" WHERE UPPER(wmi) = ? LIMIT 1", arrayOf(wmi.uppercase(Locale.US))).use { cur ->
                    if (!cur.moveToFirst()) return null
                    val names = cur.columnNames.map { it.lowercase(Locale.US) }
                    fun col(vararg aliases: String): String {
                        val idx = names.indexOfFirst { n -> aliases.any { it.equals(n, ignoreCase = true) } }
                        return if (idx >= 0 && !cur.isNull(idx)) cur.getString(idx).orEmpty() else ""
                    }
                    NhtsaWmiResult(
                        wmi = wmi.uppercase(Locale.US),
                        commonName = col("commonname", "common_name", "name"),
                        make = col("make", "make_name"),
                        manufacturerName = col("manufacturer", "manufacturername", "manufacturer_name", "name"),
                        vehicleType = col("vehicletype", "vehicle_type"),
                        fetchedAtMs = System.currentTimeMillis(),
                        sourceLabel = "LOCAL SQLITE",
                    )
                }
            }
        }.getOrNull()
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        mutex.withLock {
            vinCache = linkedMapOf()
            wmiCache = linkedMapOf()
            runCatching { vinCacheFile.delete() }
            runCatching { wmiCacheFile.delete() }
        }
    }

    private fun ensureCachesLoaded() {
        if (vinCache == null) {
            vinCache = runCatching {
                if (vinCacheFile.exists()) {
                    json.decodeFromString<Map<String, NhtsaVpicVinResult>>(vinCacheFile.readText(Charsets.UTF_8)).toMutableMap()
                } else {
                    linkedMapOf()
                }
            }.getOrDefault(linkedMapOf())
        }
        if (wmiCache == null) {
            wmiCache = runCatching {
                if (wmiCacheFile.exists()) {
                    json.decodeFromString<Map<String, List<NhtsaWmiResult>>>(wmiCacheFile.readText(Charsets.UTF_8)).toMutableMap()
                } else {
                    linkedMapOf()
                }
            }.getOrDefault(linkedMapOf())
        }
    }

    private fun persistAtomic(target: File, content: String) {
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
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "OpenOBD-AI/1.0")
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("NHTSA vPIC HTTP ${resp.code}: ${resp.message}")
            }
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        const val BASE_URL = "https://vpic.nhtsa.dot.gov/api"
        private const val MAX_CACHE_ENTRIES = 200

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
