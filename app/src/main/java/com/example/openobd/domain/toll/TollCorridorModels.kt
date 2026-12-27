package com.example.openobd.domain.toll

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
data class TollGatePoint(
    val name: String,
    val lat: Double,
    val lon: Double,
    val kmMarker: Double? = null,
)

@Serializable
data class TollCorridor(
    val id: String,
    val name: String,
    val region: String,
    val highway: String,
    val gateA: TollGatePoint,
    val gateB: TollGatePoint,
    val roadDistanceKm: Double,
    val speedLimitKmh: Double,
    val notes: String = "",
    val isCustom: Boolean = false,
) {
    fun reverse(): TollCorridor = copy(
        id = if (id.endsWith("-rev")) id.removeSuffix("-rev") else "$id-rev",
        name = if (name.endsWith(" (Return)")) name.removeSuffix(" (Return)") else "$name (Return)",
        gateA = gateB,
        gateB = gateA,
    )

    fun straightLineKm(): Double =
        TollGeoUtils.haversineKm(gateA.lat, gateA.lon, gateB.lat, gateB.lon)

    fun detourRatio(): Double {
        val straight = straightLineKm()
        return if (straight > 0.05) roadDistanceKm / straight else 1.0
    }

    /** Returns a human-readable validation error if geometry or limits are invalid, or null if OK. */
    fun validate(): String? {
        if (!TollGeoUtils.isValidCoord(gateA.lat, gateA.lon)) return "Gate A coordinates are invalid."
        if (!TollGeoUtils.isValidCoord(gateB.lat, gateB.lon)) return "Gate B coordinates are invalid."
        val straight = straightLineKm()
        if (straight < 0.2) return "Gate A and Gate B must be at least 200 m apart."
        if (!roadDistanceKm.isFinite() || roadDistanceKm < 0.5) return "Road distance must be at least 0.5 km."
        if (roadDistanceKm < straight * 0.96) {
            return "Road distance (${String.format(Locale.US, "%.1f", roadDistanceKm)} km) is shorter than straight-line distance (${String.format(Locale.US, "%.1f", straight)} km)."
        }
        if (!speedLimitKmh.isFinite() || speedLimitKmh !in 20.0..160.0) {
            return "Speed limit must be between 20 and 160 km/h."
        }
        return null
    }
}

@Serializable
data class TollTrailPoint(
    val lat: Double,
    val lon: Double,
    val speedKmh: Double,
    val timestampMs: Long,
    val limitKmh: Double? = null,
)

@Serializable
data class TollTripSummary(
    val corridorName: String,
    val gateAName: String,
    val gateBName: String,
    val distanceKm: Double,
    val elapsedSec: Double,
    val minSafeTravelSec: Double,
    val avgSpeedKmh: Double,
    val speedLimitKmh: Double,
    val maxSpeedKmh: Double,
    val pausedSec: Double,
    val completedWithinLimit: Boolean,
    val completedAtMs: Long,
)

@Serializable
data class TollSessionState(
    val activeCorridor: TollCorridor = TollCorridorCatalog.defaultCorridor(),
    val isActive: Boolean = false,
    val gateACrossedAtMs: Long = 0L,
    val lastLat: Double? = null,
    val lastLon: Double? = null,
    val lastFixAtMs: Long = 0L,
    val gpsDistanceDrivenKm: Double = 0.0,
    val safetyBufferSeconds: Int = 60,
    val maxSpeedRecordedKmh: Double = 0.0,
    val overLimitDurationSec: Double = 0.0,
    val totalPausedSec: Double = 0.0,
    val sampleCount: Int = 0,
    val autoCrossGateA: Boolean = false,
    val lastAlertStage: String = "",
    val trailPoints: List<TollTrailPoint> = emptyList(),
    val lastTripSummary: TollTripSummary? = null,
    val recentDestinations: List<PaceDestination> = emptyList(),
    val lastRouteAnalysis: RoadRouteAnalysis? = null,
)

enum class TollWaitStatus(val badge: String, val headline: String) {
    IDLE("READY", "Enter destination to analyze road limits & pace"),
    ON_PACE_SAFE("SAFE PACE", "Within corridor average speed limit"),
    DRIVING_FAST_SLOW_DOWN("EASE OFF PACE", "Average speed above limit — slow down smoothly"),
    MUST_WAIT_AT_GATE("REST BEFORE EXIT", "Arriving ahead of safe corridor window"),
    LEGAL_TO_CROSS_NOW("WINDOW OPEN", "Minimum safe corridor time completed"),
    WRONG_DIRECTION("CHECK ROUTE", "Heading away from Gate B — verify direction"),
}

enum class TollCheckSeverity {
    PASS,
    INFO,
    WARN,
    FAIL,
}

data class TollSystemCheck(
    val id: String,
    val title: String,
    val detail: String,
    val severity: TollCheckSeverity,
)

data class TollTimeCheckMetrics(
    val corridor: TollCorridor,
    val isActive: Boolean,
    val status: TollWaitStatus,
    val elapsedSec: Double,
    val baseLegalTravelSec: Double,
    val minLegalTravelSec: Double,
    val currentAvgSpeedKmh: Double,
    val projectedArrivalAvgSpeedKmh: Double,
    val liveSpeedKmh: Double,
    val gpsSpeedKmh: Double? = null,
    val obdSpeedKmh: Double? = null,
    val speedSourceLabel: String = "GPS",
    val drivenDistanceKm: Double,
    val remainingDistanceKm: Double,
    val estimatedEtaSec: Double?,
    val waitBeforeCrossingSec: Long,
    val waitIfAtGateNowSec: Long,
    val earliestLegalCrossingEpochMs: Long,
    val safeTargetSpeedKmh: Double?,
    val progressFraction: Float,
    val distanceToGateAKm: Double?,
    val distanceToGateBKm: Double?,
    val headingToGateBDeg: Double? = null,
    val isWrongDirection: Boolean = false,
    val isNearGateA: Boolean,
    val isApproachingGateB: Boolean,
    val isAtGateB: Boolean = false,
    val isGpsStale: Boolean = false,
    val gpsFixAgeSec: Long? = null,
    val straightLineCorridorKm: Double = corridor.straightLineKm(),
    val detourRatio: Double = corridor.detourRatio(),
    val pausedDurationSec: Double = 0.0,
    val distanceSourceLabel: String,
    val recommendedActionText: String,
    val checks: List<TollSystemCheck> = emptyList(),
    val lastTripSummary: TollTripSummary? = null,
)

object TollGeoUtils {
    private const val EARTH_RADIUS_KM = 6_371.0088

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_KM * c
    }

    /** Returns initial compass bearing in degrees [0, 360) from point 1 to point 2. */
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    /** Shortest angular difference between two headings in [0, 180]. */
    fun angleDiffDeg(a: Double, b: Double): Double {
        val diff = abs(a - b) % 360.0
        return if (diff > 180.0) 360.0 - diff else diff
    }

    fun isValidCoord(lat: Double, lon: Double): Boolean =
        lat in -90.0..90.0 && lon in -180.0..180.0 && lat.isFinite() && lon.isFinite()

    /**
     * Parses coordinates from plain `"lat, lon"` text, `geo:lat,lon` URIs, or common Google Maps URLs
     * (`@lat,lon`, `q=lat,lon`, `ll=lat,lon`, `destination=lat,lon`, `!3d<lat>!4d<lon>`).
     */
    fun parseGoogleMapsCoordinates(input: String): Pair<Double, Double>? {
        val raw = input.trim()
        if (raw.isEmpty()) return null
        val patterns = listOf(
            Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)"""),
            Regex("""geo:\s*(-?\d{1,2}\.\d+),\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE),
            Regex("""@(-?\d{1,2}\.\d+),\s*(-?\d{1,3}\.\d+)"""),
            Regex("""(?:q|ll|destination|origin|center|query)=(-?\d{1,2}\.\d+)(?:%2C|,)\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE),
            Regex("""(-?\d{1,2}\.\d{3,})\s*[,;\s]\s*(-?\d{1,3}\.\d{3,})"""),
        )
        for (regex in patterns) {
            val m = regex.find(raw) ?: continue
            val lat = m.groupValues[1].toDoubleOrNull() ?: continue
            val lon = m.groupValues[2].toDoubleOrNull() ?: continue
            if (isValidCoord(lat, lon)) return lat to lon
        }
        return null
    }

    /**
     * Extracts both Gate A (origin) and Gate B (destination) from a Google Maps directions URL
     * (either `origin=...&destination=...` or `/dir/lat1,lon1/lat2,lon2`).
     */
    fun parseGoogleMapsDirectionsPair(input: String): Pair<Pair<Double, Double>, Pair<Double, Double>>? {
        val raw = input.trim()
        if (raw.isEmpty()) return null
        val originMatch = Regex("""origin=(-?\d{1,2}\.\d+)(?:%2C|,)\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE).find(raw)
        val destMatch = Regex("""destination=(-?\d{1,2}\.\d+)(?:%2C|,)\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE).find(raw)
        if (originMatch != null && destMatch != null) {
            val aLat = originMatch.groupValues[1].toDoubleOrNull()
            val aLon = originMatch.groupValues[2].toDoubleOrNull()
            val bLat = destMatch.groupValues[1].toDoubleOrNull()
            val bLon = destMatch.groupValues[2].toDoubleOrNull()
            if (aLat != null && aLon != null && bLat != null && bLon != null &&
                isValidCoord(aLat, aLon) && isValidCoord(bLat, bLon)
            ) {
                return (aLat to aLon) to (bLat to bLon)
            }
        }
        val pathMatch = Regex("""/dir/(-?\d{1,2}\.\d+),\s*(-?\d{1,3}\.\d+)/(-?\d{1,2}\.\d+),\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE).find(raw)
        if (pathMatch != null) {
            val aLat = pathMatch.groupValues[1].toDoubleOrNull()
            val aLon = pathMatch.groupValues[2].toDoubleOrNull()
            val bLat = pathMatch.groupValues[3].toDoubleOrNull()
            val bLon = pathMatch.groupValues[4].toDoubleOrNull()
            if (aLat != null && aLon != null && bLat != null && bLon != null &&
                isValidCoord(aLat, aLon) && isValidCoord(bLat, bLon)
            ) {
                return (aLat to aLon) to (bLat to bLon)
            }
        }
        return null
    }

    fun buildGoogleMapsRouteUrl(gateA: TollGatePoint, gateB: TollGatePoint): String =
        String.format(
            Locale.US,
            "https://www.google.com/maps/dir/?api=1&origin=%.6f,%.6f&destination=%.6f,%.6f&travelmode=driving",
            gateA.lat, gateA.lon, gateB.lat, gateB.lon,
        )

    fun buildGoogleMapsWaitStopUrl(lat: Double, lon: Double, query: String = "rest+stop+parking"): String {
        val safeQuery = query.trim().replace(" ", "+").ifBlank { "rest+stop+parking" }
        return String.format(
            Locale.US,
            "https://www.google.com/maps/search/?api=1&query=%s+near+%.6f,%.6f",
            safeQuery, lat, lon,
        )
    }

    fun buildGoogleMapsPinUrl(point: TollGatePoint): String =
        String.format(
            Locale.US,
            "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f",
            point.lat, point.lon,
        )
}

object TollCorridorCatalog {
    val builtInCorridors: List<TollCorridor> = listOf(
        TollCorridor(
            id = "in-yamuna-jewar-mathura",
            name = "Yamuna Exp: Jewar → Mathura",
            region = "India",
            highway = "Yamuna Expressway",
            gateA = TollGatePoint("Jewar Toll Plaza", 28.0978, 77.6195, 38.0),
            gateB = TollGatePoint("Mathura Toll Plaza", 27.4933, 77.7815, 108.0),
            roadDistanceKm = 70.0,
            speedLimitKmh = 100.0,
            notes = "Car limit 100 km/h (80 km/h winter fog). Average-speed corridor between plazas.",
        ),
        TollCorridor(
            id = "in-yamuna-mathura-agra",
            name = "Yamuna Exp: Mathura → Agra",
            region = "India",
            highway = "Yamuna Expressway",
            gateA = TollGatePoint("Mathura Toll Plaza", 27.4933, 77.7815, 108.0),
            gateB = TollGatePoint("Agra Toll Plaza", 27.2046, 78.0811, 155.0),
            roadDistanceKm = 47.0,
            speedLimitKmh = 100.0,
            notes = "Section average-speed limit monitored at Agra plaza.",
        ),
        TollCorridor(
            id = "in-yamuna-noida-jewar",
            name = "Yamuna Exp: Greater Noida → Jewar",
            region = "India",
            highway = "Yamuna Expressway",
            gateA = TollGatePoint("Greater Noida Zero Point", 28.4426, 77.5250, 0.0),
            gateB = TollGatePoint("Jewar Toll Plaza", 28.0978, 77.6195, 38.0),
            roadDistanceKm = 38.0,
            speedLimitKmh = 100.0,
            notes = "Monitored Noida–Jewar expressway stretch.",
        ),
        TollCorridor(
            id = "in-mumpune-khalapur-urse",
            name = "Mumbai–Pune: Khalapur → Urse",
            region = "India",
            highway = "Mumbai–Pune Expressway",
            gateA = TollGatePoint("Khalapur Toll Plaza", 18.8170, 73.2856, 33.0),
            gateB = TollGatePoint("Urse Toll Plaza", 18.7052, 73.6819, 82.0),
            roadDistanceKm = 49.0,
            speedLimitKmh = 100.0,
            notes = "Ghat curves limited to 60–80 km/h; average-speed corridor active.",
        ),
        TollCorridor(
            id = "in-agra-lucknow-1",
            name = "Agra–Lucknow: Agra → Firozabad",
            region = "India",
            highway = "Agra–Lucknow Expressway",
            gateA = TollGatePoint("Agra Fatehabad Plaza", 27.1004, 78.1518, 21.0),
            gateB = TollGatePoint("Firozabad Exit Plaza", 27.1292, 78.5230, 62.0),
            roadDistanceKm = 41.0,
            speedLimitKmh = 100.0,
            notes = "Time-stamped toll corridor.",
        ),
        TollCorridor(
            id = "in-agra-lucknow-full",
            name = "Agra–Lucknow: Firozabad → Kannauj",
            region = "India",
            highway = "Agra–Lucknow Expressway",
            gateA = TollGatePoint("Firozabad Plaza", 27.1292, 78.5230, 62.0),
            gateB = TollGatePoint("Kannauj Plaza", 27.0398, 79.8986, 195.0),
            roadDistanceKm = 136.0,
            speedLimitKmh = 100.0,
            notes = "Long highway section; use wayside amenities for safe rest breaks.",
        ),
        TollCorridor(
            id = "in-delhi-mumbai-sohna-dausa",
            name = "Delhi–Mumbai: Sohna → Dausa",
            region = "India",
            highway = "NE-4 Delhi–Mumbai Exp",
            gateA = TollGatePoint("Sohna Entry Plaza", 28.2489, 77.0642, 0.0),
            gateB = TollGatePoint("Bhandarej (Dausa) Plaza", 26.8902, 76.5011, 213.0),
            roadDistanceKm = 213.0,
            speedLimitKmh = 120.0,
            notes = "Car limit 120 km/h with automatic gantry section monitoring.",
        ),
        TollCorridor(
            id = "in-samruddhi-nagpur-wardha",
            name = "Samruddhi: Nagpur → Wardha",
            region = "India",
            highway = "Hindu Hrudaysamrat Exp",
            gateA = TollGatePoint("Nagpur Interchange", 21.0285, 78.9690, 0.0),
            gateB = TollGatePoint("Wardha Interchange", 20.7376, 78.5879, 59.0),
            roadDistanceKm = 59.0,
            speedLimitKmh = 120.0,
            notes = "Verify tire pressure before sustained 120 km/h cruising.",
        ),
        TollCorridor(
            id = "in-samruddhi-shirdi-igatpuri",
            name = "Samruddhi: Shirdi → Igatpuri",
            region = "India",
            highway = "Samruddhi Mahamarg",
            gateA = TollGatePoint("Shirdi Interchange", 19.7662, 74.4774, 520.0),
            gateB = TollGatePoint("Igatpuri Interchange", 19.7060, 73.5700, 623.0),
            roadDistanceKm = 103.0,
            speedLimitKmh = 120.0,
        ),
        TollCorridor(
            id = "in-ne1-amd-vad",
            name = "NE-1: Ahmedabad → Vadodara",
            region = "India",
            highway = "Ahmedabad–Vadodara Exp",
            gateA = TollGatePoint("Ahmedabad Toll Plaza", 22.9718, 72.6423, 0.0),
            gateB = TollGatePoint("Vadodara Toll Plaza", 22.3468, 73.1715, 93.0),
            roadDistanceKm = 93.0,
            speedLimitKmh = 100.0,
            notes = "Verify exact road km on Google Maps before departure.",
        ),
        TollCorridor(
            id = "in-epe-kundli-dasna",
            name = "EPE: Kundli → Dasna",
            region = "India",
            highway = "Eastern Peripheral Exp",
            gateA = TollGatePoint("Kundli Plaza", 28.8878, 77.1225, 0.0),
            gateB = TollGatePoint("Dasna Plaza", 28.6789, 77.5269, 49.0),
            roadDistanceKm = 49.0,
            speedLimitKmh = 120.0,
        ),
        TollCorridor(
            id = "in-hyd-orr",
            name = "Hyderabad ORR: Gachibowli → Airport",
            region = "India",
            highway = "Nehru Outer Ring Road",
            gateA = TollGatePoint("Gachibowli Exit 1", 17.4344, 78.3489, 0.0),
            gateB = TollGatePoint("Shamshabad Exit 16", 17.2468, 78.4294, 24.0),
            roadDistanceKm = 24.0,
            speedLimitKmh = 120.0,
            notes = "Lane-speed limits vary (100–120 km/h) by lane.",
        ),
        TollCorridor(
            id = "uk-m1-section",
            name = "UK M1: Average-Speed Zone",
            region = "UK",
            highway = "M1 Motorway",
            gateA = TollGatePoint("Sector Start J10", 51.8682, -0.4322),
            gateB = TollGatePoint("Sector End J13", 52.0442, -0.6186),
            roadDistanceKm = 23.5,
            speedLimitKmh = 96.5,
            notes = "60 mph (96.5 km/h) average-speed corridor.",
        ),
        TollCorridor(
            id = "eu-a1-tutor",
            name = "Italy A1: Bologna → Modena (Tutor)",
            region = "Europe",
            highway = "Autostrada A1",
            gateA = TollGatePoint("Tutor Gate A", 44.5250, 11.2780),
            gateB = TollGatePoint("Tutor Gate B", 44.6180, 10.9050),
            roadDistanceKm = 34.0,
            speedLimitKmh = 130.0,
            notes = "Tutor SICVe average-speed corridor (110 km/h in rain).",
        ),
        TollCorridor(
            id = "ae-e11-sector",
            name = "UAE E11: Dubai → Abu Dhabi Sector",
            region = "UAE",
            highway = "Sheikh Zayed Rd (E11)",
            gateA = TollGatePoint("Jebel Ali Gate", 24.9857, 55.0273),
            gateB = TollGatePoint("Ghantoot Gate", 24.8555, 54.8891),
            roadDistanceKm = 21.0,
            speedLimitKmh = 120.0,
        ),
    )

    fun defaultCorridor(): TollCorridor = builtInCorridors.first()

    fun findById(id: String, custom: List<TollCorridor> = emptyList()): TollCorridor? {
        val base = id.removeSuffix("-rev")
        val found = (custom + builtInCorridors).firstOrNull { it.id == id || it.id == base } ?: return null
        return if (id.endsWith("-rev") && !found.id.endsWith("-rev")) found.reverse() else found
    }

    fun search(query: String, custom: List<TollCorridor> = emptyList()): List<TollCorridor> {
        val all = custom + builtInCorridors
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return all
        return all.filter { c ->
            c.name.lowercase(Locale.US).contains(q) ||
                c.highway.lowercase(Locale.US).contains(q) ||
                c.region.lowercase(Locale.US).contains(q) ||
                c.gateA.name.lowercase(Locale.US).contains(q) ||
                c.gateB.name.lowercase(Locale.US).contains(q)
        }
    }
}

object TollTimeCheckEngine {
    const val DEFAULT_ROAD_DETOUR_FACTOR = 1.08
    const val GATE_A_AUTO_RADIUS_KM = 0.35
    const val GATE_B_ARRIVAL_RADIUS_KM = 0.25
    const val GPS_STALE_MS = 10_000L

    fun computeMetrics(
        session: TollSessionState,
        liveLat: Double?,
        liveLon: Double?,
        liveSpeedKmh: Double,
        nowMs: Long = System.currentTimeMillis(),
        gpsSpeedKmh: Double? = null,
        obdSpeedKmh: Double? = null,
        gpsAccuracyM: Float? = null,
        gpsFixAgeMs: Long? = null,
        gpsProviderSource: String = "NONE",
        gpsIsMock: Boolean = false,
        liveBearingDeg: Float? = null,
        hasLocationPermission: Boolean = true,
        isLocationProviderEnabled: Boolean = true,
    ): TollTimeCheckMetrics {
        val corridor = session.activeCorridor
        val safeDist = corridor.roadDistanceKm.coerceAtLeast(0.5)
        val safeLimit = corridor.speedLimitKmh.coerceAtLeast(20.0)
        val baseLegalSec = (safeDist / safeLimit) * 3600.0
        val minLegalSec = baseLegalSec + session.safetyBufferSeconds.coerceIn(0, 600)
        val straightLineKm = corridor.straightLineKm()
        val detourRatio = corridor.detourRatio()

        val validLat = liveLat?.takeIf { liveLon != null && TollGeoUtils.isValidCoord(it, liveLon) }
        val validLon = liveLon?.takeIf { validLat != null }
        val distToA = if (validLat != null && validLon != null) {
            TollGeoUtils.haversineKm(validLat, validLon, corridor.gateA.lat, corridor.gateA.lon)
        } else null
        val distToB = if (validLat != null && validLon != null) {
            TollGeoUtils.haversineKm(validLat, validLon, corridor.gateB.lat, corridor.gateB.lon)
        } else null
        val headingToB = if (validLat != null && validLon != null && distToB != null && distToB > 0.05) {
            TollGeoUtils.bearingDeg(validLat, validLon, corridor.gateB.lat, corridor.gateB.lon)
        } else null

        val isNearGateA = distToA != null && distToA <= GATE_A_AUTO_RADIUS_KM
        val isAtGateB = distToB != null && distToB <= GATE_B_ARRIVAL_RADIUS_KM
        val fixAgeSec = gpsFixAgeMs?.takeIf { it >= 0L && it < 86_400_000L }?.let { it / 1000L }
        val isGpsStale = gpsFixAgeMs == null || gpsFixAgeMs > GPS_STALE_MS
        val movingSpeed = liveSpeedKmh.coerceAtLeast(0.0)
        val speedSourceLabel = when {
            !isGpsStale && gpsSpeedKmh != null && gpsProviderSource == "GPS" -> "Hardware GPS"
            !isGpsStale && gpsSpeedKmh != null && gpsProviderSource == "NETWORK" -> "Network Loc"
            obdSpeedKmh != null && obdSpeedKmh > 0.0 -> "OBD Fallback"
            gpsSpeedKmh != null -> "Last GPS"
            else -> "Waiting"
        }

        val isWrongDirection = session.isActive &&
            movingSpeed >= 20.0 &&
            headingToB != null &&
            liveBearingDeg != null &&
            TollGeoUtils.angleDiffDeg(liveBearingDeg.toDouble(), headingToB) > 110.0

        val checks = buildSystemChecks(
            corridor = corridor,
            hasLocationPermission = hasLocationPermission,
            isLocationProviderEnabled = isLocationProviderEnabled,
            gpsProviderSource = gpsProviderSource,
            gpsAccuracyM = gpsAccuracyM,
            gpsFixAgeMs = gpsFixAgeMs,
            gpsIsMock = gpsIsMock,
            gpsSpeedKmh = gpsSpeedKmh,
            obdSpeedKmh = obdSpeedKmh,
            straightLineKm = straightLineKm,
            detourRatio = detourRatio,
            isWrongDirection = isWrongDirection,
            isActive = session.isActive,
            waitBeforeCrossingSec = 0L,
            remainingKm = safeDist,
            minLegalSec = minLegalSec,
            elapsedSec = if (session.isActive && session.gateACrossedAtMs > 0L) {
                ((nowMs - session.gateACrossedAtMs).coerceAtLeast(0L)) / 1000.0
            } else 0.0,
        )

        if (!session.isActive || session.gateACrossedAtMs <= 0L) {
            return TollTimeCheckMetrics(
                corridor = corridor,
                isActive = false,
                status = TollWaitStatus.IDLE,
                elapsedSec = 0.0,
                baseLegalTravelSec = baseLegalSec,
                minLegalTravelSec = minLegalSec,
                currentAvgSpeedKmh = 0.0,
                projectedArrivalAvgSpeedKmh = 0.0,
                liveSpeedKmh = movingSpeed,
                gpsSpeedKmh = gpsSpeedKmh,
                obdSpeedKmh = obdSpeedKmh,
                speedSourceLabel = speedSourceLabel,
                drivenDistanceKm = 0.0,
                remainingDistanceKm = safeDist,
                estimatedEtaSec = null,
                waitBeforeCrossingSec = 0L,
                waitIfAtGateNowSec = ceil(minLegalSec).toLong(),
                earliestLegalCrossingEpochMs = nowMs + (minLegalSec * 1000.0).toLong(),
                safeTargetSpeedKmh = safeLimit,
                progressFraction = 0f,
                distanceToGateAKm = distToA,
                distanceToGateBKm = distToB,
                headingToGateBDeg = headingToB,
                isWrongDirection = false,
                isNearGateA = isNearGateA,
                isApproachingGateB = false,
                isAtGateB = isAtGateB,
                isGpsStale = isGpsStale,
                gpsFixAgeSec = fixAgeSec,
                straightLineCorridorKm = straightLineKm,
                detourRatio = detourRatio,
                pausedDurationSec = session.totalPausedSec,
                distanceSourceLabel = if (corridor.isCustom) "Custom road km" else "Verified corridor km",
                recommendedActionText = if (isNearGateA) {
                    "You are near ${corridor.gateA.name}. Tap Start Trip to begin safe pace tracking (${formatDurationMmSs(ceil(minLegalSec).toLong())} minimum)."
                } else {
                    "Verify the corridor on Google Maps, then tap Start at ${corridor.gateA.name} (minimum safe time ${formatDurationMmSs(ceil(minLegalSec).toLong())})."
                },
                checks = checks,
                lastTripSummary = session.lastTripSummary,
            )
        }

        val elapsedSec = ((nowMs - session.gateACrossedAtMs).coerceAtLeast(0L)) / 1000.0
        val earliestEpochMs = session.gateACrossedAtMs + (minLegalSec * 1000.0).toLong()

        val drivenKm = session.gpsDistanceDrivenKm.coerceIn(0.0, safeDist * 1.5)
        val remainingByDriven = (safeDist - drivenKm).coerceAtLeast(0.0)
        val remainingByGateB = distToB?.let {
            val factor = detourRatio.coerceIn(1.0, 1.35)
            (it * factor).coerceAtMost(safeDist * 1.35)
        }
        val (remainingKm, distanceSource) = when {
            isAtGateB -> 0.0 to "At Gate B plaza"
            remainingByGateB != null && drivenKm < 0.2 -> remainingByGateB to "GPS to Gate B"
            remainingByGateB != null && abs(remainingByGateB - remainingByDriven) <= safeDist * 0.35 ->
                ((remainingByGateB * 0.65) + (remainingByDriven * 0.35)) to "GPS + Corridor fused"
            else -> remainingByDriven to "Corridor − GPS driven"
        }
        val effectiveDriven = (safeDist - remainingKm).coerceIn(0.0, safeDist)
        val progress = (effectiveDriven / safeDist).toFloat().coerceIn(0f, 1f)

        val currentAvgSpeed = if (elapsedSec >= 5.0 && effectiveDriven >= 0.05) {
            (effectiveDriven / (elapsedSec / 3600.0)).coerceIn(0.0, 350.0)
        } else 0.0
        val projectedIfCrossNowAvg = if (elapsedSec >= 5.0) {
            (safeDist / (elapsedSec / 3600.0)).coerceIn(0.0, 400.0)
        } else 0.0

        val etaSec = when {
            remainingKm <= 0.15 -> 0.0
            movingSpeed >= 10.0 -> (remainingKm / movingSpeed) * 3600.0
            currentAvgSpeed >= 15.0 -> (remainingKm / currentAvgSpeed) * 3600.0
            else -> null
        }

        val waitIfAtGateNowSec = ceil((minLegalSec - elapsedSec).coerceAtLeast(0.0)).toLong()
        val projectedArrivalWaitSec = if (etaSec != null) {
            ceil((minLegalSec - (elapsedSec + etaSec)).coerceAtLeast(0.0)).toLong()
        } else {
            waitIfAtGateNowSec
        }
        val timeLeftToMinSec = (minLegalSec - elapsedSec).coerceAtLeast(0.0)
        val safeTargetSpeed = if (remainingKm > 0.1 && timeLeftToMinSec > 5.0) {
            (remainingKm / (timeLeftToMinSec / 3600.0)).coerceIn(0.0, safeLimit)
        } else null

        val isApproachingGateB = remainingKm <= 5.0 || (distToB != null && distToB <= 5.0)

        val status = when {
            waitIfAtGateNowSec <= 0L -> TollWaitStatus.LEGAL_TO_CROSS_NOW
            isWrongDirection -> TollWaitStatus.WRONG_DIRECTION
            isApproachingGateB && projectedArrivalWaitSec > 0L -> TollWaitStatus.MUST_WAIT_AT_GATE
            projectedArrivalWaitSec > 15L && currentAvgSpeed > safeLimit + 1.0 -> TollWaitStatus.DRIVING_FAST_SLOW_DOWN
            currentAvgSpeed > safeLimit + 2.0 -> TollWaitStatus.DRIVING_FAST_SLOW_DOWN
            else -> TollWaitStatus.ON_PACE_SAFE
        }

        val actionText = when (status) {
            TollWaitStatus.LEGAL_TO_CROSS_NOW ->
                "Minimum safe time (${formatDurationMmSs(ceil(minLegalSec).toLong())}) completed — proceed normally through ${corridor.gateB.name}."
            TollWaitStatus.WRONG_DIRECTION ->
                "Movement heading points away from ${corridor.gateB.name}. Check your route or tap Reverse A↔B if returning."
            TollWaitStatus.MUST_WAIT_AT_GATE ->
                "Pull into a safe rest stop before ${corridor.gateB.name} for ${formatDurationMmSs(projectedArrivalWaitSec)} (${formatDurationMmSs(waitIfAtGateNowSec)} if parked near exit)."
            TollWaitStatus.DRIVING_FAST_SLOW_DOWN ->
                if (safeTargetSpeed != null) {
                    "Ease smoothly to ~${safeTargetSpeed.toInt()} km/h for the remaining ${String.format(Locale.US, "%.1f", remainingKm)} km to stay within the corridor average limit."
                } else {
                    "Ease off speed — a ${formatDurationMmSs(projectedArrivalWaitSec)} rest stop is recommended before ${corridor.gateB.name}."
                }
            TollWaitStatus.ON_PACE_SAFE ->
                if (safeTargetSpeed != null) {
                    "Safe pace! Holding up to ${safeTargetSpeed.toInt()} km/h keeps you comfortably within the ${safeLimit.toInt()} km/h corridor limit."
                } else {
                    "On track within safe corridor pace."
                }
            TollWaitStatus.IDLE -> "Ready."
        }

        val liveChecks = buildSystemChecks(
            corridor = corridor,
            hasLocationPermission = hasLocationPermission,
            isLocationProviderEnabled = isLocationProviderEnabled,
            gpsProviderSource = gpsProviderSource,
            gpsAccuracyM = gpsAccuracyM,
            gpsFixAgeMs = gpsFixAgeMs,
            gpsIsMock = gpsIsMock,
            gpsSpeedKmh = gpsSpeedKmh,
            obdSpeedKmh = obdSpeedKmh,
            straightLineKm = straightLineKm,
            detourRatio = detourRatio,
            isWrongDirection = isWrongDirection,
            isActive = true,
            waitBeforeCrossingSec = projectedArrivalWaitSec,
            remainingKm = remainingKm,
            minLegalSec = minLegalSec,
            elapsedSec = elapsedSec,
        )

        return TollTimeCheckMetrics(
            corridor = corridor,
            isActive = true,
            status = status,
            elapsedSec = elapsedSec,
            baseLegalTravelSec = baseLegalSec,
            minLegalTravelSec = minLegalSec,
            currentAvgSpeedKmh = currentAvgSpeed,
            projectedArrivalAvgSpeedKmh = projectedIfCrossNowAvg,
            liveSpeedKmh = movingSpeed,
            gpsSpeedKmh = gpsSpeedKmh,
            obdSpeedKmh = obdSpeedKmh,
            speedSourceLabel = speedSourceLabel,
            drivenDistanceKm = effectiveDriven,
            remainingDistanceKm = remainingKm,
            estimatedEtaSec = etaSec,
            waitBeforeCrossingSec = projectedArrivalWaitSec,
            waitIfAtGateNowSec = waitIfAtGateNowSec,
            earliestLegalCrossingEpochMs = earliestEpochMs,
            safeTargetSpeedKmh = safeTargetSpeed,
            progressFraction = progress,
            distanceToGateAKm = distToA,
            distanceToGateBKm = distToB,
            headingToGateBDeg = headingToB,
            isWrongDirection = isWrongDirection,
            isNearGateA = isNearGateA,
            isApproachingGateB = isApproachingGateB,
            isAtGateB = isAtGateB,
            isGpsStale = isGpsStale,
            gpsFixAgeSec = fixAgeSec,
            straightLineCorridorKm = straightLineKm,
            detourRatio = detourRatio,
            pausedDurationSec = session.totalPausedSec,
            distanceSourceLabel = distanceSource,
            recommendedActionText = actionText,
            checks = liveChecks,
            lastTripSummary = session.lastTripSummary,
        )
    }

    private fun buildSystemChecks(
        corridor: TollCorridor,
        hasLocationPermission: Boolean,
        isLocationProviderEnabled: Boolean,
        gpsProviderSource: String,
        gpsAccuracyM: Float?,
        gpsFixAgeMs: Long?,
        gpsIsMock: Boolean,
        gpsSpeedKmh: Double?,
        obdSpeedKmh: Double?,
        straightLineKm: Double,
        detourRatio: Double,
        isWrongDirection: Boolean,
        isActive: Boolean,
        waitBeforeCrossingSec: Long,
        remainingKm: Double,
        minLegalSec: Double,
        elapsedSec: Double,
    ): List<TollSystemCheck> {
        val list = mutableListOf<TollSystemCheck>()

        // 1. GPS Lock & Accuracy
        val gpsCheck = when {
            !hasLocationPermission -> TollSystemCheck(
                "gps", "GPS Permission", "Not granted — grant location for live corridor tracking.", TollCheckSeverity.FAIL,
            )
            !isLocationProviderEnabled -> TollSystemCheck(
                "gps", "GPS Hardware", "Location is turned off in Android Settings.", TollCheckSeverity.FAIL,
            )
            gpsIsMock -> TollSystemCheck(
                "gps", "GPS Integrity", "Mock location detected — readings may not match the road.", TollCheckSeverity.WARN,
            )
            gpsFixAgeMs == null -> TollSystemCheck(
                "gps", "GPS Signal", "Acquiring satellites… move outdoors for clear sky view.", TollCheckSeverity.INFO,
            )
            gpsFixAgeMs > GPS_STALE_MS -> TollSystemCheck(
                "gps", "GPS Signal", "Last fix ${gpsFixAgeMs / 1000L}s ago — tunnel/OBD fallback active.", TollCheckSeverity.WARN,
            )
            gpsProviderSource == "NETWORK" -> TollSystemCheck(
                "gps", "GPS Signal", "Network estimate ±${gpsAccuracyM?.toInt() ?: 99}m — awaiting satellites.", TollCheckSeverity.WARN,
            )
            (gpsAccuracyM ?: 99f) > 35f -> TollSystemCheck(
                "gps", "GPS Accuracy", "Weak lock (±${gpsAccuracyM?.toInt() ?: 99}m) — avoid relying on auto-start.", TollCheckSeverity.WARN,
            )
            else -> TollSystemCheck(
                "gps", "GPS Accuracy", "Strong hardware lock ±${gpsAccuracyM?.toInt() ?: 0}m.", TollCheckSeverity.PASS,
            )
        }
        list.add(gpsCheck)

        // 2. Corridor Geometry Validation
        val geomErr = corridor.validate()
        val geomCheck = when {
            geomErr != null -> TollSystemCheck("geom", "Corridor Geometry", geomErr, TollCheckSeverity.FAIL)
            detourRatio > 1.45 -> TollSystemCheck(
                "geom", "Road Distance",
                "Entered ${String.format(Locale.US, "%.1f", corridor.roadDistanceKm)} km vs ${String.format(Locale.US, "%.1f", straightLineKm)} km straight-line — double-check on Google Maps.",
                TollCheckSeverity.WARN,
            )
            else -> TollSystemCheck(
                "geom", "Corridor Geometry",
                "${String.format(Locale.US, "%.1f", corridor.roadDistanceKm)} km road (${String.format(Locale.US, "%.1f", straightLineKm)} km direct, ×${String.format(Locale.US, "%.2f", detourRatio)}).",
                TollCheckSeverity.PASS,
            )
        }
        list.add(geomCheck)

        // 3. Speed Source Cross-Check (GPS vs OBD)
        val speedCheck = when {
            gpsSpeedKmh != null && obdSpeedKmh != null && (gpsSpeedKmh > 10.0 || obdSpeedKmh > 10.0) -> {
                val delta = abs(gpsSpeedKmh - obdSpeedKmh)
                if (delta > 12.0) {
                    TollSystemCheck(
                        "speed", "Speed Cross-Check",
                        "GPS ${gpsSpeedKmh.toInt()} vs OBD ${obdSpeedKmh.toInt()} km/h (${delta.toInt()} km/h gap — check tire size or signal).",
                        TollCheckSeverity.WARN,
                    )
                } else {
                    TollSystemCheck(
                        "speed", "Speed Cross-Check",
                        "GPS ${gpsSpeedKmh.toInt()} & OBD ${obdSpeedKmh.toInt()} km/h match closely.",
                        TollCheckSeverity.PASS,
                    )
                }
            }
            obdSpeedKmh != null -> TollSystemCheck(
                "speed", "Speed Source", "OBD live (${obdSpeedKmh.toInt()} km/h) ready as tunnel fallback.", TollCheckSeverity.INFO,
            )
            else -> TollSystemCheck(
                "speed", "Speed Source", "Using GPS only (connect OBD for cross-check & tunnel backup).", TollCheckSeverity.INFO,
            )
        }
        list.add(speedCheck)

        // 4. Direction Check
        if (isActive) {
            list.add(
                if (isWrongDirection) {
                    TollSystemCheck(
                        "dir", "Direction Check",
                        "Moving away from ${corridor.gateB.name} — tap Reverse A↔B if returning.",
                        TollCheckSeverity.WARN,
                    )
                } else {
                    TollSystemCheck(
                        "dir", "Direction Check",
                        "Heading aligned toward ${corridor.gateB.name}.",
                        TollCheckSeverity.PASS,
                    )
                },
            )
        }

        // 5. Pace Margin Check
        if (isActive) {
            val remainingMinSec = (minLegalSec - elapsedSec).coerceAtLeast(0.0).toLong()
            val paceCheck = when {
                remainingMinSec <= 0L -> TollSystemCheck(
                    "pace", "Safe Time Window", "Completed — minimum travel time cleared.", TollCheckSeverity.PASS,
                )
                waitBeforeCrossingSec > 30L -> TollSystemCheck(
                    "pace", "Safe Time Window",
                    "Projected ${formatDurationMmSs(waitBeforeCrossingSec)} early over ${String.format(Locale.US, "%.1f", remainingKm)} km left.",
                    TollCheckSeverity.WARN,
                )
                else -> TollSystemCheck(
                    "pace", "Safe Time Window",
                    "${formatDurationMmSs(remainingMinSec)} left in minimum corridor window.",
                    TollCheckSeverity.PASS,
                )
            }
            list.add(paceCheck)
        }

        return list
    }

    fun formatDurationMmSs(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val mins = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}

object TollStorageCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeSession(session: TollSessionState): String =
        json.encodeToString(TollSessionState.serializer(), session)

    fun decodeSession(raw: String?): TollSessionState {
        if (raw.isNullOrBlank()) return TollSessionState()
        return runCatching { json.decodeFromString(TollSessionState.serializer(), raw) }
            .getOrDefault(TollSessionState())
    }

    fun encodeCorridors(list: List<TollCorridor>): String =
        json.encodeToString(ListSerializer(TollCorridor.serializer()), list)

    fun decodeCorridors(raw: String?): List<TollCorridor> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(ListSerializer(TollCorridor.serializer()), raw) }
            .getOrDefault(emptyList())
    }
}
