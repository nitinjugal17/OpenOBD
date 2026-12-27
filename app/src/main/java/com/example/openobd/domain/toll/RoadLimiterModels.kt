package com.example.openobd.domain.toll

import com.example.openobd.domain.deargormint.DearGormintUiState
import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Serializable
data class RouteLatLon(
    val lat: Double,
    val lon: Double,
)

@Serializable
data class PaceDestination(
    val name: String,
    val subtitle: String = "",
    val lat: Double,
    val lon: Double,
    val countryCode: String? = null,
    val category: String? = null,
)

enum class SpeedLimitSource(val badge: String) {
    POSTED_OSM("OSM POSTED"),
    OSM_ZONE("OSM ZONE"),
    NATIONAL_STD("NAT'L RULE"),
    OSRM_GRAPH("OSRM EST"),
    REGIONAL_ESTIMATE("EST"),
    MANUAL_OVERRIDE("MANUAL"),
}

data class SpeedLimitResolution(
    val speedKmh: Double,
    val source: SpeedLimitSource,
    val authorityBadge: String,
    val explanation: String,
)

enum class RoadLimiterType(val shortLabel: String, val mapSymbol: String, val defaultDelaySec: Int) {
    SPEED_BUMP("Speed Bump", "B", 10),
    TRAFFIC_SIGNAL("Signal", "S", 22),
    TOLL_BOOTH("Toll Plaza", "T", 35),
    ROUNDABOUT("Roundabout", "R", 10),
    CROSSING("Crossing", "P", 4),
    SPEED_CAMERA("Speed Cam", "C", 0),
    SCHOOL_ZONE("School Zone", "X", 8),
    UNPAVED_SURFACE("Unpaved", "U", 0),
    DIMENSIONAL_LIMIT("Height/Wt", "!", 0),
}

enum class PaceDetailTab(val label: String) {
    SUMMARY("Summary"),
    TOLLS("Tolls"),
    TURNS("Turns"),
    LIMITERS("Limiters"),
    SOURCES("Sources"),
}

@Serializable
data class RoadLimiterItem(
    val id: String,
    val type: RoadLimiterType,
    val label: String,
    val lat: Double,
    val lon: Double,
    val distanceFromStartKm: Double = 0.0,
    val limitValue: String? = null,
    val estimatedDelaySec: Int = type.defaultDelaySec,
    val operator: String? = null,
    val feeTag: String? = null,
    val fastagTag: String? = null,
    val lanes: Int? = null,
    val source: String = "OSM",
)

@Serializable
data class RouteTollGateDetail(
    val id: String,
    val index: Int,
    val name: String,
    val roadName: String = "",
    val lat: Double,
    val lon: Double,
    val distanceFromStartKm: Double = 0.0,
    val operator: String? = null,
    val feeTag: String? = null,
    val fastagTag: String? = null,
    val lanes: Int? = null,
    val estimatedDelaySec: Int = 35,
    val source: String = "OSM",
    val authorityName: String = "",
    val authorityLevel: String = "",
    val authorityPhone: String = "",
    val authorityEmail: String = "",
    val authorityPortal: String = "",
    val legalBasis: String = "",
)

@Serializable
data class RouteManeuverStep(
    val index: Int,
    val instruction: String,
    val roadName: String,
    val type: String,
    val modifier: String? = null,
    val exitNumber: Int? = null,
    val distanceM: Double,
    val durationSec: Double,
    val lat: Double,
    val lon: Double,
    val distanceFromStartKm: Double = 0.0,
)

@Serializable
data class MapColoredSegment(
    val startLat: Double,
    val startLon: Double,
    val endLat: Double,
    val endLon: Double,
    val speedLimitKmh: Double,
    val limitSource: SpeedLimitSource,
    val isUnpaved: Boolean = false,
)

@Serializable
data class RoadSegmentAnalysis(
    val roadName: String,
    val highwayClass: String,
    val distanceKm: Double,
    val speedLimitKmh: Double,
    val limitSource: SpeedLimitSource,
    val authorityBadge: String = limitSource.badge,
    val basisExplanation: String = "",
    val lanes: Int? = null,
    val surface: String? = null,
    val expectedSpeedKmh: Double,
    val estimatedSec: Double,
)

@Serializable
data class TimingRecommendations(
    val osrmBaselineSec: Long,
    val legalMinimumSec: Long,
    val realisticSafePaceSec: Long,
    val suggestedCruiseKmh: Double,
    val recommendedRestStops: Int,
    val restBreakMinutes: Int,
    val totalWithBreaksSec: Long,
    val totalLimiterDelaySec: Long,
    val etaWallClockEpochMs: Long,
    val suggestedDepartureNote: String,
    val limiterSummaryLine: String,
)

@Serializable
data class RoadRouteAnalysis(
    val originName: String,
    val originLat: Double,
    val originLon: Double,
    val originIsLiveGps: Boolean,
    val originCountryCode: String? = null,
    val destination: PaceDestination,
    val roadDistanceKm: Double,
    val straightLineKm: Double,
    val effectiveAvgSpeedLimitKmh: Double,
    val postedCoveragePct: Int,
    val osmZoneCoveragePct: Int = 0,
    val nationalRuleCoveragePct: Int = 0,
    val osrmGraphCoveragePct: Int = 0,
    val routeLabel: String = "Fastest",
    val viaSummary: String = "",
    val routePoints: List<RouteLatLon> = emptyList(),
    val coloredSegments: List<MapColoredSegment> = emptyList(),
    val maneuvers: List<RouteManeuverStep> = emptyList(),
    val segments: List<RoadSegmentAnalysis> = emptyList(),
    val limiters: List<RoadLimiterItem> = emptyList(),
    val tollGates: List<RouteTollGateDetail> = emptyList(),
    val hasTollRoad: Boolean = false,
    val expresswayCoveragePct: Int = 0,
    val tollSavingsMinutes: Int = 0,
    val timings: TimingRecommendations,
    val alternativeRouteSummary: String? = null,
    val analyzedAtMs: Long,
    val dataSources: List<String> = emptyList(),
    val isOfflineFallback: Boolean = false,
    val noticeText: String? = null,
)

data class LiveNavigationProgress(
    val alongRouteKm: Double,
    val remainingRouteKm: Double,
    val lateralOffRouteKm: Double,
    val isOffRoute: Boolean,
    val progressFraction: Float,
    val nextTurn: RouteManeuverStep?,
    val distanceToNextTurnKm: Double?,
    val nextLimiter: RoadLimiterItem?,
    val distanceToNextLimiterKm: Double?,
    val livePaceEtaSec: Long?,
    val currentSegmentLimitKmh: Double?,
    val currentSegmentBasis: String,
    val passedTollCount: Int = 0,
    val lastPassedTollGate: RouteTollGateDetail? = null,
    val nextTollGate: RouteTollGateDetail? = null,
    val distanceToNextTollKm: Double? = null,
    val nextTollEtaMin: Int? = null,
)

data class LiveRoadAheadState(
    val currentRoadName: String = "",
    val areaLabel: String = "",
    val regionLabel: String = "",
    val highwayClass: String = "",
    val speedLimitKmh: Double? = null,
    val limitSource: SpeedLimitSource = SpeedLimitSource.NATIONAL_STD,
    val authorityBadge: String = "",
    val limitExplanation: String = "",
    val rawMaxSpeedTag: String? = null,
    val surface: String? = null,
    val lanes: Int? = null,
    val nearbyLimiters: List<RoadLimiterItem> = emptyList(),
    val updatedAtMs: Long = 0L,
    val isOverCurrentLimit: Boolean = false,
    val overspeedKmh: Double = 0.0,
    val sourceLabel: String = "",
    val isLoading: Boolean = false,
)

data class ResolvedOriginInfo(
    val displayName: String,
    val roadName: String? = null,
    val areaLabel: String = "",
    val regionLabel: String = "",
    val countryCode: String? = null,
    val highwayType: String? = null,
    val lat: Double,
    val lon: Double,
    val sourceLabel: String,
)

data class RawRouteStep(
    val roadName: String,
    val distanceM: Double,
    val durationSec: Double,
    val startLat: Double,
    val startLon: Double,
    val highwayHint: String? = null,
)

data class RawOsmWay(
    val id: Long,
    val name: String? = null,
    val ref: String? = null,
    val highway: String? = null,
    val maxSpeedRaw: String? = null,
    val lanes: Int? = null,
    val surface: String? = null,
    val maxHeight: String? = null,
    val maxWeight: String? = null,
    val maxWidth: String? = null,
    val centerLat: Double? = null,
    val centerLon: Double? = null,
)

data class PaceRouteAdvisorState(
    val originInfo: ResolvedOriginInfo? = null,
    val isResolvingOrigin: Boolean = false,
    val destinationQuery: String = "",
    val suggestions: List<PaceDestination> = emptyList(),
    val isSearchingDestinations: Boolean = false,
    val selectedDestination: PaceDestination? = null,
    val isAnalyzingRoute: Boolean = false,
    val analyzeProgressLabel: String = "",
    val routeAnalysis: RoadRouteAnalysis? = null,
    val routeOptions: List<RoadRouteAnalysis> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val preferTollRoads: Boolean = false,
    val tollPreferenceNotice: String? = null,
    val selectedTollGate: RouteTollGateDetail? = null,
    val tollSectionBumpStats: Map<String, Pair<Int, Int>> = emptyMap(),
    val routeError: String? = null,
    val liveRoadAhead: LiveRoadAheadState = LiveRoadAheadState(),
    val liveNavProgress: LiveNavigationProgress? = null,
    val selectedLimiter: RoadLimiterItem? = null,
    val detailTab: PaceDetailTab = PaceDetailTab.SUMMARY,
    val showPresetsSheet: Boolean = false,
    val useOfflineOnlyNotice: String? = null,
    val tripRecorder: TripRecorderState = TripRecorderState(),
    val dearGormint: DearGormintUiState = DearGormintUiState(),
)

/**
 * Parses OpenStreetMap maxspeed tags & regional zones and provides transparent,
 * lane-aware national statutory speed-limit rules (India MoRTH GSR 342(E), UK DfT,
 * US DOT, UAE RTA, EU statutory defaults) so the driver ALWAYS sees the exact source.
 */
object PaceRoadSpeedDefaults {

    fun resolveSpeedLimit(
        rawMaxSpeed: String?,
        highwayClass: String?,
        lanes: Int?,
        countryCode: String?,
        osrmStepAvgKmh: Double? = null,
    ): SpeedLimitResolution {
        val clean = rawMaxSpeed?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val cc = countryCode?.trim()?.uppercase(Locale.US).orEmpty()

        // 1. Explicit OSM regional zone tag (e.g. "IN:urban", "DE:motorway", "GB:nsl_single")
        if (clean != null && clean.contains(':')) {
            val parts = clean.split(':')
            val region = parts.firstOrNull()?.uppercase(Locale.US)?.takeIf { it.length == 2 } ?: cc
            val zone = parts.lastOrNull().orEmpty()
            val zoneSpeed = when {
                zone.contains("motorway") -> defaultForHighway("motorway", region, lanes)
                zone.contains("trunk") || zone.contains("rural") || zone.contains("nsl") -> defaultForHighway("trunk", region, lanes)
                zone.contains("urban") -> if (region == "GB" || region == "US") 48.0 else 50.0
                zone.contains("living") -> 20.0
                else -> null
            }
            if (zoneSpeed != null) {
                return SpeedLimitResolution(
                    speedKmh = zoneSpeed,
                    source = SpeedLimitSource.OSM_ZONE,
                    authorityBadge = "OSM $clean",
                    explanation = "OpenStreetMap zone rule tag ($clean) for ${region.ifBlank { "region" }}.",
                )
            }
        }

        // 2. Explicit posted OSM maxspeed tag (numeric, km/h, mph, walk)
        val parsed = parseOsmMaxSpeedKmh(rawMaxSpeed, countryCode)
        if (parsed != null) {
            val tagLabel = rawMaxSpeed?.trim().orEmpty()
            return SpeedLimitResolution(
                speedKmh = parsed,
                source = SpeedLimitSource.POSTED_OSM,
                authorityBadge = "OSM $tagLabel",
                explanation = "OpenStreetMap posted sign tag: maxspeed=$tagLabel.",
            )
        }

        // 3. Official National Statutory Rule (country + highway class + lanes)
        val hw = highwayClass?.trim()?.lowercase(Locale.US).orEmpty()
        if (hw.isNotBlank()) {
            val speed = defaultForHighway(hw, cc, lanes)
            val baseClass = hw.removeSuffix("_link")
            val isLink = hw.endsWith("_link")
            val laneTag = if (lanes != null && lanes > 0) " ${lanes}L" else ""
            val (authority, note) = when (cc) {
                "IN" -> "IN MoRTH$laneTag" to when {
                    baseClass == "motorway" -> "India MoRTH GSR 342(E): 120 km/h car expressway rule (state limits e.g. 100 / fog 80 override)."
                    (baseClass == "trunk" || baseClass == "primary") && (lanes ?: 0) >= 4 ->
                        "India MoRTH (2018): 4+ lane divided National/State Highway (100 km/h car limit)."
                    baseClass == "trunk" -> "India MoRTH (2018): 2-lane / undivided National Highway (80 km/h car limit)."
                    baseClass == "primary" -> "India MoRTH: State/major highway default (${speed.roundToInt()} km/h)."
                    baseClass == "residential" || baseClass == "living_street" -> "India urban/municipal residential default (${speed.roundToInt()} km/h)."
                    else -> "India MoRTH road-class default (${formatHighwayLabel(hw)})."
                }
                "GB", "UK" -> "UK DfT" to "UK Highway Code statutory ${formatHighwayLabel(hw)} limit (${(speed / 1.60934).roundToInt()} mph)."
                "US" -> "US DOT" to "US typical state statutory ${formatHighwayLabel(hw)} limit (${(speed / 1.60934).roundToInt()} mph)."
                "AE" -> "UAE RTA" to "UAE statutory ${formatHighwayLabel(hw)} speed rule."
                "DE", "FR", "IT", "ES", "NL", "AT", "CH" -> "$cc Nat'l" to "$cc statutory ${formatHighwayLabel(hw)} speed rule."
                else -> "Nat'l Rule" to "Regional statutory ${formatHighwayLabel(hw)} rule (no OSM maxspeed tag)."
            }
            val linkNote = if (isLink) " Reduced for slip road/ramp." else ""
            return SpeedLimitResolution(
                speedKmh = speed,
                source = SpeedLimitSource.NATIONAL_STD,
                authorityBadge = authority,
                explanation = "$note$linkNote",
            )
        }

        // 4. Fallback informed by OSRM graph speed profile
        if (osrmStepAvgKmh != null && osrmStepAvgKmh.isFinite() && osrmStepAvgKmh >= 10.0) {
            val snapped = ((osrmStepAvgKmh / 10.0).roundToInt() * 10).coerceIn(20, 120).toDouble()
            return SpeedLimitResolution(
                speedKmh = snapped,
                source = SpeedLimitSource.OSRM_GRAPH,
                authorityBadge = "OSRM EST",
                explanation = "Estimated from OSRM road-graph average speed profile (~${osrmStepAvgKmh.roundToInt()} km/h).",
            )
        }

        return SpeedLimitResolution(
            speedKmh = 50.0,
            source = SpeedLimitSource.NATIONAL_STD,
            authorityBadge = "Default",
            explanation = "Conservative default speed limit (road class & OSM maxspeed unavailable).",
        )
    }

    fun parseOsmMaxSpeedKmh(raw: String?, countryCode: String?): Double? {
        val clean = raw?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
        if (clean.contains(':')) {
            val parts = clean.split(':')
            val region = parts.firstOrNull()?.uppercase(Locale.US) ?: countryCode?.uppercase(Locale.US)
            val zone = parts.lastOrNull().orEmpty()
            return when {
                zone.contains("motorway") -> defaultForHighway("motorway", region, null)
                zone.contains("trunk") || zone.contains("rural") || zone.contains("nsl") -> defaultForHighway("trunk", region, null)
                zone.contains("urban") -> if (region == "GB" || region == "US") 48.0 else 50.0
                zone.contains("living") -> 20.0
                else -> null
            }
        }
        return when (clean) {
            "walk", "walking" -> 10.0
            "none", "signals", "variable" -> null
            else -> {
                val match = Regex("""^(\d+(?:\.\d+)?)\s*(mph|km/h|kmh|kph|knots)?$""").find(clean) ?: return null
                val num = match.groupValues[1].toDoubleOrNull() ?: return null
                if (!num.isFinite() || num <= 0.0) return null
                val unit = match.groupValues[2]
                val kmh = when (unit) {
                    "mph" -> num * 1.60934
                    "knots" -> num * 1.852
                    else -> num
                }
                kmh.takeIf { it in 10.0..180.0 }
            }
        }
    }

    fun defaultForHighway(highwayClass: String?, countryCode: String?, lanes: Int? = null): Double {
        val hw = highwayClass?.trim()?.lowercase(Locale.US).orEmpty()
        val cc = countryCode?.trim()?.uppercase(Locale.US).orEmpty()
        val isLink = hw.endsWith("_link")
        val baseClass = hw.removeSuffix("_link")
        val isMultiLane = (lanes ?: 0) >= 4
        val speed = when (cc) {
            "IN" -> when (baseClass) {
                "motorway" -> 100.0 // Safe conservative default (MoRTH allows up to 120 on select expressways)
                "trunk" -> if (isMultiLane) 100.0 else 80.0
                "primary" -> if (isMultiLane) 90.0 else 70.0
                "secondary" -> 60.0
                "tertiary" -> 50.0
                "unclassified" -> 40.0
                "residential" -> 30.0
                "living_street", "service" -> 20.0
                else -> 50.0
            }
            "GB", "UK" -> when (baseClass) {
                "motorway" -> 113.0 // 70 mph
                "trunk" -> if (isMultiLane) 113.0 else 97.0
                "primary" -> 97.0 // 60 mph
                "secondary" -> 80.0
                "tertiary", "residential" -> 48.0 // 30 mph
                "living_street", "service" -> 32.0
                else -> 48.0
            }
            "US" -> when (baseClass) {
                "motorway" -> 105.0 // 65 mph
                "trunk" -> 89.0 // 55 mph
                "primary" -> 80.0 // 50 mph
                "secondary" -> 72.0 // 45 mph
                "tertiary" -> 56.0 // 35 mph
                "residential" -> 40.0 // 25 mph
                "living_street", "service" -> 24.0
                else -> 56.0
            }
            "AE" -> when (baseClass) {
                "motorway" -> 120.0
                "trunk" -> 100.0
                "primary" -> 80.0
                "secondary", "tertiary" -> 60.0
                "residential" -> 40.0
                "living_street", "service" -> 25.0
                else -> 60.0
            }
            "DE", "FR", "IT", "ES", "NL", "AT", "CH" -> when (baseClass) {
                "motorway" -> 130.0
                "trunk" -> 100.0
                "primary" -> 90.0
                "secondary" -> 70.0
                "tertiary" -> 50.0
                "residential" -> 30.0
                "living_street", "service" -> 20.0
                else -> 50.0
            }
            else -> when (baseClass) {
                "motorway" -> 110.0
                "trunk" -> 90.0
                "primary" -> 80.0
                "secondary" -> 60.0
                "tertiary" -> 50.0
                "unclassified" -> 40.0
                "residential" -> 30.0
                "living_street", "service" -> 20.0
                else -> 50.0
            }
        }
        return if (isLink) (speed * 0.65).coerceAtLeast(30.0) else speed
    }

    fun formatHighwayLabel(highwayClass: String?): String = when (highwayClass?.lowercase(Locale.US)) {
        "motorway", "motorway_link" -> "Expressway"
        "trunk", "trunk_link" -> "National Hwy"
        "primary", "primary_link" -> "Major Highway"
        "secondary", "secondary_link" -> "State Road"
        "tertiary", "tertiary_link" -> "Link Road"
        "residential" -> "Residential"
        "living_street" -> "Slow Zone"
        "service" -> "Service Rd"
        "unclassified" -> "Local Road"
        else -> "Road"
    }

    fun isUnpavedSurface(surface: String?): Boolean {
        val s = surface?.trim()?.lowercase(Locale.US) ?: return false
        return s in setOf("unpaved", "gravel", "fine_gravel", "compacted", "dirt", "earth", "mud", "sand", "cobblestone", "sett", "grass")
    }

    fun formatManeuverInstruction(
        type: String,
        modifier: String?,
        roadName: String,
        exitNumber: Int?,
    ): String {
        val onRoad = if (roadName.isNotBlank()) " onto $roadName" else ""
        val modClean = modifier?.replace('_', ' ')?.trim().orEmpty()
        return when (type.lowercase(Locale.US)) {
            "depart" -> if (roadName.isNotBlank()) "Head out on $roadName" else "Start driving"
            "arrive" -> if (roadName.isNotBlank()) "Arrive at destination ($roadName)" else "Arrive at destination"
            "roundabout", "rotary" -> {
                val exitTxt = if (exitNumber != null && exitNumber > 0) "exit $exitNumber" else "the exit"
                "At roundabout, take $exitTxt$onRoad"
            }
            "exit roundabout", "exit rotary" -> "Exit roundabout$onRoad"
            "merge" -> "Merge${if (modClean.isNotEmpty()) " $modClean" else ""}$onRoad"
            "on ramp" -> "Take ramp${if (modClean.isNotEmpty()) " $modClean" else ""}$onRoad"
            "off ramp" -> "Take exit${if (modClean.isNotEmpty()) " $modClean" else ""}$onRoad"
            "fork" -> "Keep ${modClean.ifEmpty { "straight" }} at fork$onRoad"
            "end of road" -> "At end of road, turn ${modClean.ifEmpty { "ahead" }}$onRoad"
            "new name" -> if (roadName.isNotBlank()) "Continue onto $roadName" else "Continue ahead"
            "continue" -> when (modClean) {
                "uturn" -> "Make a U-turn${if (roadName.isNotBlank()) " on $roadName" else ""}"
                "" -> "Continue straight$onRoad"
                else -> "Continue $modClean$onRoad"
            }
            "turn" -> when (modClean) {
                "uturn" -> "Make a U-turn$onRoad"
                "straight" -> "Go straight$onRoad"
                "" -> "Turn$onRoad"
                else -> "Turn $modClean$onRoad"
            }
            else -> if (modClean.isNotEmpty()) "${type.replaceFirstChar { it.uppercase() }} $modClean$onRoad"
            else "${type.replaceFirstChar { it.uppercase() }}$onRoad"
        }
    }
}

/**
 * Pure Kotlin multi-route, speed-limit provenance, limiter projection, turn-by-turn navigation,
 * and timing recommendation engine.
 */
object RoadTimingAnalyzer {
    private const val MAX_LIMITER_CORRIDOR_DIST_KM = 0.16
    private const val MAX_ROUTE_POLYLINE_POINTS = 150
    private const val OFF_ROUTE_THRESHOLD_KM = 0.45
    private const val REST_INTERVAL_SEC = 7_200L
    private const val REST_BREAK_MINUTES = 15

    fun analyze(
        originName: String,
        originLat: Double,
        originLon: Double,
        originIsLiveGps: Boolean,
        originCountryCode: String?,
        destination: PaceDestination,
        osrmDistanceM: Double,
        osrmDurationSec: Double,
        rawPolyline: List<RouteLatLon>,
        steps: List<RawRouteStep>,
        maneuvers: List<RouteManeuverStep> = emptyList(),
        osmWays: List<RawOsmWay>,
        rawLimiters: List<RoadLimiterItem>,
        safetyBufferSeconds: Int,
        nowMs: Long = System.currentTimeMillis(),
        routeLabel: String = "Fastest",
        alternativeRouteSummary: String? = null,
        dataSources: List<String> = listOf("OSRM Routing"),
        noticeText: String? = null,
    ): RoadRouteAnalysis {
        val country = destination.countryCode ?: originCountryCode
        val roadDistanceKm = (osrmDistanceM / 1000.0).coerceAtLeast(0.2)
        val straightLineKm = TollGeoUtils.haversineKm(originLat, originLon, destination.lat, destination.lon)
        val safeBufferSec = safetyBufferSeconds.coerceIn(0, 600)

        val waysByName = mutableMapOf<String, MutableList<RawOsmWay>>()
        for (way in osmWays) {
            way.name?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() }?.let {
                waysByName.getOrPut(it) { mutableListOf() }.add(way)
            }
            way.ref?.split(';')?.map { it.trim().lowercase(Locale.US) }?.filter { it.isNotEmpty() }?.forEach { refKey ->
                waysByName.getOrPut(refKey) { mutableListOf() }.add(way)
            }
        }

        val stepList = if (steps.isNotEmpty()) steps else listOf(
            RawRouteStep(
                roadName = originName.ifBlank { "Route" },
                distanceM = osrmDistanceM,
                durationSec = osrmDurationSec,
                startLat = originLat,
                startLon = originLon,
                highwayHint = if (roadDistanceKm >= 15.0) "trunk" else "primary",
            ),
        )

        var postedDistKm = 0.0
        var osmZoneDistKm = 0.0
        var nationalDistKm = 0.0
        var osrmGraphDistKm = 0.0
        var weightedSpeedDist = 0.0
        var legalMinSec = 0.0
        var roadTimeSec = 0.0
        val segments = mutableListOf<RoadSegmentAnalysis>()
        val extraWayLimiters = mutableListOf<RoadLimiterItem>()

        for (step in stepList) {
            val segKm = (step.distanceM / 1000.0).coerceAtLeast(0.0)
            if (segKm <= 0.01) continue

            val matchedWay = findMatchingOsmWay(step, waysByName, osmWays)
            val osrmStepAvgKmh = if (step.durationSec > 1.0) (segKm / (step.durationSec / 3600.0)) else null
            val hwClass = matchedWay?.highway ?: inferHighwayClass(step.roadName, segKm, step.durationSec, step.highwayHint)
            val resolution = PaceRoadSpeedDefaults.resolveSpeedLimit(
                rawMaxSpeed = matchedWay?.maxSpeedRaw,
                highwayClass = hwClass,
                lanes = matchedWay?.lanes,
                countryCode = country,
                osrmStepAvgKmh = osrmStepAvgKmh,
            )

            when (resolution.source) {
                SpeedLimitSource.POSTED_OSM -> postedDistKm += segKm
                SpeedLimitSource.OSM_ZONE -> osmZoneDistKm += segKm
                SpeedLimitSource.OSRM_GRAPH -> osrmGraphDistKm += segKm
                else -> nationalDistKm += segKm
            }

            val surface = matchedWay?.surface
            val isUnpaved = PaceRoadSpeedDefaults.isUnpavedSurface(surface)
            val surfaceFactor = if (isUnpaved) 0.62 else 1.0
            val baselineAvg = osrmStepAvgKmh ?: resolution.speedKmh
            val cruiseKmh = min(resolution.speedKmh * 0.92 * surfaceFactor, max(18.0, baselineAvg * 1.05)).coerceAtLeast(15.0)

            legalMinSec += (segKm / resolution.speedKmh.coerceAtLeast(15.0)) * 3600.0
            roadTimeSec += (segKm / cruiseKmh) * 3600.0
            weightedSpeedDist += resolution.speedKmh * segKm

            if (isUnpaved) {
                extraWayLimiters.add(
                    RoadLimiterItem(
                        id = "unpaved-${segments.size}",
                        type = RoadLimiterType.UNPAVED_SURFACE,
                        label = "Unpaved surface (${surface ?: "rough"})",
                        lat = step.startLat,
                        lon = step.startLon,
                        limitValue = surface,
                        estimatedDelaySec = (segKm * 25.0).roundToInt().coerceIn(5, 180),
                    ),
                )
            }

            if (matchedWay != null && (matchedWay.maxHeight != null || matchedWay.maxWeight != null || matchedWay.maxWidth != null)) {
                val dims = listOfNotNull(
                    matchedWay.maxHeight?.let { "H $it" },
                    matchedWay.maxWeight?.let { "W $it" },
                    matchedWay.maxWidth?.let { "Wd $it" },
                ).joinToString(" · ")
                extraWayLimiters.add(
                    RoadLimiterItem(
                        id = "dim-${matchedWay.id}",
                        type = RoadLimiterType.DIMENSIONAL_LIMIT,
                        label = "Clearance / Weight limit ($dims)",
                        lat = matchedWay.centerLat ?: step.startLat,
                        lon = matchedWay.centerLon ?: step.startLon,
                        limitValue = dims,
                        estimatedDelaySec = 0,
                    ),
                )
            }

            segments.add(
                RoadSegmentAnalysis(
                    roadName = step.roadName.ifBlank { PaceRoadSpeedDefaults.formatHighwayLabel(hwClass) },
                    highwayClass = hwClass,
                    distanceKm = segKm,
                    speedLimitKmh = resolution.speedKmh,
                    limitSource = resolution.source,
                    authorityBadge = resolution.authorityBadge,
                    basisExplanation = resolution.explanation,
                    lanes = matchedWay?.lanes,
                    surface = surface,
                    expectedSpeedKmh = cruiseKmh,
                    estimatedSec = (segKm / cruiseKmh) * 3600.0,
                ),
            )
        }

        val mergedSegments = mergeAdjacentSegments(segments)
        val polyFull = if (rawPolyline.size >= 2) rawPolyline else listOf(
            RouteLatLon(originLat, originLon),
            RouteLatLon(destination.lat, destination.lon),
        )
        val polyDownsampled = downsamplePolyline(polyFull, MAX_ROUTE_POLYLINE_POINTS)
        val cumulativeKm = computeCumulativeKm(polyFull)

        // Project turn maneuvers cleanly with cumulative distance from start
        val projectedManeuvers = maneuvers.mapIndexed { idx, m ->
            val proj = if (TollGeoUtils.isValidCoord(m.lat, m.lon)) {
                projectOntoPolyline(m.lat, m.lon, polyFull, cumulativeKm).alongKm
            } else 0.0
            m.copy(index = idx, distanceFromStartKm = proj)
        }.sortedBy { it.distanceFromStartKm }

        // Build speed-limit-colored map segments for visual rendering on the interactive map
        val coloredSegments = buildColoredSegments(polyDownsampled, mergedSegments)

        // Project built-in TollCorridorCatalog plazas near the route corridor (offline name guarantee!)
        val catalogTollLimiters = TollCorridorCatalog.builtInCorridors.flatMap { c ->
            listOf(
                RoadLimiterItem("cat-a-${c.id}", RoadLimiterType.TOLL_BOOTH, c.gateA.name, c.gateA.lat, c.gateA.lon, limitValue = c.highway, source = "CATALOG"),
                RoadLimiterItem("cat-b-${c.id}", RoadLimiterType.TOLL_BOOTH, c.gateB.name, c.gateB.lat, c.gateB.lon, limitValue = c.highway, source = "CATALOG"),
            )
        }

        // Filter & project physical limiters strictly onto the active route corridor
        val seenKeys = mutableSetOf<String>()
        val seenTollNamesKm = mutableListOf<Pair<String, Double>>()
        val onRouteLimiters = mutableListOf<RoadLimiterItem>()
        // Prioritize rich live OSM toll booths (with FASTag/fee/operator/lanes) before CATALOG names and unnamed OSRM markers
        val prioritizedRaw = (rawLimiters + extraWayLimiters + catalogTollLimiters).sortedBy { item ->
            if (item.type == RoadLimiterType.TOLL_BOOTH) {
                val hasRichOsmTags = item.source == "OSM" && (
                    !item.operator.isNullOrBlank() ||
                        !item.fastagTag.isNullOrBlank() ||
                        !item.feeTag.isNullOrBlank() ||
                        item.lanes != null ||
                        (!item.label.equals("Toll Plaza", ignoreCase = true) && !item.label.equals("Toll booth", ignoreCase = true))
                    )
                when {
                    hasRichOsmTags -> 0
                    item.source == "CATALOG" -> 1
                    item.source == "OSM" -> 2
                    else -> 3
                }
            } else 4
        }
        for (item in prioritizedRaw) {
            if (!TollGeoUtils.isValidCoord(item.lat, item.lon)) continue
            val proj = projectOntoPolyline(item.lat, item.lon, polyFull, cumulativeKm)
            val maxLatDist = if (item.type == RoadLimiterType.TOLL_BOOTH) 0.45 else MAX_LIMITER_CORRIDOR_DIST_KM
            val keep = item.type == RoadLimiterType.UNPAVED_SURFACE ||
                item.type == RoadLimiterType.DIMENSIONAL_LIMIT ||
                proj.lateralDistKm <= maxLatDist
            if (!keep) continue
            if (item.type == RoadLimiterType.TOLL_BOOTH) {
                val normName = item.label.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), " ").trim()
                val isGenericName = normName.isBlank() || normName == "toll plaza" || normName == "toll booth"
                if (!isGenericName && seenTollNamesKm.any { (n, km) -> n == normName && abs(km - proj.alongKm) <= 1.5 }) {
                    continue
                }
                val bucketKm = (proj.alongKm * 2.5).roundToInt() // 400 m toll plaza dedup bucket
                val dedupKey = "${item.type.name}:$bucketKm"
                if (!seenKeys.add(dedupKey)) continue
                if (!isGenericName) seenTollNamesKm.add(normName to proj.alongKm)
            } else {
                val bucketKm = (proj.alongKm * 5.0).roundToInt() // 200 m bucket
                val dedupKey = "${item.type.name}:$bucketKm"
                if (!seenKeys.add(dedupKey)) continue
            }
            onRouteLimiters.add(item.copy(distanceFromStartKm = proj.alongKm))
        }
        onRouteLimiters.sortBy { it.distanceFromStartKm }

        // Build rich ordered RouteTollGateDetail list for live Toll Ribbon, Map T1..Tn badges, and Dear Gormint
        val tollGates = onRouteLimiters
            .filter { it.type == RoadLimiterType.TOLL_BOOTH }
            .mapIndexed { idx, lim ->
                val nearSeg = mergedSegments.firstOrNull { seg ->
                    seg.highwayClass in setOf("motorway", "trunk", "primary")
                } ?: mergedSegments.maxByOrNull { it.distanceKm }
                val tollRoadName = lim.limitValue?.takeIf { it.isNotBlank() && lim.source == "CATALOG" }
                    ?: nearSeg?.roadName.orEmpty()
                RouteTollGateDetail(
                    id = lim.id,
                    index = idx + 1,
                    name = lim.label,
                    roadName = tollRoadName,
                    lat = lim.lat,
                    lon = lim.lon,
                    distanceFromStartKm = lim.distanceFromStartKm,
                    operator = lim.operator,
                    feeTag = lim.feeTag,
                    fastagTag = lim.fastagTag,
                    lanes = lim.lanes,
                    estimatedDelaySec = lim.estimatedDelaySec,
                    source = lim.source,
                )
            }
        val expDistKm = mergedSegments
            .filter { it.highwayClass.removeSuffix("_link") in setOf("motorway", "trunk") }
            .sumOf { it.distanceKm }
        val expPct = ((expDistKm / roadDistanceKm) * 100.0).roundToInt().coerceIn(0, 100)

        val totalLimiterDelaySec = onRouteLimiters.sumOf { it.estimatedDelaySec.toLong() }
        val realisticBaseSec = max(roadTimeSec, osrmDurationSec) + totalLimiterDelaySec + safeBufferSec
        val realisticSafePaceSec = ceil(realisticBaseSec).toLong().coerceAtLeast(ceil(legalMinSec).toLong())
        val legalMinLong = ceil(legalMinSec).toLong().coerceAtLeast(30L)
        val effectiveAvgLimit = if (roadDistanceKm > 0.0) (weightedSpeedDist / roadDistanceKm).coerceIn(20.0, 140.0) else 60.0
        val suggestedCruiseKmh = if (realisticSafePaceSec > 0L) {
            (roadDistanceKm / (realisticSafePaceSec / 3600.0)).coerceIn(15.0, effectiveAvgLimit)
        } else effectiveAvgLimit

        val restStops = (realisticSafePaceSec / REST_INTERVAL_SEC).toInt().coerceAtLeast(0)
        val restBreakMinutes = restStops * REST_BREAK_MINUTES
        val totalWithBreaksSec = realisticSafePaceSec + (restBreakMinutes * 60L)
        val etaMs = nowMs + (totalWithBreaksSec * 1000L)

        val hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        val departureNote = buildDepartureNote(hour, totalWithBreaksSec, restStops, country)
        val summaryLine = buildLimiterSummary(onRouteLimiters)
        val postedPct = ((postedDistKm / roadDistanceKm) * 100.0).roundToInt().coerceIn(0, 100)
        val zonePct = ((osmZoneDistKm / roadDistanceKm) * 100.0).roundToInt().coerceIn(0, 100)
        val osrmPct = ((osrmGraphDistKm / roadDistanceKm) * 100.0).roundToInt().coerceIn(0, 100)
        val natlPct = (100 - postedPct - zonePct - osrmPct).coerceIn(0, 100)

        val via = mergedSegments
            .filter { it.roadName.isNotBlank() && !it.roadName.equals("Road", ignoreCase = true) }
            .maxByOrNull { it.distanceKm }?.roadName?.let { "via $it" }.orEmpty()

        return RoadRouteAnalysis(
            originName = originName.ifBlank { "Current Location" },
            originLat = originLat,
            originLon = originLon,
            originIsLiveGps = originIsLiveGps,
            originCountryCode = country,
            destination = destination,
            roadDistanceKm = roadDistanceKm,
            straightLineKm = straightLineKm,
            effectiveAvgSpeedLimitKmh = effectiveAvgLimit,
            postedCoveragePct = postedPct,
            osmZoneCoveragePct = zonePct,
            nationalRuleCoveragePct = natlPct,
            osrmGraphCoveragePct = osrmPct,
            routeLabel = routeLabel,
            viaSummary = via,
            routePoints = polyDownsampled,
            coloredSegments = coloredSegments,
            maneuvers = projectedManeuvers,
            segments = mergedSegments,
            limiters = onRouteLimiters,
            tollGates = tollGates,
            hasTollRoad = tollGates.isNotEmpty(),
            expresswayCoveragePct = expPct,
            timings = TimingRecommendations(
                osrmBaselineSec = ceil(osrmDurationSec).toLong().coerceAtLeast(30L),
                legalMinimumSec = legalMinLong,
                realisticSafePaceSec = realisticSafePaceSec,
                suggestedCruiseKmh = suggestedCruiseKmh,
                recommendedRestStops = restStops,
                restBreakMinutes = restBreakMinutes,
                totalWithBreaksSec = totalWithBreaksSec,
                totalLimiterDelaySec = totalLimiterDelaySec,
                etaWallClockEpochMs = etaMs,
                suggestedDepartureNote = departureNote,
                limiterSummaryLine = summaryLine,
            ),
            alternativeRouteSummary = alternativeRouteSummary,
            analyzedAtMs = nowMs,
            dataSources = dataSources,
            isOfflineFallback = false,
            noticeText = noticeText,
        )
    }

    /**
     * Always sorts options so the BEST route is at index 0:
     * - Default (`preferTollRoads = false`): Fastest route first (shortest realisticSafePaceSec).
     * - Toll-only (`preferTollRoads = true`): Fastest toll/expressway route first (`hasTollRoad || expresswayCoveragePct >= 30`),
     *   falling back cleanly to overall fastest when no toll road exists.
     */
    fun labelRouteOptions(raw: List<RoadRouteAnalysis>, preferTollRoads: Boolean = false): List<RoadRouteAnalysis> {
        if (raw.isEmpty()) return emptyList()
        if (raw.size == 1) {
            val only = raw.first()
            val lbl = when {
                preferTollRoads && (only.hasTollRoad || only.expresswayCoveragePct >= 30) -> "Toll Fastest"
                else -> "Best Route"
            }
            return listOf(only.copy(routeLabel = lbl))
        }
        val sorted = if (preferTollRoads) {
            raw.sortedWith(
                compareByDescending<RoadRouteAnalysis> { it.hasTollRoad || it.expresswayCoveragePct >= 30 }
                    .thenByDescending { it.tollGates.size }
                    .thenBy { it.timings.realisticSafePaceSec }
                    .thenBy { it.timings.osrmBaselineSec },
            )
        } else {
            raw.sortedWith(
                compareBy<RoadRouteAnalysis> { it.timings.realisticSafePaceSec }
                    .thenBy { it.timings.osrmBaselineSec },
            )
        }
        val slowestSec = sorted.maxOfOrNull { it.timings.realisticSafePaceSec } ?: 0L
        val fastestIdx = sorted.indices.minByOrNull { sorted[it].timings.realisticSafePaceSec } ?: 0
        val shortestIdx = sorted.indices.minByOrNull { sorted[it].roadDistanceKm } ?: fastestIdx
        return sorted.mapIndexed { idx, r ->
            val savedMin = ((slowestSec - r.timings.realisticSafePaceSec) / 60L).toInt().coerceAtLeast(0)
            val isTollFast = r.hasTollRoad || r.expresswayCoveragePct >= 30
            val label = when {
                preferTollRoads && isTollFast && idx == 0 -> if (idx == shortestIdx) "Toll Fast & Short" else "Toll Fastest"
                idx == fastestIdx && idx == shortestIdx -> "Fast & Short"
                idx == fastestIdx -> "Fastest"
                idx == shortestIdx -> "Shortest"
                isTollFast && preferTollRoads -> "Toll Alt ${idx + 1}"
                else -> "Alt ${idx + 1}"
            }
            r.copy(routeLabel = label, tollSavingsMinutes = savedMin)
        }
    }

    /**
     * Computes live position along the analyzed route polyline, next turn maneuver,
     * next upcoming road limiter, off-route alert (>450 m lateral deviation), and blended ETA.
     */
    fun computeLiveNavProgress(
        lat: Double,
        lon: Double,
        liveSpeedKmh: Double,
        analysis: RoadRouteAnalysis,
    ): LiveNavigationProgress {
        val poly = analysis.routePoints
        if (poly.size < 2 || !TollGeoUtils.isValidCoord(lat, lon)) {
            return LiveNavigationProgress(
                alongRouteKm = 0.0,
                remainingRouteKm = analysis.roadDistanceKm,
                lateralOffRouteKm = 0.0,
                isOffRoute = false,
                progressFraction = 0f,
                nextTurn = analysis.maneuvers.firstOrNull(),
                distanceToNextTurnKm = analysis.maneuvers.firstOrNull()?.distanceFromStartKm,
                nextLimiter = analysis.limiters.firstOrNull(),
                distanceToNextLimiterKm = analysis.limiters.firstOrNull()?.distanceFromStartKm,
                livePaceEtaSec = analysis.timings.realisticSafePaceSec,
                currentSegmentLimitKmh = analysis.segments.firstOrNull()?.speedLimitKmh,
                currentSegmentBasis = analysis.segments.firstOrNull()?.authorityBadge.orEmpty(),
            )
        }
        val cumKm = computeCumulativeKm(poly)
        val polyTotal = cumKm.lastOrNull()?.coerceAtLeast(0.1) ?: analysis.roadDistanceKm
        val proj = projectOntoPolyline(lat, lon, poly, cumKm)
        val scale = analysis.roadDistanceKm / polyTotal
        val alongKm = (proj.alongKm * scale).coerceIn(0.0, analysis.roadDistanceKm)
        val remainingKm = (analysis.roadDistanceKm - alongKm).coerceAtLeast(0.0)
        val fraction = (alongKm / analysis.roadDistanceKm.coerceAtLeast(0.1)).toFloat().coerceIn(0f, 1f)
        val isOffRoute = proj.lateralDistKm > OFF_ROUTE_THRESHOLD_KM

        val nextTurn = analysis.maneuvers.firstOrNull { it.distanceFromStartKm > alongKm + 0.04 }
        val distToTurn = nextTurn?.let { (it.distanceFromStartKm - alongKm).coerceAtLeast(0.0) }

        val nextLimiter = analysis.limiters.firstOrNull { it.distanceFromStartKm > alongKm + 0.03 }
        val distToLimiter = nextLimiter?.let { (it.distanceFromStartKm - alongKm).coerceAtLeast(0.0) }

        // Blend remaining route safe-pace ETA with clamped legal-safe actual speed; hide when off-route
        val routeCruise = analysis.timings.suggestedCruiseKmh.coerceAtLeast(20.0)
        val routeRemSec = (remainingKm / routeCruise) * 3600.0
        val legalCapKmh = analysis.effectiveAvgSpeedLimitKmh.coerceAtLeast(routeCruise)
        val liveEtaSec: Long? = when {
            isOffRoute -> null
            remainingKm <= 0.1 -> 0L
            liveSpeedKmh >= 15.0 -> {
                val safeLiveKmh = liveSpeedKmh.coerceIn(15.0, legalCapKmh)
                val instantRemSec = (remainingKm / safeLiveKmh) * 3600.0
                (routeRemSec * 0.65 + instantRemSec * 0.35).roundToLong()
            }
            else -> routeRemSec.roundToLong()
        }

        // Find current segment for live speed limit basis
        var accKm = 0.0
        var activeSeg = analysis.segments.lastOrNull()
        for (seg in analysis.segments) {
            accKm += seg.distanceKm
            if (alongKm <= accKm + 0.05) {
                activeSeg = seg
                break
            }
        }

        val nextToll = analysis.tollGates.firstOrNull { it.distanceFromStartKm > alongKm + 0.08 }
        val lastPassedToll = analysis.tollGates.lastOrNull { it.distanceFromStartKm <= alongKm + 0.08 }
        val passedTollCount = analysis.tollGates.count { it.distanceFromStartKm <= alongKm + 0.08 }
        val distToNextToll = nextToll?.let { (it.distanceFromStartKm - alongKm).coerceAtLeast(0.0) }
        val tollEtaSpeed = liveSpeedKmh.coerceIn(45.0, legalCapKmh)
        val nextTollEtaMin = distToNextToll?.let { ((it / tollEtaSpeed) * 60.0).roundToInt().coerceAtLeast(1) }

        return LiveNavigationProgress(
            alongRouteKm = alongKm,
            remainingRouteKm = remainingKm,
            lateralOffRouteKm = proj.lateralDistKm,
            isOffRoute = isOffRoute,
            progressFraction = fraction,
            nextTurn = nextTurn,
            distanceToNextTurnKm = distToTurn,
            nextLimiter = nextLimiter,
            distanceToNextLimiterKm = distToLimiter,
            livePaceEtaSec = liveEtaSec,
            currentSegmentLimitKmh = activeSeg?.speedLimitKmh,
            currentSegmentBasis = activeSeg?.authorityBadge.orEmpty(),
            passedTollCount = passedTollCount,
            lastPassedTollGate = lastPassedToll,
            nextTollGate = nextToll,
            distanceToNextTollKm = distToNextToll,
            nextTollEtaMin = nextTollEtaMin,
        )
    }

    fun buildOfflineFallbackRoute(
        originName: String,
        originLat: Double,
        originLon: Double,
        originIsLiveGps: Boolean,
        originCountryCode: String?,
        destination: PaceDestination,
        safetyBufferSeconds: Int,
        reason: String,
        nowMs: Long = System.currentTimeMillis(),
    ): RoadRouteAnalysis {
        val straightKm = TollGeoUtils.haversineKm(originLat, originLon, destination.lat, destination.lon)
        val estRoadKm = max(0.5, straightKm * 1.22)
        val country = destination.countryCode ?: originCountryCode
        val hw = if (estRoadKm >= 25.0) "trunk" else "primary"
        val res = PaceRoadSpeedDefaults.resolveSpeedLimit(null, hw, null, country)
        val estCruise = (res.speedKmh * 0.78).coerceIn(25.0, res.speedKmh)
        val legalMinSec = ceil((estRoadKm / res.speedKmh) * 3600.0).toLong().coerceAtLeast(30L)
        val realisticSec = ceil((estRoadKm / estCruise) * 3600.0 + safetyBufferSeconds.coerceIn(0, 600)).toLong()
        val restStops = (realisticSec / REST_INTERVAL_SEC).toInt()
        val breakMin = restStops * REST_BREAK_MINUTES
        val totalSec = realisticSec + (breakMin * 60L)
        val hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        return RoadRouteAnalysis(
            originName = originName.ifBlank { "Current Location" },
            originLat = originLat,
            originLon = originLon,
            originIsLiveGps = originIsLiveGps,
            originCountryCode = country,
            destination = destination,
            roadDistanceKm = estRoadKm,
            straightLineKm = straightKm,
            effectiveAvgSpeedLimitKmh = res.speedKmh,
            postedCoveragePct = 0,
            nationalRuleCoveragePct = 100,
            routeLabel = "Offline Est",
            routePoints = listOf(RouteLatLon(originLat, originLon), RouteLatLon(destination.lat, destination.lon)),
            coloredSegments = listOf(
                MapColoredSegment(originLat, originLon, destination.lat, destination.lon, res.speedKmh, res.source),
            ),
            segments = listOf(
                RoadSegmentAnalysis(
                    roadName = "Estimated corridor",
                    highwayClass = hw,
                    distanceKm = estRoadKm,
                    speedLimitKmh = res.speedKmh,
                    limitSource = res.source,
                    authorityBadge = res.authorityBadge,
                    basisExplanation = res.explanation,
                    expectedSpeedKmh = estCruise,
                    estimatedSec = realisticSec.toDouble(),
                ),
            ),
            limiters = emptyList(),
            timings = TimingRecommendations(
                osrmBaselineSec = realisticSec,
                legalMinimumSec = legalMinSec,
                realisticSafePaceSec = realisticSec,
                suggestedCruiseKmh = estCruise,
                recommendedRestStops = restStops,
                restBreakMinutes = breakMin,
                totalWithBreaksSec = totalSec,
                totalLimiterDelaySec = 0L,
                etaWallClockEpochMs = nowMs + totalSec * 1000L,
                suggestedDepartureNote = buildDepartureNote(hour, totalSec, restStops, country),
                limiterSummaryLine = "Offline estimate — connect internet to scan speed limits & limiters",
            ),
            analyzedAtMs = nowMs,
            dataSources = listOf("Offline Estimate"),
            isOfflineFallback = true,
            noticeText = reason,
        )
    }

    fun toTollCorridor(analysis: RoadRouteAnalysis): TollCorridor {
        val postedSuffix = if (analysis.isOfflineFallback) {
            "Offline estimate"
        } else {
            "OSM ${analysis.postedCoveragePct}% · Nat'l ${analysis.nationalRuleCoveragePct}%"
        }
        val notes = buildString {
            append(analysis.timings.limiterSummaryLine)
            append(" · ")
            append(postedSuffix)
            if (analysis.timings.recommendedRestStops > 0) {
                append(" · ${analysis.timings.recommendedRestStops} rest stop(s)")
            }
        }
        val shortOrigin = analysis.originName.substringBefore(',').trim().ifBlank { "Start" }.take(22)
        val shortDest = analysis.destination.name.substringBefore(',').trim().ifBlank { "Dest" }.take(22)
        return TollCorridor(
            id = "auto-${abs((analysis.originName + analysis.destination.name + analysis.routeLabel).hashCode())}",
            name = "$shortOrigin → $shortDest",
            region = analysis.originCountryCode ?: "Live",
            highway = analysis.segments.maxByOrNull { it.distanceKm }?.roadName ?: "Analyzed Route",
            gateA = TollGatePoint(analysis.originName.take(40), analysis.originLat, analysis.originLon),
            gateB = TollGatePoint(analysis.destination.name.take(40), analysis.destination.lat, analysis.destination.lon),
            roadDistanceKm = analysis.roadDistanceKm.coerceAtLeast(0.5),
            speedLimitKmh = analysis.effectiveAvgSpeedLimitKmh.coerceIn(20.0, 160.0),
            notes = notes,
            isCustom = false,
        )
    }

    fun samplePolylinePoints(points: List<RouteLatLon>, maxSamples: Int = 12): List<RouteLatLon> {
        if (points.size <= maxSamples) return points
        val step = (points.size - 1).toDouble() / (maxSamples - 1).coerceAtLeast(1)
        return (0 until maxSamples).map { i ->
            points[(i * step).roundToInt().coerceIn(0, points.lastIndex)]
        }
    }

    fun downsamplePolyline(points: List<RouteLatLon>, maxPoints: Int = MAX_ROUTE_POLYLINE_POINTS): List<RouteLatLon> {
        if (points.size <= maxPoints) return points
        val step = (points.size - 1).toDouble() / (maxPoints - 1).coerceAtLeast(1)
        return (0 until maxPoints).map { i ->
            points[(i * step).roundToInt().coerceIn(0, points.lastIndex)]
        }
    }

    fun evaluateLiveOverspeed(currentLimitKmh: Double?, liveSpeedKmh: Double): Pair<Boolean, Double> {
        if (currentLimitKmh == null || currentLimitKmh <= 0.0 || liveSpeedKmh <= 0.0) return false to 0.0
        val over = liveSpeedKmh - currentLimitKmh
        return (over > 3.0) to over.coerceAtLeast(0.0)
    }

    fun buildDepartureNote(hourOfDay: Int, totalSec: Long, restStops: Int, countryCode: String?): String {
        val trafficTip = when (hourOfDay) {
            in 8..10 -> "Morning rush window — allow extra city exit buffer (typical pattern)."
            in 17..20 -> "Evening peak hour — expect slower urban merges (typical pattern)."
            in 22..23, in 0..4 -> "Late-night drive — watch visibility, fatigue & fog speed reductions."
            in 5..7 -> "Early-morning window — typically clearer highways & cooler engine temps."
            else -> "Mid-day window — typically steady highway flow; check live traffic in Maps."
        }
        val fogHint = if (countryCode.equals("IN", ignoreCase = true) && (hourOfDay >= 22 || hourOfDay <= 7)) {
            " Indian expressways often drop limits to 80 km/h in winter fog."
        } else ""
        val breakTip = if (restStops > 0) {
            " Plan $restStops × 15 min rest break${if (restStops > 1) "s" else ""}."
        } else ""
        val longHint = if (totalSec > 3600L * 6) " Split into safer legs if fatigued." else ""
        return "$trafficTip$fogHint$breakTip$longHint"
    }

    fun buildLimiterSummary(limiters: List<RoadLimiterItem>): String {
        if (limiters.isEmpty()) return "No major speed bumps, signals, or tolls flagged on route"
        val counts = limiters.groupingBy { it.type }.eachCount()
        return RoadLimiterType.entries.mapNotNull { type ->
            val c = counts[type] ?: 0
            if (c == 0) null else "$c ${type.shortLabel}${if (c > 1) "s" else ""}"
        }.joinToString(" · ")
    }

    private fun buildColoredSegments(
        poly: List<RouteLatLon>,
        segments: List<RoadSegmentAnalysis>,
    ): List<MapColoredSegment> {
        if (poly.size < 2 || segments.isEmpty()) return emptyList()
        val cumKm = computeCumulativeKm(poly)
        val polyTotal = cumKm.lastOrNull()?.coerceAtLeast(0.01) ?: 1.0
        val segTotal = segments.sumOf { it.distanceKm }.coerceAtLeast(0.01)
        val segScale = polyTotal / segTotal
        val segEnds = DoubleArray(segments.size)
        var acc = 0.0
        for (i in segments.indices) {
            acc += segments[i].distanceKm * segScale
            segEnds[i] = acc
        }
        val out = mutableListOf<MapColoredSegment>()
        for (i in 0 until poly.lastIndex) {
            val midKm = (cumKm[i] + cumKm[i + 1]) * 0.5
            var segIdx = segments.lastIndex
            for (j in segEnds.indices) {
                if (midKm <= segEnds[j]) {
                    segIdx = j
                    break
                }
            }
            val s = segments[segIdx]
            out.add(
                MapColoredSegment(
                    startLat = poly[i].lat,
                    startLon = poly[i].lon,
                    endLat = poly[i + 1].lat,
                    endLon = poly[i + 1].lon,
                    speedLimitKmh = s.speedLimitKmh,
                    limitSource = s.limitSource,
                    isUnpaved = PaceRoadSpeedDefaults.isUnpavedSurface(s.surface),
                ),
            )
        }
        return out
    }

    private fun findMatchingOsmWay(
        step: RawRouteStep,
        waysByName: Map<String, MutableList<RawOsmWay>>,
        allWays: List<RawOsmWay>,
    ): RawOsmWay? {
        val cleanName = step.roadName.trim().lowercase(Locale.US)
        if (cleanName.isNotEmpty()) {
            waysByName[cleanName]?.firstOrNull { it.maxSpeedRaw != null }?.let { return it }
            waysByName[cleanName]?.firstOrNull()?.let { return it }
            val compact = cleanName.replace(" ", "").replace("-", "").replace("·", "")
            for ((k, list) in waysByName) {
                val kComp = k.replace(" ", "").replace("-", "")
                if (kComp.isNotEmpty() && (compact.contains(kComp) || kComp.contains(compact))) {
                    return list.firstOrNull { it.maxSpeedRaw != null } ?: list.firstOrNull()
                }
            }
        }
        var best: RawOsmWay? = null
        var bestDist = 0.14
        for (way in allWays) {
            val wLat = way.centerLat ?: continue
            val wLon = way.centerLon ?: continue
            val d = TollGeoUtils.haversineKm(step.startLat, step.startLon, wLat, wLon)
            if (d < bestDist) {
                bestDist = d
                best = way
            }
        }
        return best
    }

    private fun inferHighwayClass(roadName: String, segKm: Double, durationSec: Double, hint: String?): String {
        if (!hint.isNullOrBlank()) return hint
        val upper = roadName.uppercase(Locale.US)
        val avgKmh = if (durationSec > 1.0) segKm / (durationSec / 3600.0) else 0.0
        return when {
            upper.contains("EXPRESSWAY") || upper.contains("MOTORWAY") || upper.contains("AUTOBAHN") ||
                upper.contains("FREEWAY") || upper.startsWith("NE-") -> "motorway"
            Regex("""\bNH\s*-?\d+""").containsMatchIn(upper) || upper.contains("NATIONAL HIGHWAY") ||
                avgKmh >= 72.0 -> "trunk"
            Regex("""\bSH\s*-?\d+""").containsMatchIn(upper) || upper.contains("OUTER RING") ||
                upper.contains("FLYOVER") || avgKmh >= 52.0 -> "primary"
            segKm >= 4.0 || avgKmh >= 40.0 -> "secondary"
            avgKmh >= 26.0 -> "tertiary"
            else -> "residential"
        }
    }

    private fun mergeAdjacentSegments(raw: List<RoadSegmentAnalysis>): List<RoadSegmentAnalysis> {
        if (raw.size <= 1) return raw
        val merged = mutableListOf<RoadSegmentAnalysis>()
        for (seg in raw) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.roadName.equals(seg.roadName, ignoreCase = true) &&
                prev.speedLimitKmh == seg.speedLimitKmh && prev.limitSource == seg.limitSource
            ) {
                val totalDist = prev.distanceKm + seg.distanceKm
                val totalSec = prev.estimatedSec + seg.estimatedSec
                merged[merged.lastIndex] = prev.copy(
                    distanceKm = totalDist,
                    estimatedSec = totalSec,
                    expectedSpeedKmh = if (totalSec > 0.0) totalDist / (totalSec / 3600.0) else prev.expectedSpeedKmh,
                    lanes = prev.lanes ?: seg.lanes,
                    surface = prev.surface ?: seg.surface,
                )
            } else {
                merged.add(seg)
            }
        }
        return merged
    }

    private data class Projection(val alongKm: Double, val lateralDistKm: Double)

    private fun computeCumulativeKm(poly: List<RouteLatLon>): DoubleArray {
        val out = DoubleArray(poly.size)
        for (i in 1 until poly.size) {
            out[i] = out[i - 1] + TollGeoUtils.haversineKm(poly[i - 1].lat, poly[i - 1].lon, poly[i].lat, poly[i].lon)
        }
        return out
    }

    private fun projectOntoPolyline(
        lat: Double,
        lon: Double,
        poly: List<RouteLatLon>,
        cumKm: DoubleArray,
    ): Projection {
        var bestLatDist = Double.MAX_VALUE
        var bestAlong = 0.0
        for (i in 0 until poly.lastIndex) {
            val a = poly[i]
            val b = poly[i + 1]
            val avgLatRad = Math.toRadians((a.lat + b.lat) * 0.5)
            val cosLat = cos(avgLatRad).coerceAtLeast(0.1)
            val bx = (b.lon - a.lon) * cosLat
            val by = b.lat - a.lat
            val px = (lon - a.lon) * cosLat
            val py = lat - a.lat
            val lenSq = bx * bx + by * by
            val t = if (lenSq > 1e-12) ((px * bx + py * by) / lenSq).coerceIn(0.0, 1.0) else 0.0
            val projLon = a.lon + t * (b.lon - a.lon)
            val projLat = a.lat + t * (b.lat - a.lat)
            val d = TollGeoUtils.haversineKm(lat, lon, projLat, projLon)
            if (d < bestLatDist) {
                bestLatDist = d
                bestAlong = cumKm[i] + t * (cumKm[i + 1] - cumKm[i])
            }
        }
        return Projection(alongKm = bestAlong, lateralDistKm = bestLatDist)
    }
}
