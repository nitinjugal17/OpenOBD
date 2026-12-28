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

@Entity(
    tableName = "vital_trips",
    indices = [
        Index("vehicleKey"),
        Index("startedAtMs"),
    ],
)
data class VitalTripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripKey: String,
    val vehicleKey: String,
    val vehicleLabel: String,
    val vin: String = "",
    val fuelType: String = "UNKNOWN",
    val adapterName: String = "",
    val protocolName: String = "",
    val isSimulated: Boolean = false,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val sampleCount: Int = 0,
    val dtcCodesAtStartJson: String = "[]",
    val dtcCodesAtEndJson: String = "[]",
    val peakCoolantC: Double? = null,
    val minVoltageV: Double? = null,
    val avgVoltageV: Double? = null,
    val peakRpm: Double? = null,
    val peakSpeedKmh: Double? = null,
    val avgStftPct: Double? = null,
    val avgLtftPct: Double? = null,
    val peakEgtC: Double? = null,
    val peakDpfSootPct: Double? = null,
    val estimatedBytes: Long = 0L,
    val notes: String = "",
)

@Entity(
    tableName = "vital_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = VitalTripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("tripId"),
        Index("timestampMs"),
        Index("vehicleKey"),
    ],
)
data class VitalSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    val timestampMs: Long,
    val elapsedSec: Long,
    val vehicleKey: String,
    val triggerReason: String,
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val coolantTempC: Double? = null,
    val intakeAirTempC: Double? = null,
    val mafGramsPerSec: Double? = null,
    val throttlePercent: Double? = null,
    val engineLoadPercent: Double? = null,
    val stftPercent: Double? = null,
    val ltftPercent: Double? = null,
    val mapKpa: Double? = null,
    val voltageV: Double? = null,
    val combinedFuelTrimPct: Double? = null,
    val egtTempC: Double? = null,
    val dpfSootPct: Double? = null,
    val hvSocPct: Double? = null,
    val steeringAngleDeg: Double? = null,
    val tpmsMinPsi: Double? = null,
    val tpmsMaxPsi: Double? = null,
    val tpmsAlertCount: Int = 0,
    val gpsLat: Double? = null,
    val gpsLon: Double? = null,
    val dtcCount: Int = 0,
    val dtcCodesCsv: String = "",
    val anomalyCount: Int = 0,
    val payloadBytes: Long = 280L,
)

@Entity(
    tableName = "electrical_crank_events",
    indices = [
        Index("vehicleKey"),
        Index("startedAtMs"),
    ],
)
data class ElectricalCrankEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionKey: String,
    val vehicleKey: String,
    val vehicleLabel: String,
    val vin: String = "",
    val adapterName: String = "",
    val protocolName: String = "",
    val triggerSource: String,
    val cause: String,
    val startedAtMs: Long,
    val recoveredAtMs: Long? = null,
    val outageMs: Long = 0L,
    val crankDurationMs: Long = 0L,
    val riseToChargeMs: Long? = null,
    val preCrankVoltageV: Double,
    val minVoltageV: Double,
    val recoveryVoltageV: Double,
    val postChargeVoltageV: Double? = null,
    val sagDropV: Double,
    val assumedResistanceMohm: Double,
    val peakCrankAmpsA: Double,
    val avgCrankAmpsA: Double,
    val crankAmpSeconds: Double,
    val crankMahUsed: Double,
    val postAltGenAmpsA: Double? = null,
    val postLoadUsedAmpsA: Double? = null,
    val postNetAmpsA: Double? = null,
    val linkDropCount: Int = 0,
    val emptyPollCount: Int = 0,
    val resetBannerSeen: Boolean = false,
    val basis: String,
    val isSimulated: Boolean = false,
    val headline: String = "",
    val recommendation: String = "",
    val notes: String = "",
    val waveformJson: String = "[]",
)

@Entity(
    tableName = "electrical_trip_summaries",
    indices = [
        Index(value = ["sessionKey"], unique = true),
        Index("vehicleKey"),
        Index("startedAtMs"),
    ],
)
data class ElectricalTripSummaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionKey: String,
    val vehicleKey: String,
    val vehicleLabel: String,
    val vin: String = "",
    val adapterName: String = "",
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val durationSec: Long = 0L,
    val sampleCount: Int = 0,
    val ahUsed: Double = 0.0,
    val ahGenerated: Double = 0.0,
    val netAh: Double = 0.0,
    val whUsed: Double = 0.0,
    val whGenerated: Double = 0.0,
    val peakLoadA: Double = 0.0,
    val peakGenA: Double = 0.0,
    val minVoltageV: Double? = null,
    val maxVoltageV: Double? = null,
    val avgVoltageV: Double? = null,
    val crankCount: Int = 0,
    val breakoutCount: Int = 0,
    val basis: String,
    val isSimulated: Boolean = false,
)
