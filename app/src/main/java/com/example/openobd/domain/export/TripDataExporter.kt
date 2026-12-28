package com.example.openobd.domain.export

import com.example.openobd.domain.toll.DetectedTollCrossing
import com.example.openobd.domain.toll.RecordedGpsPoint
import com.example.openobd.domain.toll.RecordedMotionEvent
import com.example.openobd.domain.toll.TollToTollLeg
import com.example.openobd.domain.toll.TripExportFormat
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

@Serializable
data class FullTripExportBundle(
    val schemaVersion: Int = 1,
    val dataset: String = "openobd_trip_gps_gyro_toll_telemetry",
    val exportedAtIso: String,
    val sessionStartedIso: String?,
    val summary: TripExportSummary,
    val tollCrossings: List<DetectedTollCrossing>,
    val tollToTollLegs: List<TollToTollLeg>,
    val motionEvents: List<RecordedMotionEvent>,
    val gpsPoints: List<RecordedGpsPoint>,
)

@Serializable
data class TripExportSummary(
    val gpsPointCount: Int,
    val gpsRejectedJumpCount: Int,
    val totalDistanceKm: Double,
    val bumpCount: Int,
    val rashEventCount: Int,
    val tollCrossingCount: Int,
    val completedTollLegCount: Int,
    val peakObservedG: Double,
    val smoothnessScore: Int,
)

/**
 * Pure Kotlin exporter converting recorded GPS tracks, gyro/accelerometer bump & rash events,
 * and automatic toll-to-toll legs into downloadable JSON, CSV, and GPX files.
 */
object TripDataExporter {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun buildFileName(format: TripExportFormat, timestampMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        return "openobd_trip_${format.slug}_$stamp.${format.extension}"
    }

    fun format(
        format: TripExportFormat,
        gpsPoints: List<RecordedGpsPoint>,
        motionEvents: List<RecordedMotionEvent>,
        tollCrossings: List<DetectedTollCrossing>,
        tollLegs: List<TollToTollLeg>,
        sessionStartedAtMs: Long = 0L,
        totalDistanceKm: Double = 0.0,
        rejectedJumpCount: Int = 0,
        peakObservedG: Float = 0f,
        smoothnessScore: Int = 100,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String = when (format) {
        TripExportFormat.FULL_JSON -> formatFullJson(
            gpsPoints, motionEvents, tollCrossings, tollLegs, sessionStartedAtMs,
            totalDistanceKm, rejectedJumpCount, peakObservedG, smoothnessScore, exportedAtMs,
        )
        TripExportFormat.GPS_CSV -> formatGpsCsv(gpsPoints)
        TripExportFormat.EVENTS_CSV -> formatEventsCsv(motionEvents)
        TripExportFormat.TOLL_LEGS_CSV -> formatTollLegsCsv(tollLegs)
        TripExportFormat.GPX -> formatGpx(gpsPoints, motionEvents, tollCrossings, exportedAtMs)
    }

    fun formatFullJson(
        gpsPoints: List<RecordedGpsPoint>,
        motionEvents: List<RecordedMotionEvent>,
        tollCrossings: List<DetectedTollCrossing>,
        tollLegs: List<TollToTollLeg>,
        sessionStartedAtMs: Long,
        totalDistanceKm: Double,
        rejectedJumpCount: Int,
        peakObservedG: Float,
        smoothnessScore: Int,
        exportedAtMs: Long,
    ): String {
        val bumps = motionEvents.count { !it.type.isRash }
        val rash = motionEvents.count { it.type.isRash }
        val bundle = FullTripExportBundle(
            exportedAtIso = iso(exportedAtMs),
            sessionStartedIso = sessionStartedAtMs.takeIf { it > 0L }?.let(::iso),
            summary = TripExportSummary(
                gpsPointCount = gpsPoints.size,
                gpsRejectedJumpCount = rejectedJumpCount,
                totalDistanceKm = round(totalDistanceKm * 1000.0) / 1000.0,
                bumpCount = bumps,
                rashEventCount = rash,
                tollCrossingCount = tollCrossings.size,
                completedTollLegCount = tollLegs.size,
                peakObservedG = round(peakObservedG.toDouble() * 1000.0) / 1000.0,
                smoothnessScore = smoothnessScore,
            ),
            tollCrossings = tollCrossings,
            tollToTollLegs = tollLegs,
            motionEvents = motionEvents,
            gpsPoints = gpsPoints,
        )
        return json.encodeToString(bundle)
    }

    fun formatGpsCsv(points: List<RecordedGpsPoint>): String {
        val sb = StringBuilder()
        sb.appendLine("timestamp_ms,timestamp_iso,lat,lon,speed_kmh,bearing_deg,altitude_m,accuracy_m,provider,mock,road_name,speed_limit_kmh,toll_leg_id")
        for (p in points) {
            sb.append(p.timestampMs).append(',')
            sb.append(csv(iso(p.timestampMs))).append(',')
            sb.append(fmt(p.lat, 6)).append(',')
            sb.append(fmt(p.lon, 6)).append(',')
            sb.append(fmt(p.speedKmh, 2)).append(',')
            sb.append(p.bearingDeg?.let { fmt(it.toDouble(), 1) }.orEmpty()).append(',')
            sb.append(p.altitudeM?.let { fmt(it, 1) }.orEmpty()).append(',')
            sb.append(fmt(p.accuracyM.toDouble(), 1)).append(',')
            sb.append(csv(p.provider)).append(',')
            sb.append(p.isMock).append(',')
            sb.append(csv(p.roadName)).append(',')
            sb.append(p.speedLimitKmh?.let { fmt(it, 0) }.orEmpty()).append(',')
            sb.appendLine(csv(p.tollLegId))
        }
        return sb.toString()
    }

    fun formatEventsCsv(events: List<RecordedMotionEvent>): String {
        val sb = StringBuilder()
        sb.appendLine("id,timestamp_ms,timestamp_iso,event_type,severity,is_rash,lat,lon,speed_kmh,peak_g,accel_x_g,accel_y_g,accel_z_g,gyro_x_dps,gyro_y_dps,gyro_z_dps,road_name,toll_leg_id,note")
        for (e in events) {
            sb.append(csv(e.id)).append(',')
            sb.append(e.timestampMs).append(',')
            sb.append(csv(iso(e.timestampMs))).append(',')
            sb.append(csv(e.type.name)).append(',')
            sb.append(csv(e.severity.name)).append(',')
            sb.append(e.type.isRash).append(',')
            sb.append(e.lat?.let { fmt(it, 6) }.orEmpty()).append(',')
            sb.append(e.lon?.let { fmt(it, 6) }.orEmpty()).append(',')
            sb.append(fmt(e.speedKmh, 1)).append(',')
            sb.append(fmt(e.peakG.toDouble(), 3)).append(',')
            sb.append(fmt(e.accelXG.toDouble(), 3)).append(',')
            sb.append(fmt(e.accelYG.toDouble(), 3)).append(',')
            sb.append(fmt(e.accelZG.toDouble(), 3)).append(',')
            sb.append(fmt(e.gyroXDegS.toDouble(), 2)).append(',')
            sb.append(fmt(e.gyroYDegS.toDouble(), 2)).append(',')
            sb.append(fmt(e.gyroZDegS.toDouble(), 2)).append(',')
            sb.append(csv(e.roadName)).append(',')
            sb.append(csv(e.tollLegId)).append(',')
            sb.appendLine(csv(e.note))
        }
        return sb.toString()
    }

    fun formatTollLegsCsv(legs: List<TollToTollLeg>): String {
        val sb = StringBuilder()
        sb.appendLine("leg_id,from_toll,from_iso,to_toll,to_iso,road_name,distance_km,elapsed_sec,avg_kmh,max_kmh,bumps,mild_bumps,mod_bumps,severe_bumps,rash_events,harsh_brakes,harsh_accels,harsh_corners,swerves,overspeeds,smoothness_score,est_limit_kmh,within_limit")
        for (l in legs) {
            sb.append(csv(l.id)).append(',')
            sb.append(csv(l.fromTollName)).append(',')
            sb.append(csv(iso(l.fromTollAtMs))).append(',')
            sb.append(csv(l.toTollName)).append(',')
            sb.append(csv(iso(l.toTollAtMs))).append(',')
            sb.append(csv(l.roadName)).append(',')
            sb.append(fmt(l.distanceKm, 2)).append(',')
            sb.append(l.elapsedSec).append(',')
            sb.append(fmt(l.avgSpeedKmh, 1)).append(',')
            sb.append(fmt(l.maxSpeedKmh, 1)).append(',')
            sb.append(l.bumpCount).append(',')
            sb.append(l.mildBumps).append(',')
            sb.append(l.modBumps).append(',')
            sb.append(l.severeBumps).append(',')
            sb.append(l.rashCount).append(',')
            sb.append(l.harshBrakeCount).append(',')
            sb.append(l.harshAccelCount).append(',')
            sb.append(l.harshCornerCount).append(',')
            sb.append(l.swerveCount).append(',')
            sb.append(l.overspeedCount).append(',')
            sb.append(l.smoothnessScore).append(',')
            sb.append(fmt(l.estimatedSpeedLimitKmh, 0)).append(',')
            sb.appendLine(l.wasWithinLimit)
        }
        return sb.toString()
    }

    fun formatGpx(
        gpsPoints: List<RecordedGpsPoint>,
        motionEvents: List<RecordedMotionEvent>,
        tollCrossings: List<DetectedTollCrossing>,
        exportedAtMs: Long,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="OpenOBD AI" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("""  <metadata><name>OpenOBD Trip, Bumps &amp; Toll Log</name><time>${iso(exportedAtMs)}</time></metadata>""")
        for (tx in tollCrossings) {
            sb.appendLine(
                """  <wpt lat="${fmt(tx.lat, 6)}" lon="${fmt(tx.lon, 6)}"><time>${iso(tx.crossedAtMs)}</time><name>${xml(tx.tollName)}</name><type>TOLL_GATE</type><desc>${xml("${tx.roadName} (${tx.source})")}</desc></wpt>""",
            )
        }
        for (ev in motionEvents) {
            val eLat = ev.lat ?: continue
            val eLon = ev.lon ?: continue
            sb.appendLine(
                """  <wpt lat="${fmt(eLat, 6)}" lon="${fmt(eLon, 6)}"><time>${iso(ev.timestampMs)}</time><name>${xml("${ev.type.label} (${ev.severity.label})")}</name><type>${xml(ev.type.name)}</type><desc>${xml("${ev.note} @ ${fmt(ev.speedKmh, 0)} km/h")}</desc></wpt>""",
            )
        }
        sb.appendLine("  <trk><name>OpenOBD GPS Track</name><trkseg>")
        for (p in gpsPoints) {
            val eleTag = p.altitudeM?.let { "<ele>${fmt(it, 1)}</ele>" }.orEmpty()
            sb.appendLine("""    <trkpt lat="${fmt(p.lat, 6)}" lon="${fmt(p.lon, 6)}">$eleTag<time>${iso(p.timestampMs)}</time></trkpt>""")
        }
        sb.appendLine("  </trkseg></trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    private fun iso(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }

    private fun fmt(v: Double, decimals: Int): String = String.format(Locale.US, "%.${decimals}f", v)

    private fun csv(raw: String): String {
        val clean = raw.replace('\r', ' ').replace('\n', ' ')
        val safe = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$clean"
        } else {
            clean
        }
        val quote = safe.contains(',') || safe.contains('"')
        return if (!quote) safe else "\"${safe.replace("\"", "\"\"")}\""
    }

    private fun xml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
