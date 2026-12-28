package com.example.openobd.data.opendbc

import android.content.Context
import com.example.openobd.domain.opendbc.DbcCachedRecord
import com.example.openobd.domain.opendbc.DbcFile
import com.example.openobd.domain.opendbc.DbcIndexEntry
import com.example.openobd.domain.opendbc.DbcIndexSnapshot
import com.example.openobd.domain.opendbc.DbcSyncMetadata
import com.example.openobd.domain.opendbc.DbcSyncResult
import com.example.openobd.domain.opendbc.OpendbcFingerprintMatch
import com.example.openobd.domain.opendbc.OpendbcFingerprinter
import com.example.openobd.domain.opendbc.OpendbcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Offline-first repository and dynamic GitHub sync client for `commaai/opendbc` (MIT License).
 * Bundles all 92 standalone & expanded vehicle DBCs (`5,612` messages, `43,414` signals) in
 * `assets/opendbc/dbcs.bin` (`783.3 KB` gzipped), supports `If-None-Match` ETag updates from
 * `raw.githubusercontent.com/commaai/opendbc/master/...`, persists the active CAN sniffer DBC
 * selection, and supports validated custom `.dbc` imports.
 */
class OpendbcRepository private constructor(
    private val context: Context?,
    private val baseDir: File,
    private val httpClient: OkHttpClient,
    private val rawBaseUrl: String = GITHUB_RAW_BASE,
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        baseDir = File(context.applicationContext.filesDir, DIR_NAME),
        httpClient = defaultClient(),
    )

    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Volatile
    private var cachedIndex: DbcIndexSnapshot? = null

    @Volatile
    private var cachedMeta: DbcSyncMetadata? = null

    @Volatile
    private var bundleExtracted = false

    @Volatile
    private var cachedArbIdMap: Map<String, Set<Int>>? = null

    private val parsedCache = LinkedHashMap<String, DbcFile>(6, 0.75f, true)

    private val dbcsDir: File get() = File(baseDir, "dbcs")
    private val metaFile: File get() = File(baseDir, "metadata.json")
    private val markerFile: File get() = File(baseDir, "bundle.meta")

    suspend fun loadIndex(): DbcIndexSnapshot = withContext(Dispatchers.IO) {
        cachedIndex?.let { return@withContext it }
        mutex.withLock {
            cachedIndex?.let { return@withLock it }
            ensureBundleExtractedLocked()
            val ctx = context ?: return@withLock DbcIndexSnapshot()
            val loaded = runCatching {
                val text = readGzipAsset(ctx, INDEX_ASSET_PATH, MAX_INDEX_BYTES)
                json.decodeFromString<DbcIndexSnapshot>(text)
            }.getOrElse { DbcIndexSnapshot() }
            cachedIndex = loaded
            loaded
        }
    }

    suspend fun loadMetadata(): DbcSyncMetadata = withContext(Dispatchers.IO) {
        cachedMeta?.let { return@withContext it }
        mutex.withLock { loadMetaLocked() }
    }

    suspend fun setActiveSnifferDbc(name: String?) = withContext(Dispatchers.IO) {
        val safe = name?.let { sanitizeName(it) }
        mutex.withLock {
            val prev = loadMetaLocked()
            saveMetaLocked(prev.copy(activeSnifferDbc = safe))
        }
    }

    suspend fun loadDbc(name: String): DbcFile? = withContext(Dispatchers.IO) {
        val safe = sanitizeName(name) ?: return@withContext null
        mutex.withLock {
            parsedCache[safe]?.let { return@withLock it }
            ensureBundleExtractedLocked()
            val f = safeDbcFile(safe) ?: return@withLock null
            if (!f.exists()) return@withLock null
            val parsed = runCatching { OpendbcParser.parse(safe, f.readText()) }.getOrNull() ?: return@withLock null
            if (parsed.messageCount == 0) return@withLock null
            putParsedCacheLocked(safe, parsed)
            parsed
        }
    }

    suspend fun findMatchingEntries(
        vehicleHint: String,
        limit: Int = 5,
        fuelHintTokens: Set<String> = emptySet(),
    ): List<DbcIndexEntry> {
        val tokens = vehicleHint.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()
        val entries = loadIndex().entries.filter { OpendbcFingerprinter.isVehicleDbc(it) }
        return entries.mapNotNull { entry ->
            val hay = "${entry.make} ${entry.title} ${entry.name}".lowercase(Locale.US)
            val hits = tokens.count { hay.contains(it) }
            if (hits == 0) null else {
                val fuelBonus = if (fuelHintTokens.isNotEmpty() && fuelHintTokens.any { hay.contains(it) }) 15 else 0
                entry to (hits * 100 + (if (hay.contains(tokens.first())) 10 else 0) + fuelBonus)
            }
        }
            .sortedWith(compareByDescending<Pair<DbcIndexEntry, Int>> { it.second }.thenByDescending { it.first.sigCount })
            .take(limit)
            .map { it.first }
    }

    /** Lazily builds & caches `{ dbcName -> Set<arbId> }` across all bundled/custom DBCs for CAN fingerprinting. */
    suspend fun loadArbIdIndex(): Map<String, Set<Int>> = withContext(Dispatchers.IO) {
        cachedArbIdMap?.let { return@withContext it }
        val entries = loadIndex().entries
        mutex.withLock {
            cachedArbIdMap?.let { return@withLock it }
            ensureBundleExtractedLocked()
            val out = HashMap<String, Set<Int>>(entries.size)
            for (entry in entries) {
                if (!OpendbcFingerprinter.isVehicleDbc(entry)) continue
                val f = safeDbcFile(entry.name) ?: continue
                if (!f.exists()) continue
                val ids = runCatching { OpendbcFingerprinter.extractArbIdsFromDbcText(f.readText()) }.getOrDefault(emptySet())
                if (ids.isNotEmpty()) out[entry.name] = ids
            }
            cachedArbIdMap = out
            out
        }
    }

    /** Fingerprints observed CAN arbitration IDs against all vehicle DBCs using IDF-weighted overlap. */
    suspend fun fingerprintCanIds(
        observedHexIds: Iterable<String>,
        makeHint: String = "",
        fuelHintTokens: Set<String> = emptySet(),
        limit: Int = 5,
    ): List<OpendbcFingerprintMatch> = withContext(Dispatchers.IO) {
        val observed = OpendbcFingerprinter.parseHexArbIds(observedHexIds)
        if (observed.isEmpty()) return@withContext emptyList()
        val entries = loadIndex().entries
        val index = loadArbIdIndex()
        OpendbcFingerprinter.match(
            observedIds = observed,
            entries = entries,
            dbcArbIdMap = index,
            makeHint = makeHint,
            fuelHintTokens = fuelHintTokens,
            limit = limit,
        )
    }

    /**
     * Fetches the latest raw DBC file from `commaai/opendbc` on GitHub using `If-None-Match`.
     * Validates that at least one `BO_` message parses before atomically replacing offline storage.
     */
    suspend fun syncDbcFromGitHub(entry: DbcIndexEntry): DbcSyncResult = withContext(Dispatchers.IO) {
        val safe = sanitizeName(entry.name)
            ?: return@withContext DbcSyncResult(failed = 1, message = "Invalid DBC name.")
        if (entry.remotePath.isBlank() || entry.remotePath.contains("..")) {
            return@withContext DbcSyncResult(failed = 1, message = "No remote path for custom DBC $safe.")
        }
        val prevMeta = loadMetadata()
        val existing = prevMeta.records[safe]
        val url = "$rawBaseUrl/commaai/opendbc/master/${entry.remotePath}"

        try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
            val prevEtag = existing?.etag.orEmpty()
            if (prevEtag.isNotBlank()) reqBuilder.header("If-None-Match", prevEtag)

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val etag = resp.header("ETag").orEmpty()
                val now = System.currentTimeMillis()
                when {
                    resp.code == 304 -> DbcSyncResult(notModified = 1, message = "$safe is already up to date (HTTP 304).")
                    resp.isSuccessful -> {
                        val body = readStreamLimited(resp.body?.byteStream(), MAX_DBC_BYTES)
                            ?: return@withContext DbcSyncResult(failed = 1, offlineFallback = existing != null, message = "Empty response for $safe.")
                        val parsed = runCatching { OpendbcParser.parse(safe, body) }.getOrNull()
                        if (parsed == null || parsed.messageCount == 0) {
                            return@withContext DbcSyncResult(
                                failed = 1,
                                offlineFallback = existing != null,
                                message = "Upstream $safe failed DBC validation; kept offline copy.",
                            )
                        }
                        mutex.withLock {
                            val target = safeDbcFile(safe) ?: return@withContext DbcSyncResult(failed = 1, message = "Rejected unsafe path.")
                            target.parentFile?.mkdirs()
                            atomicWrite(target, body)
                            putParsedCacheLocked(safe, parsed)
                            cachedArbIdMap = null
                            val m = loadMetaLocked()
                            val rec = DbcCachedRecord(
                                name = safe,
                                etag = etag,
                                syncedAtMs = now,
                                source = "GITHUB_SYNC",
                                msgCount = parsed.messageCount,
                                sigCount = parsed.totalSignals,
                            )
                            saveMetaLocked(m.copy(records = m.records + (safe to rec)))
                        }
                        DbcSyncResult(updated = 1, message = "Synced $safe: ${parsed.messageCount} msgs, ${parsed.totalSignals} signals.")
                    }
                    else -> DbcSyncResult(failed = 1, offlineFallback = existing != null, message = "Sync HTTP ${resp.code} for $safe — kept offline copy.")
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            DbcSyncResult(
                failed = 1,
                offlineFallback = existing != null,
                message = "Offline — keeping cached $safe (${e.message ?: "network error"}).",
            )
        }
    }

    suspend fun importCustomDbc(rawName: String, rawDbcText: String): Result<DbcFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safe = sanitizeName(rawName.removeSuffix(".dbc"))
                    ?: throw IllegalArgumentException("Invalid DBC name '$rawName'")
                require(rawDbcText.length <= MAX_DBC_BYTES) { "DBC text exceeds size limit ($MAX_DBC_BYTES bytes)" }
                val parsed = OpendbcParser.parse(safe, rawDbcText)
                require(parsed.messageCount > 0) { "No valid BO_ CAN messages found in DBC" }
                mutex.withLock {
                    val target = safeDbcFile(safe) ?: throw SecurityException("Unsafe DBC path")
                    target.parentFile?.mkdirs()
                    atomicWrite(target, rawDbcText)
                    putParsedCacheLocked(safe, parsed)
                    cachedArbIdMap = null
                    val m = loadMetaLocked()
                    val rec = DbcCachedRecord(
                        name = safe,
                        syncedAtMs = System.currentTimeMillis(),
                        source = "CUSTOM_IMPORT",
                        msgCount = parsed.messageCount,
                        sigCount = parsed.totalSignals,
                    )
                    saveMetaLocked(m.copy(records = m.records + (safe to rec)))
                }
                parsed
            }
        }

    private fun ensureBundleExtractedLocked() {
        if (bundleExtracted) return
        val ctx = context ?: run {
            bundleExtracted = true
            return
        }
        baseDir.mkdirs()
        dbcsDir.mkdirs()
        if (markerFile.exists() && runCatching { markerFile.readText().trim() }.getOrNull() == BUNDLE_VERSION) {
            bundleExtracted = true
            return
        }
        runCatching {
            val raw = readGzipAsset(ctx, DBCS_ASSET_PATH, MAX_BUNDLE_RAW_BYTES)
            val map = json.decodeFromString<Map<String, String>>(raw)
            val meta = loadMetaLocked()
            val updated = meta.records.toMutableMap()
            val now = System.currentTimeMillis()
            for ((name, text) in map) {
                val safe = sanitizeName(name) ?: continue
                val existing = updated[safe]
                val target = safeDbcFile(safe) ?: continue
                if (existing != null && existing.source != "BUNDLED" && target.exists()) continue
                if (!target.exists()) {
                    target.parentFile?.mkdirs()
                    atomicWrite(target, text)
                }
                if (safe !in updated) {
                    updated[safe] = DbcCachedRecord(name = safe, syncedAtMs = now, source = "BUNDLED")
                }
            }
            saveMetaLocked(meta.copy(records = updated))
            atomicWrite(markerFile, BUNDLE_VERSION)
        }
        bundleExtracted = true
    }

    private fun loadMetaLocked(): DbcSyncMetadata {
        cachedMeta?.let { return it }
        val loaded = if (metaFile.exists()) {
            runCatching { json.decodeFromString<DbcSyncMetadata>(metaFile.readText()) }
                .getOrNull() ?: DbcSyncMetadata()
        } else {
            DbcSyncMetadata()
        }
        cachedMeta = loaded
        return loaded
    }

    private fun saveMetaLocked(meta: DbcSyncMetadata) {
        baseDir.mkdirs()
        atomicWrite(metaFile, json.encodeToString(meta))
        cachedMeta = meta
    }

    private fun putParsedCacheLocked(name: String, dbc: DbcFile) {
        parsedCache[name] = dbc
        while (parsedCache.size > 6) {
            val oldest = parsedCache.entries.firstOrNull()?.key ?: break
            parsedCache.remove(oldest)
        }
    }

    private fun safeDbcFile(safeName: String): File? {
        val root = dbcsDir.canonicalFile
        val target = File(dbcsDir, "$safeName.dbc").canonicalFile
        return if (target.path.startsWith(root.path + File.separator)) target else null
    }

    private fun readGzipAsset(ctx: Context, path: String, maxBytes: Int): String =
        ctx.assets.open(path).use { input ->
            GZIPInputStream(input, 32 * 1024).use { gz ->
                readStreamLimited(gz, maxBytes).orEmpty()
            }
        }

    private fun readStreamLimited(input: java.io.InputStream?, maxBytes: Int): String? {
        if (input == null) return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            require(total <= maxBytes) { "DBC payload exceeded safety limit ($maxBytes bytes)" }
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun atomicWrite(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    companion object {
        const val DIR_NAME = "opendbc"
        const val INDEX_ASSET_PATH = "opendbc/index.bin"
        const val DBCS_ASSET_PATH = "opendbc/dbcs.bin"
        const val GITHUB_RAW_BASE = "https://raw.githubusercontent.com"
        private const val BUNDLE_VERSION = "opendbc-dfc2b59-92"
        private const val USER_AGENT = "OpenOBD-AI-Android (+https://github.com/nitinjugal17/OpenOBD)"
        private const val MAX_INDEX_BYTES = 512 * 1024
        private const val MAX_BUNDLE_RAW_BYTES = 16 * 1024 * 1024
        private const val MAX_DBC_BYTES = 4 * 1024 * 1024
        private val SAFE_NAME_REGEX = Regex("^[A-Za-z0-9._-]+$")

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        fun sanitizeName(raw: String): String? {
            val s = raw.trim().removeSuffix(".dbc")
            if (s.isEmpty() || s == "." || s == ".." || s.contains("..")) return null
            return if (SAFE_NAME_REGEX.matches(s)) s else null
        }

        fun createForTesting(
            baseDir: File,
            httpClient: OkHttpClient,
            rawBaseUrl: String = GITHUB_RAW_BASE,
        ): OpendbcRepository = OpendbcRepository(
            context = null,
            baseDir = baseDir,
            httpClient = httpClient,
            rawBaseUrl = rawBaseUrl,
        )
    }
}
