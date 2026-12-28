package com.example.openobd.data.vault

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.openobd.domain.vault.CachedVaultAsset
import com.example.openobd.domain.vault.OfflineAssetVaultHelper
import com.example.openobd.domain.vault.VaultAssetKind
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
 * Persistent local Offline Asset Vault (`filesDir/asset_vault/`) storing:
 *  - Factory wiring diagram PNGs from `charm.li`
 *  - 2D molecular structure PNGs from NIH/NCBI PubChem
 *  - Official manufacturer PDF datasheets downloaded via user-key Nexar/DigiKey APIs
 *  - Public MIT `.dbc` files pulled from GitHub (`open-vehicle-control-system/dbc`)
 *  - Any PDF, diagram image, text/MSDS, or `.dbc` shared/imported back by the user from any browser.
 *
 * Strictly rejects HTTP 403/429/503 blocks and HTML challenge/login pages instead of caching garbage.
 */
class OfflineAssetVaultRepository(
    context: Context,
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val vaultDir = File(appContext.filesDir, "asset_vault")
    private val filesDir = File(vaultDir, "files")
    private val indexFile = File(vaultDir, "index.json")

    suspend fun listAssets(): List<CachedVaultAsset> = withContext(Dispatchers.IO) {
        mutex.withLock { readIndexLocked().sortedByDescending { it.savedAtMs } }
    }

    fun resolveAssetFile(asset: CachedVaultAsset): File {
        val safeName = File(asset.fileName).name
        val candidate = File(filesDir, safeName)
        return if (candidate.canonicalPath.startsWith(filesDir.canonicalPath + File.separator)) {
            candidate
        } else {
            File(filesDir, "invalid")
        }
    }

    suspend fun saveBytes(
        key: String,
        bytes: ByteArray,
        title: String,
        kind: VaultAssetKind,
        sourceSite: String,
        sourceUrl: String = "",
        vehicleLabel: String = "",
        mimeType: String = "",
    ): Result<CachedVaultAsset> = withContext(Dispatchers.IO) {
        try {
            if (bytes.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Empty asset data."))
            if (bytes.size > MAX_IMPORT_BYTES) {
                return@withContext Result.failure(IllegalStateException("Asset exceeds ${OfflineAssetVaultHelper.formatBytes(MAX_IMPORT_BYTES.toLong())} limit."))
            }
            val ext = OfflineAssetVaultHelper.extensionFor(mimeType, kind, sourceUrl.ifBlank { title })
            val finalMime = mimeType.ifBlank { OfflineAssetVaultHelper.mimeForExtension(ext) }
            val id = hashKey(key)
            val fileName = "asset_$id.$ext"
            val target = File(filesDir, fileName)
            mutex.withLock {
                filesDir.mkdirs()
                val tmp = File(filesDir, "$fileName.tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                val asset = CachedVaultAsset(
                    id = id,
                    title = OfflineAssetVaultHelper.sanitizeTitle(title, fileName),
                    kind = kind,
                    sourceSite = sourceSite,
                    sourceUrl = sourceUrl,
                    vehicleLabel = vehicleLabel,
                    mimeType = finalMime,
                    fileName = fileName,
                    sizeBytes = bytes.size.toLong(),
                    savedAtMs = System.currentTimeMillis(),
                )
                val updated = readIndexLocked().filterNot { it.id == id } + asset
                writeIndexLocked(updated)
                Result.success(asset)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun downloadAndCache(
        url: String,
        title: String,
        sourceSite: String,
        vehicleLabel: String = "",
        expectedKind: VaultAssetKind,
        allowedHostSuffix: String? = null,
        forceRefresh: Boolean = false,
    ): Result<CachedVaultAsset> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Only HTTPS downloads are allowed."))
        }
        val id = hashKey(cleanUrl)
        if (!forceRefresh) {
            val existing = mutex.withLock { readIndexLocked().firstOrNull { it.id == id } }
            if (existing != null && resolveAssetFile(existing).exists()) {
                return@withContext Result.success(existing)
            }
        }
        try {
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "OpenOBD-AI/1.0")
                .build()
            val (bytes, ct, finalHost) = httpClient.newCall(req).execute().use { resp ->
                if (!resp.request.url.scheme.equals("https", ignoreCase = true)) {
                    throw IllegalStateException("Blocked insecure redirect to ${resp.request.url.scheme}.")
                }
                val host = resp.request.url.host.lowercase(Locale.US)
                if (OfflineAssetVaultHelper.isBlockedDownloadHost(host)) {
                    throw IllegalStateException("Blocked private/local host ($host).")
                }
                if (allowedHostSuffix != null &&
                    host != allowedHostSuffix.lowercase(Locale.US) &&
                    !host.endsWith(".${allowedHostSuffix.lowercase(Locale.US)}")
                ) {
                    throw IllegalStateException("Redirected off allowed host ($host). Open in browser instead.")
                }
                if (resp.code == 403 || resp.code == 429 || resp.code == 503) {
                    throw IllegalStateException("$sourceSite blocked direct download (HTTP ${resp.code}). Save in browser & Share to OpenOBD AI.")
                }
                if (!resp.isSuccessful) {
                    throw IllegalStateException("$sourceSite HTTP ${resp.code}: ${resp.message}")
                }
                val contentType = resp.header("Content-Type").orEmpty()
                val body = resp.body ?: throw IllegalStateException("Empty response body.")
                val out = ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buf = ByteArray(16_384)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_DOWNLOAD_BYTES) {
                            throw IllegalStateException("File exceeds 15 MB download limit — download in browser & Import.")
                        }
                        out.write(buf, 0, n)
                    }
                }
                Triple(out.toByteArray(), contentType, host)
            }
            if (expectedKind == VaultAssetKind.DATASHEET_PDF) {
                if (OfflineAssetVaultHelper.looksLikeHtmlPage(bytes, ct) || !OfflineAssetVaultHelper.isValidPdfHeader(bytes)) {
                    return@withContext Result.failure(
                        IllegalStateException("$sourceSite ($finalHost) did not return a direct PDF (returned HTML/challenge). Save PDF in browser & Share back.")
                    )
                }
            }
            if (expectedKind == VaultAssetKind.DIAGRAM_IMAGE) {
                if (OfflineAssetVaultHelper.looksLikeHtmlPage(bytes, ct) || !OfflineAssetVaultHelper.isValidImageHeader(bytes)) {
                    return@withContext Result.failure(
                        IllegalStateException("$sourceSite ($finalHost) did not return a raster image ($ct). Open in browser & Share screenshot back.")
                    )
                }
            }
            saveBytes(
                key = cleanUrl,
                bytes = bytes,
                title = title,
                kind = expectedKind,
                sourceSite = sourceSite,
                sourceUrl = cleanUrl,
                vehicleLabel = vehicleLabel,
                mimeType = ct.substringBefore(';').trim(),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun importFromUri(
        resolver: ContentResolver,
        uri: Uri,
        sourceSite: String = "Imported / Shared",
        vehicleLabel: String = "",
    ): Result<CachedVaultAsset> = withContext(Dispatchers.IO) {
        try {
            if (!uri.scheme.equals("content", ignoreCase = true)) {
                return@withContext Result.failure(SecurityException("Only content:// URIs are accepted for import."))
            }
            if (uri.authority.equals("${appContext.packageName}.fileprovider", ignoreCase = true)) {
                return@withContext Result.failure(SecurityException("Refusing self-referential app FileProvider URI."))
            }
            val mime = resolver.getType(uri).orEmpty()
            var displayName = ""
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) displayName = c.getString(0).orEmpty()
                }
            }
            val safeName = displayName.ifBlank { uri.lastPathSegment.orEmpty().substringAfterLast('/') }.ifBlank { "shared_asset" }
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16_384)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_IMPORT_BYTES) {
                        throw IllegalStateException("File exceeds 25 MB Vault limit.")
                    }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file."))
            val kind = OfflineAssetVaultHelper.detectKind(mime, safeName)
            saveBytes(
                key = "import_${safeName}_${bytes.size}_${hashBytesPrefix(bytes)}",
                bytes = bytes,
                title = safeName.substringBeforeLast('.').ifBlank { safeName },
                kind = kind,
                sourceSite = sourceSite,
                sourceUrl = safeName,
                vehicleLabel = vehicleLabel,
                mimeType = mime,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun deleteAsset(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readIndexLocked()
            val victim = current.firstOrNull { it.id == id }
            if (victim != null) {
                runCatching { resolveAssetFile(victim).delete() }
                writeIndexLocked(current.filterNot { it.id == id })
            }
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (filesDir.exists()) filesDir.listFiles()?.forEach { f -> if (f.isFile) runCatching { f.delete() } }
            runCatching { indexFile.delete() }
        }
    }

    private fun readIndexLocked(): List<CachedVaultAsset> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CachedVaultAsset>>(indexFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private fun writeIndexLocked(list: List<CachedVaultAsset>) {
        runCatching {
            vaultDir.mkdirs()
            val tmp = File(vaultDir, "index.json.tmp")
            tmp.writeText(json.encodeToString(list), Charsets.UTF_8)
            if (!tmp.renameTo(indexFile)) {
                tmp.copyTo(indexFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun hashKey(s: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(s.lowercase(Locale.US).toByteArray(Charsets.UTF_8))
            .take(10).joinToString("") { "%02x".format(Locale.US, it) }
    }

    private fun hashBytesPrefix(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        val slice = if (bytes.size > 4096) bytes.copyOf(4096) else bytes
        return md.digest(slice).take(4).joinToString("") { "%02x".format(Locale.US, it) }
    }

    companion object {
        private const val MAX_DOWNLOAD_BYTES = 15 * 1024 * 1024 // 15 MB per remote PDF/image
        private const val MAX_IMPORT_BYTES = 25 * 1024 * 1024   // 25 MB per local SAF/shared file

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }
}
