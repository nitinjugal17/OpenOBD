package com.example.openobd

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.local.OpenObdDatabase
import com.example.openobd.domain.ai.ExternalAiSearchMode
import com.example.openobd.domain.ai.ExternalAiTarget
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.BatteryTestAnalyzer
import com.example.openobd.domain.battery.BatteryWaveformSample
import com.example.openobd.domain.drag.DragTimingEngine
import com.example.openobd.domain.drag.SpeedSourceMode
import com.example.openobd.domain.drag.TelemetryLogSample
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.VirtualDynoEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Release-readiness regression suite covering:
 * - Non-destructive Room v4 -> v5 migration integrity & data preservation
 * - Null-safe domain calculations after eliminating all `!!` assertions
 * - External AI launch URL scheme hardening
 */
@RunWith(RobolectricTestRunner::class)
class ReleaseHardeningRegressionTest {

    @Test
    fun roomMigration4to5_preservesExistingDataAndCreatesExternalAiTable() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(ctx.cacheDir, "mig_test_${System.nanoTime()}.db")
        try {
            // Build an authentic v4 schema database with real user data
            val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            raw.execSQL("CREATE TABLE IF NOT EXISTS `scan_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `adapterName` TEXT NOT NULL, `dtcCount` INTEGER NOT NULL, `anomalyCount` INTEGER NOT NULL, `dtcsJson` TEXT NOT NULL, `anomaliesSummary` TEXT NOT NULL, `trendSummaryText` TEXT NOT NULL)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `chat_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `vehicleLabel` TEXT NOT NULL, `backendLabel` TEXT NOT NULL, `contextBadge` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `backendLabel` TEXT NOT NULL, `attachedImagePath` TEXT, `manualCitationsJson` TEXT NOT NULL, `webCitationsJson` TEXT NOT NULL, `checklistJson` TEXT NOT NULL, `partIdentificationJson` TEXT, `warningBanner` TEXT, `timestampMs` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `chat_sessions`(`id`) ON DELETE CASCADE)")
            raw.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId` ON `chat_messages` (`sessionId`)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `vehicle_profile` (`id` INTEGER NOT NULL, `year` TEXT NOT NULL, `make` TEXT NOT NULL, `model` TEXT NOT NULL, `engine` TEXT NOT NULL, `vin` TEXT NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `manual_documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `pageCount` INTEGER NOT NULL, `chunkCount` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `importedAtMs` INTEGER NOT NULL)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `manual_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `documentId` INTEGER NOT NULL, `documentTitle` TEXT NOT NULL, `pageNumber` INTEGER NOT NULL, `text` TEXT NOT NULL, FOREIGN KEY(`documentId`) REFERENCES `manual_documents`(`id`) ON DELETE CASCADE)")
            raw.execSQL("CREATE INDEX IF NOT EXISTS `index_manual_chunks_documentId` ON `manual_chunks` (`documentId`)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `drag_runs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `sourceMode` TEXT NOT NULL, `usedRollout` INTEGER NOT NULL, `isSimulated` INTEGER NOT NULL, `zeroTo60KmhSec` REAL, `zeroTo100KmhSec` REAL, `zeroTo60MphSec` REAL, `sixtyFtSec` REAL, `eighthMileSec` REAL, `eighthMileTrapKmh` REAL, `quarterMileSec` REAL, `quarterMileTrapKmh` REAL, `peakSpeedKmh` REAL NOT NULL, `peakAccelG` REAL NOT NULL, `maxRpm` REAL, `slopePercent` REAL, `sampleCount` INTEGER NOT NULL, `telemetryJson` TEXT NOT NULL)")
            raw.execSQL("CREATE TABLE IF NOT EXISTS `battery_tests` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `hardwareName` TEXT NOT NULL, `protocolKind` TEXT NOT NULL, `testType` TEXT NOT NULL, `chemistry` TEXT NOT NULL, `standard` TEXT NOT NULL, `ratedCca` INTEGER NOT NULL, `ambientTempC` REAL NOT NULL, `restingVoltageV` REAL NOT NULL, `socPct` REAL NOT NULL, `sohPct` REAL NOT NULL, `measuredCca` INTEGER NOT NULL, `internalResistanceMohm` REAL NOT NULL, `crankingMinV` REAL, `crankingDurationMs` INTEGER, `crankingVerdict` TEXT NOT NULL, `chargingIdleV` REAL, `chargingLoadedV` REAL, `rippleMv` REAL, `chargingVerdict` TEXT NOT NULL, `overallVerdict` TEXT NOT NULL, `notes` TEXT NOT NULL, `isSimulated` INTEGER NOT NULL, `waveformJson` TEXT NOT NULL)")
            raw.execSQL("INSERT INTO `vehicle_profile` VALUES (1, '2003', 'Honda', 'Accord', '2.4L', '1HGCM82633A004352', 'Preserved note')")
            raw.version = 4
            raw.close()

            // Re-open with current Room version using ALL_MIGRATIONS (strictly no fallback wipe!)
            val roomDb = Room.databaseBuilder(ctx, OpenObdDatabase::class.java, dbFile.absolutePath)
                .addMigrations(*OpenObdDatabase.ALL_MIGRATIONS)
                .allowMainThreadQueries()
                .build()
            try {
                val profile = roomDb.dao().observeVehicleProfile().first()
                assertNotNull("Existing v4 profile must survive v4 -> v7 migrations", profile)
                assertEquals("Accord", profile?.model)
                assertEquals("Preserved note", profile?.notes)
                assertTrue(roomDb.dao().observeExternalAiResults().first().isEmpty())
                assertTrue(roomDb.dao().observeCustomPids().first().isEmpty())
                assertTrue(roomDb.dao().observeVitalTrips().first().isEmpty())
                assertEquals(0, roomDb.dao().countVitalSnapshots())
                assertTrue(roomDb.dao().observeElectricalCrankEvents().first().isEmpty())
                assertTrue(roomDb.dao().observeElectricalTripSummaries().first().isEmpty())
            } finally {
                roomDb.close()
            }
        } finally {
            dbFile.delete()
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
        }
    }

    @Test
    fun batteryResistance_handlesMixedNullCurrentSamplesWithoutCrashing() {
        val samples = listOf(
            BatteryWaveformSample(offsetMs = 0, voltageV = 12.6, currentA = null),
            BatteryWaveformSample(offsetMs = 100, voltageV = 12.5, currentA = 1.0),
            BatteryWaveformSample(offsetMs = 200, voltageV = 12.0, currentA = 51.0),
        )
        val rMohm = BatteryTestAnalyzer.estimateResistanceFromLoad(samples)
        assertNotNull(rMohm)
        assertEquals(10.0, rMohm ?: 0.0, 0.2)
    }

    @Test
    fun dragTiming_and_virtualDyno_handleSparseNullDataCleanly() {
        val engine = DragTimingEngine()
        engine.setSourceMode(SpeedSourceMode.OBD_ONLY)
        engine.setUseRollout(false)
        engine.arm()
        var lastSnap = engine.ingest(0L, VehicleHealthSnapshot(timestampMs = 0L, speedKmh = 0.0), null)
        // High-speed ramp through 402.336 m
        var t = 100L
        var v = 20.0
        repeat(120) {
            lastSnap = engine.ingest(t, VehicleHealthSnapshot(timestampMs = t, speedKmh = v, rpm = 4500.0), null)
            t += 200L
            v = (v + 12.0).coerceAtMost(240.0)
        }
        assertNotNull(lastSnap.splits.zeroTo100KmhSec)

        // Sparse RPM nulls must not crash VirtualDynoEngine
        val dynoSamples = (0..12).map { i ->
            TelemetryLogSample(
                timeSec = i * 0.4,
                speedKmh = 40.0 + i * 10.0,
                distanceM = i * 15.0,
                accelG = 0.35,
                rpm = if (i % 3 == 0) null else 2800.0 + i * 320.0,
            )
        }
        val res = VirtualDynoEngine.analyzeSamples(dynoSamples, DynoVehicleConfig(curbWeightKg = 1400.0))
        // Either cleanly computes or returns insufficient/valid curve without throwing
        assertNotNull(res.peakWheelHp)
    }

    @Test
    fun externalAiTargets_neverProduceNonHttpsLaunchUrls() {
        val evil = "javascript:alert(1) // file:///etc/passwd"
        for (target in ExternalAiTarget.entries) {
            if (target == ExternalAiTarget.SHARE_SHEET) continue
            val url = target.buildLaunchUrl(evil, ExternalAiPromptBuilderCheck.concise(evil))
            assertTrue("Target $target produced non-HTTPS URL: $url", url.startsWith("https://"))
        }
    }

    private object ExternalAiPromptBuilderCheck {
        fun concise(q: String): String =
            com.example.openobd.domain.ai.ExternalAiPromptBuilder.buildConciseSearchQuery(
                "Honda Accord", "P0171", ExternalAiSearchMode.DIAGNOSE_DTC, q
            )
    }
}
