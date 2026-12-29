package com.example.openobd.domain.export

import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.RollingTrendPoint
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.DtcCleanupReport
import com.example.openobd.domain.obd.DtcRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class SessionExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val subtitle: String,
) {
    JSON(
        label = "JSON Log",
        extension = "json",
        mimeType = "application/json",
        subtitle = "Structured telemetry, DTCs, anomalies & ECU metadata",
    ),
    CSV(
        label = "CSV Spreadsheet",
        extension = "csv",
        mimeType = "text/csv",
        subtitle = "Excel / Google Sheets ready table with DTC appendix",
    ),
}

/**
 * Bounded session-wide telemetry recorder holding every polled live snapshot
 * for the current vehicle connection so users can export the full session.
 */
class SessionLogBuffer(private val maxSamples: Int = DEFAULT_MAX_SAMPLES) {
    private val lock = Any()
    private val samples = ArrayDeque<VehicleHealthSnapshot>()
    private var startedAtMs: Long? = null
    private var droppedCount: Int = 0

    fun reset() {
        synchronized(lock) {
            samples.clear()
            startedAtMs = null
            droppedCount = 0
        }
    }

    fun ingest(snapshot: VehicleHealthSnapshot): Int {
        synchronized(lock) {
            if (startedAtMs == null) startedAtMs = snapshot.timestampMs
            samples.addLast(snapshot)
            while (samples.size > maxSamples) {
                samples.removeFirst()
                droppedCount++
            }
            return samples.size
        }
    }

    fun droppedSampleCount(): Int = synchronized(lock) { droppedCount }

    fun snapshot(): List<VehicleHealthSnapshot> = synchronized(lock) { samples.toList() }

    fun sessionStartedAtMs(): Long? = synchronized(lock) { startedAtMs }

    fun size(): Int = synchronized(lock) { samples.size }

    companion object {
        const val DEFAULT_MAX_SAMPLES = 2_000
    }
}

data class SessionExportPayload(
    val exportedAtMs: Long = System.currentTimeMillis(),
    val sessionStartedAtMs: Long? = null,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val vehicleTitle: String = "Unknown Vehicle",
    val vin: String? = null,
    val manufacturer: String? = null,
    val protocolName: String? = null,
    val adapterName: String? = null,
    val connectionLabel: String = "Disconnected",
    val samples: List<VehicleHealthSnapshot> = emptyList(),
    val dtcs: List<DtcRecord> = emptyList(),
    val anomalies: List<AnomalyAlert> = emptyList(),
    val cleanupReport: DtcCleanupReport? = null,
)

@Serializable
private data class JsonSessionExport(
    val schemaVersion: Int = 1,
    val metadata: JsonExportMetadata,
    val summary: JsonExportSummary,
    val dtcs: List<JsonDtcEntry>,
    val anomalies: List<JsonAnomalyEntry>,
    val lastDtcCleanup: JsonCleanupSummary? = null,
    val telemetry: List<JsonTelemetrySample>,
)

@Serializable
private data class JsonExportMetadata(
    val exportedAtIso: String,
    val sessionStartedAtIso: String?,
    val unitSystem: String,
    val vehicle: String,
    val vin: String?,
    val manufacturer: String?,
    val protocol: String?,
    val adapter: String?,
    val connectionState: String,
)

@Serializable
private data class JsonExportSummary(
    val telemetrySampleCount: Int,
    val sessionDurationSec: Double,
    val dtcCount: Int,
    val anomalyCount: Int,
)

@Serializable
private data class JsonDtcEntry(
    val code: String,
    val mode: String,
    val system: String,
    val description: String,
)

@Serializable
private data class JsonAnomalyEntry(
    val ruleId: String,
    val severity: String,
    val title: String,
    val summary: String,
    val evidenceReading: String,
    val triggeredAtIso: String,
)

@Serializable
private data class JsonCleanupSummary(
    val outcome: String,
    val summary: String,
    val beforeStored: Int,
    val afterStored: Int,
    val beforePending: Int,
    val afterPending: Int,
    val beforePermanent: Int,
    val afterPermanent: Int,
)

@Serializable
private data class JsonTelemetrySample(
    val timestampMs: Long,
    val timestampIso: String,
    val elapsedSec: Double,
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val speedMph: Double? = null,
    val coolantTempC: Double? = null,
    val coolantTempF: Double? = null,
    val intakeAirTempC: Double? = null,
    val intakeAirTempF: Double? = null,
    val mapKpa: Double? = null,
    val boostBar: Double? = null,
    val boostPsi: Double? = null,
    val mafGps: Double? = null,
    val throttlePct: Double? = null,
    val engineLoadPct: Double? = null,
    val stftPct: Double? = null,
    val ltftPct: Double? = null,
    val voltageV: Double? = null,
)

object SessionExportFormatter {

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun buildFileName(format: SessionExportFormat, vehicleTitle: String, timestampMs: Long): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        val slug = vehicleTitle
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "session" }
        return "openobd_${slug}_$stamp.${format.extension}"
    }

    fun format(payload: SessionExportPayload, format: SessionExportFormat): String = when (format) {
        SessionExportFormat.JSON -> buildJson(payload)
        SessionExportFormat.CSV -> buildCsv(payload)
    }

    fun buildJson(payload: SessionExportPayload): String {
        val baseTs = payload.sessionStartedAtMs ?: payload.samples.firstOrNull()?.timestampMs
        val durationSec = if (payload.samples.size >= 2) {
            ((payload.samples.last().timestampMs - payload.samples.first().timestampMs) / 1000.0).coerceAtLeast(0.0)
        } else {
            0.0
        }

        val model = JsonSessionExport(
            metadata = JsonExportMetadata(
                exportedAtIso = formatIso(payload.exportedAtMs),
                sessionStartedAtIso = baseTs?.let(::formatIso),
                unitSystem = payload.unitSystem.name,
                vehicle = payload.vehicleTitle,
                vin = payload.vin,
                manufacturer = payload.manufacturer,
                protocol = payload.protocolName,
                adapter = payload.adapterName,
                connectionState = payload.connectionLabel,
            ),
            summary = JsonExportSummary(
                telemetrySampleCount = payload.samples.size,
                sessionDurationSec = round2(durationSec),
                dtcCount = payload.dtcs.size,
                anomalyCount = payload.anomalies.size,
            ),
            dtcs = payload.dtcs.map {
                JsonDtcEntry(
                    code = it.code,
                    mode = it.mode.displayLabel,
                    system = it.system,
                    description = it.description,
                )
            },
            anomalies = payload.anomalies.map {
                JsonAnomalyEntry(
                    ruleId = it.ruleId,
                    severity = it.severity.name,
                    title = it.title,
                    summary = it.summary,
                    evidenceReading = it.evidenceReading,
                    triggeredAtIso = formatIso(it.triggeredAtMs),
                )
            },
            lastDtcCleanup = payload.cleanupReport?.let {
                JsonCleanupSummary(
                    outcome = it.outcome.name,
                    summary = it.summary,
                    beforeStored = it.beforeStoredCount,
                    afterStored = it.afterStoredCount,
                    beforePending = it.beforePendingCount,
                    afterPending = it.afterPendingCount,
                    beforePermanent = it.beforePermanentCount,
                    afterPermanent = it.afterPermanentCount,
                )
            },
            telemetry = payload.samples.map { s ->
                val elapsed = baseTs?.let { ((s.timestampMs - it) / 1000.0).coerceAtLeast(0.0) } ?: 0.0
                val boostKpa = s.mapKpa?.let { it - RollingTrendPoint.ATMOSPHERIC_KPA }
                JsonTelemetrySample(
                    timestampMs = s.timestampMs,
                    timestampIso = formatIso(s.timestampMs),
                    elapsedSec = round2(elapsed),
                    rpm = s.rpm?.let(::round2),
                    speedKmh = s.speedKmh?.let(::round2),
                    speedMph = s.speedKmh?.let { round2(it * 0.621371192) },
                    coolantTempC = s.coolantTempC?.let(::round2),
                    coolantTempF = s.coolantTempC?.let { round2(it * 9.0 / 5.0 + 32.0) },
                    intakeAirTempC = s.intakeAirTempC?.let(::round2),
                    intakeAirTempF = s.intakeAirTempC?.let { round2(it * 9.0 / 5.0 + 32.0) },
                    mapKpa = s.mapKpa?.let(::round2),
                    boostBar = boostKpa?.let { round2(it / 100.0) },
                    boostPsi = boostKpa?.let { round2(it * RollingTrendPoint.KPA_TO_PSI) },
                    mafGps = s.mafGramsPerSec?.let(::round2),
                    throttlePct = s.throttlePercent?.let(::round2),
                    engineLoadPct = s.engineLoadPercent?.let(::round2),
                    stftPct = s.stftPercent?.let(::round2),
                    ltftPct = s.ltftPercent?.let(::round2),
                    voltageV = s.voltageV?.let(::round2),
                )
            },
        )
        return prettyJson.encodeToString(model)
    }

    fun buildCsv(payload: SessionExportPayload): String {
        val sb = StringBuilder()
        val baseTs = payload.sessionStartedAtMs ?: payload.samples.firstOrNull()?.timestampMs

        // Telemetry table (Row 1 is a clean standard CSV header for Excel / Sheets / pandas)
        sb.appendLine(
            "timestamp_iso,elapsed_s,rpm,speed_kmh,speed_mph,coolant_c,coolant_f,iat_c,iat_f," +
                "map_kpa,boost_bar,boost_psi,maf_gps,throttle_pct,engine_load_pct,stft_pct,ltft_pct,voltage_v"
        )
        for (s in payload.samples) {
            val elapsed = baseTs?.let { ((s.timestampMs - it) / 1000.0).coerceAtLeast(0.0) } ?: 0.0
            val boostKpa = s.mapKpa?.let { it - RollingTrendPoint.ATMOSPHERIC_KPA }
            sb.append(csvEscape(formatIso(s.timestampMs))).append(',')
            sb.append(fmtOpt(elapsed, 2)).append(',')
            sb.append(fmtOpt(s.rpm, 0)).append(',')
            sb.append(fmtOpt(s.speedKmh, 2)).append(',')
            sb.append(fmtOpt(s.speedKmh?.times(0.621371192), 2)).append(',')
            sb.append(fmtOpt(s.coolantTempC, 1)).append(',')
            sb.append(fmtOpt(s.coolantTempC?.let { it * 9.0 / 5.0 + 32.0 }, 1)).append(',')
            sb.append(fmtOpt(s.intakeAirTempC, 1)).append(',')
            sb.append(fmtOpt(s.intakeAirTempC?.let { it * 9.0 / 5.0 + 32.0 }, 1)).append(',')
            sb.append(fmtOpt(s.mapKpa, 1)).append(',')
            sb.append(fmtOpt(boostKpa?.div(100.0), 3)).append(',')
            sb.append(fmtOpt(boostKpa?.times(RollingTrendPoint.KPA_TO_PSI), 2)).append(',')
            sb.append(fmtOpt(s.mafGramsPerSec, 2)).append(',')
            sb.append(fmtOpt(s.throttlePercent, 1)).append(',')
            sb.append(fmtOpt(s.engineLoadPercent, 1)).append(',')
            sb.append(fmtOpt(s.stftPercent, 1)).append(',')
            sb.append(fmtOpt(s.ltftPercent, 1)).append(',')
            sb.appendLine(fmtOpt(s.voltageV, 2))
        }

        // DTC Logs section
        sb.appendLine()
        sb.appendLine("DTC_CODE,DTC_MODE,DTC_SYSTEM,DTC_DESCRIPTION")
        if (payload.dtcs.isEmpty()) {
            sb.appendLine("NONE,ALL,Diagnostic,No active or pending DTCs recorded")
        } else {
            for (d in payload.dtcs) {
                sb.append(csvEscape(d.code)).append(',')
                sb.append(csvEscape(d.mode.displayLabel)).append(',')
                sb.append(csvEscape(d.system)).append(',')
                sb.appendLine(csvEscape(d.description))
            }
        }

        // Anomalies section (included when active)
        if (payload.anomalies.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("ANOMALY_ID,SEVERITY,TITLE,EVIDENCE,SUMMARY")
            for (a in payload.anomalies) {
                sb.append(csvEscape(a.ruleId)).append(',')
                sb.append(csvEscape(a.severity.name)).append(',')
                sb.append(csvEscape(a.title)).append(',')
                sb.append(csvEscape(a.evidenceReading)).append(',')
                sb.appendLine(csvEscape(a.summary))
            }
        }

        // Session Metadata footer
        sb.appendLine()
        sb.appendLine("META_KEY,META_VALUE")
        sb.appendLine("exported_at,${csvEscape(formatIso(payload.exportedAtMs))}")
        sb.appendLine("vehicle,${csvEscape(payload.vehicleTitle)}")
        payload.vin?.let { sb.appendLine("vin,${csvEscape(it)}") }
        payload.manufacturer?.let { sb.appendLine("manufacturer,${csvEscape(it)}") }
        payload.protocolName?.let { sb.appendLine("protocol,${csvEscape(it)}") }
        payload.adapterName?.let { sb.appendLine("adapter,${csvEscape(it)}") }
        sb.appendLine("unit_system,${csvEscape(payload.unitSystem.name)}")
        sb.appendLine("sample_count,${payload.samples.size}")
        sb.appendLine("dtc_count,${payload.dtcs.size}")
        payload.cleanupReport?.let { rep ->
            sb.appendLine("last_dtc_cleanup_status,${csvEscape(rep.summary)}")
            sb.appendLine("last_dtc_cleanup_outcome,${csvEscape(rep.outcome.name)}")
            sb.appendLine("last_dtc_cleanup_before_stored,${rep.beforeStoredCount}")
            sb.appendLine("last_dtc_cleanup_after_stored,${rep.afterStoredCount}")
        }
        return sb.toString()
    }

    private val isoFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    private fun formatIso(ms: Long): String = isoFmt.get()?.format(Date(ms)) ?: ms.toString()

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0

    private fun fmtOpt(v: Double?, decimals: Int): String =
        v?.let { String.format(Locale.US, "%.${decimals}f", it) }.orEmpty()

    private fun csvEscape(raw: String): String {
        val clean = raw.replace('\r', ' ').replace('\n', ' ')
        val safe = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$clean"
        } else {
            clean
        }
        val needsQuote = safe.contains(',') || safe.contains('"')
        return if (!needsQuote) safe else "\"${safe.replace("\"", "\"\"")}\""
    }
}
