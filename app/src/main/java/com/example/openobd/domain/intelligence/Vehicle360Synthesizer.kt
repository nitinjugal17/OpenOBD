package com.example.openobd.domain.intelligence

import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.honda.HondaDatabaseStore
import com.example.openobd.data.mechobdium.OpenMechanicObdiumRepository
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge
import com.example.openobd.domain.caruspex.TriageBucket
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.manual.ManualRetriever
import com.example.openobd.domain.obd.DtcDatabase
import java.util.Locale
import kotlin.math.abs

/**
 * Orchestrates ALL OpenOBD AI tools & offline libraries in tandem into one unified,
 * deterministic [Vehicle360Dossier] — zero API key or network required.
 *
 * Libraries & tools united:
 * 1. Vehicle Profile / ISO 3779 VIN & JDM Frame Decode
 * 2. Live OBD-II Telemetry, Anomalies & Fuel Economy
 * 3. Core SAE/OEM DtcDatabase
 * 4. SenseiIssei/Caruspex (8,751 gens, dims, DLC socket, 16,121 DTCs, 12,949 recalls, 625 UDS ECUs, 35 PID packs, 198 service guides, 86 OBDb aliases)
 * 5. HondaDiagnosticSuite (36,000 DTCs + repair help, 182 systems, 118 CAN rules)
 * 6. OBDb (940-repo catalog + v3 signalsets + recommended live PIDs)
 * 7. commaai/opendbc (92 CAN DBCs + live sniffer message preview)
 * 8. User-Imported PDF/TXT Technical Manuals RAG
 * 9. Workshop & Motorsport Suites (Dyno, Drag, G-G, EGT, Acoustics, Battery, TPMS, DPF, Multi-ECU Scan)
 * 10. Saved External AI Results (imported from ChatGPT/Claude/Perplexity/Gemini/etc.)
 */
object Vehicle360Synthesizer {

    suspend fun buildDossier(
        input: Vehicle360BundleInput,
        caruspexRepository: CaruspexRepository? = null,
        hondaDatabaseStore: HondaDatabaseStore? = null,
        obdbRepository: ObdbRepository? = null,
        opendbcRepository: OpendbcRepository? = null,
        mechObdiumRepository: OpenMechanicObdiumRepository? = null,
        cachedVpicResult: com.example.openobd.domain.vpic.NhtsaVpicVinResult? = null,
        connectorLibsRepository: com.example.openobd.data.connectors.ConnectorLibsRepository? = null,
        obdexRepository: com.example.openobd.data.obdex.ObdexRepository? = null,
    ): Vehicle360Dossier {
        val sources = mutableListOf<SourceCoverageItem>()
        val cleanVin = input.vin.trim().uppercase(Locale.US)

        // 1. VIN & JDM Frame Decode (Caruspex)
        val vinDecode = if (cleanVin.isNotEmpty()) {
            runCatching { caruspexRepository?.decodeVin(cleanVin) }.getOrNull()
        } else null
        val vinGen = vinDecode?.matchedGeneration
        val rawLabel = input.vehicleLabel.trim()
        val effectiveLabel = when {
            vinGen != null && rawLabel.isNotBlank() && !rawLabel.contains(vinGen.model, ignoreCase = true) -> {
                val yr = vinDecode.modelYear?.toString().orEmpty()
                val base = if (yr.isNotEmpty() && !rawLabel.contains(yr)) "$yr $rawLabel" else rawLabel
                if (base.contains(vinGen.brand, ignoreCase = true)) "$base ${vinGen.model}".trim()
                else "${if (yr.isNotEmpty()) "$yr " else ""}${vinGen.brand} ${vinGen.model}".trim()
            }
            rawLabel.isNotBlank() -> rawLabel
            vinGen != null -> listOfNotNull(vinDecode.modelYear?.toString(), vinGen.brand, vinGen.model).joinToString(" ").trim()
            else -> listOf(vinDecode?.manufacturer.orEmpty(), vinDecode?.modelCodeHint.orEmpty())
                .filter { it.isNotBlank() }.joinToString(" ")
        }
        val (normMake, normModel) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(effectiveLabel)
        val modelYear = vinDecode?.modelYear ?: com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(effectiveLabel)
        val makeHint = (vinGen?.brand
            ?: vinDecode?.brands?.substringBefore(',')?.trim()?.takeIf { it.isNotBlank() }
            ?: normMake).trim()
        val modelHint = (vinGen?.model ?: normModel).trim()
        val isHonda = makeHint.contains("honda", ignoreCase = true) ||
            makeHint.contains("acura", ignoreCase = true) ||
            effectiveLabel.contains("honda", ignoreCase = true) ||
            effectiveLabel.contains("acura", ignoreCase = true)

        sources.add(
            SourceCoverageItem(
                name = "VIN / ID",
                active = cleanVin.isNotEmpty() || input.vehicleLabel.isNotBlank(),
                hitCount = if (vinDecode?.matchedGeneration != null) 2 else if (cleanVin.isNotEmpty()) 1 else 0,
                detail = vinDecode?.matchedGeneration?.displayTitle
                    ?: vinDecode?.manufacturer?.ifBlank { effectiveLabel }
                    ?: effectiveLabel,
            )
        )

        // 2. Caruspex vehicle intelligence (generations, socket, dims, engines, triage, recalls, ECUs, service guides)
        val cpxGens = runCatching {
            val fromVin = vinDecode?.matchedGeneration?.let { listOf(it) }.orEmpty()
            val searched = caruspexRepository?.searchGenerations(effectiveLabel, limit = 5).orEmpty()
            (fromVin + searched).distinctBy { it.key }.take(5)
        }.getOrDefault(emptyList())
        val topGen = cpxGens.firstOrNull()
        val socketHint = cpxGens.firstOrNull { it.socketSpot != null }?.socketSpot?.label.orEmpty()
        val engineSummary = buildList {
            topGen?.powertrainSummary?.takeIf { it.isNotBlank() && it != "Unknown" }?.let { add("Powertrain: $it") }
            topGen?.engines?.let { e ->
                e.petrol.takeIf { it.isNotBlank() }?.let { add("Petrol: $it") }
                e.diesel.takeIf { it.isNotBlank() }?.let { add("Diesel: $it") }
            }
        }.joinToString(" · ")
        val dimensionsSummary = topGen?.dimensions?.let { d ->
            buildList {
                if (d.lengthMm > 0 && d.widthMm > 0) add("${d.lengthMm}×${d.widthMm}×${d.heightMm} mm")
                if (d.wheelbaseMm > 0) add("WB ${d.wheelbaseMm} mm")
                if (d.massKg > 0) add("${d.massKg} kg")
            }.joinToString(" · ")
        }.orEmpty()

        val triageItems = runCatching {
            caruspexRepository?.buildTriage(
                activeDtcs = input.activeDtcs,
                makeHint = makeHint,
                isMilFlashing = input.isMilFlashing,
                hasRedWarningLight = input.hasRedWarningLight,
            ).orEmpty()
        }.getOrDefault(emptyList())

        val recalls = runCatching {
            if (makeHint.length >= 2) {
                caruspexRepository?.loadRecallsForBrand(
                    brand = makeHint,
                    modelFilter = modelHint.substringBefore(' ').trim(),
                    yearFilter = modelYear ?: 0,
                    limit = 10,
                ).orEmpty()
            } else emptyList()
        }.getOrDefault(emptyList())
        val dndCount = recalls.count { it.second.doNotDrive }

        val ecuAddresses = runCatching {
            if (makeHint.length >= 2) caruspexRepository?.loadEcusForBrand(makeHint).orEmpty() else emptyList()
        }.getOrDefault(emptyList())

        val pidPacks = runCatching {
            caruspexRepository?.searchPidPacks(effectiveLabel).orEmpty().ifEmpty {
                if (makeHint.length >= 2) caruspexRepository?.searchPidPacks(makeHint).orEmpty() else emptyList()
            }
        }.getOrDefault(emptyList()).take(4)

        val serviceGuides = runCatching {
            val hits = caruspexRepository?.searchServiceGuides(modelHint.ifBlank { makeHint }, brandFilter = makeHint).orEmpty()
            if (hits.isNotEmpty()) hits else caruspexRepository?.searchServiceGuides("", brandFilter = makeHint).orEmpty()
        }.getOrDefault(emptyList()).take(4)

        val cpxTotalHits = cpxGens.size + triageItems.size + recalls.size + ecuAddresses.size + pidPacks.size + serviceGuides.size
        sources.add(
            SourceCoverageItem(
                name = "Caruspex",
                active = cpxTotalHits > 0,
                hitCount = cpxTotalHits,
                detail = "${cpxGens.size} gen · ${recalls.size} recall · ${ecuAddresses.size} ECU · ${serviceGuides.size} svc",
            )
        )

        // 3. Core DtcDatabase coverage
        val coreDtcHits = input.activeDtcs.map { it.code.uppercase(Locale.US) }.distinct()
            .count { DtcDatabase.lookupBest(it) != null }
        sources.add(
            SourceCoverageItem(
                name = "Core DB",
                active = coreDtcHits > 0 || input.activeDtcs.isNotEmpty(),
                hitCount = coreDtcHits,
                detail = if (input.activeDtcs.isEmpty()) "0 active DTCs" else "$coreDtcHits/${input.activeDtcs.distinctBy { it.code }.size} matched",
            )
        )

        // 4. HondaDiagnosticSuite (always checked for active DTCs; systems/CAN rules when Honda/Acura)
        val hondaDtcMatches = mutableListOf<String>()
        var hondaSystems = emptyList<com.example.openobd.domain.honda.HondaSystem>()
        var hondaCanRuleCount = 0
        if (hondaDatabaseStore != null) {
            if (isHonda) {
                hondaSystems = runCatching { hondaDatabaseStore.systems(query = "").take(6) }.getOrDefault(emptyList())
                hondaCanRuleCount = runCatching { hondaDatabaseStore.canRules().values.sumOf { it.size } }.getOrDefault(0)
            }
            for (dtc in input.activeDtcs.distinctBy { it.code.uppercase(Locale.US) }.take(4)) {
                val hits = runCatching {
                    hondaDatabaseStore.lookupDtc(dtc.code)
                        .ifEmpty {
                            hondaDatabaseStore.searchDtcs(query = dtc.code, onlyWithHelp = false, hideTemporary = false, limit = 3)
                                .filter { it.code.equals(dtc.code, ignoreCase = true) || it.hondaCode.equals(dtc.code, ignoreCase = true) }
                        }
                }.getOrDefault(emptyList())
                val best = hits.firstOrNull { it.helpKey.isNotBlank() || it.helpText.isNotBlank() } ?: hits.firstOrNull()
                if (best != null) {
                    hondaDtcMatches.add("${best.system} ${best.code.ifBlank { best.hondaCode }}: ${best.description.take(80)}")
                }
            }
        }
        sources.add(
            SourceCoverageItem(
                name = "Honda HDS",
                active = hondaDtcMatches.isNotEmpty() || hondaSystems.isNotEmpty(),
                hitCount = hondaDtcMatches.size + hondaSystems.size,
                detail = if (isHonda) "${hondaSystems.size}+ sys · $hondaCanRuleCount CAN rules" else "${hondaDtcMatches.size} DTC match(es)",
            )
        )

        // 5. Unified 4-Way Bridge -> OBDb + opendbc
        val obdbCatalog = runCatching { obdbRepository?.loadCatalog()?.vehicles.orEmpty() }.getOrDefault(emptyList())
        val dbcIndex = runCatching { opendbcRepository?.loadIndex()?.entries.orEmpty() }.getOrDefault(emptyList())
        val obdbAliases = runCatching { caruspexRepository?.loadObdbAliases().orEmpty() }.getOrDefault(emptyList())
        val bridge = UnifiedVehicleLibraryBridge.matchVehicle(
            vehicleLabel = effectiveLabel,
            obdbCatalog = obdbCatalog,
            dbcEntries = dbcIndex,
            caruspexGenerations = cpxGens,
            caruspexPidPacks = pidPacks,
            obdbAliases = obdbAliases,
            modelYear = modelYear,
            maxPerLibrary = 5,
        )

        val obdbPids = mutableListOf<Vehicle360ObdbPidSummary>()
        if (obdbRepository != null) {
            for (entry in bridge.obdbMatches.take(2)) {
                val ss = runCatching {
                    if (modelYear != null) obdbRepository.loadBestSignalSetForYear(entry.repo, modelYear)
                    else obdbRepository.loadSignalSet(entry.repo)
                }.getOrNull() ?: continue
                for (cmd in ss.commands.take(16)) {
                    val sig = cmd.signals.firstOrNull() ?: continue
                    obdbPids.add(
                        Vehicle360ObdbPidSummary(
                            repo = entry.repo,
                            signalName = sig.name.ifBlank { sig.id },
                            requestHex = cmd.requestHex,
                            unit = sig.fmt.unit.orEmpty(),
                        )
                    )
                    if (obdbPids.size >= 6) break
                }
                if (obdbPids.size >= 6) break
            }
        }
        sources.add(
            SourceCoverageItem(
                name = "OBDb",
                active = bridge.obdbMatches.isNotEmpty(),
                hitCount = bridge.obdbMatches.size + obdbPids.size,
                detail = if (bridge.obdbMatches.isNotEmpty()) "${bridge.obdbMatches.first().repo} (${obdbPids.size} PIDs)" else "No vehicle match",
            )
        )

        val dbcLinks = bridge.dbcMatches.take(4).map { entry ->
            val msgs = if (opendbcRepository != null) {
                runCatching {
                    opendbcRepository.loadDbc(entry.name)?.messagesByAddress?.values
                        ?.take(4)?.map { "${it.addressHex} ${it.name}" }.orEmpty()
                }.getOrDefault(emptyList())
            } else emptyList()
            Vehicle360DbcLinkSummary(entry = entry, sampleMessages = msgs)
        }
        sources.add(
            SourceCoverageItem(
                name = "opendbc",
                active = dbcLinks.isNotEmpty(),
                hitCount = dbcLinks.size,
                detail = if (dbcLinks.isNotEmpty()) "${dbcLinks.first().entry.name} (${dbcLinks.first().entry.msgCount} msgs)" else "No DBC match",
            )
        )

        // 6. User PDF / TXT Manuals RAG
        val manualQuery = buildString {
            append(effectiveLabel)
            input.activeDtcs.take(3).forEach { append(' ').append(it.code) }
        }
        val manualCitations = ManualRetriever.retrieve(
            query = manualQuery,
            dtcCodes = input.activeDtcs.map { it.code },
            anomalyTitles = if (input.liveToolSnapshot.anomalySummary.isNotBlank()) listOf(input.liveToolSnapshot.anomalySummary) else emptyList(),
            chunks = input.manualChunks,
            maxResults = 3,
        )
        val manualQuotes = manualCitations.map {
            "[${it.documentTitle} p.${it.pageNumber}] ${it.excerpt.take(200).replace(Regex("\\s+"), " ")}"
        }
        sources.add(
            SourceCoverageItem(
                name = "Manual PDF",
                active = manualQuotes.isNotEmpty(),
                hitCount = manualQuotes.size,
                detail = if (manualQuotes.isNotEmpty()) "${manualQuotes.size} excerpt(s)" else "${input.manualChunks.size} chunks indexed",
            )
        )

        // 7. Live OBD & Workshop Tools coverage
        val snap = input.liveToolSnapshot
        val liveSignals = listOfNotNull(snap.rpm, snap.speedKmh, snap.coolantTempC, snap.voltageV, snap.ltftPercent, snap.mafGramsPerSec).size
        sources.add(
            SourceCoverageItem(
                name = "Live OBD",
                active = snap.isObdConnected || liveSignals > 0,
                hitCount = liveSignals,
                detail = if (snap.isSimulator) "SIM ($liveSignals live)" else if (snap.isObdConnected) "LIVE ($liveSignals live)" else "Offline",
            )
        )
        val workshopSignals = listOfNotNull(
            snap.dynoPeakWhp, snap.dragBestZeroTo100Sec, snap.gForcePeakG,
            snap.egtPeakC, snap.acousticSplDb, snap.batterySohPct,
            snap.tpmsAvgPsi, snap.dpfSootPct, snap.fullScanHealthScore,
        ).size
        sources.add(
            SourceCoverageItem(
                name = "Workshop",
                active = workshopSignals > 0,
                hitCount = workshopSignals,
                detail = "$workshopSignals/9 tool(s) populated",
            )
        )

        // 8. Saved External AI Results linked to this vehicle (guard blank makeHint!)
        val matchingExtAi = input.savedExternalAi.filter { res ->
            res.vehicleLabel.isBlank() ||
                (makeHint.isNotBlank() && res.vehicleLabel.contains(makeHint, ignoreCase = true)) ||
                (res.vehicleLabel.isNotBlank() && effectiveLabel.contains(res.vehicleLabel, ignoreCase = true))
        }
        if (mechObdiumRepository != null) {
            runCatching { mechObdiumRepository.ensureLoaded() }
            val moStats = mechObdiumRepository.stats()
            val dtcMatches = input.activeDtcs.map { it.code.uppercase(Locale.US) }.distinct().count {
                mechObdiumRepository.lookupDtc(it) != null
            }
            sources.add(
                SourceCoverageItem(
                    name = "Open-Mech+OBDium",
                    active = true,
                    hitCount = if (dtcMatches > 0) dtcMatches else moStats.unionUniqueDtcCount,
                    detail = if (dtcMatches > 0) {
                        "$dtcMatches DTC hit(s) · ${moStats.unionUniqueDtcCount} offline · ${moStats.obdiumModelPidCount} GME PIDs"
                    } else {
                        "${moStats.unionUniqueDtcCount} DTCs · ${moStats.obdiumModelPidCount} GME PIDs · ${moStats.obdiumMode01PidInfoCount} M01"
                    },
                )
            )
        }

        if (cachedVpicResult != null) {
            sources.add(
                SourceCoverageItem(
                    name = "NHTSA vPIC",
                    active = true,
                    hitCount = 1,
                    detail = "${cachedVpicResult.displayTitle} (${cachedVpicResult.sourceLabel})",
                )
            )
        }

        var collatedEngineSuffix = ""
        var collatedDimSuffix = ""
        if (connectorLibsRepository != null) {
            runCatching { connectorLibsRepository.ensureLoaded() }
            val cst = connectorLibsRepository.stats()
            val walHits = input.activeDtcs.map { it.code.uppercase(Locale.US) }.distinct()
                .count { connectorLibsRepository.lookupWal33d(it, makeHint) != null }
            val walCollisions = input.activeDtcs.map { it.code.uppercase(Locale.US) }.distinct()
                .count { connectorLibsRepository.lookupWal33d(it, makeHint)?.hasManufacturerDivergence == true }
            val gorHits = if (makeHint.length >= 2) {
                connectorLibsRepository.findGor3aEngines(makeHint, modelHint, modelYear, limit = 3)
            } else emptyList()
            val meterHits = if (makeHint.length >= 2) {
                connectorLibsRepository.matchMeterApp(makeHint, modelHint, modelYear, limit = 3)
            } else emptyList()
            gorHits.firstOrNull()?.let { g ->
                collatedEngineSuffix = "gor3a: ${g.shortSummary}"
                if (g.dimensionsLabel.isNotBlank()) collatedDimSuffix = "gor3a: ${g.dimensionsLabel}"
            }
            sources.add(
                SourceCoverageItem(
                    name = "Wal33D DTC",
                    active = walHits > 0 || cst.wal33dRowCount > 0,
                    hitCount = if (walHits > 0) walHits else cst.wal33dRowCount,
                    detail = if (walHits > 0) "$walHits hit(s)" + (if (walCollisions > 0) " · $walCollisions OEM div." else "")
                    else "${cst.wal33dRowCount} rows · ${cst.wal33dManufacturers} brands",
                )
            )
            sources.add(
                SourceCoverageItem(
                    name = "gor3a Specs",
                    active = gorHits.isNotEmpty(),
                    hitCount = gorHits.size,
                    detail = gorHits.firstOrNull()?.let { "${it.model} ${it.powerHp ?: "?"}HP ${it.curbWeightKg ?: "?"}kg" }
                        ?: "${cst.gor3aEngineCount} engines (ODbL)",
                )
            )
            sources.add(
                SourceCoverageItem(
                    name = "MeterApp DB",
                    active = meterHits.isNotEmpty(),
                    hitCount = meterHits.size,
                    detail = meterHits.firstOrNull()?.let { "${it.vehicleTypeName} · ${it.yearSpanLabel} (${it.regions.take(2).joinToString("/")})" }
                        ?: "${cst.meterAppMakeCount} makes / ${cst.meterAppSourceCount} src",
                )
            )
        }

        if (obdexRepository != null) {
            runCatching { obdexRepository.ensureLoaded() }
            val ox = obdexRepository.stats()
            val dtcHits = input.activeDtcs.map { it.code.uppercase(Locale.US) }.distinct()
                .count { obdexRepository.lookupIndex(it) != null }
            sources.add(
                SourceCoverageItem(
                    name = "OBDex CC0",
                    active = dtcHits > 0 || ox.totalCodes > 0,
                    hitCount = if (dtcHits > 0) dtcHits else ox.totalCodes,
                    detail = if (dtcHits > 0) "$dtcHits DTC(s) w/ causes/DIY/cost" else "${ox.totalCodes} DTCs · ${ox.pidCount} PID specs",
                )
            )
        }

        sources.add(
            SourceCoverageItem(
                name = "External AI",
                active = matchingExtAi.isNotEmpty(),
                hitCount = matchingExtAi.size,
                detail = if (matchingExtAi.isNotEmpty()) "${matchingExtAi.size} saved result(s)" else "Ready (no key needed)",
            )
        )

        // 9. Transparent Health Score (0..100) + Pit-Wall Flag
        var score = 100
        val stopCount = triageItems.count { it.bucket == TriageBucket.STOP_NOW }
        val warnCount = triageItems.count { it.bucket == TriageBucket.WORKSHOP_SOON }
        score -= stopCount * 24
        score -= warnCount * 10
        score -= snap.anomalyCount * 8
        score -= dndCount * 20
        if (snap.coolantTempC != null && snap.coolantTempC >= 105.0) score -= 18
        if (snap.voltageV != null && snap.voltageV < 11.8) score -= 14
        if (snap.ltftPercent != null && abs(snap.ltftPercent) >= 12.0) score -= 8
        if (snap.batterySohPct != null && snap.batterySohPct < 60.0) score -= 12
        if (snap.dpfSootPct != null && snap.dpfSootPct >= 85.0) score -= 12
        if (snap.tpmsLowCount > 0) score -= snap.tpmsLowCount * 6
        val finalScore = score.coerceIn(5, 100)

        val flag = when {
            stopCount > 0 || dndCount > 0 || (snap.coolantTempC != null && snap.coolantTempC >= 112.0) -> PitWallFlag.BOX_NOW
            warnCount > 0 || snap.anomalyCount > 0 || finalScore < 82 -> PitWallFlag.CAUTION_LIMP
            else -> PitWallFlag.STAY_OUT
        }

        // 10. Plain Summary & Prioritized Tandem Actions
        val plainSummary = buildString {
            append("$effectiveLabel — Health $finalScore/100 (${flag.label}). ")
            if (triageItems.isNotEmpty()) {
                append("${triageItems.size} active DTC(s) (${stopCount} critical, ${warnCount} soon). ")
            } else {
                append("No active DTCs loaded. ")
            }
            if (recalls.isNotEmpty()) {
                append("${recalls.size} official recall(s) matched" + (if (dndCount > 0) " including $dndCount DO NOT DRIVE. " else ". "))
            }
            val activeLibs = sources.count { it.active }
            append("$activeLibs/${sources.size} intelligence sources working in tandem.")
        }

        val actions = buildList {
            if (triageItems.isNotEmpty()) {
                val top = triageItems.first()
                add(
                    Vehicle360ActionItem(
                        priority = if (top.bucket == TriageBucket.STOP_NOW) "URGENT" else "RECOMMENDED",
                        title = "Analyze ${top.code} with Race Engineer",
                        detail = "${top.description.take(64)} · combines Core, Caruspex, HDS, OBDb, opendbc & AI",
                        target = Vehicle360ToolTarget.RACE_ENGINEER_DTC,
                        argument = top.code,
                    )
                )
            }
            if (recalls.isNotEmpty()) {
                add(
                    Vehicle360ActionItem(
                        priority = if (dndCount > 0) "URGENT" else "RECOMMENDED",
                        title = "Check ${recalls.size} Recall(s) for $makeHint",
                        detail = recalls.first().second.text.take(72),
                        target = Vehicle360ToolTarget.CARUSPEX_RECALLS,
                        argument = makeHint,
                    )
                )
            }
            add(
                Vehicle360ActionItem(
                    priority = "RECOMMENDED",
                    title = "Search External AI (No API Key Needed)",
                    detail = "Copies full 360° dossier for ChatGPT / Perplexity / Claude / Gemini & imports structured answer back",
                    target = Vehicle360ToolTarget.EXTERNAL_AI,
                    argument = triageItems.firstOrNull()?.code.orEmpty(),
                )
            )
            if (bridge.obdbMatches.isNotEmpty()) {
                add(
                    Vehicle360ActionItem(
                        priority = "EXPLORE",
                        title = "Open OBDb Signalset (${bridge.obdbMatches.first().repo})",
                        detail = "${obdbPids.size} live v3 PIDs ready for read-only polling",
                        target = Vehicle360ToolTarget.OBDB_BROWSER,
                    )
                )
            }
            if (dbcLinks.isNotEmpty()) {
                add(
                    Vehicle360ActionItem(
                        priority = "EXPLORE",
                        title = "Decode CAN Bus with ${dbcLinks.first().entry.name}",
                        detail = "${dbcLinks.first().entry.msgCount} messages / ${dbcLinks.first().entry.sigCount} signals offline",
                        target = Vehicle360ToolTarget.OPENDBC,
                        argument = dbcLinks.first().entry.name,
                    )
                )
            }
            if (isHonda) {
                add(
                    Vehicle360ActionItem(
                        priority = "EXPLORE",
                        title = "Open Honda / Acura HDS Suite",
                        detail = "36,000 DTCs, 182 systems, 25,833 signals & 29-bit CAN probe",
                        target = Vehicle360ToolTarget.HONDA_HDS,
                        argument = triageItems.firstOrNull()?.code.orEmpty(),
                    )
                )
            }
            if (serviceGuides.isNotEmpty()) {
                add(
                    Vehicle360ActionItem(
                        priority = "EXPLORE",
                        title = "Service / Oil Reset Guides (${serviceGuides.size})",
                        detail = "Dash button sequences for $makeHint — zero ECU writes",
                        target = Vehicle360ToolTarget.CARUSPEX_SERVICE,
                        argument = makeHint,
                    )
                )
            }
            add(
                Vehicle360ActionItem(
                    priority = "EXPLORE",
                    title = "Open One-Screen Performance Wall",
                    detail = "Live Dyno, G-G, EGT & Turbine, Acoustics & 15 telemetry tiles",
                    target = Vehicle360ToolTarget.PERF_WALL,
                )
            )
        }

        return Vehicle360Dossier(
            generatedAtMs = System.currentTimeMillis(),
            vehicleLabel = effectiveLabel,
            makeHint = makeHint,
            vin = cleanVin,
            vinDecode = vinDecode,
            generation = topGen,
            dlcSocketLocation = socketHint,
            engineSummary = listOf(engineSummary, collatedEngineSuffix).filter { it.isNotBlank() }.joinToString(" | "),
            dimensionsSummary = listOf(dimensionsSummary, collatedDimSuffix).filter { it.isNotBlank() }.joinToString(" | "),
            overallHealthScore = finalScore,
            pitWallFlag = flag,
            plainSummary = plainSummary,
            activeDtcCount = triageItems.size,
            triageItems = triageItems,
            recalls = recalls,
            doNotDriveRecallCount = dndCount,
            ecuAddresses = ecuAddresses,
            hondaMatchedSystems = hondaSystems,
            hondaDtcMatches = hondaDtcMatches,
            hondaCanRuleCount = hondaCanRuleCount,
            obdbMatches = bridge.obdbMatches,
            obdbRecommendedPids = obdbPids,
            dbcMatches = dbcLinks,
            caruspexPidPacks = pidPacks,
            serviceGuides = serviceGuides,
            manualQuotes = manualQuotes,
            liveToolSnapshot = snap,
            savedExternalAiCount = matchingExtAi.size,
            latestExternalAiHeadline = matchingExtAi.firstOrNull()?.parsed?.headline.orEmpty(),
            sourceCoverage = sources,
            nextActions = actions,
        )
    }
}
