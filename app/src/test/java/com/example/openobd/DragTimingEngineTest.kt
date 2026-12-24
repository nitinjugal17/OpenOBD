package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.drag.DragRunState
import com.example.openobd.domain.drag.DragTimingEngine
import com.example.openobd.domain.drag.GpsSpeedFix
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.drag.SpeedSourceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DragTimingEngineTest {

    @Test
    fun fullQuarterMileRunInterpolatesSplitsAndLogsTelemetry() {
        val engine = DragTimingEngine()
        engine.setSourceMode(SpeedSourceMode.OBD_ONLY)
        engine.setUseRollout(false)
        engine.arm(simulated = false, currentSpeedKmh = 0.0)
        assertEquals(DragRunState.STAGING, engine.current().state)

        // Constant acceleration of 5.0 m/s^2 (18 km/h per second)
        // Expected: 60 km/h (16.67 m/s) @ 3.33s, 100 km/h (27.78 m/s) @ 5.56s
        // Expected: 60 ft (18.288 m) @ sqrt(2*18.288/5) ≈ 2.70s
        // Expected: 1/8 mi (201.168 m) @ sqrt(2*201.168/5) ≈ 8.97s
        // Expected: 1/4 mi (402.336 m) @ sqrt(2*402.336/5) ≈ 12.69s
        var tMs = 1_000L
        for (i in 1..200) {
            tMs += 100L
            val tSec = i * 0.1
            val speedKmh = 5.0 * tSec * 3.6
            val snap = VehicleHealthSnapshot(
                timestampMs = tMs,
                speedKmh = speedKmh,
                rpm = 2000.0 + (i * 25.0),
                throttlePercent = 100.0,
            )
            val state = engine.ingest(tMs, snap, null)
            if (state.state == DragRunState.FINISHED) break
        }

        val done = engine.current()
        assertEquals(DragRunState.FINISHED, done.state)
        assertNotNull(done.splits.zeroTo60KmhSec)
        assertNotNull(done.splits.zeroTo100KmhSec)
        assertNotNull(done.splits.zeroTo60MphSec)
        assertNotNull(done.splits.sixtyFtSec)
        assertNotNull(done.splits.eighthMileSec)
        assertNotNull(done.splits.quarterMileSec)
        assertNotNull(done.splits.quarterMileTrapKmh)
        assertEquals(3.33, done.splits.zeroTo60KmhSec!!, 0.25)
        assertEquals(5.56, done.splits.zeroTo100KmhSec!!, 0.25)
        assertEquals(12.69, done.splits.quarterMileSec!!, 0.35)
        assertTrue(done.samples.size >= 50)
        assertTrue(done.peakAccelG > 0.4)
    }

    @Test
    fun rolloutOptionSubtractsInitialFootAndComputesGpsSlope() {
        val noRollout = runSyntheticProfile(useRollout = false)
        val withRollout = runSyntheticProfile(useRollout = true)
        assertNotNull(noRollout.splits.zeroTo100KmhSec)
        assertNotNull(withRollout.splits.zeroTo100KmhSec)
        assertTrue(withRollout.splits.zeroTo100KmhSec!! < noRollout.splits.zeroTo100KmhSec!!)
        assertNotNull(withRollout.slopePercent)
        assertTrue(withRollout.slopePercent!! > 0.0)
    }

    @Test
    fun csvAndTimeSlipExportContainExpectedFields() {
        val done = runSyntheticProfile(useRollout = false)
        val saved = SavedDragRun(
            id = 42L,
            timestampMs = 1_700_000_000_000L,
            vehicleLabel = "2023 GR Supra",
            sourceMode = SpeedSourceMode.FUSED,
            usedRollout = false,
            isSimulated = false,
            zeroTo60KmhSec = done.splits.zeroTo60KmhSec,
            zeroTo100KmhSec = done.splits.zeroTo100KmhSec,
            zeroTo60MphSec = done.splits.zeroTo60MphSec,
            sixtyFtSec = done.splits.sixtyFtSec,
            eighthMileSec = done.splits.eighthMileSec,
            eighthMileTrapKmh = done.splits.eighthMileTrapKmh,
            quarterMileSec = done.splits.quarterMileSec,
            quarterMileTrapKmh = done.splits.quarterMileTrapKmh,
            peakSpeedKmh = done.peakSpeedKmh,
            peakAccelG = done.peakAccelG,
            maxRpm = done.maxRpm,
            slopePercent = done.slopePercent,
            sampleCount = done.samples.size,
            samples = done.samples,
        )

        val csv = saved.buildCsv()
        assertTrue(csv.startsWith("time_s,speed_kmh,speed_mph,distance_m,accel_g,rpm,throttle_pct"))
        assertTrue(csv.lines().size >= done.samples.size + 1)

        val slip = saved.buildTimeSlipText(UnitSystem.IMPERIAL)
        assertTrue(slip.contains("2023 GR Supra"))
        assertTrue(slip.contains("0-100 km/h"))
        assertTrue(slip.contains("1/4 mile"))
        assertTrue(slip.contains("mph"))
    }

    @Test
    fun rollingSprintSplitsInterpolateAccuratelyAndAppearInTimeSlip() {
        val engine = DragTimingEngine()
        engine.setSourceMode(SpeedSourceMode.OBD_ONLY)
        engine.setUseRollout(false)
        engine.arm(simulated = false, currentSpeedKmh = 0.0)

        // Constant acceleration of 5.0 m/s^2 (18 km/h per second)
        // 100->200 km/h: deltaV = 27.7778 m/s => expected 5.556s
        // 60->130 mph (96.5606->209.2147 km/h): deltaV = 31.2928 m/s => expected 6.259s
        var tMs = 5_000L
        for (i in 1..150) {
            tMs += 100L
            val speedKmh = 5.0 * (i * 0.1) * 3.6
            val snap = VehicleHealthSnapshot(
                timestampMs = tMs,
                speedKmh = speedKmh,
                rpm = 3000.0 + (i * 25.0),
                throttlePercent = 100.0,
            )
            val state = engine.ingest(tMs, snap, null)
            if (state.state == DragRunState.FINISHED) break
        }

        val done = engine.current()
        assertNotNull(done.splits.hundredTo200KmhSec)
        assertNotNull(done.splits.sixtyTo130MphSec)
        assertEquals(5.56, done.splits.hundredTo200KmhSec!!, 0.25)
        assertEquals(6.26, done.splits.sixtyTo130MphSec!!, 0.25)

        val saved = SavedDragRun(
            id = 99L,
            timestampMs = 1_700_000_000_000L,
            vehicleLabel = "Test Runner",
            sourceMode = SpeedSourceMode.OBD_ONLY,
            usedRollout = false,
            isSimulated = false,
            zeroTo60KmhSec = done.splits.zeroTo60KmhSec,
            zeroTo100KmhSec = done.splits.zeroTo100KmhSec,
            zeroTo60MphSec = done.splits.zeroTo60MphSec,
            sixtyFtSec = done.splits.sixtyFtSec,
            eighthMileSec = done.splits.eighthMileSec,
            eighthMileTrapKmh = done.splits.eighthMileTrapKmh,
            quarterMileSec = done.splits.quarterMileSec,
            quarterMileTrapKmh = done.splits.quarterMileTrapKmh,
            peakSpeedKmh = done.peakSpeedKmh,
            peakAccelG = done.peakAccelG,
            maxRpm = done.maxRpm,
            slopePercent = done.slopePercent,
            sampleCount = done.samples.size,
            samples = done.samples,
        )

        val saved100200 = saved.computeRollingSplitSec(100.0, 200.0)
        val saved60130 = saved.computeRollingSplitSec(96.56064, 209.21472)
        assertNotNull(saved100200)
        assertNotNull(saved60130)
        assertEquals(done.splits.hundredTo200KmhSec, saved100200!!, 0.05)
        assertEquals(done.splits.sixtyTo130MphSec, saved60130!!, 0.05)

        val slip = saved.buildTimeSlipText(UnitSystem.METRIC)
        assertTrue(slip.contains("100-200kph"))
        assertTrue(slip.contains("60-130 mph"))
    }

    private fun runSyntheticProfile(useRollout: Boolean) = DragTimingEngine().run {
        setSourceMode(SpeedSourceMode.FUSED)
        setUseRollout(useRollout)
        arm(simulated = false, currentSpeedKmh = 0.0)
        var tMs = 10_000L
        ingest(
            tMs,
            VehicleHealthSnapshot(timestampMs = tMs, speedKmh = 0.0),
            GpsSpeedFix(speedKmh = 0.0, accuracyM = 3.0f, altitudeM = 100.0, timestampMs = tMs),
        )
        for (i in 1..200) {
            tMs += 100L
            val speedKmh = (5.0 * i * 0.1) * 3.6
            val alt = 100.0 + (i * 0.02)
            val snap = VehicleHealthSnapshot(timestampMs = tMs, speedKmh = speedKmh, rpm = 4000.0, throttlePercent = 100.0)
            val fix = GpsSpeedFix(speedKmh = speedKmh, accuracyM = 3.0f, altitudeM = alt, timestampMs = tMs)
            val res = ingest(tMs, snap, fix)
            if (res.state == DragRunState.FINISHED) break
        }
        current()
    }
}
