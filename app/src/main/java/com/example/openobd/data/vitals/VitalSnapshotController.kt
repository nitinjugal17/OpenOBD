package com.example.openobd.data.vitals

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.openobd.data.local.OpenObdRepository
import com.example.openobd.domain.vitals.MultiTripDiscrepancyAnalyzer
import com.example.openobd.domain.vitals.TripComparisonReport
import com.example.openobd.domain.vitals.VehicleVitalSnapshot
import com.example.openobd.domain.vitals.VitalLogRetentionConfig
import com.example.openobd.domain.vitals.VitalSnapshotExporter
import com.example.openobd.domain.vitals.VitalSnapshotStorageStats
import com.example.openobd.domain.vitals.VitalSnapshotTrigger
import com.example.openobd.domain.vitals.VitalStorageMath
import com.example.openobd.domain.vitals.VitalTripRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Snapshot input payload passed from live OBD polling / connect / disconnect hooks without
 * issuing ANY extra OBD bus requests.
 */
data class LiveVitalSampleInput(
    val timestampMs: Long = System.currentTimeMillis(),
    val vehicleLabel: String,
    val vin: String = "",
    val fuelType: String = "UNKNOWN",
    val adapterName: String = "",
    val protocolName: String = "",
    val isSimulated: Boolean = false,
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
    val egtTempC: Double? = null,
    val dpfSootPct: Double? = null,
    val hvSocPct: Double? = null,
    val steeringAngleDeg: Double? = null,
    val tpmsMinPsi: Double? = null,
    val tpmsMaxPsi: Double? = null,
    val tpmsAlertCount: Int = 0,
    val gpsLat: Double? = null,
    val gpsLon: Double? = null,
    val dtcCodes: List<String> = emptyList(),
    val anomalyCount: Int = 0,
    val hasCriticalAnomaly: Boolean = false,
)

data class VitalRecorderLiveState(
    val activeTripId: Long? = null,
    val activeTripStartedAtMs: Long? = null,
    val activeTripVehicleLabel: String = "",
    val activeTripSampleCount: Int = 0,
    val activeTripIsSimulated: Boolean = false,
    val lastSavedAtMs: Long? = null,
    val lastTriggerLabel: String = "",
    val nextScheduledAtMs: Long? = null,
    val skippedSimulatedCount: Int = 0,
    val storageStats: VitalSnapshotStorageStats = VitalSnapshotStorageStats(),
)

/**
 * Thread-safe multi-trip vital snapshot recorder, auto-pruner, discrepancy comparator & exporter.
 * Serializes all DB writes & rollover calculations behind a single [Mutex] on [Dispatchers.IO].
 */
class VitalSnapshotController(
    context: Context,
    private val repository: OpenObdRepository,
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    private var activeTrip: VitalTripRecord? = null
    private var lastIntervalWriteMs: Long = 0L
    private var lastEventWriteMs: Long = 0L
    private var lastKnownDtcs: Set<String> = emptySet()
    private var writesSincePrune: Int = 0
    private var voltSum = 0.0
    private var voltCount = 0
    private var stftSum = 0.0
    private var stftCount = 0
    private var ltftSum = 0.0
    private var ltftCount = 0

    private val _liveState = MutableStateFlow(VitalRecorderLiveState())
    val liveState: StateFlow<VitalRecorderLiveState> = _liveState.asStateFlow()

    suspend fun refreshStorageStats(config: VitalLogRetentionConfig) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val stats = computeStorageStats(config)
            _liveState.update { it.copy(storageStats = stats) }
        }
    }

    suspend fun startOrResetSession(
        input: LiveVitalSampleInput,
        config: VitalLogRetentionConfig,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val norm = config.normalized()
            closeActiveTripLocked(nowMs = input.timestampMs, finalInput = null, config = norm)
            if (input.isSimulated && !norm.includeSimulated) {
                _liveState.value = _liveState.value.copy(
                    activeTripId = null,
                    activeTripStartedAtMs = null,
                    activeTripVehicleLabel = "",
                    activeTripSampleCount = 0,
                    activeTripIsSimulated = false,
                    nextScheduledAtMs = null,
                    skippedSimulatedCount = _liveState.value.skippedSimulatedCount + 1,
                )
                return@withLock
            }
            if (!norm.autoRecordEnabled) {
                _liveState.value = _liveState.value.copy(
                    activeTripId = null,
                    activeTripStartedAtMs = null,
                    activeTripVehicleLabel = input.vehicleLabel,
                    activeTripSampleCount = 0,
                    activeTripIsSimulated = input.isSimulated,
                    nextScheduledAtMs = null,
                )
                return@withLock
            }
            ensureActiveTripLocked(input)
            if (norm.saveOnConnectAndDisconnect) {
                writeSnapshotLocked(input, VitalSnapshotTrigger.CONNECT, norm, force = true)
            }
            val nextAt = input.timestampMs + norm.intervalSec * 1000L
            updateLiveStateLocked(norm, nextAt, VitalSnapshotTrigger.CONNECT.label)
        }
    }

    /**
     * Ingests a live OBD telemetry sample emitted by `MainDiagnosticViewModel.startPolling(...)`.
     * Writes strictly at `config.intervalSec` (plus debounced DTC / critical-anomaly events).
     */
    suspend fun onTelemetrySample(
        input: LiveVitalSampleInput,
        config: VitalLogRetentionConfig,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val norm = config.normalized()
            if (input.isSimulated && !norm.includeSimulated) {
                if (activeTrip?.isSimulated == true) {
                    closeActiveTripLocked(input.timestampMs, null, norm)
                }
                return@withLock
            }
            if (!norm.autoRecordEnabled) {
                if (_liveState.value.nextScheduledAtMs != null) {
                    _liveState.value = _liveState.value.copy(nextScheduledAtMs = null)
                }
                return@withLock
            }

            // If vehicle identity updated (e.g. VIN decoded 5s after connect), upgrade active trip key cleanly
            val curTrip = activeTrip
            val newKey = resolveVehicleKey(input.vin, input.vehicleLabel)
            if (curTrip == null) {
                ensureActiveTripLocked(input)
            } else if (curTrip.vin.isBlank() && input.vin.isNotBlank()) {
                val upgraded = curTrip.copy(
                    vin = input.vin.trim().uppercase(Locale.US),
                    vehicleKey = newKey,
                    vehicleLabel = input.vehicleLabel.ifBlank { curTrip.vehicleLabel },
                    fuelType = if (input.fuelType != "UNKNOWN") input.fuelType else curTrip.fuelType,
                    protocolName = input.protocolName.ifBlank { curTrip.protocolName },
                )
                repository.updateVitalTrip(upgraded)
                activeTrip = upgraded
            } else if (curTrip.vehicleKey != newKey && input.vin.isNotBlank()) {
                closeActiveTripLocked(input.timestampMs, null, norm)
                ensureActiveTripLocked(input)
            }

            val dtcSet = input.dtcCodes.map { it.trim().uppercase(Locale.US) }.filter { it.isNotEmpty() }.toSet()
            val hasNewDtc = (dtcSet - lastKnownDtcs).isNotEmpty()
            val elapsedSinceIntervalMs = input.timestampMs - lastIntervalWriteMs
            val intervalMs = norm.intervalSec * 1000L
            val canEventWrite = norm.saveOnDtcOrCriticalAnomaly &&
                (input.timestampMs - lastEventWriteMs) >= EVENT_DEBOUNCE_MS

            val trigger: VitalSnapshotTrigger? = when {
                lastIntervalWriteMs == 0L -> VitalSnapshotTrigger.CONNECT
                elapsedSinceIntervalMs >= intervalMs -> VitalSnapshotTrigger.INTERVAL
                hasNewDtc && canEventWrite -> VitalSnapshotTrigger.DTC_EVENT
                input.hasCriticalAnomaly && canEventWrite -> VitalSnapshotTrigger.ANOMALY
                else -> null
            }

            if (trigger != null) {
                lastKnownDtcs = dtcSet
                writeSnapshotLocked(input, trigger, norm, force = false)
                val nextAt = lastIntervalWriteMs + intervalMs
                updateLiveStateLocked(norm, nextAt, trigger.label)
            } else {
                // Only prune cleared DTCs so newly appeared DTCs inside the 15s debounce window
                // still trigger a DTC_EVENT snapshot once the debounce expires.
                lastKnownDtcs = lastKnownDtcs.intersect(dtcSet)
                val nextAt = if (lastIntervalWriteMs > 0L) lastIntervalWriteMs + intervalMs else input.timestampMs + intervalMs
                if (_liveState.value.nextScheduledAtMs != nextAt) {
                    _liveState.update { it.copy(nextScheduledAtMs = nextAt) }
                }
            }
        }
    }

    suspend fun captureManualSnapshot(
        input: LiveVitalSampleInput,
        config: VitalLogRetentionConfig,
    ): Result<VehicleVitalSnapshot> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val norm = config.normalized()
                ensureActiveTripLocked(input)
                val saved = writeSnapshotLocked(input, VitalSnapshotTrigger.MANUAL, norm, force = true)
                    ?: return@withLock Result.failure(IllegalStateException("Could not write vital snapshot."))
                val nextAt = if (norm.autoRecordEnabled) lastIntervalWriteMs + norm.intervalSec * 1000L else null
                updateLiveStateLocked(norm, nextAt, VitalSnapshotTrigger.MANUAL.label)
                Result.success(saved)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    suspend fun endSession(
        finalInput: LiveVitalSampleInput?,
        config: VitalLogRetentionConfig,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val norm = config.normalized()
            closeActiveTripLocked(
                nowMs = finalInput?.timestampMs ?: System.currentTimeMillis(),
                finalInput = finalInput,
                config = norm,
            )
            val stats = computeStorageStats(norm)
            _liveState.value = _liveState.value.copy(
                activeTripId = null,
                activeTripStartedAtMs = null,
                activeTripVehicleLabel = "",
                activeTripSampleCount = 0,
                activeTripIsSimulated = false,
                nextScheduledAtMs = null,
                storageStats = stats,
            )
        }
    }

    suspend fun compareTrips(baselineTripId: Long, targetTripId: Long): TripComparisonReport? =
        withContext(Dispatchers.IO) {
            val baseTrip = repository.getVitalTripById(baselineTripId) ?: return@withContext null
            val targetTrip = repository.getVitalTripById(targetTripId) ?: return@withContext null
            val baseSamples = repository.getSnapshotsForTrip(baselineTripId)
            val targetSamples = repository.getSnapshotsForTrip(targetTripId)
            MultiTripDiscrepancyAnalyzer.compareTrips(baseTrip, baseSamples, targetTrip, targetSamples)
        }

    suspend fun compareAgainstHistory(targetTripId: Long): TripComparisonReport? =
        withContext(Dispatchers.IO) {
            val targetTrip = repository.getVitalTripById(targetTripId) ?: return@withContext null
            val targetSamples = repository.getSnapshotsForTrip(targetTripId)
            val allTrips = repository.getAllVitalTrips()
            val priors = allTrips.filter { it.id != targetTripId && it.vehicleKey == targetTrip.vehicleKey }
                .take(20)
            val priorMap = priors.associate { t -> t.id to repository.getSnapshotsForTrip(t.id) }
            MultiTripDiscrepancyAnalyzer.compareAgainstVehicleHistory(targetTrip, targetSamples, priors, priorMap)
        }

    suspend fun pruneToQuota(config: VitalLogRetentionConfig): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val deleted = enforceRetentionLocked(config.normalized())
            _liveState.value = _liveState.value.copy(storageStats = computeStorageStats(config.normalized()))
            deleted
        }
    }

    suspend fun deleteTrip(tripId: Long, config: VitalLogRetentionConfig) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (activeTrip?.id == tripId) {
                activeTrip = null
                lastIntervalWriteMs = 0L
                resetRunningSums()
            }
            repository.deleteVitalTrip(tripId)
            _liveState.value = _liveState.value.copy(
                activeTripId = activeTrip?.id,
                storageStats = computeStorageStats(config.normalized()),
            )
        }
    }

    suspend fun clearAll(config: VitalLogRetentionConfig) = withContext(Dispatchers.IO) {
        mutex.withLock {
            activeTrip = null
            lastIntervalWriteMs = 0L
            lastEventWriteMs = 0L
            lastKnownDtcs = emptySet()
            resetRunningSums()
            repository.clearAllVitalTrips()
            _liveState.value = VitalRecorderLiveState(
                storageStats = computeStorageStats(config.normalized()),
            )
        }
    }

    suspend fun buildExportShareIntent(
        tripId: Long? = null,
        asJson: Boolean = false,
        comparisonReport: TripComparisonReport? = null,
    ): Intent? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(appContext.cacheDir, "vital_exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val (fileName, mimeType, body) = when {
                comparisonReport != null -> Triple(
                    "openobd_trip_diff_$stamp.csv",
                    "text/csv",
                    VitalSnapshotExporter.exportComparisonToCsv(comparisonReport),
                )
                asJson -> {
                    val trips = if (tripId != null) listOfNotNull(repository.getVitalTripById(tripId)) else repository.getAllVitalTrips()
                    val snaps = if (tripId != null) repository.getSnapshotsForTrip(tripId) else repository.getAllVitalSnapshots()
                    Triple(
                        "openobd_vitals_${tripId?.let { "trip${it}_" } ?: "all_"}$stamp.json",
                        "application/json",
                        VitalSnapshotExporter.exportToJson(trips, snaps),
                    )
                }
                else -> {
                    val trips = if (tripId != null) listOfNotNull(repository.getVitalTripById(tripId)) else repository.getAllVitalTrips()
                    val snaps = if (tripId != null) repository.getSnapshotsForTrip(tripId) else repository.getAllVitalSnapshots()
                    Triple(
                        "openobd_vitals_${tripId?.let { "trip${it}_" } ?: "all_"}$stamp.csv",
                        "text/csv",
                        VitalSnapshotExporter.exportSnapshotsToCsv(trips.associateBy { it.id }, snaps),
                    )
                }
            }
            val file = File(dir, fileName)
            file.writeText(body, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Vital Snapshots ($fileName)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private suspend fun ensureActiveTripLocked(input: LiveVitalSampleInput): VitalTripRecord {
        activeTrip?.let { return it }
        resetRunningSums()
        val vKey = resolveVehicleKey(input.vin, input.vehicleLabel)
        val dtcList = input.dtcCodes.map { it.trim().uppercase(Locale.US) }.filter { it.isNotEmpty() }.distinct()
        val trip = VitalTripRecord(
            tripKey = "${vKey}_${input.timestampMs}",
            vehicleKey = vKey,
            vehicleLabel = input.vehicleLabel.ifBlank { "Connected Vehicle" },
            vin = input.vin.trim().uppercase(Locale.US),
            fuelType = input.fuelType,
            adapterName = input.adapterName,
            protocolName = input.protocolName,
            isSimulated = input.isSimulated,
            startedAtMs = input.timestampMs,
            dtcCodesAtStart = dtcList,
            dtcCodesAtEnd = dtcList,
            estimatedBytes = VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_TRIP,
        )
        val newId = repository.insertVitalTrip(trip)
        val persisted = trip.copy(id = newId)
        activeTrip = persisted
        lastKnownDtcs = dtcList.toSet()
        lastIntervalWriteMs = 0L
        return persisted
    }

    private suspend fun writeSnapshotLocked(
        input: LiveVitalSampleInput,
        trigger: VitalSnapshotTrigger,
        config: VitalLogRetentionConfig,
        force: Boolean,
    ): VehicleVitalSnapshot? {
        val trip = ensureActiveTripLocked(input)
        val combinedTrim = if (input.stftPercent != null && input.ltftPercent != null) {
            input.stftPercent + input.ltftPercent
        } else {
            null
        }
        val cleanDtcs = input.dtcCodes.map { it.trim().uppercase(Locale.US) }.filter { it.isNotEmpty() }.distinct()
        val draft = VehicleVitalSnapshot(
            tripId = trip.id,
            timestampMs = input.timestampMs,
            elapsedSec = ((input.timestampMs - trip.startedAtMs).coerceAtLeast(0L)) / 1000L,
            vehicleKey = trip.vehicleKey,
            triggerReason = trigger.name,
            rpm = input.rpm,
            speedKmh = input.speedKmh,
            coolantTempC = input.coolantTempC,
            intakeAirTempC = input.intakeAirTempC,
            mafGramsPerSec = input.mafGramsPerSec,
            throttlePercent = input.throttlePercent,
            engineLoadPercent = input.engineLoadPercent,
            stftPercent = input.stftPercent,
            ltftPercent = input.ltftPercent,
            mapKpa = input.mapKpa,
            voltageV = input.voltageV,
            combinedFuelTrimPct = combinedTrim,
            egtTempC = input.egtTempC,
            dpfSootPct = input.dpfSootPct,
            hvSocPct = input.hvSocPct,
            steeringAngleDeg = input.steeringAngleDeg,
            tpmsMinPsi = input.tpmsMinPsi,
            tpmsMaxPsi = input.tpmsMaxPsi,
            tpmsAlertCount = input.tpmsAlertCount,
            gpsLat = input.gpsLat,
            gpsLon = input.gpsLon,
            dtcCount = cleanDtcs.size,
            dtcCodesCsv = cleanDtcs.joinToString(","),
            anomalyCount = input.anomalyCount,
        )
        val payloadBytes = draft.estimateSerializedBytes()
        val snap = draft.copy(payloadBytes = payloadBytes)
        val snapId = repository.insertVitalSnapshot(snap)

        if (trigger == VitalSnapshotTrigger.INTERVAL || trigger == VitalSnapshotTrigger.CONNECT || force) {
            lastIntervalWriteMs = input.timestampMs
        }
        if (trigger == VitalSnapshotTrigger.DTC_EVENT || trigger == VitalSnapshotTrigger.ANOMALY) {
            lastEventWriteMs = input.timestampMs
        }

        // Update running rollups on active trip
        input.voltageV?.let { voltSum += it; voltCount++ }
        input.stftPercent?.let { stftSum += it; stftCount++ }
        input.ltftPercent?.let { ltftSum += it; ltftCount++ }
        val updatedTrip = trip.copy(
            sampleCount = trip.sampleCount + 1,
            dtcCodesAtEnd = if (cleanDtcs.isNotEmpty() || input.dtcCodes.isEmpty()) cleanDtcs else trip.dtcCodesAtEnd,
            peakCoolantC = maxOpt(trip.peakCoolantC, input.coolantTempC),
            minVoltageV = minOpt(trip.minVoltageV, input.voltageV),
            avgVoltageV = if (voltCount > 0) voltSum / voltCount else trip.avgVoltageV,
            peakRpm = maxOpt(trip.peakRpm, input.rpm),
            peakSpeedKmh = maxOpt(trip.peakSpeedKmh, input.speedKmh),
            avgStftPct = if (stftCount > 0) stftSum / stftCount else trip.avgStftPct,
            avgLtftPct = if (ltftCount > 0) ltftSum / ltftCount else trip.avgLtftPct,
            peakEgtC = maxOpt(trip.peakEgtC, input.egtTempC),
            peakDpfSootPct = maxOpt(trip.peakDpfSootPct, input.dpfSootPct),
            // Keep estimatedBytes strictly as trip header row size; snapshot bytes live in vital_snapshots.payloadBytes
            estimatedBytes = VitalLogRetentionConfig.DEFAULT_EST_BYTES_PER_TRIP,
        )
        repository.updateVitalTrip(updatedTrip)
        activeTrip = updatedTrip

        writesSincePrune++
        if (writesSincePrune >= PRUNE_CHECK_EVERY_N_WRITES) {
            writesSincePrune = 0
            enforceRetentionLocked(config)
        }
        return snap.copy(id = snapId)
    }

    private suspend fun closeActiveTripLocked(
        nowMs: Long,
        finalInput: LiveVitalSampleInput?,
        config: VitalLogRetentionConfig,
    ) {
        val trip = activeTrip ?: return
        if (finalInput != null && config.autoRecordEnabled && config.saveOnConnectAndDisconnect &&
            (!finalInput.isSimulated || config.includeSimulated)
        ) {
            writeSnapshotLocked(finalInput, VitalSnapshotTrigger.DISCONNECT, config, force = true)
        }
        val latest = activeTrip ?: trip
        if (latest.sampleCount == 0) {
            repository.deleteVitalTrip(latest.id)
        } else {
            repository.updateVitalTrip(latest.copy(endedAtMs = nowMs.coerceAtLeast(latest.startedAtMs)))
        }
        activeTrip = null
        lastIntervalWriteMs = 0L
        lastEventWriteMs = 0L
        lastKnownDtcs = emptySet()
        resetRunningSums()
        enforceRetentionLocked(config)
    }

    private suspend fun enforceRetentionLocked(config: VitalLogRetentionConfig): Int {
        var deleted = 0
        repository.deleteEmptyCompletedVitalTrips()

        val rowCount = repository.countVitalSnapshots()
        if (rowCount > config.maxSnapshots) {
            val excess = rowCount - config.maxSnapshots
            repository.deleteOldestVitalSnapshots(excess)
            deleted += excess
        }

        val snapBytes = repository.sumVitalSnapshotBytes()
        val tripBytes = repository.sumVitalTripBytes()
        val totalBytes = snapBytes + tripBytes
        if (totalBytes > config.maxStorageBytes) {
            val countNow = repository.countVitalSnapshots().coerceAtLeast(1)
            val avgBytes = (snapBytes / countNow.toLong()).coerceAtLeast(128L)
            val bytesExcess = totalBytes - config.maxStorageBytes
            val toDrop = ((bytesExcess + avgBytes - 1L) / avgBytes).toInt().coerceAtLeast(1)
            repository.deleteOldestVitalSnapshots(toDrop)
            deleted += toDrop
        }

        val tripCount = repository.countVitalTrips()
        if (tripCount > config.maxTrips) {
            val excessTrips = tripCount - config.maxTrips
            repository.deleteOldestCompletedVitalTrips(excessTrips)
        }
        if (deleted > 0) {
            repository.deleteEmptyCompletedVitalTrips()
            activeTrip?.let { cur ->
                val actualRows = repository.getSnapshotsForTrip(cur.id).size
                if (actualRows != cur.sampleCount) {
                    val synced = cur.copy(sampleCount = actualRows)
                    repository.updateVitalTrip(synced)
                    activeTrip = synced
                }
            }
        }
        return deleted
    }

    private suspend fun computeStorageStats(config: VitalLogRetentionConfig): VitalSnapshotStorageStats {
        val trips = repository.getAllVitalTrips()
        val snapCount = repository.countVitalSnapshots()
        val snapBytes = repository.sumVitalSnapshotBytes()
        val tripBytes = repository.sumVitalTripBytes()
        val perVehicleUsage = repository.getVitalSnapshotUsageByVehicle()
        val oldest = repository.getOldestVitalSnapshotTimestamp()
        val newest = repository.getNewestVitalSnapshotTimestamp()
        val dbFile = appContext.getDatabasePath("openobd_ai.db")
        val walFile = File(dbFile.absolutePath + "-wal")
        val dbBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
            (if (walFile.exists()) walFile.length() else 0L)
        return VitalStorageMath.buildStats(
            config = config,
            trips = trips,
            snapshotCount = snapCount,
            snapshotBytesSum = snapBytes,
            tripBytesSum = tripBytes,
            actualDbFileBytes = dbBytes,
            oldestTimestampMs = oldest,
            newestTimestampMs = newest,
            perVehicleSnapshotUsage = perVehicleUsage,
        )
    }

    private suspend fun updateLiveStateLocked(
        config: VitalLogRetentionConfig,
        nextAtMs: Long?,
        triggerLabel: String,
    ) {
        val trip = activeTrip
        val stats = computeStorageStats(config)
        _liveState.value = _liveState.value.copy(
            activeTripId = trip?.id,
            activeTripStartedAtMs = trip?.startedAtMs,
            activeTripVehicleLabel = trip?.vehicleLabel.orEmpty(),
            activeTripSampleCount = trip?.sampleCount ?: 0,
            activeTripIsSimulated = trip?.isSimulated == true,
            lastSavedAtMs = System.currentTimeMillis(),
            lastTriggerLabel = triggerLabel,
            nextScheduledAtMs = nextAtMs,
            storageStats = stats,
        )
    }

    private fun resetRunningSums() {
        voltSum = 0.0; voltCount = 0
        stftSum = 0.0; stftCount = 0
        ltftSum = 0.0; ltftCount = 0
    }

    private fun resolveVehicleKey(vin: String, label: String): String {
        val cleanVin = vin.trim().uppercase(Locale.US)
        if (cleanVin.length >= 11) return cleanVin
        return label.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]+"), "_").ifBlank { "UNKNOWN_VEHICLE" }
    }

    private fun maxOpt(a: Double?, b: Double?): Double? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    private fun minOpt(a: Double?, b: Double?): Double? = when {
        a == null -> b
        b == null -> a
        else -> minOf(a, b)
    }

    companion object {
        private const val EVENT_DEBOUNCE_MS = 15_000L
        private const val PRUNE_CHECK_EVERY_N_WRITES = 20
    }
}
