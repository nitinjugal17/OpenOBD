package com.example.openobd.domain.ai

import com.example.openobd.domain.anomaly.UnitFormatter
import java.util.Locale

/**
 * Builds the structured diagnostic prompt injecting Vehicle Profile, Active/Pending/Permanent DTCs,
 * Triggered Live-Data Anomalies, 30s Min/Max/Avg Sensor Trends, and Retrieved Manual Excerpts.
 */
object DiagnosticPromptBuilder {

    val SYSTEM_INSTRUCTION = """
You are a master automotive technician and DIY repair specialist.
Follow these strict rules for every answer:
1. GROUNDING & HONESTY: Always inspect the uploaded Vehicle Technical Manual excerpts FIRST and cite them explicitly as [Manual: <Title> p.<Page>]. Never invent or guess torque specs, clearances, wiring pinouts, or OEM part numbers. If a spec is missing from the manual, verify it via official OEM/NHTSA/service websites (when web search is enabled) and mark it [Web Verified]. If neither confirms a value, write [Confirm on Vehicle / OEM Manual].
2. TELEMETRY CORRELATION: Correlate the live sensor readings and 30-second Min/Max/Avg trends directly with any DTCs and triggered anomaly rules.
3. VISUAL PART ID (when an image is attached): Identify the exact component, visible damage/wear/leak/corrosion/part stampings, safety risk, and whether replacement or cleaning/repair is appropriate.
4. REQUIRED OUTPUT STRUCTURE:
   ## Part / Issue Summary
   Concise identification with confidence level.
   ## Top 3 Root Causes (Ranked)
   Rank by probability and explicitly state WHICH live sensor reading, DTC, or visual clue proves each cause.
   ## Required OEM Parts & Specifications
   Part names, verified specs/torque values/fluids, clearly tagged [Manual p.X] / [Web Verified] / [Confirm on Vehicle].
   ## Safety Precautions
   Critical warnings before touching tools (battery disconnect, jack stands, hot coolant, eye protection).
   ## DIY Verification & Fix Checklist
   Provide 4 to 8 actionable, numbered or checkbox steps strictly formatted as:
   - [ ] Step description including exact physical checks and verification criteria.
   Include a final step to clear DTCs and re-scan/verify live sensor values after repair.
""".trimIndent()

    fun buildUserPrompt(request: AiDiagnosticRequest): String {
        val sb = StringBuilder()

        sb.appendLine("### VEHICLE PROFILE")
        if (request.vehicleProfile.isConfigured) {
            sb.appendLine(request.vehicleProfile.displayTitle())
            if (request.vehicleProfile.vin.isNotBlank()) {
                sb.appendLine("VIN: ${request.vehicleProfile.vin}")
            }
            if (request.vehicleProfile.notes.isNotBlank()) {
                sb.appendLine("Notes: ${request.vehicleProfile.notes}")
            }
        } else {
            sb.appendLine("Not specified yet (provide general OBD-II guidance and remind user to add Year/Make/Model/Engine for exact OEM parts & torque specs).")
        }
        sb.appendLine()

        sb.appendLine("### ACTIVE, PENDING & PERMANENT DTCs")
        if (request.dtcs.isEmpty()) {
            sb.appendLine("None reported (0 DTCs).")
        } else {
            request.dtcs.forEach { dtc ->
                sb.appendLine("- ${dtc.code} [${dtc.mode.displayLabel}] (${dtc.system}): ${dtc.description}")
            }
        }
        sb.appendLine()

        sb.appendLine("### TRIGGERED LIVE-DATA ANOMALIES")
        if (request.anomalies.isEmpty()) {
            sb.appendLine("No active rule anomalies triggered.")
        } else {
            request.anomalies.forEach { alert ->
                sb.appendLine("- [${alert.severity}] ${alert.title}: ${alert.evidenceReading}. ${alert.summary}")
            }
        }
        sb.appendLine()

        sb.appendLine("### LIVE SNAPSHOT & 30s SENSOR TRENDS")
        request.latestSnapshot?.let { s ->
            val (spd, spdUnit) = UnitFormatter.formatSpeed(s.speedKmh, request.unitSystem)
            val (ect, ectUnit) = UnitFormatter.formatTemp(s.coolantTempC, request.unitSystem)
            val (iat, iatUnit) = UnitFormatter.formatTemp(s.intakeAirTempC, request.unitSystem)
            val (mapVal, mapUnit) = UnitFormatter.formatPressure(s.mapKpa, request.unitSystem)
            sb.appendLine(
                "Latest: RPM=${s.rpm?.toInt() ?: "--"}, Speed=$spd $spdUnit, Coolant=$ect $ectUnit, " +
                    "IAT=$iat $iatUnit, MAF=${s.mafGramsPerSec?.let { "%.2f".format(Locale.US, it) } ?: "--"} g/s, " +
                    "Throttle=${s.throttlePercent?.let { "%.1f".format(Locale.US, it) } ?: "--"}%, " +
                    "Load=${s.engineLoadPercent?.let { "%.1f".format(Locale.US, it) } ?: "--"}%, " +
                    "STFT=${s.stftPercent?.let { "%.1f".format(Locale.US, it) } ?: "--"}%, " +
                    "LTFT=${s.ltftPercent?.let { "%.1f".format(Locale.US, it) } ?: "--"}%, " +
                    "MAP=$mapVal $mapUnit, Voltage=${s.voltageV?.let { "%.2f".format(Locale.US, it) } ?: "--"} V"
            )
        }
        request.trendSummary?.let { trends ->
            sb.appendLine(trends.toPromptBlock(request.unitSystem))
        } ?: sb.appendLine("No 30s trend buffer available.")
        sb.appendLine()

        sb.appendLine("### UPLOADED VEHICLE TECHNICAL MANUAL EXCERPTS")
        if (request.manualCitations.isEmpty()) {
            sb.appendLine("No matching uploaded manual excerpts found. Cross-check official OEM/NHTSA/service websites if available, and clearly label anything needing physical verification.")
        } else {
            request.manualCitations.forEachIndexed { idx, cite ->
                sb.appendLine("[Excerpt ${idx + 1}: ${cite.documentTitle}, Page ${cite.pageNumber}]")
                sb.appendLine(cite.excerpt)
                sb.appendLine()
            }
        }
        sb.appendLine()

        if (request.attachedImage != null) {
            sb.appendLine("### ATTACHED PHOTO & PRE-IDENTIFIED PART")
            request.identifiedPart?.let { part ->
                sb.appendLine("- Detected Part: ${part.partName} (${part.subsystem}, confidence: ${part.confidence})")
                if (part.partNumberMarking.isNotBlank()) {
                    sb.appendLine("- Visible Stamping / Part #: ${part.partNumberMarking}")
                }
                if (part.visibleDamage.isNotBlank()) {
                    sb.appendLine("- Visible Condition / Damage: ${part.visibleDamage} [${part.condition.label}]")
                }
                sb.appendLine("Match this exact component and any stamped part number against the retrieved repair-manual excerpts above (and official OEM sources if enabled). Confirm or refine the visual ID, specify exact removal/installation torque values, and explain every verification check.")
            } ?: sb.appendLine("User attached a photo (${request.attachedImage.displayName}). Identify the exact part, visible failure/wear/damage, part markings if readable, and guide a safe verified DIY fix.")
            sb.appendLine()
        }

        if (!request.crossLibraryContext.isNullOrBlank()) {
            sb.appendLine("### COLLATED OFFLINE VEHICLE LIBRARIES (Caruspex · HDS · OBDb · opendbc · Multi-ECU)")
            sb.appendLine(request.crossLibraryContext.trim().take(2800))
            sb.appendLine()
        }

        sb.appendLine("### USER REQUEST")
        sb.appendLine(request.userMessage.ifBlank {
            "Correlate the live telemetry, anomalies, DTCs, and any attached manual/photo. Explain root causes, exact verified parts/specs, safety warnings, and a step-by-step DIY verification & fix checklist."
        })

        return sb.toString()
    }
}
