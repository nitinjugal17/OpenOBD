package com.example.openobd.domain.ai

import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.TelemetryTrendSummary
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.manual.ManualCitation
import com.example.openobd.domain.manual.OfficialWebCitation
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates clean, structured plain-text diagnostic & DIY repair reports for Android's Share Sheet.
 */
object ReportExporter {

    fun buildPlainTextReport(
        vehicleProfile: VehicleProfile,
        adapterLabel: String,
        protocolLabel: String,
        unitSystem: UnitSystem,
        dtcs: List<DtcRecord>,
        anomalies: List<AnomalyAlert>,
        trends: TelemetryTrendSummary?,
        latestAiSummary: String?,
        manualCitations: List<ManualCitation>,
        webCitations: List<OfficialWebCitation>,
        checklist: List<RepairChecklistStep>,
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("=========================================")
        sb.appendLine("OPENOBD AI — DIAGNOSTIC & REPAIR REPORT")
        sb.appendLine("=========================================")
        sb.appendLine("Generated : ${fmt.format(Date())}")
        sb.appendLine("Vehicle   : ${vehicleProfile.displayTitle()}")
        if (vehicleProfile.vin.isNotBlank()) sb.appendLine("VIN       : ${vehicleProfile.vin}")
        sb.appendLine("Adapter   : $adapterLabel")
        sb.appendLine("Protocol  : $protocolLabel")
        sb.appendLine("Units     : ${unitSystem.displayName}")
        sb.appendLine()

        sb.appendLine("--- DIAGNOSTIC TROUBLE CODES (DTCs) ---")
        if (dtcs.isEmpty()) {
            sb.appendLine("No stored, pending, or permanent DTCs detected.")
        } else {
            dtcs.forEach { dtc ->
                sb.appendLine("• ${dtc.code} [${dtc.mode.displayLabel}] (${dtc.system})")
                sb.appendLine("  ${dtc.description}")
            }
        }
        sb.appendLine()

        sb.appendLine("--- LIVE-DATA ANOMALIES ---")
        if (anomalies.isEmpty()) {
            sb.appendLine("No rule anomalies active.")
        } else {
            anomalies.forEach { a ->
                sb.appendLine("• [${a.severity}] ${a.title} — ${a.evidenceReading}")
                sb.appendLine("  ${a.summary}")
            }
        }
        sb.appendLine()

        sb.appendLine("--- 30s TELEMETRY TREND SUMMARY ---")
        sb.appendLine(trends?.toPromptBlock(unitSystem) ?: "No live telemetry captured.")
        sb.appendLine()

        if (!latestAiSummary.isNullOrBlank()) {
            sb.appendLine("--- AI MECHANIC DIAGNOSIS ---")
            sb.appendLine(latestAiSummary.trim())
            sb.appendLine()
        }

        if (checklist.isNotEmpty()) {
            val done = checklist.count { it.isChecked }
            sb.appendLine("--- DIY VERIFICATION & FIX CHECKLIST ($done/${checklist.size}) ---")
            checklist.forEach { step ->
                sb.appendLine("[${if (step.isChecked) "x" else " "}] ${step.text}")
            }
            sb.appendLine()
        }

        if (manualCitations.isNotEmpty()) {
            sb.appendLine("--- UPLOADED MANUAL CITATIONS ---")
            manualCitations.forEach { c ->
                sb.appendLine("• ${c.documentTitle}, Page ${c.pageNumber}")
            }
            sb.appendLine()
        }

        if (webCitations.isNotEmpty()) {
            sb.appendLine("--- OFFICIAL WEB SOURCES ---")
            webCitations.forEach { w ->
                sb.appendLine("• ${w.title}: ${w.url}")
            }
            sb.appendLine()
        }

        sb.appendLine("Note: Always verify torque specs and safety steps against the OEM service manual before performing vehicle repairs.")
        return sb.toString().trimEnd()
    }
}
