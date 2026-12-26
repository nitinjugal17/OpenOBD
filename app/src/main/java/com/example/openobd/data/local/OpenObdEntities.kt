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

@Entity(tableName = "battery_tests")
data class BatteryTestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val vehicleLabel: String,
    val hardwareName: String,
    val protocolKind: String,
    val testType: String,
    val chemistry: String,
    val standard: String,
    val ratedCca: Int,
    val ambientTempC: Double,
    val restingVoltageV: Double,
    val socPct: Double,
    val sohPct: Double,
    val measuredCca: Int,
    val internalResistanceMohm: Double,
    val crankingMinV: Double?,
    val crankingDurationMs: Long?,
    val crankingVerdict: String,
    val chargingIdleV: Double?,
    val chargingLoadedV: Double?,
    val rippleMv: Double?,
    val chargingVerdict: String,
    val overallVerdict: String,
    val notes: String,
    val isSimulated: Boolean,
    val waveformJson: String,
)

@Entity(tableName = "external_ai_results")
data class ExternalAiResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val vehicleLabel: String,
    val vinPrefix: String,
    val dtcCode: String,
    val searchMode: String,
    val sourceApp: String,
    val userQuery: String,
    val rawResponse: String,
    val structuredJson: String,
    val parseFormat: String,
    val verdict: String,
    val headline: String,
    val checkedStepsJson: String = "[]",
    val pinnedToVehicle: Boolean = true,
)

@Entity(tableName = "custom_pids")
data class CustomPidEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val shortName: String = "",
    val manufacturer: String = "Generic",
    val commandHex: String,
    val headerHex: String = "",
    val expectedResponseHeader: String = "",
    val equation: String,
    val unit: String = "",
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val pollingIntervalMs: Long = 1_000L,
    val enabled: Boolean = true,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)
