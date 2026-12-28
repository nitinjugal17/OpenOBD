package com.example.openobd.data.electrical

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.openobd.data.local.OpenObdRepository
import com.example.openobd.data.logging.ObdSessionLogger
import com.example.openobd.domain.battery.BatteryConfig
import com.example.openobd.domain.battery.BatteryWaveformSample
import com.example.openobd.domain.car3d.ModulePowerBreakdown
import com.example.openobd.domain.electrical.AmpMeasurementBasis
import com.example.openobd.domain.electrical.CrankBreakoutEventRecord
import com.example.openobd.domain.electrical.CrankWaveformPoint
import com.example.openobd.domain.electrical.ElectricalExporter
import com.example.openobd.domain.electrical.ElectricalPowerAndCrankEngine
import com.example.openobd.domain.electrical.ElectricalTripSummaryRecord
import com.example.openobd.domain.electrical.LiveElectricalSnapshot
import com.example.openobd.domain.obd.DetectedFuelType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thread-safe controller managing continuous live electrical monitoring (amps used vs alternator
 * generation vs net battery flow), automatic post-connect crank breakout detection, persistent
 * Room storage of crank events & per-trip amp summaries, session log mirroring, and CSV/JSON export.
 */
class ElectricalMonitorController(
    context: Context,
    private val repository: OpenObdRepository,
    private val sessionLogger: ObdSessionLogger? = null,
) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val monitor = ElectricalPowerAndCrankEngine.LiveCrankBreakoutMonitor()

    private val _liveSnapshot = MutableStateFlow(LiveElectricalSnapshot())
    val liveSnapshot: StateFlow<LiveElectricalSnapshot> = _liveSnapshot.asStateFlow()

    private var lastTripPersistMs: Long = 0L
    private var lastLoggedWatchStatus: String = "IDLE"

    suspend fun onVehicleConnected(
        vehicleLabel: String,
        vin: String,
        adapterName: String,
        protocolName: String,
        isSimulated: Boolean,
        isAutoReconnect: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val vKey = resolveVehicleKey(vin, vehicleLabel)
            if (isAutoReconnect && monitor.currentSessionKey().isNotBlank()) {
                // Keep session & crank-breakout capture alive across reconnects to capture exact outage ms!
                monitor.updateIdentity(vKey, vehicleLabel, vin, protocolName)
                sessionLogger?.log("CRANK_REC", "Auto-reconnected to $adapterName — resuming electrical session")
                return@withLock
            }
            val sessionKey = "${vKey}_${nowMs}"
            monitor.startSession(
                sessionKey = sessionKey,
                vehicleKey = vKey,
                vehicleLabel = vehicleLabel.ifBlank { if (isSimulated) "Demo Vehicle" else "Connected Vehicle" },
                vin = vin,
                adapterName = adapterName,
                protocolName = protocolName,
                isSimulated = isSimulated,
                nowMs = nowMs,
            )
            lastTripPersistMs = 0L
            lastLoggedWatchStatus = "ARMED"
            _liveSnapshot.value = LiveElectricalSnapshot(
                timestampMs = nowMs,
                crankWatchStatus = "ARMED",
                hasLiveVehicle = true,
                isSimulated = isSimulated,
                basis = if (isSimulated) AmpMeasurementBasis.SIMULATED else AmpMeasurementBasis.ESTIMATED,
                statusHeadline = "Connected — watching for crank sag, brownouts & live amps.",
            )
            sessionLogger?.log(
                "AMP_WATCH",
                "Post-connect crank & amp monitor ARMED for ${monitor.currentVehicleLabel()} ($adapterName, $protocolName)",
            )
        }
    }

    suspend fun onTelemetrySample(
        power: ModulePowerBreakdown,
        rpm: Double?,
        vehicleLabel: String,
        vin: String,
        protocolName: String,
        fuelType: DetectedFuelType,
        batteryConfig: BatteryConfig,
        measuredClampBatteryA: Double?,
        measuredResistanceMohm: Double?,
        socHintPct: Double?,
        resetBannerSeen: Boolean,
        isSimulated: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (monitor.currentSessionKey().isBlank()) {
                val vKey = resolveVehicleKey(vin, vehicleLabel)
                monitor.startSession(
                    sessionKey = "${vKey}_${nowMs}",
                    vehicleKey = vKey,
                    vehicleLabel = vehicleLabel.ifBlank { "Connected Vehicle" },
                    vin = vin,
                    adapterName = "",
                    protocolName = protocolName,
                    isSimulated = isSimulated,
                    nowMs = nowMs,
                )
            } else {
                monitor.updateIdentity(
                    vehicleKey = resolveVehicleKey(vin, vehicleLabel),
                    vehicleLabel = vehicleLabel,
                    vin = vin,
                    protocolName = protocolName,
                )
            }

            val (snap, finishedEvent) = monitor.onSample(
                nowMs = nowMs,
                power = power,
                rpm = rpm,
                fuelType = fuelType,
                batteryConfig = batteryConfig,
                measuredClampBatteryA = measuredClampBatteryA,
                measuredResistanceMohm = measuredResistanceMohm,
                socHintPct = socHintPct,
                resetBannerSeen = resetBannerSeen,
            )
            _liveSnapshot.value = snap

            if (snap.crankWatchStatus != lastLoggedWatchStatus) {
                lastLoggedWatchStatus = snap.crankWatchStatus
                sessionLogger?.log(
                    "CRANK_STATE",
                    "state=${snap.crankWatchStatus} V=${snap.busVoltageV?.let { String.format(Locale.US, "%.2f", it) } ?: "--"} draw=${ElectricalPowerAndCrankEngine.formatAmps(snap.ampsUsedA)} gen=${ElectricalPowerAndCrankEngine.formatAmps(snap.ampsGeneratedA)}",
                )
            }

            if (finishedEvent != null) {
                persistCrankEventLocked(finishedEvent)
                persistTripSummaryLocked(nowMs, ended = false)
                lastTripPersistMs = nowMs
            } else if (nowMs - lastTripPersistMs >= TRIP_PERSIST_INTERVAL_MS) {
                persistTripSummaryLocked(nowMs, ended = false)
                lastTripPersistMs = nowMs
            }
        }
    }

    suspend fun onLinkBreakout(
        emptyPolls: Int,
        resetBannerSeen: Boolean,
        isHardDrop: Boolean,
        batteryConfig: BatteryConfig,
        fuelType: DetectedFuelType,
        nowMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (monitor.currentSessionKey().isBlank()) return@withLock
            monitor.onLinkBreakout(
                nowMs = nowMs,
                emptyPolls = emptyPolls,
                resetBannerSeen = resetBannerSeen,
                isHardDrop = isHardDrop,
                batteryConfig = batteryConfig,
                fuelType = fuelType,
            )
            sessionLogger?.log(
                "CRANK_DROP",
                "breakout hard=$isHardDrop emptyPolls=$emptyPolls resetBanner=$resetBannerSeen",
            )
            _liveSnapshot.value = _liveSnapshot.value.copy(
                crankWatchStatus = monitor.watchStatus(nowMs),
            )
        }
    }

    /**
     * Records a manual Cranking Test (from Battery Tester or Crank & Amps screen) using the same
     * physics & breakout analyzer so all crank data shares one unified Room history.
     */
    suspend fun recordManualCrankCapture(
        vehicleLabel: String,
        vin: String,
        adapterName: String,
        protocolName: String,
        samples: List<BatteryWaveformSample>,
        batteryConfig: BatteryConfig,
        measuredResistanceMohm: Double?,
        fuelType: DetectedFuelType,
        isSimulated: Boolean,
        hasMeasuredCurrent: Boolean,
        postAltGenAmpsA: Double?,
        postLoadUsedAmpsA: Double?,
    ): CrankBreakoutEventRecord = withContext(Dispatchers.IO) {
        mutex.withLock {
            val vKey = resolveVehicleKey(vin, vehicleLabel)
            val sKey = monitor.currentSessionKey().ifBlank { "${vKey}_${System.currentTimeMillis()}" }
            val preV = samples.take(2).maxOfOrNull { it.voltageV }
            val pts = samples.map { s ->
                CrankWaveformPoint(
                    offsetMs = s.offsetMs,
                    voltageV = s.voltageV,
                    ampsDrawnA = if (hasMeasuredCurrent && s.currentA != null) kotlin.math.abs(s.currentA) else 0.0,
                )
            }
            val basis = when {
                isSimulated -> AmpMeasurementBasis.SIMULATED
                hasMeasuredCurrent -> AmpMeasurementBasis.MEASURED
                else -> AmpMeasurementBasis.ESTIMATED
            }
            val ev = ElectricalPowerAndCrankEngine.analyzeCrankCapture(
                sessionKey = sKey,
                vehicleKey = vKey,
                vehicleLabel = vehicleLabel.ifBlank { if (isSimulated) "Demo Vehicle" else "Connected Vehicle" },
                vin = vin,
                adapterName = adapterName,
                protocolName = protocolName,
                triggerSource = "MANUAL_TEST",
                rawPoints = pts,
                preCrankVoltageOverrideV = preV,
                batteryConfig = batteryConfig,
                measuredResistanceMohm = measuredResistanceMohm,
                fuelType = fuelType,
                postAltGenAmpsA = postAltGenAmpsA,
                postLoadUsedAmpsA = postLoadUsedAmpsA,
                basis = basis,
                isSimulated = isSimulated,
            )
            persistCrankEventLocked(ev)
            val nowMs = System.currentTimeMillis()
            monitor.recordExternalCrankEvent(ev, nowMs)
            persistTripSummaryLocked(nowMs, ended = false)
            _liveSnapshot.value = _liveSnapshot.value.copy(
                crankCount = monitor.crankCount,
                breakoutCount = monitor.breakoutCount,
                lastCrankMinV = ev.minVoltageV,
                peakCrankAmpsA = ev.peakCrankAmpsA,
                lastCrankCause = ev.cause,
                crankWatchStatus = monitor.watchStatus(nowMs),
            )
            ev
        }
    }

    suspend fun onSessionEnded(
        batteryConfig: BatteryConfig,
        measuredResistanceMohm: Double?,
        fuelType: DetectedFuelType,
        nowMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val pending = monitor.finalizePendingOnDisconnect(
                    nowMs = nowMs,
                    batteryConfig = batteryConfig,
                    measuredResistanceMohm = measuredResistanceMohm,
                    fuelType = fuelType,
                )
                if (pending != null) {
                    persistCrankEventLocked(pending)
                }
                persistTripSummaryLocked(nowMs, ended = true)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Best-effort flush on disconnect
            } finally {
                monitor.resetSession()
                lastTripPersistMs = 0L
                lastLoggedWatchStatus = "IDLE"
                _liveSnapshot.value = LiveElectricalSnapshot()
            }
        }
    }

    suspend fun deleteCrankEvent(id: Long) = withContext(Dispatchers.IO) {
        repository.deleteElectricalCrankEvent(id)
    }

    suspend fun deleteTripSummary(id: Long) = withContext(Dispatchers.IO) {
        repository.deleteElectricalTripSummary(id)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            repository.clearAllElectricalLogs()
        }
    }

    suspend fun buildExportShareIntent(
        asJson: Boolean,
        exportTripsCsv: Boolean = false,
    ): Intent? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(appContext.cacheDir, "electrical_exports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val events = repository.getAllElectricalCrankEvents()
            val trips = repository.getAllElectricalTripSummaries()
            val (fileName, mime, body) = when {
                asJson -> Triple(
                    "openobd_crank_amps_$stamp.json",
                    "application/json",
                    ElectricalExporter.exportBundleToJson(events, trips),
                )
                exportTripsCsv -> Triple(
                    "openobd_amp_trips_$stamp.csv",
                    "text/csv",
                    ElectricalExporter.exportTripSummariesToCsv(trips),
                )
                else -> Triple(
                    "openobd_crank_breakouts_$stamp.csv",
                    "text/csv",
                    ElectricalExporter.exportCrankEventsToCsv(events),
                )
            }
            val file = File(dir, fileName)
            file.writeText(body, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Crank & Amps ($fileName)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.getOrNull()
    }

    private suspend fun persistCrankEventLocked(event: CrankBreakoutEventRecord) {
        repository.saveElectricalCrankEvent(event)
        sessionLogger?.log(
            "CRANK_BREAKOUT",
            "cause=${event.cause.name} trigger=${event.triggerSource} pre=${String.format(Locale.US, "%.2f", event.preCrankVoltageV)}V min=${String.format(Locale.US, "%.2f", event.minVoltageV)}V peak=${String.format(Locale.US, "%.0f", event.peakCrankAmpsA)}A mAh=${String.format(Locale.US, "%.1f", event.crankMahUsed)} outage=${event.outageMs}ms drops=${event.linkDropCount} reset=${event.resetBannerSeen}",
        )
    }

    private suspend fun persistTripSummaryLocked(nowMs: Long, ended: Boolean) {
        val summary = monitor.buildTripSummary(nowMs, ended) ?: return
        repository.upsertElectricalTripSummary(summary)
        if (ended) {
            sessionLogger?.log(
                "AMP_SUMMARY",
                "Trip closed ${summary.durationSec}s used=${ElectricalPowerAndCrankEngine.formatAh(summary.ahUsed)} gen=${ElectricalPowerAndCrankEngine.formatAh(summary.ahGenerated)} net=${ElectricalPowerAndCrankEngine.formatAh(summary.netAh)} cranks=${summary.crankCount} breakouts=${summary.breakoutCount}",
            )
        }
    }

    private fun resolveVehicleKey(vin: String, label: String): String {
        val cleanVin = vin.trim().uppercase(Locale.US)
        if (cleanVin.length >= 11) return cleanVin
        return label.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]+"), "_").ifBlank { "UNKNOWN_VEHICLE" }
    }

    companion object {
        private const val TRIP_PERSIST_INTERVAL_MS = 10_000L
    }
}
