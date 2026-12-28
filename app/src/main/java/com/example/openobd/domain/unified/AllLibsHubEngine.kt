package com.example.openobd.domain.unified

import com.example.openobd.domain.connectors.CollatedDtcAnalysis
import com.example.openobd.domain.connectors.CollatedModuleTarget
import com.example.openobd.domain.connectors.CollatedSpecComparison
import com.example.openobd.domain.connectors.Gor3aEngineSpec
import com.example.openobd.domain.connectors.MeterAppVehicleRecord
import com.example.openobd.domain.connectors.SpecComparisonStatus
import java.util.Locale

/**
 * Pure-Kotlin helper & synthesis engine for the **All-Libs Unified Hub, Smart Cleanup & Guided Help**.
 * Zero Android dependencies — 100% JVM unit-testable.
 */
object AllLibsHubEngine {

    fun presetSelection(preset: UnifiedRunPreset, isHonda: Boolean = false): Set<UnifiedLibId> = when (preset) {
        UnifiedRunPreset.ALL -> UnifiedLibId.entries.toSet()
        UnifiedRunPreset.OFFLINE_LIBS -> UnifiedLibId.entries.filterNot { it.requiresLiveBus }.toSet()
        UnifiedRunPreset.SAFETY -> buildSet {
            add(UnifiedLibId.OBD_LIVE_DTC)
            add(UnifiedLibId.UDS_MULTI_ECU)
            add(UnifiedLibId.CARUSPEX_INTEL)
            add(UnifiedLibId.OBDEX_CC0)
            add(UnifiedLibId.WAL33D_DTC)
            add(UnifiedLibId.MECH_OBDIUM)
            add(UnifiedLibId.DPF_BATTERY_TPMS)
            if (isHonda) add(UnifiedLibId.HONDA_HDS)
        }
        UnifiedRunPreset.LIVE_BUS -> setOf(
            UnifiedLibId.OBD_LIVE_DTC,
            UnifiedLibId.UDS_MULTI_ECU,
            UnifiedLibId.OBDB_SIGNALSETS,
            UnifiedLibId.OPENDBC_CAN,
            UnifiedLibId.OBDEX_CC0,
            UnifiedLibId.DPF_BATTERY_TPMS,
        )
        UnifiedRunPreset.NONE -> emptySet()
    }

    fun evaluateCleanupSafety(
        isConnected: Boolean,
        isSimulator: Boolean,
        dtcClearLocked: Boolean,
        activeDtcs: List<UnifiedDtcConsensus>,
        faultedUdsModuleCount: Int,
        doNotDriveRecallCount: Int,
        isMilFlashing: Boolean,
        hasRedWarningLight: Boolean,
        liveRpm: Double?,
    ): CleanupSafetyAssessment {
        val blockers = mutableListOf<String>()
        val cautions = mutableListOf<String>()
        val prerequisites = listOf(
            "Park safely on level ground with parking brake engaged.",
            "Set ignition to KEY ON, ENGINE OFF (avoid clearing while engine is running).",
            "Save a Pre-Clear Backup Report first so fault codes & freeze-frame evidence aren't lost.",
            "After clearing, complete a normal drive cycle to re-set emissions readiness monitors.",
        )

        if (!isConnected) {
            return CleanupSafetyAssessment(
                readiness = CleanupReadiness.OFFLINE_APP_ONLY,
                blockers = listOf("No OBD-II adapter connected — vehicle ECU clearing (Mode 04 / UDS 0x14) is disabled. App-only backup & cache cleanup remain available."),
                cautions = emptyList(),
                prerequisites = prerequisites,
                canRunVehicleClear = false,
                canRunAppOnlyCleanup = true,
                faultedUdsModuleCount = 0,
                activeDtcCount = activeDtcs.size,
                driveCycleDtcCount = activeDtcs.count { it.flagsSummary.contains("DRIVE CYCLE", ignoreCase = true) },
            )
        }

        if (dtcClearLocked) {
            blockers += "DTC Clear Safety Lock is ON. Turn it OFF below only after you have recorded/repaired the faults."
        }
        if (liveRpm != null && liveRpm.isFinite() && liveRpm > 200.0 && !isSimulator) {
            cautions += "Engine appears to be running (${liveRpm.toInt()} RPM). Switch to Key ON, Engine OFF before clearing."
        }
        if (doNotDriveRecallCount > 0) {
            cautions += "$doNotDriveRecallCount DO NOT DRIVE recall(s) matched in Caruspex — clearing codes does NOT fix a safety recall."
        }
        if (isMilFlashing) {
            cautions += "Flashing MIL / active misfire detected — fix ignition/fuel hardware before clearing to avoid catalyst damage."
        }
        if (hasRedWarningLight) {
            cautions += "Critical overheat / oil pressure / SRS airbag fault present — diagnose physically before clearing."
        }
        val limpCnt = activeDtcs.count { it.flagsSummary.contains("LIMP MODE", ignoreCase = true) }
        if (limpCnt > 0) {
            cautions += "$limpCnt active code(s) can trigger LIMP MODE (OBDex CC0). Codes will return immediately if root cause persists."
        }
        val oemCnt = activeDtcs.count { it.hasOemDivergence }
        if (oemCnt > 0) {
            cautions += "$oemCnt code(s) have OEM-divergent definitions across brands (Wal33D) — verify make-specific meaning before clearing."
        }
        val driveCycleCnt = activeDtcs.count { it.flagsSummary.contains("DRIVE CYCLE", ignoreCase = true) }
        if (driveCycleCnt > 0) {
            cautions += "$driveCycleCnt code(s) require a full OBD-II drive cycle after repair to verify monitors turn READY."
        }

        val readiness = when {
            dtcClearLocked -> CleanupReadiness.BLOCKED_LOCKED
            cautions.isNotEmpty() -> CleanupReadiness.CAUTION
            else -> CleanupReadiness.READY
        }

        return CleanupSafetyAssessment(
            readiness = readiness,
            blockers = blockers,
            cautions = cautions,
            prerequisites = prerequisites,
            canRunVehicleClear = !dtcClearLocked,
            canRunAppOnlyCleanup = true,
            faultedUdsModuleCount = faultedUdsModuleCount,
            activeDtcCount = activeDtcs.size,
            driveCycleDtcCount = driveCycleCnt,
        )
    }

    fun buildHelpActions(
        vehicleLabel: String,
        normalizedMake: String,
        isConnected: Boolean,
        isSimulator: Boolean,
        isHonda: Boolean,
        dlcSocketHint: String,
        dtcConsensus: List<UnifiedDtcConsensus>,
        recallCount: Int,
        doNotDriveRecallCount: Int,
        obdbMatchedRepos: List<String>,
        opendbcMatchedDbcs: List<String>,
        primaryEngine: Gor3aEngineSpec?,
        cachedDiyGuideCount: Int,
        vitalTripCount: Int,
        specComparisons: List<CollatedSpecComparison>,
        faultedUdsModuleCount: Int,
    ): List<UnifiedHelpAction> = buildList {
        if (doNotDriveRecallCount > 0) {
            add(
                UnifiedHelpAction(
                    priority = "URGENT",
                    title = "Check $doNotDriveRecallCount DO NOT DRIVE recall(s)",
                    whyItMatters = "Caruspex matched severe safety recall notice(s) for $normalizedMake. Do not clear warnings to hide these.",
                    whatToDo = "Open Caruspex Recalls and verify your VIN with an authorized dealer before driving.",
                    target = CollatedModuleTarget.CARUSPEX_RECALLS,
                    targetArg = normalizedMake,
                    ctaLabel = "Open Recalls",
                )
            )
        }
        val critDtcs = dtcConsensus.filter { it.severityBadge == "CRITICAL" || it.severityBadge == "HIGH" }
        if (critDtcs.isNotEmpty()) {
            val top = critDtcs.first()
            add(
                UnifiedHelpAction(
                    priority = "URGENT",
                    title = "Triage ${critDtcs.size} critical/high fault(s) starting with ${top.code}",
                    whyItMatters = top.title + if (top.hasOemDivergence) " (OEM meanings differ — verify brand definition!)" else "",
                    whatToDo = top.topStep.ifBlank { "Open Race Engineer AI+ to see plain-English causes, checks & 3D car pin." },
                    target = CollatedModuleTarget.RACE_ENGINEER,
                    targetArg = top.code,
                    ctaLabel = "Analyze ${top.code}",
                )
            )
        }
        if (!isConnected) {
            add(
                UnifiedHelpAction(
                    priority = "SAFETY",
                    title = "Connect OBD-II adapter for live verification",
                    whyItMatters = "Offline libraries are loaded, but live Mode 01/03/04, UDS 0x14 & readiness checks require your vehicle.",
                    whatToDo = if (dlcSocketHint.isNotBlank()) {
                        "Plug adapter into OBD-II socket ($dlcSocketHint), turn Key ON (engine off), or use Demo Mode to test safely."
                    } else {
                        "Locate the 16-pin OBD-II port under the driver dash, turn Key ON, and pair via Bluetooth/USB/Wi-Fi."
                    },
                    target = CollatedModuleTarget.ONE_CLICK,
                    ctaLabel = "1-Click Scan",
                )
            )
        }
        if (dtcConsensus.isNotEmpty() || faultedUdsModuleCount > 0) {
            add(
                UnifiedHelpAction(
                    priority = "CLEANUP",
                    title = "Backup & run Smart Cleanup (${dtcConsensus.size} DTC / $faultedUdsModuleCount UDS mod)",
                    whyItMatters = "Clears fault memory cleanly with a saved pre-clear report and automatic post-clear verification.",
                    whatToDo = "Switch to the Smart Cleanup tab, confirm your safety checks, keep Backup & Verify ON, and run cleanup.",
                    goToCleanupTab = true,
                    ctaLabel = "Go to Cleanup",
                )
            )
        }
        if (dtcConsensus.any { it.hasOemDivergence }) {
            add(
                UnifiedHelpAction(
                    priority = "FIX",
                    title = "Resolve OEM-divergent DTC wording before replacing parts",
                    whyItMatters = "Wal33D found conflicting manufacturer descriptions for at least one fault code.",
                    whatToDo = if (isHonda) "Cross-check against Honda HDS 36K and Caruspex before ordering parts."
                    else "Cross-check in Master Report (OBDex + Wal33D + Caruspex) and your vehicle FSM.",
                    target = if (isHonda) CollatedModuleTarget.HONDA_HDS else CollatedModuleTarget.MASTER_REPORT,
                    targetArg = dtcConsensus.firstOrNull { it.hasOemDivergence }?.code.orEmpty(),
                    ctaLabel = if (isHonda) "Open HDS" else "Compare DBs",
                )
            )
        }
        if (isHonda) {
            add(
                UnifiedHelpAction(
                    priority = "FIX",
                    title = "Use Honda HDS 36K Suite for $vehicleLabel",
                    whyItMatters = "Honda/Acura platform detected — HDS adds OEM-specific DTC descriptions, repair help & VCAN rules.",
                    whatToDo = "Open Honda HDS to inspect platform-exact fault trees and wiring hints.",
                    target = CollatedModuleTarget.HONDA_HDS,
                    targetArg = dtcConsensus.firstOrNull()?.code.orEmpty(),
                    ctaLabel = "Honda HDS",
                )
            )
        }
        val drifts = specComparisons.filter { it.status == SpecComparisonStatus.DELTA }
        if (drifts.isNotEmpty()) {
            add(
                UnifiedHelpAction(
                    priority = "FIX",
                    title = "Investigate ${drifts.size} live-vs-factory benchmark drift(s)",
                    whyItMatters = drifts.joinToString("; ") { "${it.metric}: ${it.liveOrDetectedValue} vs ${it.factoryValue}" },
                    whatToDo = "Inspect fuel trims, air filter, tire pressure, and dyno curb weight.",
                    target = CollatedModuleTarget.CAR_3D,
                    ctaLabel = "3D Car X-Ray",
                )
            )
        }
        if (primaryEngine?.curbWeightKg != null) {
            add(
                UnifiedHelpAction(
                    priority = "VERIFY",
                    title = "Use factory ${primaryEngine.curbWeightKg} kg curb weight for Dyno",
                    whyItMatters = "Accurate mass from gor3a (ODbL 1.0) improves WHP, torque, and 0–100 calculations.",
                    whatToDo = "Open Dyno or Collated specs and apply ${primaryEngine.curbWeightKg} kg & drivetrain.",
                    target = CollatedModuleTarget.DYNO,
                    ctaLabel = "Open Dyno",
                )
            )
        }
        if (obdbMatchedRepos.isNotEmpty() || opendbcMatchedDbcs.isNotEmpty()) {
            val target = if (obdbMatchedRepos.isNotEmpty()) CollatedModuleTarget.OBDB_BROWSER else CollatedModuleTarget.OPENDBC
            val arg = obdbMatchedRepos.firstOrNull() ?: opendbcMatchedDbcs.firstOrNull()?.substringBefore(" (").orEmpty()
            add(
                UnifiedHelpAction(
                    priority = "VERIFY",
                    title = "Enable vehicle-specific extended PIDs / CAN maps",
                    whyItMatters = "Matched ${obdbMatchedRepos.size} OBDb repo(s) and ${opendbcMatchedDbcs.size} opendbc DBC(s) for $normalizedMake.",
                    whatToDo = "Inspect extra live sensors (trans temp, steering angle, wheel speed) without sending writes.",
                    target = target,
                    targetArg = arg,
                    ctaLabel = if (obdbMatchedRepos.isNotEmpty()) "Open OBDb" else "Open opendbc",
                )
            )
        }
        if (cachedDiyGuideCount == 0) {
            add(
                UnifiedHelpAction(
                    priority = "LEARN",
                    title = "Pull offline DIY repair guides (iFixit API 2.0)",
                    whyItMatters = "Saves step-by-step tools, parts, and torque guidance locally for garage use without internet.",
                    whatToDo = "Open vPIC & Guides or Master Report → Fetch DIY Guides.",
                    target = CollatedModuleTarget.VPIC_GUIDES,
                    ctaLabel = "iFixit Guides",
                )
            )
        }
        if (vitalTripCount < 2) {
            add(
                UnifiedHelpAction(
                    priority = "VERIFY",
                    title = "Log 2+ trips for automatic regression drift detection",
                    whyItMatters = "Multi-trip comparison spots creeping voltage drop, high coolant peaks & worsening fuel trims early.",
                    whatToDo = "Keep Vital Snapshots ON while driving (currently $vitalTripCount trip(s) saved).",
                    target = CollatedModuleTarget.VITAL_SNAPSHOTS,
                    ctaLabel = "Vital Trips",
                )
            )
        }
        if (recallCount > 0 && doNotDriveRecallCount == 0) {
            add(
                UnifiedHelpAction(
                    priority = "LEARN",
                    title = "Review $recallCount advisory recall(s) in Caruspex",
                    whyItMatters = "Manufacturer safety campaigns may qualify for free dealer repair.",
                    whatToDo = "Check recall descriptions and service resets before DIY work.",
                    target = CollatedModuleTarget.CARUSPEX_RECALLS,
                    targetArg = normalizedMake,
                    ctaLabel = "View Recalls",
                )
            )
        }
        if (isSimulator) {
            add(
                UnifiedHelpAction(
                    priority = "LEARN",
                    title = "Running in Demo / Simulator Mode",
                    whyItMatters = "Live figures reflect simulated vehicle telemetry — connect your ELM327/CAN adapter for real readings.",
                    whatToDo = "Use Demo Mode to rehearse checks & cleanup workflow safely before plugging into a real car.",
                    target = CollatedModuleTarget.VEHICLE_360,
                    ctaLabel = "Vehicle 360°",
                )
            )
        }
    }

    fun libraryCheatSheet(): List<LibraryCheatSheetItem> = listOf(
        LibraryCheatSheetItem(UnifiedLibId.OBD_LIVE_DTC, "Always with adapter plugged in", "Live RPM/coolant/voltage/trims + Mode 03/07/0A codes"),
        LibraryCheatSheetItem(UnifiedLibId.UDS_MULTI_ECU, "Check beyond the engine light", "ABS, Airbag, BCM, Cluster & Transmission fault codes"),
        LibraryCheatSheetItem(UnifiedLibId.HONDA_HDS, "Whenever Honda or Acura is connected", "36,000+ OEM codes, repair help trees & VCAN rules"),
        LibraryCheatSheetItem(UnifiedLibId.OBDB_SIGNALSETS, "Want extra brand sensors", "Community-maintained Mode 01/21/22 extended PIDs"),
        LibraryCheatSheetItem(UnifiedLibId.OPENDBC_CAN, "Passive CAN monitoring / no TX", "Raw steering, wheel speed, brake & radar decoding"),
        LibraryCheatSheetItem(UnifiedLibId.CARUSPEX_INTEL, "First lookup for any VIN or model", "OBD socket photo/spot, UDS ECUs, recalls & reset steps"),
        LibraryCheatSheetItem(UnifiedLibId.OBDEX_CC0, "Triage whether a fault is DIY", "Limp/MIL flags, EUR est. cost/time & live PID range check"),
        LibraryCheatSheetItem(UnifiedLibId.WAL33D_DTC, "Suspect a generic definition is wrong", "OEM vs generic collision alert across 33 brands"),
        LibraryCheatSheetItem(UnifiedLibId.GOR3A_SPECS, "Benchmarking power or economy", "Factory HP/Nm, curb weight, 0–100 & L/100km"),
        LibraryCheatSheetItem(UnifiedLibId.METERAPP_DB, "Confirming class & regional trims", "Global & India model-year registry (228K rows)"),
        LibraryCheatSheetItem(UnifiedLibId.MECH_OBDIUM, "Extra B/C/P/U fault coverage", "4,730 DTCs, J2012 breakdown, 127 GME PIDs & replay"),
        LibraryCheatSheetItem(UnifiedLibId.VPIC_OFFLINE, "US/global 17-digit VIN specs", "Official gov VIN/WMI decode + local SQLite dump"),
        LibraryCheatSheetItem(UnifiedLibId.IFIXIT_DIY, "Before turning a wrench", "Step-by-step tools, parts & instructions saved offline"),
        LibraryCheatSheetItem(UnifiedLibId.DPF_BATTERY_TPMS, "Diesel, weak starts, or tire alerts", "Soot/ash, starter crank amps, alternator & PSI"),
        LibraryCheatSheetItem(UnifiedLibId.PERF_EGT_NOISE, "Track pulls or odd noises", "WHP peak, 0–100, peak G, turbo EGT & NVH findings"),
        LibraryCheatSheetItem(UnifiedLibId.WIRING_PINOUT, "Electrical/open-circuit faults", "J1962 pins, DMM voltage checks & 5V ref continuity"),
        LibraryCheatSheetItem(UnifiedLibId.VITAL_CRANK_HISTORY, "Intermittent or worsening bugs", "Multi-trip drift trends & cranking breakout logs"),
        LibraryCheatSheetItem(UnifiedLibId.MANUALS_EXT_AI, "Complex repairs (zero API key)", "FSM PDF excerpts + copy-paste External AI dossier"),
    )

    fun finalizeReport(
        partial: AllLibsUnifiedReport,
        dtcClearLocked: Boolean,
        faultedUdsModuleCount: Int,
        isMilFlashing: Boolean,
        hasRedWarningLight: Boolean,
        liveRpm: Double?,
        cachedDiyGuideCount: Int,
        vitalTripCount: Int,
    ): AllLibsUnifiedReport {
        val cleanupSafety = evaluateCleanupSafety(
            isConnected = partial.isConnected,
            isSimulator = partial.isSimulator,
            dtcClearLocked = dtcClearLocked,
            activeDtcs = partial.dtcConsensus,
            faultedUdsModuleCount = faultedUdsModuleCount,
            doNotDriveRecallCount = partial.doNotDriveRecallCount,
            isMilFlashing = isMilFlashing,
            hasRedWarningLight = hasRedWarningLight,
            liveRpm = liveRpm,
        )

        val alertCnt = partial.results.count { it.status == UnifiedCheckStatus.FAIL }
        val warnCnt = partial.results.count { it.status == UnifiedCheckStatus.WARN }
        val critDtcCnt = partial.dtcConsensus.count { it.severityBadge == "CRITICAL" }
        val hasMeasuredState = partial.isConnected || partial.isSimulator || partial.dtcConsensus.isNotEmpty() || partial.doNotDriveRecallCount > 0

        val computedScore: Int?
        val verdict: String
        if (!hasMeasuredState) {
            computedScore = null
            verdict = "OFFLINE BASELINE"
        } else {
            var s = 100
            s -= critDtcCnt * 20
            s -= partial.dtcConsensus.count { it.severityBadge == "HIGH" || it.severityBadge == "WARNING" } * 9
            s -= partial.doNotDriveRecallCount * 22
            s -= alertCnt * 8
            s -= warnCnt * 4
            computedScore = s.coerceIn(5, 100)
            verdict = when {
                computedScore >= 85 -> "HEALTHY"
                computedScore >= 68 -> "WATCH"
                computedScore >= 45 -> "ACTION NEEDED"
                else -> "CRITICAL"
            }
        }

        val help = buildHelpActions(
            vehicleLabel = partial.vehicleLabel,
            normalizedMake = partial.normalizedMake,
            isConnected = partial.isConnected,
            isSimulator = partial.isSimulator,
            isHonda = partial.isHondaPlatform,
            dlcSocketHint = partial.dlcSocketHint,
            dtcConsensus = partial.dtcConsensus,
            recallCount = partial.recallCount,
            doNotDriveRecallCount = partial.doNotDriveRecallCount,
            obdbMatchedRepos = partial.obdbMatchedRepos,
            opendbcMatchedDbcs = partial.opendbcMatchedDbcs,
            primaryEngine = partial.primaryEngine,
            cachedDiyGuideCount = cachedDiyGuideCount,
            vitalTripCount = vitalTripCount,
            specComparisons = partial.specComparisons,
            faultedUdsModuleCount = faultedUdsModuleCount,
        )

        val ran = partial.results.count { it.status != UnifiedCheckStatus.SKIPPED && it.status != UnifiedCheckStatus.QUEUED && it.status != UnifiedCheckStatus.RUNNING }
        val exec = buildString {
            append("${partial.vehicleLabel.ifBlank { "Vehicle" }} — $verdict")
            if (computedScore != null) append(" ($computedScore/100)")
            append(" · ${partial.dataModeLabel}. Ran $ran/${partial.results.size} selected check(s): ")
            append("${partial.dtcConsensus.size} DTC(s), $warnCnt warning(s), $alertCnt alert(s)")
            if (partial.doNotDriveRecallCount > 0) append(", ${partial.doNotDriveRecallCount} DO NOT DRIVE recall(s)")
            append(".")
        }

        val built = partial.copy(
            score = computedScore,
            verdictLabel = verdict,
            executiveSummary = exec,
            cleanupSafety = cleanupSafety,
            helpActions = help,
        )
        return built.copy(markdownReport = buildMarkdown(built))
    }

    fun buildMarkdown(r: AllLibsUnifiedReport): String = buildString {
        appendLine("# OpenOBD AI — All-Libs Unified Report")
        appendLine("Vehicle: ${r.vehicleLabel}" + (if (r.vin.isNotBlank()) " · VIN: ${r.vin}" else ""))
        appendLine("Mode: ${r.dataModeLabel} · Verdict: ${r.verdictLabel}" + (r.score?.let { " ($it/100)" } ?: ""))
        if (r.dlcSocketHint.isNotBlank()) appendLine("OBD-II Socket: ${r.dlcSocketHint}")
        appendLine()
        appendLine(r.executiveSummary)
        appendLine()
        appendLine("## Library Results (${r.ranCount}/${r.results.size})")
        r.results.forEach { res ->
            appendLine("- [${res.status.label}] ${res.id.title}: ${res.headline} (${res.durationMs} ms)")
            res.details.take(3).forEach { d -> appendLine("  - $d") }
        }
        if (r.dtcConsensus.isNotEmpty()) {
            appendLine()
            appendLine("## Unified DTC Consensus (${r.dtcConsensus.size})")
            r.dtcConsensus.forEach { d ->
                appendLine("- ${d.code} [${d.severityBadge}${if (d.diyBadge.isNotBlank()) " | ${d.diyBadge}" else ""}]: ${d.title}")
                if (d.sources.isNotEmpty()) appendLine("  - Sources: ${d.sources.joinToString(", ")}")
                if (d.conflictNote.isNotBlank()) appendLine("  - Note: ${d.conflictNote}")
                if (d.topCause.isNotBlank()) appendLine("  - Top Cause: ${d.topCause}")
                if (d.topStep.isNotBlank()) appendLine("  - Next Check: ${d.topStep}")
            }
        }
        appendLine()
        appendLine("## Cleanup Safety Gate: ${r.cleanupSafety.readiness.label}")
        r.cleanupSafety.blockers.forEach { appendLine("- [BLOCKER] $it") }
        r.cleanupSafety.cautions.forEach { appendLine("- [CAUTION] $it") }
        if (r.helpActions.isNotEmpty()) {
            appendLine()
            appendLine("## Guided Help & Next Steps")
            r.helpActions.forEachIndexed { idx, a ->
                appendLine("${idx + 1}. [${a.priority}] ${a.title} — ${a.whatToDo}")
            }
        }
        appendLine()
        appendLine("Attribution: Caruspex · HondaDiagnosticSuite · OBDb · commaai/opendbc · foerbsnavi/OBDex (CC0 1.0) · Wal33D/dtc-database (MIT) · gor3a/vehicle-makes-models (ODbL 1.0) · MeterApp/vehicle-db (ISC) · Open-Mechanic (MIT) · OBDium (GPL-3.0) · NHTSA vPIC · iFixit API 2.0.")
    }.trimEnd()
}
