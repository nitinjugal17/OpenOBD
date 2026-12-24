package com.example.openobd

import android.view.Surface
import com.example.openobd.domain.gforce.DrivingManeuver
import com.example.openobd.domain.gforce.GForceFilterMode
import com.example.openobd.domain.gforce.GForceMountMode
import com.example.openobd.domain.gforce.GForceProcessor
import com.example.openobd.domain.gforce.GForceSensorReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GForceProcessorTest {

    @Test
    fun mapToVehicleG_handlesDisplayRotationsAndDashMount() {
        val g = GForceProcessor.GRAVITY_MPS2

        val (lat0, lon0) = GForceProcessor.mapToVehicleG(g * 0.5f, g * 0.8f, 0f, Surface.ROTATION_0, GForceMountMode.FLAT)
        assertEquals(0.5f, lat0, 0.001f)
        assertEquals(0.8f, lon0, 0.001f)

        val (lat90, lon90) = GForceProcessor.mapToVehicleG(g * 0.5f, g * 0.8f, 0f, Surface.ROTATION_90, GForceMountMode.FLAT)
        assertEquals(0.8f, lat90, 0.001f)
        assertEquals(-0.5f, lon90, 0.001f)

        val (lat180, lon180) = GForceProcessor.mapToVehicleG(g * 0.5f, g * 0.8f, 0f, Surface.ROTATION_180, GForceMountMode.FLAT)
        assertEquals(-0.5f, lat180, 0.001f)
        assertEquals(-0.8f, lon180, 0.001f)

        val (lat270, lon270) = GForceProcessor.mapToVehicleG(g * 0.5f, g * 0.8f, 0f, Surface.ROTATION_270, GForceMountMode.FLAT)
        assertEquals(-0.8f, lat270, 0.001f)
        assertEquals(0.5f, lon270, 0.001f)

        // Dash upright uses -az for forward longitudinal accel
        val (latDash, lonDash) = GForceProcessor.mapToVehicleG(g * 0.3f, 0f, -g * 0.6f, Surface.ROTATION_0, GForceMountMode.DASH_UPRIGHT)
        assertEquals(0.3f, latDash, 0.001f)
        assertEquals(0.6f, lonDash, 0.001f)
    }

    @Test
    fun calibrationZeroesRestingMountOffset() {
        val processor = GForceProcessor()
        processor.setFilterMode(GForceFilterMode.RAW)
        val g = GForceProcessor.GRAVITY_MPS2

        // Resting mount has static bias (+0.2G lat, -0.3G long)
        processor.processHardwareReading(
            GForceSensorReading(
                axMps2 = g * 0.2f,
                ayMps2 = -g * 0.3f,
                azMps2 = 0f,
                displayRotation = Surface.ROTATION_0,
                sensorName = "Test",
                usesLinearAccel = true,
                sampleRateHz = 50f,
                timestampMs = 1_000L,
            )
        )
        val cal = processor.calibrateZero()
        assertTrue(cal.isCalibrated)

        // Same resting reading now reads ~0 G
        val zeroed = processor.processHardwareReading(
            GForceSensorReading(
                axMps2 = g * 0.2f,
                ayMps2 = -g * 0.3f,
                azMps2 = 0f,
                displayRotation = Surface.ROTATION_0,
                sensorName = "Test",
                usesLinearAccel = true,
                sampleRateHz = 50f,
                timestampMs = 1_020L,
            )
        )
        assertEquals(0f, zeroed.lateralG, 0.02f)
        assertEquals(0f, zeroed.longitudinalG, 0.02f)
    }

    @Test
    fun peaksTrackAllFourQuadrantsAndResetCleanly() {
        val processor = GForceProcessor(maxTrailPoints = 5, maxWaveformPoints = 8)
        processor.setFilterMode(GForceFilterMode.RAW)

        // Feed repeated samples to converge low-pass filter
        repeat(10) { i -> processor.ingestCalibratedG(-0.9f, 0.0f, 100L * i) }
        repeat(10) { i -> processor.ingestCalibratedG(0.8f, 0.0f, 1000L + 100L * i) }
        repeat(10) { i -> processor.ingestCalibratedG(0.0f, -1.1f, 2000L + 100L * i) }
        repeat(10) { i -> processor.ingestCalibratedG(0.0f, 0.7f, 3000L + 100L * i) }

        val peaks = processor.getPeaks()
        assertTrue(peaks.maxLeftG > 0.85f)
        assertTrue(peaks.maxRightG > 0.75f)
        assertTrue(peaks.maxBrakeG > 1.05f)
        assertTrue(peaks.maxAccelG > 0.65f)
        assertTrue(peaks.maxCombinedG > 1.05f)
        assertEquals(5, processor.trailSnapshot().size)
        assertEquals(8, processor.waveformSnapshot().size)

        processor.resetPeaks()
        assertEquals(0f, processor.getPeaks().maxCombinedG, 0.001f)
        assertTrue(processor.trailSnapshot().isEmpty())
        assertTrue(processor.waveformSnapshot().isEmpty())
    }

    @Test
    fun classifyManeuverIdentifiesCorneringBrakingAndCombinedLoads() {
        assertEquals(DrivingManeuver.CRUISE, GForceProcessor.classifyManeuver(0.02f, -0.03f))
        assertEquals(DrivingManeuver.HARD_BRAKE, GForceProcessor.classifyManeuver(0.0f, -0.75f))
        assertEquals(DrivingManeuver.LAUNCH_ACCEL, GForceProcessor.classifyManeuver(0.0f, 0.55f))
        assertEquals(DrivingManeuver.CORNER_LEFT, GForceProcessor.classifyManeuver(-0.65f, 0.02f))
        assertEquals(DrivingManeuver.CORNER_RIGHT, GForceProcessor.classifyManeuver(0.65f, 0.05f))
        assertEquals(DrivingManeuver.TRAIL_BRAKE_LEFT, GForceProcessor.classifyManeuver(-0.55f, -0.45f))
        assertEquals(DrivingManeuver.POWER_EXIT_RIGHT, GForceProcessor.classifyManeuver(0.50f, 0.40f))
    }
}
