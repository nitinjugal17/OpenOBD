package com.example.openobd.domain.wiring

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcRecord
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure-Kotlin electrical wiring & bus diagnostics engine combining live OBD-II
 * telemetry (voltage, RPM charging curve, protocol init, sensor/network DTCs)
 * with user-recorded multimeter (DMM) resistance/voltage measurements.
 */
object WiringDiagnosticsEngine {

    val SAE_J1962_PINS: List<ObdPinDefinition> = listOf(
        ObdPinDefinition(1, "OEM", "Vendor Option", "OEM", "Manufacturer specific", "0–12V (varies)", "OEM single-wire CAN, ignition sense, or ABS diag line (GM/BMW/Ford)."),
        ObdPinDefinition(2, "J1850+", "SAE J1850 Bus+", "J1850", "Violet / Orange", "0–5V / 0–7V pulse", "VPW (GM) or PWM+ (Ford) legacy OBD-II data bus."),
        ObdPinDefinition(3, "OEM", "Vendor Option", "OEM", "Manufacturer specific", "0–12V (varies)", "Often MS-CAN H (Ford) or chassis diagnostics."),
        ObdPinDefinition(4, "CGND", "Chassis Ground", "GROUND", "Black", "< 0.1 Ω to batt (−)", "Direct vehicle chassis earth. Poor ground causes erratic comms & resets."),
        ObdPinDefinition(5, "SGND", "Signal Ground", "GROUND", "Black / White", "< 0.1 Ω to batt (−)", "Quiet ECU reference ground for OBD-II signal return."),
        ObdPinDefinition(6, "CAN-H", "CAN High (ISO 15765)", "CAN-HS", "Yellow / Green", "2.5V idle · ~3.5V active · 60 Ω to Pin 14", "High-speed 500 kbps powertrain CAN positive differential line."),
        ObdPinDefinition(7, "K-LINE", "ISO 9141 / KWP K-Line", "K-LINE", "Blue / Gray", "~12V idle pull-up", "Single-wire bidirectional diagnostic line on pre-2008 & Euro/Asia ECUs."),
        ObdPinDefinition(8, "OEM", "Vendor Option", "OEM", "Manufacturer specific", "0–12V (varies)", "Manufacturer specific (often ignition-on +12V on BMW/Nissan)."),
        ObdPinDefinition(9, "OEM", "Vendor Option", "OEM", "Manufacturer specific", "0–12V (varies)", "Manufacturer specific (tach / OEM diag bus)."),
        ObdPinDefinition(10, "J1850−", "SAE J1850 Bus−", "J1850", "Pink / White", "0–5V complementary", "PWM− return line for Ford legacy J1850."),
        ObdPinDefinition(11, "OEM", "Vendor Option", "OEM", "Manufacturer specific", "0–12V (varies)", "Often MS-CAN L (Ford) or OEM body line."),
        ObdPinDefinition(12, "OEM", "Vendor Option", "OEM", "Manufacturer specific", "0–12V (varies)", "Manufacturer specific."),
        ObdPinDefinition(13, "OEM", "Vendor Option", "OEM", "Manufacturer specific", "0–12V (varies)", "Manufacturer specific."),
        ObdPinDefinition(14, "CAN-L", "CAN Low (ISO 15765)", "CAN-HS", "Green / White", "2.5V idle · ~1.5V active · 60 Ω to Pin 6", "High-speed 500 kbps powertrain CAN negative differential line."),
        ObdPinDefinition(15, "L-LINE", "ISO 9141 / KWP L-Line", "K-LINE", "Light Blue", "12V idle pull-up", "Optional unidirectional init line for legacy ISO 9141-2 / KWP2000."),
        ObdPinDefinition(16, "B+12V", "Constant Battery +12V", "POWER", "Red", "12.2–12.8V off · 13.4–14.8V running", "Fused unswitched battery feed (usually 5–15A CIG/OBD fuse)."),
    )

    fun defaultDmmSteps(savedValues: Map<String, Double> = emptyMap()): List<DmmCheckStep> = listOf(
        DmmCheckStep(
            id = "dlc_batt_v",
            title = "DLC Constant Power",
            probePoints = "Pin 16 (+) to Pin 4 (−)",
            modeLabel = "DC Volts",
            unit = "V",
            minPass = 12.2,
            maxPass = 14.8,
            warnMargin = 0.5,
            keyHint = "Key OFF or ON",
            measuredValue = savedValues["dlc_batt_v"],
        ),
        DmmCheckStep(
            id = "can_term_ohm",
            title = "CAN Termination Resistance",
            probePoints = "Pin 6 to Pin 14",
            modeLabel = "Ohms (Ω)",
            unit = "Ω",
            minPass = 55.0,
            maxPass = 65.0,
            warnMargin = 15.0,
            keyHint = "Key OFF · wait 2 min",
            measuredValue = savedValues["can_term_ohm"],
        ),
        DmmCheckStep(
            id = "cgnd_ohm",
            title = "Chassis Ground Continuity",
            probePoints = "Pin 4 to Battery (−)",
            modeLabel = "Ohms (Ω)",
            unit = "Ω",
            minPass = 0.0,
            maxPass = 0.25,
            warnMargin = 0.5,
            keyHint = "Key OFF",
            measuredValue = savedValues["cgnd_ohm"],
        ),
        DmmCheckStep(
            id = "sgnd_ohm",
            title = "Signal Ground Continuity",
            probePoints = "Pin 5 to Battery (−)",
            modeLabel = "Ohms (Ω)",
            unit = "Ω",
            minPass = 0.0,
            maxPass = 0.35,
            warnMargin = 0.6,
            keyHint = "Key OFF",
            measuredValue = savedValues["sgnd_ohm"],
        ),
        DmmCheckStep(
            id = "can_h_v",
            title = "CAN-H Recessive / Bias Voltage",
            probePoints = "Pin 6 (+) to Pin 5 (−)",
            modeLabel = "DC Volts",
            unit = "V",
            minPass = 2.4,
            maxPass = 3.2,
            warnMargin = 0.4,
            keyHint = "Key ON",
            measuredValue = savedValues["can_h_v"],
        ),
        DmmCheckStep(
            id = "can_l_v",
            title = "CAN-L Recessive / Bias Voltage",
            probePoints = "Pin 14 (+) to Pin 5 (−)",
            modeLabel = "DC Volts",
            unit = "V",
            minPass = 1.8,
            maxPass = 2.6,
            warnMargin = 0.4,
            keyHint = "Key ON",
            measuredValue = savedValues["can_l_v"],
        ),
    )

    fun analyze(
        snapshot: VehicleHealthSnapshot?,
        isConnected: Boolean,
        protocolName: String?,
        dtcs: List<DtcRecord>,
        vehicleProfile: VehicleProfile,
        savedDmmValues: Map<String, Double> = emptyMap(),
    ): WiringCheckReport {
        val codes = dtcs.map { it.code.uppercase(Locale.US) }.distinct()
        val uCodes = codes.filter { it.startsWith("U") }
        val powerDtcs = codes.filter { it in setOf("P0560", "P0561", "P0562", "P0563", "P0685", "P0686", "P0687") }
        val sensorRefDtcs = codes.filter { it.startsWith("P064") || it.startsWith("P065") || it.startsWith("P069") }
        val sensorCircuitDtcs = codes.filter {
            Regex("^P01[0-9A-F]{2}$").matches(it) &&
                it !in setOf("P0128", "P0171", "P0172", "P0174", "P0175")
        }
        val injectorDtcs = codes.filter {
            Regex("^P02[0-9A-F]{2}$").matches(it) &&
                it !in setOf("P0217", "P0218", "P0219", "P0299")
        }
        val ignitionDtcs = codes.filter { Regex("^P035[0-9]$").matches(it) || it.startsWith("P030") }
        val bodyDtcs = codes.filter { it.startsWith("B") }
        val chassisDtcs = codes.filter { it.startsWith("C") }

        val dmmSteps = defaultDmmSteps(savedDmmValues)
        val dmmById = dmmSteps.associateBy { it.id }

        val proto = protocolName?.uppercase(Locale.US).orEmpty()
        val isCan = proto.contains("CAN") || proto.contains("15765") || proto.isBlank()
        val isKline = proto.contains("9141") || proto.contains("14230") || proto.contains("KWP")
        val isJ1850 = proto.contains("1850") || proto.contains("VPW") || proto.contains("PWM")

        val voltage = snapshot?.voltageV
        val rpm = snapshot?.rpm ?: 0.0

        // 1. Pin 16 (+12V Constant Feed)
        val pin16DmmStatus = dmmById["dlc_batt_v"]?.evaluate() ?: WireCheckStatus.UNKNOWN
        val powerStatus = when {
            voltage != null && (voltage < 11.6 || voltage > 15.2) -> WireCheckStatus.FAULT
            pin16DmmStatus == WireCheckStatus.FAULT -> WireCheckStatus.FAULT
            voltage != null && (voltage < 12.1 || voltage > 14.9) -> WireCheckStatus.WARN
            powerDtcs.isNotEmpty() -> WireCheckStatus.WARN
            pin16DmmStatus == WireCheckStatus.WARN -> WireCheckStatus.WARN
            voltage != null || pin16DmmStatus == WireCheckStatus.PASS -> WireCheckStatus.PASS
            else -> WireCheckStatus.UNKNOWN
        }
        val powerMeasured = voltage?.let { String.format(Locale.US, "%.2f V", it) }
            ?: dmmById["dlc_batt_v"]?.measuredValue?.let { String.format(Locale.US, "%.2f V (DMM)", it) }
            ?: "No reading"

        // 2. Charging / Alternator sense & B+ cable
        val chargingStatus = when {
            voltage == null -> WireCheckStatus.UNKNOWN
            rpm > 650.0 && (voltage < 13.0 || voltage > 15.1) -> WireCheckStatus.FAULT
            rpm > 650.0 && (voltage < 13.4 || voltage > 14.8) -> WireCheckStatus.WARN
            rpm > 650.0 -> WireCheckStatus.PASS
            voltage >= 12.2 -> WireCheckStatus.PASS
            voltage >= 11.8 -> WireCheckStatus.WARN
            else -> WireCheckStatus.FAULT
        }

        // 3. Grounds (Pin 4 & 5)
        val cgndDmm = dmmById["cgnd_ohm"]?.evaluate() ?: WireCheckStatus.UNKNOWN
        val sgndDmm = dmmById["sgnd_ohm"]?.evaluate() ?: WireCheckStatus.UNKNOWN
        val groundStatus = worstOf(
            cgndDmm,
            sgndDmm,
            when {
                powerDtcs.any { it == "P0562" || it == "P0685" } -> WireCheckStatus.WARN
                uCodes.size >= 3 -> WireCheckStatus.WARN
                isConnected && voltage != null && voltage >= 12.0 -> WireCheckStatus.PASS
                else -> WireCheckStatus.UNKNOWN
            },
        )

        // 4. CAN Bus (Pins 6 & 14)
        val canTermDmm = dmmById["can_term_ohm"]?.evaluate() ?: WireCheckStatus.UNKNOWN
        val canHDmm = dmmById["can_h_v"]?.evaluate() ?: WireCheckStatus.UNKNOWN
        val canLDmm = dmmById["can_l_v"]?.evaluate() ?: WireCheckStatus.UNKNOWN
        val canStatus = worstOf(
            canTermDmm,
            canHDmm,
            canLDmm,
            when {
                uCodes.any { it.startsWith("U00") || it.startsWith("U01") } -> WireCheckStatus.FAULT
                uCodes.isNotEmpty() -> WireCheckStatus.WARN
                isConnected && isCan -> WireCheckStatus.PASS
                else -> WireCheckStatus.UNKNOWN
            },
        )

        // 5. Legacy K-Line / J1850
        val klineStatus = when {
            isConnected && isKline && uCodes.isNotEmpty() -> WireCheckStatus.WARN
            isConnected && isKline -> WireCheckStatus.PASS
            else -> WireCheckStatus.UNKNOWN
        }
        val j1850Status = when {
            isConnected && isJ1850 && uCodes.isNotEmpty() -> WireCheckStatus.WARN
            isConnected && isJ1850 -> WireCheckStatus.PASS
            else -> WireCheckStatus.UNKNOWN
        }

        // 6. Sensor 5V Reference & Harness Circuits
        val sensorStatus = when {
            sensorRefDtcs.isNotEmpty() -> WireCheckStatus.FAULT
            sensorCircuitDtcs.isNotEmpty() -> WireCheckStatus.WARN
            isConnected -> WireCheckStatus.PASS
            else -> WireCheckStatus.UNKNOWN
        }

        // 7. Injector & Ignition Coil Harnesses
        val injectorStatus = if (injectorDtcs.isNotEmpty()) WireCheckStatus.FAULT else if (isConnected) WireCheckStatus.PASS else WireCheckStatus.UNKNOWN
        val ignitionStatus = when {
            ignitionDtcs.any { it.startsWith("P035") } -> WireCheckStatus.FAULT
            ignitionDtcs.isNotEmpty() -> WireCheckStatus.WARN
            isConnected -> WireCheckStatus.PASS
            else -> WireCheckStatus.UNKNOWN
        }

        // 8. Body / Chassis Harnesses
        val bodyStatus = if (bodyDtcs.isNotEmpty()) WireCheckStatus.WARN else if (isConnected) WireCheckStatus.PASS else WireCheckStatus.UNKNOWN
        val chassisStatus = if (chassisDtcs.isNotEmpty()) WireCheckStatus.WARN else if (isConnected) WireCheckStatus.PASS else WireCheckStatus.UNKNOWN

        val circuitChecks = listOf(
            CircuitFaultCheck(
                id = "power_bplus",
                title = "DLC Constant +12V (Pin 16)",
                circuitTag = WiringCircuitTag.DLC,
                status = powerStatus,
                measuredText = powerMeasured,
                expectedText = "12.2–12.8V off · 13.4–14.8V run",
                diagnosisHint = when (powerStatus) {
                    WireCheckStatus.FAULT -> "Check CIG/OBD fuse, battery terminals, and Pin 16 harness voltage drop."
                    WireCheckStatus.WARN -> "Low/marginal feed voltage — inspect battery charge and corroded fuse blades."
                    WireCheckStatus.PASS -> "Supply rail is within healthy spec."
                    WireCheckStatus.UNKNOWN -> "Connect OBD adapter or enter DMM voltage reading."
                },
                relatedPins = listOf(16, 4),
                relatedDtcs = powerDtcs,
            ),
            CircuitFaultCheck(
                id = "charging_loop",
                title = "Alternator & Charging Harness",
                circuitTag = WiringCircuitTag.CHARGING,
                status = chargingStatus,
                measuredText = if (voltage != null) String.format(Locale.US, "%.2f V @ %.0f rpm", voltage, rpm) else "No reading",
                expectedText = "13.4–14.8V @ >650 rpm",
                diagnosisHint = when (chargingStatus) {
                    WireCheckStatus.FAULT -> "Test alternator B+ cable drop, drive belt, and voltage regulator sense wire."
                    WireCheckStatus.WARN -> "Borderline charging voltage — verify ground straps and accessory load."
                    WireCheckStatus.PASS -> "Charging system regulating cleanly."
                    WireCheckStatus.UNKNOWN -> "Start engine or connect OBD to check live alternator output."
                },
                relatedPins = listOf(16),
                relatedDtcs = powerDtcs,
            ),
            CircuitFaultCheck(
                id = "ground_bus",
                title = "Chassis & Signal Grounds (Pins 4 & 5)",
                circuitTag = WiringCircuitTag.GROUND,
                status = groundStatus,
                measuredText = when {
                    dmmById["cgnd_ohm"]?.measuredValue != null ->
                        String.format(Locale.US, "CGND %.2f Ω", dmmById["cgnd_ohm"]?.measuredValue ?: 0.0)
                    uCodes.size >= 3 -> "${uCodes.size} network DTCs"
                    isConnected -> "Active comms OK"
                    else -> "Untested"
                },
                expectedText = "< 0.25 Ω to battery (−)",
                diagnosisHint = when (groundStatus) {
                    WireCheckStatus.FAULT -> "High ground resistance! Clean engine block strap & dash earth stud."
                    WireCheckStatus.WARN -> "Check Pin 4/5 crimp, loose earth lug, and shared ECU ground splice."
                    WireCheckStatus.PASS -> "Ground reference looks solid."
                    WireCheckStatus.UNKNOWN -> "Measure ohms between Pins 4/5 and battery negative with key OFF."
                },
                relatedPins = listOf(4, 5),
                relatedDtcs = powerDtcs + uCodes.take(3),
            ),
            CircuitFaultCheck(
                id = "can_hs_bus",
                title = "High-Speed CAN Bus (Pins 6 & 14)",
                circuitTag = WiringCircuitTag.CAN_BUS,
                status = canStatus,
                measuredText = when {
                    dmmById["can_term_ohm"]?.measuredValue != null ->
                        String.format(Locale.US, "%.0f Ω term", dmmById["can_term_ohm"]?.measuredValue ?: 0.0)
                    uCodes.isNotEmpty() -> "${uCodes.size} U-code(s)"
                    isConnected && isCan -> "Bus active"
                    else -> "No CAN check yet"
                },
                expectedText = "60 Ω ±5 Ω · H~2.7V / L~2.3V",
                diagnosisHint = when (canStatus) {
                    WireCheckStatus.FAULT -> "Open/shorted CAN pair or dead terminating module (120 Ω = open branch, <45 Ω = short)."
                    WireCheckStatus.WARN -> "Check connector corrosion, twisted-pair splices, and intermittent module power."
                    WireCheckStatus.PASS -> "Differential CAN-HS bus communicating cleanly."
                    WireCheckStatus.UNKNOWN -> "Measure Pin 6–14 resistance with key OFF & battery settled."
                },
                relatedPins = listOf(6, 14),
                relatedDtcs = uCodes,
            ),
            CircuitFaultCheck(
                id = "sensor_ref_5v",
                title = "ECU 5V Reference & Sensor Loom",
                circuitTag = WiringCircuitTag.ENGINE,
                status = sensorStatus,
                measuredText = if (sensorRefDtcs.isNotEmpty()) "${sensorRefDtcs.size} ref DTC" else if (sensorCircuitDtcs.isNotEmpty()) "${sensorCircuitDtcs.size} sensor DTC" else if (isConnected) "OK" else "Pending",
                expectedText = "4.85–5.15V regulated rail",
                diagnosisHint = when (sensorStatus) {
                    WireCheckStatus.FAULT -> "Unplug MAF/MAP/TPS sensors one by one to isolate a shorted 5V rail."
                    WireCheckStatus.WARN -> "Inspect affected sensor pigtail for oil ingress, chafing, or back-probing damage."
                    WireCheckStatus.PASS -> "No 5V reference or sensor circuit DTCs reported."
                    WireCheckStatus.UNKNOWN -> "Connect OBD to scan P01xx / P064x sensor rail faults."
                },
                relatedDtcs = sensorRefDtcs + sensorCircuitDtcs,
            ),
            CircuitFaultCheck(
                id = "ignition_injectors",
                title = "Ignition Coil & Injector Harness",
                circuitTag = WiringCircuitTag.IGNITION,
                status = worstOf(injectorStatus, ignitionStatus),
                measuredText = when {
                    (injectorDtcs + ignitionDtcs).isNotEmpty() -> "${(injectorDtcs + ignitionDtcs).size} DTC(s)"
                    isConnected -> "No circuit DTCs"
                    else -> "Pending"
                },
                expectedText = "Balanced coil/injector impedance",
                diagnosisHint = when {
                    injectorDtcs.isNotEmpty() -> "Inspect injector driver fuse, harness plug, and coil resistance."
                    ignitionDtcs.any { it.startsWith("P035") } -> "Primary/secondary coil circuit fault — swap coil to test harness vs coil."
                    ignitionDtcs.isNotEmpty() -> "Misfire detected — check coil boot tracking, spark gap, and loom ground."
                    else -> "No injector or coil wiring faults flagged."
                },
                relatedDtcs = injectorDtcs + ignitionDtcs,
            ),
        )

        val pinStates = SAE_J1962_PINS.map { def ->
            val (status, note, rel) = when (def.number) {
                16 -> Triple(powerStatus, powerMeasured, powerDtcs)
                4 -> Triple(worstOf(cgndDmm, groundStatus), dmmById["cgnd_ohm"]?.measuredValue?.let { String.format(Locale.US, "%.2f Ω", it) } ?: "Chassis earth", powerDtcs)
                5 -> Triple(worstOf(sgndDmm, groundStatus), dmmById["sgnd_ohm"]?.measuredValue?.let { String.format(Locale.US, "%.2f Ω", it) } ?: "ECU signal earth", powerDtcs)
                6 -> Triple(worstOf(canTermDmm, canHDmm, canStatus), dmmById["can_h_v"]?.measuredValue?.let { String.format(Locale.US, "%.2f V", it) } ?: if (isCan && isConnected) "CAN-HS active" else "Tap for spec", uCodes)
                14 -> Triple(worstOf(canTermDmm, canLDmm, canStatus), dmmById["can_l_v"]?.measuredValue?.let { String.format(Locale.US, "%.2f V", it) } ?: if (isCan && isConnected) "CAN-HS active" else "Tap for spec", uCodes)
                7, 15 -> Triple(klineStatus, if (isKline && isConnected) "Protocol active" else "Legacy line", if (isKline) uCodes else emptyList())
                2, 10 -> Triple(j1850Status, if (isJ1850 && isConnected) "Protocol active" else "Legacy J1850", if (isJ1850) uCodes else emptyList())
                else -> Triple(WireCheckStatus.UNKNOWN, "OEM specific", emptyList())
            }
            ObdPinState(definition = def, status = status, liveNote = note, relatedDtcs = rel)
        }

        val topologyNodes = listOf(
            VehicleCircuitNode("batt", "Battery", "12V", 0.14f, 0.22f, "B+ / GND", powerStatus, powerMeasured, listOf("alt", "fuse", "gnd"), powerDtcs),
            VehicleCircuitNode("alt", "Alternator", "ALT", 0.14f, 0.56f, "CHG", chargingStatus, voltage?.let { String.format(Locale.US, "%.1fV @ %.0f", it, rpm) } ?: "Idle/Off", listOf("batt", "fuse"), powerDtcs),
            VehicleCircuitNode("gnd", "Ground Bus", "GND", 0.14f, 0.86f, "Earth", groundStatus, "Pins 4/5", listOf("batt", "dlc", "ecm"), powerDtcs),
            VehicleCircuitNode("fuse", "Fuse / Relay Box", "FUSE", 0.40f, 0.22f, "IG1/B+", powerStatus, "Main distribution", listOf("batt", "dlc", "ecm", "bcm"), powerDtcs),
            VehicleCircuitNode("dlc", "OBD-II DLC", "J1962", 0.40f, 0.56f, if (isCan) "CAN-HS" else protocolName ?: "OBD", worstOf(powerStatus, groundStatus, canStatus), "16-pin port", listOf("fuse", "gnd", "ecm", "tcm", "abs", "bcm"), uCodes),
            VehicleCircuitNode("ecm", "Engine ECM", "ECM", 0.70f, 0.24f, "CAN/5V", worstOf(sensorStatus, injectorStatus, ignitionStatus), "${(sensorRefDtcs + sensorCircuitDtcs + injectorDtcs + ignitionDtcs).size} DTC", listOf("fuse", "dlc", "gnd", "sens"), sensorRefDtcs + sensorCircuitDtcs + injectorDtcs + ignitionDtcs),
            VehicleCircuitNode("tcm", "Trans TCU", "TCM", 0.70f, 0.46f, "CAN-HS", if (uCodes.any { it.contains("0101") }) WireCheckStatus.FAULT else if (isConnected) WireCheckStatus.PASS else WireCheckStatus.UNKNOWN, "Shift/CAN", listOf("dlc"), uCodes.filter { it.contains("0101") }),
            VehicleCircuitNode("abs", "ABS / ESC", "ABS", 0.70f, 0.68f, "CAN-HS", chassisStatus, "${chassisDtcs.size} C-code", listOf("dlc"), chassisDtcs),
            VehicleCircuitNode("bcm", "Body BCM", "BCM", 0.70f, 0.88f, "CAN/LIN", bodyStatus, "${bodyDtcs.size} B-code", listOf("fuse", "dlc"), bodyDtcs),
            VehicleCircuitNode("sens", "Sensors & Coils", "5V", 0.90f, 0.24f, "MAF/O2", worstOf(sensorStatus, ignitionStatus), "P01xx–P035x", listOf("ecm"), sensorCircuitDtcs + ignitionDtcs),
        )

        val scoredChecks = circuitChecks.filter { it.status != WireCheckStatus.UNKNOWN }
        val healthScore = if (scoredChecks.isEmpty()) {
            0
        } else {
            val pts = scoredChecks.sumOf {
                when (it.status) {
                    WireCheckStatus.PASS -> 100
                    WireCheckStatus.WARN -> 60
                    WireCheckStatus.FAULT -> 15
                    WireCheckStatus.UNKNOWN -> 0
                }
            }
            (pts.toFloat() / scoredChecks.size).toInt().coerceIn(0, 100)
        }
        val overall = when {
            circuitChecks.any { it.status == WireCheckStatus.FAULT } -> WireCheckStatus.FAULT
            circuitChecks.any { it.status == WireCheckStatus.WARN } -> WireCheckStatus.WARN
            scoredChecks.isNotEmpty() -> WireCheckStatus.PASS
            else -> WireCheckStatus.UNKNOWN
        }
        val summaryHeadline = when (overall) {
            WireCheckStatus.FAULT -> "Electrical fault detected — inspect flagged circuit & pinouts"
            WireCheckStatus.WARN -> "Marginal reading or intermittent code — verify grounds & fuses"
            WireCheckStatus.PASS -> "All active OBD electrical & bus checks look healthy"
            WireCheckStatus.UNKNOWN -> "Connect OBD adapter or log multimeter checks to evaluate wiring"
        }

        val suggestedQuery = buildSuggestedQuery(vehicleProfile, codes, overall)
        val openLinks = buildOpenSourceLinks(vehicleProfile, suggestedQuery, codes.firstOrNull())

        return WiringCheckReport(
            healthScore = healthScore,
            overallStatus = overall,
            summaryHeadline = summaryHeadline,
            activeProtocolLabel = protocolName?.takeIf { it.isNotBlank() } ?: "Auto (ISO 15765 CAN default)",
            pinStates = pinStates,
            topologyNodes = topologyNodes,
            circuitChecks = circuitChecks,
            dmmSteps = dmmSteps,
            suggestedSearchQuery = suggestedQuery,
            openSourceLinks = openLinks,
        )
    }

    fun buildSuggestedQuery(
        vehicle: VehicleProfile,
        codes: List<String>,
        overallStatus: WireCheckStatus,
    ): String {
        val base = listOf(vehicle.make, vehicle.model).filter { it.isNotBlank() }.joinToString(" ")
        return when {
            codes.any { it.startsWith("U") } -> "CAN bus wiring diagram"
            codes.any { it.startsWith("P056") || it.startsWith("P068") } -> "car charging system wiring diagram"
            codes.any { it.startsWith("P01") } -> "automotive sensor wiring diagram"
            base.isNotBlank() -> "$base wiring diagram"
            overallStatus == WireCheckStatus.FAULT -> "OBD2 connector pinout wiring"
            else -> "OBD2 pinout diagram"
        }
    }

    fun buildOpenSourceLinks(
        vehicle: VehicleProfile,
        searchQuery: String,
        leadDtc: String?,
    ): List<OpenDiagramSource> {
        val vehicleText = listOf(vehicle.year, vehicle.make, vehicle.model)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { searchQuery }
        val qVeh = URLEncoder.encode("$vehicleText wiring diagram", "UTF-8")
        val qRaw = URLEncoder.encode(searchQuery, "UTF-8")
        val qManual = URLEncoder.encode("$vehicleText service manual wiring", "UTF-8")
        val qDtc = leadDtc?.let { " · $it" }.orEmpty()

        return listOf(
            OpenDiagramSource(
                id = "charm_li",
                name = "Charm.li Free Service Manuals",
                subtitle = "Public OEM wiring diagrams, pinouts & connector views",
                badge = "FREE OEM",
                url = "https://charm.li/",
            ),
            OpenDiagramSource(
                id = "wikimedia_commons",
                name = "Wikimedia Commons Schematics",
                subtitle = "CC / Public Domain automotive electrical & OBD diagrams",
                badge = "OPEN CC",
                url = "https://commons.wikimedia.org/w/index.php?search=$qRaw&title=Special:MediaSearch&type=image",
            ),
            OpenDiagramSource(
                id = "github_wiring",
                name = "GitHub Open Wiring & CAN DBs",
                subtitle = "Open-source vehicle pinouts, DBC files & schematics$qDtc",
                badge = "OPEN SRC",
                url = "https://github.com/search?q=$qVeh&type=repositories",
            ),
            OpenDiagramSource(
                id = "internet_archive",
                name = "Internet Archive Auto Manuals",
                subtitle = "Archived Haynes, factory & electrical troubleshooting PDFs",
                badge = "ARCHIVE",
                url = "https://archive.org/search?query=$qManual",
            ),
            OpenDiagramSource(
                id = "nhtsa_recalls",
                name = "NHTSA Electrical Recalls & TSBs",
                subtitle = "Official harness, ground, fire & ECU recall bulletins",
                badge = "GOV DB",
                url = "https://www.nhtsa.gov/recalls",
            ),
            OpenDiagramSource(
                id = "wikipedia_obd",
                name = "OBD-II & CAN Bus Specification",
                subtitle = "Reference pinouts, termination & signal waveform specs",
                badge = "SPEC",
                url = "https://en.wikipedia.org/wiki/On-board_diagnostics",
            ),
        )
    }

    private fun worstOf(vararg statuses: WireCheckStatus): WireCheckStatus {
        return when {
            WireCheckStatus.FAULT in statuses -> WireCheckStatus.FAULT
            WireCheckStatus.WARN in statuses -> WireCheckStatus.WARN
            WireCheckStatus.PASS in statuses -> WireCheckStatus.PASS
            else -> WireCheckStatus.UNKNOWN
        }
    }
}
