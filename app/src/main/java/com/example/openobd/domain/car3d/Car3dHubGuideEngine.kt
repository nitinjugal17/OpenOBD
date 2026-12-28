package com.example.openobd.domain.car3d

import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.FullVehicleScanReport
import com.example.openobd.domain.obd.VehicleDetectionResult

enum class GuideStepState {
    DONE,
    NEXT,
    OPTIONAL,
}

enum class Car3dGuideAction {
    OPEN_SCANNER,
    START_DEMO,
    IDENTIFY_VEHICLE,
    RUN_ONE_CLICK,
    OPEN_DTC_AI,
    OPEN_TPMS,
    START_MIC_MAP,
    OPEN_OIL_CHECK,
    ZOOM_ENGINE,
    OPEN_ECU_LOCKS,
}

data class Car3dGuideStep(
    val number: Int,
    val title: String,
    val instruction: String,
    val state: GuideStepState,
    val ctaLabel: String,
    val action: Car3dGuideAction,
)

enum class InternalLibStatus {
    ACTIVE,
    READY,
    UNMATCHED,
    OFFLINE,
}

data class InternalLibCard(
    val id: String,
    val name: String,
    val subtitle: String,
    val status: InternalLibStatus,
    val badge: String,
    val detail: String,
    val target: Car3dDetailTarget,
    val focusPart: Car3dPartId? = null,
)

enum class AppModuleCategory(val label: String) {
    DIAGNOSTICS("Diagnostics & Libs"),
    POWERTRAIN("Engine & Performance"),
    BODY_SAFETY("Electrical, Body & Road"),
}

data class AppModuleShortcut(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: AppModuleCategory,
    val target: Car3dDetailTarget,
    val badge: String = "",
)

/**
 * Pure-Kotlin guide engine + collective internal library & module hub synthesizer.
 * Powers the persistent "What To Do Next" step guide, per-part 3-step inspection guides,
 * and the unified All-Libs matrix directly inside the 3D Car X-Ray screen.
 */
object Car3dHubGuideEngine {

    /**
     * Generates the live ordered workflow guide tailored to what the user has connected/scanned right now.
     */
    fun buildWorkflowGuide(
        scene: Car3dSceneSnapshot,
        ecuInfo: EcuDeepInfo?,
        fullScanReport: FullVehicleScanReport?,
        detectedVehicle: VehicleDetectionResult,
        oilCatalogMatched: Boolean,
        oneClickDone: Boolean,
    ): List<Car3dGuideStep> {
        val hasEcuId = ecuInfo != null || detectedVehicle.fuelType != DetectedFuelType.UNKNOWN
        val hasScan = fullScanReport != null || oneClickDone
        val hasDtcs = scene.activeDtcCount > 0
        val hasTpms = scene.tpmsActiveCount > 0
        val hasNoise = scene.isNoiseMappingOn || scene.isSimulatingNoise

        val steps = mutableListOf<Car3dGuideStep>()
        var assignedNext = false
        fun pickState(done: Boolean, optional: Boolean = false): GuideStepState = when {
            done -> GuideStepState.DONE
            !assignedNext && !optional -> {
                assignedNext = true
                GuideStepState.NEXT
            }
            optional && !assignedNext -> GuideStepState.OPTIONAL
            else -> if (optional) GuideStepState.OPTIONAL else GuideStepState.OPTIONAL
        }

        steps += Car3dGuideStep(
            number = 1,
            title = "Connect Car or Try Demo",
            instruction = if (scene.isConnected) "Linked (${scene.vehicleTitle}). Live data flowing to the 3D car." else "Plug in an ELM327 / BLE / USB adapter or launch Demo Mode to test every feature.",
            state = pickState(scene.isConnected),
            ctaLabel = if (scene.isConnected) "Linked" else "Try Demo",
            action = if (scene.isConnected) Car3dGuideAction.ZOOM_ENGINE else Car3dGuideAction.START_DEMO,
        )
        steps += Car3dGuideStep(
            number = 2,
            title = "Identify Car, Fuel & Match Libs",
            instruction = if (hasEcuId) "Detected ${detectedVehicle.vehicleTypeLabel} · ${scene.specSourceLabel} · ${detectedVehicle.matchedObdbRepo ?: "OBDb ready"}." else "Read VIN, fuel coding (0151), supported PIDs & auto-match HDS/OBDb/OpenDBC/Caruspex.",
            state = pickState(hasEcuId),
            ctaLabel = "Identify",
            action = Car3dGuideAction.IDENTIFY_VEHICLE,
        )
        steps += Car3dGuideStep(
            number = 3,
            title = "Run 1-Click All-Libs Diagnosis",
            instruction = if (hasScan) "Multi-ECU scan complete (${fullScanReport?.respondingCount ?: 1} module(s) checked)." else "Scan Engine, ABS, TCM, BCM, IPC, Wiring, TPMS & all 4 offline libraries in one tap.",
            state = pickState(hasScan),
            ctaLabel = "1-Click Run",
            action = Car3dGuideAction.RUN_ONE_CLICK,
        )
        steps += Car3dGuideStep(
            number = 4,
            title = if (hasDtcs) "Fix ${scene.activeDtcCount} Active Fault(s)" else "Fault Check Clean",
            instruction = if (hasDtcs) "Tap amber/red pins on the 3D car or open AI Fix for plain-English root cause & repair steps." else "No active DTCs reported. Use ECU & Locks only if clearing verified codes.",
            state = if (hasDtcs) pickState(false) else GuideStepState.DONE,
            ctaLabel = if (hasDtcs) "AI Fix" else "ECU Locks",
            action = if (hasDtcs) Car3dGuideAction.OPEN_DTC_AI else Car3dGuideAction.OPEN_ECU_LOCKS,
        )
        steps += Car3dGuideStep(
            number = 5,
            title = "Pair TPMS & Live Noise Map",
            instruction = if (hasTpms && hasNoise) "Live tire sensors & acoustic mapping active on the 3D wheels." else "Optional: link BLE/JK tire sensors or turn on the microphone for bearing/knock mapping.",
            state = pickState(hasTpms && hasNoise, optional = true),
            ctaLabel = if (!hasTpms) "TPMS" else "Mic Map",
            action = if (!hasTpms) Car3dGuideAction.OPEN_TPMS else Car3dGuideAction.START_MIC_MAP,
        )
        steps += Car3dGuideStep(
            number = 6,
            title = "Zoom Micro-Details & Service",
            instruction = if (oilCatalogMatched) "Pinch past 2.0× on the car to see wire gauges, fuses & PIDs; Oil spec ready." else "Pinch past 2.0× to inspect ECU addresses, AWG gauges, fuses, PIDs & hardware counts.",
            state = pickState(false, optional = true),
            ctaLabel = if (oilCatalogMatched) "Oil Spec" else "Zoom Eng",
            action = if (oilCatalogMatched) Car3dGuideAction.OPEN_OIL_CHECK else Car3dGuideAction.ZOOM_ENGINE,
        )
        return steps
    }

    fun primaryNextStep(steps: List<Car3dGuideStep>): Car3dGuideStep =
        steps.firstOrNull { it.state == GuideStepState.NEXT }
            ?: steps.firstOrNull { it.state != GuideStepState.DONE }
            ?: steps.last()

    /**
     * Builds the 3-step plain-English guide shown on every selected part in the Part inspector.
     */
    fun guideStepsForPart(
        part: Car3dPartState,
        scene: Car3dSceneSnapshot,
        engineSpec: EngineGeometrySpec?,
    ): List<String> = when (part.id) {
        Car3dPartId.ENGINE_BLOCK -> listOf(
            "Check RPM, Load & active misfire codes (${part.relatedDtcs.joinToString().ifBlank { "none" }}).",
            "Open the Pistons cutaway to inspect ${engineSpec?.pistonCount ?: 4} pistons, ${engineSpec?.valveCount ?: 16} valves & cam sync.",
            "Zoom past 2.0× on the 3D car or tap Live Dyno / Ask AI for a full diagnosis.",
        )
        Car3dPartId.INTAKE_TURBO -> listOf(
            if (scene.hasDualIntake) "Dual intake / B1+B2 detected — compare airflow balance across both banks." else "Verify MAF airflow (g/s) & MAP pressure rise smoothly with throttle.",
            "Watch Intake Temp (IAT) against ambient air for heat-soak or clogged filter.",
            "Check P0101/P0299 boost codes or open EGT & Turbo to check compressor ratio.",
        )
        Car3dPartId.COOLING_RADIATOR -> listOf(
            "Confirm IS COOLING state (${scene.isCoolingStatusLabel}) matches coolant temp (ECT).",
            "Fan should step ON around 92°C and cool down smoothly without hitting overheat.",
            "Check Engine Oil Health & coolant hoses if ECT climbs above threshold.",
        )
        Car3dPartId.FUEL_INJECTION -> listOf(
            "Add STFT + LTFT: healthy engines stay within ±10% at idle and cruise.",
            "Inspect ${engineSpec?.injectorCount ?: 4}× ${engineSpec?.injectorTypeLabel ?: "injectors"} if P017x/P020x codes appear.",
            "Run 1-Click Diagnosis to cross-check O2 sensors, rail pressure & trims.",
        )
        Car3dPartId.BATTERY_12V_ALT -> listOf(
            "Engine ON should read 13.2–14.8V (IS CHARGING: ${scene.isChargingStatusLabel}).",
            "Toggle Defog + Headlights + A/C inside Cables tab to test alternator reserve.",
            "Open Battery Tester for resting SOC/SOH, cranking sag & diode ripple checks.",
        )
        Car3dPartId.ECU_POWERTRAIN_ECM -> listOf(
            "Verify VIN, Cal ID, protocol & supported Mode 01 PID count.",
            "Keep DTC Clear Safety Lock ON unless actively resetting repaired faults.",
            "Open ECU & VIN to inspect readiness monitors or clear verified DTCs.",
        )
        Car3dPartId.DOORS_AND_LOCKS -> listOf(
            "Check BCM 0x7A0 status and any B1xxx actuator or door-ajar codes.",
            "Unlock 'ECU Settings Safety Lock' inside ECU Controls before sending BCM commands.",
            "Read-only gateways block remote locks — use physical key fob on those models.",
        )
        Car3dPartId.AC_CLIMATE_UNIT -> listOf(
            "Toggle A/C ON/OFF & Blower Fan Lv 0–4 to verify live load impact in Cables tab.",
            "Listen for compressor clutch squeal or blower hum via the Noise Analyzer.",
            "Inspect cabin filter and refrigerant pressure if IAT is warm and cabin stays hot.",
        )
        Car3dPartId.INTERIOR_LIGHTING -> listOf(
            "Switch Cabin Lights ON/OFF here to match actual dome/footwell draw (~2.2 A).",
            "Watch the roof glow inside Orbit 3D and verify BCM circuit 10A load.",
            "Check door-ajar switches if dome light stays illuminated while driving.",
        )
        Car3dPartId.MULTIMEDIA_AUDIO -> listOf(
            "Toggle Media ON/OFF to account for head unit, amp & navigation power draw (~3.4 A).",
            "Check U01xx/B1Axx codes if steering-wheel buttons or Bluetooth drop out.",
            "Verify ACC 12V fuse (15A) on the Cables schematic if screen fails to boot.",
        )
        Car3dPartId.EXHAUST_CAT_DPF -> listOf(
            "Check EGT heat curve & DPF soot % (on Diesel) for safe regen conditions.",
            "Watch for P0420 (cat efficiency) or P2002/P2463 (DPF blockage) codes.",
            "Open EGT & Turbo or DPF Monitor for live regeneration tracking.",
        )
        Car3dPartId.WHEEL_FL, Car3dPartId.WHEEL_FR, Car3dPartId.WHEEL_RL, Car3dPartId.WHEEL_RR, Car3dPartId.WHEEL_SPARE -> listOf(
            "Compare cold PSI across all 4 tires (+ spare) and watch for fast-leak alerts.",
            "Turn on Live Noise Map to spot wheel-bearing hum or brake-pad squeal.",
            "Tap TPMS Tires to pair BLE / JK Smart Tyre sensors or check wheel C00xx codes.",
        )
        Car3dPartId.SRS_AIRBAG -> listOf(
            "CRITICAL SAFETY: Never probe yellow airbag/SRS connectors with a multimeter.",
            "Run Full ECU Scan to check SRS/RCM (0x7E3 / 0x7B0 / 0x760) for B00xx/B1xxx/U0151 codes.",
            "Disconnect 12V battery & wait 10 min before servicing clockspring or seat pretensioners.",
        )
        Car3dPartId.EXTERIOR_LIGHTING_LCM -> listOf(
            "Toggle Headlights/DRL inside Cables tab to match live lighting amp draw (~8.5 A).",
            "Check BCM/LCM (0x7A0 / 0x7C4) for B14xx/B16xx/B25xx lamp open/short faults.",
            "Verify brake lights, turn signals, fog lamps & auto-leveling visually after repair.",
        )
        Car3dPartId.OBC_CHARGER_DCDC -> listOf(
            "On EV/PHEV/HEV cars, check DC-DC 12V bus stays 13.2–14.8V while driving or charging.",
            "On pure ICE cars, OBC/DC-DC is N/A — monitor the 12V Battery & Alternator instead.",
            "Check P0Axx/P0Dxx charger/isolation DTCs before touching any orange HV cabling.",
        )
        Car3dPartId.GATEWAY_CAN_GW -> listOf(
            "Confirm adapter protocol, bus voltage (Pin 16) & harness voltage drop (<0.45 V).",
            "Check U01xx lost-communication codes if any ECU reports NO RESP during Full Scan.",
            "Open Terminal / Flash for raw CAN / UDS frames or OpenDBC bus fingerprinting.",
        )
        else -> listOf(
            "Review live readings and health badge (${part.health.label} · ${part.basis.badge}).",
            "Zoom past 2.0× on Orbit 3D for ECU address, wire gauge & fuse rating.",
            "Tap ${part.actionTarget.label} or Ask AI for targeted diagnostic steps.",
        )
    }

    /**
     * Builds the collective status cards for ALL internal offline libraries & diagnostic engines.
     */
    fun buildLibraryCards(
        scene: Car3dSceneSnapshot,
        ecuInfo: EcuDeepInfo?,
        detectedVehicle: VehicleDetectionResult,
        fullScanReport: FullVehicleScanReport?,
        oilCatalogSpecLabel: String,
        wiringMatched: Boolean,
        oneClickSummary: String?,
        caruspexEngineText: String,
    ): List<InternalLibCard> {
        val pidCount = ecuInfo?.supportedMode01Pids?.size ?: 0
        return listOf(
            InternalLibCard(
                id = "one_click",
                name = "1-Click All-Libs Check",
                subtitle = "14-stage master diagnosis",
                status = if (oneClickSummary != null) InternalLibStatus.ACTIVE else if (scene.isConnected) InternalLibStatus.READY else InternalLibStatus.OFFLINE,
                badge = if (oneClickSummary != null) "DONE" else "RUN ALL",
                detail = oneClickSummary ?: "Combines OBD, HDS, OBDb, OpenDBC, Caruspex, Wiring & TPMS in one scan.",
                target = Car3dDetailTarget.ONE_CLICK,
                focusPart = Car3dPartId.ENGINE_BLOCK,
            ),
            InternalLibCard(
                id = "hds",
                name = "Honda HDS 36K Suite",
                subtitle = "Full OEM Honda/Acura systems",
                status = if (detectedVehicle.isHondaPlatform) InternalLibStatus.ACTIVE else InternalLibStatus.READY,
                badge = if (detectedVehicle.isHondaPlatform) "MATCHED" else "OFFLINE DB",
                detail = if (detectedVehicle.isHondaPlatform) "Honda/Acura platform detected — CANFI, CANAT, CANABS, CANSRS ready." else "36,000+ offline Honda/Acura diagnostic checks & fault descriptions.",
                target = Car3dDetailTarget.HONDA_HDS,
                focusPart = Car3dPartId.ECU_POWERTRAIN_ECM,
            ),
            InternalLibCard(
                id = "obdb",
                name = "OBDb Signal Catalog",
                subtitle = "Model-specific Mode 22/PIDs",
                status = if (!detectedVehicle.matchedObdbRepo.isNullOrBlank()) InternalLibStatus.ACTIVE else InternalLibStatus.READY,
                badge = if (!detectedVehicle.matchedObdbRepo.isNullOrBlank()) "MATCHED" else "READY",
                detail = detectedVehicle.matchedObdbRepo?.let { "Matched repo: $it (GitHub syncable offline cache)." } ?: "Browse & sync vehicle-specific OBDb PID packs offline.",
                target = Car3dDetailTarget.OBDB_BROWSER,
                focusPart = Car3dPartId.FUEL_INJECTION,
            ),
            InternalLibCard(
                id = "opendbc",
                name = "OpenDBC (commaai)",
                subtitle = "Raw CAN frame decoding maps",
                status = if (!detectedVehicle.matchedDbcName.isNullOrBlank()) InternalLibStatus.ACTIVE else InternalLibStatus.READY,
                badge = if (!detectedVehicle.matchedDbcName.isNullOrBlank()) "LINKED" else "READY",
                detail = detectedVehicle.matchedDbcName?.let { "$it · ${detectedVehicle.dbcMatchSource ?: "Model match"}" } ?: "Steering, wheel speed, radar & body bus DBCs + auto CAN fingerprinting.",
                target = Car3dDetailTarget.OPENDBC,
                focusPart = Car3dPartId.EPS_STEERING,
            ),
            InternalLibCard(
                id = "caruspex",
                name = "Caruspex Hub (8,751 Cars)",
                subtitle = "VIN, recalls, sockets & DTCs",
                status = if (!detectedVehicle.matchedCaruspexGen.isNullOrBlank()) InternalLibStatus.ACTIVE else InternalLibStatus.READY,
                badge = if (!detectedVehicle.matchedCaruspexGen.isNullOrBlank()) "MATCHED" else "OFFLINE DB",
                detail = detectedVehicle.matchedCaruspexGen?.let { "$it${if (caruspexEngineText.isNotBlank()) " · $caruspexEngineText" else ""}" } ?: "16,121 DTCs, 85 recall brands, OBD socket locations & service guides.",
                target = Car3dDetailTarget.CARUSPEX,
                focusPart = Car3dPartId.INSTRUMENT_CLUSTER_ADAS,
            ),
            InternalLibCard(
                id = "dtc_ai",
                name = "AI + Local DTC Analyzer",
                subtitle = "Motorsport plain-English fixes",
                status = if (scene.activeDtcCount > 0) InternalLibStatus.ACTIVE else InternalLibStatus.READY,
                badge = if (scene.activeDtcCount > 0) "${scene.activeDtcCount} FAULT" else "READY",
                detail = if (scene.activeDtcCount > 0) "Explain active codes with exact fixes (works online & offline)." else "Offline DTC root-cause lookup + external AI handoff.",
                target = Car3dDetailTarget.DTC_ANALYZER,
                focusPart = Car3dPartId.ECU_POWERTRAIN_ECM,
            ),
            InternalLibCard(
                id = "oil_catalog",
                name = "OEM Oil & Service Spec",
                subtitle = "Year-matched viscosity & sump",
                status = if (oilCatalogSpecLabel.isNotBlank()) InternalLibStatus.ACTIVE else InternalLibStatus.READY,
                badge = if (oilCatalogSpecLabel.isNotBlank()) "MATCHED" else "CATALOG",
                detail = oilCatalogSpecLabel.ifBlank { "Search 70+ Indian, Asian, Euro & US oil specs & intervals." },
                target = Car3dDetailTarget.OIL_CHECK,
                focusPart = Car3dPartId.COOLING_RADIATOR,
            ),
            InternalLibCard(
                id = "wiring",
                name = "Wiring & Pinout Maps",
                subtitle = "Harnesses, fuses & grounds",
                status = if (wiringMatched) InternalLibStatus.ACTIVE else InternalLibStatus.READY,
                badge = if (wiringMatched) "LOADED" else "READY",
                detail = "Cross-referenced circuit schematics paired with live Cables amps/ΔV.",
                target = Car3dDetailTarget.WIRING,
                focusPart = Car3dPartId.BATTERY_12V_ALT,
            ),
            InternalLibCard(
                id = "mech_obdium",
                name = "Open-Mech + OBDium",
                subtitle = "4,730 DTCs · 127 GME PIDs · Replay",
                status = InternalLibStatus.READY,
                badge = "51 KB DB",
                detail = "MIT open-mechanic severity/category + GPL-3.0 OBDium DTCs, Mode-01 refs & recorded replay frames.",
                target = Car3dDetailTarget.MECH_OBDIUM,
                focusPart = Car3dPartId.ECU_POWERTRAIN_ECM,
            ),
            InternalLibCard(
                id = "vpic_guides",
                name = "NHTSA vPIC & Guides",
                subtitle = "Free Gov VIN API + iFixit 2.0",
                status = InternalLibStatus.READY,
                badge = "NO KEY",
                detail = "17-digit VIN, WMI, plant/engine specs (offline cache + local SQLite) & step-by-step repair guides.",
                target = Car3dDetailTarget.VPIC_REPAIR,
                focusPart = Car3dPartId.ECU_POWERTRAIN_ECM,
            ),
            InternalLibCard(
                id = "connectors_hub",
                name = "Collated Vehicle Report",
                subtitle = "Wal33D · gor3a · MeterApp · Caruspex · OBDb",
                status = InternalLibStatus.READY,
                badge = "1.2 MB DB",
                detail = "18,655 OEM DTCs (33 brands), 31,520 engine/weight specs & 228,513 global model-year entries collated with live OBD.",
                target = Car3dDetailTarget.CONNECTOR_REPORT,
                focusPart = Car3dPartId.ENGINE_BLOCK,
            ),
            InternalLibCard(
                id = "obdex_master",
                name = "OBDex + Master Manual",
                subtitle = "9,533 CC0 DTCs · 132 PIDs · 17-Lib Report",
                status = InternalLibStatus.READY,
                badge = "CC0 + DIY",
                detail = "Regressive multi-trip report, live Mode-01 range check, 3D hardware fault mapping & exportable DIY Repair Manual.",
                target = Car3dDetailTarget.MASTER_REPORT,
                focusPart = Car3dPartId.ECU_POWERTRAIN_ECM,
            ),
            InternalLibCard(
                id = "all_libs_hub",
                name = "All-Libs Hub & Cleanup",
                subtitle = "Select & Run 18 Libs · Safe Cleanup · Help",
                status = InternalLibStatus.READY,
                badge = "ALL-18",
                detail = "Runs every selected library for the detected vehicle, collates DTC consensus, gates cleanup safely & guides next steps.",
                target = Car3dDetailTarget.ALL_LIBS_HUB,
                focusPart = Car3dPartId.ECU_POWERTRAIN_ECM,
            ),
            InternalLibCard(
                id = "obd_scan",
                name = "Live OBD / Multi-ECU",
                subtitle = if (pidCount > 0) "$pidCount Mode 01 PIDs supported" else "CAN 11/29-bit · K-Line · J1850",
                status = if (scene.isConnected) InternalLibStatus.ACTIVE else InternalLibStatus.OFFLINE,
                badge = if (scene.isConnected) (fullScanReport?.let { "${it.respondingCount} ECUs" } ?: "LIVE") else "OFFLINE",
                detail = if (scene.isConnected) "Protocol: ${ecuInfo?.protocolName ?: "AUTO"} · Tap to run full module sweep." else "Connect adapter or start Demo Mode for live polling.",
                target = Car3dDetailTarget.FULL_SCAN,
                focusPart = Car3dPartId.ABS_ESP_MODULE,
            ),
        )
    }

    val ALL_APP_MODULES: List<AppModuleShortcut> = listOf(
        // Diagnostics & Libs
        AppModuleShortcut("m_oneclick", "1-Click Check", "14-stage full suite", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.ONE_CLICK, "ALL"),
        AppModuleShortcut("m_scan", "Full ECU Scan", "Engine/ABS/BCM/IPC", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.FULL_SCAN, "UDS"),
        AppModuleShortcut("m_dtc", "AI DTC Fix", "Plain-English repair", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.DTC_ANALYZER, "AI"),
        AppModuleShortcut("m_sensors", "All Sensors", "Every PID & raw DID", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.ALL_SENSORS, "PID"),
        AppModuleShortcut("m_ecu", "ECU & Locks", "VIN, monitors & clear", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.ECU_CONTROLS, "LOCK"),
        AppModuleShortcut("m_v360", "Vehicle 360°", "All-lib dossier", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.VEHICLE_360, "360°"),
        AppModuleShortcut("m_term", "Terminal / Flash", "AT/UDS raw console", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.TERMINAL, "CLI"),
        // Engine & Performance
        AppModuleShortcut("m_dyno", "Live Dyno", "WHP & torque sweep", AppModuleCategory.POWERTRAIN, Car3dDetailTarget.DYNO, "HP"),
        AppModuleShortcut("m_egt", "EGT & Turbo", "Boost & turbine eff.", AppModuleCategory.POWERTRAIN, Car3dDetailTarget.EGT, "°C"),
        AppModuleShortcut("m_dpf", "DPF Monitor", "Soot & regen guide", AppModuleCategory.POWERTRAIN, Car3dDetailTarget.DPF, "SOOT"),
        AppModuleShortcut("m_gforce", "G-Force / G-G", "Corner & brake G", AppModuleCategory.POWERTRAIN, Car3dDetailTarget.G_FORCE, "G"),
        AppModuleShortcut("m_oil", "Oil Health", "Capacity & grade", AppModuleCategory.POWERTRAIN, Car3dDetailTarget.OIL_CHECK, "OIL"),
        AppModuleShortcut("m_wall", "1-Page Wall", "All vitals together", AppModuleCategory.POWERTRAIN, Car3dDetailTarget.PERF_WALL, "WALL"),
        // Electrical, Body & Road
        AppModuleShortcut("m_batt", "Battery Tester", "SOC/SOH/crank/ripple", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.BATTERY, "12V"),
        AppModuleShortcut("m_tpms", "TPMS Tires", "BLE/JK pressures", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.TPMS, "PSI"),
        AppModuleShortcut("m_wire", "Wiring Maps", "Fuses & circuits", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.WIRING, "MAP"),
        AppModuleShortcut("m_noise", "Noise Analyzer", "FFT bearing/knock", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.ACOUSTICS, "dB"),
        AppModuleShortcut("m_cam", "Part Scanner", "CameraX part ID", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.PART_CAMERA, "CAM"),
        AppModuleShortcut("m_pace", "Pace Guard", "GPS limits & tolls", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.PACE_GUARD, "GPS"),
        AppModuleShortcut("m_fog", "Fog Vision GPU", "Live dehaze & lanes", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.FOG_VISION, "GPU"),
        AppModuleShortcut("m_aa", "Android Auto HU", "Crankshaft projection", AppModuleCategory.BODY_SAFETY, Car3dDetailTarget.ANDROID_AUTO, "AA"),
        AppModuleShortcut("m_mo", "Open-Mech+OBDium", "4,730 DTCs & GME PIDs", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.MECH_OBDIUM, "OM"),
        AppModuleShortcut("m_vpic", "vPIC & Guides", "VIN API + repair steps", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.VPIC_REPAIR, "VIN"),
        AppModuleShortcut("m_collated", "Collated Report", "Wal33D+gor3a+MeterApp", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.CONNECTOR_REPORT, "3LIB"),
        AppModuleShortcut("m_master", "Master & Manual", "OBDex + 17-Lib DIY", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.MASTER_REPORT, "DOC"),
        AppModuleShortcut("m_all_libs", "All-Libs Hub", "18 libs, cleanup & help", AppModuleCategory.DIAGNOSTICS, Car3dDetailTarget.ALL_LIBS_HUB, "18"),
    )
}
