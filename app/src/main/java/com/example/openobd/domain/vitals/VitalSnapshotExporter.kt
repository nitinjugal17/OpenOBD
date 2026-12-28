package com.example.openobd.domain.vitals

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

/**
 * Pure-Kotlin RFC-4180 CSV & JSON exporter for multi-trip vital snapshots and discrepancy reports.
 */
object VitalSnapshotExporter {
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    @Serializable
    private data class ExportBundle(
        val exportedAtMs: Long,
        val trips: List<VitalTripRecord>,
        val snapshots: List<VehicleVitalSnapshot>,
    )

    fun exportToJson(
        trips: List<VitalTripRecord>,
        snapshots: List<VehicleVitalSnapshot>,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String = json.encodeToString(ExportBundle(exportedAtMs, trips, snapshots))

    fun exportSnapshotsToCsv(
        tripsById: Map<Long, VitalTripRecord>,
        snapshots: List<VehicleVitalSnapshot>,
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "trip_id,vehicle,vin,simulated,timestamp_ms,elapsed_sec,trigger,rpm,speed_kmh,coolant_c,iat_c,maf_gs,throttle_pct,load_pct,stft_pct,ltft_pct,combined_trim_pct,map_kpa,voltage_v,egt_c,dpf_soot_pct,hv_soc_pct,steering_deg,tpms_min_psi,tpms_max_psi,tpms_alerts,dtc_count,dtcs,anomaly_count,gps_lat,gps_lon",
        )
        for (s in snapshots) {
            val trip = tripsById[s.tripId]
            sb.appendLine(
                listOf(
                    s.tripId.toString(),
                    csvEsc(trip?.vehicleLabel ?: s.vehicleKey),
                    csvEsc(trip?.vin.orEmpty()),
                    (trip?.isSimulated == true).toString(),
                    s.timestampMs.toString(),
                    s.elapsedSec.toString(),
                    csvEsc(s.triggerReason),
                    fmt(s.rpm, 0),
                    fmt(s.speedKmh, 1),
                    fmt(s.coolantTempC, 1),
                    fmt(s.intakeAirTempC, 1),
                    fmt(s.mafGramsPerSec, 2),
                    fmt(s.throttlePercent, 1),
                    fmt(s.engineLoadPercent, 1),
                    fmt(s.stftPercent, 2),
                    fmt(s.ltftPercent, 2),
                    fmt(s.combinedFuelTrimPct, 2),
                    fmt(s.mapKpa, 1),
                    fmt(s.voltageV, 2),
                    fmt(s.egtTempC, 1),
                    fmt(s.dpfSootPct, 1),
                    fmt(s.hvSocPct, 1),
                    fmt(s.steeringAngleDeg, 1),
                    fmt(s.tpmsMinPsi, 1),
                    fmt(s.tpmsMaxPsi, 1),
                    s.tpmsAlertCount.toString(),
                    s.dtcCount.toString(),
                    csvEsc(s.dtcCodesCsv),
                    s.anomalyCount.toString(),
                    fmt(s.gpsLat, 6),
                    fmt(s.gpsLon, 6),
                ).joinToString(","),
            )
        }
        return sb.toString()
    }

    fun exportComparisonToCsv(report: TripComparisonReport): String {
        val sb = StringBuilder()
        sb.appendLine("vehicle,baseline,target,overall_severity,headline")
        sb.appendLine(
            listOf(
                csvEsc(report.vehicleLabel),
                csvEsc(report.baselineLabel),
                csvEsc(report.targetLabel),
                csvEsc(report.overallSeverity.label),
                csvEsc(report.headlineSummary),
            ).joinToString(","),
        )
        sb.appendLine()
        sb.appendLine("metric,aggregation,unit,baseline_value,target_value,delta,delta_pct,severity,insight")
        for (d in report.deltas) {
            sb.appendLine(
                listOf(
                    csvEsc(d.label),
                    csvEsc(d.aggregation),
                    csvEsc(d.unit),
                    fmt(d.baselineValue, 2),
                    fmt(d.targetValue, 2),
                    fmt(d.delta, 2),
                    fmt(d.deltaPercent, 1),
                    csvEsc(d.severity.label),
                    csvEsc(d.insight),
                ).joinToString(","),
            )
        }
        if (report.newDtcs.isNotEmpty() || report.clearedDtcs.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("new_dtcs,${csvEsc(report.newDtcs.joinToString(" "))}")
            sb.appendLine("cleared_dtcs,${csvEsc(report.clearedDtcs.joinToString(" "))}")
        }
        return sb.toString()
    }

    private fun fmt(v: Double?, decimals: Int): String =
        if (v == null || !v.isFinite()) "" else String.format(Locale.US, "%.${decimals}f", v)

    private fun csvEsc(raw: String): String {
        val clean = raw.replace('\r', ' ').replace('\n', ' ')
        val safe = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$clean"
        } else {
            clean
        }
        return if (safe.contains(',') || safe.contains('"')) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }
}
