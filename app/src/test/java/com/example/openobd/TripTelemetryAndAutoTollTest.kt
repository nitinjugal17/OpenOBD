package com.example.openobd

import com.example.openobd.domain.export.TripDataExporter
import com.example.openobd.domain.toll.AutoTollMatcher
import com.example.openobd.domain.toll.BumpSensitivity
import com.example.openobd.domain.toll.DetectedTollCrossing
import com.example.openobd.domain.toll.GpsFixFilter
import com.example.openobd.domain.toll.MotionEventDetector
import com.example.openobd.domain.toll.RecordedGpsPoint
import com.example.openobd.domain.toll.RecordedMotionEvent
import com.example.openobd.domain.toll.RoadEventSeverity
import com.example.openobd.domain.toll.RoadEventType
import com.example.openobd.domain.toll.TollToTollLeg
import com.example.openobd.domain.toll.TripExportFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripTelemetryAndAutoTollTest {

    @Test
    fun gpsFixFilter_rejectsWeakAccuracyNonMonotonicAndTeleportJumps() {
        val okFirst = GpsFixFilter.evaluate(null, null, null, 12.97, 79.07, 1_000L, 6f)
        assertTrue(okFirst.accepted)
        assertEquals(0.0, okFirst.deltaKm, 0.0001)

        val okMove = GpsFixFilter.evaluate(12.97, 79.07, 1_000L, 12.9702, 79.0700, 2_000L, 8f)
        assertTrue(okMove.accepted)
        assertTrue(okMove.deltaKm > 0.01)

        assertFalse(GpsFixFilter.evaluate(12.97, 79.07, 1_000L, 12.97, 79.07, 2_000L, 120f).accepted)
        assertFalse(GpsFixFilter.evaluate(12.97, 79.07, 5_000L, 12.97, 79.07, 4_000L, 5f).accepted)
        assertFalse(GpsFixFilter.evaluate(12.97, 79.07, 1_000L, 13.05, 79.07, 2_000L, 5f).accepted) // ~8.9 km in 1 s!
        assertFalse(GpsFixFilter.evaluate(null, null, null, 99.0, 79.07, 1_000L, 5f).accepted)
    }

    @Test
    fun motionEventDetector_classifiesBumpsRashSwerveAndSuppressesDeskHandling() {
        val det = MotionEventDetector(BumpSensitivity.NORMAL)

        // Desk handling (< 3 km/h) must NOT trigger harsh brake/accel/corner
        val desk = det.evaluate(
            timestampMs = 1_000L, latG = 0.7f, longG = -0.8f, vertG = 0.2f,
            gyroXDegS = 0f, gyroYDegS = 0f, gyroZDegS = 50f, hasGyro = true,
            speedKmh = 0.0, lat = 12.97, lon = 79.07, roadName = "NH75", speedLimitKmh = 80.0, tollLegId = "leg-1",
        )
        assertTrue(desk.isEmpty())

        // Strong vertical tap (>= 0.85g) still verifies bump detection even stationary
        val bumpTap = det.evaluate(
            timestampMs = 2_000L, latG = 0.0f, longG = 0.0f, vertG = 1.05f,
            gyroXDegS = 0f, gyroYDegS = 0f, gyroZDegS = 0f, hasGyro = true,
            speedKmh = 0.0, lat = 12.97, lon = 79.07, roadName = "NH75", speedLimitKmh = 80.0, tollLegId = "leg-1",
        )
        assertEquals(1, bumpTap.size)
        assertEquals(RoadEventType.BUMP, bumpTap.first().type)
        assertEquals(RoadEventSeverity.SEVERE, bumpTap.first().severity)

        // Cooldown prevents duplicate bump within 1.2s
        val bumpDup = det.evaluate(
            timestampMs = 2_500L, latG = 0.0f, longG = 0.0f, vertG = 0.9f,
            gyroXDegS = 0f, gyroYDegS = 0f, gyroZDegS = 0f, hasGyro = true,
            speedKmh = 60.0, lat = 12.97, lon = 79.07, roadName = "NH75", speedLimitKmh = 80.0, tollLegId = "leg-1",
        )
        assertTrue(bumpDup.isEmpty())

        // Moving harsh brake + sharp corner + overspeed
        val moving = det.evaluate(
            timestampMs = 5_000L, latG = 0.50f, longG = -0.55f, vertG = 0.1f,
            gyroXDegS = 0f, gyroYDegS = 0f, gyroZDegS = 42f, hasGyro = true,
            speedKmh = 102.0, lat = 12.97, lon = 79.07, roadName = "NH75", speedLimitKmh = 80.0, tollLegId = "leg-1",
        )
        assertTrue(moving.any { it.type == RoadEventType.HARSH_BRAKE && it.severity == RoadEventSeverity.MODERATE })
        assertTrue(moving.any { it.type == RoadEventType.HARSH_CORNER })
        assertTrue(moving.any { it.type == RoadEventType.OVERSPEED })

        // Gyro yaw-rate sign reversal triggers SWERVE
        val swerve = det.evaluate(
            timestampMs = 5_600L, latG = -0.25f, longG = 0.0f, vertG = 0.05f,
            gyroXDegS = 0f, gyroYDegS = 0f, gyroZDegS = -40f, hasGyro = true,
            speedKmh = 70.0, lat = 12.97, lon = 79.07, roadName = "NH75", speedLimitKmh = 80.0, tollLegId = "leg-1",
        )
        assertTrue(swerve.any { it.type == RoadEventType.SWERVE })
    }

    @Test
    fun autoTollMatcher_ranksAheadOnlyDetectsWithHysteresisAndCalculatesLegVerdict() {
        val candidates = listOf(
            AutoTollMatcher.TollGateCandidate("behind", "Behind Plaza", "NH75", 12.9700, 79.0000, "OSM"), // west (behind)
            AutoTollMatcher.TollGateCandidate("ahead-far", "Kolar Plaza", "NH75", 12.9700, 79.3500, "OSM"), // east ~30 km
            AutoTollMatcher.TollGateCandidate("ahead-near", "Pallikonda Plaza", "NH75", 12.9700, 79.1600, "OSM"), // east ~10 km
        )
        // Driving east (90 deg) at 80 km/h
        val ranked = AutoTollMatcher.rankUpcomingTolls(12.9700, 79.0700, 90f, 80.0, "NH75", candidates)
        assertEquals(2, ranked.size)
        assertEquals("Pallikonda Plaza", ranked[0].name)
        assertEquals("Kolar Plaza", ranked[1].name)

        // Crossing hysteresis: enter at 0m, lock blocks duplicate while standing, exit > 280m re-arms
        val locked = mutableSetOf<String>()
        val first = AutoTollMatcher.detectCrossing(12.9700, 79.1600, 90f, 100_000L, "NH75", candidates, locked, 0L)
        assertNotNull(first)
        assertEquals("Pallikonda Plaza", first!!.tollName)

        // Still inside toll queue -> must NOT fire duplicate crossing
        assertNull(AutoTollMatcher.detectCrossing(12.9701, 79.1601, 90f, 200_000L, "NH75", candidates, locked, 100_000L))

        // Move > 400 m past plaza -> re-arms lock!
        assertNull(AutoTollMatcher.detectCrossing(12.9700, 79.1650, 90f, 220_000L, "NH75", candidates, locked, 100_000L))
        assertFalse("ahead-near" in locked)

        // Active leg timing verdict
        val timingFast = AutoTollMatcher.computeActiveLegTiming(
            lastCrossing = first,
            upcomingToll = ranked[1].copy(distanceKm = 2.0),
            drivenLegDistKm = 20.0,
            speedLimitKmh = 80.0,
            safetyBufferSec = 60,
            nowMs = 100_000L + 600_000L, // 10 min for 20 km -> 120 km/h avg!
        )
        assertEquals("REST BEFORE TOLL", timingFast.verdict)
        assertTrue(timingFast.waitSec > 60L)
    }

    @Test
    fun tripDataExporter_outputsValidJsonCsvAndGpxWithEscaping() {
        val gps = listOf(
            RecordedGpsPoint(1_700_000_000_000L, 12.9700, 79.0700, 82.5, 90f, 220.0, 4.5f, "GPS", false, "NH75, East", 80.0, "leg-1"),
        )
        val events = listOf(
            RecordedMotionEvent("ev-1", 1_700_000_005_000L, RoadEventType.BUMP, RoadEventSeverity.MODERATE, 12.9710, 79.0720, 78.0, 0.78f, 0.1f, -0.05f, 0.78f, 1.2f, -3.4f, 0.5f, "NH75 & Link", "leg-1", "0.78g vertical jolt"),
        )
        val crossings = listOf(
            DetectedTollCrossing("tx-1", "Pallikonda \"North\" Plaza", "NH75", 12.9700, 79.1600, 1_700_000_000_000L, 90f, false, "OSM_AUTO"),
        )
        val legs = listOf(
            TollToTollLeg("leg-1", "Vellore, A", 1_700_000_000_000L, 12.97, 79.07, "Pallikonda, B", 1_700_000_600_000L, 12.97, 79.16, "NH75", 10.2, 600, 61.2, 85.0, 3, 2, 1, 0, 1, 1, 0, 0, 0, 0, 94, 80.0, true),
        )

        val json = TripDataExporter.format(TripExportFormat.FULL_JSON, gps, events, crossings, legs, 1_700_000_000_000L, 10.2, 2, 0.78f, 94)
        assertTrue(json.contains("\"openobd_trip_gps_gyro_toll_telemetry\""))
        assertTrue(json.contains("\"bumpCount\": 1"))
        assertTrue(json.contains("\"smoothnessScore\": 94"))

        val gpsCsv = TripDataExporter.format(TripExportFormat.GPS_CSV, gps, events, crossings, legs)
        assertTrue(gpsCsv.contains("\"NH75, East\""))

        val evCsv = TripDataExporter.format(TripExportFormat.EVENTS_CSV, gps, events, crossings, legs)
        assertTrue(evCsv.contains("gyro_z_dps"))
        assertTrue(evCsv.contains("BUMP"))

        val legCsv = TripDataExporter.format(TripExportFormat.TOLL_LEGS_CSV, gps, events, crossings, legs)
        assertTrue(legCsv.contains("\"Vellore, A\""))

        val gpx = TripDataExporter.format(TripExportFormat.GPX, gps, events, crossings, legs)
        assertTrue(gpx.contains("<wpt"))
        assertTrue(gpx.contains("<trkpt"))
        assertTrue(gpx.contains("&quot;North&quot;"))
        assertTrue(gpx.contains("</gpx>"))
    }
}
