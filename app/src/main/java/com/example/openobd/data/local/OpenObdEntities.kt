package com.example.openobd.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val vehicleLabel: String,
    val adapterName: String,
    val dtcCount: Int,
    val anomalyCount: Int,
    val dtcsJson: String,
    val anomaliesSummary: String,
    val trendSummaryText: String,
)

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val vehicleLabel: String,
    val backendLabel: String,
    val contextBadge: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("sessionId")],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val role: String, // USER | ASSISTANT | SYSTEM
    val content: String,
    val backendLabel: String = "",
    val attachedImagePath: String? = null,
    val manualCitationsJson: String = "[]",
    val webCitationsJson: String = "[]",
    val checklistJson: String = "[]",
    val partIdentificationJson: String? = null,
    val warningBanner: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "vehicle_profile")
data class VehicleProfileEntity(
    @PrimaryKey val id: Long = 1L,
    val year: String = "",
    val make: String = "",
    val model: String = "",
    val engine: String = "",
    val vin: String = "",
    val notes: String = "",
)

@Entity(tableName = "manual_documents")
data class ManualDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val pageCount: Int,
    val chunkCount: Int,
    val sizeBytes: Long,
    val importedAtMs: Long,
)

@Entity(
    tableName = "manual_chunks",
    foreignKeys = [
        ForeignKey(
            entity = ManualDocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("documentId")],
)
data class ManualChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val documentTitle: String,
    val pageNumber: Int,
    val text: String,
)

@Entity(tableName = "drag_runs")
data class DragRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val vehicleLabel: String,
    val sourceMode: String,
    val usedRollout: Boolean,
    val isSimulated: Boolean,
    val zeroTo60KmhSec: Double?,
    val zeroTo100KmhSec: Double?,
    val zeroTo60MphSec: Double?,
    val sixtyFtSec: Double?,
    val eighthMileSec: Double?,
    val eighthMileTrapKmh: Double?,
    val quarterMileSec: Double?,
    val quarterMileTrapKmh: Double?,
    val peakSpeedKmh: Double,
    val peakAccelG: Double,
    val maxRpm: Double?,
    val slopePercent: Double?,
    val sampleCount: Int,
    val telemetryJson: String,
)
