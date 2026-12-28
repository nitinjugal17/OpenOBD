package com.example.openobd.data.stack

import android.content.Context
import com.example.openobd.domain.stack.ElectronicPartQuote
import com.example.openobd.domain.stack.FederatedStackEngine
import com.example.openobd.domain.stack.PubChemCompoundResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Offline-first repository for:
 *  - **Free PubChem PUG REST** (`pubchem.ncbi.nlm.nih.gov`) — zero API key required, atomic disk cache.
 *  - **Optional user-key Nexar/Octopart GraphQL** (`api.nexar.com/graphql`).
 *  - **Optional user-key DigiKey Product Info v4** (`api.digikey.com/products/v4`).
 * Never bundles copyrighted OEM manuals/boodmo catalogs or bypasses anti-bot gates.
 */
class FederatedStackRepository(
    context: Context,
    private val httpClient: OkHttpClient = defaultClient(),
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val pubChemDir = File(appContext.filesDir, "federated_stack/pubchem")

    suspend fun fetchPubChemCompound(
        compoundName: String,
        forceRefresh: Boolean = false,
        vaultRepo: com.example.openobd.data.vault.OfflineAssetVaultRepository? = null,
    ): Result<PubChemCompoundResult> = withContext(Dispatchers.IO) {
        val clean = compoundName.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a chemical or fluid name."))
        val cacheFile = File(pubChemDir, "pc_${hashKey(clean)}.json")
        if (!forceRefresh && cacheFile.exists()) {
            val cached = runCatching {
                json.decodeFromString<PubChemCompoundResult>(cacheFile.readText(Charsets.UTF_8))
            }.getOrNull()
            if (cached != null && cached.localImagePath.isNotBlank() && File(cached.localImagePath).exists()) {
                return@withContext Result.success(cached.copy(isFromCache = true))
            }
            if (cached != null && vaultRepo == null) {
                return@withContext Result.success(cached.copy(isFromCache = true))
            }
        }
        try {
            val enc = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val propUrl = "${FederatedStackEngine.PUBCHEM_API_BASE}/compound/name/$enc/property/Title,MolecularFormula,MolecularWeight,IUPACName,XLogP/JSON"
            val propBody = httpGetCapped(propUrl, MAX_API_BYTES)
            val parsedBase = FederatedStackEngine.parsePubChemResponse(clean, propBody)
                ?: return@withContext Result.failure(IllegalStateException("PubChem returned no compound for '$clean'. Try IUPAC name (e.g. 'ethylene glycol')."))
            val safetyBody = runCatching {
                httpGetCapped(
                    "${FederatedStackEngine.PUBCHEM_VIEW_BASE}/data/compound/${parsedBase.cid}/JSON?heading=Safety+and+Hazards",
                    MAX_SAFETY_BYTES,
                )
            }.getOrNull()
            var full = FederatedStackEngine.parsePubChemResponse(clean, propBody, safetyBody) ?: parsedBase
            if (vaultRepo != null && full.imageUrl.isNotBlank()) {
                val imgRes = vaultRepo.downloadAndCache(
                    url = full.imageUrl,
                    title = "${full.title} (${full.molecularFormula}) 2D Structure",
                    sourceSite = "PubChem (NIH)",
                    vehicleLabel = "Chemical / Fluid",
                    expectedKind = com.example.openobd.domain.vault.VaultAssetKind.DIAGRAM_IMAGE,
                    allowedHostSuffix = "ncbi.nlm.nih.gov",
                    forceRefresh = forceRefresh,
                )
                imgRes.getOrNull()?.let { asset ->
                    full = full.copy(localImagePath = vaultRepo.resolveAssetFile(asset).absolutePath)
                }
            }
            writeAtomic(cacheFile, json.encodeToString(full))
            Result.success(full)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val fallback = if (cacheFile.exists()) {
                runCatching { json.decodeFromString<PubChemCompoundResult>(cacheFile.readText(Charsets.UTF_8)) }.getOrNull()
            } else null
            if (fallback != null) Result.success(fallback.copy(isFromCache = true)) else Result.failure(t)
        }
    }

    suspend fun fetchRawTextAsset(url: String, allowedHost: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "OpenOBD-AI/1.0")
                .build()
            val text = httpClient.newCall(req).execute().use { resp ->
                val host = resp.request.url.host.lowercase(Locale.US)
                if (!host.equals(allowedHost, ignoreCase = true) && !host.endsWith(".$allowedHost", ignoreCase = true)) {
                    throw IllegalStateException("Redirected off $allowedHost ($host).")
                }
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
                val body = resp.body ?: throw IllegalStateException("Empty body.")
                val out = ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buf = ByteArray(16_384)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_SAFETY_BYTES) throw IllegalStateException("DBC file exceeds 1 MB limit.")
                        out.write(buf, 0, n)
                    }
                }
                out.toString(Charsets.UTF_8.name())
            }
            Result.success(text)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun listCachedMaterials(): List<PubChemCompoundResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!pubChemDir.exists()) return@withLock emptyList()
            pubChemDir.listFiles { f -> f.isFile && f.name.startsWith("pc_") && f.name.endsWith(".json") }
                .orEmpty()
                .mapNotNull { f -> runCatching { json.decodeFromString<PubChemCompoundResult>(f.readText(Charsets.UTF_8)) }.getOrNull() }
                .sortedByDescending { it.fetchedAtMs }
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (pubChemDir.exists()) {
                pubChemDir.listFiles()?.forEach { f -> if (f.isFile) runCatching { f.delete() } }
            }
        }
    }

    suspend fun lookupPartNexar(
        mpn: String,
        bearerToken: String,
    ): Result<List<ElectronicPartQuote>> = withContext(Dispatchers.IO) {
        val cleanMpn = mpn.trim()
        val token = bearerToken.trim()
        if (cleanMpn.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter an IC or sensor part number (e.g. TJA1042)."))
        if (token.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Nexar API Bearer token not set. Add your free-tier Nexar token in API Keys, or use AllDataSheet/SamacSys below.")
            )
        }
        try {
            val gql = """
                query SearchPart(${"$"}q: String!) {
                  supSearchMpn(q: ${"$"}q, limit: 3) {
                    results {
                      part {
                        mpn
                        shortDescription
                        manufacturer { name }
                        bestDatasheet { url }
                        specs { attribute { name } displayValue }
                      }
                    }
                  }
                }
            """.trimIndent()
            val payload = buildJsonObject {
                put("query", gql)
                put("variables", buildJsonObject { put("q", cleanMpn) })
            }.toString()
            val req = Request.Builder()
                .url(FederatedStackEngine.NEXAR_GRAPHQL_URL)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val body = executeCapped(req, MAX_API_BYTES)
            Result.success(FederatedStackEngine.parseNexarGraphQlJson(body))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun lookupPartDigiKey(
        mpn: String,
        clientId: String,
        bearerToken: String,
    ): Result<List<ElectronicPartQuote>> = withContext(Dispatchers.IO) {
        val cleanMpn = mpn.trim()
        val cid = clientId.trim()
        val token = bearerToken.trim()
        if (cleanMpn.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter an IC or sensor part number (e.g. L9958)."))
        if (cid.isEmpty() || token.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("DigiKey Client ID / OAuth token not set. Add your free-tier DigiKey v4 keys in API Keys, or use AllDataSheet/SamacSys below.")
            )
        }
        try {
            val enc = URLEncoder.encode(cleanMpn, "UTF-8")
            val req = Request.Builder()
                .url("${FederatedStackEngine.DIGIKEY_V4_BASE}/search/$enc/productdetails")
                .header("X-DIGIKEY-Client-Id", cid)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .build()
            val body = executeCapped(req, MAX_API_BYTES)
            Result.success(FederatedStackEngine.parseDigiKeyV4Json(body))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun httpGetCapped(url: String, maxBytes: Int): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "OpenOBD-AI/1.0")
            .header("Accept", "application/json")
            .build()
        return executeCapped(req, maxBytes)
    }

    private fun executeCapped(req: Request, maxBytes: Int): String {
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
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
        private const val MAX_API_BYTES = 512 * 1024
        private const val MAX_SAFETY_BYTES = 1 * 1024 * 1024

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
