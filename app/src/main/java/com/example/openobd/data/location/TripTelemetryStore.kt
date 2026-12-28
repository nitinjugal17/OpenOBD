package com.example.openobd.data.location

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.openobd.domain.export.TripDataExporter
import com.example.openobd.domain.toll.DetectedTollCrossing
import com.example.openobd.domain.toll.RecordedGpsPoint
import com.example.openobd.domain.toll.RecordedMotionEvent
import com.example.openobd.domain.toll.RecorderMetaState
import com.example.openobd.domain.toll.TollToTollLeg
import com.example.openobd.domain.toll.TripExportFormat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class ExportedTripFile(
    val fileName: String,
    val content: String,
    val mimeType: String,
    val savedDisplayLocation: String,
    val shareUri: Uri?,
)

/**
 * Crash-safe append-only local disk persistence for always-on GPS tracks, IMU/gyro bumps & rash
 * events, detected toll crossings, and toll-to-toll legs (`filesDir/trip_telemetry/`).
 */
class TripTelemetryStore(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "trip_telemetry").apply { mkdirs() }
    private val gpsFile = File(dir, "gps_points.jsonl")
    private val eventsFile = File(dir, "motion_events.jsonl")
    private val crossingsFile = File(dir, "toll_crossings.jsonl")
    private val legsFile = File(dir, "toll_legs.jsonl")
    private val metaFile = File(dir, "recorder_meta.json")

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val maxGpsBytes = 8L * 1024L * 1024L // 8 MB rolling cap (~45k GPS points)
    private val maxMotionEventsBytes = 4L * 1024L * 1024L // 4 MB rolling cap (~15k IMU events)

    fun loadMeta(): RecorderMetaState = synchronized(lock) {
        if (!metaFile.exists()) return RecorderMetaState()
        runCatching { json.decodeFromString<RecorderMetaState>(metaFile.readText()) }
            .getOrDefault(RecorderMetaState())
    }

    fun saveMeta(meta: RecorderMetaState) = synchronized(lock) {
        runCatching {
            val tmp = File(dir, "recorder_meta.json.tmp")
            tmp.writeText(json.encodeToString(meta))
            if (!tmp.renameTo(metaFile)) {
                metaFile.writeText(json.encodeToString(meta))
                tmp.delete()
            }
        }
    }

    fun appendGps(point: RecordedGpsPoint) = synchronized(lock) {
        runCatching {
            if (gpsFile.exists() && gpsFile.length() > maxGpsBytes) {
                compactJsonl(gpsFile, keepLastLines = 20_000)
            }
            gpsFile.appendText(json.encodeToString(point) + "\n")
        }
    }

    fun appendMotionEvent(event: RecordedMotionEvent) = synchronized(lock) {
        runCatching {
            if (eventsFile.exists() && eventsFile.length() > maxMotionEventsBytes) {
                compactJsonl(eventsFile, keepLastLines = 8_000)
            }
            eventsFile.appendText(json.encodeToString(event) + "\n")
        }
    }

    fun appendTollCrossing(crossing: DetectedTollCrossing) = synchronized(lock) {
        runCatching {
            crossingsFile.appendText(json.encodeToString(crossing) + "\n")
        }
    }

    fun appendTollLeg(leg: TollToTollLeg) = synchronized(lock) {
        runCatching {
            legsFile.appendText(json.encodeToString(leg) + "\n")
        }
    }

    fun loadGpsPoints(): List<RecordedGpsPoint> = synchronized(lock) {
        readJsonl(gpsFile) { json.decodeFromString(it) }
    }

    fun loadMotionEvents(): List<RecordedMotionEvent> = synchronized(lock) {
        readJsonl(eventsFile) { json.decodeFromString(it) }
    }

    fun loadRecentMotionEvents(limit: Int = 60): List<RecordedMotionEvent> =
        loadMotionEvents().takeLast(limit).reversed()

    fun loadTollCrossings(): List<DetectedTollCrossing> = synchronized(lock) {
        readJsonl(crossingsFile) { json.decodeFromString(it) }
    }

    fun loadTollLegs(): List<TollToTollLeg> = synchronized(lock) {
        readJsonl(legsFile) { json.decodeFromString(it) }
    }

    fun storageBytes(): Long = synchronized(lock) {
        listOf(gpsFile, eventsFile, crossingsFile, legsFile, metaFile).sumOf {
            if (it.exists()) it.length() else 0L
        }
    }

    fun clearAll() = synchronized(lock) {
        listOf(gpsFile, eventsFile, crossingsFile, legsFile).forEach { runCatching { if (it.exists()) it.delete() } }
    }

    fun exportToFile(
        format: TripExportFormat,
        meta: RecorderMetaState,
        peakObservedG: Float,
        smoothnessScore: Int,
        writeToDownloads: Boolean,
    ): ExportedTripFile {
        val gps = loadGpsPoints()
        val events = loadMotionEvents()
        val crossings = loadTollCrossings()
        val legs = loadTollLegs()
        val nowMs = System.currentTimeMillis()
        val fileName = TripDataExporter.buildFileName(format, nowMs)
        val content = TripDataExporter.format(
            format = format,
            gpsPoints = gps,
            motionEvents = events,
            tollCrossings = crossings,
            tollLegs = legs,
            sessionStartedAtMs = meta.sessionStartedAtMs,
            totalDistanceKm = meta.gpsTotalDistanceKm,
            rejectedJumpCount = meta.gpsRejectedJumpCount,
            peakObservedG = peakObservedG,
            smoothnessScore = smoothnessScore,
            exportedAtMs = nowMs,
        )

        val exportCacheDir = File(appContext.cacheDir, "telemetry_exports").apply { mkdirs() }
        val cacheFile = File(exportCacheDir, fileName)
        cacheFile.writeText(content)
        val shareUri = runCatching {
            FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", cacheFile)
        }.getOrNull()

        var displayLocation = "Cache (${cacheFile.name})"
        if (writeToDownloads && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val saved = runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/OpenOBD")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = appContext.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
                try {
                    val stream = resolver.openOutputStream(uri)
                        ?: run {
                            resolver.delete(uri, null, null)
                            return@runCatching false
                        }
                    stream.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    true
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    false
                }
            }.getOrDefault(false)
            if (saved) {
                displayLocation = "Downloads/OpenOBD/$fileName"
            }
        }
        return ExportedTripFile(
            fileName = fileName,
            content = content,
            mimeType = format.mimeType,
            savedDisplayLocation = displayLocation,
            shareUri = shareUri,
        )
    }

    fun launchShareSheet(exported: ExportedTripFile) {
        val uri = exported.shareUri ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = exported.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD Trip Data — ${exported.fileName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${exported.fileName}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(chooser) }
    }

    private fun <T> readJsonl(file: File, decode: (String) -> T): List<T> {
        if (!file.exists()) return emptyList()
        val out = mutableListOf<T>()
        runCatching {
            file.useLines { seq ->
                seq.forEach { line ->
                    val trimmed = line.trim()
                    if (trimmed.isNotEmpty()) {
                        runCatching { decode(trimmed) }.onSuccess { out.add(it) }
                    }
                }
            }
        }
        return out
    }

    private fun compactJsonl(file: File, keepLastLines: Int) {
        if (!file.exists() || keepLastLines <= 0) return
        runCatching {
            val ring = ArrayDeque<String>(keepLastLines.coerceAtMost(2048))
            file.bufferedReader(Charsets.UTF_8).useLines { seq ->
                seq.forEach { line ->
                    if (line.isNotEmpty()) {
                        if (ring.size >= keepLastLines) ring.removeFirst()
                        ring.addLast(line)
                    }
                }
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.bufferedWriter(Charsets.UTF_8).use { w ->
                ring.forEach { ln ->
                    w.write(ln)
                    w.newLine()
                }
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}
