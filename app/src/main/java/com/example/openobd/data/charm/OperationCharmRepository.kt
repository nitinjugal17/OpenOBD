package com.example.openobd.data.charm

import android.content.Context
import com.example.openobd.domain.bridge.VehicleMakeNormalizer
import com.example.openobd.domain.charm.CharmAutoMatchResult
import com.example.openobd.domain.charm.CharmDocumentDetail
import com.example.openobd.domain.charm.CharmLinkEntry
import com.example.openobd.domain.charm.ManualArchiveSource
import com.example.openobd.domain.charm.OperationCharmParser
import com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
import kotlinx.coroutines.CancellationException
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
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Polite, offline-first repository for **Operation CHARM** (`https://charm.li/`).
 * - Fetches single public HTML pages on demand (never bulk-crawls, never bypasses 403/429/CAPTCHA).
 * - Caps every HTML read to `3 MB` (safe for `Repair and Diagnosis/` indexes up to ~1.8 MB).
 * - Caches makes, matched trees, and opened manual pages atomically under `filesDir/operation_charm/`.
 */
class OperationCharmRepository(
    context: Context,
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val baseDir = File(appContext.filesDir, "operation_charm")
    private val docsDir = File(baseDir, "docs")
    private val makesCacheFile = File(baseDir, "makes.json")

    class BlockedHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

    suspend fun autoFetchForVehicle(
        vehicleLabel: String,
        makeHint: String,
        modelHint: String,
        yearHint: Int?,
        engineHint: String = "",
        source: ManualArchiveSource = ManualArchiveSource.AUTO,
        forceRefresh: Boolean = false,
        onStatus: (String) -> Unit = {},
    ): Result<CharmAutoMatchResult> = withContext(Dispatchers.IO) {
        val effYear = yearHint ?: VehicleMakeNormalizer.extractYear(vehicleLabel)
        val primaryOrigin = when (source) {
            ManualArchiveSource.LEMON -> OperationCharmParser.LEMON_BASE_URL
            ManualArchiveSource.CHARM -> OperationCharmParser.BASE_URL
            ManualArchiveSource.AUTO -> if (effYear == null || effYear >= 2014) OperationCharmParser.LEMON_BASE_URL else OperationCharmParser.BASE_URL
        }
        val first = fetchFromOrigin(primaryOrigin, vehicleLabel, makeHint, modelHint, effYear, engineHint, forceRefresh, onStatus)
        if (first.isSuccess || source != ManualArchiveSource.AUTO) return@withContext first
        val fallbackOrigin = if (primaryOrigin == OperationCharmParser.LEMON_BASE_URL) OperationCharmParser.BASE_URL else OperationCharmParser.LEMON_BASE_URL
        onStatus("Primary archive unavailable — trying ${OperationCharmParser.hostOf(fallbackOrigin)}...")
        fetchFromOrigin(fallbackOrigin, vehicleLabel, makeHint, modelHint, effYear, engineHint, forceRefresh, onStatus)
    }

    private suspend fun fetchFromOrigin(
        originBase: String,
        vehicleLabel: String,
        makeHint: String,
        modelHint: String,
        effYear: Int?,
        engineHint: String,
        forceRefresh: Boolean,
        onStatus: (String) -> Unit,
    ): Result<CharmAutoMatchResult> = withContext(Dispatchers.IO) {
        val siteHost = OperationCharmParser.hostOf(originBase)
        try {
            val (normMakeRaw, normModelRaw) = CollatedVehicleIntelligenceEngine.normalizeQueryMakeAndModel(
                makeHint.ifBlank { VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel).first },
                modelHint.ifBlank { VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel).second },
            )
            val cacheKey = "auto_v3_${siteHost}_${hashKey("$normMakeRaw|$normModelRaw|$effYear|$engineHint")}.json"
            val autoFile = File(baseDir, cacheKey)

            if (!forceRefresh && autoFile.exists()) {
                val cached = runCatching { json.decodeFromString<CharmAutoMatchResult>(autoFile.readText(Charsets.UTF_8)) }.getOrNull()
                if (cached != null) return@withContext Result.success(cached.copy(isFromCache = true))
            }

            onStatus("Fetching $siteHost makes list...")
            val makes = loadMakes(originBase, forceRefresh)
            val matchedMake = OperationCharmParser.pickBestMake(normMakeRaw, makes)
                ?: return@withContext Result.success(
                    CharmAutoMatchResult(
                        requestedLabel = vehicleLabel.ifBlank { normMakeRaw },
                        sourceSite = siteHost,
                        sourceBaseUrl = originBase,
                        availableMakes = makes,
                        coverageNote = "Make '$normMakeRaw' not found in $siteHost. Pick a make below or switch archive.",
                    )
                )

            onStatus("Fetching ${matchedMake.title} model years from $siteHost...")
            val makeHtml = httpGetCapped(matchedMake.absoluteUrl, allowedOrigin = originBase)
            val years = OperationCharmParser.parseYears(makeHtml, matchedMake.absoluteUrl)
            val (pickedYear, isExactYear) = OperationCharmParser.pickBestYear(effYear, years)
                ?: return@withContext Result.success(
                    CharmAutoMatchResult(
                        requestedLabel = vehicleLabel,
                        sourceSite = siteHost,
                        sourceBaseUrl = originBase,
                        matchedMake = matchedMake.title,
                        availableMakes = makes,
                        coverageNote = "No model years listed for ${matchedMake.title} on $siteHost.",
                    )
                )

            val yearUrl = "${matchedMake.absoluteUrl.trimEnd('/')}/$pickedYear/"
            onStatus("Fetching ${matchedMake.title} $pickedYear trims ($siteHost)...")
            val yearHtml = httpGetCapped(yearUrl, allowedOrigin = originBase)
            val rawTrims = OperationCharmParser.parseTrims(yearHtml, yearUrl, maxLinks = 200)
            val rankedTrims = OperationCharmParser.rankTrims(normModelRaw, engineHint, rawTrims)
            val topTrim = rankedTrims.firstOrNull()
                ?: return@withContext Result.success(
                    CharmAutoMatchResult(
                        requestedLabel = vehicleLabel,
                        sourceSite = siteHost,
                        sourceBaseUrl = originBase,
                        matchedMake = matchedMake.title,
                        matchedYear = pickedYear,
                        isExactYear = isExactYear,
                        availableMakes = makes,
                        availableYears = years,
                        coverageNote = "No trims listed under ${matchedMake.title} $pickedYear on $siteHost.",
                    )
                )

            val repairUrl = "${topTrim.absoluteUrl.trimEnd('/')}/Repair%20and%20Diagnosis/"
            val partsUrl = "${topTrim.absoluteUrl.trimEnd('/')}/Parts%20and%20Labor/"
            onStatus("Indexing Repair & Diagnosis for ${matchedMake.title} $pickedYear ${topTrim.title} ($siteHost)...")
            val repairEntries = runCatching {
                val repairHtml = httpGetCapped(repairUrl, maxBytes = MAX_INDEX_BYTES, allowedOrigin = originBase)
                OperationCharmParser.parseDirectoryLinks(repairHtml, repairUrl, maxLinks = 2500)
            }.getOrDefault(emptyList())

            val note = buildString {
                if (repairEntries.isEmpty()) {
                    append("Matched $siteHost · ${matchedMake.title} $pickedYear · ${topTrim.title}, no Repair & Diagnosis links loaded yet.")
                } else if (!isExactYear && effYear != null) {
                    append("Requested MY $effYear — $siteHost closest match: $pickedYear (${repairEntries.size} sections).")
                    if (rawTrims.size == 1 && years.size > 1) {
                        append(" Only 1 trim in $pickedYear — switch year below (e.g. ${years[1]}) for full lineup.")
                    }
                } else {
                    append("Exact match on $siteHost · ${matchedMake.title} $pickedYear · ${topTrim.title} (${repairEntries.size} sections indexed). Cached offline.")
                }
            }

            val result = CharmAutoMatchResult(
                requestedLabel = vehicleLabel.ifBlank { "$pickedYear ${matchedMake.title}" },
                sourceSite = siteHost,
                sourceBaseUrl = originBase,
                matchedMake = matchedMake.title,
                matchedYear = pickedYear,
                isExactYear = isExactYear,
                matchedTrimTitle = topTrim.title,
                matchedTrimUrl = topTrim.absoluteUrl,
                availableMakes = makes,
                availableYears = years,
                availableTrims = rankedTrims,
                repairEntries = repairEntries,
                partsAndLaborUrl = partsUrl,
                coverageNote = note,
                isFromCache = false,
            )
            writeAtomic(autoFile, json.encodeToString(result))
            Result.success(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun loadMakeYearsAndTrims(
        makeName: String,
        modelHint: String,
        yearHint: Int?,
        engineHint: String,
        prev: CharmAutoMatchResult,
        onStatus: (String) -> Unit = {},
    ): Result<CharmAutoMatchResult> = withContext(Dispatchers.IO) {
        try {
            val makeEntry = prev.availableMakes.firstOrNull { it.title.equals(makeName, ignoreCase = true) }
                ?: return@withContext Result.failure(IllegalArgumentException("Make '$makeName' not found in list."))
            onStatus("Fetching ${makeEntry.title} model years...")
            val makeHtml = httpGetCapped(makeEntry.absoluteUrl)
            val years = OperationCharmParser.parseYears(makeHtml, makeEntry.absoluteUrl)
            val (pickedYear, isExact) = OperationCharmParser.pickBestYear(yearHint, years)
                ?: return@withContext Result.success(
                    prev.copy(
                        matchedMake = makeEntry.title,
                        matchedYear = null,
                        isExactYear = false,
                        matchedTrimTitle = "",
                        matchedTrimUrl = "",
                        availableYears = emptyList(),
                        availableTrims = emptyList(),
                        repairEntries = emptyList(),
                        partsAndLaborUrl = "",
                        coverageNote = "No model years listed for ${makeEntry.title}.",
                        isFromCache = false,
                    )
                )
            loadYearTrimsInternal(
                makeEntry = makeEntry,
                years = years,
                pickedYear = pickedYear,
                isExactYear = isExact,
                modelHint = modelHint,
                engineHint = engineHint,
                prev = prev,
                onStatus = onStatus,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun loadYearTrimsAndSections(
        year: Int,
        modelHint: String,
        engineHint: String,
        prev: CharmAutoMatchResult,
        onStatus: (String) -> Unit = {},
    ): Result<CharmAutoMatchResult> = withContext(Dispatchers.IO) {
        try {
            val makeEntry = prev.availableMakes.firstOrNull { it.title.equals(prev.matchedMake, ignoreCase = true) }
                ?: return@withContext Result.failure(IllegalStateException("Select a make first."))
            val reqYear = com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(prev.requestedLabel)
            loadYearTrimsInternal(
                makeEntry = makeEntry,
                years = prev.availableYears,
                pickedYear = year,
                isExactYear = reqYear == year,
                modelHint = modelHint,
                engineHint = engineHint,
                prev = prev,
                onStatus = onStatus,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun loadYearTrimsInternal(
        makeEntry: CharmLinkEntry,
        years: List<Int>,
        pickedYear: Int,
        isExactYear: Boolean,
        modelHint: String,
        engineHint: String,
        prev: CharmAutoMatchResult,
        onStatus: (String) -> Unit,
    ): Result<CharmAutoMatchResult> {
        val yearUrl = "${makeEntry.absoluteUrl.trimEnd('/')}/$pickedYear/"
        onStatus("Fetching ${makeEntry.title} $pickedYear trims...")
        val yearHtml = httpGetCapped(yearUrl)
        val rawTrims = OperationCharmParser.parseTrims(yearHtml, yearUrl, maxLinks = 200)
        val rankedTrims = OperationCharmParser.rankTrims(modelHint, engineHint, rawTrims)
        val topTrim = rankedTrims.firstOrNull()
            ?: return Result.success(
                prev.copy(
                    matchedMake = makeEntry.title,
                    matchedYear = pickedYear,
                    isExactYear = isExactYear,
                    matchedTrimTitle = "",
                    matchedTrimUrl = "",
                    availableYears = years,
                    availableTrims = emptyList(),
                    repairEntries = emptyList(),
                    partsAndLaborUrl = "",
                    coverageNote = "No trims listed under ${makeEntry.title} $pickedYear.",
                    isFromCache = false,
                )
            )
        val repairUrl = "${topTrim.absoluteUrl.trimEnd('/')}/Repair%20and%20Diagnosis/"
        val partsUrl = "${topTrim.absoluteUrl.trimEnd('/')}/Parts%20and%20Labor/"
        val activeHost = prev.sourceSite.ifBlank { OperationCharmParser.hostOf(makeEntry.absoluteUrl) }
        onStatus("Indexing Repair & Diagnosis for ${makeEntry.title} $pickedYear ${topTrim.title} ($activeHost)...")
        val entries = runCatching {
            val html = httpGetCapped(repairUrl, maxBytes = MAX_INDEX_BYTES, allowedOrigin = prev.sourceBaseUrl)
            OperationCharmParser.parseDirectoryLinks(html, repairUrl, maxLinks = 2500)
        }.getOrDefault(emptyList())
        val note = if (entries.isEmpty()) {
            "Loaded $activeHost · ${makeEntry.title} $pickedYear · ${topTrim.title}, no Repair & Diagnosis links loaded yet. Try Parts & Labor or Open $activeHost."
        } else {
            "Loaded $activeHost · ${makeEntry.title} $pickedYear · ${topTrim.title} (${entries.size} sections indexed)."
        }
        return Result.success(
            prev.copy(
                matchedMake = makeEntry.title,
                matchedYear = pickedYear,
                isExactYear = isExactYear,
                matchedTrimTitle = topTrim.title,
                matchedTrimUrl = topTrim.absoluteUrl,
                availableYears = years,
                availableTrims = rankedTrims,
                repairEntries = entries,
                partsAndLaborUrl = partsUrl,
                coverageNote = note,
                isFromCache = false,
            )
        )
    }

    suspend fun loadTrimSections(
        trim: CharmLinkEntry,
        make: String,
        year: Int,
        prev: CharmAutoMatchResult,
    ): Result<CharmAutoMatchResult> = withContext(Dispatchers.IO) {
        try {
            val repairUrl = "${trim.absoluteUrl.trimEnd('/')}/Repair%20and%20Diagnosis/"
            val partsUrl = "${trim.absoluteUrl.trimEnd('/')}/Parts%20and%20Labor/"
            val html = httpGetCapped(repairUrl, maxBytes = MAX_INDEX_BYTES)
            val entries = OperationCharmParser.parseDirectoryLinks(html, repairUrl, maxLinks = 2500)
            Result.success(
                prev.copy(
                    matchedMake = make,
                    matchedYear = year,
                    matchedTrimTitle = trim.title,
                    matchedTrimUrl = trim.absoluteUrl,
                    repairEntries = entries,
                    partsAndLaborUrl = partsUrl,
                    coverageNote = "Loaded $make $year · ${trim.title} (${entries.size} sections indexed).",
                    isFromCache = false,
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchDocument(
        entry: CharmLinkEntry,
        vehicleLabel: String,
        forceRefresh: Boolean = false,
        vaultRepo: com.example.openobd.data.vault.OfflineAssetVaultRepository? = null,
    ): Result<CharmDocumentDetail> = withContext(Dispatchers.IO) {
        val docFile = File(docsDir, "doc_${hashKey(entry.absoluteUrl)}.json")
        if (!forceRefresh && docFile.exists()) {
            val cached = runCatching { json.decodeFromString<CharmDocumentDetail>(docFile.readText(Charsets.UTF_8)) }.getOrNull()
            if (cached != null) {
                val refreshed = if (vaultRepo != null && cached.diagramImageUrls.isNotEmpty() && cached.localDiagramPaths.isEmpty()) {
                    fetchAndCacheDiagrams(cached, vaultRepo, maxCount = 6).also {
                        writeAtomic(docFile, json.encodeToString(it))
                    }
                } else {
                    cached
                }
                return@withContext Result.success(refreshed.copy(isFromCache = true))
            }
        }
        try {
            val html = httpGetCapped(entry.absoluteUrl, maxBytes = MAX_DOC_BYTES)
            var detail = OperationCharmParser.parseDocumentDetail(
                html = html,
                pageUrl = entry.absoluteUrl,
                fallbackTitle = entry.title,
                vehicleLabel = vehicleLabel,
            )
            if (vaultRepo != null && detail.diagramImageUrls.isNotEmpty()) {
                detail = fetchAndCacheDiagrams(detail, vaultRepo, maxCount = 6)
            }
            writeAtomic(docFile, json.encodeToString(detail))
            Result.success(detail)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val fallback = if (docFile.exists()) {
                runCatching { json.decodeFromString<CharmDocumentDetail>(docFile.readText(Charsets.UTF_8)) }.getOrNull()
            } else null
            if (fallback != null) Result.success(fallback.copy(isFromCache = true)) else Result.failure(t)
        }
    }

    /** Downloads & caches real same-origin `charm.li` diagram PNGs into Offline Asset Vault for inline offline display. */
    suspend fun fetchAndCacheDiagrams(
        doc: CharmDocumentDetail,
        vaultRepo: com.example.openobd.data.vault.OfflineAssetVaultRepository,
        maxCount: Int = 20,
    ): CharmDocumentDetail = withContext(Dispatchers.IO) {
        val paths = LinkedHashSet<String>()
        paths.addAll(doc.localDiagramPaths.filter { File(it).exists() })
        val urls = doc.diagramImageUrls.take(maxCount)
        urls.forEachIndexed { idx, imgUrl ->
            if (!OperationCharmParser.isAllowedArchiveUrl(imgUrl)) return@forEachIndexed
            val host = OperationCharmParser.hostOf(imgUrl)
            val res = vaultRepo.downloadAndCache(
                url = imgUrl,
                title = "${doc.title} — Diagram ${idx + 1}",
                sourceSite = host,
                vehicleLabel = doc.vehicleLabel,
                expectedKind = com.example.openobd.domain.vault.VaultAssetKind.DIAGRAM_IMAGE,
                allowedHostSuffix = host,
            )
            res.getOrNull()?.let { asset ->
                val f = vaultRepo.resolveAssetFile(asset)
                if (f.exists()) paths.add(f.absolutePath)
            }
        }
        val updated = doc.copy(localDiagramPaths = paths.toList())
        val docFile = File(docsDir, "doc_${hashKey(doc.absoluteUrl)}.json")
        writeAtomic(docFile, json.encodeToString(updated))
        updated
    }

    suspend fun listCachedDocs(): List<CharmDocumentDetail> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!docsDir.exists()) return@withLock emptyList()
            docsDir.listFiles { f -> f.isFile && f.name.startsWith("doc_") && f.name.endsWith(".json") }
                .orEmpty()
                .mapNotNull { f -> runCatching { json.decodeFromString<CharmDocumentDetail>(f.readText(Charsets.UTF_8)) }.getOrNull() }
                .sortedByDescending { it.fetchedAtMs }
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (baseDir.exists()) {
                baseDir.listFiles()?.forEach { f ->
                    if (f.isFile) runCatching { f.delete() }
                }
            }
            if (docsDir.exists()) {
                docsDir.listFiles()?.forEach { f ->
                    if (f.isFile) runCatching { f.delete() }
                }
            }
        }
    }

    private suspend fun loadMakes(originBase: String, forceRefresh: Boolean): List<CharmLinkEntry> {
        val host = OperationCharmParser.hostOf(originBase)
        val file = if (host == "lemon-manuals.la") File(baseDir, "makes_lemon.json") else makesCacheFile
        if (!forceRefresh && file.exists()) {
            val cached = runCatching { json.decodeFromString<List<CharmLinkEntry>>(file.readText(Charsets.UTF_8)) }.getOrNull()
            if (!cached.isNullOrEmpty()) return cached
        }
        val html = httpGetCapped("${originBase.trimEnd('/')}/", maxBytes = 256 * 1024, allowedOrigin = originBase)
        val makes = OperationCharmParser.parseMakes(html, originBase = originBase)
        if (makes.isNotEmpty()) writeAtomic(file, json.encodeToString(makes))
        return makes
    }

    private fun httpGetCapped(
        url: String,
        maxBytes: Int = 512 * 1024,
        allowedOrigin: String = OperationCharmParser.originOf(url),
    ): String {
        val host = OperationCharmParser.hostOf(allowedOrigin)
        require(OperationCharmParser.isSameOriginAs(url, allowedOrigin)) { "Only https://$host/ URLs are permitted." }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "OpenOBD-AI/1.0 (Right-to-Repair reader)")
            .header("Accept", "text/html")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val finalUrl = resp.request.url.toString()
            if (!OperationCharmParser.isSameOriginAs(finalUrl, allowedOrigin)) {
                throw BlockedHttpException(
                    resp.code,
                    "$host redirected off-site ($finalUrl). Tap Open in Browser instead.",
                )
            }
            if (resp.code == 403 || resp.code == 429 || resp.code == 503) {
                throw BlockedHttpException(
                    resp.code,
                    "$host returned HTTP ${resp.code} (rate-limited or protected). Tap Open in Browser instead.",
                )
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("$host HTTP ${resp.code}: ${resp.message}")
            }
            val body = resp.body ?: return ""
            val out = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buf = ByteArray(16_384)
                var total = 0
                while (total < maxBytes) {
                    val n = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    private suspend fun writeAtomic(target: File, content: String) {
        mutex.withLock {
            runCatching {
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(content, Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    private fun hashKey(s: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(s.lowercase(Locale.US).toByteArray(Charsets.UTF_8))
            .take(10).joinToString("") { "%02x".format(Locale.US, it) }
    }

    companion object {
        private const val MAX_INDEX_BYTES = 3 * 1024 * 1024 // 3 MB cap for Repair & Diagnosis HTML
        private const val MAX_DOC_BYTES = 1 * 1024 * 1024   // 1 MB cap per manual page

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
