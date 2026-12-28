package com.example.openobd

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.local.OpenObdDatabase
import com.example.openobd.data.local.OpenObdRepository
import com.example.openobd.data.vitals.LiveVitalSampleInput
import com.example.openobd.data.vitals.VitalSnapshotController
import com.example.openobd.domain.vitals.DiscrepancySeverity
import com.example.openobd.domain.vitals.MultiTripDiscrepancyAnalyzer
import com.example.openobd.domain.vitals.VehicleVitalSnapshot
import com.example.openobd.domain.vitals.VitalLogRetentionConfig
import com.example.openobd.domain.vitals.VitalLogRetentionConfigCodec
import com.example.openobd.domain.vitals.VitalSnapshotExporter
import com.example.openobd.domain.vitals.VitalStorageMath
import com.example.openobd.domain.vitals.VitalTripRecord
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VitalSnapshotsTest {

    @Test
    fun configCodec_andStorageForecast_mathIsAccurate() {
        val raw = VitalLogRetentionConfig(
            autoRecordEnabled = true,
            intervalSec = 30,
            maxStorageMb = 10,
            maxSnapshots = 2000,
            maxTrips = 50,
            saveOnConnectAndDisconnect = true,
            saveOnDtcOrCriticalAnomaly = false,
            includeSimulated = true,
        )
        val decoded = VitalLogRetentionConfigCodec.decode(VitalLogRetentionConfigCodec.encode(raw))
        assertEquals(30, decoded.intervalSec)
        assertEquals(10, decoded.maxStorageMb)
        assertEquals(2000, decoded.maxSnapshots)
        assertTrue(decoded.includeSimulated)
        assertFalse(decoded.saveOnDtcOrCriticalAnomaly)

        // Clamping invalid values safely
        val clamped = VitalLogRetentionConfig(intervalSec = 1, maxStorageMb = 0, maxSnapshots = 5).normalized()
        assertEquals(10, clamped.intervalSec)
        assertEquals(1, clamped.maxStorageMb)
        assertEquals(50, clamped.maxSnapshots)

        // Forecast: 60s interval -> 60 logs/hr, 30 logs/30m trip, ~16.8 KB/hr at 280 B/row
        val f60 = VitalStorageMath.buildForecastRow(60, VitalLogRetentionConfig.DEFAULT, 280L)
        assertEquals(60.0, f60.logsPerHour, 0.01)
        assertEquals(30, f60.logsPer30MinTrip)
        assertEquals(16_800L, f60.bytesPerHour)
        assertTrue(f60.maxHoursInQuota > 80.0)
        assertEquals("10s", VitalLogRetentionConfig.formatIntervalLabel(10))
        assertEquals("2m", VitalLogRetentionConfig.formatIntervalLabel(120))
        assertEquals("1.50 MB", VitalStorageMath.formatBytes((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun discrepancyAnalyzer_detectsVoltageDropCoolantRiseTrimDriftAndNewDtcs() {
        val baseTrip = VitalTripRecord(
            id = 1L,
            tripKey = "honda_1",
            vehicleKey = "MAKGH775DG4003825",
            vehicleLabel = "2016 Honda",
            vin = "MAKGH775DG4003825",
            startedAtMs = 1_700_000_000_000L,
            endedAtMs = 1_700_000_180_000L,
            sampleCount = 2,
            dtcCodesAtStart = emptyList(),
            dtcCodesAtEnd = emptyList(),
        )
        val baseSamples = listOf(
            VehicleVitalSnapshot(tripId = 1L, timestampMs = 1_700_000_000_000L, elapsedSec = 0, vehicleKey = "MAKGH775DG4003825", coolantTempC = 86.0, voltageV = 14.1, stftPercent = 1.0, ltftPercent = 1.5, tpmsMinPsi = 33.0),
            VehicleVitalSnapshot(tripId = 1L, timestampMs = 1_700_000_060_000L, elapsedSec = 60, vehicleKey = "MAKGH775DG4003825", coolantTempC = 89.0, voltageV = 14.0, stftPercent = 1.2, ltftPercent = 1.5, tpmsMinPsi = 32.8),
        )
        val targetTrip = baseTrip.copy(
            id = 2L,
            tripKey = "honda_2",
            startedAtMs = 1_700_010_000_000L,
            endedAtMs = 1_700_010_180_000L,
            dtcCodesAtEnd = listOf("P0171"),
        )
        val targetSamples = listOf(
            VehicleVitalSnapshot(tripId = 2L, timestampMs = 1_700_010_000_000L, elapsedSec = 0, vehicleKey = "MAKGH775DG4003825", coolantTempC = 104.0, voltageV = 12.8, stftPercent = 9.0, ltftPercent = 6.5, tpmsMinPsi = 26.0, dtcCodesCsv = "P0171"),
            VehicleVitalSnapshot(tripId = 2L, timestampMs = 1_700_010_060_000L, elapsedSec = 60, vehicleKey = "MAKGH775DG4003825", coolantTempC = 101.0, voltageV = 12.9, stftPercent = 8.5, ltftPercent = 6.5, tpmsMinPsi = 26.2, dtcCodesCsv = "P0171"),
        )

        val report = MultiTripDiscrepancyAnalyzer.compareTrips(baseTrip, baseSamples, targetTrip, targetSamples)
        assertEquals(DiscrepancySeverity.CRITICAL, report.overallSeverity)
        assertEquals(listOf("P0171"), report.newDtcs)
        assertTrue(report.clearedDtcs.isEmpty())
        assertEquals(DiscrepancySeverity.CRITICAL, report.deltas.first { it.metricId == "voltage_avg" }.severity)
        assertEquals(DiscrepancySeverity.CRITICAL, report.deltas.first { it.metricId == "coolant_peak" }.severity)
        assertEquals(DiscrepancySeverity.CRITICAL, report.deltas.first { it.metricId == "fuel_trim_combined" }.severity)
        assertEquals(DiscrepancySeverity.CRITICAL, report.deltas.first { it.metricId == "tpms_min" }.severity)

        val csv = VitalSnapshotExporter.exportComparisonToCsv(report)
        assertTrue(csv.contains("System Voltage"))
        assertTrue(csv.contains("P0171"))
        val snapCsv = VitalSnapshotExporter.exportSnapshotsToCsv(mapOf(1L to baseTrip, 2L to targetTrip), baseSamples + targetSamples)
        assertTrue(snapCsv.contains("2016 Honda"))
        val jsonOut = VitalSnapshotExporter.exportToJson(listOf(baseTrip, targetTrip), baseSamples + targetSamples)
        assertTrue(jsonOut.contains("MAKGH775DG4003825"))
    }

    @Test
    fun controller_enforcesInterval_skipsSimByDefault_prunesAndCompares() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, OpenObdDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OpenObdRepository(db.dao())
            val controller = VitalSnapshotController(ctx, repo)
            val cfg = VitalLogRetentionConfig(
                autoRecordEnabled = true,
                intervalSec = 60,
                maxSnapshots = 50,
                maxStorageMb = 10,
                includeSimulated = false,
            )

            // Simulated sample must be ignored when includeSimulated == false
            controller.onTelemetrySample(
                LiveVitalSampleInput(timestampMs = 1_000L, vehicleLabel = "Demo", isSimulated = true, rpm = 850.0, voltageV = 14.0),
                cfg,
            )
            assertEquals(0, repo.countVitalSnapshots())

            // Trip 1: Connect writes sample #1; sample at +20s throttled; sample at +65s writes #2; disconnect writes #3
            controller.onTelemetrySample(
                LiveVitalSampleInput(timestampMs = 100_000L, vehicleLabel = "2016 Honda", vin = "MAKGH775DG4003825", rpm = 800.0, coolantTempC = 82.0, voltageV = 14.1),
                cfg,
            )
            assertEquals(1, repo.countVitalSnapshots())
            controller.onTelemetrySample(
                LiveVitalSampleInput(timestampMs = 120_000L, vehicleLabel = "2016 Honda", vin = "MAKGH775DG4003825", rpm = 900.0, coolantTempC = 83.0, voltageV = 14.0),
                cfg,
            )
            assertEquals(1, repo.countVitalSnapshots())
            controller.onTelemetrySample(
                LiveVitalSampleInput(timestampMs = 165_000L, vehicleLabel = "2016 Honda", vin = "MAKGH775DG4003825", rpm = 1800.0, coolantTempC = 88.0, voltageV = 13.9),
                cfg,
            )
            assertEquals(2, repo.countVitalSnapshots())
            controller.endSession(
                LiveVitalSampleInput(timestampMs = 200_000L, vehicleLabel = "2016 Honda", vin = "MAKGH775DG4003825", rpm = 0.0, coolantTempC = 89.0, voltageV = 12.6),
                cfg,
            )
            assertEquals(3, repo.countVitalSnapshots())
            assertNull(controller.liveState.value.activeTripId)

            // Trip 2 with lower voltage + higher coolant + DTC event triggers immediate DTC snapshot
            controller.onTelemetrySample(
                LiveVitalSampleInput(timestampMs = 500_000L, vehicleLabel = "2016 Honda", vin = "MAKGH775DG4003825", rpm = 820.0, coolantTempC = 96.0, voltageV = 11.7, dtcCodes = listOf("P0562")),
                cfg,
            )
            controller.endSession(null, cfg)
            val trips = repo.getAllVitalTrips()
            assertEquals(2, trips.size)

            val diff = controller.compareTrips(trips[1].id, trips[0].id)
            assertNotNull(diff)
            assertEquals(DiscrepancySeverity.CRITICAL, diff?.overallSeverity)
            assertTrue(diff?.newDtcs?.contains("P0562") == true)

            // Verify retention prune respects normalized min maxSnapshots (50) and avoids double-counting
            repeat(52) { idx ->
                controller.captureManualSnapshot(
                    LiveVitalSampleInput(
                        timestampMs = 600_000L + idx * 1_000L,
                        vehicleLabel = "2016 Honda",
                        vin = "MAKGH775DG4003825",
                        rpm = 900.0 + idx,
                        voltageV = 13.8,
                    ),
                    cfg.copy(maxSnapshots = 100),
                )
            }
            controller.endSession(null, cfg.copy(maxSnapshots = 100))
            val beforePrune = repo.countVitalSnapshots()
            assertTrue("Expected >50 snapshots before prune, got $beforePrune", beforePrune > 50)
            val snapBytesBefore = repo.sumVitalSnapshotBytes()
            val tripBytesBefore = repo.sumVitalTripBytes()
            assertEquals(3L * VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_TRIP, tripBytesBefore)
            val statsBefore = controller.liveState.value.storageStats
            assertEquals(snapBytesBefore + tripBytesBefore, statsBefore.totalEstimatedBytes)

            val tight = cfg.copy(maxSnapshots = 50)
            val dropped = controller.pruneToQuota(tight)
            assertEquals(beforePrune - 50, dropped)
            assertEquals(50, repo.countVitalSnapshots())
            val statsAfter = controller.liveState.value.storageStats
            assertEquals(50, statsAfter.perVehicle.sumOf { it.snapshotCount })
            assertTrue(statsAfter.totalEstimatedBytes < statsBefore.totalEstimatedBytes)
        } finally {
            db.close()
        }
    }
}
