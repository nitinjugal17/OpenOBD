package com.example.openobd.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    ],
    version = 4,
    exportSchema = false,
)
abstract class OpenObdDatabase : RoomDatabase() {
    abstract fun dao(): OpenObdDao

    companion object {
        @Volatile
        private var instance: OpenObdDatabase? = null

        fun getInstance(context: Context): OpenObdDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OpenObdDatabase::class.java,
                    "openobd_ai.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
