package com.example.openobd.domain.toll

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class RoadEventType(val label: String, val mapSymbol: String, val isRash: Boolean) {
    BUMP("Bump / Pothole", "b", isRash = false),
    HARSH_BRAKE("Harsh Brake", "!", isRash = true),
    HARSH_ACCEL("Harsh Accel", "^", isRash = true),
    HARSH_CORNER("Sharp Corner", "~", isRash = true),
    SWERVE("Swerve", "S", isRash = true),
    OVERSPEED("Overspeed", "O", isRash = true),
}

enum class RoadEventSeverity(val label: String, val penaltyPoints: Int) {
    MILD("Mild", 3),
    MODERATE("Moderate", 6),
    SEVERE("Severe", 10),
}

enum class BumpSensitivity(val label: String, val thresholdG: Float) {
    HIGH("High (Sensitive)", 0.36f),
    NORMAL("Normal", 0.52f),
    OFFROAD("Off-road / Firm", 0.78f),
}

enum class TripExportFormat(val slug: String, val label: String, val extension: String, val mimeType: String) {
    FULL_JSON("full", "Full JSON Bundle", "json", "application/json"),
    GPS_CSV("gps", "GPS Track CSV", "csv", "text/csv"),
    EVENTS_CSV("gyro_events", "Gyro / Bumps & Rash CSV", "csv", "text/csv"),
    TOLL_LEGS_CSV("toll_legs", "Toll Legs CSV", "csv", "text/csv"),
    GPX("track", "GPX Track + Waypoints", "gpx", "application/gpx+xml"),
}

@Serializable
data class RecordedGpsPoint(
    val timestampMs: Long,
    val lat: Double,
    val lon: Double,
    val speedKmh: Double,
    val bearingDeg: Float? = null,
    val altitudeM: Double? = null,
    val accuracyM: Float,
    val provider: String,
    val isMock: Boolean = false,
    val roadName: String = "",
    val speedLimitKmh: Double? = null,
    val tollLegId: String = "",
)

@Serializable
data class RecordedMotionEvent(
    val id: String,
    val timestampMs: Long,
    val type: RoadEventType,
    val severity: RoadEventSeverity,
    val lat: Double? = null,
    val lon: Double? = null,
    val speedKmh: Double = 0.0,
    val peakG: Float = 0f,
    val accelXG: Float = 0f,
    val accelYG: Float = 0f,
    val accelZG: Float = 0f,
    val gyroXDegS: Float = 0f,
    val gyroYDegS: Float = 0f,
    val gyroZDegS: Float = 0f,
    val roadName: String = "",
    val tollLegId: String = "",
    val note: String = "",
)

@Serializable
data class DetectedTollCrossing(
    val id: String,
    val tollName: String,
    val roadName: String,
    val lat: Double,
    val lon: Double,
    val crossedAtMs: Long,
    val bearingDeg: Float? = null,
    val isManual: Boolean = false,
    val source: String = "OSM_AUTO",
)

@Serializable
data class TollToTollLeg(
    val id: String,
    val fromTollName: String,
    val fromTollAtMs: Long,
    val fromLat: Double,
    val fromLon: Double,
    val toTollName: String,
    val toTollAtMs: Long,
    val toLat: Double,
    val toLon: Double,
    val roadName: String,
    val distanceKm: Double,
    val elapsedSec: Long,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val bumpCount: Int = 0,
    val mildBumps: Int = 0,
    val modBumps: Int = 0,
    val severeBumps: Int = 0,
    val rashCount: Int = 0,
    val harshBrakeCount: Int = 0,
    val harshAccelCount: Int = 0,
    val harshCornerCount: Int = 0,
    val swerveCount: Int = 0,
    val overspeedCount: Int = 0,
    val smoothnessScore: Int = 100,
    val estimatedSpeedLimitKmh: Double = 80.0,
    val wasWithinLimit: Boolean = true,
)

@Serializable
data class UpcomingTollSuggestion(
    val id: String,
    val name: String,
    val roadName: String,
    val lat: Double,
    val lon: Double,
    val distanceKm: Double,
    val bearingDeg: Double,
    val bearingDeltaDeg: Double,
    val etaMin: Int,
    val source: String,
)

data class LiveGyroSnapshot(
    val hasGyro: Boolean = false,
    val hasAccel: Boolean = false,
    val usesLinearAccel: Boolean = false,
    val accelXG: Float = 0f,
    val accelYG: Float = 0f,
    val accelZG: Float = 0f,
    val gyroXDegS: Float = 0f,
    val gyroYDegS: Float = 0f,
    val gyroZDegS: Float = 0f,
    val peakG: Float = 0f,
    val sampleRateHz: Float = 0f,
)

@Serializable
data class RecorderMetaState(
    val isEnabled: Boolean = false,
    val sessionStartedAtMs: Long = 0L,
    val bumpSensitivity: BumpSensitivity = BumpSensitivity.NORMAL,
    val lastTollCrossing: DetectedTollCrossing? = null,
    val activeLegId: String = "",
    val activeLegDistKm: Double = 0.0,
    val activeLegMaxSpeedKmh: Double = 0.0,
    val activeLegBumpCount: Int = 0,
    val activeLegMildBumps: Int = 0,
    val activeLegModBumps: Int = 0,
    val activeLegSevereBumps: Int = 0,
    val activeLegRashCount: Int = 0,
    val activeLegBrakeCount: Int = 0,
    val activeLegAccelCount: Int = 0,
    val activeLegCornerCount: Int = 0,
    val activeLegSwerveCount: Int = 0,
    val activeLegOverspeedCount: Int = 0,
    val activeLegPenalty: Int = 0,
    val gpsPointsCount: Int = 0,
    val gpsRejectedJumpCount: Int = 0,
    val gpsTotalDistanceKm: Double = 0.0,
    val totalBumpCount: Int = 0,
    val totalRashCount: Int = 0,
    val totalPenaltyPoints: Int = 0,
)

data class TripRecorderState(
    val isEnabled: Boolean = false,
    val isServiceRunning: Boolean = false,
    val sessionStartedAtMs: Long = 0L,
    val bumpSensitivity: BumpSensitivity = BumpSensitivity.NORMAL,
    val gpsPointsCount: Int = 0,
    val gpsRejectedJumpCount: Int = 0,
    val gpsTotalDistanceKm: Double = 0.0,
    val gpsQualityLabel: String = "IDLE",
    val autoDetectedRoadName: String = "",
    val autoDetectedHighwayClass: String = "",
    val upcomingToll: UpcomingTollSuggestion? = null,
    val nearbyTollCandidates: List<UpcomingTollSuggestion> = emptyList(),
    val lastTollCrossing: DetectedTollCrossing? = null,
    val activeTollLegElapsedSec: Long = 0L,
    val activeTollLegDistKm: Double = 0.0,
    val activeTollLegAvgKmh: Double = 0.0,
    val activeTollLegMinLegalSec: Long? = null,
    val activeTollLegWaitSec: Long = 0L,
    val activeTollLegVerdict: String = "",
    val activeLegBumpCount: Int = 0,
    val activeLegRashCount: Int = 0,
    val totalBumpCount: Int = 0,
    val totalRashCount: Int = 0,
    val smoothnessScore: Int = 100,
    val liveGyro: LiveGyroSnapshot = LiveGyroSnapshot(),
    val recentEvents: List<RecordedMotionEvent> = emptyList(),
    val mapMotionEvents: List<RecordedMotionEvent> = emptyList(),
    val completedTollLegs: List<TollToTollLeg> = emptyList(),
    val storageBytes: Long = 0L,
    val statusNotice: String? = null,
    val lastExportNotice: String? = null,
)

data class GpsFilterResult(
    val accepted: Boolean,
    val deltaKm: Double = 0.0,
    val impliedSpeedKmh: Double = 0.0,
    val rejectReason: String? = null,
)

/**
 * Pure Kotlin GPS sanity & jump rejection filter so indoor drift or momentary GNSS glitches
 * never corrupt distance logs, speed averages, or toll-to-toll calculations.
 */
object GpsFixFilter {
    private const val MAX_ACCURACY_M = 85f
    private const val MAX_REALISTIC_SPEED_KMH = 280.0
    private const val MIN_MOVE_KM = 0.005

    fun evaluate(
        prevLat: Double?,
        prevLon: Double?,
        prevTsMs: Long?,
        newLat: Double,
        newLon: Double,
        newTsMs: Long,
        accuracyM: Float,
    ): GpsFilterResult {
        if (!TollGeoUtils.isValidCoord(newLat, newLon)) {
            return GpsFilterResult(false, rejectReason = "Invalid coordinates")
        }
        if (accuracyM.isFinite() && accuracyM > MAX_ACCURACY_M) {
            return GpsFilterResult(false, rejectReason = "Weak accuracy ±${accuracyM.toInt()}m")
        }
        if (prevLat == null || prevLon == null || prevTsMs == null || prevTsMs <= 0L) {
            return GpsFilterResult(true, deltaKm = 0.0)
        }
        val dtMs = newTsMs - prevTsMs
        if (dtMs <= 0L) {
            return GpsFilterResult(false, rejectReason = "Non-monotonic timestamp")
        }
        val distKm = TollGeoUtils.haversineKm(prevLat, prevLon, newLat, newLon)
        val impliedKmh = distKm / (dtMs / 3_600_000.0)
        if (dtMs in 250L..15_000L && distKm > 0.05 && impliedKmh > MAX_REALISTIC_SPEED_KMH) {
            return GpsFilterResult(false, impliedSpeedKmh = impliedKmh, rejectReason = "Teleport jump (${impliedKmh.roundToInt()} km/h)")
        }
        return GpsFilterResult(
            accepted = true,
            deltaKm = if (distKm >= MIN_MOVE_KM) distKm else 0.0,
            impliedSpeedKmh = impliedKmh,
        )
    }
}

/**
 * Pure Kotlin IMU/Gyro bump, pothole, and rash-driving event detector.
 * Works with or without a gyroscope (uses yaw-rate + lateral accel when gyro is present).
 */
class MotionEventDetector(
    private var sensitivity: BumpSensitivity = BumpSensitivity.NORMAL,
) {
    private val lastEventMs = mutableMapOf<RoadEventType, Long>()
    private var lastYawSign: Int = 0
    private var lastStrongYawMs: Long = 0L
    private var peakObservedG: Float = 0f

    fun setSensitivity(next: BumpSensitivity) {
        sensitivity = next
    }

    fun getSensitivity(): BumpSensitivity = sensitivity

    fun peakObservedG(): Float = peakObservedG

    fun reset() {
        lastEventMs.clear()
        lastYawSign = 0
        lastStrongYawMs = 0L
        peakObservedG = 0f
    }

    fun evaluate(
        timestampMs: Long,
        latG: Float,
        longG: Float,
        vertG: Float,
        gyroXDegS: Float,
        gyroYDegS: Float,
        gyroZDegS: Float,
        hasGyro: Boolean,
        speedKmh: Double,
        lat: Double?,
        lon: Double?,
        roadName: String,
        speedLimitKmh: Double?,
        tollLegId: String,
    ): List<RecordedMotionEvent> {
        val totalG = hypot(hypot(latG, longG), vertG)
        if (totalG > peakObservedG && totalG < 16f) peakObservedG = totalG

        val out = mutableListOf<RecordedMotionEvent>()
        val yawDegS = gyroZDegS

        // 1. Vertical bump / pothole detection (allow sharp >= 0.85g tap even when stationary for bench checks)
        val absVert = abs(vertG)
        val bumpThr = sensitivity.thresholdG
        val bumpAllowedSpeed = speedKmh >= 5.0 || absVert >= 0.85f
        if (bumpAllowedSpeed && absVert >= bumpThr && cooldownReady(RoadEventType.BUMP, timestampMs, 1_200L)) {
            val sev = when {
                absVert >= bumpThr * 1.9f -> RoadEventSeverity.SEVERE
                absVert >= bumpThr * 1.4f -> RoadEventSeverity.MODERATE
                else -> RoadEventSeverity.MILD
            }
            out.add(
                buildEvent(
                    type = RoadEventType.BUMP,
                    severity = sev,
                    ts = timestampMs,
                    lat = lat,
                    lon = lon,
                    speedKmh = speedKmh,
                    peakG = absVert,
                    ax = latG,
                    ay = longG,
                    az = vertG,
                    gx = gyroXDegS,
                    gy = gyroYDegS,
                    gz = gyroZDegS,
                    roadName = roadName,
                    tollLegId = tollLegId,
                    note = "${String.format(Locale.US, "%.2fg", absVert)} vertical jolt",
                ),
            )
        }

        // Driver-controlled rash events require motion (>= 3 km/h) to avoid desk-handling false positives
        if (speedKmh >= 3.0) {
            // 2. Harsh Braking
            if (longG <= -0.36f && cooldownReady(RoadEventType.HARSH_BRAKE, timestampMs, 2_500L)) {
                val sev = when {
                    longG <= -0.62f -> RoadEventSeverity.SEVERE
                    longG <= -0.48f -> RoadEventSeverity.MODERATE
                    else -> RoadEventSeverity.MILD
                }
                out.add(
                    buildEvent(
                        RoadEventType.HARSH_BRAKE, sev, timestampMs, lat, lon, speedKmh,
                        abs(longG), latG, longG, vertG, gyroXDegS, gyroYDegS, gyroZDegS,
                        roadName, tollLegId, "${String.format(Locale.US, "%.2fg", abs(longG))} decel",
                    ),
                )
            }

            // 3. Harsh Acceleration
            if (longG >= 0.36f && cooldownReady(RoadEventType.HARSH_ACCEL, timestampMs, 2_500L)) {
                val sev = when {
                    longG >= 0.60f -> RoadEventSeverity.SEVERE
                    longG >= 0.46f -> RoadEventSeverity.MODERATE
                    else -> RoadEventSeverity.MILD
                }
                out.add(
                    buildEvent(
                        RoadEventType.HARSH_ACCEL, sev, timestampMs, lat, lon, speedKmh,
                        abs(longG), latG, longG, vertG, gyroXDegS, gyroYDegS, gyroZDegS,
                        roadName, tollLegId, "${String.format(Locale.US, "%.2fg", abs(longG))} accel",
                    ),
                )
            }

            // 4. Harsh Cornering (lateral G or gyro yaw rate)
            val absLat = abs(latG)
            val absYaw = if (hasGyro) abs(yawDegS) else 0f
            val cornerTrigger = absLat >= 0.38f || (hasGyro && absYaw >= 36f && speedKmh >= 20.0)
            if (cornerTrigger && cooldownReady(RoadEventType.HARSH_CORNER, timestampMs, 2_500L)) {
                val sev = when {
                    absLat >= 0.62f || absYaw >= 60f -> RoadEventSeverity.SEVERE
                    absLat >= 0.48f || absYaw >= 48f -> RoadEventSeverity.MODERATE
                    else -> RoadEventSeverity.MILD
                }
                val note = if (hasGyro && absYaw >= 25f) {
                    "${String.format(Locale.US, "%.2fg", absLat)} · ${absYaw.roundToInt()}°/s yaw"
                } else {
                    "${String.format(Locale.US, "%.2fg", absLat)} lateral"
                }
                out.add(
                    buildEvent(
                        RoadEventType.HARSH_CORNER, sev, timestampMs, lat, lon, speedKmh,
                        max(absLat, totalG), latG, longG, vertG, gyroXDegS, gyroYDegS, gyroZDegS,
                        roadName, tollLegId, note,
                    ),
                )
            }

            // 5. Rapid Swerve / Lane-Dart (gyro yaw sign reversal within 1.2 s)
            if (hasGyro && speedKmh >= 25.0 && absYaw >= 28f) {
                val sign = if (yawDegS >= 0f) 1 else -1
                if (lastYawSign != 0 && sign != lastYawSign && (timestampMs - lastStrongYawMs) in 100L..1_200L) {
                    if (cooldownReady(RoadEventType.SWERVE, timestampMs, 3_000L)) {
                        val sev = if (absYaw >= 50f) RoadEventSeverity.SEVERE else RoadEventSeverity.MODERATE
                        out.add(
                            buildEvent(
                                RoadEventType.SWERVE, sev, timestampMs, lat, lon, speedKmh,
                                totalG, latG, longG, vertG, gyroXDegS, gyroYDegS, gyroZDegS,
                                roadName, tollLegId, "Rapid ${absYaw.roundToInt()}°/s yaw reversal",
                            ),
                        )
                    }
                }
                lastYawSign = sign
                lastStrongYawMs = timestampMs
            }

            // 6. Overspeed Burst (> 8 km/h above current road speed limit)
            if (speedLimitKmh != null && speedLimitKmh > 0.0 && speedKmh > speedLimitKmh + 8.0) {
                if (cooldownReady(RoadEventType.OVERSPEED, timestampMs, 15_000L)) {
                    val over = speedKmh - speedLimitKmh
                    val sev = when {
                        over >= 25.0 -> RoadEventSeverity.SEVERE
                        over >= 15.0 -> RoadEventSeverity.MODERATE
                        else -> RoadEventSeverity.MILD
                    }
                    out.add(
                        buildEvent(
                            RoadEventType.OVERSPEED, sev, timestampMs, lat, lon, speedKmh,
                            totalG, latG, longG, vertG, gyroXDegS, gyroYDegS, gyroZDegS,
                            roadName, tollLegId, "+${over.roundToInt()} km/h over ${speedLimitKmh.roundToInt()} limit",
                        ),
                    )
                }
            }
        }

        return out
    }

    private fun cooldownReady(type: RoadEventType, nowMs: Long, cooldownMs: Long): Boolean {
        val prev = lastEventMs[type]
        if (prev != null && nowMs - prev < cooldownMs) return false
        lastEventMs[type] = nowMs
        return true
    }

    private fun buildEvent(
        type: RoadEventType,
        severity: RoadEventSeverity,
        ts: Long,
        lat: Double?,
        lon: Double?,
        speedKmh: Double,
        peakG: Float,
        ax: Float,
        ay: Float,
        az: Float,
        gx: Float,
        gy: Float,
        gz: Float,
        roadName: String,
        tollLegId: String,
        note: String,
    ): RecordedMotionEvent = RecordedMotionEvent(
        id = "ev-${type.name.take(3).lowercase(Locale.US)}-${ts}",
        timestampMs = ts,
        type = type,
        severity = severity,
        lat = lat,
        lon = lon,
        speedKmh = speedKmh,
        peakG = peakG,
        accelXG = ax,
        accelYG = ay,
        accelZG = az,
        gyroXDegS = gx,
        gyroYDegS = gy,
        gyroZDegS = gz,
        roadName = roadName,
        tollLegId = tollLegId,
        note = note,
    )
}

/**
 * Pure Kotlin automatic toll-gate discovery, heading-aware upcoming plaza ranking,
 * hysteresis crossing detection, and toll-to-toll timing calculator (works with NO destination set!).
 */
object AutoTollMatcher {
    const val CROSSING_ENTER_RADIUS_KM = 0.16
    const val CROSSING_EXIT_REARM_KM = 0.28
    const val MIN_CROSSING_COOLDOWN_MS = 45_000L

    data class TollGateCandidate(
        val id: String,
        val name: String,
        val roadName: String,
        val lat: Double,
        val lon: Double,
        val source: String,
    )

    data class ActiveLegTiming(
        val elapsedSec: Long,
        val avgSpeedKmh: Double,
        val minLegalSec: Long?,
        val waitSec: Long,
        val verdict: String,
    )

    fun catalogCandidates(): List<TollGateCandidate> = buildList {
        TollCorridorCatalog.builtInCorridors.forEach { c ->
            add(TollGateCandidate("cat-${c.id}-a", c.gateA.name, c.highway, c.gateA.lat, c.gateA.lon, "CATALOG"))
            add(TollGateCandidate("cat-${c.id}-b", c.gateB.name, c.highway, c.gateB.lat, c.gateB.lon, "CATALOG"))
        }
    }.distinctBy { "${(it.lat * 200).roundToInt()}_${(it.lon * 200).roundToInt()}" }

    fun routeTollCandidates(analysis: RoadRouteAnalysis?): List<TollGateCandidate> =
        analysis?.limiters.orEmpty()
            .filter { it.type == RoadLimiterType.TOLL_BOOTH }
            .map { lim ->
                TollGateCandidate(
                    id = lim.id,
                    name = lim.label,
                    roadName = analysis?.segments?.maxByOrNull { it.distanceKm }?.roadName.orEmpty(),
                    lat = lim.lat,
                    lon = lim.lon,
                    source = "ROUTE",
                )
            }

    /**
     * Ranks upcoming toll gates strictly ahead of the vehicle based on heading bearing
     * (rejects plazas behind the car when moving with a valid bearing).
     */
    fun rankUpcomingTolls(
        lat: Double,
        lon: Double,
        bearingDeg: Float?,
        speedKmh: Double,
        currentRoadName: String,
        candidates: List<TollGateCandidate>,
        lastCrossedTollId: String? = null,
        maxDistanceKm: Double = 120.0,
    ): List<UpcomingTollSuggestion> {
        if (!TollGeoUtils.isValidCoord(lat, lon)) return emptyList()
        val normRoad = currentRoadName.trim().lowercase(Locale.US).replace(" ", "").replace("-", "")
        val hasHeading = bearingDeg != null && bearingDeg.isFinite() && speedKmh >= 8.0
        val out = mutableListOf<UpcomingTollSuggestion>()
        val dedup = mutableSetOf<String>()

        for (c in candidates) {
            if (!TollGeoUtils.isValidCoord(c.lat, c.lon)) continue
            if (lastCrossedTollId != null && c.id == lastCrossedTollId) continue
            val dKm = TollGeoUtils.haversineKm(lat, lon, c.lat, c.lon)
            if (dKm !in 0.15..maxDistanceKm) continue
            val bucket = "${(c.lat * 250).roundToInt()}_${(c.lon * 250).roundToInt()}"
            if (!dedup.add(bucket)) continue

            val toBearing = TollGeoUtils.bearingDeg(lat, lon, c.lat, c.lon)
            val delta = if (hasHeading) TollGeoUtils.angleDiffDeg(bearingDeg.toDouble(), toBearing) else 0.0
            if (hasHeading && delta > 78.0) continue // Ignore toll booths behind us or on perpendicular roads

            val estSpeed = speedKmh.coerceIn(55.0, 95.0)
            val etaMin = ((dKm / estSpeed) * 60.0).roundToInt().coerceAtLeast(1)
            out.add(
                UpcomingTollSuggestion(
                    id = c.id,
                    name = c.name,
                    roadName = c.roadName,
                    lat = c.lat,
                    lon = c.lon,
                    distanceKm = dKm,
                    bearingDeg = toBearing,
                    bearingDeltaDeg = delta,
                    etaMin = etaMin,
                    source = c.source,
                ),
            )
        }

        return out.sortedBy { s ->
            val cNorm = s.roadName.trim().lowercase(Locale.US).replace(" ", "").replace("-", "")
            val roadBonus = if (normRoad.isNotEmpty() && cNorm.isNotEmpty() && (cNorm.contains(normRoad) || normRoad.contains(cNorm))) -18.0 else 0.0
            val routeBonus = if (s.source == "ROUTE") -25.0 else 0.0
            val alignPenalty = if (hasHeading) s.bearingDeltaDeg * 0.25 else 0.0
            s.distanceKm + roadBonus + routeBonus + alignPenalty
        }.take(6)
    }

    /**
     * Checks whether the vehicle crossed any known toll gate plaza with exit-radius hysteresis
     * so waiting in a slow FASTag / toll queue never emits duplicate crossings.
     */
    fun detectCrossing(
        lat: Double,
        lon: Double,
        bearingDeg: Float?,
        nowMs: Long,
        currentRoadName: String,
        candidates: List<TollGateCandidate>,
        lockedTollIds: MutableSet<String>,
        lastCrossingAtMs: Long,
    ): DetectedTollCrossing? {
        if (!TollGeoUtils.isValidCoord(lat, lon)) return null
        // Re-arm any previously crossed toll once we move > 280 m away
        val toRearm = candidates.filter { it.id in lockedTollIds && TollGeoUtils.haversineKm(lat, lon, it.lat, it.lon) > CROSSING_EXIT_REARM_KM }
        toRearm.forEach { lockedTollIds.remove(it.id) }

        if (lastCrossingAtMs > 0L && (nowMs - lastCrossingAtMs) < MIN_CROSSING_COOLDOWN_MS) return null
        val hit = candidates
            .filter { it.id !in lockedTollIds && TollGeoUtils.isValidCoord(it.lat, it.lon) }
            .minByOrNull { TollGeoUtils.haversineKm(lat, lon, it.lat, it.lon) } ?: return null
        val distKm = TollGeoUtils.haversineKm(lat, lon, hit.lat, hit.lon)
        if (distKm > CROSSING_ENTER_RADIUS_KM) return null

        lockedTollIds.add(hit.id)
        return DetectedTollCrossing(
            id = "tx-${nowMs}",
            tollName = hit.name,
            roadName = hit.roadName.ifBlank { currentRoadName },
            lat = hit.lat,
            lon = hit.lon,
            crossedAtMs = nowMs,
            bearingDeg = bearingDeg,
            isManual = false,
            source = "${hit.source}_AUTO",
        )
    }

    fun computeForwardBoundingBox(
        lat: Double,
        lon: Double,
        bearingDeg: Float?,
        aheadKm: Double = 60.0,
    ): DoubleArray {
        val midRadiusKm = if (bearingDeg != null && bearingDeg.isFinite()) aheadKm * 0.45 else 28.0
        val shiftKm = if (bearingDeg != null && bearingDeg.isFinite()) aheadKm * 0.45 else 0.0
        val rad = Math.toRadians(bearingDeg?.toDouble() ?: 0.0)
        val cLat = lat + (shiftKm * cos(rad)) / 111.32
        val cLon = lon + (shiftKm * sin(rad)) / (111.32 * cos(Math.toRadians(lat)).coerceAtLeast(0.2))
        val dLat = midRadiusKm / 111.32
        val dLon = midRadiusKm / (111.32 * cos(Math.toRadians(cLat)).coerceAtLeast(0.2))
        return doubleArrayOf(cLat - dLat, cLon - dLon, cLat + dLat, cLon + dLon)
    }

    fun computeActiveLegTiming(
        lastCrossing: DetectedTollCrossing?,
        upcomingToll: UpcomingTollSuggestion?,
        drivenLegDistKm: Double,
        speedLimitKmh: Double,
        safetyBufferSec: Int,
        nowMs: Long,
    ): ActiveLegTiming {
        if (lastCrossing == null) {
            return ActiveLegTiming(0L, 0.0, null, 0L, "")
        }
        val elapsedSec = ((nowMs - lastCrossing.crossedAtMs).coerceAtLeast(0L)) / 1000L
        val avgKmh = if (elapsedSec >= 5L && drivenLegDistKm >= 0.05) {
            (drivenLegDistKm / (elapsedSec / 3600.0)).coerceIn(0.0, 350.0)
        } else 0.0
        val safeLim = speedLimitKmh.coerceIn(30.0, 140.0)
        val totalLegKm = upcomingToll?.let { drivenLegDistKm + (it.distanceKm * 1.08) }
        val minLegalSec = totalLegKm?.let {
            ((it / safeLim) * 3600.0).roundToInt().toLong() + safetyBufferSec.coerceIn(0, 600)
        }
        val waitSec = minLegalSec?.let { (it - elapsedSec).coerceAtLeast(0L) } ?: 0L
        val verdict = when {
            minLegalSec == null -> "RECORDING"
            waitSec <= 0L -> "CLEAR"
            upcomingToll.distanceKm <= 3.0 && waitSec > 20L -> "REST BEFORE TOLL"
            avgKmh > safeLim + 2.0 -> "EASE OFF"
            else -> "ON PACE"
        }
        return ActiveLegTiming(elapsedSec, avgKmh, minLegalSec, waitSec, verdict)
    }

    fun smoothnessFromPenalty(penaltyPoints: Int): Int = (100 - penaltyPoints).coerceIn(0, 100)
}
