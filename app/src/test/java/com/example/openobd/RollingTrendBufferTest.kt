package com.example.openobd

import com.example.openobd.domain.anomaly.RollingTrendBuffer
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RollingTrendBufferTest {

    @Test
    fun retainsOnlySamplesWithinSixtySecondWindow() {
        val buffer = RollingTrendBuffer(windowMs = 60_000L)
        buffer.ingest(VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 900.0, mapKpa = 35.0, coolantTempC = 82.0))
        buffer.ingest(VehicleHealthSnapshot(timestampMs = 30_000L, rpm = 2200.0, mapKpa = 120.0, coolantTempC = 88.0))
        val out = buffer.ingest(VehicleHealthSnapshot(timestampMs = 62_000L, rpm = 3100.0, mapKpa = 165.0, coolantTempC = 92.0))

        // Sample at 1_000L is outside [2_000L, 62_000L]
        assertEquals(2, out.size)
        assertEquals(30_000L, out.first().timestampMs)
        assertEquals(62_000L, out.last().timestampMs)
    }

    @Test
    fun computesVacuumAndPositiveBoostFromMap() {
        val buffer = RollingTrendBuffer()
        val pts = buffer.ingest(
            VehicleHealthSnapshot(timestampMs = 10_000L, rpm = 800.0, mapKpa = 35.0, coolantTempC = 88.0)
        )
        // Idle vacuum: 35 - 101.325 = -66.325 kPa = -0.66325 bar
        assertEquals(-0.663, pts.last().boostBar!!, 0.01)
        assertTrue(pts.last().boostPsi!! < -9.0)

        val boostPts = buffer.ingest(
            VehicleHealthSnapshot(timestampMs = 11_000L, rpm = 5200.0, mapKpa = 201.325, coolantTempC = 94.0)
        )
        // +100 kPa = +1.0 bar ≈ +14.50 psi
        assertEquals(1.0, boostPts.last().boostBar!!, 0.01)
        assertEquals(14.50, boostPts.last().boostPsi!!, 0.05)
    }

    @Test
    fun computesWindowStatsAndResetsCleanly() {
        val stats = RollingTrendBuffer.computeStats(listOf(80.0, 90.0, 100.0))
        assertNotNull(stats)
        assertEquals(80.0, stats!!.min, 0.001)
        assertEquals(90.0, stats.avg, 0.001)
        assertEquals(100.0, stats.max, 0.001)

        val buffer = RollingTrendBuffer()
        buffer.ingest(VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 1500.0))
        buffer.reset()
        assertTrue(buffer.snapshot().isEmpty())
    }

    @Test
    fun findsNearestIndexForTimestampScrubbing() {
        val buffer = RollingTrendBuffer(windowMs = 60_000L)
        buffer.ingest(VehicleHealthSnapshot(timestampMs = 10_000L, rpm = 900.0))
        buffer.ingest(VehicleHealthSnapshot(timestampMs = 20_000L, rpm = 2500.0))
        val pts = buffer.ingest(VehicleHealthSnapshot(timestampMs = 30_000L, rpm = 4100.0))

        assertEquals(0, RollingTrendBuffer.nearestIndexForTimestamp(pts, 12_000L))
        assertEquals(1, RollingTrendBuffer.nearestIndexForTimestamp(pts, 18_500L))
        assertEquals(2, RollingTrendBuffer.nearestIndexForTimestamp(pts, 35_000L))
        assertEquals(null, RollingTrendBuffer.nearestIndexForTimestamp(emptyList(), 20_000L))
    }

    @Test
    fun computesDeltaFromWindowAverage() {
        assertEquals(null, RollingTrendBuffer.deltaFromAverage(listOf(1000.0)))
        val positive = RollingTrendBuffer.deltaFromAverage(listOf(1000.0, 2000.0, 3000.0))
        assertNotNull(positive)
        assertEquals(1000.0, positive!!, 0.001)

        val negative = RollingTrendBuffer.deltaFromAverage(listOf(3000.0, 2000.0, 1000.0))
        assertNotNull(negative)
        assertEquals(-1000.0, negative!!, 0.001)
    }
}
