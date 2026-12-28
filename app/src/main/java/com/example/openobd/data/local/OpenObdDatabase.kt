package com.example.openobd.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ScanHistoryEntity::class,
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        VehicleProfileEntity::class,
        ManualDocumentEntity::class,
        ManualChunkEntity::class,
        DragRunEntity::class,
        BatteryTestEntity::class,
        ExternalAiResultEntity::class,
        CustomPidEntity::class,
        VitalTripEntity::class,
        VitalSnapshotEntity::class,
        ElectricalCrankEventEntity::class,
        ElectricalTripSummaryEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class OpenObdDatabase : RoomDatabase() {
    abstract fun dao(): OpenObdDao

    companion object {
        private fun ensureCoreTables(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scan_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `adapterName` TEXT NOT NULL, `dtcCount` INTEGER NOT NULL, `anomalyCount` INTEGER NOT NULL, `dtcsJson` TEXT NOT NULL, `anomaliesSummary` TEXT NOT NULL, `trendSummaryText` TEXT NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `vehicleLabel` TEXT NOT NULL, `backendLabel` TEXT NOT NULL, `contextBadge` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `role` TEXT NOT NULL, `content` TEXT NOT NULL, `backendLabel` TEXT NOT NULL, `attachedImagePath` TEXT, `manualCitationsJson` TEXT NOT NULL, `webCitationsJson` TEXT NOT NULL, `checklistJson` TEXT NOT NULL, `partIdentificationJson` TEXT, `warningBanner` TEXT, `timestampMs` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `chat_sessions`(`id`) ON DELETE CASCADE)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId` ON `chat_messages` (`sessionId`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `vehicle_profile` (`id` INTEGER NOT NULL, `year` TEXT NOT NULL, `make` TEXT NOT NULL, `model` TEXT NOT NULL, `engine` TEXT NOT NULL, `vin` TEXT NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `manual_documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `fileName` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `pageCount` INTEGER NOT NULL, `chunkCount` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `importedAtMs` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `manual_chunks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `documentId` INTEGER NOT NULL, `documentTitle` TEXT NOT NULL, `pageNumber` INTEGER NOT NULL, `text` TEXT NOT NULL, FOREIGN KEY(`documentId`) REFERENCES `manual_documents`(`id`) ON DELETE CASCADE)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_manual_chunks_documentId` ON `manual_chunks` (`documentId`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `drag_runs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `sourceMode` TEXT NOT NULL, `usedRollout` INTEGER NOT NULL, `isSimulated` INTEGER NOT NULL, `zeroTo60KmhSec` REAL, `zeroTo100KmhSec` REAL, `zeroTo60MphSec` REAL, `sixtyFtSec` REAL, `eighthMileSec` REAL, `eighthMileTrapKmh` REAL, `quarterMileSec` REAL, `quarterMileTrapKmh` REAL, `peakSpeedKmh` REAL NOT NULL, `peakAccelG` REAL NOT NULL, `maxRpm` REAL, `slopePercent` REAL, `sampleCount` INTEGER NOT NULL, `telemetryJson` TEXT NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `battery_tests` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestampMs` INTEGER NOT NULL, `vehicleLabel` TEXT NOT NULL, `hardwareName` TEXT NOT NULL, `protocolKind` TEXT NOT NULL, `testType` TEXT NOT NULL, `chemistry` TEXT NOT NULL, `standard` TEXT NOT NULL, `ratedCca` INTEGER NOT NULL, `ambientTempC` REAL NOT NULL, `restingVoltageV` REAL NOT NULL, `socPct` REAL NOT NULL, `sohPct` REAL NOT NULL, `measuredCca` INTEGER NOT NULL, `internalResistanceMohm` REAL NOT NULL, `crankingMinV` REAL, `crankingDurationMs` INTEGER, `crankingVerdict` TEXT NOT NULL, `chargingIdleV` REAL, `chargingLoadedV` REAL, `rippleMv` REAL, `chargingVerdict` TEXT NOT NULL, `overallVerdict` TEXT NOT NULL, `notes` TEXT NOT NULL, `isSimulated` INTEGER NOT NULL, `waveformJson` TEXT NOT NULL)"
            )
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCoreTables(db)
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCoreTables(db)
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureCoreTables(db)
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `external_ai_results` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `vehicleLabel` TEXT NOT NULL,
                        `vinPrefix` TEXT NOT NULL,
                        `dtcCode` TEXT NOT NULL,
                        `searchMode` TEXT NOT NULL,
                        `sourceApp` TEXT NOT NULL,
                        `userQuery` TEXT NOT NULL,
                        `rawResponse` TEXT NOT NULL,
                        `structuredJson` TEXT NOT NULL,
                        `parseFormat` TEXT NOT NULL,
                        `verdict` TEXT NOT NULL,
                        `headline` TEXT NOT NULL,
                        `checkedStepsJson` TEXT NOT NULL,
                        `pinnedToVehicle` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_pids` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `shortName` TEXT NOT NULL,
                        `manufacturer` TEXT NOT NULL,
                        `commandHex` TEXT NOT NULL,
                        `headerHex` TEXT NOT NULL,
                        `expectedResponseHeader` TEXT NOT NULL,
                        `equation` TEXT NOT NULL,
                        `unit` TEXT NOT NULL,
                        `minValue` REAL,
                        `maxValue` REAL,
                        `pollingIntervalMs` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vital_trips` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripKey` TEXT NOT NULL,
                        `vehicleKey` TEXT NOT NULL,
                        `vehicleLabel` TEXT NOT NULL,
                        `vin` TEXT NOT NULL,
                        `fuelType` TEXT NOT NULL,
                        `adapterName` TEXT NOT NULL,
                        `protocolName` TEXT NOT NULL,
                        `isSimulated` INTEGER NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `endedAtMs` INTEGER,
                        `sampleCount` INTEGER NOT NULL,
                        `dtcCodesAtStartJson` TEXT NOT NULL,
                        `dtcCodesAtEndJson` TEXT NOT NULL,
                        `peakCoolantC` REAL,
                        `minVoltageV` REAL,
                        `avgVoltageV` REAL,
                        `peakRpm` REAL,
                        `peakSpeedKmh` REAL,
                        `avgStftPct` REAL,
                        `avgLtftPct` REAL,
                        `peakEgtC` REAL,
                        `peakDpfSootPct` REAL,
                        `estimatedBytes` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vital_trips_vehicleKey` ON `vital_trips` (`vehicleKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vital_trips_startedAtMs` ON `vital_trips` (`startedAtMs`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vital_snapshots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `tripId` INTEGER NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `elapsedSec` INTEGER NOT NULL,
                        `vehicleKey` TEXT NOT NULL,
                        `triggerReason` TEXT NOT NULL,
                        `rpm` REAL,
                        `speedKmh` REAL,
                        `coolantTempC` REAL,
                        `intakeAirTempC` REAL,
                        `mafGramsPerSec` REAL,
                        `throttlePercent` REAL,
                        `engineLoadPercent` REAL,
                        `stftPercent` REAL,
                        `ltftPercent` REAL,
                        `mapKpa` REAL,
                        `voltageV` REAL,
                        `combinedFuelTrimPct` REAL,
                        `egtTempC` REAL,
                        `dpfSootPct` REAL,
                        `hvSocPct` REAL,
                        `steeringAngleDeg` REAL,
                        `tpmsMinPsi` REAL,
                        `tpmsMaxPsi` REAL,
                        `tpmsAlertCount` INTEGER NOT NULL,
                        `gpsLat` REAL,
                        `gpsLon` REAL,
                        `dtcCount` INTEGER NOT NULL,
                        `dtcCodesCsv` TEXT NOT NULL,
                        `anomalyCount` INTEGER NOT NULL,
                        `payloadBytes` INTEGER NOT NULL,
                        FOREIGN KEY(`tripId`) REFERENCES `vital_trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vital_snapshots_tripId` ON `vital_snapshots` (`tripId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vital_snapshots_timestampMs` ON `vital_snapshots` (`timestampMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_vital_snapshots_vehicleKey` ON `vital_snapshots` (`vehicleKey`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `electrical_crank_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionKey` TEXT NOT NULL,
                        `vehicleKey` TEXT NOT NULL,
                        `vehicleLabel` TEXT NOT NULL,
                        `vin` TEXT NOT NULL,
                        `adapterName` TEXT NOT NULL,
                        `protocolName` TEXT NOT NULL,
                        `triggerSource` TEXT NOT NULL,
                        `cause` TEXT NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `recoveredAtMs` INTEGER,
                        `outageMs` INTEGER NOT NULL,
                        `crankDurationMs` INTEGER NOT NULL,
                        `riseToChargeMs` INTEGER,
                        `preCrankVoltageV` REAL NOT NULL,
                        `minVoltageV` REAL NOT NULL,
                        `recoveryVoltageV` REAL NOT NULL,
                        `postChargeVoltageV` REAL,
                        `sagDropV` REAL NOT NULL,
                        `assumedResistanceMohm` REAL NOT NULL,
                        `peakCrankAmpsA` REAL NOT NULL,
                        `avgCrankAmpsA` REAL NOT NULL,
                        `crankAmpSeconds` REAL NOT NULL,
                        `crankMahUsed` REAL NOT NULL,
                        `postAltGenAmpsA` REAL,
                        `postLoadUsedAmpsA` REAL,
                        `postNetAmpsA` REAL,
                        `linkDropCount` INTEGER NOT NULL,
                        `emptyPollCount` INTEGER NOT NULL,
                        `resetBannerSeen` INTEGER NOT NULL,
                        `basis` TEXT NOT NULL,
                        `isSimulated` INTEGER NOT NULL,
                        `headline` TEXT NOT NULL,
                        `recommendation` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `waveformJson` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_electrical_crank_events_vehicleKey` ON `electrical_crank_events` (`vehicleKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_electrical_crank_events_startedAtMs` ON `electrical_crank_events` (`startedAtMs`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `electrical_trip_summaries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionKey` TEXT NOT NULL,
                        `vehicleKey` TEXT NOT NULL,
                        `vehicleLabel` TEXT NOT NULL,
                        `vin` TEXT NOT NULL,
                        `adapterName` TEXT NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `endedAtMs` INTEGER,
                        `durationSec` INTEGER NOT NULL,
                        `sampleCount` INTEGER NOT NULL,
                        `ahUsed` REAL NOT NULL,
                        `ahGenerated` REAL NOT NULL,
                        `netAh` REAL NOT NULL,
                        `whUsed` REAL NOT NULL,
                        `whGenerated` REAL NOT NULL,
                        `peakLoadA` REAL NOT NULL,
                        `peakGenA` REAL NOT NULL,
                        `minVoltageV` REAL,
                        `maxVoltageV` REAL,
                        `avgVoltageV` REAL,
                        `crankCount` INTEGER NOT NULL,
                        `breakoutCount` INTEGER NOT NULL,
                        `basis` TEXT NOT NULL,
                        `isSimulated` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_electrical_trip_summaries_sessionKey` ON `electrical_trip_summaries` (`sessionKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_electrical_trip_summaries_vehicleKey` ON `electrical_trip_summaries` (`vehicleKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_electrical_trip_summaries_startedAtMs` ON `electrical_trip_summaries` (`startedAtMs`)")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
        )

        @Volatile
        private var instance: OpenObdDatabase? = null

        fun getInstance(context: Context): OpenObdDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OpenObdDatabase::class.java,
                    "openobd_ai.db",
                ).addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
