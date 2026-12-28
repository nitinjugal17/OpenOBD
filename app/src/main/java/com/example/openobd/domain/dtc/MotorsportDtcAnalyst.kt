package com.example.openobd.domain.dtc

import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.honda.HondaDatabaseStore
import com.example.openobd.data.mechobdium.OpenMechanicObdiumRepository
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge
import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.manual.ManualRetriever
import com.example.openobd.domain.obd.DtcDatabase
import com.example.openobd.domain.obd.DtcRecord
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-logic multi-library DTC analysis engine uniting ALL local OpenOBD AI data stores
 * offline in one fast deterministic pass:
 * 1. OpenOBD Core DtcDatabase (SAE + OEM + structure decoder)
 * 2. Caruspex (16,121 DTCs, severity 0-4, causes, self-checks, cost class, 8,751 cars, 12,949 recalls, 253 DLC sockets)
 * 3. HondaDiagnosticSuite (36,000 DTCs + 35,397 repair help texts)
 * 4. OBDb (940-repo catalog + cached/starter v3 signalsets for related live PIDs)
 * 5. commaai/opendbc (92 DBCs for related raw CAN bus messages)
 * 6. User-imported PDF Manuals RAG (ManualRetriever)
 * 7. Active DTC correlation + Live Telemetry cross-check
 */
object MotorsportDtcAnalyst {

    suspend fun analyzeOffline(
        rawCode: String,
        vehicleLabel: String,
        activeDtcs: List<DtcRecord> = emptyList(),
        snapshot: VehicleHealthSnapshot? = null,
        manualChunks: List<ManualChunkItem> = emptyList(),
        isMilFlashing: Boolean = false,
        hasRedWarningLight: Boolean = false,
        caruspexRepository: CaruspexRepository? = null,
        hondaDatabaseStore: HondaDatabaseStore? = null,
        obdbRepository: ObdbRepository? = null,
        opendbcRepository: OpendbcRepository? = null,
        mechObdiumRepository: OpenMechanicObdiumRepository? = null,
        connectorLibsRepository: com.example.openobd.data.connectors.ConnectorLibsRepository? = null,
        obdexRepository: com.example.openobd.data.obdex.ObdexRepository? = null,
    ): MotorsportDtcReport {
        val code = rawCode.trim().uppercase(Locale.US)
        val (makeHint, modelPart) = com.example.openobd.domain.bridge.VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel)
        val modelYear = com.example.openobd.domain.bridge.VehicleMakeNormalizer.extractYear(vehicleLabel)
        val recallBrand = com.example.openobd.domain.bridge.VehicleMakeNormalizer.canonicalRecallBrand(makeHint)
        val isHonda = makeHint.contains("honda", ignoreCase = true) ||
            makeHint.contains("acura", ignoreCase = true) ||
            vehicleLabel.contains("honda", ignoreCase = true) ||
            vehicleLabel.contains("acura", ignoreCase = true)
        val badges = mutableListOf<LocalLibSourceBadge>()

        // 1. OpenOBD Core DtcDatabase (make-aware so shared OEM P1xxx like Hyundai P1326 resolve accurately!)
        val coreEntry = DtcDatabase.lookupBest(code, com.example.openobd.domain.obd.DtcManufacturer.fromMakeHint(makeHint))
        val coreStruct = DtcDatabase.decodeStructure(code)
        if (coreEntry != null || coreStruct != null) {
            badges.add(LocalLibSourceBadge("Core DB", if (coreEntry != null) 1 else 0, coreEntry?.title ?: coreStruct?.categoryLabel.orEmpty()))
        }

        // 2. Caruspex DTC + Vehicle + Socket + Recall lookup
        val cpxDtc = runCatching { caruspexRepository?.enrichDtc(code, makeHint) }.getOrNull()
        val cpxGens = runCatching {
            if (vehicleLabel.isNotBlank()) caruspexRepository?.searchGenerations(vehicleLabel, limit = 3).orEmpty()
            else emptyList()
        }.getOrDefault(emptyList())
        val cpxSocket = cpxGens.firstOrNull { it.socketSpot != null }?.socketSpot?.label.orEmpty()
        val cpxRecalls = runCatching {
            if (recallBrand.length >= 2) {
                caruspexRepository?.loadRecallsForBrand(recallBrand, modelFilter = modelPart.substringBefore(' ').trim(), yearFilter = modelYear ?: 0, limit = 5).orEmpty()
            } else emptyList()
        }.getOrDefault(emptyList())
        val recallSummary = if (cpxRecalls.isNotEmpty()) {
            val top = cpxRecalls.first()
            val dnd = cpxRecalls.count { it.second.doNotDrive }
            "${cpxRecalls.size} recall(s) matched for $vehicleLabel" +
                (if (dnd > 0) " ($dnd DO NOT DRIVE)" else "") +
                " — latest ${top.second.number}: ${top.second.text.take(120)}"
        } else ""
        if (cpxDtc != null || cpxGens.isNotEmpty() || cpxRecalls.isNotEmpty()) {
            val hits = (if (cpxDtc != null) 1 else 0) + cpxRecalls.size
            badges.add(LocalLibSourceBadge("Caruspex", hits.coerceAtLeast(1), cpxDtc?.severityLabel ?: "Catalog"))
        }

        // 3. HondaDiagnosticSuite (indexed exact lookup when Honda/Acura OR exact hit exists in HDS)
        var hondaSummary = ""
        var hondaHelpExcerpt = ""
        if (hondaDatabaseStore != null && code.isNotEmpty()) {
            val hdsHits = runCatching {
                hondaDatabaseStore.lookupDtc(code)
                    .ifEmpty {
                        hondaDatabaseStore.searchDtcs(query = code, onlyWithHelp = false, hideTemporary = false, limit = 6)
                            .filter { it.code.equals(code, ignoreCase = true) || it.hondaCode.equals(code, ignoreCase = true) }
                    }
            }.getOrDefault(emptyList())
            val best = if (isHonda) hdsHits.firstOrNull { it.helpKey.isNotBlank() || it.helpText.isNotBlank() } ?: hdsHits.firstOrNull()
            else hdsHits.firstOrNull { it.code.equals(code, ignoreCase = true) && (it.helpKey.isNotBlank() || it.helpText.isNotBlank()) }
            if (best != null) {
                hondaSummary = "${best.system} · ${best.code.ifBlank { best.hondaCode }}" +
                    (if (best.subcode > 0) "-${best.subcode}" else "") +
                    " — ${best.description}"
                val rawHelp = best.helpText.ifBlank {
                    if (best.helpKey.isNotBlank()) runCatching { hondaDatabaseStore.helpText(best.helpKey) }.getOrDefault("") else ""
                }
                if (rawHelp.isNotBlank()) {
                    hondaHelpExcerpt = rawHelp.replace(Regex("\\s+"), " ").trim().take(900)
                }
                badges.add(LocalLibSourceBadge("HDS 36K", hdsHits.size, best.system))
            }
        }

        // 3b. Open-Mechanic (522 severity+category DTCs, MIT) + OBDium (4,655 DTCs + J2012 offline explainer, GPL-3.0)
        val mechSynced = if (mechObdiumRepository != null && code.isNotEmpty()) {
            runCatching {
                mechObdiumRepository.ensureLoaded()
                mechObdiumRepository.lookupDtc(code)
            }.getOrNull()
        } else null
        val obdiumExplain = mechSynced?.offlineExplanation
            ?: com.example.openobd.domain.mechobdium.ObdiumOfflineExplainer.explainCodeStructure(code)
        mechSynced?.openMechanic?.let { om ->
            badges.add(LocalLibSourceBadge("Open-Mech", 1, "${om.severity} · ${om.category}"))
        }
        mechSynced?.obdiumDescription?.let { obDesc ->
            badges.add(LocalLibSourceBadge("OBDium", 1, obDesc.take(36)))
        }

        // 3c. Wal33D/dtc-database (18,655 OEM-aware rows, 33 brands, MIT)
        val wal33dMatch = if (connectorLibsRepository != null && code.isNotEmpty()) {
            runCatching {
                connectorLibsRepository.ensureLoaded()
                connectorLibsRepository.lookupWal33d(code, makeHint)
            }.getOrNull()
        } else null
        wal33dMatch?.bestEntry?.let { bestWal ->
            badges.add(
                LocalLibSourceBadge(
                    "Wal33D",
                    wal33dMatch.allMatches.size,
                    if (wal33dMatch.hasManufacturerDivergence) "${bestWal.manufacturer} (OEM diverges)" else bestWal.manufacturer,
                )
            )
        }

        // 3d. foerbsnavi/OBDex (9,533 CC0 enriched DTCs: causes, symptoms, DIY, cost, hours, limp-mode!)
        val obdexDetail = if (obdexRepository != null && code.isNotEmpty()) {
            runCatching { obdexRepository.lookupDetail(code) }.getOrNull()
        } else null
        obdexDetail?.let { od ->
            badges.add(
                LocalLibSourceBadge(
                    "OBDex CC0",
                    1,
                    od.index.repairBadge.ifBlank { od.index.categoryLabel },
                )
            )
        }

        // Determine keywords for OBDb + opendbc + Manual cross-checks
        val officialTitle = cpxDtc?.description?.takeIf { it.isNotBlank() }
            ?: obdexDetail?.index?.title?.takeIf { it.isNotBlank() }
            ?: coreEntry?.title?.takeIf { it.isNotBlank() }
            ?: hondaSummary.substringAfter(" — ", "").takeIf { it.isNotBlank() }
            ?: wal33dMatch?.oemExact?.description?.takeIf { it.isNotBlank() }
            ?: mechSynced?.title?.takeIf { it.isNotBlank() }
            ?: wal33dMatch?.generic?.description?.takeIf { it.isNotBlank() }
            ?: coreStruct?.let { "${it.categoryLabel} · ${it.subsystemLabel}" }
            ?: "Fault code $code"
        val systemLabel = cpxDtc?.systemName?.takeIf { it.isNotBlank() }
            ?: coreEntry?.system?.takeIf { it.isNotBlank() }
            ?: mechSynced?.category?.replaceFirstChar { it.uppercase(Locale.US) }?.takeIf { it.isNotBlank() }
            ?: obdiumExplain?.system?.takeIf { it.isNotBlank() }
            ?: coreStruct?.subsystemLabel
            ?: "Powertrain"
        val domainKeywords = buildDomainKeywords(code, "$officialTitle $systemLabel")

        // 4. Unified bridge -> OBDb related PIDs & opendbc related CAN messages (NO hardcoded Honda Civic fallback!)
        val obdbCatalog = runCatching { obdbRepository?.loadCatalog()?.vehicles.orEmpty() }.getOrDefault(emptyList())
        val dbcIndex = runCatching { opendbcRepository?.loadIndex()?.entries.orEmpty() }.getOrDefault(emptyList())
        val obdbAliases = runCatching { caruspexRepository?.loadObdbAliases().orEmpty() }.getOrDefault(emptyList())
        val cpxPidPacks = runCatching { caruspexRepository?.loadPidPacks().orEmpty() }.getOrDefault(emptyList())
        val bridge = UnifiedVehicleLibraryBridge.matchVehicle(
            vehicleLabel = vehicleLabel,
            obdbCatalog = obdbCatalog,
            dbcEntries = dbcIndex,
            caruspexGenerations = cpxGens,
            caruspexPidPacks = cpxPidPacks,
            obdbAliases = obdbAliases,
            modelYear = modelYear,
            maxPerLibrary = 4,
        )

        val relatedPids = mutableListOf<RelatedObdbPid>()
        if (obdbRepository != null) {
            for (entry in bridge.obdbMatches.take(2)) {
                val ss = runCatching {
                    if (modelYear != null) obdbRepository.loadBestSignalSetForYear(entry.repo, modelYear)
                    else obdbRepository.loadSignalSet(entry.repo)
                }.getOrNull() ?: continue
                for (cmd in ss.commands) {
                    for (sig in cmd.signals) {
                        val hay = "${sig.name} ${sig.id} ${sig.path}".lowercase(Locale.US)
                        if (domainKeywords.any { hay.contains(it) }) {
                            relatedPids.add(
                                RelatedObdbPid(
                                    repo = entry.repo,
                                    signalName = sig.name.ifBlank { sig.id },
                                    requestHex = cmd.requestHex,
                                    unit = sig.fmt.unit.orEmpty(),
                                )
                            )
                        }
                        if (relatedPids.size >= 6) break
                    }
                    if (relatedPids.size >= 6) break
                }
                if (relatedPids.size >= 6) break
            }
        }
        if (relatedPids.isNotEmpty()) {
            badges.add(LocalLibSourceBadge("OBDb", relatedPids.size, relatedPids.first().repo))
        }

        val relatedDbcs = mutableListOf<RelatedDbcMessage>()
        if (opendbcRepository != null) {
            val scored = mutableListOf<Pair<Int, RelatedDbcMessage>>()
            val preferTerms = listOf("engine", "powertrain", "pcm", "ecm", "fuel", "gas_pedal", "throttle", "torque", "rpm", "knock", "boost", "vsa", "abs", "brake", "airbag", "srs")
            val demoteTerms = listOf("hud", "lkas", "cruise", "cluster", "dash", "display", "ui", "chime", "btn")
            for (entry in bridge.dbcMatches.take(2)) {
                val dbc = runCatching { opendbcRepository.loadDbc(entry.name) }.getOrNull() ?: continue
                for (msg in dbc.messagesByAddress.values) {
                    val msgNameLower = msg.name.lowercase(Locale.US)
                    val hay = "$msgNameLower ${msg.signals.joinToString(" ") { it.name }}".lowercase(Locale.US)
                    val hitCount = domainKeywords.count { hay.contains(it) }
                    if (hitCount == 0) continue
                    val score = hitCount * 10 +
                        (if (preferTerms.any { msgNameLower.contains(it) }) 25 else 0) +
                        (if (demoteTerms.any { msgNameLower.contains(it) }) -20 else 0)
                    scored.add(
                        score to RelatedDbcMessage(
                            dbcName = entry.name,
                            addressHex = msg.addressHex,
                            messageName = msg.name,
                            signalPreview = msg.signals.take(3).joinToString(", ") { it.name },
                        )
                    )
                }
            }
            scored.sortedByDescending { it.first }
                .distinctBy { "${it.second.addressHex}_${it.second.messageName}" }
                .take(5)
                .forEach { relatedDbcs.add(it.second) }
        }
        if (relatedDbcs.isNotEmpty()) {
            badges.add(LocalLibSourceBadge("opendbc", relatedDbcs.size, relatedDbcs.first().dbcName))
        }

        // 5. User PDF Manuals RAG
        val manualCitations = ManualRetriever.retrieve(
            query = "$code $officialTitle $systemLabel",
            dtcCodes = listOf(code),
            anomalyTitles = emptyList(),
            chunks = manualChunks,
            maxResults = 3,
        )
        val manualQuotes = manualCitations.map { "[${it.documentTitle} p.${it.pageNumber}] ${it.excerpt.take(220).replace(Regex("\\s+"), " ")}" }
        if (manualQuotes.isNotEmpty()) {
            badges.add(LocalLibSourceBadge("Manual PDF", manualQuotes.size, "${manualCitations.first().documentTitle}"))
        }

        // 6. Active DTC correlation + Live Telemetry evidence
        val correlations = correlateActiveDtcs(code, activeDtcs).toMutableList()
        if (wal33dMatch?.hasManufacturerDivergence == true) {
            val samples = wal33dMatch.allMatches
                .filter { !it.isGeneric && it.manufacturer != "OTHER" }
                .distinctBy { it.description.lowercase(Locale.US) }
                .take(3)
                .joinToString(" | ") { "${it.manufacturer}: ${it.description.take(48)}" }
            correlations.add(0, "Wal33D OEM Divergence: $code carries different meanings by brand — $samples")
        }
        val telemetryEvidence = evaluateLiveTelemetry(code, snapshot)
        if (telemetryEvidence.isNotEmpty()) {
            badges.add(LocalLibSourceBadge("Live Data", telemetryEvidence.size, "Snapshot checked"))
        }

        // Severity & Pit-Wall Flag (conservatively escalated with Open-Mechanic severity)
        val isMisfire = code.startsWith("P030")
        val omSevFloor = when (mechSynced?.openMechanic?.severity?.lowercase(Locale.US)) {
            "do_not_drive" -> 4
            "critical" -> 3
            "warning" -> 2
            "info" -> 1
            else -> 0
        }
        val rawBaseSev = cpxDtc?.severity ?: when {
            code.startsWith("B00") || code.startsWith("P0300") -> 3
            code.startsWith("P0217") || code.startsWith("P0524") -> 4
            code.startsWith("P0420") -> 1
            else -> 2
        }
        val baseSev = maxOf(
            rawBaseSev,
            omSevFloor,
            if (obdexDetail?.index?.limpModePossible == true) 3 else 0,
        )
        val promoted = (isMilFlashing && isMisfire) || (hasRedWarningLight && baseSev >= 3)
        val effectiveSev = if (promoted) 4 else baseSev
        val flag = when {
            effectiveSev >= 4 -> PitWallFlag.BOX_NOW
            effectiveSev >= 2 -> PitWallFlag.CAUTION_LIMP
            else -> PitWallFlag.STAY_OUT
        }

        // Plain Motorsport Race-Engineer Synthesis
        val profile = buildMotorsportProfile(code, officialTitle, systemLabel, isMilFlashing)
        val fixes = buildRankedFixes(
            code = code,
            profile = profile,
            cpxCauses = cpxDtc?.detail?.causes.orEmpty() + obdexDetail?.causes?.map { "${it.label} (${it.likelihood})" }.orEmpty(),
            coreCauses = coreEntry?.commonCauses.orEmpty(),
            hondaHelp = hondaHelpExcerpt,
            correlations = correlations,
        )
        val checklist = buildChecklist(
            code = code,
            cpxChecks = cpxDtc?.detail?.checks.orEmpty(),
            coreSteps = coreEntry?.diagnosticSteps.orEmpty(),
            relatedPids = relatedPids,
            relatedDbcs = relatedDbcs,
            flag = flag,
        )
        val parts = (cpxDtc?.detail?.causes.orEmpty() + coreEntry?.commonCauses.orEmpty() + profile.defaultParts)
            .map { it.substringBefore(" (").trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .take(8)

        return MotorsportDtcReport(
            code = code,
            vehicleLabel = vehicleLabel.trim(),
            officialTitle = officialTitle,
            systemLabel = systemLabel,
            flag = flag,
            severityScore = effectiveSev,
            isMilFlashing = isMilFlashing,
            hasRedWarningLight = hasRedWarningLight,
            plainMotorsportSummary = profile.plainTrackTalk,
            trackImpact = profile.trackImpact,
            correlationNotes = correlations,
            telemetryEvidence = telemetryEvidence,
            preciseFixes = fixes,
            pitWallChecklist = checklist,
            partsToInspect = parts,
            estimatedCostLabel = cpxDtc?.detail?.costLabel ?: profile.fallbackCost,
            socketLocationHint = cpxSocket,
            hondaHdsSummary = hondaSummary,
            hondaHdsHelpExcerpt = hondaHelpExcerpt,
            caruspexWarningNote = cpxDtc?.detail?.warningNote.orEmpty(),
            relatedRecallSummary = recallSummary,
            relatedObdbPids = relatedPids,
            relatedDbcMessages = relatedDbcs,
            manualQuotes = manualQuotes,
            sourceBadges = badges,
        )
    }

    private data class MotorsportProfile(
        val plainTrackTalk: String,
        val trackImpact: String,
        val fallbackCost: String,
        val defaultParts: List<String>,
        val defaultFixes: List<PreciseFixStep>,
    )

    private fun buildMotorsportProfile(
        code: String,
        officialTitle: String,
        systemLabel: String,
        isMilFlashing: Boolean,
    ): MotorsportProfile = when {
        code in setOf("P0171", "P0174") -> MotorsportProfile(
            plainTrackTalk = "Engine is running LEAN on ${if (code == "P0174") "Bank 2" else "Bank 1"} — more air (or less fuel) than the ECU map expects. The ECU is dumping extra fuel trim just to keep AFR safe; under full load, lean mixtures spike EGTs and invite knock/piston damage.",
            trackImpact = "Elevated EGTs, hesitation under throttle, knock-retard robbing power, risk of melted pistons/exhaust valves under boost.",
            fallbackCost = "Low–Moderate (< €300 typical)",
            defaultParts = listOf("Intake boot / charge pipes", "Vacuum & PCV hoses", "MAF sensor", "Upstream O2/AFR sensor", "Fuel injectors / pump"),
            defaultFixes = listOf(
                PreciseFixStep(1, "Smoke-test intake & boost piping", FixLikelihood.PRIMARY, "Unmetered air entering after the MAF skews load calculations and forces +20%+ fuel trim at idle.", "0 leaks under 1–2 psi (NA) or 10–15 psi (turbo); LTFT drops inside ±8%", "Smoke machine, silicone caps", "Track Guide"),
                PreciseFixStep(2, "Check fuel trims idle vs. 3,000 rpm", FixLikelihood.PRIMARY, "If STFT+LTFT recover toward 0% at RPM, it's a vacuum leak; if trims climb higher at load, fuel supply/MAF is starved.", "Combined STFT+LTFT within ±10% at idle and steady cruise", "OBD live logger", "Track Guide"),
                PreciseFixStep(3, "Inspect MAF scaling & upstream O2 sensor", FixLikelihood.LIKELY, "Oil-coated MAF wires under-report airflow; sluggish wideband sensors fool closed-loop fueling.", "Clean MAF g/s tracks displacement cleanly; O2 lambda tracks ~1.00 at cruise", "MAF-safe cleaner, scan tool", "Track Guide"),
                PreciseFixStep(4, "Verify fuel rail pressure under load", FixLikelihood.CHECK_NEXT, "Weak lift pump or clogged filter drops rail pressure on long straights right when duty cycle peaks.", "Steady spec rail pressure (no >10% sag at WOT)", "Fuel pressure gauge / PID", "Track Guide"),
            ),
        )
        code.startsWith("P030") -> MotorsportProfile(
            plainTrackTalk = (if (isMilFlashing) "FLASHING MIL — active raw-fuel dump into the exhaust! " else "") +
                "Combustion is dropping out in ${if (code == "P0300") "multiple/random cylinders" else "Cylinder ${code.last()}"}. Unburnt fuel goes straight past the exhaust valves and cooks the catalytic converter/turbo turbine while costing lap speed.",
            trackImpact = if (isMilFlashing) "IMMEDIATE cat-melt & bore-wash risk; cut power and box now." else "Rough pull, lost trap speed, heat soak on exhaust/cat.",
            fallbackCost = "Low–Moderate (€80–€450 typical)",
            defaultParts = listOf("Ignition coil pack", "Spark plugs", "Fuel injector", "Intake gasket", "Compression / leak-down"),
            defaultFixes = listOf(
                PreciseFixStep(1, "Swap coil pack to neighbor cylinder", FixLikelihood.PRIMARY, "Fastest zero-cost pit-lane A/B test: clear code and see if the misfire counter follows the coil.", "Misfire moves = dead coil; stays = plug, injector, or mechanical", "10 mm socket, scan tool", "Track Guide"),
                PreciseFixStep(2, "Pull & inspect plug strap, gap & glazing", FixLikelihood.PRIMARY, "Fouled, wet, or widened gaps blow out under peak cylinder pressure on high-load pulls.", "Even tan/light-grey insulator, OEM/track gap spec, dry threads", "Spark plug socket, feeler gauge", "Track Guide"),
                PreciseFixStep(3, "Check fuel injector balance & harness", FixLikelihood.LIKELY, "A stuck-closed injector causes lean miss; a stuck-open injector washes the bore and blacks the plug.", "Equal injector resistance (11–16 Ω typical) & clean pulse", "Multimeter, stethoscope", "Track Guide"),
                PreciseFixStep(4, "Run compression / leak-down check", FixLikelihood.CHECK_NEXT, "Eliminate burnt exhaust valve, bent ringland, or head-gasket leak before throwing sensors at it.", "Within 10–15% across all cylinders; <10% leak-down", "Compression / leak-down kit", "Track Guide"),
            ),
        )
        code == "P0299" || code == "P0234" -> MotorsportProfile(
            plainTrackTalk = if (code == "P0299") {
                "Turbo/supercharger is UNDERBOOSTING — compressor isn't hitting the ECU's target manifold pressure. Either pressurized air is escaping, the wastegate isn't sealing, or exhaust energy isn't spinning the wheel."
            } else {
                "Turbo is OVERBOOSTING — manifold pressure overshot ECU safety target. Risk of compressor surge, head-gasket lift, or detonation if you stay flat."
            },
            trackImpact = "Limp mode cut / lost straight-line speed (P0299) or spike-knock engine risk (P0234).",
            fallbackCost = "Moderate (€120–€900)",
            defaultParts = listOf("Charge pipes & couplers", "Diverter / blow-off valve", "Wastegate actuator & solenoid", "MAP / boost sensor", "Turbo vacuum lines"),
            defaultFixes = listOf(
                PreciseFixStep(1, "Pressure-test entire charge tract", FixLikelihood.PRIMARY, "Blown silicone couplers and cracked intercooler end-tanks bleed boost invisibly once off-idle.", "Holds 15–20 psi cleanly with <1 psi drop / 30 s", "Boost leak tester, soapy water", "Track Guide"),
                PreciseFixStep(2, "Check diverter/BOV diaphragm & wastegate flapper", FixLikelihood.LIKELY, "Torn BOV diaphragms leak full boost straight back to intake; loose wastegate arms dump exhaust energy early.", "Crisp actuator travel, zero torn rubber, tight flapper preload", "Hand vacuum/pressure pump", "Track Guide"),
                PreciseFixStep(3, "Inspect boost control solenoid & MAP plausibility", FixLikelihood.CHECK_NEXT, "Stuck N75/boost solenoid or fouled MAP sensor makes the ECU command the wrong duty cycle.", "Key-on MAP reads ~ambient baro (100 kPa sea level ±3 kPa)", "OBD logger, multimeter", "Track Guide"),
            ),
        )
        code == "P0420" || code == "P0430" -> MotorsportProfile(
            plainTrackTalk = "Post-cat O2 sensor is mirroring the pre-cat sensor — the catalytic converter isn't scrubbing oxygen fluctuations efficiently anymore. Usually harmless to short-term lap pace, though it can mask an upstream rich/lean/misfire problem.",
            trackImpact = "Fails emissions; check upstream fuel trims & misfires first so a fresh cat doesn't burn up.",
            fallbackCost = "Moderate–High (€250–€1,200)",
            defaultParts = listOf("Upstream/downstream O2 sensors", "Exhaust flange gasket", "Catalytic converter"),
            defaultFixes = listOf(
                PreciseFixStep(1, "Clear upstream trim/misfire faults first", FixLikelihood.PRIMARY, "Running rich or misfiring melts catalyst honeycomb in one track session — never swap a cat blindly.", "0 misfires; LTFT within ±8%", "OBD scanner", "Track Guide"),
                PreciseFixStep(2, "Smoke-test exhaust before downstream O2", FixLikelihood.LIKELY, "Tiny exhaust-manifold or flex-pipe leaks pull ambient oxygen in and fool the rear sensor.", "0 exhaust leaks upstream of rear O2", "Shop vac / smoke tester", "Track Guide"),
                PreciseFixStep(3, "Graph pre-cat vs. post-cat O2 voltages", FixLikelihood.CHECK_NEXT, "Healthy cat holds rear O2 steady (~0.6–0.7 V); worn cat mirrors front sensor waves directly.", "Steady rear trace at hot steady cruise", "Dual-trace live graph", "Track Guide"),
            ),
        )
        code.startsWith("U0") -> MotorsportProfile(
            plainTrackTalk = "Lost heartbeat on the car's CAN data bus — the reporting ECU stopped hearing valid frames from a partner module (like ABS, engine, or cluster). On track cars, vibrations, low cranking voltage, and corroded chassis grounds trigger these far more often than dead ECUs.",
            trackImpact = "May drop traction control, ABS, power steering, or dash telemetry mid-stint.",
            fallbackCost = "Low–Moderate (€50–€500)",
            defaultParts = listOf("12V battery & terminals", "Chassis ground straps", "CAN twisted-pair harness", "Module connector pins"),
            defaultFixes = listOf(
                PreciseFixStep(1, "Load-test 12V battery & clean ground straps", FixLikelihood.PRIMARY, "Voltage dips under heavy starter/fan/ABS draw cause modules to reboot and drop off the bus.", "≥12.4 V resting, ≥10.2 V cranking, 13.8–14.6 V running", "Multimeter / battery tester", "Track Guide"),
                PreciseFixStep(2, "Check CAN bus termination resistance (DLC pins 6–14)", FixLikelihood.LIKELY, "Two 120 Ω terminators in parallel must measure ~60 Ω (battery disconnected!). Open or shorted wiring stops traffic.", "~60 Ω ±3 Ω across CAN-H / CAN-L with power off", "Multimeter (power off!)", "Track Guide"),
                PreciseFixStep(3, "Inspect connectors & log raw CAN IDs", FixLikelihood.CHECK_NEXT, "Use the opendbc CAN Sniffer to verify whether the silent module transmits frames at all.", "Expected arb IDs ticking at steady Hz", "OBD/CAN Sniffer", "Track Guide"),
            ),
        )
        code.startsWith("B00") -> MotorsportProfile(
            plainTrackTalk = "Airbag / restraint (SRS) firing-loop fault. In a crash, the affected airbag or belt pretensioner may NOT fire. Car still drives normally, so stay calm — never probe SRS connectors with an ordinary ohmmeter.",
            trackImpact = "Safety-critical restraint impairment — do not track without verified harness/SRS status.",
            fallbackCost = "Moderate (€200–€800)",
            defaultParts = listOf("Under-seat SRS yellow connector", "Steering clock spring", "Belt pretensioner", "SRS module"),
            defaultFixes = listOf(
                PreciseFixStep(1, "Disconnect 12V battery & wait 10+ min before inspecting", FixLikelihood.PRIMARY, "SRS backup capacitors hold charge — accidental deployment is dangerous.", "Zero power; visually inspect only (no continuity test on squibs!)", "10 mm wrench, safety glasses", "Safety Rule"),
                PreciseFixStep(2, "Check yellow under-seat & steering clock-spring harness", FixLikelihood.LIKELY, "Moved seats or worn steering clock springs (dead horn/wheel buttons) account for most SRS faults.", "Pins clean, fully seated, locking tab engaged", "Visual inspection", "Track Guide"),
            ),
        )
        else -> MotorsportProfile(
            plainTrackTalk = "$officialTitle ($systemLabel). Translate: the ECU flagged an out-of-spec signal or plausibility mismatch vs. its reference map. Confirm wiring, voltage, and live sensor traces before replacing hardware.",
            trackImpact = "Verify live data & freeze-frame load/RPM conditions before pushing full pace.",
            fallbackCost = "Varies (€80–€600 typical)",
            defaultParts = listOf("Sensor connector & pins", "Reference 5V & ground wire", "Primary sensor / actuator"),
            defaultFixes = emptyList(),
        )
    }

    private fun buildRankedFixes(
        code: String,
        profile: MotorsportProfile,
        cpxCauses: List<String>,
        coreCauses: List<String>,
        hondaHelp: String,
        correlations: List<String>,
    ): List<PreciseFixStep> {
        val out = mutableListOf<PreciseFixStep>()
        var rank = 1
        if (profile.defaultFixes.isNotEmpty()) {
            profile.defaultFixes.forEach { fix -> out.add(fix.copy(rank = rank++)) }
        }
        val extraCauses = (cpxCauses + coreCauses).map { it.trim() }
            .filter { it.isNotBlank() && out.none { existing -> existing.title.contains(it.take(14), ignoreCase = true) } }
            .distinctBy { it.lowercase(Locale.US) }
        extraCauses.take(if (out.isEmpty()) 4 else 2).forEachIndexed { idx, cause ->
            out.add(
                PreciseFixStep(
                    rank = rank++,
                    title = cause,
                    likelihood = if (out.isEmpty() && idx == 0) FixLikelihood.PRIMARY else FixLikelihood.LIKELY,
                    motorsportExplanation = "Flagged by offline vehicle knowledge base for $code. Inspect connector integrity, wiring resistance, and live signal response under load.",
                    targetSpec = "Matches OEM live spec with no dropouts during wiggle test",
                    toolsNeeded = "Multimeter, scan tool",
                    sourceTag = if (idx < cpxCauses.size) "Caruspex" else "Core DB",
                )
            )
        }
        if (hondaHelp.isNotBlank() && out.size < 6) {
            out.add(
                PreciseFixStep(
                    rank = rank++,
                    title = "Follow Honda HDS factory flow",
                    likelihood = FixLikelihood.CHECK_NEXT,
                    motorsportExplanation = hondaHelp.take(260),
                    targetSpec = "Pass HDS pinpoint criteria",
                    toolsNeeded = "HDS live signals, multimeter",
                    sourceTag = "HDS 36K",
                )
            )
        }
        if (correlations.isNotEmpty() && out.size < 7) {
            out.add(
                PreciseFixStep(
                    rank = rank,
                    title = "Check shared root cause across active codes",
                    likelihood = FixLikelihood.PRIMARY,
                    motorsportExplanation = correlations.first(),
                    targetSpec = "Resolve paired codes together before re-logging",
                    toolsNeeded = "Live data log",
                    sourceTag = "Correlation",
                )
            )
        }
        return out
    }

    private fun buildChecklist(
        code: String,
        cpxChecks: List<String>,
        coreSteps: List<String>,
        relatedPids: List<RelatedObdbPid>,
        relatedDbcs: List<RelatedDbcMessage>,
        flag: PitWallFlag,
    ): List<String> {
        val list = mutableListOf<String>()
        if (flag == PitWallFlag.BOX_NOW) list.add("Pit safely immediately — zero WOT until fault cause is resolved.")
        list.addAll(cpxChecks.take(3))
        list.addAll(coreSteps.filter { s -> list.none { it.equals(s, ignoreCase = true) } }.take(2))
        if (relatedPids.isNotEmpty()) {
            list.add("Log live OBDb channel(s): ${relatedPids.take(2).joinToString(", ") { it.signalName }}.")
        }
        if (relatedDbcs.isNotEmpty()) {
            list.add("Cross-check raw CAN frame(s) in opendbc Sniffer: ${relatedDbcs.take(2).joinToString(", ") { "${it.addressHex} ${it.messageName}" }}.")
        }
        list.add("Clear $code only after repair, run a warmup + light pull cycle, and verify pending codes stay empty.")
        return list.distinct().take(8)
    }

    private fun correlateActiveDtcs(code: String, activeDtcs: List<DtcRecord>): List<String> {
        val others = activeDtcs.map { it.code.trim().uppercase(Locale.US) }.filter { it.isNotEmpty() && it != code }.toSet()
        if (others.isEmpty()) return emptyList()
        val notes = mutableListOf<String>()
        if ((code == "P0171" && "P0174" in others) || (code == "P0174" && "P0171" in others)) {
            notes.add("Both banks lean (P0171 + P0174): suspect a SHARED upstream cause (intake tube after MAF, PCV/evap purge, or fuel pump/pressure) rather than a single bank sensor.")
        }
        if (code == "P0300" && others.any { it.startsWith("P030") && it != "P0300" }) {
            val cyls = others.filter { it.startsWith("P030") && it != "P0300" }.sorted().joinToString(", ")
            notes.add("Random misfire (P0300) pairs with specific cylinder code(s) $cyls — isolate those cylinders first.")
        }
        if (code == "P0420" && ("P0171" in others || "P0174" in others || others.any { it.startsWith("P030") })) {
            notes.add("Fuel trim / misfire active alongside P0420 — fix fueling/ignition FIRST or you'll cook a replacement catalytic converter.")
        }
        if (code.startsWith("U0") && others.any { it.startsWith("U0") }) {
            notes.add("Multiple CAN communication dropouts — inspect common battery voltage, main ground strap, and bus junction before replacing modules.")
        }
        return notes
    }

    private fun evaluateLiveTelemetry(code: String, s: VehicleHealthSnapshot?): List<String> {
        if (s == null) return emptyList()
        val out = mutableListOf<String>()
        s.ltftPercent?.let { ltft ->
            if (abs(ltft) >= 10.0) {
                out.add(String.format(Locale.US, "LTFT is %+.1f%% (outside ±10%% nominal) — confirms active fuel-trim compensation.", ltft))
            } else {
                out.add(String.format(Locale.US, "LTFT currently %+.1f%% (healthy range at this load point).", ltft))
            }
        }
        s.stftPercent?.let { stft ->
            if (abs(stft) >= 12.0) {
                out.add(String.format(Locale.US, "STFT is swinging %+.1f%% — ECU actively fighting mixture error right now.", stft))
            }
        }
        s.coolantTempC?.let { ect ->
            if (ect >= 105.0) out.add(String.format(Locale.US, "Coolant is HOT (%.0f°C) — risk of overheat / detonation!", ect))
            else out.add(String.format(Locale.US, "Coolant temp: %.0f°C.", ect))
        }
        s.voltageV?.let { v ->
            if (v < 11.8) out.add(String.format(Locale.US, "System voltage LOW (%.2f V) — weak battery/alternator can trigger false $code / CAN dropouts.", v))
            else if (v > 15.0) out.add(String.format(Locale.US, "System voltage HIGH (%.2f V) — check voltage regulator.", v))
            else out.add(String.format(Locale.US, "Battery/bus voltage healthy: %.2f V.", v))
        }
        return out
    }

    private fun buildDomainKeywords(code: String, text: String): Set<String> {
        val base = text.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in setOf("the", "and", "for", "with", "bank", "high", "low", "circuit", "sensor", "fault", "system", "code") }
            .toMutableSet()
        when {
            code in setOf("P0171", "P0174") -> base.addAll(listOf("fuel", "trim", "stft", "ltft", "maf", "o2", "oxygen", "afr", "lambda", "map", "inject"))
            code.startsWith("P030") -> base.addAll(listOf("misfire", "ignition", "spark", "knock", "timing", "rpm", "engine", "fuel"))
            code in setOf("P0299", "P0234") -> base.addAll(listOf("boost", "turbo", "pressure", "map", "wastegate", "throttle"))
            code.startsWith("P042") || code.startsWith("P043") -> base.addAll(listOf("cat", "catalyst", "o2", "oxygen", "egt", "temp", "lambda"))
            code.startsWith("B00") -> base.addAll(listOf("airbag", "srs", "belt", "seat"))
            code.startsWith("C0") -> base.addAll(listOf("abs", "wheel", "speed", "brake", "vsa", "yaw"))
            code.startsWith("U0") -> base.addAll(listOf("can", "comm", "bus", "volt", "speed", "rpm"))
        }
        return base
    }
}
