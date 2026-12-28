package com.example.openobd.data.deargormint

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.openobd.domain.deargormint.DearGormintBillingEngine
import com.example.openobd.domain.deargormint.DearGormintConfig
import com.example.openobd.domain.deargormint.DearGormintEmailComposer
import com.example.openobd.domain.deargormint.DearGormintInvoice
import com.example.openobd.domain.deargormint.DearGormintJoltSpot
import com.example.openobd.domain.deargormint.DearGormintPotholePin
import com.example.openobd.domain.deargormint.DearGormintStats
import com.example.openobd.domain.deargormint.IndianRoadAuthorityResolver
import com.example.openobd.domain.deargormint.JoltSeverity
import com.example.openobd.domain.deargormint.ManualPotholeMark
import com.example.openobd.domain.deargormint.PotholeMapStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Offline-first repository for Dear Gormint:
 * - Loads bundled MIT `assets/deargormint/authorities.json` (36 State PWDs, 34 Cities, NHAI, MoRTH).
 * - Persists ride invoices, manual pothole marks + photos, and privacy-first opt-in config locally.
 * - Optional official `API.md` v1 HTTP client (active ONLY when user explicitly configures an API base URL
 *   and respects `forceOfflineMode` & `anonymousSharingEnabled` opt-in).
 */
class DearGormintRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "deargormint").apply { mkdirs() }
    val photosDir = File(dir, "photos").apply { mkdirs() }
    private val invoicesFile = File(dir, "invoices.jsonl")
    private val marksFile = File(dir, "manual_marks.jsonl")
    private val configFile = File(dir, "config.json")

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    @Volatile private var cachedResolver: IndianRoadAuthorityResolver? = null

    fun resolver(): IndianRoadAuthorityResolver {
        cachedResolver?.let { return it }
        return synchronized(lock) {
            cachedResolver ?: runCatching {
                val raw = appContext.assets.open("deargormint/authorities.json").bufferedReader().use { it.readText() }
                IndianRoadAuthorityResolver(raw)
            }.getOrElse {
                IndianRoadAuthorityResolver("""{"version":"fallback","default":{"name":"Ministry of Road Transport and Highways (MoRTH)","to":["js.morth@gov.in"]},"national":{"NHAI":{"name":"National Highways Authority of India (NHAI)","to":["rajmargyatra@nhai.org"],"phone":"1033"}},"legal":{},"states":{},"cities":{}}""")
            }.also { cachedResolver = it }
        }
    }

    fun loadConfig(): DearGormintConfig = synchronized(lock) {
        val loaded = if (configFile.exists()) {
            runCatching { json.decodeFromString<DearGormintConfig>(configFile.readText()) }.getOrNull()
        } else null
        if (loaded != null && loaded.deviceId.isNotBlank()) return loaded
        val fresh = (loaded ?: DearGormintConfig()).copy(deviceId = UUID.randomUUID().toString())
        saveConfig(fresh)
        fresh
    }

    fun saveConfig(config: DearGormintConfig) = synchronized(lock) {
        runCatching {
            configFile.writeText(json.encodeToString(config))
        }
    }

    fun loadInvoices(): List<DearGormintInvoice> = synchronized(lock) {
        readJsonl<DearGormintInvoice>(invoicesFile) { json.decodeFromString<DearGormintInvoice>(it) }.reversed()
    }

    fun saveInvoice(invoice: DearGormintInvoice) = synchronized(lock) {
        runCatching {
            invoicesFile.appendText(json.encodeToString(invoice) + "\n")
        }
    }

    fun deleteInvoice(reportId: String) = synchronized(lock) {
        val remaining = readJsonl(invoicesFile) { json.decodeFromString<DearGormintInvoice>(it) }
            .filterNot { it.reportId == reportId }
        runCatching {
            invoicesFile.writeText(if (remaining.isEmpty()) "" else remaining.joinToString("\n") { json.encodeToString(it) } + "\n")
        }
    }

    fun loadMarks(): List<ManualPotholeMark> = synchronized(lock) {
        readJsonl<ManualPotholeMark>(marksFile) { json.decodeFromString<ManualPotholeMark>(it) }
    }

    fun appendMark(mark: ManualPotholeMark) = synchronized(lock) {
        runCatching {
            marksFile.appendText(json.encodeToString(mark) + "\n")
        }
    }

    fun clearMarks() = synchronized(lock) {
        runCatching { if (marksFile.exists()) marksFile.delete() }
    }

    fun createPhotoFileAndUri(): Pair<File, Uri?> {
        val file = File(photosDir, "pothole_${System.currentTimeMillis()}.jpg")
        val uri = runCatching {
            FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        }.getOrNull()
        return file to uri
    }

    /** Launches user's email app pre-addressed to NHAI / State PWD / City Corp with MoRTH CC'd & CSV attached. */
    fun launchOfficeEmailDraft(invoice: DearGormintInvoice, spots: List<DearGormintJoltSpot>): Boolean {
        return runCatching {
            val csvText = DearGormintBillingEngine.formatJoltsCsv(invoice, spots)
            val exportDir = File(appContext.cacheDir, "telemetry_exports").apply { mkdirs() }
            val csvFile = File(exportDir, "deargormint_${invoice.reportId}.csv").apply { writeText(csvText) }
            val csvUri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", csvFile)

            val photoUris = spots.mapNotNull { it.photoPath }.distinct().take(4).mapNotNull { path ->
                val f = File(path)
                if (f.exists()) runCatching { FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", f) }.getOrNull() else null
            }
            val allAttachments = ArrayList<Uri>().apply {
                add(csvUri)
                addAll(photoUris)
            }

            val intent = if (allAttachments.size > 1) {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "message/rfc822"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, allAttachments)
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_STREAM, csvUri)
                }
            }.apply {
                putExtra(Intent.EXTRA_EMAIL, invoice.toEmails.toTypedArray())
                putExtra(Intent.EXTRA_CC, invoice.ccEmails.toTypedArray())
                putExtra(Intent.EXTRA_SUBJECT, DearGormintEmailComposer.buildSubject(invoice))
                putExtra(Intent.EXTRA_TEXT, DearGormintEmailComposer.buildBody(invoice))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Send Dear Gormint Bump Bill").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    // --- Optional Official API.md v1 Client (requires explicit base URL + opt-in) ---

    suspend fun fetchRemoteStats(baseUrl: String, forceOffline: Boolean): DearGormintStats? = withContext(Dispatchers.IO) {
        val base = cleanBaseUrl(baseUrl) ?: return@withContext null
        if (forceOffline) return@withContext null
        val body = httpGet("$base/v1/stats", loadConfig().deviceId) ?: return@withContext null
        runCatching {
            val j = JSONObject(body)
            DearGormintStats(
                jolts = j.optLong("jolts"),
                potholes = j.optLong("potholes"),
                devices = j.optLong("devices"),
                photos = j.optLong("photos"),
                rides = j.optLong("rides"),
                updatedAtMs = j.optLong("updatedAt", System.currentTimeMillis()),
            )
        }.getOrNull()
    }

    suspend fun fetchRemotePotholes(
        baseUrl: String,
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        zoom: Int = 12,
        forceOffline: Boolean = false,
    ): List<DearGormintPotholePin> = withContext(Dispatchers.IO) {
        val base = cleanBaseUrl(baseUrl) ?: return@withContext emptyList()
        if (forceOffline) return@withContext emptyList()
        val url = String.format(Locale.US, "%s/v1/potholes?bbox=%.4f,%.4f,%.4f,%.4f&zoom=%d", base, south, west, north, east, zoom)
        val body = httpGet(url, loadConfig().deviceId) ?: return@withContext emptyList()
        runCatching {
            val items = JSONObject(body).optJSONArray("items") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until items.length()) {
                    val o = items.optJSONObject(i) ?: continue
                    val sev = when (o.optString("maxSeverity").uppercase(Locale.US)) {
                        "SEVERE" -> JoltSeverity.SEVERE
                        "MAJOR" -> JoltSeverity.MAJOR
                        else -> JoltSeverity.MINOR
                    }
                    val status = when (o.optString("status").lowercase(Locale.US)) {
                        "stale" -> PotholeMapStatus.STALE
                        "fixed" -> PotholeMapStatus.FIXED
                        "confirmed" -> PotholeMapStatus.CONFIRMED
                        else -> PotholeMapStatus.ACTIVE
                    }
                    add(
                        DearGormintPotholePin(
                            id = o.optString("id"),
                            lat = o.optDouble("lat"),
                            lon = o.optDouble("lon"),
                            count = o.optInt("count", 1),
                            maxSeverity = sev,
                            lastSeenMs = o.optLong("lastSeen"),
                            status = status,
                            road = o.optString("road"),
                            authority = o.optString("authority"),
                            photoCount = o.optJSONArray("photos")?.length() ?: o.optInt("photoCells", 0),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun uploadAnonymousRideJolts(
        config: DearGormintConfig,
        invoice: DearGormintInvoice,
        spots: List<DearGormintJoltSpot>,
        forceOffline: Boolean,
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!config.anonymousSharingEnabled) return@withContext false to "Anonymous sharing is OFF (enable opt-in in Settings & Credits)."
        if (forceOffline) return@withContext false to "Force Offline Mode is enabled."
        val base = cleanBaseUrl(config.apiBaseUrl) ?: return@withContext false to "No API backend URL configured — saved locally. Open deargormint.com/map to report online."
        val valid = spots.filter { it.lat != null && it.lon != null && !it.isManualMark }.take(2_000)
        if (valid.isEmpty()) return@withContext false to "No GPS-tagged jolts to upload."

        val eventsArr = JSONArray()
        valid.forEachIndexed { idx, s ->
            eventsArr.put(
                JSONObject().apply {
                    put("id", "${invoice.reportId}-$idx")
                    put("t", s.timestampMs)
                    put("lat", s.lat)
                    put("lon", s.lon)
                    put("severity", s.severity.name)
                    put("score", (s.peakG * 50f).toInt().coerceIn(1, 100))
                    put("accel", s.peakG * 9.80665)
                    put("jerk", s.peakG * 98.0)
                    put("speed", s.speedKmh / 3.6)
                },
            )
        }
        val payload = JSONObject().apply {
            put("rideId", invoice.reportId)
            put("startedAt", invoice.createdAtMs)
            put("distanceMeters", invoice.distanceKm * 1000.0)
            put("events", eventsArr)
        }
        val resp = httpPost("$base/v1/jolts", payload.toString(), config.deviceId)
        if (resp != null) {
            val accepted = runCatching { JSONObject(resp).optInt("accepted", valid.size) }.getOrDefault(valid.size)
            true to "Uploaded $accepted anonymous jolts to Dear Gormint API."
        } else {
            false to "Upload failed — check API URL or network."
        }
    }

    suspend fun verifyPotholeStatus(baseUrl: String, potholeId: String, stillThere: Boolean, forceOffline: Boolean): String? =
        withContext(Dispatchers.IO) {
            val base = cleanBaseUrl(baseUrl) ?: return@withContext null
            if (forceOffline) return@withContext null
            val payload = JSONObject().put("stillThere", stillThere).toString()
            val encId = java.net.URLEncoder.encode(potholeId, "UTF-8")
            val resp = httpPost("$base/v1/potholes/$encId/verify", payload, loadConfig().deviceId) ?: return@withContext null
            runCatching { JSONObject(resp).optString("status") }.getOrNull()
        }

    /** Encodes a captured photo to base64 JPEG (<= 1600 px longest side) using two-pass OOM-safe sampling. */
    fun encodeMarkPhotoBase64(photoPath: String): String? = runCatching {
        val f = File(photoPath)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        val rawMax = max(bounds.outWidth, bounds.outHeight)
        if (rawMax <= 0) return null
        var sample = 1
        while (rawMax / sample > 3200) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeFile(f.absolutePath, decodeOpts) ?: return null
        val longest = max(bmp.width, bmp.height).coerceAtLeast(1)
        val scaled = if (longest > 1600) {
            val scale = 1600f / longest
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
        } else bmp
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    private fun cleanBaseUrl(raw: String): String? {
        val s = raw.trim().trimEnd('/')
        if (s.isEmpty() || (!s.startsWith("https://") && !s.startsWith("http://"))) return null
        return s
    }

    private fun httpGet(url: String, deviceId: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .header("X-App", appContext.packageName)
            .header("X-App-Version", BuildConfig.VERSION_NAME)
            .header("X-Device", deviceId)
            .get()
            .build()
        httpClient.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }

    private fun httpPost(url: String, jsonBody: String, deviceId: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .header("X-App", appContext.packageName)
            .header("X-App-Version", BuildConfig.VERSION_NAME)
            .header("X-Device", deviceId)
            .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }

    private fun <T> readJsonl(file: File, decode: (String) -> T): List<T> {
        if (!file.exists()) return emptyList()
        val out = mutableListOf<T>()
        runCatching {
            file.useLines { seq ->
                seq.forEach { line ->
                    val t = line.trim()
                    if (t.isNotEmpty()) runCatching { decode(t) }.onSuccess { out.add(it) }
                }
            }
        }
        return out
    }

    companion object {
        @Volatile private var instance: DearGormintRepository? = null
        fun getInstance(context: Context): DearGormintRepository =
            instance ?: synchronized(this) {
                instance ?: DearGormintRepository(context.applicationContext).also { instance = it }
            }
    }
}
