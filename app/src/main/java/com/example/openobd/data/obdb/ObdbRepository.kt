package com.example.openobd.data.obdb

import android.content.Context
import com.example.openobd.domain.obdb.ObdbCacheSource
import com.example.openobd.domain.obdb.ObdbCachedRecord
import com.example.openobd.domain.obdb.ObdbCatalogEntry
import com.example.openobd.domain.obdb.ObdbCatalogSnapshot
import com.example.openobd.domain.obdb.ObdbSignalDecoder
import com.example.openobd.domain.obdb.ObdbSignalSet
import com.example.openobd.domain.obdb.ObdbSyncMetadata
import com.example.openobd.domain.obdb.ObdbSyncResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Offline-first repository and dynamic GitHub sync engine for OBDb (https://github.com/OBDb).
 *
 * Storage tiers (under `filesDir/obdb/`):
 * 1. Bundled offline assets (`assets/obdb/catalog.bin` with 940 vehicles + `starter_signalsets.bin` with 17 curated vehicles).
 * 2. Disk-cached dynamic updates from GitHub (`raw.githubusercontent.com` with `If-None-Match` ETags + delta org API refresh).
 * 3. Atomic temp-file writes validated via [ObdbSignalDecoder.parseSignalSetJson] so corrupt upstream payloads never break offline data.
 *
 * Licensed under CC BY-SA 4.0 for OBDb data; see THIRD_PARTY_NOTICES.md.
 */
class ObdbRepository private constructor(
    private val context: Context?,
    private val baseDir: File,
    private val httpClient: OkHttpClient,
    private val apiBaseUrl: String = GITHUB_API_BASE,
    private val rawBaseUrl: String = GITHUB_RAW_BASE,
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        baseDir = File(context.applicationContext.filesDir, DIR_NAME),
        httpClient = defaultOkHttpClient(),
    )

    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    @Volatile
    private var cachedCatalog: ObdbCatalogSnapshot? = null

    @Volatile
    private var cachedMetadata: ObdbSyncMetadata? = null

    @Volatile
    private var starterExtracted = false

    private val parsedSignalSetCache = LinkedHashMap<String, ObdbSignalSet>(12, 0.75f, true)

    private val catalogCacheFile: File get() = File(baseDir, "catalog_cache.json")
    private val metadataFile: File get() = File(baseDir, "metadata.json")
    private val signalsetsDir: File get() = File(baseDir, "signalsets")

    suspend fun loadCatalog(): ObdbCatalogSnapshot = withContext(Dispatchers.IO) {
        cachedCatalog?.let { return@withContext it }
        mutex.withLock {
            cachedCatalog?.let { return@withLock it }
            ensureStarterExtractedLocked()
            val fromDisk = if (catalogCacheFile.exists()) {
                runCatching { json.decodeFromString<ObdbCatalogSnapshot>(catalogCacheFile.readText()) }
                    .getOrNull()
                    ?.takeIf { it.vehicles.isNotEmpty() }
            } else {
                null
            }
            val loaded = fromDisk ?: loadBundledCatalogLocked()
            cachedCatalog = loaded
            loaded
        }
    }

    suspend fun loadMetadata(): ObdbSyncMetadata = withContext(Dispatchers.IO) {
        cachedMetadata?.let { return@withContext it }
        mutex.withLock {
            loadMetadataLocked()
        }
    }

    suspend fun setAutoSyncOnOpen(enabled: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = loadMetadataLocked().copy(autoSyncOnOpen = enabled)
            saveMetadataLocked(updated)
        }
    }

    suspend fun loadSignalSet(repo: String, variant: String = "default.json"): ObdbSignalSet? =
        withContext(Dispatchers.IO) {
            val safeRepo = sanitizeSegment(repo) ?: return@withContext null
            val safeVariant = sanitizeVariant(variant) ?: return@withContext null
            val cacheKey = "$safeRepo::$safeVariant"

            mutex.withLock {
                parsedSignalSetCache[cacheKey]?.let { return@withLock it }
                ensureStarterExtractedLocked()
                val file = safeSignalSetFile(safeRepo, safeVariant) ?: return@withLock null
                if (!file.exists()) return@withLock null
                val parsed = runCatching {
                    ObdbSignalDecoder.parseSignalSetJson(safeRepo, safeVariant, file.readText())
                }.getOrNull() ?: return@withLock null
                putParsedCacheLocked(cacheKey, parsed)
                parsed
            }
        }

    suspend fun loadBestSignalSetForYear(repo: String, modelYear: Int?): ObdbSignalSet? {
        val meta = loadMetadata()
        val variants = meta.records.values
            .filter { it.repo.equals(repo, ignoreCase = true) }
            .flatMap { listOf(it.variant) + it.availableVariants }
            .distinct()
        val localVariants = variants.filter { v ->
            val safeRepo = sanitizeSegment(repo) ?: return@filter false
            val safeVar = sanitizeVariant(v) ?: return@filter false
            safeSignalSetFile(safeRepo, safeVar)?.exists() == true
        }
        val target = if (localVariants.isNotEmpty()) {
            ObdbSignalDecoder.selectVariantFile(localVariants, modelYear)
        } else {
            "default.json"
        }
        return loadSignalSet(repo, target) ?: loadSignalSet(repo, "default.json")
    }

    /**
     * Delta-syncs the OBDb vehicle catalog from GitHub (`sort=updated`).
     * Stops paginating once cached `updatedAt` timestamps are reached, typically consuming only
     * 1 API call instead of 10 on repeat checks. Falls back gracefully when offline or rate-limited.
     */
    suspend fun syncCatalogFromGitHub(forceFull: Boolean = false): ObdbSyncResult =
        withContext(Dispatchers.IO) {
            val currentCatalog = loadCatalog()
            val currentMeta = loadMetadata()
            val existingByRepo = currentCatalog.vehicles.associateBy { it.repo }.toMutableMap()
            val newestCachedUpdatedAt = if (forceFull) {
                ""
            } else {
                currentCatalog.vehicles.mapNotNull { it.updatedAt.takeIf { s -> s.isNotBlank() } }.maxOrNull().orEmpty()
            }

            var rateRemaining: Int? = currentMeta.rateLimitRemaining
            var rateReset: Long? = currentMeta.rateLimitResetEpochSec
            var newEtag = currentMeta.catalogEtag
            var updatedCount = 0
            var page = 1
            var maxPages = if (forceFull) 12 else 4
            var notModified = false

            try {
                while (page <= maxPages) {
                    val url = "$apiBaseUrl/orgs/OBDb/repos?per_page=100&page=$page&type=public&sort=updated"
                    val reqBuilder = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/vnd.github+json")
                    if (page == 1 && !forceFull && currentMeta.catalogEtag.isNotBlank()) {
                        reqBuilder.header("If-None-Match", currentMeta.catalogEtag)
                    }

                    val respResult = executeGet(reqBuilder.build(), MAX_CATALOG_BYTES)
                    rateRemaining = respResult.rateLimitRemaining ?: rateRemaining
                    rateReset = respResult.rateLimitReset ?: rateReset

                    if (respResult.code == 304) {
                        notModified = true
                        break
                    }
                    if (respResult.code == 403 || respResult.code == 429) {
                        saveErrorMetadata(rateRemaining, rateReset, "GitHub API rate limit reached (remaining=${rateRemaining ?: 0}). Using offline catalog.")
                        return@withContext ObdbSyncResult(
                            offlineFallback = true,
                            rateLimitRemaining = rateRemaining,
                            message = "GitHub rate limit reached; using cached catalog (${currentCatalog.vehicles.size} vehicles).",
                        )
                    }
                    if (!respResult.isSuccessful || respResult.body == null) {
                        val msg = "Catalog sync HTTP ${respResult.code}; keeping offline catalog (${currentCatalog.vehicles.size} vehicles)."
                        saveErrorMetadata(rateRemaining, rateReset, msg)
                        return@withContext ObdbSyncResult(
                            failed = 1,
                            offlineFallback = true,
                            rateLimitRemaining = rateRemaining,
                            message = msg,
                        )
                    }
                    if (page == 1 && respResult.etag.isNotBlank()) {
                        newEtag = respResult.etag
                    }

                    val arr = runCatching { json.parseToJsonElement(respResult.body).jsonArray }.getOrNull()
                        ?: break
                    if (arr.isEmpty()) break

                    var hitOldEntry = false
                    for (el in arr) {
                        val obj = el as? JsonObject ?: continue
                        val repo = (obj["name"] as? JsonPrimitive)?.content ?: continue
                        if (repo.startsWith(".") || repo in NON_VEHICLE_REPOS || repo.contains(".community")) continue
                        if (sanitizeSegment(repo) == null) continue
                        val archived = (obj["archived"] as? JsonPrimitive)?.booleanOrNull ?: false
                        if (archived) {
                            existingByRepo.remove(repo)
                            continue
                        }
                        val updatedAt = (obj["updated_at"] as? JsonPrimitive)?.content.orEmpty()
                        if (!forceFull && newestCachedUpdatedAt.isNotBlank() && updatedAt.isNotBlank() && updatedAt <= newestCachedUpdatedAt) {
                            hitOldEntry = true
                            continue
                        }
                        val branch = (obj["default_branch"] as? JsonPrimitive)?.content.orEmpty().ifBlank { "main" }
                        val sizeKb = (obj["size"] as? JsonPrimitive)?.intOrNull ?: 0
                        val license = ((obj["license"] as? JsonObject)?.get("key") as? JsonPrimitive)?.content ?: "cc-by-sa-4.0"
                        val (make, model) = splitMakeModel(repo)
                        val entry = ObdbCatalogEntry(
                            repo = repo,
                            make = make,
                            model = model,
                            branch = branch,
                            updatedAt = updatedAt,
                            sizeKb = sizeKb,
                            license = license,
                        )
                        if (existingByRepo[repo] != entry) {
                            existingByRepo[repo] = entry
                            updatedCount++
                        }
                    }

                    if (hitOldEntry || arr.size < 100) break
                    page++
                }

                val now = System.currentTimeMillis()
                mutex.withLock {
                    if (!notModified) {
                        val merged = ObdbCatalogSnapshot(
                            fetchedAtMs = now,
                            source = "$apiBaseUrl/orgs/OBDb/repos",
                            etag = newEtag,
                            vehicles = existingByRepo.values.sortedBy { it.repo.lowercase(Locale.US) },
                        )
                        atomicWriteText(catalogCacheFile, json.encodeToString(merged))
                        cachedCatalog = merged
                    }
                    val meta = loadMetadataLocked().copy(
                        catalogLastSyncMs = if (!notModified) now else loadMetadataLocked().catalogLastSyncMs,
                        catalogLastCheckedMs = now,
                        catalogEtag = newEtag,
                        catalogSource = if (!notModified) "github" else loadMetadataLocked().catalogSource,
                        rateLimitRemaining = rateRemaining,
                        rateLimitResetEpochSec = rateReset,
                        lastError = null,
                    )
                    saveMetadataLocked(meta)
                }

                val total = cachedCatalog?.vehicles?.size ?: currentCatalog.vehicles.size
                ObdbSyncResult(
                    updated = updatedCount,
                    notModified = if (notModified || updatedCount == 0) 1 else 0,
                    rateLimitRemaining = rateRemaining,
                    message = when {
                        notModified -> "Catalog already up to date ($total vehicles, HTTP 304)."
                        updatedCount == 0 -> "Catalog checked — no newer vehicle updates ($total vehicles)."
                        else -> "Catalog synced: $updatedCount new/updated repo(s) ($total total)."
                    },
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val msg = "Offline mode — using cached catalog (${currentCatalog.vehicles.size} vehicles): ${e.message ?: "network unavailable"}"
                saveErrorMetadata(rateRemaining, rateReset, msg)
                ObdbSyncResult(
                    failed = 1,
                    offlineFallback = true,
                    rateLimitRemaining = rateRemaining,
                    message = msg,
                )
            }
        }

    /**
     * Fetches/updates `signalsets/v3/<variant>` for a single vehicle via `raw.githubusercontent.com`
     * (no 60 req/hr REST API limit!) using `If-None-Match` ETag caching and strict JSON validation.
     */
    suspend fun syncVehicleSignalSet(
        repo: String,
        branch: String = "main",
        variant: String = "default.json",
        remoteUpdatedAt: String = "",
    ): ObdbSyncResult = withContext(Dispatchers.IO) {
        val safeRepo = sanitizeSegment(repo)
            ?: return@withContext ObdbSyncResult(failed = 1, message = "Invalid repository name.")
        val safeBranch = sanitizeSegment(branch) ?: "main"
        val safeVariant = sanitizeVariant(variant)
            ?: return@withContext ObdbSyncResult(failed = 1, message = "Invalid signalset variant filename.")

        val meta = loadMetadata()
        val key = meta.recordKey(safeRepo, safeVariant)
        val existing = meta.records[key]
        val url = "$rawBaseUrl/OBDb/$safeRepo/$safeBranch/signalsets/v3/$safeVariant"

        try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
            if (!existing?.etag.isNullOrBlank()) {
                reqBuilder.header("If-None-Match", existing.etag)
            }
            val resp = executeGet(reqBuilder.build(), MAX_REMOTE_JSON_BYTES)
            val now = System.currentTimeMillis()

            when {
                resp.code == 304 -> {
                    mutex.withLock {
                        val m = loadMetadataLocked()
                        val updatedRecord = (m.records[key] ?: ObdbCachedRecord(repo = safeRepo, variant = safeVariant))
                            .copy(lastCheckedMs = now)
                        saveMetadataLocked(m.copy(records = m.records + (key to updatedRecord), lastError = null))
                    }
                    ObdbSyncResult(notModified = 1, message = "$safeRepo ($safeVariant) is already up to date (HTTP 304).")
                }
                resp.isSuccessful && resp.body != null -> {
                    val parsed = runCatching {
                        ObdbSignalDecoder.parseSignalSetJson(safeRepo, safeVariant, resp.body)
                    }.getOrElse { parseErr ->
                        return@withContext ObdbSyncResult(
                            failed = 1,
                            offlineFallback = existing != null,
                            message = "Upstream $safeRepo JSON failed validation (${parseErr.message}); kept offline copy.",
                        )
                    }
                    mutex.withLock {
                        val target = safeSignalSetFile(safeRepo, safeVariant)
                            ?: return@withContext ObdbSyncResult(failed = 1, message = "Rejected unsafe cache path.")
                        target.parentFile?.mkdirs()
                        atomicWriteText(target, resp.body)
                        putParsedCacheLocked("$safeRepo::$safeVariant", parsed)

                        val m = loadMetadataLocked()
                        val prevVariants = m.records[key]?.availableVariants.orEmpty()
                        val rec = ObdbCachedRecord(
                            repo = safeRepo,
                            variant = safeVariant,
                            remoteUpdatedAt = remoteUpdatedAt.ifBlank { existing?.remoteUpdatedAt.orEmpty() },
                            etag = resp.etag,
                            syncedAtMs = now,
                            lastCheckedMs = now,
                            source = ObdbCacheSource.GITHUB_SYNC,
                            commandCount = parsed.commands.size,
                            signalCount = parsed.totalSignals,
                            availableVariants = (prevVariants + safeVariant).distinct().sorted(),
                        )
                        saveMetadataLocked(m.copy(records = m.records + (key to rec), lastError = null))
                    }
                    ObdbSyncResult(
                        updated = 1,
                        message = "Synced $safeRepo ($safeVariant): ${parsed.commands.size} cmds, ${parsed.totalSignals} signals.",
                    )
                }
                else -> {
                    val msg = "Sync HTTP ${resp.code} for $safeRepo ($safeVariant)" +
                        if (existing != null) " — kept offline copy." else "."
                    ObdbSyncResult(failed = 1, offlineFallback = existing != null, message = msg)
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            ObdbSyncResult(
                failed = 1,
                offlineFallback = existing != null,
                message = "Offline — could not reach GitHub for $safeRepo (${e.message ?: "network error"}).",
            )
        }
    }

    /** Discovers `signalsets/v3/<variant>.json` year-range override files for a vehicle repo. */
    suspend fun fetchAvailableVariants(repo: String, branch: String = "main"): List<String> =
        withContext(Dispatchers.IO) {
            val safeRepo = sanitizeSegment(repo) ?: return@withContext emptyList()
            val safeBranch = sanitizeSegment(branch) ?: "main"
            val url = "$apiBaseUrl/repos/OBDb/$safeRepo/contents/signalsets/v3?ref=$safeBranch"
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/vnd.github+json")
                    .build()
                val resp = executeGet(req, MAX_CATALOG_BYTES)
                if (!resp.isSuccessful || resp.body == null) return@runCatching emptyList()
                val arr = json.parseToJsonElement(resp.body) as? JsonArray ?: return@runCatching emptyList()
                val files = arr.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val name = (obj["name"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                    if (name.endsWith(".json", ignoreCase = true) && sanitizeVariant(name) != null) name else null
                }.sorted()
                if (files.isNotEmpty()) {
                    mutex.withLock {
                        val m = loadMetadataLocked()
                        val key = m.recordKey(safeRepo, "default.json")
                        val prev = m.records[key] ?: ObdbCachedRecord(repo = safeRepo, variant = "default.json")
                        saveMetadataLocked(
                            m.copy(
                                records = m.records + (key to prev.copy(availableVariants = files)),
                                rateLimitRemaining = resp.rateLimitRemaining ?: m.rateLimitRemaining,
                                rateLimitResetEpochSec = resp.rateLimitReset ?: m.rateLimitResetEpochSec,
                            ),
                        )
                    }
                }
                files
            }.getOrDefault(emptyList())
        }

    /** Updates all downloaded/bundled vehicles (up to [maxRepos]) using conditional ETag raw fetches. */
    suspend fun syncAllDownloadedVehicles(maxRepos: Int = 25): ObdbSyncResult =
        withContext(Dispatchers.IO) {
            val catalog = loadCatalog().vehicles.associateBy { it.repo }
            val targets = loadMetadata().records.values
                .sortedBy { it.lastCheckedMs }
                .take(maxRepos.coerceIn(1, 50))
            if (targets.isEmpty()) {
                return@withContext ObdbSyncResult(message = "No downloaded signalsets to update yet.")
            }

            var updated = 0
            var notMod = 0
            var failed = 0
            for (rec in targets) {
                val branch = catalog[rec.repo]?.branch ?: "main"
                val remoteUpd = catalog[rec.repo]?.updatedAt.orEmpty()
                val r = syncVehicleSignalSet(rec.repo, branch, rec.variant, remoteUpd)
                updated += r.updated
                notMod += r.notModified
                failed += r.failed
            }
            ObdbSyncResult(
                updated = updated,
                notModified = notMod,
                failed = failed,
                offlineFallback = failed > 0 && updated == 0 && notMod == 0,
                message = "Checked ${targets.size} vehicle(s): $updated updated, $notMod unchanged, $failed offline/failed.",
            )
        }

    /** Imports and validates a local OBDb v3 JSON file (e.g. a fork or draft vehicle definition). */
    suspend fun importLocalSignalSet(
        repo: String,
        variant: String = "default.json",
        rawJson: String,
    ): Result<ObdbSignalSet> = withContext(Dispatchers.IO) {
        runCatching {
            val safeRepo = sanitizeSegment(repo)
                ?: throw IllegalArgumentException("Invalid vehicle name '$repo' (use letters, digits, '-', '_', '.')")
            val safeVariant = sanitizeVariant(variant)
                ?: throw IllegalArgumentException("Variant must end with .json")
            require(rawJson.length <= MAX_REMOTE_JSON_BYTES) {
                "Signalset JSON exceeds $MAX_REMOTE_JSON_BYTES bytes safety limit"
            }
            val parsed = ObdbSignalDecoder.parseSignalSetJson(safeRepo, safeVariant, rawJson)
            val now = System.currentTimeMillis()
            mutex.withLock {
                val target = safeSignalSetFile(safeRepo, safeVariant)
                    ?: throw SecurityException("Unsafe signalset cache path")
                target.parentFile?.mkdirs()
                atomicWriteText(target, rawJson)
                putParsedCacheLocked("$safeRepo::$safeVariant", parsed)

                val m = loadMetadataLocked()
                val key = m.recordKey(safeRepo, safeVariant)
                val rec = ObdbCachedRecord(
                    repo = safeRepo,
                    variant = safeVariant,
                    syncedAtMs = now,
                    lastCheckedMs = now,
                    source = ObdbCacheSource.CUSTOM_IMPORT,
                    commandCount = parsed.commands.size,
                    signalCount = parsed.totalSignals,
                    availableVariants = listOf(safeVariant),
                )
                saveMetadataLocked(m.copy(records = m.records + (key to rec), lastError = null))
            }
            parsed
        }
    }

    private fun loadMetadataLocked(): ObdbSyncMetadata {
        cachedMetadata?.let { return it }
        val loaded = if (metadataFile.exists()) {
            runCatching { json.decodeFromString<ObdbSyncMetadata>(metadataFile.readText()) }
                .getOrNull() ?: ObdbSyncMetadata()
        } else {
            ObdbSyncMetadata()
        }
        cachedMetadata = loaded
        return loaded
    }

    private fun saveMetadataLocked(meta: ObdbSyncMetadata) {
        baseDir.mkdirs()
        atomicWriteText(metadataFile, json.encodeToString(meta))
        cachedMetadata = meta
    }

    private suspend fun saveErrorMetadata(rateRemaining: Int?, rateReset: Long?, errorMsg: String) {
        mutex.withLock {
            val prev = loadMetadataLocked()
            saveMetadataLocked(
                prev.copy(
                    catalogLastCheckedMs = System.currentTimeMillis(),
                    rateLimitRemaining = rateRemaining,
                    rateLimitResetEpochSec = rateReset,
                    lastError = errorMsg,
                ),
            )
        }
    }

    private fun loadBundledCatalogLocked(): ObdbCatalogSnapshot {
        val ctx = context ?: return ObdbCatalogSnapshot(vehicles = emptyList())
        return runCatching {
            val text = readGzipAsset(ctx, CATALOG_ASSET_PATH, MAX_CATALOG_BYTES)
            json.decodeFromString<ObdbCatalogSnapshot>(text)
        }.getOrElse { ObdbCatalogSnapshot(vehicles = emptyList()) }
    }

    private fun ensureStarterExtractedLocked() {
        if (starterExtracted) return
        val ctx = context ?: run {
            starterExtracted = true
            return
        }
        baseDir.mkdirs()
        signalsetsDir.mkdirs()
        val marker = File(baseDir, "starter_extracted.meta")
        if (marker.exists() && runCatching { marker.readText().trim() }.getOrNull() == STARTER_VERSION) {
            starterExtracted = true
            return
        }
        runCatching {
            val raw = readGzipAsset(ctx, STARTER_ASSET_PATH, MAX_STARTER_BYTES)
            val bundle = json.decodeFromString<Map<String, BundledStarterEntry>>(raw)
            val meta = loadMetadataLocked()
            val updatedRecords = meta.records.toMutableMap()
            val now = System.currentTimeMillis()
            for ((repo, entry) in bundle) {
                val safeRepo = sanitizeSegment(repo) ?: continue
                val safeVariant = sanitizeVariant(entry.variant) ?: continue
                val key = meta.recordKey(safeRepo, safeVariant)
                val target = safeSignalSetFile(safeRepo, safeVariant) ?: continue
                // Never overwrite a newer user-synced/imported copy during starter extraction!
                val existing = updatedRecords[key]
                if (existing != null && existing.source != ObdbCacheSource.BUNDLED && target.exists()) continue
                if (!target.exists()) {
                    target.parentFile?.mkdirs()
                    atomicWriteText(target, entry.json)
                }
                val parsed = runCatching {
                    ObdbSignalDecoder.parseSignalSetJson(safeRepo, safeVariant, entry.json)
                }.getOrNull() ?: continue
                updatedRecords[key] = ObdbCachedRecord(
                    repo = safeRepo,
                    variant = safeVariant,
                    remoteUpdatedAt = entry.updatedAt,
                    etag = existing?.etag.orEmpty(),
                    syncedAtMs = now,
                    lastCheckedMs = existing?.lastCheckedMs ?: 0L,
                    source = ObdbCacheSource.BUNDLED,
                    commandCount = parsed.commands.size,
                    signalCount = parsed.totalSignals,
                    availableVariants = (existing?.availableVariants.orEmpty() + safeVariant).distinct().sorted(),
                )
            }
            saveMetadataLocked(meta.copy(records = updatedRecords))
            atomicWriteText(marker, STARTER_VERSION)
        }
        starterExtracted = true
    }

    private fun putParsedCacheLocked(key: String, signalSet: ObdbSignalSet) {
        parsedSignalSetCache[key] = signalSet
        while (parsedSignalSetCache.size > 12) {
            val oldest = parsedSignalSetCache.entries.firstOrNull()?.key ?: break
            parsedSignalSetCache.remove(oldest)
        }
    }

    private fun safeSignalSetFile(safeRepo: String, safeVariant: String): File? {
        val rootCanonical = signalsetsDir.canonicalFile
        val target = File(File(signalsetsDir, safeRepo), safeVariant).canonicalFile
        return if (target.path.startsWith(rootCanonical.path + File.separator)) target else null
    }

    private fun executeGet(request: Request, maxBytes: Int): HttpResult {
        httpClient.newCall(request).execute().use { resp ->
            val etag = resp.header("ETag").orEmpty()
            val remaining = resp.header("X-RateLimit-Remaining")?.toIntOrNull()
            val reset = resp.header("X-RateLimit-Reset")?.toLongOrNull()
            val bodyText = if (resp.code == 304) {
                null
            } else {
                resp.body?.byteStream()?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= maxBytes) { "Response exceeded $maxBytes bytes safety limit" }
                        out.write(buf, 0, n)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
            }
            return HttpResult(
                code = resp.code,
                isSuccessful = resp.isSuccessful,
                etag = etag,
                body = bodyText,
                rateLimitRemaining = remaining,
                rateLimitReset = reset,
            )
        }
    }

    private fun readGzipAsset(ctx: Context, assetPath: String, maxBytes: Int): String {
        ctx.assets.open(assetPath).use { input ->
            GZIPInputStream(input, 32 * 1024).use { gz ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(32 * 1024)
                var total = 0
                while (true) {
                    val n = gz.read(buf)
                    if (n < 0) break
                    total += n
                    require(total <= maxBytes) { "Asset $assetPath exceeded $maxBytes bytes safety limit" }
                    out.write(buf, 0, n)
                }
                return out.toString(Charsets.UTF_8.name())
            }
        }
    }

    private fun atomicWriteText(target: File, content: String) {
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

    @Serializable
    private data class BundledStarterEntry(
        val repo: String,
        val variant: String = "default.json",
        val updatedAt: String = "",
        val json: String,
    )

    private data class HttpResult(
        val code: Int,
        val isSuccessful: Boolean,
        val etag: String,
        val body: String?,
        val rateLimitRemaining: Int?,
        val rateLimitReset: Long?,
    )

    companion object {
        const val DIR_NAME = "obdb"
        const val CATALOG_ASSET_PATH = "obdb/catalog.bin"
        const val STARTER_ASSET_PATH = "obdb/starter_signalsets.bin"
        const val GITHUB_API_BASE = "https://api.github.com"
        const val GITHUB_RAW_BASE = "https://raw.githubusercontent.com"
        private const val STARTER_VERSION = "obdb-starter-v1-17repos"
        private const val USER_AGENT = "OpenOBD-AI-Android (+https://github.com/nitinjugal17/OpenOBD)"
        private const val MAX_CATALOG_BYTES = 2 * 1024 * 1024
        private const val MAX_STARTER_BYTES = 16 * 1024 * 1024
        private const val MAX_REMOTE_JSON_BYTES = 4 * 1024 * 1024

        private val SAFE_SEGMENT_REGEX = Regex("^[A-Za-z0-9._-]+$")
        private val NON_VEHICLE_REPOS = setOf("pidhunter.obdb.community", "meta", "obdb.github.io")
        private val MULTI_WORD_MAKES = setOf("Alfa", "Aston", "Great", "Land", "Lynk", "Mercedes", "Rolls")

        private fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()

        fun createForTesting(
            baseDir: File,
            httpClient: OkHttpClient,
            apiBaseUrl: String = GITHUB_API_BASE,
            rawBaseUrl: String = GITHUB_RAW_BASE,
        ): ObdbRepository = ObdbRepository(
            context = null,
            baseDir = baseDir,
            httpClient = httpClient,
            apiBaseUrl = apiBaseUrl,
            rawBaseUrl = rawBaseUrl,
        )

        fun sanitizeSegment(raw: String): String? {
            val s = raw.trim()
            if (s.isEmpty() || s == "." || s == ".." || s.contains("..")) return null
            return if (SAFE_SEGMENT_REGEX.matches(s)) s else null
        }

        fun sanitizeVariant(raw: String): String? {
            val s = sanitizeSegment(raw) ?: return null
            return if (s.endsWith(".json", ignoreCase = true)) s else null
        }

        fun splitMakeModel(repoName: String): Pair<String, String> {
            val first = repoName.split('-', limit = 2)
            val make = first[0]
            if (make in MULTI_WORD_MAKES) {
                val p2 = repoName.split('-', limit = 3)
                if (p2.size >= 3) return "${p2[0]} ${p2[1]}" to p2[2].replace('-', ' ')
            }
            val model = if (first.size > 1) first[1].replace('-', ' ') else repoName
            return make to model
        }
    }
}
