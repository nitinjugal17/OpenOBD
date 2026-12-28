package com.example.openobd.domain.intelligence

import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.honda.HondaDatabaseStore
import com.example.openobd.data.mechobdium.OpenMechanicObdiumRepository
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.acoustics.FindingSeverity
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.BatteryOverallVerdict
import com.example.openobd.domain.battery.ObdBatteryParser
import com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge
import com.example.openobd.domain.caruspex.TriageBucket
import com.example.openobd.domain.dtc.MotorsportDtcAnalyst
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.egt.EgtAlertZone
import com.example.openobd.domain.egt.EgtAndTurbineCalculator
import com.example.openobd.domain.egt.EgtObdSensorBundle
import com.example.openobd.domain.manual.ManualRetriever
import com.example.openobd.domain.obd.DpfDecoder
import com.example.openobd.domain.obd.DpfHealthLevel
import com.example.openobd.domain.obd.DtcDatabase
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.EcuScanProfile
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.FullVehicleScanReport
import com.example.openobd.domain.obd.CaringCaribouScriptBuilder
import com.example.openobd.domain.obdb.ObdbSignalDecoder
import com.example.openobd.domain.opendbc.OpendbcParser
import com.example.openobd.domain.pro.CanSignalDomain
import com.example.openobd.domain.pro.CanSignalDomainClassifier
import com.example.openobd.domain.pro.OpendbcPlatformGuide
import com.example.openobd.domain.pro.SlcanAndCandumpParser
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TirePressureCalculator
import com.example.openobd.domain.tpms.WheelActionSeverity
import com.example.openobd.domain.wiring.ContinuityTestEngine
import com.example.openobd.domain.wiring.ContinuityTestScenario
import com.example.openobd.domain.wiring.WireCheckStatus
import com.example.openobd.domain.wiring.WiringCheckReport
import com.example.openobd.domain.wiring.WiringDiagnosticsEngine
import kotlinx.coroutines.CancellationException
import java.util.Locale
import kotlin.math.abs

/**
 * 14-Stage All-In-One Master Diagnostic Orchestrator.
 *
 * Runs EVERY bundled offline library and hardware/protocol diagnostic engine in tandem
 * from a single tap:
 *   1. Vehicle Identity / VIN / JDM Frame Decode
 *   2. OBD-II Live Telemetry & DTCs
 *   3. Multi-ECU UDS Scan + Kali CaringCaribou Read-Only Companion
 *   4. Honda / Acura HDS 36K + 29-bit VCAN Probe
 *   5. OBDb 940-Repo v3 Live Signalsets (strictly read-only 01/21/22)
 *   6. commaai/opendbc 92-DBC Passive Zero-TX CAN Decode
 *   7. Caruspex Recalls, Triage, ECUs, PID Packs & Service Guides
 *   8. DPF & Emissions Aftertreatment
 *   9. Battery, Starter & Alternator Health + Harness Drop
 *  10. TPMS & TRA/ETRTO Tire Load Physics
 *  11. Performance (Dyno, Drag, G-G) & EGT / Turbine Thermodynamics
 *  12. Acoustics & NVH Fault Scan
 *  13. Wiring, J1962 Pinouts, DMM & 5V Reference Continuity
 *  14. Manuals RAG, Motorsport Race Engineer & Saved External AI Synthesis
 *
 * Safety contract: strictly READ-ONLY across every bus/ECU/library operation.
 * Zero writes, zero clears, zero unlocks, zero fuzzing.
 */
object OneClickDiagnosisEngine {

    suspend fun runFullDiagnosis(
        input: OneClickDiagnosisInput,
        protocolEngine: Elm327ProtocolEngine? = null,
        caruspexRepository: CaruspexRepository? = null,
        hondaDatabaseStore: HondaDatabaseStore? = null,
        obdbRepository: ObdbRepository? = null,
        opendbcRepository: OpendbcRepository? = null,
        mechObdiumRepository: OpenMechanicObdiumRepository? = null,
        connectorLibsRepository: com.example.openobd.data.connectors.ConnectorLibsRepository? = null,
        obdexRepository: com.example.openobd.data.obdex.ObdexRepository? = null,
        onProgress: (OneClickDiagnosisReport) -> Unit = {},
    ): OneClickDiagnosisReport {
        val startedMs = System.currentTimeMillis()
        val liveEngine = if (input.isObdConnected) protocolEngine else null
        val stages = DiagStageId.entries.map { OneClickStageResult(id = it) }.toMutableList()
        val actions = mutableListOf<OneClickActionItem>()

        val cleanProfileLabel = listOf(input.vehicleProfile.year, input.vehicleProfile.make, input.vehicleProfile.model)
            .filter { it.isNotBlank() }.joinToString(" ").trim()
        var vehicleLabel = cleanProfileLabel.ifBlank { input.vehicleProfile.displayTitle().takeIf { input.vehicleProfile.isConfigured }.orEmpty() }
        var vin = input.vehicleProfile.vin.trim().uppercase(Locale.US)
        var scanProfile = input.selectedScanProfile ?: EcuScanProfile.suggestForVehicle(vehicleLabel)
        var liveSnap: VehicleHealthSnapshot? = input.currentSnapshot
        var dtcs: List<DtcRecord> = input.currentDtcs
        var ecuInfo = input.currentEcuInfo
        var fullScanReport: FullVehicleScanReport? = input.currentFullScanReport
        var dpfSnap = input.currentDpfSnapshot
        var wiringReport: WiringCheckReport? = null
        var wiringSummary = ""
        var tpmsSummary = ""
        var batterySummary = ""
        var dpfSummary = ""
        var canDecodedCount = 0
        var canIsPreview = false
        var obdbReadSummary = ""
        var hondaSummary = ""
        var udsSummary = ""
        var manualQuotes: List<String> = emptyList()
        var raceEngineerVerdict = ""
        var recallCount = 0
        var dndRecallCount = 0
        var penaltyPoints = 0
        var hasCriticalStop = false

        fun snapshotReport(isRunning: Boolean, activeTitle: String, finishedMs: Long? = null): OneClickDiagnosisReport {
            val doneCount = stages.count { it.status != DiagStageStatus.QUEUED && it.status != DiagStageStatus.RUNNING }
            val progress = (doneCount.toFloat() / stages.size.coerceAtLeast(1)).coerceIn(0f, 1f)
            val score = (100 - penaltyPoints).coerceIn(5, 100)
            val flag = when {
                hasCriticalStop || stages.any { it.status == DiagStageStatus.FAIL && it.id in setOf(DiagStageId.CARUSPEX_INTEL, DiagStageId.OBD_LIVE_DTC) && dndRecallCount > 0 } ->
                    PitWallFlag.BOX_NOW
                hasCriticalStop || stages.any { it.status == DiagStageStatus.FAIL } || score < 70 ->
                    PitWallFlag.BOX_NOW
                stages.any { it.status == DiagStageStatus.WARN } || score < 88 ->
                    PitWallFlag.CAUTION_LIMP
                else -> PitWallFlag.STAY_OUT
            }
            val effectiveLabel = vehicleLabel.ifBlank { "Vehicle" }
            val sortedActions = actions.sortedBy {
                when (it.priority) {
                    "URGENT" -> 0
                    "WARN" -> 1
                    "RECOMMENDED" -> 2
                    else -> 3
                }
            }.distinctBy { it.title }
            val passCnt = stages.count { it.status == DiagStageStatus.PASS }
            val warnCnt = stages.count { it.status == DiagStageStatus.WARN }
            val failCnt = stages.count { it.status == DiagStageStatus.FAIL }
            val plain = if (isRunning) {
                "Running stage ${doneCount + 1}/${stages.size}: $activeTitle"
            } else {
                buildString {
                    append("$effectiveLabel — Master Score $score/100 (${flag.label}). ")
                    append("$passCnt pass · $warnCnt warn · $failCnt fail across ${stages.size} diagnostic engines.")
                    if (dtcs.isNotEmpty()) append(" ${dtcs.distinctBy { it.code.uppercase(Locale.US) }.size} DTC(s) analyzed.")
                    if (dndRecallCount > 0) append(" $dndRecallCount DO NOT DRIVE recall(s) matched.")
                }
            }
            return OneClickDiagnosisReport(
                startedAtMs = startedMs,
                completedAtMs = finishedMs,
                isRunning = isRunning,
                progressFraction = if (isRunning) progress else 1f,
                currentStageTitle = activeTitle,
                vehicleLabel = effectiveLabel,
                vin = vin,
                scanProfile = scanProfile,
                isObdConnected = input.isObdConnected,
                isSimulator = input.isSimulator,
                masterScore = score,
                pitWallFlag = flag,
                plainSummary = plain,
                stages = stages.toList(),
                topActions = sortedActions,
                wiringSummary = wiringSummary,
                wiringReport = wiringReport,
                tpmsSummary = tpmsSummary,
                batterySummary = batterySummary,
                dpfSummary = dpfSummary,
                canDecodedCount = canDecodedCount,
                canIsPreview = canIsPreview,
                obdbReadSummary = obdbReadSummary,
                hondaSummary = hondaSummary,
                udsSummary = udsSummary,
                manualQuotes = manualQuotes,
                raceEngineerVerdict = raceEngineerVerdict,
                matchedDtcCodes = dtcs.map { it.code.uppercase(Locale.US) }.distinct(),
                recallCount = recallCount,
                doNotDriveRecallCount = dndRecallCount,
                refreshedEcuInfo = ecuInfo,
                refreshedDtcs = dtcs,
                refreshedFullScanReport = fullScanReport,
                refreshedDpfSnapshot = dpfSnap,
            )
        }

        suspend fun runStage(id: DiagStageId, block: suspend () -> OneClickStageResult) {
            val idx = id.order - 1
            stages[idx] = stages[idx].copy(status = DiagStageStatus.RUNNING, headline = "Scanning ${id.shortBadge}...")
            onProgress(snapshotReport(isRunning = true, activeTitle = id.title))
            val t0 = System.currentTimeMillis()
            val result = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                OneClickStageResult(
                    id = id,
                    status = DiagStageStatus.WARN,
                    headline = "${id.shortBadge} completed with fallback (${e.javaClass.simpleName})",
                    detailLines = listOf(e.message?.take(120) ?: "Recovered cleanly without blocking remaining stages."),
                )
            }
            val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            stages[idx] = result.copy(id = id, durationMs = elapsed)
            onProgress(snapshotReport(isRunning = true, activeTitle = id.title))
        }

        // ---- Stage 1: Vehicle Identity, VIN & Profile ----
        var makeHint = ""
        var modelHint = ""
        var isHonda = false
        var vinDecode: com.example.openobd.domain.caruspex.CaruspexVinDecodeResult? = null
        runStage(DiagStageId.IDENTITY_VIN) {
            if (liveEngine != null) {
                val readInfo = try {
                    liveEngine.readDeepEcuInfo(supportedMode01Pids = input.supportedPids)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (readInfo != null) {
                    ecuInfo = readInfo
                    val ecuVin = readInfo.vinInfo?.vin.orEmpty().trim().uppercase(Locale.US)
                    if (vin.isBlank() && ecuVin.isNotBlank()) vin = ecuVin
                }
            }
            vinDecode = if (vin.isNotBlank()) {
                safeCall { caruspexRepository?.decodeVin(vin) }
            } else null
            val vinGen = vinDecode?.matchedGeneration
            vehicleLabel = when {
                vinGen != null && vehicleLabel.isNotBlank() && !vehicleLabel.contains(vinGen.model, ignoreCase = true) -> {
                    val yr = vinDecode?.modelYear?.toString().orEmpty()
                    val base = if (yr.isNotEmpty() && !vehicleLabel.contains(yr)) "$yr $vehicleLabel" else vehicleLabel
                    if (base.contains(vinGen.brand, ignoreCase = true)) "$base ${vinGen.model}".trim()
                    else "${if (yr.isNotEmpty()) "$yr " else ""}${vinGen.brand} ${vinGen.model}".trim()
                }
                vehicleLabel.isNotBlank() -> vehicleLabel
                vinGen != null -> listOfNotNull(vinDecode?.modelYear?.toString(), vinGen.brand, vinGen.model).joinToString(" ").trim()
                else -> listOf(vinDecode?.manufacturer.orEmpty(), vinDecode?.modelCodeHint.orEmpty())
                    .filter { it.isNotBlank() }.joinToString(" ")
                    .ifBlank { ecuInfo?.vinInfo?.shortSummary.orEmpty() }
                    .ifBlank { "Vehicle" }
            }
            val (normMake, normModel) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel)
            makeHint = (vinGen?.brand
                ?: vinDecode?.brands?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
                ?: normMake).trim()
            modelHint = (vinGen?.model ?: normModel).trim()
            isHonda = makeHint.contains("honda", ignoreCase = true) ||
                makeHint.contains("acura", ignoreCase = true) ||
                vehicleLabel.contains("honda", ignoreCase = true) ||
                vehicleLabel.contains("acura", ignoreCase = true)
            if (input.selectedScanProfile == null || input.selectedScanProfile == EcuScanProfile.STANDARD_ISO) {
                val suggested = EcuScanProfile.suggestForVehicle(vehicleLabel)
                if (suggested != EcuScanProfile.STANDARD_ISO) scanProfile = suggested
            }
            val lines = buildList {
                add("Label: $vehicleLabel · Scan profile: ${scanProfile.label}")
                if (vin.isNotBlank()) add("VIN/Frame: $vin" + (vinDecode?.checkDigitValid?.let { if (it) " (ISO 3779 check OK)" else " (check digit mismatch)" } ?: ""))
                vinDecode?.manufacturer?.takeIf { it.isNotBlank() }?.let { add("WMI Manufacturer: $it (${vinDecode?.country.orEmpty()})") }
                ecuInfo?.let { info ->
                    info.ecuName?.takeIf { it.isNotBlank() }?.let { add("ECU Name: $it · CALID: ${info.calibrationId ?: "n/a"}") }
                    info.protocolName.takeIf { it.isNotBlank() }?.let { add("Protocol: $it · Mode01 PIDs: ${info.supportedMode01Pids.size}") }
                }
            }
            val status = when {
                vinDecode?.matchedGeneration != null || (vin.isNotBlank() && ecuInfo != null) -> DiagStageStatus.PASS
                vehicleLabel != "Vehicle" || vin.isNotBlank() -> DiagStageStatus.INFO
                else -> DiagStageStatus.WARN
            }
            if (status == DiagStageStatus.WARN) {
                actions.add(OneClickActionItem("RECOMMENDED", "Set Vehicle Profile or Read VIN", "Unlocks exact Caruspex, OBDb, opendbc & UDS module maps", DiagStageId.IDENTITY_VIN, Vehicle360ToolTarget.CARUSPEX_VEHICLES))
            }
            OneClickStageResult(
                id = DiagStageId.IDENTITY_VIN,
                status = status,
                headline = if (vinGen != null) "Resolved ${vinGen.displayTitle}" else "$vehicleLabel (${scanProfile.shortLabel})",
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.CARUSPEX_VEHICLES,
                jumpArg = modelHint.ifBlank { makeHint },
                jumpLabel = "Caruspex",
            )
        }

        // ---- Stage 2: OBD-II Live Telemetry & DTCs ----
        runStage(DiagStageId.OBD_LIVE_DTC) {
            if (liveEngine != null) {
                safeCall { liveEngine.pollSnapshot(input.supportedPids) }?.let { liveSnap = it }
                safeCall { liveEngine.readAllDtcs() }?.let { readDtcs ->
                    dtcs = (readDtcs + dtcs).distinctBy { "${it.code.uppercase(Locale.US)}_${it.mode.name}" }
                }
            }
            val uniqueCodes = dtcs.map { it.code.uppercase(Locale.US) }.distinct()
            val coreMatched = uniqueCodes.count { DtcDatabase.lookupBest(it) != null }
            if (mechObdiumRepository != null) safeCall { mechObdiumRepository.ensureLoaded() }
            if (connectorLibsRepository != null) safeCall { connectorLibsRepository.ensureLoaded() }
            if (obdexRepository != null) safeCall { obdexRepository.ensureLoaded() }
            val moMatched = uniqueCodes.count { mechObdiumRepository?.lookupDtc(it) != null }
            val walMatched = uniqueCodes.count { connectorLibsRepository?.lookupWal33d(it, makeHint) != null }
            val obdexMatched = uniqueCodes.count { obdexRepository?.lookupIndex(it) != null }
            val obdexLimp = uniqueCodes.filter { obdexRepository?.lookupIndex(it)?.limpModePossible == true }
            val obdexPidOut = obdexRepository?.let { repo ->
                com.example.openobd.domain.obdex.ObdexMapper.validateLiveSnapshot(liveSnap, repo.pidSpecsMap()).count { !it.inRange }
            } ?: 0
            val walDivergent = uniqueCodes.filter {
                connectorLibsRepository?.lookupWal33d(it, makeHint)?.hasManufacturerDivergence == true
            }
            val moCritical = uniqueCodes.filter {
                mechObdiumRepository?.lookupOpenMechanic(it)?.severity == "critical"
            }
            val s = liveSnap
            val anomCount = input.anomalyTitles.size
            val hotCoolant = s?.coolantTempC != null && s.coolantTempC >= 105.0
            val critCoolant = s?.coolantTempC != null && s.coolantTempC >= 112.0
            val lowVolt = s?.voltageV != null && s.voltageV < 11.8
            val highTrim = s?.ltftPercent != null && abs(s.ltftPercent) >= 12.0
            if (critCoolant) {
                hasCriticalStop = true
                penaltyPoints += 22
                actions.add(OneClickActionItem("URGENT", "Overheating Alert (${s.coolantTempC.toInt()} °C)", "Cool engine immediately — risk of head gasket/warp", DiagStageId.OBD_LIVE_DTC, Vehicle360ToolTarget.EGT))
            } else if (hotCoolant) {
                penaltyPoints += 10
            }
            if (lowVolt) {
                penaltyPoints += 10
                actions.add(OneClickActionItem("WARN", "Low OBD Voltage (${String.format(Locale.US, "%.2f V", s.voltageV)})", "Inspect battery & alternator harness before trusting ECU faults", DiagStageId.OBD_LIVE_DTC, Vehicle360ToolTarget.BATTERY))
            }
            if (highTrim) {
                penaltyPoints += 6
            }
            if (uniqueCodes.isNotEmpty()) {
                penaltyPoints += (uniqueCodes.size * 5).coerceAtMost(20)
                actions.add(OneClickActionItem("WARN", "Analyze ${uniqueCodes.first()} (${uniqueCodes.size} DTCs)", "Plain motorsport breakdown + cross-library pinpoint fixes", DiagStageId.OBD_LIVE_DTC, Vehicle360ToolTarget.RACE_ENGINEER_DTC, uniqueCodes.first()))
            }
            if (anomCount > 0) penaltyPoints += (anomCount * 4).coerceAtMost(12)

            val lines = buildList {
                if (s != null) {
                    val liveSummary = buildList {
                        s.rpm?.let { add("RPM ${it.toInt()}") }
                        s.speedKmh?.let { add("Speed ${it.toInt()} km/h") }
                        s.coolantTempC?.let { add("ECT ${it.toInt()} °C") }
                        s.voltageV?.let { add(String.format(Locale.US, "Volt %.2f V", it)) }
                        s.stftPercent?.let { add(String.format(Locale.US, "STFT %+.1f%%", it)) }
                        s.ltftPercent?.let { add(String.format(Locale.US, "LTFT %+.1f%%", it)) }
                        s.mafGramsPerSec?.let { add(String.format(Locale.US, "MAF %.1f g/s", it)) }
                    }.joinToString(" · ")
                    if (liveSummary.isNotBlank()) add(liveSummary)
                } else if (liveEngine != null && !input.isSimulator) {
                    add("Vehicle unavailable: ECU did not return live PIDs — verify ignition ON (not ACC), bus awake, and adapter seated.")
                } else {
                    add("No live OBD snapshot — connect a real OBD-II adapter for live vehicle PID polling.")
                }
                add("DTCs: ${uniqueCodes.size} unique ($coreMatched Core · $moMatched Open-Mech/OBDium · $walMatched Wal33D · $obdexMatched OBDex)" + if (uniqueCodes.isNotEmpty()) ": ${uniqueCodes.take(6).joinToString(", ")}" else "")
                if (obdexLimp.isNotEmpty()) add("OBDex LIMP-MODE risk: ${obdexLimp.joinToString(", ")}")
                if (obdexPidOut > 0) add("OBDex Live PID range check: $obdexPidOut sensor(s) out of Mode-01 spec bounds!")
                if (walDivergent.isNotEmpty()) add("Wal33D OEM-divergent code(s): ${walDivergent.joinToString(", ")} — verify exact make meaning.")
                if (moCritical.isNotEmpty()) add("Open-Mechanic CRITICAL: ${moCritical.joinToString(", ")}")
                if (anomCount > 0) add("Active anomalies ($anomCount): ${input.anomalyTitles.take(3).joinToString("; ")}")
                if (input.isMilFlashing) add("⚠ FLASHING MIL active — stop hard throttle immediately!")
            }
            val realVehicleUnresponsive = liveEngine != null && !input.isSimulator &&
                (s == null || com.example.openobd.domain.transport.VehicleLinkStatusResolver.isEmptyVehicleSnapshot(s))
            if (realVehicleUnresponsive) {
                penaltyPoints += 12
                actions.add(OneClickActionItem("URGENT", "Vehicle ECU Not Responding", "Adapter connected, but live PIDs were empty — check ignition ON, adapter fit, or protocol.", DiagStageId.OBD_LIVE_DTC, Vehicle360ToolTarget.FULL_SCAN))
            }
            val status = when {
                critCoolant || input.isMilFlashing || realVehicleUnresponsive -> DiagStageStatus.FAIL
                uniqueCodes.isNotEmpty() || hotCoolant || lowVolt || highTrim || anomCount > 0 -> DiagStageStatus.WARN
                s != null -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.OBD_LIVE_DTC,
                status = status,
                headline = when {
                    realVehicleUnresponsive -> "Vehicle unavailable — ECU returned no live PIDs"
                    uniqueCodes.isNotEmpty() -> "${uniqueCodes.size} DTC(s) active · ${if (s != null) "Live OK" else "Offline cache"}"
                    s != null -> if (input.isSimulator) "Simulator OBD clean · 0 active DTCs" else "Live vehicle clean · 0 active DTCs"
                    else -> "Disconnected · 0 DTCs loaded"
                },
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.RACE_ENGINEER_DTC,
                jumpArg = uniqueCodes.firstOrNull().orEmpty(),
                jumpLabel = "Race Eng",
            )
        }

        // ---- Stage 3: Multi-ECU UDS Scan + Kali CaringCaribou ----
        runStage(DiagStageId.UDS_MULTI_ECU) {
            val brandEcus = safeCall {
                if (makeHint.length >= 2) caruspexRepository?.loadEcusForBrand(makeHint).orEmpty() else emptyList()
            }.orEmpty()
            if (liveEngine != null) {
                val scanned = safeCall {
                    liveEngine.runFullVehicleDtcScan(
                        vehicleLabel = vehicleLabel.ifBlank { "Vehicle" },
                        protocolName = input.protocolName.ifBlank { "AUTO" },
                        modules = scanProfile.modules,
                    )
                }
                if (scanned != null) {
                    fullScanReport = scanned
                    // Merge ALL non-ECM module findings (TCM/ABS/SRS/EPS/HVAC/BMS/BCM/IPC) into collated DTCs
                    val merged = dtcs.toMutableList()
                    scanned.allFindings.forEach { finding ->
                        if (merged.none { it.code.equals(finding.dtc.code, ignoreCase = true) && it.mode == finding.dtc.mode }) {
                            merged.add(finding.dtc)
                        }
                    }
                    dtcs = merged
                }
            }
            val rep = fullScanReport
            val ccPreview = CaringCaribouScriptBuilder.buildReadOnlyScript(scanProfile)
                .lines().firstOrNull { it.startsWith("caringcaribou") }.orEmpty()
            val lines = buildList {
                add("Profile: ${scanProfile.label} (${scanProfile.modules.joinToString("/") { "0x${it.txHeader}" }})")
                if (rep != null && rep.modules.isNotEmpty()) {
                    add("Responded: ${rep.respondingCount}/${rep.modules.size} ECUs · Clean: ${rep.cleanCount} · Faults: ${rep.faultModuleCount} · Health ${rep.healthScore}/100")
                    if (rep.allFindings.isNotEmpty()) {
                        add("Findings: C:${rep.criticalCount} H:${rep.highCount} M:${rep.moderateCount} I:${rep.infoCount} — ${rep.allFindings.take(4).joinToString(", ") { "${it.moduleId}:${it.dtc.code}" }}")
                    }
                    udsSummary = "${rep.respondingCount}/${rep.modules.size} ECUs · ${rep.allFindings.size} fault(s)"
                } else {
                    add("No live UDS sweep yet — connect adapter/Simulator to probe ${scanProfile.modules.size} ECUs.")
                    udsSummary = "Profile ready (${scanProfile.modules.size} ECUs)"
                }
                if (brandEcus.isNotEmpty()) {
                    add("Caruspex brand ECUs (${brandEcus.size}): ${brandEcus.take(5).joinToString(", ") { "${it.name}(${it.requestHex})" }}")
                }
                if (ccPreview.isNotBlank()) {
                    add("Kali CaringCaribou (read-only): $ccPreview")
                }
            }
            val status = when {
                rep != null && rep.criticalCount > 0 -> {
                    hasCriticalStop = true
                    penaltyPoints += 18
                    actions.add(OneClickActionItem("URGENT", "Critical UDS Module Fault (${rep.criticalCount})", rep.allFindings.firstOrNull()?.let { "${it.moduleId} ${it.dtc.code}" } ?: "Open Full Scan", DiagStageId.UDS_MULTI_ECU, Vehicle360ToolTarget.FULL_SCAN))
                    DiagStageStatus.FAIL
                }
                rep != null && rep.faultModuleCount > 0 -> {
                    penaltyPoints += (rep.faultModuleCount * 5).coerceAtMost(15)
                    actions.add(OneClickActionItem("WARN", "${rep.faultModuleCount} ECU(s) Reporting UDS Faults", "Review module-level findings & freeze codes", DiagStageId.UDS_MULTI_ECU, Vehicle360ToolTarget.FULL_SCAN))
                    DiagStageStatus.WARN
                }
                rep != null && rep.respondingCount > 0 -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.UDS_MULTI_ECU,
                status = status,
                headline = if (rep != null && rep.modules.isNotEmpty()) {
                    "${rep.respondingCount}/${rep.modules.size} ECUs · Health ${rep.healthScore}/100"
                } else {
                    "${scanProfile.shortLabel} profile ready (${scanProfile.modules.size} ECUs)"
                },
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.FULL_SCAN,
                jumpLabel = "Full Scan",
            )
        }

        // ---- Stage 4: Honda / Acura HDS 36K Suite ----
        runStage(DiagStageId.HONDA_HDS) {
            val hds = hondaDatabaseStore
            val dtcMatches = mutableListOf<String>()
            var sysCount = 0
            var canRuleCount = 0
            var liveProbeLine = ""
            if (hds != null) {
                if (isHonda) {
                    sysCount = safeCall { hds.systems(query = "").size } ?: 0
                    canRuleCount = safeCall { hds.canRules().values.sumOf { it.size } } ?: 0
                    if (liveEngine != null) {
                        val probe = safeCall { liveEngine.probeHondaVcanReadOnly() }
                        if (probe != null) {
                            val answered = probe.ecus.count { it.answeredPhysical }
                            liveProbeLine = "29-bit VCAN Probe: $answered/${probe.ecus.size} physical · ${probe.summary.take(72)}"
                            // Merge Honda VCAN discovered DTCs into collated DTC list for downstream triage/wiring/AI stages
                            val merged = dtcs.toMutableList()
                            probe.ecus.forEach { ecu ->
                                if (vin.isBlank() && !ecu.vin.isNullOrBlank()) vin = ecu.vin.trim().uppercase(Locale.US)
                                val sysLabel = ecu.matchedSystemTypes.firstOrNull() ?: "VCAN 0x${ecu.address.toString(16).uppercase(Locale.US)}"
                                ecu.dtcs.forEach { rec ->
                                    val cleanCode = rec.code.trim().uppercase(Locale.US)
                                    if (cleanCode.isNotEmpty() && merged.none { it.code.equals(cleanCode, ignoreCase = true) }) {
                                        val (sys, desc) = com.example.openobd.domain.obd.DtcDecoder.lookup(cleanCode, "Honda")
                                        merged.add(DtcRecord(code = cleanCode, mode = com.example.openobd.domain.obd.DtcMode.STORED_03, description = desc, system = "$sysLabel · $sys"))
                                    }
                                }
                            }
                            dtcs = merged
                        }
                    }
                }
                for (d in dtcs.distinctBy { it.code.uppercase(Locale.US) }.take(4)) {
                    val hits = safeCall {
                        hds.lookupDtc(d.code)
                            .ifEmpty {
                                hds.searchDtcs(query = d.code, onlyWithHelp = false, hideTemporary = false, limit = 3)
                                    .filter { it.code.equals(d.code, ignoreCase = true) || it.hondaCode.equals(d.code, ignoreCase = true) }
                            }
                    }.orEmpty()
                    val best = hits.firstOrNull { it.helpKey.isNotBlank() || it.helpText.isNotBlank() } ?: hits.firstOrNull()
                    if (best != null) {
                        dtcMatches.add("${best.system} ${best.code.ifBlank { best.hondaCode }}: ${best.description.take(70)}")
                    }
                }
            }
            hondaSummary = when {
                hds == null -> "HDS DB unavailable"
                isHonda -> "$sysCount systems · $canRuleCount CAN rules · ${dtcMatches.size} DTC hit(s)"
                else -> "Non-Honda vehicle · ${dtcMatches.size} cross-matched DTC hit(s)"
            }
            val lines = buildList {
                if (hds == null) {
                    add("Honda HDS SQLite store not attached in this runtime context.")
                } else {
                    if (isHonda) add("Offline HDS 3.105.12 active: $sysCount systems · $canRuleCount CAN rules (36,000 DTCs)")
                    else add("Vehicle is not Honda/Acura — still checked active DTCs against HDS 36K catalog.")
                    if (liveProbeLine.isNotBlank()) add(liveProbeLine)
                    dtcMatches.forEach { add("DTC match: $it") }
                    if (isHonda && dtcMatches.isEmpty() && dtcs.isEmpty()) add("No active DTCs to match; HDS pinpoint help ready.")
                }
            }
            val status = when {
                hds == null -> DiagStageStatus.SKIPPED
                isHonda && dtcMatches.isNotEmpty() -> DiagStageStatus.WARN
                isHonda -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.HONDA_HDS,
                status = status,
                headline = hondaSummary,
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.HONDA_HDS,
                jumpArg = dtcs.firstOrNull()?.code.orEmpty(),
                jumpLabel = "HDS Suite",
            )
        }

        // ---- Stage 5: OBDb Live v3 Signalsets ----
        val cpxGenQuery = listOf(makeHint, modelHint.substringBefore('(').trim())
            .filter { it.isNotBlank() }.joinToString(" ").trim()
            .ifBlank { vehicleLabel }
        val cpxGens = safeCall {
            val fromVin = vinDecode?.matchedGeneration?.let { listOf(it) }.orEmpty()
            val searched = caruspexRepository?.searchGenerations(cpxGenQuery, limit = 5).orEmpty()
                .ifEmpty { if (makeHint.length >= 2) caruspexRepository?.searchGenerations(makeHint, limit = 5).orEmpty() else emptyList() }
            (fromVin + searched).distinctBy { it.key }.take(5)
        }.orEmpty()
        val obdbAliases = safeCall { caruspexRepository?.loadObdbAliases().orEmpty() }.orEmpty()
        val cpxPidPacks = safeCall { caruspexRepository?.loadPidPacks().orEmpty() }.orEmpty()
        val obdbCatalog = safeCall { obdbRepository?.loadCatalog()?.vehicles.orEmpty() }.orEmpty()
        val dbcIndex = safeCall { opendbcRepository?.loadIndex()?.entries.orEmpty() }.orEmpty()
        val modelYear = vinDecode?.modelYear ?: com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(vehicleLabel)
        val detectedFuel = com.example.openobd.domain.obd.DetectedFuelType.fromObdFuelLabel(ecuInfo?.fuelTypeLabel)
            ?: if (ecuInfo?.milReadiness?.compressionIgnition == true) com.example.openobd.domain.obd.DetectedFuelType.DIESEL else null
        val bridge = UnifiedVehicleLibraryBridge.matchVehicle(
            vehicleLabel = vehicleLabel.takeUnless { it.equals("Vehicle", ignoreCase = true) }.orEmpty(),
            obdbCatalog = obdbCatalog,
            dbcEntries = dbcIndex,
            caruspexGenerations = cpxGens,
            caruspexPidPacks = cpxPidPacks,
            obdbAliases = obdbAliases,
            modelYear = modelYear,
            fuelHintTokens = detectedFuel?.hintTokens().orEmpty(),
            maxPerLibrary = 5,
        )

        val obdbMatchedPackLoaded = mutableListOf<Boolean>()
        runStage(DiagStageId.OBDB_SIGNALS) {
            val matchedRepos = bridge.obdbMatches
            val pidLines = mutableListOf<String>()
            var liveReadOk = 0
            var signalSetLoaded = false
            if (obdbRepository != null && matchedRepos.isNotEmpty()) {
                val top = matchedRepos.first()
                val ss = safeCall {
                    if (modelYear != null) obdbRepository.loadBestSignalSetForYear(top.repo, modelYear)
                    else obdbRepository.loadSignalSet(top.repo)
                }
                if (ss != null) {
                    signalSetLoaded = true
                    pidLines.add("Matched ${top.repo} (${ss.commands.size} commands / ${ss.totalSignals} signals)")
                    val safeCmds = ss.commands.filter { ObdbSignalDecoder.isAllowedReadService(it.service) }.take(2)
                    if (liveEngine != null && safeCmds.isNotEmpty()) {
                        for (cmd in safeCmds) {
                            val res = safeCall { liveEngine.executeObdbCommandReadOnly(cmd) }
                            if (res != null && res.error == null && res.readings.isNotEmpty()) {
                                liveReadOk++
                                val sigStr = res.readings.take(2).joinToString(", ") { "${it.name}=${it.formattedValue}" }
                                pidLines.add("LIVE ${cmd.requestHex}: $sigStr")
                            } else {
                                pidLines.add("PID ${cmd.requestHex}: ${res?.error?.take(64) ?: "No reply"}")
                            }
                        }
                    } else {
                        safeCmds.forEach { cmd ->
                            val sigNames = cmd.signals.take(2).joinToString(", ") { it.name.ifBlank { it.id } }
                            pidLines.add("Ready (read-only ${cmd.requestHex}): $sigNames")
                        }
                    }
                } else {
                    pidLines.add("Matched ${top.repo} in catalog — download signalset in OBDb Browser for offline PID reads.")
                }
                if (matchedRepos.size > 1) {
                    pidLines.add("Also matched: ${matchedRepos.drop(1).take(3).joinToString(", ") { it.repo }}")
                }
            } else {
                pidLines.add("No direct OBDb repo match for '$vehicleLabel' (${obdbCatalog.size} catalog repos indexed).")
            }
            obdbMatchedPackLoaded.add(signalSetLoaded)
            obdbReadSummary = when {
                matchedRepos.isEmpty() -> "No OBDb match"
                liveReadOk > 0 -> "${matchedRepos.first().repo} · $liveReadOk live read(s)"
                signalSetLoaded -> "${matchedRepos.first().repo} · pack loaded"
                else -> "${matchedRepos.first().repo} · download needed"
            }
            OneClickStageResult(
                id = DiagStageId.OBDB_SIGNALS,
                status = when {
                    liveReadOk > 0 || signalSetLoaded -> DiagStageStatus.PASS
                    matchedRepos.isNotEmpty() -> DiagStageStatus.INFO
                    obdbRepository == null -> DiagStageStatus.SKIPPED
                    else -> DiagStageStatus.INFO
                },
                headline = obdbReadSummary,
                detailLines = pidLines,
                jumpTarget = Vehicle360ToolTarget.OBDB_BROWSER,
                jumpLabel = "OBDb",
            )
        }

        // ---- Stage 6: opendbc Passive Zero-TX CAN Decode ----
        runStage(DiagStageId.OPENDBC_CAN) {
            val matchedDbcs = bridge.dbcMatches
            val coverageEntry = OpendbcPlatformGuide.COVERAGE.firstOrNull { c ->
                c.platform.lowercase(Locale.US).split("/").any { tok ->
                    val t = tok.trim()
                    t.isNotEmpty() && vehicleLabel.contains(t, ignoreCase = true)
                }
            }
            val topDbcEntry = matchedDbcs.firstOrNull()
            val dbcFile = if (topDbcEntry != null && opendbcRepository != null) {
                safeCall { opendbcRepository.loadDbc(topDbcEntry.name) }
            } else null
            val lines = mutableListOf<String>()
            var decodedFramesCount = 0
            val domainCounts = linkedMapOf<CanSignalDomain, Int>()
            if (dbcFile != null && topDbcEntry != null) {
                lines.add("Matched DBC: ${topDbcEntry.name} (${topDbcEntry.msgCount} msgs / ${topDbcEntry.sigCount} signals)")
                if (input.capturedCanFrames.isNotEmpty()) {
                    canIsPreview = false
                    for (frame in input.capturedCanFrames.take(200)) {
                        val dec = OpendbcParser.decodeFrame(dbcFile, frame.arbId, frame.dataHex)
                        if (dec != null) {
                            decodedFramesCount++
                            val dom = CanSignalDomainClassifier.classifyMessage(dec.messageName, dec.signals.map { it.name })
                            domainCounts[dom] = (domainCounts[dom] ?: 0) + 1
                        }
                    }
                    lines.add("Decoded $decodedFramesCount/${input.capturedCanFrames.size} live/imported passive CAN frame(s)")
                } else if (input.isObdConnected && !input.isSimulator) {
                    canIsPreview = false
                    decodedFramesCount = 0
                    lines.add("Real vehicle connected — synthetic DBC preview disabled to prevent fake CAN data.")
                    lines.add("Capture passive frames with Listen-Only CAN Sniffer or import a real candump/SLCAN .log file.")
                } else {
                    canIsPreview = true
                    val sample = SlcanAndCandumpParser.buildSampleCandumpForDbc(dbcFile, maxMessages = 6)
                    val summary = SlcanAndCandumpParser.importLogText(sample, dbcFile)
                    decodedFramesCount = summary.decodedCount
                    domainCounts.putAll(summary.domainCounts)
                    lines.add("Offline/Sim preview (no live CAN capture): decoded ${summary.decodedCount}/${summary.frames.size} synthetic frames using real DBC IDs")
                }
                if (domainCounts.isNotEmpty()) {
                    lines.add("Domains: ${domainCounts.entries.joinToString(" · ") { "${it.key.label}:${it.value}" }}")
                }
                lines.add("TKD01/CANable zero-TX mode: SLCAN S6 (500k) -> L (Listen-Only)")
            } else {
                val honestNote = coverageEntry?.note
                    ?: "No bundled upstream opendbc DBC for '$vehicleLabel' — import a custom .dbc in opendbc Browser."
                lines.add(honestNote)
                if (input.capturedCanFrames.isNotEmpty()) {
                    lines.add("${input.capturedCanFrames.size} raw CAN frame(s) buffered awaiting custom .dbc.")
                }
            }
            canDecodedCount = decodedFramesCount
            OneClickStageResult(
                id = DiagStageId.OPENDBC_CAN,
                status = when {
                    dbcFile != null && !canIsPreview && decodedFramesCount > 0 -> DiagStageStatus.PASS
                    dbcFile != null -> DiagStageStatus.INFO
                    opendbcRepository == null -> DiagStageStatus.SKIPPED
                    else -> DiagStageStatus.INFO
                },
                headline = when {
                    topDbcEntry != null && !canIsPreview && decodedFramesCount > 0 -> "${topDbcEntry.name} · $decodedFramesCount live decoded"
                    topDbcEntry != null && input.isObdConnected && !input.isSimulator -> "${topDbcEntry.name} · awaiting live CAN capture"
                    topDbcEntry != null -> "${topDbcEntry.name} · $decodedFramesCount preview frames"
                    else -> "No upstream DBC · Custom import ready"
                },
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.OPENDBC,
                jumpArg = topDbcEntry?.name.orEmpty(),
                jumpLabel = "opendbc",
            )
        }

        // ---- Stage 7: Caruspex Recalls, Triage, Specs & Service Guides ----
        runStage(DiagStageId.CARUSPEX_INTEL) {
            val triage = safeCall {
                caruspexRepository?.buildTriage(
                    activeDtcs = dtcs,
                    makeHint = makeHint,
                    isMilFlashing = input.isMilFlashing,
                    hasRedWarningLight = input.hasRedWarningLight,
                ).orEmpty()
            }.orEmpty()
            val recalls = safeCall {
                if (makeHint.length >= 2) {
                    caruspexRepository?.loadRecallsForBrand(
                        brand = makeHint,
                        modelFilter = modelHint.substringBefore(' ').trim(),
                        yearFilter = vinDecode?.modelYear ?: 0,
                        limit = 10,
                    ).orEmpty()
                } else emptyList()
            }.orEmpty()
            val serviceGuides = safeCall {
                val hits = caruspexRepository?.searchServiceGuides(modelHint.ifBlank { makeHint }, brandFilter = makeHint).orEmpty()
                if (hits.isNotEmpty()) hits else caruspexRepository?.searchServiceGuides("", brandFilter = makeHint).orEmpty()
            }.orEmpty().take(4)
            val pidPacks = safeCall {
                caruspexRepository?.searchPidPacks(vehicleLabel).orEmpty().ifEmpty {
                    if (makeHint.length >= 2) caruspexRepository?.searchPidPacks(makeHint).orEmpty() else emptyList()
                }
            }.orEmpty().take(4)

            recallCount = recalls.size
            dndRecallCount = recalls.count { it.second.doNotDrive }
            val stopTriage = triage.count { it.bucket == TriageBucket.STOP_NOW }
            if (dndRecallCount > 0) {
                hasCriticalStop = true
                penaltyPoints += 18
                actions.add(OneClickActionItem("URGENT", "$dndRecallCount DO NOT DRIVE Recall(s) for $makeHint", recalls.firstOrNull { it.second.doNotDrive }?.second?.text?.take(80) ?: "Inspect recalls immediately", DiagStageId.CARUSPEX_INTEL, Vehicle360ToolTarget.CARUSPEX_RECALLS, makeHint))
            } else if (recalls.isNotEmpty()) {
                actions.add(OneClickActionItem("RECOMMENDED", "Review ${recalls.size} Official Recall(s)", recalls.first().second.text.take(72), DiagStageId.CARUSPEX_INTEL, Vehicle360ToolTarget.CARUSPEX_RECALLS, makeHint))
            }
            if (stopTriage > 0) {
                hasCriticalStop = true
                penaltyPoints += 14
            }
            val topGen = cpxGens.firstOrNull()
            val socket = cpxGens.firstOrNull { it.socketSpot != null }?.socketSpot?.label.orEmpty()
            val lines = buildList {
                topGen?.let { add("Generation: ${it.displayTitle} (${it.yearSpan}) · Bus: ${it.busLabel}") }
                if (socket.isNotBlank()) add("OBD DLC Socket: $socket")
                add("Recalls: ${recalls.size} matched" + if (dndRecallCount > 0) " ($dndRecallCount DO NOT DRIVE!)" else "")
                if (triage.isNotEmpty()) add("DTC Triage: $stopTriage STOP NOW · ${triage.count { it.bucket == TriageBucket.WORKSHOP_SOON }} SOON")
                add("Service guides: ${serviceGuides.size} · Torque PID packs: ${pidPacks.size}")
            }
            val status = when {
                caruspexRepository == null -> DiagStageStatus.SKIPPED
                dndRecallCount > 0 || stopTriage > 0 -> DiagStageStatus.FAIL
                triage.isNotEmpty() || recalls.isNotEmpty() -> DiagStageStatus.WARN
                topGen != null -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.CARUSPEX_INTEL,
                status = status,
                headline = "${cpxGens.size} gen · ${recalls.size} recall · ${serviceGuides.size} service guide(s)",
                detailLines = lines,
                jumpTarget = if (recalls.isNotEmpty()) Vehicle360ToolTarget.CARUSPEX_RECALLS else Vehicle360ToolTarget.CARUSPEX_VEHICLES,
                jumpArg = makeHint,
                jumpLabel = if (recalls.isNotEmpty()) "Recalls" else "Caruspex",
            )
        }

        // ---- Stage 8: DPF & Emissions Aftertreatment ----
        runStage(DiagStageId.DPF_EMISSIONS) {
            if (liveEngine != null) {
                safeCall {
                    liveEngine.readDpfSnapshot(
                        knownFuelTypeLabel = ecuInfo?.fuelTypeLabel,
                        knownCompressionIgnition = ecuInfo?.milReadiness?.compressionIgnition == true,
                    )
                }?.let { dpfSnap = it }
            }
            val d = dpfSnap
            if (d == null) {
                val fuelKnown = ecuInfo?.fuelTypeLabel?.takeIf { it.isNotBlank() }
                dpfSummary = if (fuelKnown != null && !fuelKnown.contains("diesel", ignoreCase = true)) {
                    "Not applicable ($fuelKnown)"
                } else {
                    "Not scanned yet"
                }
                OneClickStageResult(
                    id = DiagStageId.DPF_EMISSIONS,
                    status = DiagStageStatus.INFO,
                    headline = if (fuelKnown != null && !fuelKnown.contains("diesel", ignoreCase = true)) {
                        "DPF not applicable ($fuelKnown)"
                    } else {
                        "No DPF snapshot available (offline / fuel pending)"
                    },
                    detailLines = listOf("Connect a diesel vehicle or run DPF screen scan to read soot, ash, ΔP & regen temps."),
                    jumpTarget = Vehicle360ToolTarget.DPF,
                    jumpLabel = "DPF",
                )
            } else if (!d.supported && !d.isDieselEngine) {
                dpfSummary = "Not fitted (${ecuInfo?.fuelTypeLabel ?: "non-DPF"})"
                OneClickStageResult(
                    id = DiagStageId.DPF_EMISSIONS,
                    status = DiagStageStatus.INFO,
                    headline = "DPF not fitted / not applicable",
                    detailLines = listOf(d.dataSourceNote),
                    jumpTarget = Vehicle360ToolTarget.DPF,
                    jumpLabel = "DPF",
                )
            } else {
                val preconds = DpfDecoder.evaluatePreconditions(
                    coolantTempC = liveSnap?.coolantTempC,
                    speedKmh = liveSnap?.speedKmh,
                    batteryVoltageV = liveSnap?.voltageV,
                    activeDtcs = dtcs,
                    sootLoadPct = d.sootLoadPct,
                )
                val blockersFailed = preconds.count { it.isBlocker && !it.passed }
                dpfSummary = buildString {
                    append(d.healthLevel.label)
                    d.sootLoadPct?.let { append(" · Soot ${it.toInt()}%") }
                    d.ashMassGrams?.let { append(String.format(Locale.US, " · Ash %.1fg", it)) }
                    d.diffPressureKpa?.let { append(String.format(Locale.US, " · ΔP %.1fkPa", it)) }
                }
                val status = when (d.healthLevel) {
                    DpfHealthLevel.CRITICAL_BLOCKED -> {
                        penaltyPoints += 14
                        actions.add(OneClickActionItem("URGENT", "DPF Critical Soot / Blockage", d.healthLevel.guidance, DiagStageId.DPF_EMISSIONS, Vehicle360ToolTarget.DPF))
                        DiagStageStatus.FAIL
                    }
                    DpfHealthLevel.HIGH_SOOT -> {
                        penaltyPoints += 7
                        actions.add(OneClickActionItem("WARN", "DPF High Soot Load", d.healthLevel.guidance, DiagStageId.DPF_EMISSIONS, Vehicle360ToolTarget.DPF))
                        DiagStageStatus.WARN
                    }
                    else -> DiagStageStatus.PASS
                }
                OneClickStageResult(
                    id = DiagStageId.DPF_EMISSIONS,
                    status = status,
                    headline = dpfSummary,
                    detailLines = buildList {
                        add(d.healthLevel.guidance)
                        add("Ash status: ${d.ashStatus.label}" + (d.distanceSinceRegenKm?.let { " · ${it.toInt()} km since regen" } ?: ""))
                        add("Regen preconditions: ${preconds.size - blockersFailed}/${preconds.size} blockers OK")
                        d.inletTempC?.let { add(String.format(Locale.US, "Temps: inlet %.0f°C / outlet %.0f°C", it, d.outletTempC ?: 0.0)) }
                    },
                    jumpTarget = Vehicle360ToolTarget.DPF,
                    jumpLabel = "DPF",
                )
            }
        }

        // ---- Stage 9: Battery, Starter & Alternator ----
        runStage(DiagStageId.BATTERY_ELECTRICAL) {
            val saved = input.latestBatteryTest
            val obdBatt = input.obdBatterySnapshot
            val volt = obdBatt?.adapterPin16VoltageV ?: liveSnap?.voltageV
            val rpmInt = obdBatt?.engineRpm ?: liveSnap?.rpm?.toInt()
            val phase = ObdBatteryParser.classifyEnginePhase(rpmInt, volt)
            val dropV = obdBatt?.harnessDropV ?: ObdBatteryParser.computeHarnessDropV(obdBatt?.adapterPin16VoltageV, obdBatt?.ecuModuleVoltageV)
            val lowRunning = volt != null && (rpmInt ?: 0) > 650 && (volt < 13.1 || volt > 15.0)
            val lowRest = volt != null && (rpmInt ?: 0) <= 650 && volt < 11.9
            val badSoh = saved != null && saved.sohPct > 0 && saved.sohPct < 60.0
            val warnSoh = saved != null && saved.sohPct in 60.0..79.9
            val highDrop = dropV != null && dropV > 0.35
            val lines = buildList {
                if (volt != null) add(String.format(Locale.US, "Voltage: %.2f V · Phase: %s", volt, phase))
                if (dropV != null) add(String.format(Locale.US, "Pin-16 → ECU harness drop: %.2f V%s", dropV, if (highDrop) " (HIGH DROP)" else " (OK)"))
                if (saved != null) {
                    add(String.format(Locale.US, "Last clamp test: SOH %.0f%% · SOC %.0f%% · %d CCA · %.1f mΩ (%s)", saved.sohPct, saved.socPct, saved.measuredCca, saved.internalResistanceMohm, saved.overallVerdict.label))
                    saved.crankingMinV?.let { add(String.format(Locale.US, "Cranking dip: %.2f V (%s)", it, saved.crankingVerdict)) }
                    saved.rippleMv?.let { add(String.format(Locale.US, "Alternator ripple: %.0f mV (%s)", it, saved.chargingVerdict)) }
                } else {
                    add("No saved BLE battery clamp test yet — using live OBD voltage & phase check.")
                }
            }
            batterySummary = when {
                saved != null -> String.format(Locale.US, "SOH %.0f%% · %s", saved.sohPct, saved.overallVerdict.label)
                volt != null -> String.format(Locale.US, "%.2f V · %s", volt, phase)
                else -> "No voltage data"
            }
            val status = when {
                badSoh || saved?.overallVerdict == BatteryOverallVerdict.REPLACE || saved?.overallVerdict == BatteryOverallVerdict.BAD_CELL || (volt != null && volt < 11.5) -> {
                    penaltyPoints += 12
                    actions.add(OneClickActionItem("URGENT", "Battery / Charging Fault", batterySummary, DiagStageId.BATTERY_ELECTRICAL, Vehicle360ToolTarget.BATTERY))
                    DiagStageStatus.FAIL
                }
                lowRunning || lowRest || warnSoh || highDrop -> {
                    penaltyPoints += 6
                    actions.add(OneClickActionItem("WARN", "Inspect Battery / Alternator ($batterySummary)", "Run full cranking + loaded charging test", DiagStageId.BATTERY_ELECTRICAL, Vehicle360ToolTarget.BATTERY))
                    DiagStageStatus.WARN
                }
                volt != null || saved != null -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.BATTERY_ELECTRICAL,
                status = status,
                headline = batterySummary,
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.BATTERY,
                jumpLabel = "Battery",
            )
        }

        // ---- Stage 10: TPMS & TRA/ETRTO Tire Load Physics ----
        runStage(DiagStageId.TPMS_PRESSURE) {
            val tpms = input.tpmsUiState
            val breakdown = TirePressureCalculator.calculate(tpms.loadConfig)
            val wheelEvals = TirePressureCalculator.evaluateWheels(tpms.readings, breakdown)
            val hasAnySensor = tpms.readings.isNotEmpty()
            val hasVehicleWeight = input.vehicleProfile.isConfigured || hasAnySensor
            val critWheels = wheelEvals.filter { it.severity == WheelActionSeverity.CRITICAL }
            val warnWheels = wheelEvals.filter { it.severity == WheelActionSeverity.WARNING || it.severity == WheelActionSeverity.ADJUST }
            val tempWarns = wheelEvals.filter { it.tempWarning }
            val battWarns = wheelEvals.filter { it.lowBatteryWarning }

            val lines = buildList {
                if (hasVehicleWeight) {
                    add(String.format(Locale.US, "Load-adjusted target: Front %.1f PSI / Rear %.1f PSI (total %.0f kg)", breakdown.recommendedFrontPsi, breakdown.recommendedRearPsi, breakdown.totalVehicleMassKg))
                } else {
                    add("Vehicle curb weight & placard PSI not set — configure your vehicle in TPMS before using load targets.")
                }
                if (hasAnySensor) {
                    val readingStr = TirePosition.entries.joinToString(" · ") { pos ->
                        val r = tpms.readings[pos]
                        val ev = wheelEvals.firstOrNull { it.position == pos }
                        if (r != null) String.format(Locale.US, "%s %.1fpsi[%s]", pos.shortLabel, r.pressurePsi, ev?.actionLabel ?: "OK")
                        else "${pos.shortLabel} --"
                    }
                    add(readingStr)
                } else {
                    add("No live BLE TPMS sensors paired — computed TRA/ETRTO load target ready.")
                }
                if (breakdown.isFrontOverloaded || breakdown.isRearOverloaded) {
                    add("⚠ Tire load index ${tpms.loadConfig.tireLoadIndex} exceeded! Reduce cargo or check tire rating.")
                }
                if (tempWarns.isNotEmpty()) add("Hot tire warning: ${tempWarns.joinToString(", ") { it.position.shortLabel }}")
                if (battWarns.isNotEmpty()) add("Low TPMS sensor battery: ${battWarns.joinToString(", ") { it.position.shortLabel }}")
                tpms.obdProbeResult?.let { add("OBD TPMS probe: ${it.summary}") }
            }
            tpmsSummary = if (hasAnySensor) {
                val avg = tpms.readings.values.map { it.pressurePsi }.average()
                String.format(Locale.US, "Avg %.1f PSI · %d crit / %d adj · Target F%.1f/R%.1f", avg, critWheels.size, warnWheels.size, breakdown.recommendedFrontPsi, breakdown.recommendedRearPsi)
            } else {
                String.format(Locale.US, "Target F %.1f / R %.1f PSI (no BLE sensors)", breakdown.recommendedFrontPsi, breakdown.recommendedRearPsi)
            }
            val status = when {
                hasAnySensor && critWheels.isNotEmpty() || breakdown.isFrontOverloaded || breakdown.isRearOverloaded -> {
                    penaltyPoints += (critWheels.size * 8).coerceAtLeast(8).coerceAtMost(18)
                    actions.add(OneClickActionItem("URGENT", "TPMS Tire Alert: ${critWheels.joinToString { "${it.position.shortLabel} ${it.actionLabel}" }}", "Adjust/inspect tire pressure before driving at speed", DiagStageId.TPMS_PRESSURE, Vehicle360ToolTarget.TPMS))
                    DiagStageStatus.FAIL
                }
                hasAnySensor && (warnWheels.isNotEmpty() || tempWarns.isNotEmpty() || battWarns.isNotEmpty()) -> {
                    penaltyPoints += 4
                    actions.add(OneClickActionItem("WARN", "TPMS Pressure Adjustment Needed", warnWheels.take(4).joinToString(", ") { "${it.position.shortLabel} ${it.actionLabel}" }, DiagStageId.TPMS_PRESSURE, Vehicle360ToolTarget.TPMS))
                    DiagStageStatus.WARN
                }
                hasAnySensor -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.TPMS_PRESSURE,
                status = status,
                headline = tpmsSummary,
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.TPMS,
                jumpLabel = "TPMS",
            )
        }

        // ---- Stage 11: Performance (Dyno / Drag / G-G) & EGT / Turbine ----
        runStage(DiagStageId.PERF_EGT_THERMAL) {
            var egtSample = input.egtUiState.latest
            if (liveEngine != null && liveSnap != null) {
                val bundle = safeCall { liveEngine.readEgtSensorBundle(input.supportedPids) } ?: EgtObdSensorBundle()
                val snapNonNull = liveSnap
                val hasCoreInputs = snapNonNull != null && snapNonNull.rpm != null &&
                    (snapNonNull.mafGramsPerSec != null || snapNonNull.mapKpa != null || bundle.egtBank1C != null)
                if (snapNonNull != null && hasCoreInputs) {
                    val calc = EgtAndTurbineCalculator()
                    egtSample = calc.calculate(snapNonNull, bundle, input.egtFuelType, input.egtUiState.turbineConfig, isSimulation = input.isSimulator)
                }
            }
            val lines = buildList {
                if (egtSample != null) {
                    add(String.format(Locale.US, "EGT: %.0f °C [%s · %s] · λ %.2f (AFR %.1f)", egtSample.egtC, egtSample.alertZone.label, egtSample.source.badge, egtSample.lambda, egtSample.afr))
                    add(String.format(Locale.US, "Boost: %+.1f psi (PR %.2f) · Exhaust flow: %.1f g/s · Comp work: %.1f kW", egtSample.boostPsi, egtSample.pressureRatio, egtSample.exhaustMassFlowGps, egtSample.compressorWorkKw))
                } else {
                    add("No EGT sample yet — open Perf Wall or EGT Monitor with live OBD/Sim.")
                }
                val perfLine = buildList {
                    input.dynoPeakWhp?.let { add("Dyno ${it.toInt()} WHP" + (input.dynoPeakTqNm?.let { t -> " / ${t.toInt()} Nm" } ?: "")) }
                    input.dragBestZeroTo100Sec?.let { add(String.format(Locale.US, "0–100 %.2fs", it)) }
                    input.dragBestQuarterSec?.let { add(String.format(Locale.US, "¼mi %.2fs", it)) }
                    input.gForcePeakG?.let { add(String.format(Locale.US, "Peak %.2f G", it)) }
                }.joinToString(" · ")
                if (perfLine.isNotBlank()) add(perfLine)
            }
            val status = when {
                egtSample?.alertZone == EgtAlertZone.CRITICAL -> {
                    hasCriticalStop = true
                    penaltyPoints += 16
                    actions.add(OneClickActionItem("URGENT", "EGT Over-Temp (${egtSample.egtC.toInt()} °C)", "Lift off throttle & check lean AFR / boost / timing", DiagStageId.PERF_EGT_THERMAL, Vehicle360ToolTarget.EGT))
                    DiagStageStatus.FAIL
                }
                egtSample?.alertZone == EgtAlertZone.WARM -> {
                    penaltyPoints += 6
                    DiagStageStatus.WARN
                }
                egtSample != null || input.dynoPeakWhp != null || input.gForcePeakG != null -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.PERF_EGT_THERMAL,
                status = status,
                headline = egtSample?.let { String.format(Locale.US, "EGT %.0f °C (%s) · %+.1f psi", it.egtC, it.alertZone.label, it.boostPsi) }
                    ?: "Performance suites ready (open One-Screen Wall)",
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.PERF_WALL,
                jumpLabel = "Perf Wall",
            )
        }

        // ---- Stage 12: Acoustics & NVH Faults ----
        runStage(DiagStageId.ACOUSTICS_NVH) {
            val critFindings = input.acousticFindings.filter { it.severity == FindingSeverity.CRITICAL }
            val lines = buildList {
                input.acousticSplDb?.let { spl ->
                    add(String.format(Locale.US, "Latest mic SPL: %.1f dB · Dom freq: %.0f Hz · Zones logged: %d", spl, input.acousticDomFreqHz ?: 0.0, input.acousticZoneCount))
                } ?: add("No live mic capture yet — tap Acoustics to capture engine bay/chassis NVH.")
                input.acousticFindings.take(3).forEach { f ->
                    add("[${f.severity.name}] ${f.title} (${f.zone.displayName}) — ${f.likelyCause}")
                }
            }
            val status = when {
                critFindings.isNotEmpty() -> {
                    penaltyPoints += 10
                    actions.add(OneClickActionItem("URGENT", "Acoustic Fault: ${critFindings.first().title}", critFindings.first().likelyCause, DiagStageId.ACOUSTICS_NVH, Vehicle360ToolTarget.ACOUSTICS))
                    DiagStageStatus.FAIL
                }
                input.acousticFindings.isNotEmpty() -> {
                    penaltyPoints += 4
                    DiagStageStatus.WARN
                }
                input.acousticSplDb != null -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.ACOUSTICS_NVH,
                status = status,
                headline = when {
                    input.acousticFindings.isNotEmpty() -> "${input.acousticFindings.size} NVH finding(s) detected"
                    input.acousticSplDb != null -> String.format(Locale.US, "%.1f dB clean (%d zones)", input.acousticSplDb, input.acousticZoneCount)
                    else -> "Standby · tap to capture mic"
                },
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.ACOUSTICS,
                jumpLabel = "Acoustics",
            )
        }

        // ---- Stage 13: Wiring, J1962 Pinout & 5V Continuity ----
        runStage(DiagStageId.WIRING_CONTINUITY) {
            val wRep = WiringDiagnosticsEngine.analyze(
                snapshot = liveSnap,
                isConnected = input.isObdConnected,
                protocolName = input.protocolName.ifBlank { ecuInfo?.protocolName },
                dtcs = dtcs,
                vehicleProfile = input.vehicleProfile,
                savedDmmValues = input.savedDmmValues,
            )
            wiringReport = wRep
            val cues = ContinuityTestEngine.extractObdSensorCues(liveSnap, input.isObdConnected, dtcs)
            val refVerdict = ContinuityTestEngine.diagnose(
                scenario = ContinuityTestScenario.SENSOR_REF_5V,
                stepReadings = input.continuityStepReadings,
                branchReadings = input.continuityBranchReadings,
                snapshot = liveSnap,
                isConnected = input.isObdConnected,
                dtcs = dtcs,
            )
            val faultCircuits = wRep.circuitChecks.filter { it.status == WireCheckStatus.FAULT }
            val warnCircuits = wRep.circuitChecks.filter { it.status == WireCheckStatus.WARN }
            val lines = buildList {
                add("Wiring Health: ${wRep.healthScore}/100 · ${wRep.overallStatus.name} — ${wRep.summaryHeadline}")
                wRep.circuitChecks.forEach { c ->
                    add("[${c.status.name}] ${c.title}: ${c.measuredText}" + (if (c.relatedDtcs.isNotEmpty()) " (${c.relatedDtcs.take(3).joinToString(",")})" else ""))
                }
                add("5V Ref Continuity: ${refVerdict.headline} (${refVerdict.completedCount}/${refVerdict.totalSteps} DMM steps logged)")
                if (cues.isNotEmpty()) {
                    add("Sensor cues: ${cues.take(4).joinToString(" · ") { "${it.label}=${it.valueText}" }}")
                }
            }
            wiringSummary = "Score ${wRep.healthScore}/100 · ${faultCircuits.size} fault / ${warnCircuits.size} warn circuit(s)"
            val status = when {
                wRep.overallStatus == WireCheckStatus.FAULT || refVerdict.severity == WireCheckStatus.FAULT -> {
                    penaltyPoints += 14
                    actions.add(OneClickActionItem("URGENT", "Wiring Fault: ${faultCircuits.firstOrNull()?.title ?: refVerdict.headline}", faultCircuits.firstOrNull()?.diagnosisHint ?: refVerdict.recommendedAction, DiagStageId.WIRING_CONTINUITY, Vehicle360ToolTarget.WIRING))
                    DiagStageStatus.FAIL
                }
                wRep.overallStatus == WireCheckStatus.WARN || refVerdict.severity == WireCheckStatus.WARN -> {
                    penaltyPoints += 6
                    actions.add(OneClickActionItem("WARN", "Wiring Check Warning: ${warnCircuits.firstOrNull()?.title ?: refVerdict.headline}", warnCircuits.firstOrNull()?.diagnosisHint ?: "Verify grounds, fuses & 5V continuity", DiagStageId.WIRING_CONTINUITY, Vehicle360ToolTarget.WIRING))
                    DiagStageStatus.WARN
                }
                wRep.overallStatus == WireCheckStatus.PASS -> DiagStageStatus.PASS
                else -> DiagStageStatus.INFO
            }
            OneClickStageResult(
                id = DiagStageId.WIRING_CONTINUITY,
                status = status,
                headline = wiringSummary,
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.WIRING,
                jumpLabel = "Wiring",
            )
        }

        // ---- Stage 14: Manuals RAG, Motorsport Race Engineer & External AI ----
        runStage(DiagStageId.SYNTHESIS_RAG_AI) {
            val topCode = dtcs.firstOrNull()?.code?.uppercase(Locale.US).orEmpty()
            val manualHits = ManualRetriever.retrieve(
                query = "$vehicleLabel $topCode ${input.anomalyTitles.joinToString(" ")}",
                dtcCodes = dtcs.map { it.code },
                anomalyTitles = input.anomalyTitles,
                chunks = input.manualChunks,
                maxResults = 3,
            )
            manualQuotes = manualHits.map { "[${it.documentTitle} p.${it.pageNumber}] ${it.excerpt.take(180).replace(Regex("\\s+"), " ")}" }

            val raceReport = if (topCode.isNotBlank()) {
                safeCall {
                    MotorsportDtcAnalyst.analyzeOffline(
                        rawCode = topCode,
                        vehicleLabel = vehicleLabel,
                        activeDtcs = dtcs,
                        snapshot = liveSnap,
                        manualChunks = input.manualChunks,
                        isMilFlashing = input.isMilFlashing,
                        hasRedWarningLight = input.hasRedWarningLight,
                        caruspexRepository = caruspexRepository,
                        hondaDatabaseStore = hondaDatabaseStore,
                        obdbRepository = obdbRepository,
                        opendbcRepository = opendbcRepository,
                        mechObdiumRepository = mechObdiumRepository,
                        connectorLibsRepository = connectorLibsRepository,
                        obdexRepository = obdexRepository,
                    )
                }
            } else null
            raceEngineerVerdict = raceReport?.let { "${it.flag.label} · ${it.code}: ${it.plainMotorsportSummary.take(140)}" }
                ?: "No active DTC — full 14-stage context ready for External AI (no API key needed)."

            val matchingSavedAi = input.savedExternalAiResults.filter { res ->
                res.vehicleLabel.isBlank() ||
                    (makeHint.isNotBlank() && res.vehicleLabel.contains(makeHint, ignoreCase = true)) ||
                    vehicleLabel.contains(res.vehicleLabel, ignoreCase = true)
            }
            val lines = buildList {
                if (raceReport != null) {
                    add("Race Engineer (${raceReport.code}): ${raceReport.flag.label} — ${raceReport.officialTitle}")
                    add("Top fix: ${raceReport.preciseFixes.firstOrNull()?.title ?: "Inspect live data"}")
                } else {
                    add("Race Engineer: 0 active DTCs to triage.")
                }
                add("Manuals RAG: ${manualQuotes.size} excerpt(s) from ${input.manualChunks.size} indexed chunk(s)")
                manualQuotes.take(2).forEach { add("Manual: $it") }
                mechObdiumRepository?.let { repo ->
                    val st = repo.stats()
                    add("Open-Mechanic + OBDium: ${st.openMechanicDtcCount} severity/category DTCs + ${st.obdiumDtcCount} OBDium DTCs (${st.unionUniqueDtcCount} unique), ${st.obdiumModelPidCount} GME Mode-22 PIDs, ${st.obdiumReplayFrameCount} replay frames.")
                }
                connectorLibsRepository?.let { repo ->
                    val cst = repo.stats()
                    val gHit = repo.findGor3aEngines(makeHint, modelHint, modelYear, limit = 1).firstOrNull()
                    val mHit = repo.matchMeterApp(makeHint, modelHint, modelYear, limit = 1).firstOrNull()
                    add("Collated 3-Lib (Wal33D/gor3a/MeterApp): ${cst.wal33dRowCount} OEM DTC rows · ${cst.gor3aEngineCount} engine specs · ${cst.meterAppExpandedRowCount} global model-years" +
                        (gHit?.let { " · Matched ${it.powerHp ?: "?"}HP/${it.curbWeightKg ?: "?"}kg" } ?: "") +
                        (mHit?.let { " · Class: ${it.vehicleTypeName}" } ?: ""))
                }
                obdexRepository?.let { repo ->
                    val ox = repo.stats()
                    add("OBDex CC0: ${ox.totalCodes} reviewed DTCs (${ox.diyCodes} DIY OK, ${ox.limpCodes} limp-mode) & ${ox.pidCount} Mode-01/09 PID range specs.")
                }
                add("Saved External AI results: ${matchingSavedAi.size}" + (matchingSavedAi.firstOrNull()?.let { " (latest: ${it.parsed.headline.take(60)})" } ?: ""))
            }
            actions.add(
                OneClickActionItem(
                    priority = "RECOMMENDED",
                    title = "Send 14-Stage Report to External AI",
                    detail = "Zero API key needed — shares VIN, UDS, HDS, OBDb, DBC, Wiring, TPMS & Manuals with ChatGPT/Claude/Perplexity/Gemini",
                    stageId = DiagStageId.SYNTHESIS_RAG_AI,
                    jumpTarget = Vehicle360ToolTarget.EXTERNAL_AI,
                    jumpArg = topCode,
                )
            )
            OneClickStageResult(
                id = DiagStageId.SYNTHESIS_RAG_AI,
                status = if (raceReport?.flag == PitWallFlag.BOX_NOW) DiagStageStatus.FAIL else DiagStageStatus.PASS,
                headline = raceReport?.let { "${it.flag.label} · ${manualQuotes.size} manual · ${matchingSavedAi.size} AI" }
                    ?: "${manualQuotes.size} manual · ${matchingSavedAi.size} saved AI · External AI ready",
                detailLines = lines,
                jumpTarget = Vehicle360ToolTarget.EXTERNAL_AI,
                jumpArg = topCode,
                jumpLabel = "External AI",
            )
        }

        val finalReport = snapshotReport(
            isRunning = false,
            activeTitle = "All 14 stages complete",
            finishedMs = System.currentTimeMillis(),
        )
        onProgress(finalReport)
        return finalReport
    }

    private suspend inline fun <T> safeCall(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
