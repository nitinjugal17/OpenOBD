package com.example.openobd

import com.example.openobd.domain.toll.TollCheckSeverity
import com.example.openobd.domain.toll.TollCorridor
import com.example.openobd.domain.toll.TollCorridorCatalog
import com.example.openobd.domain.toll.TollGatePoint
import com.example.openobd.domain.toll.TollGeoUtils
import com.example.openobd.domain.toll.TollSessionState
import com.example.openobd.domain.toll.TollStorageCodec
import com.example.openobd.domain.toll.TollTimeCheckEngine
import com.example.openobd.domain.toll.TollTrailPoint
import com.example.openobd.domain.toll.TollWaitStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TollTimeCheckEngineTest {

    @Test
    fun builtInCatalog_allCorridorsPassGeometryValidation() {
        assertTrue(TollCorridorCatalog.builtInCorridors.size >= 12)
        TollCorridorCatalog.builtInCorridors.forEach { corridor ->
            assertNull("Corridor ${corridor.id} failed validation: ${corridor.validate()}", corridor.validate())
        }
    }

    @Test
    fun haversine_yamunaJewarToMathuraIsRealistic() {
        val yamuna = TollCorridorCatalog.findById("in-yamuna-jewar-mathura")!!
        val straight = TollGeoUtils.haversineKm(
            yamuna.gateA.lat, yamuna.gateA.lon,
            yamuna.gateB.lat, yamuna.gateB.lon,
        )
        assertTrue("Expected ~68-71 km straight line, got $straight", straight in 65.0..73.0)
    }

    @Test
    fun parseGoogleMapsCoordinates_supportsAllCommonFormats() {
        val plain = TollGeoUtils.parseGoogleMapsCoordinates("28.0978, 77.6195")!!
        assertEquals(28.0978, plain.first, 0.0001)
        assertEquals(77.6195, plain.second, 0.0001)

        val geo = TollGeoUtils.parseGoogleMapsCoordinates("geo:18.8170,73.2856?q=Khalapur")!!
        assertEquals(18.8170, geo.first, 0.0001)
        assertEquals(73.2856, geo.second, 0.0001)

        val atUrl = TollGeoUtils.parseGoogleMapsCoordinates("https://www.google.com/maps/place/Test/@27.4933,77.7815,15z")!!
        assertEquals(27.4933, atUrl.first, 0.0001)
        assertEquals(77.7815, atUrl.second, 0.0001)

        val d3d4 = TollGeoUtils.parseGoogleMapsCoordinates("https://maps.google.com/data=!3d27.2046!4d78.0811")!!
        assertEquals(27.2046, d3d4.first, 0.0001)
        assertEquals(78.0811, d3d4.second, 0.0001)

        val queryUrl = TollGeoUtils.parseGoogleMapsCoordinates("https://www.google.com/maps/search/?api=1&query=22.9718%2C72.6423")!!
        assertEquals(22.9718, queryUrl.first, 0.0001)
        assertEquals(72.6423, queryUrl.second, 0.0001)

        assertNull(TollGeoUtils.parseGoogleMapsCoordinates("not a coordinate"))
        assertNull(TollGeoUtils.parseGoogleMapsCoordinates("95.123, 200.456"))
    }

    @Test
    fun parseGoogleMapsDirectionsPair_extractsBothGates() {
        val url1 = "https://www.google.com/maps/dir/?api=1&origin=28.097800,77.619500&destination=27.493300,77.781500&travelmode=driving"
        val pair1 = TollGeoUtils.parseGoogleMapsDirectionsPair(url1)
        assertNotNull(pair1)
        assertEquals(28.0978, pair1!!.first.first, 0.0001)
        assertEquals(27.4933, pair1.second.first, 0.0001)

        val url2 = "https://www.google.com/maps/dir/18.8170,73.2856/18.7052,73.6819"
        val pair2 = TollGeoUtils.parseGoogleMapsDirectionsPair(url2)
        assertNotNull(pair2)
        assertEquals(18.8170, pair2!!.first.first, 0.0001)
        assertEquals(73.6819, pair2.second.second, 0.0001)
    }

    @Test
    fun computeMetrics_60kmAt100kmhArrivingAt28MinRecommends8MinRest() {
        val corridor = TollCorridor(
            id = "test-60",
            name = "Test 60 km",
            region = "Test",
            highway = "Test Exp",
            gateA = TollGatePoint("Gate A", 28.0, 77.0),
            gateB = TollGatePoint("Gate B", 28.5, 77.0),
            roadDistanceKm = 60.0,
            speedLimitKmh = 100.0,
        )
        val startMs = 1_000_000L
        val session = TollSessionState(
            activeCorridor = corridor,
            isActive = true,
            gateACrossedAtMs = startMs,
            gpsDistanceDrivenKm = 59.0,
            safetyBufferSeconds = 0,
        )
        // Arriving near Gate B after 28 minutes (1680 s); min safe time is 36 min (2160 s)
        val metrics = TollTimeCheckEngine.computeMetrics(
            session = session,
            liveLat = 28.492,
            liveLon = 77.0,
            liveSpeedKmh = 90.0,
            nowMs = startMs + 1_680_000L,
            gpsSpeedKmh = 90.0,
            obdSpeedKmh = 92.0,
            gpsAccuracyM = 6f,
            gpsFixAgeMs = 1_000L,
            gpsProviderSource = "GPS",
        )
        assertEquals(TollWaitStatus.MUST_WAIT_AT_GATE, metrics.status)
        assertEquals(2160.0, metrics.minLegalTravelSec, 0.1)
        assertTrue("Expected wait ~430-480s, got ${metrics.waitBeforeCrossingSec}", metrics.waitBeforeCrossingSec in 420L..480L)
        assertEquals(TollCheckSeverity.PASS, metrics.checks.first { it.id == "gps" }.severity)
        assertEquals(TollCheckSeverity.PASS, metrics.checks.first { it.id == "speed" }.severity)
    }

    @Test
    fun computeMetrics_detectsWrongDirectionWhenHeadingAway() {
        val corridor = TollCorridor(
            id = "test-dir",
            name = "Northbound Test",
            region = "Test",
            highway = "Test Exp",
            gateA = TollGatePoint("South Gate", 28.0, 77.0),
            gateB = TollGatePoint("North Gate", 28.4, 77.0),
            roadDistanceKm = 46.0,
            speedLimitKmh = 100.0,
        )
        val startMs = 2_000_000L
        val session = TollSessionState(
            activeCorridor = corridor,
            isActive = true,
            gateACrossedAtMs = startMs,
            gpsDistanceDrivenKm = 5.0,
            safetyBufferSeconds = 60,
        )
        val metrics = TollTimeCheckEngine.computeMetrics(
            session = session,
            liveLat = 28.05,
            liveLon = 77.0,
            liveSpeedKmh = 80.0,
            nowMs = startMs + 240_000L,
            gpsSpeedKmh = 80.0,
            gpsAccuracyM = 8f,
            gpsFixAgeMs = 500L,
            gpsProviderSource = "GPS",
            liveBearingDeg = 180f, // Driving South while Gate B is North (0 deg)
        )
        assertTrue(metrics.isWrongDirection)
        assertEquals(TollWaitStatus.WRONG_DIRECTION, metrics.status)
        assertEquals(TollCheckSeverity.WARN, metrics.checks.first { it.id == "dir" }.severity)
    }

    @Test
    fun computeMetrics_pastMinTimeIsWindowOpen() {
        val corridor = TollCorridor(
            id = "test-clear",
            name = "Clear Test",
            region = "Test",
            highway = "Test Exp",
            gateA = TollGatePoint("Gate A", 28.0, 77.0),
            gateB = TollGatePoint("Gate B", 28.4, 77.0),
            roadDistanceKm = 46.0,
            speedLimitKmh = 100.0,
        )
        val startMs = 1_000_000L
        val session = TollSessionState(
            activeCorridor = corridor,
            isActive = true,
            gateACrossedAtMs = startMs,
            gpsDistanceDrivenKm = 45.0,
            safetyBufferSeconds = 60,
        )
        // Min safe = 46/100*3600 + 60 = 1716s; test at 1800s
        val metrics = TollTimeCheckEngine.computeMetrics(
            session = session,
            liveLat = 28.395,
            liveLon = 77.0,
            liveSpeedKmh = 60.0,
            nowMs = startMs + 1_800_000L,
        )
        assertEquals(TollWaitStatus.LEGAL_TO_CROSS_NOW, metrics.status)
        assertEquals(0L, metrics.waitIfAtGateNowSec)
    }

    @Test
    fun computeMetrics_flagsSpeedMismatchBetweenGpsAndObd() {
        val corridor = TollCorridorCatalog.defaultCorridor()
        val metrics = TollTimeCheckEngine.computeMetrics(
            session = TollSessionState(activeCorridor = corridor),
            liveLat = corridor.gateA.lat,
            liveLon = corridor.gateA.lon,
            liveSpeedKmh = 100.0,
            gpsSpeedKmh = 100.0,
            obdSpeedKmh = 80.0,
            gpsAccuracyM = 5f,
            gpsFixAgeMs = 1_000L,
            gpsProviderSource = "GPS",
        )
        val speedCheck = metrics.checks.first { it.id == "speed" }
        assertEquals(TollCheckSeverity.WARN, speedCheck.severity)
        assertTrue(speedCheck.detail.contains("20"))
    }

    @Test
    fun corridorValidation_rejectsImpossibleRoadDistanceShorterThanDirectLine() {
        val bad = TollCorridor(
            id = "bad",
            name = "Bad",
            region = "Test",
            highway = "Test",
            gateA = TollGatePoint("A", 28.0, 77.0),
            gateB = TollGatePoint("B", 28.5, 77.0), // ~55.6 km direct
            roadDistanceKm = 10.0,
            speedLimitKmh = 100.0,
        )
        assertNotNull(bad.validate())
    }

    @Test
    fun corridorReverse_swapsGatesAndTogglesId() {
        val base = TollCorridorCatalog.defaultCorridor()
        val rev = base.reverse()
        assertEquals(base.gateA, rev.gateB)
        assertEquals(base.gateB, rev.gateA)
        assertTrue(rev.id.endsWith("-rev"))
        val back = rev.reverse()
        assertEquals(base.id, back.id)
        assertFalse(back.name.endsWith("(Return)"))
    }

    @Test
    fun storageCodec_roundTripsSessionAndCustomCorridors() {
        val custom = TollCorridor(
            id = "custom-1",
            name = "My Express",
            region = "Custom",
            highway = "NH-48",
            gateA = TollGatePoint("Entry", 19.0, 73.0),
            gateB = TollGatePoint("Exit", 19.4, 73.0),
            roadDistanceKm = 48.5,
            speedLimitKmh = 90.0,
            isCustom = true,
        )
        val session = TollSessionState(
            activeCorridor = custom,
            isActive = true,
            gateACrossedAtMs = 123_456L,
            gpsDistanceDrivenKm = 12.4,
            safetyBufferSeconds = 120,
            totalPausedSec = 45.0,
            sampleCount = 33,
            autoCrossGateA = true,
            trailPoints = listOf(TollTrailPoint(19.1, 73.0, 88.0, 124_000L)),
        )
        val decodedSession = TollStorageCodec.decodeSession(TollStorageCodec.encodeSession(session))
        assertEquals(session.activeCorridor.id, decodedSession.activeCorridor.id)
        assertEquals(session.gpsDistanceDrivenKm, decodedSession.gpsDistanceDrivenKm, 0.001)
        assertEquals(1, decodedSession.trailPoints.size)
        assertEquals(45.0, decodedSession.totalPausedSec, 0.001)

        val decodedList = TollStorageCodec.decodeCorridors(TollStorageCodec.encodeCorridors(listOf(custom)))
        assertEquals(1, decodedList.size)
        assertEquals("My Express", decodedList.first().name)
    }
}
