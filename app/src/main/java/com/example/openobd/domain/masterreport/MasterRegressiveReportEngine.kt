package com.example.openobd.domain.masterreport

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.caruspex.CaruspexDtcEntry
import com.example.openobd.domain.caruspex.CaruspexServiceGuide
import com.example.openobd.domain.connectors.CollatedVehicleReport
import com.example.openobd.domain.connectors.Wal33dLookupResult
import com.example.openobd.domain.mechobdium.ObdiumOfflineExplainer
import com.example.openobd.domain.mechobdium.SyncedMechObdiumDtc
import com.example.openobd.domain.obd.DtcDatabase
import com.example.openobd.domain.obd.DtcManufacturer
import com.example.openobd.domain.obdex.ObdexCoverageStats
import com.example.openobd.domain.obdex.ObdexDetail
import com.example.openobd.domain.obdex.ObdexMapper
import com.example.openobd.domain.obdex.ObdexPidSpec
import com.example.openobd.domain.obdex.ObdexPidValidationFinding
import com.example.openobd.domain.vitals.DiscrepancySeverity
import com.example.openobd.domain.vitals.TripComparisonReport
import com.example.openobd.domain.vpic.RepairGuideDetail
import java.util.Locale

data class MasterDtcInputs(
    val code: String,
    val obdexDetail: ObdexDetail?,
    val caruspex: CaruspexDtcEntry?,
    val hondaHdsSummary: String = "",
    val hondaHdsHelp: String = "",
    val wal33d: Wal33dLookupResult?,
    val mechObdium: SyncedMechObdiumDtc?,
)

data class MasterReportBundleInput(
    val vehicleLabel: String,
    val vin: String,
    val makeHint: String,
    val isConnected: Boolean,
    val isSimulator: Boolean,
    val isMilFlashing: Boolean,
    val hasRedWarningLight: Boolean,
    val liveSnapshot: VehicleHealthSnapshot?,
    val obdexStats: ObdexCoverageStats,
    val obdexPidSpecsByKey: Map<String, ObdexPidSpec>,
    val dtcInputs: List<MasterDtcInputs>,
    val collatedConnectorReport: CollatedVehicleReport?,
    val regressionReport: TripComparisonReport?,
    val tripCountForVehicle: Int,
    val serviceGuides: List<CaruspexServiceGuide>,
    val cachedDiyGuides: List<RepairGuideDetail>,
    val userManualExcerpts: List<String>,
    val toolDigest: List<MasterToolDigestItem>,
    val sourceMatrix: List<MasterSourceRow>,
    val dlcSocketHint: String,
    val recallCount: Int,
    val doNotDriveRecallCount: Int,
    val externalAiHeadline: String,
    val nowMs: Long = System.currentTimeMillis(),
)

/**
 * Pure-Kotlin orchestrator uniting ALL OpenOBD AI libraries, live telemetry, multi-trip
 * regressive drift analysis (`MultiTripDiscrepancyAnalyzer`), `OBDex` Mode-01 range validation,
 * and automatic **DIY Repair Manual** generation in one cohesive report.
 */
object MasterRegressiveReportEngine {

    fun build(input: MasterReportBundleInput): MasterRegressiveReport {
        val dataMode = when {
            input.isSimulator -> "SIM"
            input.isConnected -> "LIVE"
            else -> "OFFLINE"
        }
        val pidFindings = if (input.isConnected || input.isSimulator) {
            ObdexMapper.validateLiveSnapshot(input.liveSnapshot, input.obdexPidSpecsByKey)
        } else emptyList()
        val outOfRangeCount = pidFindings.count { !it.inRange }

        // Build per-DTC repair manual chapters uniting all 7 DTC/knowledge sources
        val makeEnum = DtcManufacturer.fromMakeHint(input.makeHint)
        val chapters = input.dtcInputs.map { d ->
            val core = DtcDatabase.lookupBest(d.code, makeEnum)
            val ob = d.obdexDetail
            val obIdx = ob?.index
            val cpx = d.caruspex
            val mo = d.mechObdium
            val j2012 = mo?.offlineExplanation ?: ObdiumOfflineExplainer.explainCodeStructure(d.code)

            val title = obIdx?.title?.takeIf { it.isNotBlank() }
                ?: cpx?.description?.takeIf { it.isNotBlank() }
                ?: d.wal33d?.oemExact?.description?.takeIf { it.isNotBlank() }
                ?: core?.title?.takeIf { it.isNotBlank() }
                ?: mo?.title?.takeIf { it.isNotBlank() }
                ?: d.hondaHdsSummary.substringAfter(" — ", "").takeIf { it.isNotBlank() }
                ?: "Fault code ${d.code}"

            val flags = buildList {
                if (obIdx?.milFlag == true) add("MIL ON")
                if (obIdx?.limpModePossible == true) add("LIMP MODE")
                if (obIdx?.emissionsRelevant == true) add("EMISSIONS")
                if (obIdx?.driveCycleRequired == true) add("DRIVE CYCLE")
            }.joinToString(" · ")

            val costHours = buildList {
                obIdx?.costRangeLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                obIdx?.hoursRangeLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                cpx?.detail?.costLabel?.takeIf { it.isNotBlank() && isEmpty() }?.let { add(it) }
            }.joinToString(" · ")

            val causes = buildList {
                ob?.causes?.forEach { c -> add("[${c.likelihood.uppercase(Locale.US)}] ${c.label} (OBDex)") }
                cpx?.detail?.causes?.forEach { add("$it (Caruspex)") }
                core?.commonCauses?.forEach { add("$it (Core DB)") }
            }.distinctBy { it.lowercase(Locale.US) }.take(8)

            val steps = buildList {
                cpx?.detail?.checks?.forEach { add("$it (Caruspex)") }
                core?.diagnosticSteps?.forEach { add("$it (Core DB)") }
                if (obIdx?.driveCycleRequired == true) {
                    add("After repair, complete a full OBD-II drive cycle to verify readiness monitors clear (OBDex).")
                }
            }.distinctBy { it.lowercase(Locale.US) }.take(8)

            val walNote = d.wal33d?.let { w ->
                when {
                    w.hasManufacturerDivergence -> {
                        val samples = w.allMatches.filter { !it.isGeneric && it.manufacturer != "OTHER" }
                            .distinctBy { it.description.lowercase(Locale.US) }.take(3)
                            .joinToString(" | ") { "${it.manufacturer}: ${it.description.take(44)}" }
                        "OEM DIVERGENCE — $samples"
                    }
                    w.oemExact != null -> "${w.oemExact.manufacturer}: ${w.oemExact.description}"
                    w.generic != null -> "GENERIC: ${w.generic.description}"
                    else -> ""
                }
            }.orEmpty()

            val sevBadge = when {
                obIdx?.limpModePossible == true || mo?.severity == "critical" || mo?.severity == "do_not_drive" -> "CRITICAL"
                cpx != null && cpx.severity >= 3 -> "HIGH"
                mo?.severity == "warning" -> "WARNING"
                else -> "CHECK"
            }

            RepairManualDtcChapter(
                code = d.code,
                title = title,
                severityBadge = sevBadge,
                diyBadge = obIdx?.repairBadge.orEmpty(),
                costHoursLabel = costHours,
                flagsSummary = flags,
                affectedParts = ob?.affectedCar3dParts
                    ?: ObdexMapper.mapComponentsToCar3dParts(d.code, emptyList()),
                overview = ob?.description?.takeIf { it.isNotBlank() }
                    ?: cpx?.description?.takeIf { it.isNotBlank() }
                    ?: d.hondaHdsSummary.ifBlank { title },
                rankedCauses = causes,
                symptoms = ob?.symptoms.orEmpty(),
                diagnosticSteps = steps,
                hondaHdsHelp = d.hondaHdsHelp.take(800),
                wal33dOemNote = walNote,
                obdiumJ2012Summary = j2012?.let {
                    listOfNotNull(it.system, if (it.isGeneric) "Generic" else "OEM-specific", it.area).joinToString(" · ")
                }.orEmpty(),
                relatedCodes = ob?.relatedCodes.orEmpty(),
                sourceRefs = ob?.sources.orEmpty(),
            )
        }

        val safetyWarnings = buildList {
            if (input.doNotDriveRecallCount > 0) {
                add("URGENT: ${input.doNotDriveRecallCount} DO NOT DRIVE safety recall(s) matched in Caruspex.")
            }
            if (input.isMilFlashing) {
                add("FLASHING MIL detected — reduce throttle immediately to prevent catalyst damage.")
            }
            if (chapters.any { it.flagsSummary.contains("LIMP MODE") }) {
                add("One or more active DTCs can trigger LIMP MODE (OBDex CC0 flag).")
            }
            if (outOfRangeCount > 0) {
                add("$outOfRangeCount live PID(s) fell outside OBDex Mode-01 physical range — inspect sensor/scaling.")
            }
            if (input.regressionReport?.overallSeverity == DiscrepancySeverity.CRITICAL) {
                add("Multi-trip regression flagged CRITICAL drift vs prior trip baseline.")
            }
            add("Safety: Chock wheels, let engine/exhaust cool before touching hot parts, and disconnect 12V negative before SRS/airbag work.")
        }

        val specLines = buildList {
            add("Vehicle: ${input.vehicleLabel.ifBlank { "Unidentified Vehicle" }}")
            if (input.vin.isNotBlank()) add("VIN: ${input.vin}")
            add("Data Mode: $dataMode · Active DTCs: ${chapters.size} · Saved Trips: ${input.tripCountForVehicle}")
            if (input.dlcSocketHint.isNotBlank()) add("OBD-II DLC Socket: ${input.dlcSocketHint} (Caruspex)")
            input.collatedConnectorReport?.primaryEngine?.let { eng ->
                add("Factory Engine: ${eng.make} ${eng.model} ${eng.engineLabel} — ${eng.shortSummary} (gor3a ODbL 1.0)")
                if (eng.dimensionsLabel.isNotBlank()) add("Dimensions / Curb Mass: ${eng.dimensionsLabel}")
            }
            input.collatedConnectorReport?.meterAppMatch?.let { m ->
                add("Global Class: ${m.vehicleTypeName} (${m.yearSpanLabel}) · Sources: ${m.sourceIds.take(4).joinToString(", ")} (MeterApp ISC)")
            }
        }

        val serviceResets = input.serviceGuides.take(6).map { g ->
            RepairManualServiceReset(
                title = "${g.brand} ${g.model} — ${g.resets.ifBlank { "Service Reset" }}",
                stepsSummary = g.steps.joinToString(" → ").ifBlank { g.notes.joinToString("; ") },
                sourceLabel = "Caruspex",
            )
        }

        val manual = GeneratedRepairManual(
            generatedAtMs = input.nowMs,
            vehicleLabel = input.vehicleLabel.ifBlank { "Unidentified Vehicle" },
            vin = input.vin,
            safetyWarnings = safetyWarnings,
            vehicleSpecLines = specLines,
            serviceResets = serviceResets,
            dtcChapters = chapters,
            diyGuides = input.cachedDiyGuides,
            userManualExcerpts = input.userManualExcerpts,
            externalAiHeadline = input.externalAiHeadline,
            markdownContent = "",
        )
        val manualMd = buildRepairManualMarkdown(manual)
        val finalManual = manual.copy(markdownContent = manualMd)

        // Transparent Overall Health Score (0..100)
        var score = 100
        score -= chapters.count { it.severityBadge == "CRITICAL" } * 20
        score -= chapters.count { it.severityBadge == "HIGH" || it.severityBadge == "WARNING" } * 9
        score -= input.doNotDriveRecallCount * 22
        score -= outOfRangeCount * 8
        when (input.regressionReport?.overallSeverity) {
            DiscrepancySeverity.CRITICAL -> score -= 18
            DiscrepancySeverity.WARNING -> score -= 8
            else -> Unit
        }
        score -= input.toolDigest.count { it.status == "CRIT" } * 12
        score -= input.toolDigest.count { it.status == "WARN" } * 5
        val finalScore = score.coerceIn(5, 100)
        val healthLabel = when {
            finalScore >= 85 -> "HEALTHY"
            finalScore >= 68 -> "WATCH"
            finalScore >= 45 -> "ACTION"
            else -> "CRITICAL"
        }

        val activeSources = input.sourceMatrix.count { it.active }
        val regText = input.regressionReport?.let { "Regression: ${it.overallSeverity.label} (${it.deltas.size} metrics, ${it.newDtcs.size} new DTCs)." }
            ?: "Multi-trip regression awaiting 2+ trips (${input.tripCountForVehicle} saved)."
        val exec = "${input.vehicleLabel.ifBlank { "Vehicle" }} — $healthLabel ($finalScore/100, $dataMode). " +
            "$activeSources/${input.sourceMatrix.size} libraries/tools active. " +
            "${chapters.size} DTC(s), ${input.cachedDiyGuides.size} DIY guide(s), $outOfRangeCount PID range alert(s). $regText"

        val baseReport = MasterRegressiveReport(
            generatedAtMs = input.nowMs,
            vehicleLabel = input.vehicleLabel.ifBlank { "Unidentified Vehicle" },
            vin = input.vin,
            dataModeLabel = dataMode,
            overallHealthScore = finalScore,
            healthLabel = healthLabel,
            executiveSummary = exec,
            sourceMatrix = input.sourceMatrix,
            regressionReport = input.regressionReport,
            tripCountForVehicle = input.tripCountForVehicle,
            obdexStats = input.obdexStats,
            obdexLivePidFindings = pidFindings,
            obdexDtcDetails = input.dtcInputs.mapNotNull { it.obdexDetail },
            toolDigest = input.toolDigest,
            collatedConnectorReport = input.collatedConnectorReport,
            repairManual = finalManual,
            markdownReport = "",
        )
        return baseReport.copy(markdownReport = buildMasterReportMarkdown(baseReport))
    }

    fun buildRepairManualMarkdown(m: GeneratedRepairManual): String = buildString {
        appendLine("# OpenOBD AI — Unified DIY Repair Manual")
        appendLine("Vehicle: ${m.vehicleLabel}" + (if (m.vin.isNotBlank()) " · VIN: ${m.vin}" else ""))
        appendLine()
        appendLine("## 1. Safety & Triage Warnings")
        m.safetyWarnings.forEach { appendLine("- $it") }
        appendLine()
        appendLine("## 2. Vehicle Specifications & DLC Socket")
        m.vehicleSpecLines.forEach { appendLine("- $it") }
        if (m.serviceResets.isNotEmpty()) {
            appendLine()
            appendLine("## 3. Service / Oil Reset Procedures (Caruspex)")
            m.serviceResets.forEach { r ->
                appendLine("### ${r.title}")
                appendLine(r.stepsSummary)
            }
        }
        appendLine()
        appendLine("## 4. Active Fault Resolution Chapters (${m.dtcChapters.size})")
        if (m.dtcChapters.isEmpty()) {
            appendLine("No active DTCs loaded. Connect OBD-II or run a Full ECU Scan to populate fault chapters.")
        } else {
            m.dtcChapters.forEach { c ->
                appendLine("### ${c.code} — ${c.title} [${c.severityBadge}${if (c.diyBadge.isNotBlank()) " | ${c.diyBadge}" else ""}]")
                if (c.costHoursLabel.isNotBlank()) appendLine("- Est. Cost / Time: ${c.costHoursLabel}")
                if (c.flagsSummary.isNotBlank()) appendLine("- Flags: ${c.flagsSummary}")
                if (c.affectedParts.isNotEmpty()) appendLine("- 3D Car Hardware: ${c.affectedParts.joinToString(", ") { it.shortLabel }}")
                appendLine("- Overview: ${c.overview}")
                if (c.obdiumJ2012Summary.isNotBlank()) appendLine("- SAE J2012 (OBDium): ${c.obdiumJ2012Summary}")
                if (c.wal33dOemNote.isNotBlank()) appendLine("- OEM Check (Wal33D): ${c.wal33dOemNote}")
                if (c.rankedCauses.isNotEmpty()) {
                    appendLine("- Likely Causes:")
                    c.rankedCauses.forEach { appendLine("  - $it") }
                }
                if (c.symptoms.isNotEmpty()) appendLine("- Symptoms: ${c.symptoms.joinToString("; ")}")
                if (c.diagnosticSteps.isNotEmpty()) {
                    appendLine("- Diagnostic Steps:")
                    c.diagnosticSteps.forEachIndexed { idx, s -> appendLine("  ${idx + 1}. $s") }
                }
                if (c.hondaHdsHelp.isNotBlank()) appendLine("- Honda HDS Repair Help: ${c.hondaHdsHelp}")
                if (c.relatedCodes.isNotEmpty()) appendLine("- Related Codes: ${c.relatedCodes.joinToString(", ")}")
                if (c.sourceRefs.isNotEmpty()) appendLine("- References: ${c.sourceRefs.joinToString(", ")}")
                appendLine()
            }
        }
        if (m.diyGuides.isNotEmpty()) {
            appendLine("## 5. Step-by-Step DIY Guides (iFixit API 2.0)")
            m.diyGuides.forEach { g ->
                appendLine("### ${g.summary.title} (${g.summary.difficulty} · ${g.summary.timeRequired})")
                if (g.tools.isNotEmpty()) appendLine("- Tools: ${g.tools.joinToString(", ")}")
                if (g.parts.isNotEmpty()) appendLine("- Parts: ${g.parts.joinToString(", ")}")
                g.steps.forEach { s ->
                    appendLine("  ${s.orderBy}. ${s.title.ifBlank { "Step" }}: ${s.lines.joinToString(" ")}")
                }
                appendLine()
            }
        }
        if (m.userManualExcerpts.isNotEmpty()) {
            appendLine("## 6. User-Imported PDF/TXT Manual Excerpts")
            m.userManualExcerpts.forEach { appendLine("- $it") }
        }
        if (m.externalAiHeadline.isNotBlank()) {
            appendLine()
            appendLine("## 7. Saved External AI Note")
            appendLine("- ${m.externalAiHeadline}")
        }
        appendLine()
        appendLine("Sources & Licenses: foerbsnavi/OBDex (CC0 1.0 data / MIT code) · Wal33D/dtc-database (MIT) · gor3a/vehicle-makes-models (ODbL 1.0 data) · MeterApp/vehicle-db (ISC) · Open-Mechanic (MIT) · OBDium (GPL-3.0) · Caruspex · HondaDiagnosticSuite · iFixit API 2.0.")
    }.trimEnd()

    fun buildMasterReportMarkdown(r: MasterRegressiveReport): String = buildString {
        appendLine("# OpenOBD AI — Master Regressive Vehicle Report")
        appendLine(r.executiveSummary)
        appendLine()
        appendLine("## All-Library & Tool Coverage (${r.sourceMatrix.count { it.active }}/${r.sourceMatrix.size} active)")
        r.sourceMatrix.forEach { s ->
            appendLine("- [${if (s.active) "ON" else "OFF"}] ${s.name}: ${s.summary} (${s.licenseOrMode})")
        }
        r.regressionReport?.let { reg ->
            appendLine()
            appendLine("## Multi-Trip Regressive Drift (${reg.baselineLabel} → ${reg.targetLabel})")
            appendLine("- Severity: ${reg.overallSeverity.label} · ${reg.headlineSummary}")
            if (reg.newDtcs.isNotEmpty()) appendLine("- New DTCs: ${reg.newDtcs.joinToString(", ")}")
            if (reg.clearedDtcs.isNotEmpty()) appendLine("- Cleared DTCs: ${reg.clearedDtcs.joinToString(", ")}")
            reg.deltas.take(10).forEach { d ->
                appendLine("- [${d.severity.label}] ${d.label}: ${d.baselineValue ?: "—"} → ${d.targetValue ?: "—"} ${d.unit} (${d.insight})")
            }
        }
        if (r.obdexLivePidFindings.isNotEmpty()) {
            appendLine()
            appendLine("## OBDex Live Mode-01 Range Validation (${r.obdexLivePidFindings.count { it.inRange }}/${r.obdexLivePidFindings.size} OK)")
            r.obdexLivePidFindings.forEach { p ->
                appendLine("- [${if (p.inRange) "OK" else "OUT"}] ${p.modePid} ${p.name}: ${String.format(Locale.US, "%.2f", p.value)} ${p.unit} — ${p.note}")
            }
        }
        if (r.toolDigest.isNotEmpty()) {
            appendLine()
            appendLine("## Vehicle Subsystems & Tool Digest")
            r.toolDigest.forEach { t ->
                appendLine("- [${t.status}] ${t.label}: ${t.value} (${t.detail})")
            }
        }
        appendLine()
        appendLine(r.repairManual.markdownContent)
    }.trimEnd()
}
