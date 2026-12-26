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
    ],
    version = 6,
    exportSchema = false,
)
abstract class OpenObdDatabase : RoomDatabase() {
    abstract fun dao(): OpenObdDao

    companion object {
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

        @Volatile
        private var instance: OpenObdDatabase? = null

        fun getInstance(context: Context): OpenObdDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OpenObdDatabase::class.java,
                    "openobd_ai.db",
                ).addMigrations(MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
