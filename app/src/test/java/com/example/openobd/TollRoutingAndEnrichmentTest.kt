package com.example.openobd

import com.example.openobd.data.location.OnlineRoadIntelligenceClient
import com.example.openobd.domain.deargormint.DearGormintBillingEngine
import com.example.openobd.domain.deargormint.DearGormintEmailComposer
import com.example.openobd.domain.deargormint.DearGormintJoltSpot
import com.example.openobd.domain.deargormint.DearGormintRates
import com.example.openobd.domain.deargormint.DearGormintTollEnricher
import com.example.openobd.domain.deargormint.IndianRoadAuthorityResolver
import com.example.openobd.domain.deargormint.JoltSeverity
import com.example.openobd.domain.toll.PaceDestination
import com.example.openobd.domain.toll.RawOsmWay
import com.example.openobd.domain.toll.RawRouteStep
import com.example.openobd.domain.toll.RoadLimiterItem
import com.example.openobd.domain.toll.RoadLimiterType
import com.example.openobd.domain.toll.RoadTimingAnalyzer
import com.example.openobd.domain.toll.RouteLatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TollRoutingAndEnrichmentTest {

    private fun loadBundledResolver(): IndianRoadAuthorityResolver {
        val candidates = listOf(
            File("src/main/assets/deargormint/authorities.json"),
            File("app/src/main/assets/deargormint/authorities.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Bundled authorities.json not found")
        return IndianRoadAuthorityResolver(file.readText())
    }

    private fun sampleRoute(
        roadName: String,
        highway: String,
        distanceM: Double,
        durationSec: Double,
        limiters: List<RoadLimiterItem> = emptyList(),
        poly: List<RouteLatLon> = listOf(
            RouteLatLon(28.4426, 77.5250),
            RouteLatLon(28.0978, 77.6195), // Jewar Toll Plaza (catalog!)
            RouteLatLon(27.4933, 77.7815), // Mathura Toll Plaza (catalog!)
        ),
    ) = RoadTimingAnalyzer.analyze(
        originName = "Greater Noida",
        originLat = poly.first().lat,
        originLon = poly.first().lon,
        originIsLiveGps = true,
        originCountryCode = "IN",
        destination = PaceDestination("Mathura", lat = poly.last().lat, lon = poly.last().lon, countryCode = "IN"),
        osrmDistanceM = distanceM,
        osrmDurationSec = durationSec,
        rawPolyline = poly,
        steps = listOf(
            RawRouteStep(
                roadName = roadName,
                distanceM = distanceM,
                durationSec = durationSec,
                startLat = poly.first().lat,
                startLon = poly.first().lon,
                highwayHint = highway,
            ),
        ),
        osmWays = listOf(
            RawOsmWay(
                id = 1L,
                name = roadName,
                highway = highway,
                maxSpeedRaw = if (highway == "motorway") "100" else "60",
                lanes = if (highway == "motorway") 6 else 2,
            ),
        ),
        rawLimiters = limiters,
        safetyBufferSeconds = 120,
    )

    @Test
    fun labelRouteOptions_alwaysSelectsFastestFirst_andHonorsPreferTollRoads() {
        val shortNoToll = sampleRoute(
            roadName = "State Road",
            highway = "primary",
            distanceM = 110_000.0,
            durationSec = 9_000.0, // slower (2h30m)
            poly = listOf(RouteLatLon(12.90, 77.50), RouteLatLon(13.50, 77.60)),
        )
        val fastWithToll = sampleRoute(
            roadName = "Yamuna Expressway",
            highway = "motorway",
            distanceM = 125_000.0,
            durationSec = 5_400.0, // faster (1h30m)
        )

        // Default mode MUST put fastest route at index 0 even if OSRM returned shortest first
        val defaultSorted = RoadTimingAnalyzer.labelRouteOptions(
            listOf(shortNoToll, fastWithToll),
            preferTollRoads = false,
        )
        assertEquals("Fastest", defaultSorted[0].routeLabel)
        assertTrue(defaultSorted[0].hasTollRoad)
        assertTrue(defaultSorted[0].tollSavingsMinutes > 20)
        assertEquals("Shortest", defaultSorted[1].routeLabel)

        // Toll-only mode prefers toll/expressway route even when a non-toll shortcut is slightly faster
        val fasterNonToll = sampleRoute(
            roadName = "Bypass Road",
            highway = "primary",
            distanceM = 100_000.0,
            durationSec = 4_800.0,
            poly = listOf(RouteLatLon(12.90, 77.50), RouteLatLon(13.50, 77.60)),
        )
        val tollSorted = RoadTimingAnalyzer.labelRouteOptions(
            listOf(fasterNonToll, fastWithToll),
            preferTollRoads = true,
        )
        assertTrue(tollSorted[0].hasTollRoad)
        assertEquals("Toll Fastest", tollSorted[0].routeLabel)
        assertFalse(tollSorted[1].hasTollRoad)
    }

    @Test
    fun analyze_mergesAndDeduplicatesOsmOsrmAndCatalogTollPlazas() {
        val osrmUnnamedToll = RoadLimiterItem(
            id = "osrm-toll-1",
            type = RoadLimiterType.TOLL_BOOTH,
            label = "Toll booth",
            lat = 28.0982, // ~50 m from Jewar Toll Plaza (28.0978, 77.6195)
            lon = 77.6196,
            source = "OSRM",
        )
        val osmNamedJewar = RoadLimiterItem(
            id = "osm-jewar",
            type = RoadLimiterType.TOLL_BOOTH,
            label = "Jewar Toll Plaza",
            lat = 28.0979,
            lon = 77.6195,
            operator = "Yamuna Expressway Industrial Dev Authority",
            feeTag = "yes",
            fastagTag = "yes",
            lanes = 16,
            source = "OSM",
        )
        val analysis = sampleRoute(
            roadName = "Yamuna Expressway",
            highway = "motorway",
            distanceM = 108_000.0,
            durationSec = 4_200.0,
            limiters = listOf(osrmUnnamedToll, osmNamedJewar),
        )

        assertTrue(analysis.hasTollRoad)
        assertTrue(analysis.expresswayCoveragePct >= 90)
        // Greater Noida Zero Point (CATALOG) + Jewar (3-way deduped, rich OSM wins!) + Mathura (CATALOG) = 3 plazas, NOT 5!
        assertEquals(3, analysis.tollGates.size)
        val zeroPt = analysis.tollGates[0]
        assertEquals(1, zeroPt.index)
        assertTrue(zeroPt.name.contains("Zero Point", ignoreCase = true))
        assertEquals("CATALOG", zeroPt.source)

        val jewar = analysis.tollGates[1]
        assertEquals(2, jewar.index)
        assertTrue(jewar.name.contains("Jewar", ignoreCase = true))
        assertEquals("OSM", jewar.source)
        assertEquals("yes", jewar.fastagTag)
        assertEquals(16, jewar.lanes)

        val mathura = analysis.tollGates[2]
        assertEquals(3, mathura.index)
        assertTrue(mathura.name.contains("Mathura", ignoreCase = true))
        assertEquals("CATALOG", mathura.source)
    }

    @Test
    fun computeLiveNavProgress_tracksPassedAndNextTollGateWithEta() {
        val analysis = sampleRoute(
            roadName = "Yamuna Expressway",
            highway = "motorway",
            distanceM = 108_000.0,
            durationSec = 4_200.0,
        )
        // Driver has passed Zero Point (km 0) & Jewar (28.0978, 77.6195) and is cruising toward Mathura (27.4933, 77.7815)
        val progress = RoadTimingAnalyzer.computeLiveNavProgress(
            lat = 27.80,
            lon = 77.70,
            liveSpeedKmh = 90.0,
            analysis = analysis,
        )
        assertEquals(2, progress.passedTollCount)
        assertNotNull(progress.lastPassedTollGate)
        assertTrue(progress.lastPassedTollGate?.name.orEmpty().contains("Jewar", ignoreCase = true))
        assertNotNull(progress.nextTollGate)
        assertTrue(progress.nextTollGate?.name.orEmpty().contains("Mathura", ignoreCase = true))
        assertTrue((progress.distanceToNextTollKm ?: 0.0) > 10.0)
        assertTrue((progress.nextTollEtaMin ?: 0) >= 10)
    }

    @Test
    fun dearGormintTollEnricher_attachesNhaiAndComputesSectionBumpBill() {
        val resolver = loadBundledResolver()
        val raw = sampleRoute(
            roadName = "NH48",
            highway = "motorway",
            distanceM = 108_000.0,
            durationSec = 4_200.0,
        )
        val enriched = DearGormintTollEnricher.enrichTollGates(
            gates = raw.tollGates,
            resolver = resolver,
            fallbackHighwayClass = "motorway",
            fallbackArea = "Jewar",
            fallbackRegion = "Uttar Pradesh, IN",
        )
        assertEquals(3, enriched.size)
        val first = enriched[0]
        assertTrue(first.authorityName.contains("NHAI"))
        assertEquals("1033", first.authorityPhone)
        assertEquals("rajmargyatra@nhai.org", first.authorityEmail)
        assertTrue(first.legalBasis.contains("National Highways Act", ignoreCase = true))

        val spots = listOf(
            // Between Zero Point (gates[0]) and Jewar (gates[1]) -> 1 Major = 50 + 250 surcharge = Rs 300
            DearGormintJoltSpot(1000L, 28.25, 77.57, JoltSeverity.MAJOR, 0.8f, 80.0, "NH48", "Expansion joint"),
            // Between Jewar (gates[1]) and Mathura (gates[2]) -> 2 Minor = Rs 20
            DearGormintJoltSpot(2000L, 27.80, 77.70, JoltSeverity.MINOR, 0.45f, 85.0, "NH48", "Patch"),
            DearGormintJoltSpot(3000L, 27.79, 77.71, JoltSeverity.MINOR, 0.48f, 84.0, "NH48", "Ripple"),
        )
        val stats = DearGormintTollEnricher.computeSectionBumpStats(enriched, spots)
        assertEquals(null, stats[enriched[0].id])
        assertEquals(1, stats[enriched[1].id]?.first)
        assertEquals(DearGormintRates.MAJOR_RS + DearGormintRates.BAD_STRETCH_SURCHARGE_RS, stats[enriched[1].id]?.second)
        assertEquals(2, stats[enriched[2].id]?.first)
        assertEquals(2 * DearGormintRates.MINOR_RS, stats[enriched[2].id]?.second)

        val authority = resolver.resolve("NH48", "trunk", "Jewar", "Uttar Pradesh, IN")
        val invoice = DearGormintBillingEngine.computeInvoice(
            spots = spots,
            distanceKm = 70.0,
            roadName = "NH48",
            areaLabel = "Jewar",
            authority = authority,
        ).copy(tollCorridorSummary = "Jewar Toll Plaza → Mathura Toll Plaza (NHAI 1033)")
        val body = DearGormintEmailComposer.buildBody(invoice)
        assertTrue(body.contains("Jewar Toll Plaza → Mathura Toll Plaza (NHAI 1033)"))
    }

    @Test
    fun parseOverpassElements_extractsTollOperatorFeeFastagAndLanes() {
        val json = """
            {
              "elements": [
                {
                  "type": "node",
                  "id": 99001,
                  "lat": 12.9123,
                  "lon": 79.1345,
                  "tags": {
                    "barrier": "toll_booth",
                    "name": "Pallikonda Toll Plaza",
                    "operator": "NHAI",
                    "fee": "yes",
                    "payment:fastag": "yes",
                    "lanes": "12"
                  }
                }
              ]
            }
        """.trimIndent()
        val (_, limiters) = OnlineRoadIntelligenceClient.parseOverpassElements(json)
        assertEquals(1, limiters.size)
        val toll = limiters.first()
        assertEquals(RoadLimiterType.TOLL_BOOTH, toll.type)
        assertEquals("Pallikonda Toll Plaza", toll.label)
        assertEquals("NHAI", toll.operator)
        assertEquals("yes", toll.feeTag)
        assertEquals("yes", toll.fastagTag)
        assertEquals(12, toll.lanes)
        assertEquals("OSM", toll.source)
    }

    @Test
    fun analyze_deduplicatesOppositeDirectionSameNameTollBoothsWithin1500m() {
        val poly = listOf(RouteLatLon(12.8800, 77.6400), RouteLatLon(12.7800, 77.7400))
        // Exactly on the route diagonal (~0.93 km apart, simulating opposite-direction booths of the same plaza)
        val inbound = RoadLimiterItem("osm-ec-1", RoadLimiterType.TOLL_BOOTH, "Elevated Section/ Electronic City", 12.8450, 77.6750, source = "OSM", operator = "BETL")
        val outbound = RoadLimiterItem("osm-ec-2", RoadLimiterType.TOLL_BOOTH, "Elevated Section/ Electronic City", 12.8390, 77.6810, source = "OSM")
        val analysis = RoadTimingAnalyzer.analyze(
            originName = "Bengaluru",
            originLat = poly.first().lat,
            originLon = poly.first().lon,
            originIsLiveGps = true,
            originCountryCode = "IN",
            destination = PaceDestination("Hosur", lat = poly.last().lat, lon = poly.last().lon, countryCode = "IN"),
            osrmDistanceM = 16_000.0,
            osrmDurationSec = 1_200.0,
            rawPolyline = poly,
            steps = listOf(RawRouteStep("NH44", 16_000.0, 1_200.0, poly.first().lat, poly.first().lon, "trunk")),
            osmWays = emptyList(),
            rawLimiters = listOf(inbound, outbound),
            safetyBufferSeconds = 60,
        )
        assertEquals(1, analysis.tollGates.size)
        assertEquals("BETL", analysis.tollGates.first().operator)
    }

    @Test
    fun buildRouteTollBboxQuery_coversLongIntercityRoutesOver220Km_withCoords() {
        val query = OnlineRoadIntelligenceClient.buildRouteTollBboxQuery(
            listOf(RouteLatLon(12.88, 77.64), RouteLatLon(13.08, 80.27)),
        )
        assertTrue(query.contains("[barrier=toll_booth]"))
        assertTrue(query.contains("out 200;"))
        assertFalse(query.contains("out tags"))
    }
}
