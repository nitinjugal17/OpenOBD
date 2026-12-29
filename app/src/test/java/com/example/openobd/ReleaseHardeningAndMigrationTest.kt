package com.example.openobd

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.BuildConfig
import com.example.openobd.data.local.OpenObdDatabase
import com.example.openobd.data.location.TripTelemetryRecorderController
import com.example.openobd.domain.toll.BumpSensitivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Verifies release-hardening changes:
 * - Parameterized default applicationId / versionCode / versionName (no AI Studio placeholder)
 * - Catch-up Room migrations 1->6, 2->6, 3->6 preserve data with NO destructive fallback
 * - TripTelemetryRecorderController concurrent access under single stateLock + serialized IO
 */
@RunWith(RobolectricTestRunner::class)
class ReleaseHardeningAndMigrationTest {

    @Test
    fun buildConfig_usesReleaseDefaultsWithoutPlaceholderAppId() {
        assertEquals("com.openobd.ai", BuildConfig.APPLICATION_ID)
        assertEquals(10001, BuildConfig.VERSION_CODE)
        assertEquals("10001.0", BuildConfig.VERSION_NAME)
    }

    @Test
    fun roomMigrations_1to6_2to6_3to6_preserveExistingRowsAndCreateAllTables() = runTest {
        for (startVersion in listOf(1, 2, 3, 6)) {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            val dbFile = File(ctx.cacheDir, "mig_v${startVersion}_to_6_${System.nanoTime()}.db")
            try {
                val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
                // Simulate an older DB containing core user records
                raw.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scan_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `adapterName` TEXT NOT NULL, `dtcCount` INTEGER NOT NULL, `anomalyCount` INTEGER NOT NULL, `dtcsJson` TEXT NOT NULL, `anomaliesSummary` TEXT NOT NULL, `trendSummaryText` TEXT NOT NULL)"
                )
                raw.execSQL(
                    "CREATE TABLE IF NOT EXISTS `vehicle_profile` (`id` INTEGER NOT NULL, `year` TEXT NOT NULL, `make` TEXT NOT NULL, `model` TEXT NOT NULL, `engine` TEXT NOT NULL, `vin` TEXT NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                raw.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `vehicleLabel` TEXT NOT NULL, `backendLabel` TEXT NOT NULL, `contextBadge` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)"
                )
                if (startVersion >= 6) {
                    raw.execSQL(
                        "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `backendLabel` TEXT NOT NULL, `attachedImagePath` TEXT, `manualCitationsJson` TEXT NOT NULL, `webCitationsJson` TEXT NOT NULL, `checklistJson` TEXT NOT NULL, `partIdentificationJson` TEXT, `warningBanner` TEXT, `timestampMs` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `chat_sessions`(`id`) ON DELETE CASCADE)"
                    )
                    raw.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId` ON `chat_messages` (`sessionId`)")
                    raw.execSQL(
                        "CREATE TABLE IF NOT EXISTS `manual_documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `pageCount` INTEGER NOT NULL, `chunkCount` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `importedAtMs` INTEGER NOT NULL)"
                    )
                    raw.execSQL(
                        "CREATE TABLE IF NOT EXISTS `manual_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `documentId` INTEGER NOT NULL, `documentTitle` TEXT NOT NULL, `pageNumber` INTEGER NOT NULL, `text` TEXT NOT NULL, FOREIGN KEY(`documentId`) REFERENCES `manual_documents`(`id`) ON DELETE CASCADE)"
                    )
                    raw.execSQL("CREATE INDEX IF NOT EXISTS `index_manual_chunks_documentId` ON `manual_chunks` (`documentId`)")
                    raw.execSQL(
                        "CREATE TABLE IF NOT EXISTS `drag_runs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `sourceMode` TEXT NOT NULL, `usedRollout` INTEGER NOT NULL, `isSimulated` INTEGER NOT NULL, `zeroTo60KmhSec` REAL, `zeroTo100KmhSec` REAL, `zeroTo60MphSec` REAL, `sixtyFtSec` REAL, `eighthMileSec` REAL, `eighthMileTrapKmh` REAL, `quarterMileSec` REAL, `quarterMileTrapKmh` REAL, `peakSpeedKmh` REAL NOT NULL, `peakAccelG` REAL NOT NULL, `maxRpm` REAL, `slopePercent` REAL, `sampleCount` INTEGER NOT NULL, `telemetryJson` TEXT NOT NULL)"
                    )
                    raw.execSQL(
                        "CREATE TABLE IF NOT EXISTS `battery_tests` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `hardwareName` TEXT NOT NULL, `protocolKind` TEXT NOT NULL, `testType` TEXT NOT NULL, `chemistry` TEXT NOT NULL, `standard` TEXT NOT NULL, `ratedCca` INTEGER NOT NULL, `ambientTempC` REAL NOT NULL, `restingVoltageV` REAL NOT NULL, `socPct` REAL NOT NULL, `sohPct` REAL NOT NULL, `measuredCca` INTEGER NOT NULL, `internalResistanceMohm` REAL NOT NULL, `crankingMinV` REAL, `crankingDurationMs` INTEGER, `crankingVerdict` TEXT NOT NULL, `chargingIdleV` REAL, `chargingLoadedV` REAL, `rippleMv` REAL, `chargingVerdict` TEXT NOT NULL, `overallVerdict` TEXT NOT NULL, `notes` TEXT NOT NULL, `isSimulated` INTEGER NOT NULL, `waveformJson` TEXT NOT NULL)"
                    )
                    raw.execSQL(
                        "CREATE TABLE IF NOT EXISTS `external_ai_results` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `vinPrefix` TEXT NOT NULL, `dtcCode` TEXT NOT NULL, `searchMode` TEXT NOT NULL, `sourceApp` TEXT NOT NULL, `userQuery` TEXT NOT NULL, `rawResponse` TEXT NOT NULL, `structuredJson` TEXT NOT NULL, `parseFormat` TEXT NOT NULL, `verdict` TEXT NOT NULL, `headline` TEXT NOT NULL, `checkedStepsJson` TEXT NOT NULL, `pinnedToVehicle` INTEGER NOT NULL)"
                    )
                    raw.execSQL(
                        "CREATE TABLE IF NOT EXISTS `custom_pids` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `shortName` TEXT NOT NULL, `manufacturer` TEXT NOT NULL, `commandHex` TEXT NOT NULL, `headerHex` TEXT NOT NULL, `expectedResponseHeader` TEXT NOT NULL, `equation` TEXT NOT NULL, `unit` TEXT NOT NULL, `minValue` REAL, `maxValue` REAL, `pollingIntervalMs` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL)"
                    )
                }
                raw.execSQL(
                    "INSERT INTO `scan_history` VALUES (1, 1700000000000, '2023 Honda City', 'OBDLink', 1, 0, '[]', 'None', 'OK')"
                )
                raw.execSQL(
                    "INSERT INTO `vehicle_profile` VALUES (1, '2023', 'Honda', 'City', '1.5L i-VTEC', 'MAKGM6521N4000001', 'v$startVersion saved')"
                )
                raw.execSQL(
                    "INSERT INTO `chat_sessions` VALUES (1, 'Misfire Check', '2023 Honda City', 'Offline', 'OBD', 1700000000000, 1700000001000)"
                )
                raw.version = startVersion
                raw.close()

                val roomDb = Room.databaseBuilder(ctx, OpenObdDatabase::class.java, dbFile.absolutePath)
                    .addMigrations(*OpenObdDatabase.ALL_MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()
                try {
                    val profile = roomDb.dao().observeVehicleProfile().first()
                    assertNotNull("v$startVersion profile must survive upgrade to v6", profile)
                    assertEquals("City", profile?.model)
                    assertEquals("v$startVersion saved", profile?.notes)

                    val scans = roomDb.dao().observeScanHistory().first()
                    assertEquals("v$startVersion scan history must survive upgrade", 1, scans.size)
                    assertEquals("2023 Honda City", scans.first().vehicleLabel)

                    val sessions = roomDb.dao().observeChatSessions().first()
                    assertEquals("v$startVersion chat session must survive upgrade", 1, sessions.size)
                    assertEquals("Misfire Check", sessions.first().title)

                    assertTrue(roomDb.dao().observeExternalAiResults().first().isEmpty())
                    assertTrue(roomDb.dao().observeCustomPids().first().isEmpty())
                    assertTrue(roomDb.dao().observeVitalTrips().first().isEmpty())
                    assertTrue(roomDb.dao().observeElectricalCrankEvents().first().isEmpty())
                    assertTrue(roomDb.dao().observeElectricalTripSummaries().first().isEmpty())

                    // Verify indices and tables exist via pragma
                    val sql = roomDb.openHelper.writableDatabase
                    sql.query("SELECT name FROM sqlite_master WHERE type='table'").use { cur ->
                        val tables = mutableSetOf<String>()
                        while (cur.moveToNext()) tables.add(cur.getString(0))
                        assertTrue(tables.contains("drag_runs"))
                        assertTrue(tables.contains("battery_tests"))
                        assertTrue(tables.contains("manual_documents"))
                        assertTrue(tables.contains("manual_chunks"))
                        assertTrue(tables.contains("chat_messages"))
                        assertTrue(tables.contains("external_ai_results"))
                        assertTrue(tables.contains("custom_pids"))
                        assertTrue(tables.contains("vital_trips"))
                        assertTrue(tables.contains("vital_snapshots"))
                        assertTrue(tables.contains("electrical_crank_events"))
                        assertTrue(tables.contains("electrical_trip_summaries"))
                    }
                } finally {
                    roomDb.close()
                }
            } finally {
                dbFile.delete()
                File(dbFile.absolutePath + "-wal").delete()
                File(dbFile.absolutePath + "-shm").delete()
            }
        }
    }

    @Test
    fun tripTelemetryController_handlesConcurrentCallsSafely() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val controller = TripTelemetryRecorderController.getInstance(ctx)
        val pool = Executors.newFixedThreadPool(4)
        val latch = CountDownLatch(4)
        val failure = AtomicReference<Throwable?>(null)
        try {
            repeat(4) { idx ->
                pool.submit {
                    try {
                        repeat(25) { step ->
                            controller.updateSettingsContext(forceOffline = (step % 2 == 0), bufferSec = 60 + step)
                            controller.updateRoadContext(
                                roadName = "NH48-$idx-$step",
                                highwayClass = "motorway",
                                speedLimitKmh = 100.0,
                                countryCode = "IN",
                                routeAnalysis = null,
                            )
                            controller.setBumpSensitivity(BumpSensitivity.entries[step % BumpSensitivity.entries.size])
                            controller.setEnabled(false, notifyService = false)
                            controller.dismissNotices()
                        }
                    } catch (t: Throwable) {
                        failure.compareAndSet(null, t)
                    } finally {
                        latch.countDown()
                    }
                }
            }
            assertTrue("Concurrent controller stress test timed out", latch.await(15, TimeUnit.SECONDS))
            val err = failure.get()
            if (err != null) throw err
        } finally {
            pool.shutdownNow()
        }
    }
}
