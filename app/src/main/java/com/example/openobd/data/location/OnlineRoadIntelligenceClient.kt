package com.example.openobd.data.location

import android.content.Context
import android.net.Uri
import com.example.openobd.domain.toll.LiveRoadAheadState
import com.example.openobd.domain.toll.PaceDestination
import com.example.openobd.domain.toll.PaceRoadSpeedDefaults
import com.example.openobd.domain.toll.RawOsmWay
import com.example.openobd.domain.toll.RawRouteStep
import com.example.openobd.domain.toll.ResolvedOriginInfo
import com.example.openobd.domain.toll.RoadLimiterItem
import com.example.openobd.domain.toll.RoadLimiterType
import com.example.openobd.domain.toll.RoadRouteAnalysis
import com.example.openobd.domain.toll.RoadTimingAnalyzer
import com.example.openobd.domain.toll.RouteLatLon
import com.example.openobd.domain.toll.SpeedLimitSource
import com.example.openobd.domain.toll.TollGeoUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Free, zero-API-key online road intelligence client backed by OpenStreetMap community endpoints:
 * - Nominatim (reverse geocode + fallback search)
 * - Photon / Komoot (fast location-biased destination autocomplete)
 * - OSRM (driving route distance, geometry, turn steps, alternatives)
 * - Overpass API (posted maxspeed, road class, lanes, surface, bumps, signals, tolls, cameras, schools)
 *
 * All calls use short timeouts, User-Agent identification, polite caching, and graceful fallback
 * to Android Geocoder / offline estimates when offline or when forceOfflineMode is enabled.
 */
object OnlineRoadIntelligenceClient {

    private const val USER_AGENT = "OpenOBD-AI/1.0 (Android automotive safe pace assistant)"
    private const val NOMINATIM_REVERSE_URL = "https://nominatim.openstreetmap.org/reverse"
    private const val NOMINATIM_SEARCH_URL = "https://nominatim.openstreetmap.org/search"
    private const val PHOTON_SEARCH_URL = "https://photon.komoot.io/api/"
    private const val OSRM_ROUTE_URL = "https://router.project-osrm.org/route/v1/driving/"
    private val OVERPASS_MIRRORS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
    )

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .callTimeout(11, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // Polite in-memory caches & Overpass cooldown so public community servers never rate-limit us
    @Volatile private var lastReverse: Pair<ResolvedOriginInfo, Long>? = null
    private val lastOverpassAttemptMs = java.util.concurrent.atomic.AtomicLong(0L)
    private val liveAheadCache = LinkedHashMap<String, Pair<LiveRoadAheadState, Long>>(16, 0.75f, true)
    private val searchCache = LinkedHashMap<String, Pair<List<PaceDestination>, Long>>(24, 0.75f, true)
    private val forwardTollCache = LinkedHashMap<String, Pair<List<com.example.openobd.domain.toll.AutoTollMatcher.TollGateCandidate>, Long>>(12, 0.75f, true)

    suspend fun fetchForwardTollBooths(
        lat: Double,
        lon: Double,
        bearingDeg: Float?,
        forceOffline: Boolean = false,
    ): List<com.example.openobd.domain.toll.AutoTollMatcher.TollGateCandidate> = withContext(Dispatchers.IO) {
        if (forceOffline || !TollGeoUtils.isValidCoord(lat, lon)) return@withContext emptyList()
        val cell = "${(lat * 20).roundToInt()}_${(lon * 20).roundToInt()}_${((bearingDeg ?: 0f) / 45f).roundToInt()}"
        val now = System.currentTimeMillis()
        synchronized(forwardTollCache) {
            forwardTollCache[cell]?.let { (cached, ts) ->
                if (now - ts < 180_000L) return@withContext cached
            }
        }
        val bbox = com.example.openobd.domain.toll.AutoTollMatcher.computeForwardBoundingBox(lat, lon, bearingDeg, aheadKm = 65.0)
        val query = """
            [out:json][timeout:7];
            node(${fmt4(bbox[0])},${fmt4(bbox[1])},${fmt4(bbox[2])},${fmt4(bbox[3])})[barrier=toll_booth];
            out 60;
        """.trimIndent()
        val body = postOverpass(query, isPriority = false) ?: return@withContext emptyList()
        val (_, limiters) = runCatching { parseOverpassElements(body) }.getOrDefault(emptyList<RawOsmWay>() to emptyList())
        val out = limiters
            .filter { it.type == RoadLimiterType.TOLL_BOOTH }
            .map { lim ->
                com.example.openobd.domain.toll.AutoTollMatcher.TollGateCandidate(
                    id = lim.id,
                    name = lim.label,
                    roadName = "",
                    lat = lim.lat,
                    lon = lim.lon,
                    source = "OSM",
                )
            }
        synchronized(forwardTollCache) {
            forwardTollCache[cell] = out to now
            if (forwardTollCache.size > 16) forwardTollCache.remove(forwardTollCache.entries.first().key)
        }
        out
    }

    suspend fun reverseGeocode(
        context: Context,
        lat: Double,
        lon: Double,
        forceOffline: Boolean = false,
    ): ResolvedOriginInfo = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        lastReverse?.let { (cached, ts) ->
            val movedKm = TollGeoUtils.haversineKm(cached.lat, cached.lon, lat, lon)
            if (movedKm < 0.25 && (now - ts) < 60_000L) return@withContext cached
        }

        if (!forceOffline) {
            val url = "$NOMINATIM_REVERSE_URL?format=jsonv2&lat=${fmt6(lat)}&lon=${fmt6(lon)}&zoom=16"
            val body = httpGet(url)
            if (body != null) {
                val parsed = runCatching { parseNominatimReverse(body, lat, lon) }.getOrNull()
                if (parsed != null) {
                    lastReverse = parsed to now
                    return@withContext parsed
                }
            }
        }

        // Offline / fallback: Android built-in Geocoder
        val localLabel = runCatching { GateGeocoderHelper.resolvePlaceLabel(context, lat, lon) }.getOrNull()
        val parts = localLabel?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        val fallback = ResolvedOriginInfo(
            displayName = localLabel ?: "Current GPS (${String.format(Locale.US, "%.4f, %.4f", lat, lon)})",
            roadName = parts.firstOrNull(),
            areaLabel = parts.getOrNull(1).orEmpty(),
            regionLabel = parts.drop(2).joinToString(", "),
            countryCode = null,
            lat = lat,
            lon = lon,
            sourceLabel = if (localLabel != null) "Device Geocoder" else "GPS Coordinates",
        )
        lastReverse = fallback to now
        fallback
    }

    suspend fun searchDestinations(
        query: String,
        biasLat: Double?,
        biasLon: Double?,
        forceOffline: Boolean = false,
    ): List<PaceDestination> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()

        // Always allow direct lat,lon or Google Maps link even offline!
        TollGeoUtils.parseGoogleMapsCoordinates(clean)?.let { (lat, lon) ->
            return@withContext listOf(
                PaceDestination(
                    name = "Pinned Location",
                    subtitle = String.format(Locale.US, "%.5f, %.5f", lat, lon),
                    lat = lat,
                    lon = lon,
                    category = "Coordinates / Maps Pin",
                ),
            )
        }

        if (forceOffline) return@withContext emptyList()

        val cacheKey = "${clean.lowercase(Locale.US)}@${biasLat?.let { (it * 10).roundToInt() } ?: 0},${biasLon?.let { (it * 10).roundToInt() } ?: 0}"
        val now = System.currentTimeMillis()
        synchronized(searchCache) {
            searchCache[cacheKey]?.let { (items, ts) ->
                if (now - ts < 180_000L) return@withContext items
            }
        }

        // Primary: Photon (fast, autocomplete-friendly, location-biased)
        val photonUrl = buildString {
            append(PHOTON_SEARCH_URL)
            append("?q=").append(Uri.encode(clean))
            append("&limit=6&lang=en")
            if (biasLat != null && biasLon != null && TollGeoUtils.isValidCoord(biasLat, biasLon)) {
                append("&lat=").append(fmt4(biasLat))
                append("&lon=").append(fmt4(biasLon))
            }
        }
        val photonBody = httpGet(photonUrl)
        val photonItems = photonBody?.let { runCatching { parsePhotonSearch(it) }.getOrNull() }.orEmpty()
        if (photonItems.isNotEmpty()) {
            synchronized(searchCache) {
                searchCache[cacheKey] = photonItems to now
                if (searchCache.size > 30) searchCache.remove(searchCache.entries.first().key)
            }
            return@withContext photonItems
        }

        // Fallback: Nominatim search
        val nomUrl = "$NOMINATIM_SEARCH_URL?format=jsonv2&limit=5&addressdetails=1&q=${Uri.encode(clean)}"
        val nomBody = httpGet(nomUrl)
        val nomItems = nomBody?.let { runCatching { parseNominatimSearch(it) }.getOrNull() }.orEmpty()
        if (nomItems.isNotEmpty()) {
            synchronized(searchCache) {
                searchCache[cacheKey] = nomItems to now
                if (searchCache.size > 30) searchCache.remove(searchCache.entries.first().key)
            }
        }
        nomItems
    }

    suspend fun analyzeRoutesOnline(
        originName: String,
        originLat: Double,
        originLon: Double,
        originIsLiveGps: Boolean,
        originCountryCode: String?,
        destination: PaceDestination,
        safetyBufferSeconds: Int,
        preferTollRoads: Boolean = false,
        forceOffline: Boolean = false,
        onProgress: (String) -> Unit = {},
    ): List<RoadRouteAnalysis> = withContext(Dispatchers.IO) {
        if (forceOffline) {
            return@withContext listOf(
                RoadTimingAnalyzer.buildOfflineFallbackRoute(
                    originName = originName,
                    originLat = originLat,
                    originLon = originLon,
                    originIsLiveGps = originIsLiveGps,
                    originCountryCode = originCountryCode,
                    destination = destination,
                    safetyBufferSeconds = safetyBufferSeconds,
                    reason = "Force Offline Mode is enabled — disable it in Settings to fetch live routes & speed limits.",
                ),
            )
        }

        onProgress("Finding road routes to ${destination.name.take(28)}…")
        val osrmUrl = "$OSRM_ROUTE_URL${fmt6(originLon)},${fmt6(originLat)};${fmt6(destination.lon)},${fmt6(destination.lat)}?overview=full&geometries=geojson&steps=true&alternatives=3&annotations=speed,distance"
        val osrmBody = httpGet(osrmUrl)
        val baseParsed = osrmBody?.let { runCatching { parseOsrmRoutes(it) }.getOrNull() }.orEmpty().toMutableList()

        // If user asked for Toll/Expressway Only and none of OSRM's alternatives hit a known catalog/OSRM toll plaza,
        // probe ONE extra waypoint route via the closest forward TollCorridorCatalog plaza within reasonable detour.
        if (preferTollRoads && baseParsed.isNotEmpty() && baseParsed.none { p -> p.osrmLimiters.any { it.type == RoadLimiterType.TOLL_BOOTH } }) {
            val straightKm = TollGeoUtils.haversineKm(originLat, originLon, destination.lat, destination.lon)
            val routeBearing = TollGeoUtils.bearingDeg(originLat, originLon, destination.lat, destination.lon)
            val viaPlaza = com.example.openobd.domain.toll.TollCorridorCatalog.builtInCorridors
                .flatMap { listOf(it.gateA, it.gateB) }
                .firstOrNull { g ->
                    val d1 = TollGeoUtils.haversineKm(originLat, originLon, g.lat, g.lon)
                    val d2 = TollGeoUtils.haversineKm(g.lat, g.lon, destination.lat, destination.lon)
                    val b = TollGeoUtils.bearingDeg(originLat, originLon, g.lat, g.lon)
                    d1 >= 2.0 && (d1 + d2) <= straightKm * 1.38 && TollGeoUtils.angleDiffDeg(routeBearing, b) <= 45.0
                }
            if (viaPlaza != null) {
                onProgress("Checking toll/expressway route via ${viaPlaza.name}…")
                val viaUrl = "$OSRM_ROUTE_URL${fmt6(originLon)},${fmt6(originLat)};${fmt6(viaPlaza.lon)},${fmt6(viaPlaza.lat)};${fmt6(destination.lon)},${fmt6(destination.lat)}?overview=full&geometries=geojson&steps=true&annotations=speed,distance"
                val viaParsed = httpGet(viaUrl)?.let { runCatching { parseOsrmRoutes(it, maxRoutes = 1) }.getOrNull() }?.firstOrNull()
                if (viaParsed != null && viaParsed.distanceM <= (baseParsed.first().distanceM * 1.42)) {
                    baseParsed.add(viaParsed)
                }
            }
        }

        val parsedRoutes = baseParsed.toList()

        if (parsedRoutes.isEmpty()) {
            return@withContext listOf(
                RoadTimingAnalyzer.buildOfflineFallbackRoute(
                    originName = originName,
                    originLat = originLat,
                    originLon = originLon,
                    originIsLiveGps = originIsLiveGps,
                    originCountryCode = originCountryCode,
                    destination = destination,
                    safetyBufferSeconds = safetyBufferSeconds,
                    reason = "Online router unreachable — showing conservative offline distance & timing estimate.",
                ),
            )
        }

        val sources = mutableListOf("OSRM Routing")
        onProgress(
            if (parsedRoutes.size > 1) "Scanning posted speed limits & hazards across ${parsedRoutes.size} routes…"
            else "Scanning posted speed limits, tolls, bumps, signals & cameras…",
        )

        val primary = parsedRoutes.first()
        val extraPolys = parsedRoutes.drop(1).map { it.polyline }
        val primaryDistKm = primary.distanceM / 1000.0
        val overpassQuery = buildRouteOverpassQuery(primary.polyline, primaryDistKm, extraPolys)
        val overpassBody = postOverpass(overpassQuery, isPriority = true)
        var notice: String? = null
        val (osmWays, rawOverpassLimiters) = if (overpassBody != null) {
            sources.add("OSM Overpass")
            runCatching { parseOverpassElements(overpassBody) }.getOrElse {
                notice = "Speed-limit overlay could not be parsed — using national statutory rules & OSRM estimates."
                emptyList<RawOsmWay>() to emptyList<RoadLimiterItem>()
            }
        } else {
            notice = "Live speed-limit overlay busy/timed out — showing OSRM route(s) with national statutory speed rules. Tap Refresh shortly to retry."
            emptyList<RawOsmWay>() to emptyList<RoadLimiterItem>()
        }

        // For long intercity routes (>220 km), fetch ALL barrier=toll_booth nodes along the bbox in a dedicated
        // lightweight query so maxspeed ways never crowd out or skip toll plazas (e.g., Bengaluru → Chennai 335 km).
        val overpassLimiters = if (primaryDistKm > 220.0 && primaryDistKm <= 750.0) {
            val tollQuery = buildRouteTollBboxQuery(primary.polyline, extraPolys)
            val tollBody = if (tollQuery.isNotBlank()) postOverpass(tollQuery, isPriority = true) else null
            val extraTolls = tollBody?.let {
                runCatching { parseOverpassElements(it).second.filter { l -> l.type == RoadLimiterType.TOLL_BOOTH } }.getOrNull()
            }.orEmpty()
            if (extraTolls.isNotEmpty() && "OSM Overpass" !in sources) sources.add("OSM Overpass")
            rawOverpassLimiters + extraTolls
        } else {
            rawOverpassLimiters
        }

        val analyzed = parsedRoutes.map { parsed ->
            RoadTimingAnalyzer.analyze(
                originName = originName,
                originLat = originLat,
                originLon = originLon,
                originIsLiveGps = originIsLiveGps,
                originCountryCode = originCountryCode,
                destination = destination,
                osrmDistanceM = parsed.distanceM,
                osrmDurationSec = parsed.durationSec,
                rawPolyline = parsed.polyline,
                steps = parsed.steps,
                maneuvers = parsed.maneuvers,
                osmWays = osmWays,
                rawLimiters = parsed.osrmLimiters + overpassLimiters,
                safetyBufferSeconds = safetyBufferSeconds,
                alternativeRouteSummary = parsed.alternativeSummary,
                dataSources = sources,
                noticeText = notice,
            )
        }
        RoadTimingAnalyzer.labelRouteOptions(analyzed, preferTollRoads = preferTollRoads)
    }

    suspend fun analyzeRouteOnline(
        originName: String,
        originLat: Double,
        originLon: Double,
        originIsLiveGps: Boolean,
        originCountryCode: String?,
        destination: PaceDestination,
        safetyBufferSeconds: Int,
        forceOffline: Boolean = false,
        onProgress: (String) -> Unit = {},
    ): RoadRouteAnalysis = analyzeRoutesOnline(
        originName = originName,
        originLat = originLat,
        originLon = originLon,
        originIsLiveGps = originIsLiveGps,
        originCountryCode = originCountryCode,
        destination = destination,
        safetyBufferSeconds = safetyBufferSeconds,
        forceOffline = forceOffline,
        onProgress = onProgress,
    ).first()

    suspend fun fetchLiveRoadAhead(
        lat: Double,
        lon: Double,
        countryCode: String?,
        liveSpeedKmh: Double,
        originRoadName: String? = null,
        originHighwayType: String? = null,
        originAreaLabel: String = "",
        originRegionLabel: String = "",
        forceOffline: Boolean = false,
    ): LiveRoadAheadState = withContext(Dispatchers.IO) {
        if (forceOffline || !TollGeoUtils.isValidCoord(lat, lon)) {
            return@withContext LiveRoadAheadState(
                areaLabel = originAreaLabel,
                regionLabel = originRegionLabel,
                sourceLabel = if (forceOffline) "Offline Mode" else "",
            )
        }
        val cellKey = "${(lat * 500).roundToInt()}_${(lon * 500).roundToInt()}" // ~200m grid
        val now = System.currentTimeMillis()
        synchronized(liveAheadCache) {
            liveAheadCache[cellKey]?.let { (cached, ts) ->
                if (now - ts < 180_000L) {
                    val (isOver, overBy) = RoadTimingAnalyzer.evaluateLiveOverspeed(cached.speedLimitKmh, liveSpeedKmh)
                    return@withContext cached.copy(
                        areaLabel = cached.areaLabel.ifBlank { originAreaLabel },
                        regionLabel = cached.regionLabel.ifBlank { originRegionLabel },
                        isOverCurrentLimit = isOver,
                        overspeedKmh = overBy,
                        isLoading = false,
                    )
                }
            }
        }

        // Respect polite cooldown on public Overpass servers so background polling never triggers 10s throttling
        if (now - lastOverpassAttemptMs.get() < 14_000L) {
            val res = originHighwayType?.takeIf { it.isNotBlank() }?.let {
                PaceRoadSpeedDefaults.resolveSpeedLimit(null, it, null, countryCode)
            }
            val (isOver, overBy) = RoadTimingAnalyzer.evaluateLiveOverspeed(res?.speedKmh, liveSpeedKmh)
            return@withContext LiveRoadAheadState(
                currentRoadName = originRoadName.orEmpty(),
                areaLabel = originAreaLabel,
                regionLabel = originRegionLabel,
                highwayClass = originHighwayType.orEmpty(),
                speedLimitKmh = res?.speedKmh,
                limitSource = res?.source ?: SpeedLimitSource.NATIONAL_STD,
                authorityBadge = res?.authorityBadge.orEmpty(),
                limitExplanation = res?.explanation.orEmpty(),
                isOverCurrentLimit = isOver,
                overspeedKmh = overBy,
                sourceLabel = if (res != null) "Nominatim + Nat'l Rule" else "Cooling down",
                updatedAtMs = now,
            )
        }

        val query = """
            [out:json][timeout:7];
            (
              node(around:450,${fmt6(lat)},${fmt6(lon)})[traffic_calming];
              node(around:450,${fmt6(lat)},${fmt6(lon)})[highway~"traffic_signals|speed_camera|crossing"];
              node(around:600,${fmt6(lat)},${fmt6(lon)})[barrier=toll_booth];
              node(around:350,${fmt6(lat)},${fmt6(lon)})[amenity=school];
              way(around:45,${fmt6(lat)},${fmt6(lon)})[highway][highway!~"footway|path|cycleway|steps|track|pedestrian"];
            );
            out center tags 120;
        """.trimIndent()
        val body = postOverpass(query, isPriority = false)
        if (body == null) {
            val res = originHighwayType?.takeIf { it.isNotBlank() }?.let {
                PaceRoadSpeedDefaults.resolveSpeedLimit(null, it, null, countryCode)
            }
            val (isOver, overBy) = RoadTimingAnalyzer.evaluateLiveOverspeed(res?.speedKmh, liveSpeedKmh)
            return@withContext LiveRoadAheadState(
                currentRoadName = originRoadName.orEmpty(),
                areaLabel = originAreaLabel,
                regionLabel = originRegionLabel,
                highwayClass = originHighwayType.orEmpty(),
                speedLimitKmh = res?.speedKmh,
                limitSource = res?.source ?: SpeedLimitSource.NATIONAL_STD,
                authorityBadge = res?.authorityBadge.orEmpty(),
                limitExplanation = res?.explanation.orEmpty(),
                isOverCurrentLimit = isOver,
                overspeedKmh = overBy,
                sourceLabel = if (res != null) "Nat'l Rule Est" else "Unavailable",
                updatedAtMs = now,
            )
        }
        val (ways, limiters) = runCatching { parseOverpassElements(body) }.getOrDefault(emptyList<RawOsmWay>() to emptyList())
        val rankedWay = selectCurrentRoadWay(ways, lat, lon, originRoadName, originHighwayType)
        val resolvedHw = rankedWay?.highway ?: originHighwayType.orEmpty()
        val res = if (rankedWay?.maxSpeedRaw != null || resolvedHw.isNotBlank()) {
            PaceRoadSpeedDefaults.resolveSpeedLimit(
                rawMaxSpeed = rankedWay?.maxSpeedRaw,
                highwayClass = resolvedHw.ifBlank { null },
                lanes = rankedWay?.lanes,
                countryCode = countryCode,
            )
        } else null
        val sortedNearby = limiters
            .map { it.copy(distanceFromStartKm = TollGeoUtils.haversineKm(lat, lon, it.lat, it.lon)) }
            .sortedBy { it.distanceFromStartKm }
            .take(6)
        val (isOver, overBy) = RoadTimingAnalyzer.evaluateLiveOverspeed(res?.speedKmh, liveSpeedKmh)
        val state = LiveRoadAheadState(
            currentRoadName = rankedWay?.name ?: rankedWay?.ref ?: originRoadName.orEmpty(),
            areaLabel = originAreaLabel,
            regionLabel = originRegionLabel,
            highwayClass = resolvedHw,
            speedLimitKmh = res?.speedKmh,
            limitSource = res?.source ?: SpeedLimitSource.NATIONAL_STD,
            authorityBadge = res?.authorityBadge.orEmpty(),
            limitExplanation = res?.explanation.orEmpty(),
            rawMaxSpeedTag = rankedWay?.maxSpeedRaw,
            surface = rankedWay?.surface,
            lanes = rankedWay?.lanes,
            nearbyLimiters = sortedNearby,
            updatedAtMs = now,
            isOverCurrentLimit = isOver,
            overspeedKmh = overBy,
            sourceLabel = "OSM Live",
            isLoading = false,
        )
        synchronized(liveAheadCache) {
            liveAheadCache[cellKey] = state to now
            if (liveAheadCache.size > 32) liveAheadCache.remove(liveAheadCache.entries.first().key)
        }
        state
    }

    /**
     * Prevents the way-centroid flicker bug (e.g. a 50 m side street centroid sitting closer
     * than a 2 km NH75 highway segment centroid) by prioritizing the Nominatim-snapped road
     * name/ref and highway class over raw centroid distance.
     */
    internal fun selectCurrentRoadWay(
        ways: List<RawOsmWay>,
        lat: Double,
        lon: Double,
        originRoadName: String?,
        originHighwayType: String?,
    ): RawOsmWay? {
        if (ways.isEmpty()) return null
        val targetNorm = originRoadName?.trim()?.lowercase(Locale.US)?.replace(" ", "")?.replace("-", "").orEmpty()
        fun matchesTarget(w: RawOsmWay): Boolean {
            if (targetNorm.isEmpty()) return false
            val n = w.name?.trim()?.lowercase(Locale.US)?.replace(" ", "")?.replace("-", "").orEmpty()
            val r = w.ref?.lowercase(Locale.US)?.split(';')?.map { it.replace(" ", "").replace("-", "") }.orEmpty()
            return (n.isNotEmpty() && (n == targetNorm || n.contains(targetNorm) || targetNorm.contains(n))) ||
                r.any { it.isNotEmpty() && (it == targetNorm || targetNorm.contains(it)) }
        }
        fun clsRank(hw: String?): Int = when (hw?.lowercase(Locale.US)) {
            "motorway" -> 0
            "trunk" -> 1
            "primary" -> 2
            "secondary" -> 3
            "tertiary" -> 4
            "unclassified" -> 5
            "residential" -> 6
            else -> 7
        }
        return ways.minByOrNull { way ->
            val nameBonus = if (matchesTarget(way)) -1000.0 else 0.0
            val typeBonus = if (!originHighwayType.isNullOrBlank() && way.highway.equals(originHighwayType, ignoreCase = true)) -200.0 else 0.0
            val postedBonus = if (way.maxSpeedRaw != null) -15.0 else 0.0
            val classScore = clsRank(way.highway) * 18.0
            val distPenalty = if (way.centerLat != null && way.centerLon != null) {
                TollGeoUtils.haversineKm(lat, lon, way.centerLat, way.centerLon) * 10.0 // mild tie-breaker
            } else 10.0
            nameBonus + typeBonus + postedBonus + classScore + distPenalty
        }
    }

    // --- Internal Parsing (visible/internal for unit tests!) ---

    internal fun parseNominatimReverse(jsonStr: String, lat: Double, lon: Double): ResolvedOriginInfo {
        val obj = JSONObject(jsonStr)
        val addr = obj.optJSONObject("address")
        val road = addr?.optString("road")?.takeIf { it.isNotBlank() }
            ?: obj.optString("name").takeIf { it.isNotBlank() }
        val localArea = addr?.optString("neighbourhood")?.takeIf { it.isNotBlank() }
            ?: addr?.optString("suburb")?.takeIf { it.isNotBlank() }
            ?: addr?.optString("village")?.takeIf { it.isNotBlank() }
            ?: addr?.optString("town")?.takeIf { it.isNotBlank() }
        val cityOrDist = addr?.optString("city")?.takeIf { it.isNotBlank() }
            ?: addr?.optString("state_district")?.takeIf { it.isNotBlank() }
            ?: addr?.optString("county")?.takeIf { it.isNotBlank() }
        val state = addr?.optString("state")?.takeIf { it.isNotBlank() }
        val cc = addr?.optString("country_code")?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
        val areaLabel = listOfNotNull(localArea, cityOrDist).distinct().joinToString(", ")
        val regionLabel = listOfNotNull(state, cc).distinct().joinToString(", ")
        val label = listOfNotNull(road, localArea, cityOrDist)
            .distinct()
            .joinToString(", ")
            .ifBlank { obj.optString("display_name").substringBefore(',').trim().ifBlank { "Current Location" } }
            .take(56)
        return ResolvedOriginInfo(
            displayName = label,
            roadName = road,
            areaLabel = areaLabel,
            regionLabel = regionLabel,
            countryCode = cc,
            highwayType = obj.optString("type").takeIf { it.isNotBlank() },
            lat = lat,
            lon = lon,
            sourceLabel = "OSM Nominatim",
        )
    }

    internal fun parsePhotonSearch(jsonStr: String): List<PaceDestination> {
        val features = JSONObject(jsonStr).optJSONArray("features") ?: return emptyList()
        val out = mutableListOf<PaceDestination>()
        for (i in 0 until features.length()) {
            val f = features.optJSONObject(i) ?: continue
            val props = f.optJSONObject("properties") ?: continue
            val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (!TollGeoUtils.isValidCoord(lat, lon)) continue
            val name = props.optString("name").takeIf { it.isNotBlank() }
                ?: props.optString("street").takeIf { it.isNotBlank() }
                ?: continue
            val subtitle = listOfNotNull(
                props.optString("street").takeIf { it.isNotBlank() && it != name },
                props.optString("city").takeIf { it.isNotBlank() && it != name },
                props.optString("state").takeIf { it.isNotBlank() },
                props.optString("country").takeIf { it.isNotBlank() },
            ).distinct().joinToString(", ")
            out.add(
                PaceDestination(
                    name = name,
                    subtitle = subtitle,
                    lat = lat,
                    lon = lon,
                    countryCode = props.optString("countrycode").uppercase(Locale.US).takeIf { it.isNotBlank() },
                    category = props.optString("osm_value").takeIf { it.isNotBlank() }?.replace('_', ' '),
                ),
            )
        }
        return out
    }

    internal fun parseNominatimSearch(jsonStr: String): List<PaceDestination> {
        val arr = JSONArray(jsonStr)
        val out = mutableListOf<PaceDestination>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val lat = obj.optString("lat").toDoubleOrNull() ?: continue
            val lon = obj.optString("lon").toDoubleOrNull() ?: continue
            if (!TollGeoUtils.isValidCoord(lat, lon)) continue
            val display = obj.optString("display_name")
            val name = obj.optString("name").takeIf { it.isNotBlank() }
                ?: display.substringBefore(',').trim()
            if (name.isBlank()) continue
            val subtitle = display.substringAfter(',', "").trim().take(72)
            val cc = obj.optJSONObject("address")?.optString("country_code")?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
            out.add(
                PaceDestination(
                    name = name,
                    subtitle = subtitle,
                    lat = lat,
                    lon = lon,
                    countryCode = cc,
                    category = obj.optString("type").takeIf { it.isNotBlank() }?.replace('_', ' '),
                ),
            )
        }
        return out
    }

    internal data class ParsedOsrmRoute(
        val distanceM: Double,
        val durationSec: Double,
        val polyline: List<RouteLatLon>,
        val steps: List<RawRouteStep>,
        val alternativeSummary: String?,
        val osrmLimiters: List<RoadLimiterItem> = emptyList(),
        val maneuvers: List<com.example.openobd.domain.toll.RouteManeuverStep> = emptyList(),
    )

    internal fun parseOsrmRoutes(jsonStr: String, maxRoutes: Int = 3): List<ParsedOsrmRoute> {
        val root = JSONObject(jsonStr)
        if (!root.optString("code").equals("Ok", ignoreCase = true)) return emptyList()
        val routes = root.optJSONArray("routes") ?: return emptyList()
        if (routes.length() == 0) return emptyList()

        val altSummary = if (routes.length() > 1) {
            val alt = routes.getJSONObject(1)
            val altKm = alt.optDouble("distance", 0.0) / 1000.0
            val altMin = (alt.optDouble("duration", 0.0) / 60.0).roundToInt()
            "Alt route: ${String.format(Locale.US, "%.1f", altKm)} km (~$altMin min)"
        } else null

        val out = mutableListOf<ParsedOsrmRoute>()
        val count = min(routes.length(), maxRoutes.coerceIn(1, 3))
        for (ri in 0 until count) {
            val routeObj = routes.getJSONObject(ri)
            val distanceM = routeObj.optDouble("distance", 0.0)
            val durationSec = routeObj.optDouble("duration", 0.0)
            if (distanceM <= 0.0) continue

            val coords = routeObj.optJSONObject("geometry")?.optJSONArray("coordinates")
            val poly = mutableListOf<RouteLatLon>()
            if (coords != null) {
                for (i in 0 until coords.length()) {
                    val pair = coords.optJSONArray(i) ?: continue
                    if (pair.length() < 2) continue
                    val lon = pair.optDouble(0, Double.NaN)
                    val lat = pair.optDouble(1, Double.NaN)
                    if (TollGeoUtils.isValidCoord(lat, lon)) poly.add(RouteLatLon(lat, lon))
                }
            }

            val steps = mutableListOf<RawRouteStep>()
            val maneuvers = mutableListOf<com.example.openobd.domain.toll.RouteManeuverStep>()
            val osrmLimiters = mutableListOf<RoadLimiterItem>()
            val legs = routeObj.optJSONArray("legs")
            var runningDistM = 0.0
            if (legs != null) {
                for (li in 0 until legs.length()) {
                    val legSteps = legs.getJSONObject(li).optJSONArray("steps") ?: continue
                    for (si in 0 until legSteps.length()) {
                        val s = legSteps.getJSONObject(si)
                        val sDist = s.optDouble("distance", 0.0)
                        val sDur = s.optDouble("duration", 0.0)
                        val ref = s.optString("ref").takeIf { it.isNotBlank() }
                        val name = s.optString("name").takeIf { it.isNotBlank() }
                        val roadLabel = listOfNotNull(ref, name).distinct().joinToString(" · ").ifBlank { "" }
                        val maneuver = s.optJSONObject("maneuver")
                        val mType = maneuver?.optString("type")?.lowercase(Locale.US).orEmpty().ifBlank { "continue" }
                        val mMod = maneuver?.optString("modifier")?.takeIf { it.isNotBlank() }
                        val mExit = maneuver?.takeIf { it.has("exit") }?.optInt("exit", 0)?.takeIf { it > 0 }
                        val loc = maneuver?.optJSONArray("location")
                        val startLon = loc?.optDouble(0, 0.0) ?: 0.0
                        val startLat = loc?.optDouble(1, 0.0) ?: 0.0

                        if (TollGeoUtils.isValidCoord(startLat, startLon)) {
                            maneuvers.add(
                                com.example.openobd.domain.toll.RouteManeuverStep(
                                    index = maneuvers.size,
                                    instruction = PaceRoadSpeedDefaults.formatManeuverInstruction(mType, mMod, roadLabel, mExit),
                                    roadName = roadLabel,
                                    type = mType,
                                    modifier = mMod,
                                    exitNumber = mExit,
                                    distanceM = sDist,
                                    durationSec = sDur,
                                    lat = startLat,
                                    lon = startLon,
                                    distanceFromStartKm = runningDistM / 1000.0,
                                ),
                            )
                        }

                        if ((mType == "roundabout" || mType == "rotary") && TollGeoUtils.isValidCoord(startLat, startLon)) {
                            osrmLimiters.add(
                                RoadLimiterItem(
                                    id = "osrm-rb-$ri-$li-$si",
                                    type = RoadLimiterType.ROUNDABOUT,
                                    label = if (name != null) "Roundabout ($name)" else "Roundabout",
                                    lat = startLat,
                                    lon = startLon,
                                ),
                            )
                        }

                        var motorwayHint: String? = null
                        val intersections = s.optJSONArray("intersections")
                        if (intersections != null) {
                            for (ii in 0 until intersections.length()) {
                                val inter = intersections.optJSONObject(ii) ?: continue
                                val classes = inter.optJSONArray("classes") ?: continue
                                var isToll = false
                                for (ci in 0 until classes.length()) {
                                    val cls = classes.optString(ci).lowercase(Locale.US)
                                    if (cls == "toll") isToll = true
                                    if (cls == "motorway") motorwayHint = "motorway"
                                }
                                if (isToll) {
                                    val iloc = inter.optJSONArray("location")
                                    val iLon = iloc?.optDouble(0, Double.NaN) ?: Double.NaN
                                    val iLat = iloc?.optDouble(1, Double.NaN) ?: Double.NaN
                                    if (TollGeoUtils.isValidCoord(iLat, iLon)) {
                                        osrmLimiters.add(
                                            RoadLimiterItem(
                                                id = "osrm-toll-$ri-$li-$si-$ii",
                                                type = RoadLimiterType.TOLL_BOOTH,
                                                label = name?.let { "Toll section ($it)" } ?: "Toll Plaza",
                                                lat = iLat,
                                                lon = iLon,
                                                source = "OSRM",
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        runningDistM += sDist
                        if (sDist < 5.0) continue
                        steps.add(
                            RawRouteStep(
                                roadName = roadLabel,
                                distanceM = sDist,
                                durationSec = sDur,
                                startLat = startLat,
                                startLon = startLon,
                                highwayHint = motorwayHint,
                            ),
                        )
                    }
                }
            }

            out.add(
                ParsedOsrmRoute(
                    distanceM = distanceM,
                    durationSec = durationSec,
                    polyline = poly,
                    steps = steps,
                    alternativeSummary = if (ri == 0) altSummary else null,
                    osrmLimiters = osrmLimiters,
                    maneuvers = maneuvers,
                ),
            )
        }
        return out
    }

    internal fun parseOsrmRoute(jsonStr: String): ParsedOsrmRoute? = parseOsrmRoutes(jsonStr, maxRoutes = 1).firstOrNull()

    internal fun buildRouteOverpassQuery(
        polyline: List<RouteLatLon>,
        distKm: Double,
        extraPolylines: List<List<RouteLatLon>> = emptyList(),
    ): String {
        val primarySamples = RoadTimingAnalyzer.samplePolylinePoints(polyline, maxSamples = if (extraPolylines.isEmpty()) 10 else 8)
        val altSamples = extraPolylines.flatMap { alt ->
            val sampled = RoadTimingAnalyzer.samplePolylinePoints(alt, maxSamples = 6)
            if (sampled.size > 2) sampled.subList(1, sampled.lastIndex) else sampled
        }.take(6)
        val samples = primarySamples + altSamples
        val multiCoord = samples.joinToString(",") { "${fmt5(it.lat)},${fmt5(it.lon)}" }
        val allPts = polyline + extraPolylines.flatten()
        val clauses = buildString {
            if (allPts.isNotEmpty() && distKm <= 220.0) {
                val minLat = allPts.minOf { it.lat } - 0.008
                val maxLat = allPts.maxOf { it.lat } + 0.008
                val minLon = allPts.minOf { it.lon } - 0.008
                val maxLon = allPts.maxOf { it.lon } + 0.008
                val bbox = "${fmt4(minLat)},${fmt4(minLon)},${fmt4(maxLat)},${fmt4(maxLon)}"
                append("node($bbox)[barrier=toll_booth];\n")
                append("node($bbox)[highway=speed_camera];\n")
            }
            if (multiCoord.isNotEmpty()) {
                val bumpRadius = if (distKm <= 50.0) 130 else 100
                append("node(around:$bumpRadius,$multiCoord)[traffic_calming];\n")
                append("node(around:$bumpRadius,$multiCoord)[highway=traffic_signals];\n")
                append("way(around:90,$multiCoord)[highway][maxspeed];\n")
            }
        }
        return "[out:json][timeout:8];\n(\n$clauses);\nout center tags 220;"
    }

    internal fun buildRouteTollBboxQuery(
        polyline: List<RouteLatLon>,
        extraPolylines: List<List<RouteLatLon>> = emptyList(),
    ): String {
        val allPts = polyline + extraPolylines.flatten()
        if (allPts.isEmpty()) return ""
        val minLat = allPts.minOf { it.lat } - 0.015
        val maxLat = allPts.maxOf { it.lat } + 0.015
        val minLon = allPts.minOf { it.lon } - 0.015
        val maxLon = allPts.maxOf { it.lon } + 0.015
        val bbox = "${fmt4(minLat)},${fmt4(minLon)},${fmt4(maxLat)},${fmt4(maxLon)}"
        return "[out:json][timeout:8];\nnode($bbox)[barrier=toll_booth];\nout 200;"
    }

    internal fun parseOverpassElements(jsonStr: String): Pair<List<RawOsmWay>, List<RoadLimiterItem>> {
        val elements = JSONObject(jsonStr).optJSONArray("elements") ?: return emptyList<RawOsmWay>() to emptyList()
        val ways = mutableListOf<RawOsmWay>()
        val limiters = mutableListOf<RoadLimiterItem>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val type = el.optString("type")
            val id = el.optLong("id", i.toLong())
            val tags = el.optJSONObject("tags") ?: continue
            val lat = el.optDouble("lat", Double.NaN).takeIf { it.isFinite() }
                ?: el.optJSONObject("center")?.optDouble("lat", Double.NaN)?.takeIf { it.isFinite() }
            val lon = el.optDouble("lon", Double.NaN).takeIf { it.isFinite() }
                ?: el.optJSONObject("center")?.optDouble("lon", Double.NaN)?.takeIf { it.isFinite() }

            if (type == "way") {
                val hw = tags.optString("highway").takeIf { it.isNotBlank() }
                if (hw != null) {
                    ways.add(
                        RawOsmWay(
                            id = id,
                            name = tags.optString("name").takeIf { it.isNotBlank() },
                            ref = tags.optString("ref").takeIf { it.isNotBlank() },
                            highway = hw,
                            maxSpeedRaw = tags.optString("maxspeed").takeIf { it.isNotBlank() },
                            lanes = tags.optString("lanes").toIntOrNull(),
                            surface = tags.optString("surface").takeIf { it.isNotBlank() },
                            maxHeight = tags.optString("maxheight").takeIf { it.isNotBlank() },
                            maxWeight = tags.optString("maxweight").takeIf { it.isNotBlank() },
                            maxWidth = tags.optString("maxwidth").takeIf { it.isNotBlank() },
                            centerLat = lat,
                            centerLon = lon,
                        ),
                    )
                }
                if (tags.optString("junction").equals("roundabout", ignoreCase = true) && lat != null && lon != null) {
                    limiters.add(
                        RoadLimiterItem(
                            id = "rb-$id",
                            type = RoadLimiterType.ROUNDABOUT,
                            label = "Roundabout",
                            lat = lat,
                            lon = lon,
                        ),
                    )
                }
            } else if (type == "node" && lat != null && lon != null) {
                val calming = tags.optString("traffic_calming").takeIf { it.isNotBlank() }
                val hw = tags.optString("highway").takeIf { it.isNotBlank() }
                val barrier = tags.optString("barrier").takeIf { it.isNotBlank() }
                val amenity = tags.optString("amenity").takeIf { it.isNotBlank() }
                val enforcement = tags.optString("enforcement").takeIf { it.isNotBlank() }
                val nodeName = tags.optString("name").takeIf { it.isNotBlank() }

                when {
                    barrier == "toll_booth" -> limiters.add(
                        RoadLimiterItem(
                            id = "toll-$id",
                            type = RoadLimiterType.TOLL_BOOTH,
                            label = nodeName ?: "Toll Plaza",
                            lat = lat,
                            lon = lon,
                            operator = tags.optString("operator").takeIf { it.isNotBlank() },
                            feeTag = tags.optString("fee").takeIf { it.isNotBlank() },
                            fastagTag = tags.optString("payment:fastag").takeIf { it.isNotBlank() }
                                ?: tags.optString("payment:electronic_toll_collection").takeIf { it.isNotBlank() },
                            lanes = tags.optString("lanes").toIntOrNull(),
                            source = "OSM",
                        ),
                    )
                    hw == "speed_camera" || enforcement == "maxspeed" -> limiters.add(
                        RoadLimiterItem(
                            "cam-$id",
                            RoadLimiterType.SPEED_CAMERA,
                            "Speed Camera" + (tags.optString("maxspeed").takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
                            lat,
                            lon,
                            limitValue = tags.optString("maxspeed").takeIf { it.isNotBlank() },
                        ),
                    )
                    calming != null -> limiters.add(
                        RoadLimiterItem(
                            "tc-$id",
                            RoadLimiterType.SPEED_BUMP,
                            "Speed ${calming.replace('_', ' ')}",
                            lat,
                            lon,
                            limitValue = calming,
                        ),
                    )
                    hw == "traffic_signals" -> limiters.add(
                        RoadLimiterItem("sig-$id", RoadLimiterType.TRAFFIC_SIGNAL, nodeName ?: "Traffic Signal", lat, lon),
                    )
                    hw == "crossing" -> limiters.add(
                        RoadLimiterItem("xing-$id", RoadLimiterType.CROSSING, "Pedestrian Crossing", lat, lon),
                    )
                    amenity == "school" -> limiters.add(
                        RoadLimiterItem("sch-$id", RoadLimiterType.SCHOOL_ZONE, nodeName?.let { "School: $it" } ?: "School Zone", lat, lon),
                    )
                }
            }
        }
        return ways to limiters
    }

    private fun httpGet(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()?.takeIf { it.isNotBlank() }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private fun postOverpass(query: String, isPriority: Boolean): String? {
        val now = System.currentTimeMillis()
        val prev = lastOverpassAttemptMs.get()
        if (!isPriority && now - prev < 14_000L) return null
        if (!lastOverpassAttemptMs.compareAndSet(prev, now) && !isPriority) return null
        val body = ("data=" + Uri.encode(query))
            .toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType())
        for (mirror in OVERPASS_MIRRORS) {
            try {
                val req = Request.Builder()
                    .url(mirror)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .post(body)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val txt = resp.body?.string()
                        if (!txt.isNullOrBlank() && txt.contains("\"elements\"")) return txt
                    }
                    // Never retry-storm on explicit rate limit on the same mirror; fall through to alternate mirror
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Fall through to mirror
            }
        }
        return null
    }

    private fun fmt6(v: Double): String = String.format(Locale.US, "%.6f", v)
    private fun fmt5(v: Double): String = String.format(Locale.US, "%.5f", v)
    private fun fmt4(v: Double): String = String.format(Locale.US, "%.4f", v)
}
