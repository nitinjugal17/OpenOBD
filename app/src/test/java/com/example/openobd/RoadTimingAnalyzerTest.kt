package com.example.openobd

import com.example.openobd.data.location.OnlineRoadIntelligenceClient
import com.example.openobd.domain.toll.PaceDestination
import com.example.openobd.domain.toll.PaceRoadSpeedDefaults
import com.example.openobd.domain.toll.RawOsmWay
import com.example.openobd.domain.toll.RawRouteStep
import com.example.openobd.domain.toll.RoadLimiterItem
import com.example.openobd.domain.toll.RoadLimiterType
import com.example.openobd.domain.toll.RoadTimingAnalyzer
import com.example.openobd.domain.toll.RouteLatLon
import com.example.openobd.domain.toll.SpeedLimitSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoadTimingAnalyzerTest {

    @Test
    fun parseOsmMaxSpeed_handlesMetricMphZonesAndInvalid() {
        assertEquals(60.0, PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("60", "IN")!!, 0.01)
        assertEquals(80.0, PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("80 km/h", "IN")!!, 0.01)
        assertEquals(64.37, PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("40 mph", "GB")!!, 0.1)
        assertEquals(50.0, PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("IN:urban", "IN")!!, 0.01)
        assertEquals(130.0, PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("DE:motorway", "DE")!!, 0.01)
        assertEquals(10.0, PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("walk", "DE")!!, 0.01)
        assertNull(PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("none", "DE"))
        assertNull(PaceRoadSpeedDefaults.parseOsmMaxSpeedKmh("invalid", "IN"))
    }

    @Test
    fun defaultForHighway_respectsCountryStandardsAndLinkDiscount() {
        assertEquals(100.0, PaceRoadSpeedDefaults.defaultForHighway("motorway", "IN"), 0.01)
        assertEquals(80.0, PaceRoadSpeedDefaults.defaultForHighway("trunk", "IN"), 0.01)
        assertEquals(113.0, PaceRoadSpeedDefaults.defaultForHighway("motorway", "GB"), 0.01)
        assertEquals(105.0, PaceRoadSpeedDefaults.defaultForHighway("motorway", "US"), 0.01)
        assertEquals(120.0, PaceRoadSpeedDefaults.defaultForHighway("motorway", "AE"), 0.01)
        assertTrue(PaceRoadSpeedDefaults.defaultForHighway("motorway_link", "IN") < 100.0)
    }

    @Test
    fun analyze_matchesPostedLimitsProjectsLimitersAndRejectsOffRouteNoise() {
        val poly = listOf(
            RouteLatLon(12.9700, 79.0600),
            RouteLatLon(12.9700, 79.1000),
            RouteLatLon(12.9700, 79.1400),
        )
        val steps = listOf(
            RawRouteStep("NH75", distanceM = 5_000.0, durationSec = 250.0, startLat = 12.9700, startLon = 79.0600),
            RawRouteStep("Arumbakkam Road", distanceM = 3_600.0, durationSec = 320.0, startLat = 12.9700, startLon = 79.1100),
        )
        val ways = listOf(
            RawOsmWay(1L, name = "NH75", ref = "NH75", highway = "trunk", maxSpeedRaw = "80", lanes = 4, surface = "asphalt"),
            RawOsmWay(2L, name = "Arumbakkam Road", highway = "tertiary", maxSpeedRaw = null, surface = "gravel", maxHeight = "3.8m"),
        )
        val limiters = listOf(
            // On route (0 m lateral)
            RoadLimiterItem("b1", RoadLimiterType.SPEED_BUMP, "Speed bump", 12.9700, 79.0800),
            // Duplicate signal within 200 m bucket (should dedup)
            RoadLimiterItem("s1", RoadLimiterType.TRAFFIC_SIGNAL, "Signal", 12.9700, 79.1000),
            RoadLimiterItem("s2", RoadLimiterType.TRAFFIC_SIGNAL, "Signal dup", 12.9700, 79.1003),
            // Far off-route side street (> 140 m north — must be rejected!)
            RoadLimiterItem("off", RoadLimiterType.SPEED_BUMP, "Side street bump", 12.9740, 79.0900),
            // Toll booth on route
            RoadLimiterItem("t1", RoadLimiterType.TOLL_BOOTH, "Pallikonda Plaza", 12.9700, 79.1200),
        )
        val dest = PaceDestination("Vellore Fort", "Vellore, TN", 12.9700, 79.1400, countryCode = "IN")
        val analysis = RoadTimingAnalyzer.analyze(
            originName = "NH75, Latteri",
            originLat = 12.9700,
            originLon = 79.0600,
            originIsLiveGps = true,
            originCountryCode = "IN",
            destination = dest,
            osrmDistanceM = 8_600.0,
            osrmDurationSec = 570.0,
            rawPolyline = poly,
            steps = steps,
            osmWays = ways,
            rawLimiters = limiters,
            safetyBufferSeconds = 60,
            dataSources = listOf("OSRM Routing", "OSM Overpass"),
        )

        assertFalse(analysis.isOfflineFallback)
        assertTrue("Expected ~58% posted coverage, got ${analysis.postedCoveragePct}", analysis.postedCoveragePct in 55..62)
        // Expected on-route limiters: 1 bump + 1 signal (deduped) + 1 toll + 1 unpaved + 1 dimensional limit = 5
        assertEquals(1, analysis.limiters.count { it.type == RoadLimiterType.SPEED_BUMP })
        assertEquals(1, analysis.limiters.count { it.type == RoadLimiterType.TRAFFIC_SIGNAL })
        assertEquals(1, analysis.limiters.count { it.type == RoadLimiterType.TOLL_BOOTH })
        assertEquals(1, analysis.limiters.count { it.type == RoadLimiterType.UNPAVED_SURFACE })
        assertEquals(1, analysis.limiters.count { it.type == RoadLimiterType.DIMENSIONAL_LIMIT })
        assertTrue(analysis.timings.realisticSafePaceSec > analysis.timings.legalMinimumSec)
        assertTrue(analysis.timings.totalLimiterDelaySec >= 67L) // 10 + 22 + 35 + unpaved delay

        val corridor = RoadTimingAnalyzer.toTollCorridor(analysis)
        assertNull("Converted corridor must pass validation: ${corridor.validate()}", corridor.validate())
    }

    @Test
    fun analyze_longTripSuggestsRestStopsAndTotalWithBreaks() {
        val poly = listOf(RouteLatLon(12.97, 79.06), RouteLatLon(13.08, 80.27))
        val dest = PaceDestination("Chennai", "Tamil Nadu", 13.08, 80.27, "IN")
        val analysis = RoadTimingAnalyzer.analyze(
            originName = "Vellore",
            originLat = 12.97,
            originLon = 79.06,
            originIsLiveGps = true,
            originCountryCode = "IN",
            destination = dest,
            osrmDistanceM = 280_000.0,
            osrmDurationSec = 15_000.0, // > 4 hrs
            rawPolyline = poly,
            steps = listOf(RawRouteStep("NH48", 280_000.0, 15_000.0, 12.97, 79.06)),
            osmWays = listOf(RawOsmWay(10L, ref = "NH48", highway = "trunk", maxSpeedRaw = "80")),
            rawLimiters = emptyList(),
            safetyBufferSeconds = 60,
        )
        assertTrue(analysis.timings.recommendedRestStops >= 2)
        assertEquals(analysis.timings.recommendedRestStops * 15, analysis.timings.restBreakMinutes)
        assertEquals(
            analysis.timings.realisticSafePaceSec + analysis.timings.restBreakMinutes * 60L,
            analysis.timings.totalWithBreaksSec,
        )
    }

    @Test
    fun offlineFallback_andOverspeedCheck_behaveCleanly() {
        val dest = PaceDestination("Bangalore", "KA", 12.9716, 77.5946, "IN")
        val fb = RoadTimingAnalyzer.buildOfflineFallbackRoute(
            originName = "Vellore",
            originLat = 12.9729,
            originLon = 79.0688,
            originIsLiveGps = true,
            originCountryCode = "IN",
            destination = dest,
            safetyBufferSeconds = 60,
            reason = "Offline test",
        )
        assertTrue(fb.isOfflineFallback)
        assertEquals(0, fb.postedCoveragePct)
        assertTrue(fb.roadDistanceKm > fb.straightLineKm)

        assertFalse(RoadTimingAnalyzer.evaluateLiveOverspeed(80.0, 82.0).first)
        val (isOver, by) = RoadTimingAnalyzer.evaluateLiveOverspeed(80.0, 96.0)
        assertTrue(isOver)
        assertEquals(16.0, by, 0.01)
    }

    @Test
    fun departureNote_includesIndianNightFogAdvisory() {
        val tip = RoadTimingAnalyzer.buildDepartureNote(hourOfDay = 2, totalSec = 10_800L, restStops = 1, countryCode = "IN")
        assertTrue(tip.contains("fog", ignoreCase = true))
        assertTrue(tip.contains("rest break", ignoreCase = true))
    }

    @Test
    fun onlineParsers_parseNominatimPhotonOsrmAndOverpassPayloads() {
        val nomRev = """
            {"name":"NH75","type":"trunk","display_name":"NH75, Latteri, Katpadi, Vellore, India",
             "address":{"road":"NH75","village":"Latteri","state_district":"Vellore","country_code":"in"}}
        """.trimIndent()
        val rev = OnlineRoadIntelligenceClient.parseNominatimReverse(nomRev, 12.9729, 79.0688)
        assertEquals("IN", rev.countryCode)
        assertTrue(rev.displayName.contains("NH75"))

        val photon = """
            {"features":[{"properties":{"name":"Vellore Fort","city":"Vellore","state":"Tamil Nadu","country":"India","countrycode":"IN","osm_value":"attraction"},
             "geometry":{"coordinates":[79.1281,12.9204]}}]}
        """.trimIndent()
        val hits = OnlineRoadIntelligenceClient.parsePhotonSearch(photon)
        assertEquals(1, hits.size)
        assertEquals("Vellore Fort", hits.first().name)
        assertEquals(12.9204, hits.first().lat, 0.0001)

        val osrm = """
            {"code":"Ok","routes":[
              {"distance":14520.0,"duration":632.0,"geometry":{"coordinates":[[79.0688,12.9729],[79.1325,12.9165]]},
               "legs":[{"steps":[{"distance":14520.0,"duration":632.0,"ref":"NH75","name":"Anna Salai","maneuver":{"location":[79.0688,12.9729]}}]}]},
              {"distance":16800.0,"duration":780.0}
            ]}
        """.trimIndent()
        val route = OnlineRoadIntelligenceClient.parseOsrmRoute(osrm)
        assertNotNull(route)
        assertEquals(14520.0, route!!.distanceM, 0.1)
        assertEquals(2, route.polyline.size)
        assertTrue(route.alternativeSummary!!.contains("16.8"))

        val overpass = """
            {"elements":[
              {"type":"way","id":101,"center":{"lat":12.972,"lon":79.068},"tags":{"highway":"trunk","ref":"NH75","maxspeed":"80","lanes":"4","surface":"asphalt"}},
              {"type":"way","id":102,"center":{"lat":12.960,"lon":79.090},"tags":{"highway":"secondary","junction":"roundabout"}},
              {"type":"node","id":201,"lat":12.965,"lon":79.080,"tags":{"traffic_calming":"hump"}},
              {"type":"node","id":202,"lat":12.950,"lon":79.100,"tags":{"highway":"speed_camera","maxspeed":"60"}},
              {"type":"node","id":203,"lat":12.940,"lon":79.110,"tags":{"barrier":"toll_booth","name":"Pallikonda"}},
              {"type":"node","id":204,"lat":12.930,"lon":79.120,"tags":{"highway":"traffic_signals"}},
              {"type":"node","id":205,"lat":12.925,"lon":79.125,"tags":{"amenity":"school","name":"Govt School"}}
            ]}
        """.trimIndent()
        val (ways, lims) = OnlineRoadIntelligenceClient.parseOverpassElements(overpass)
        assertEquals(2, ways.size)
        assertEquals("80", ways.first().maxSpeedRaw)
        assertEquals(6, lims.size) // roundabout + hump + cam + toll + signal + school
        assertTrue(lims.any { it.type == RoadLimiterType.SPEED_CAMERA })
        assertTrue(lims.any { it.type == RoadLimiterType.TOLL_BOOTH })
        assertTrue(lims.any { it.type == RoadLimiterType.SCHOOL_ZONE })
        assertTrue(lims.any { it.type == RoadLimiterType.ROUNDABOUT })
    }

    @Test
    fun selectCurrentRoadWay_prefersNominatimRoadNameOverCloserSideStreetCentroid() {
        val sideStreet = RawOsmWay(
            id = 1L,
            name = null,
            highway = "unclassified",
            centerLat = 12.9729,
            centerLon = 79.0689, // ~10 m away centroid!
        )
        val nh75 = RawOsmWay(
            id = 2L,
            name = null,
            ref = "NH75",
            highway = "trunk",
            lanes = 2,
            surface = "asphalt",
            centerLat = 12.9800,
            centerLon = 79.0750, // ~1 km away centroid!
        )
        val chosen = OnlineRoadIntelligenceClient.selectCurrentRoadWay(
            ways = listOf(sideStreet, nh75),
            lat = 12.9729,
            lon = 79.0688,
            originRoadName = "NH75",
            originHighwayType = "trunk",
        )
        assertNotNull(chosen)
        assertEquals(2L, chosen!!.id)
        assertEquals("trunk", chosen.highway)
    }

    @Test
    fun parseOsrmRoute_extractsRoundaboutAndTollClasses() {
        val osrm = """
            {"code":"Ok","routes":[{"distance":12500.0,"duration":720.0,
              "geometry":{"coordinates":[[79.0688,12.9729],[79.1325,12.9165]]},
              "legs":[{"steps":[
                {"distance":6000.0,"duration":320.0,"name":"NH48",
                 "maneuver":{"type":"roundabout","location":[79.0900,12.9500]},
                 "intersections":[{"location":[79.1100,12.9350],"classes":["toll","motorway"]}]}
              ]}]}]}
        """.trimIndent()
        val parsed = OnlineRoadIntelligenceClient.parseOsrmRoute(osrm)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.osrmLimiters.size)
        assertTrue(parsed.osrmLimiters.any { it.type == RoadLimiterType.ROUNDABOUT })
        assertTrue(parsed.osrmLimiters.any { it.type == RoadLimiterType.TOLL_BOOTH })
    }

    @Test
    fun resolveSpeedLimit_distinguishesPostedZoneLaneAwareNationalAndOsrmGraph() {
        val posted = PaceRoadSpeedDefaults.resolveSpeedLimit("80", "trunk", 4, "IN")
        assertEquals(SpeedLimitSource.POSTED_OSM, posted.source)
        assertEquals(80.0, posted.speedKmh, 0.01)
        assertEquals("OSM 80", posted.authorityBadge)

        val zone = PaceRoadSpeedDefaults.resolveSpeedLimit("IN:urban", "primary", null, "IN")
        assertEquals(SpeedLimitSource.OSM_ZONE, zone.source)
        assertEquals(50.0, zone.speedKmh, 0.01)
        assertTrue(zone.authorityBadge.contains("in:urban", ignoreCase = true))

        val trunk4L = PaceRoadSpeedDefaults.resolveSpeedLimit(null, "trunk", 4, "IN")
        assertEquals(SpeedLimitSource.NATIONAL_STD, trunk4L.source)
        assertEquals(100.0, trunk4L.speedKmh, 0.01)
        assertTrue(trunk4L.authorityBadge.contains("4L"))
        assertTrue(trunk4L.explanation.contains("MoRTH"))

        val trunk2L = PaceRoadSpeedDefaults.resolveSpeedLimit(null, "trunk", 2, "IN")
        assertEquals(80.0, trunk2L.speedKmh, 0.01)
        assertTrue(trunk2L.authorityBadge.contains("2L"))

        val motorway = PaceRoadSpeedDefaults.resolveSpeedLimit(null, "motorway", 6, "IN")
        assertEquals(100.0, motorway.speedKmh, 0.01)
        assertTrue(motorway.explanation.contains("120"))
        assertTrue(motorway.explanation.contains("fog"))

        val osrmEst = PaceRoadSpeedDefaults.resolveSpeedLimit(null, null, null, "IN", osrmStepAvgKmh = 62.0)
        assertEquals(SpeedLimitSource.OSRM_GRAPH, osrmEst.source)
        assertEquals(60.0, osrmEst.speedKmh, 0.01)
        assertEquals("OSRM EST", osrmEst.authorityBadge)
    }

    @Test
    fun parseOsrmRoutes_returnsMultipleRoutesWithManeuversAndSymbols() {
        val osrm = """
            {"code":"Ok","routes":[
              {"distance":32000.0,"duration":1800.0,
               "geometry":{"coordinates":[[77.709,13.020],[77.708,13.100],[77.706,13.198]]},
               "legs":[{"steps":[
                 {"distance":12000.0,"duration":650.0,"name":"Old Madras Rd",
                  "maneuver":{"type":"depart","location":[77.709,13.020]}},
                 {"distance":8000.0,"duration":450.0,"name":"SH104",
                  "maneuver":{"type":"roundabout","exit":2,"location":[77.708,13.100]}},
                 {"distance":6000.0,"duration":350.0,"name":"Airport Rd",
                  "maneuver":{"type":"off ramp","modifier":"left","location":[77.707,13.140]},
                  "intersections":[{"location":[77.707,13.140],"classes":["toll","motorway"]}]},
                 {"distance":6000.0,"duration":350.0,"name":"Terminal Loop",
                  "maneuver":{"type":"continue","modifier":"uturn","location":[77.706,13.198]}}
               ]}]},
              {"distance":31200.0,"duration":2050.0,
               "geometry":{"coordinates":[[77.709,13.020],[77.650,13.120],[77.706,13.198]]},
               "legs":[{"steps":[
                 {"distance":31200.0,"duration":2050.0,"name":"Outer Ring Rd",
                  "maneuver":{"type":"depart","location":[77.709,13.020]}}
               ]}]},
              {"distance":35400.0,"duration":2200.0,
               "geometry":{"coordinates":[[77.709,13.020],[77.740,13.120],[77.706,13.198]]},
               "legs":[{"steps":[
                 {"distance":35400.0,"duration":2200.0,"name":"Budigere Rd",
                  "maneuver":{"type":"depart","location":[77.709,13.020]}}
               ]}]}
            ]}
        """.trimIndent()

        val routes = OnlineRoadIntelligenceClient.parseOsrmRoutes(osrm)
        assertEquals(3, routes.size)
        assertEquals(4, routes[0].maneuvers.size)
        assertTrue(routes[0].maneuvers[1].instruction.contains("exit 2"))
        assertTrue(routes[0].maneuvers[2].instruction.contains("Take exit left"))
        assertTrue(routes[0].maneuvers[3].instruction.contains("U-turn"))
        assertEquals("T", RoadLimiterType.TOLL_BOOTH.mapSymbol)
        assertEquals("C", RoadLimiterType.SPEED_CAMERA.mapSymbol)
        assertEquals("B", RoadLimiterType.SPEED_BUMP.mapSymbol)

        val dest = PaceDestination("BLR Airport", "Bengaluru", 13.198, 77.706, "IN")
        val analyzed = routes.map { r ->
            RoadTimingAnalyzer.analyze(
                originName = "Old Madras Rd",
                originLat = 13.020,
                originLon = 77.709,
                originIsLiveGps = true,
                originCountryCode = "IN",
                destination = dest,
                osrmDistanceM = r.distanceM,
                osrmDurationSec = r.durationSec,
                rawPolyline = r.polyline,
                steps = r.steps,
                maneuvers = r.maneuvers,
                osmWays = emptyList(),
                rawLimiters = r.osrmLimiters,
                safetyBufferSeconds = 60,
            )
        }
        val labeled = RoadTimingAnalyzer.labelRouteOptions(analyzed)
        assertEquals("Fastest", labeled[0].routeLabel)
        assertEquals("Shortest", labeled[1].routeLabel)
        assertEquals("Alt 3", labeled[2].routeLabel)
        assertTrue(labeled[0].coloredSegments.isNotEmpty())
        assertTrue(labeled[0].nationalRuleCoveragePct > 0)

        // Verify live navigation progress on-route vs off-route (> 450 m)
        val onRouteProg = RoadTimingAnalyzer.computeLiveNavProgress(13.050, 77.7085, 80.0, labeled[0])
        assertFalse(onRouteProg.isOffRoute)
        assertTrue(onRouteProg.alongRouteKm > 1.0)
        assertNotNull(onRouteProg.nextTurn)
        assertNotNull(onRouteProg.nextLimiter)
        assertNotNull(onRouteProg.livePaceEtaSec)

        val offRouteProg = RoadTimingAnalyzer.computeLiveNavProgress(13.050, 77.730, 60.0, labeled[0])
        assertTrue(offRouteProg.isOffRoute)
        assertTrue(offRouteProg.lateralOffRouteKm > 0.45)
        assertNull(offRouteProg.livePaceEtaSec)
    }

    @Test
    fun parseNominatimReverse_extractsAreaAndRegionLabels() {
        val json = """
            {"name":"Old Madras Road","type":"trunk",
             "display_name":"Old Madras Road, Puganahalli, Kolar, Karnataka, India",
             "address":{"road":"Old Madras Road","village":"Puganahalli","state_district":"Kolar","state":"Karnataka","country_code":"in"}}
        """.trimIndent()
        val info = OnlineRoadIntelligenceClient.parseNominatimReverse(json, 13.020, 77.709)
        assertEquals("Puganahalli, Kolar", info.areaLabel)
        assertEquals("Karnataka, IN", info.regionLabel)
        assertEquals("IN", info.countryCode)
    }
}
