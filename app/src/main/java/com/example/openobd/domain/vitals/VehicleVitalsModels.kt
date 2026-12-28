package com.example.openobd.domain.vitals

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure-Kotlin domain models, retention config codec, and storage forecast math for
 * multi-trip vehicle vital snapshots & discrepancy analysis.
 */
@Serializable
data class VitalLogRetentionConfig(
    val autoRecordEnabled: Boolean = true,
    val intervalSec: Int = 60,
    val maxStorageMb: Int = 25,
    val maxSnapshots: Int = 5_000,
    val maxTrips: Int = 200,
    val saveOnConnectAndDisconnect: Boolean = true,
    val saveOnDtcOrCriticalAnomaly: Boolean = true,
    val includeSimulated: Boolean = false,
) {
    fun normalized(): VitalLogRetentionConfig = copy(
        intervalSec = intervalSec.coerceIn(MIN_INTERVAL_SEC, MAX_INTERVAL_SEC),
        maxStorageMb = maxStorageMb.coerceIn(1, 500),
        maxSnapshots = maxSnapshots.coerceIn(50, 100_000),
        maxTrips = maxTrips.coerceIn(5, 2_000),
    )

    val maxStorageBytes: Long get() = maxStorageMb.toLong() * 1024L * 1024L

    companion object {
        const val MIN_INTERVAL_SEC: Int = 10
        const val MAX_INTERVAL_SEC: Int = 3_600
        const val DEFAULT_EST_BYTES_PER_SNAPSHOT: Long = 280L
        const val DEFAULT_EST_BYTES_PER_TRIP: Long = 420L

        val INTERVAL_PRESETS_SEC: List<Int> = listOf(10, 30, 60, 120, 300, 600)
        val STORAGE_QUOTA_PRESETS_MB: List<Int> = listOf(5, 10, 25, 50, 100)
        val DEFAULT: VitalLogRetentionConfig = VitalLogRetentionConfig()

        fun formatIntervalLabel(sec: Int): String = when {
            sec < 60 -> "${sec}s"
            sec % 60 == 0 -> "${sec / 60}m"
            else -> "${sec / 60}m ${sec % 60}s"
        }
    }
}

object VitalLogRetentionConfigCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(config: VitalLogRetentionConfig): String =
        json.encodeToString(config.normalized())

    fun decode(raw: String?): VitalLogRetentionConfig {
        if (raw.isNullOrBlank()) return VitalLogRetentionConfig.DEFAULT
        return runCatching {
            json.decodeFromString<VitalLogRetentionConfig>(raw).normalized()
        }.getOrDefault(VitalLogRetentionConfig.DEFAULT)
    }
}

@Serializable
enum class VitalSnapshotTrigger(val label: String) {
    CONNECT("Connect"),
    INTERVAL("Interval"),
    MANUAL("Manual"),
    DTC_EVENT("DTC Event"),
    ANOMALY("Anomaly"),
    DISCONNECT("Disconnect"),
}

@Serializable
enum class DiscrepancySeverity(val label: String, val rank: Int) {
    OK("OK", 0),
    INFO("Info", 1),
    WARNING("Drift", 2),
    CRITICAL("Critical", 3),
}

@Serializable
data class VitalTripRecord(
    val id: Long = 0L,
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
    val dtcCodesAtStart: List<String> = emptyList(),
    val dtcCodesAtEnd: List<String> = emptyList(),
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
) {
    val durationSec: Long
        get() = (((endedAtMs ?: startedAtMs) - startedAtMs).coerceAtLeast(0L)) / 1000L

    val allDtcCodes: Set<String>
        get() = (dtcCodesAtStart + dtcCodesAtEnd).map { it.trim().uppercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
}

@Serializable
data class VehicleVitalSnapshot(
    val id: Long = 0L,
    val tripId: Long,
    val timestampMs: Long,
    val elapsedSec: Long,
    val vehicleKey: String,
    val triggerReason: String = VitalSnapshotTrigger.INTERVAL.name,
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
    val payloadBytes: Long = VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_SNAPSHOT,
) {
    fun estimateSerializedBytes(): Long {
        val core = 128L
        val strings = triggerReason.length + vehicleKey.length + dtcCodesCsv.length
        val numericCount = listOfNotNull(
            rpm, speedKmh, coolantTempC, intakeAirTempC, mafGramsPerSec,
            throttlePercent, engineLoadPercent, stftPercent, ltftPercent, mapKpa,
            voltageV, combinedFuelTrimPct, egtTempC, dpfSootPct, hvSocPct,
            steeringAngleDeg, tpmsMinPsi, tpmsMaxPsi, gpsLat, gpsLon,
        ).size
        return core + strings.toLong() + numericCount.toLong() * 8L
    }
}

data class VitalMetricDelta(
    val metricId: String,
    val label: String,
    val unit: String,
    val aggregation: String,
    val baselineValue: Double?,
    val targetValue: Double?,
    val delta: Double?,
    val deltaPercent: Double?,
    val severity: DiscrepancySeverity,
    val insight: String,
)

data class TripComparisonReport(
    val baselineLabel: String,
    val targetLabel: String,
    val isHistoryBaseline: Boolean,
    val baselineTripId: Long?,
    val targetTripId: Long,
    val vehicleLabel: String,
    val baselineSampleCount: Int,
    val targetSampleCount: Int,
    val deltas: List<VitalMetricDelta>,
    val newDtcs: List<String>,
    val clearedDtcs: List<String>,
    val overallSeverity: DiscrepancySeverity,
    val headlineSummary: String,
    val recommendation: String,
)

data class IntervalForecastRow(
    val intervalSec: Int,
    val logsPerHour: Double,
    val logsPer30MinTrip: Int,
    val bytesPerHour: Long,
    val mbPerMonthDailyHour: Double,
    val maxHoursInQuota: Double,
)

data class VehicleStorageBreakdown(
    val vehicleKey: String,
    val vehicleLabel: String,
    val tripCount: Int,
    val snapshotCount: Int,
    val estimatedBytes: Long,
)

data class VitalSnapshotStorageStats(
    val tripCount: Int = 0,
    val snapshotCount: Int = 0,
    val totalEstimatedBytes: Long = 0L,
    val actualDbFileBytes: Long = 0L,
    val otherTablesApproxBytes: Long = 0L,
    val maxStorageBytes: Long = VitalLogRetentionConfig.DEFAULT.maxStorageBytes,
    val maxSnapshots: Int = VitalLogRetentionConfig.DEFAULT.maxSnapshots,
    val maxTrips: Int = VitalLogRetentionConfig.DEFAULT.maxTrips,
    val avgBytesPerSnapshot: Long = VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_SNAPSHOT,
    val oldestTimestampMs: Long? = null,
    val newestTimestampMs: Long? = null,
    val logsPerHour: Double = 60.0,
    val logsPer30MinTrip: Int = 30,
    val logsPer2HourTrip: Int = 120,
    val bytesPerHour: Long = 60L * VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_SNAPSHOT,
    val remainingSnapshotsInQuota: Int = VitalLogRetentionConfig.DEFAULT.maxSnapshots,
    val remainingHoursAtInterval: Double = 83.0,
    val perVehicle: List<VehicleStorageBreakdown> = emptyList(),
) {
    val usageFractionByBytes: Float
        get() = if (maxStorageBytes <= 0L) 0f
        else (totalEstimatedBytes.toDouble() / maxStorageBytes.toDouble()).toFloat().coerceIn(0f, 1f)

    val usageFractionByRows: Float
        get() = if (maxSnapshots <= 0) 0f
        else (snapshotCount.toDouble() / maxSnapshots.toDouble()).toFloat().coerceIn(0f, 1f)

    val dominantUsageFraction: Float
        get() = max(usageFractionByBytes, usageFractionByRows)
}

object VitalStorageMath {
    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "${bytes.coerceAtLeast(0L)} B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }

    fun buildForecastRow(
        intervalSec: Int,
        config: VitalLogRetentionConfig,
        avgBytesPerSnapshot: Long = VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_SNAPSHOT,
    ): IntervalForecastRow {
        val safeInterval = intervalSec.coerceAtLeast(1)
        val safeAvgBytes = avgBytesPerSnapshot.coerceAtLeast(64L)
        val logsPerHour = 3600.0 / safeInterval.toDouble()
        val logsPer30Min = (1800.0 / safeInterval.toDouble()).roundToInt().coerceAtLeast(1)
        val bytesPerHour = (logsPerHour * safeAvgBytes).toLong()
        val mbPerMonthDailyHour = (bytesPerHour * 30.0) / (1024.0 * 1024.0)
        val maxHoursByBytes = if (bytesPerHour > 0L) config.maxStorageBytes.toDouble() / bytesPerHour.toDouble() else 0.0
        val maxHoursByRows = if (logsPerHour > 0.0) config.maxSnapshots.toDouble() / logsPerHour else 0.0
        return IntervalForecastRow(
            intervalSec = safeInterval,
            logsPerHour = logsPerHour,
            logsPer30MinTrip = logsPer30Min,
            bytesPerHour = bytesPerHour,
            mbPerMonthDailyHour = mbPerMonthDailyHour,
            maxHoursInQuota = minOf(maxHoursByBytes, maxHoursByRows),
        )
    }

    fun buildStats(
        config: VitalLogRetentionConfig,
        trips: List<VitalTripRecord>,
        snapshotCount: Int,
        snapshotBytesSum: Long,
        tripBytesSum: Long,
        actualDbFileBytes: Long,
        oldestTimestampMs: Long?,
        newestTimestampMs: Long?,
        perVehicleSnapshotUsage: Map<String, Pair<Int, Long>> = emptyMap(),
    ): VitalSnapshotStorageStats {
        val norm = config.normalized()
        val avgSnapBytes = if (snapshotCount > 0 && snapshotBytesSum > 0L) {
            (snapshotBytesSum / snapshotCount.toLong()).coerceAtLeast(64L)
        } else {
            VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_SNAPSHOT
        }
        val totalEst = (snapshotBytesSum + tripBytesSum).coerceAtLeast(0L)
        val otherApprox = (actualDbFileBytes - totalEst).coerceAtLeast(0L)
        val forecast = buildForecastRow(norm.intervalSec, norm, avgSnapBytes)
        val remainingByRows = (norm.maxSnapshots - snapshotCount).coerceAtLeast(0)
        val remainingByBytes = ((norm.maxStorageBytes - totalEst).coerceAtLeast(0L) / avgSnapBytes).toInt()
        val remainingSnaps = minOf(remainingByRows, remainingByBytes)
        val remainingHours = if (forecast.logsPerHour > 0.0) remainingSnaps.toDouble() / forecast.logsPerHour else 0.0

        val perVehicle = trips.groupBy { it.vehicleKey }.map { (vKey, list) ->
            val snapUsage = perVehicleSnapshotUsage[vKey]
            val vSnapCount = snapUsage?.first ?: list.sumOf { it.sampleCount }
            val vSnapBytes = snapUsage?.second ?: 0L
            val vTripHeaderBytes = list.sumOf { it.estimatedBytes }
            VehicleStorageBreakdown(
                vehicleKey = vKey,
                vehicleLabel = list.maxByOrNull { it.startedAtMs }?.vehicleLabel ?: vKey,
                tripCount = list.size,
                snapshotCount = vSnapCount,
                estimatedBytes = if (snapUsage != null) vSnapBytes + vTripHeaderBytes else vTripHeaderBytes,
            )
        }.sortedByDescending { it.estimatedBytes }

        return VitalSnapshotStorageStats(
            tripCount = trips.size,
            snapshotCount = snapshotCount,
            totalEstimatedBytes = totalEst,
            actualDbFileBytes = actualDbFileBytes,
            otherTablesApproxBytes = otherApprox,
            maxStorageBytes = norm.maxStorageBytes,
            maxSnapshots = norm.maxSnapshots,
            maxTrips = norm.maxTrips,
            avgBytesPerSnapshot = avgSnapBytes,
            oldestTimestampMs = oldestTimestampMs,
            newestTimestampMs = newestTimestampMs,
            logsPerHour = forecast.logsPerHour,
            logsPer30MinTrip = forecast.logsPer30MinTrip,
            logsPer2HourTrip = (7200.0 / norm.intervalSec.toDouble()).roundToInt().coerceAtLeast(1),
            bytesPerHour = forecast.bytesPerHour,
            remainingSnapshotsInQuota = remainingSnaps,
            remainingHoursAtInterval = remainingHours,
            perVehicle = perVehicle,
        )
    }

    fun formatDuration(sec: Long): String {
        val safe = sec.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return when {
            h > 0L -> String.format(Locale.US, "%dh %02dm", h, m)
            m > 0L -> String.format(Locale.US, "%dm %02ds", m, s)
            else -> "${s}s"
        }
    }
}
