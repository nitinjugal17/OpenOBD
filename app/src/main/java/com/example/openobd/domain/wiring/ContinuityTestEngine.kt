package com.example.openobd.domain.wiring

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.DtcRecord
import java.util.Locale
import kotlin.math.abs

/**
 * Pure-Kotlin diagnostic engine for guided circuit continuity testing,
 * loaded voltage-drop analysis, and 5V sensor reference rail short isolation.
 */
object ContinuityTestEngine {

    val DEFAULT_SENSOR_BRANCHES: List<String> = listOf(
        "MAP Sensor",
        "TPS (Throttle)",
        "APP (Pedal)",
        "MAF Sensor",
        "Fuel Rail Pressure",
        "Crank / Cam Sensor",
        "O2 / EGR Sensor",
    )

    fun stepsFor(scenario: ContinuityTestScenario): List<ContinuityStepDefinition> = when (scenario) {
        ContinuityTestScenario.SENSOR_REF_5V -> listOf(
            ContinuityStepDefinition(
                id = "ref_batt_base",
                order = 1,
                title = "Verify Battery Supply Base",
                meterMode = ProbeMeterMode.DC_VOLTS,
                redProbe = "Battery (+)",
                blackProbe = "Battery (−)",
                keyPosition = "Key ON · Engine OFF",
                instruction = "Low system voltage can make a healthy 5V regulator sag. Confirm battery rail first.",
                unit = "V",
                minPass = 12.1,
                maxPass = 14.8,
                warnMargin = 0.5,
                passHint = "Battery voltage is high enough for stable 5V regulation.",
                failHint = "Battery is too low or overcharging — charge battery before trusting 5V drop readings.",
                quickPresets = listOf("12.6V" to 12.6, "11.8V" to 11.8, "11.1V" to 11.1),
            ),
            ContinuityStepDefinition(
                id = "ref_ecu_out",
                order = 2,
                title = "5V Reference at ECU Output",
                meterMode = ProbeMeterMode.DC_VOLTS,
                redProbe = "ECU 5V Ref Pin",
                blackProbe = "Battery (−)",
                keyPosition = "Key ON · Engine OFF",
                instruction = "Back-probe the regulated 5V reference wire exiting the ECM connector (before splices).",
                unit = "V",
                minPass = 4.85,
                maxPass = 5.15,
                warnMargin = 0.25,
                passHint = "ECU regulator is outputting a clean 5.0V rail.",
                failHint = "Rail is dragged down at the ECU — either a shorted downstream sensor or a failing ECM regulator.",
                quickPresets = listOf("5.00V" to 5.00, "4.45V" to 4.45, "1.80V" to 1.80, "0.20V" to 0.20),
            ),
            ContinuityStepDefinition(
                id = "ref_sensor_end",
                order = 3,
                title = "5V Reference at Suspect Sensor",
                meterMode = ProbeMeterMode.DC_VOLTS,
                redProbe = "Sensor Pin (5V Ref)",
                blackProbe = "Battery (−)",
                keyPosition = "Key ON · Engine OFF",
                instruction = "Back-probe the 5V supply pin directly at the suspect sensor (MAP/TPS/APP) while plugged in.",
                unit = "V",
                minPass = 4.80,
                maxPass = 5.15,
                warnMargin = 0.30,
                passHint = "Full 5.0V reaches the sensor connector under load.",
                failHint = "Voltage sag at the sensor plug — compare against Step 2 to separate harness drop from a short.",
                quickPresets = listOf("4.95V" to 4.95, "4.10V" to 4.10, "2.20V" to 2.20, "0.05V" to 0.05),
            ),
            ContinuityStepDefinition(
                id = "ref_wire_drop",
                order = 4,
                title = "Loaded Harness Voltage Drop",
                meterMode = ProbeMeterMode.VOLTAGE_DROP,
                redProbe = "ECU 5V Ref Pin",
                blackProbe = "Sensor 5V Ref Pin",
                keyPosition = "Key ON · Engine OFF (Loaded)",
                instruction = "Place leads across both ends of the same 5V wire while plugged in. Wiggle the loom to catch intermittents.",
                unit = "V",
                minPass = 0.0,
                maxPass = 0.15,
                warnMargin = 0.15,
                passHint = "Minimal wire loss — splice and terminal crimps are healthy.",
                failHint = "Excessive voltage drop along the 5V wire! Look for green corrosion, chafed copper, or loose pin drag.",
                quickPresets = listOf("0.04V" to 0.04, "0.22V" to 0.22, "0.68V" to 0.68, "1.80V" to 1.80),
                isVoltageDropTest = true,
            ),
            ContinuityStepDefinition(
                id = "ref_ohm_cont",
                order = 5,
                title = "5V Wire Continuity (Unplugged)",
                meterMode = ProbeMeterMode.OHMS,
                redProbe = "ECU 5V Ref Pin",
                blackProbe = "Sensor 5V Ref Pin",
                keyPosition = "KEY OFF · Battery (−) disconnected",
                instruction = "With ECU and sensor unplugged, verify end-to-end wire resistance while flexing the harness.",
                unit = "Ω",
                minPass = 0.0,
                maxPass = 0.8,
                warnMargin = 1.2,
                passHint = "Solid low-resistance continuity from ECU to sensor connector.",
                failHint = "High resistance or open circuit (> 2 Ω) — repair broken strand, splice, or spread female terminal.",
                quickPresets = listOf("0.2Ω" to 0.2, "1.5Ω" to 1.5, "18Ω" to 18.0, "999Ω (OL)" to 999.0),
            ),
            ContinuityStepDefinition(
                id = "ref_short_gnd",
                order = 6,
                title = "5V Rail Short-to-Ground Check",
                meterMode = ProbeMeterMode.CONTINUITY,
                redProbe = "5V Ref Wire",
                blackProbe = "Chassis Ground",
                keyPosition = "KEY OFF · Sensors unplugged",
                instruction = "Confirm the isolated 5V harness wire is NOT shorted to chassis ground (> 100 Ω safe, ideal OL).",
                unit = "Ω",
                minPass = 100.0,
                maxPass = 99999.0,
                warnMargin = 80.0,
                passHint = "No short to ground detected on the isolated 5V harness wire.",
                failHint = "Harness 5V wire is pinched/shorted to ground! Inspect loom near exhaust, brackets, and firewall.",
                quickPresets = listOf("0.4Ω (Short)" to 0.4, "45Ω" to 45.0, "500Ω" to 500.0, "OL (Open)" to 9999.0),
            ),
        )

        ContinuityTestScenario.SENSOR_GROUND_RETURN -> listOf(
            ContinuityStepDefinition(
                id = "sg_return_drop",
                order = 1,
                title = "Sensor Low-Ref Return Drop",
                meterMode = ProbeMeterMode.VOLTAGE_DROP,
                redProbe = "Sensor Ground Pin",
                blackProbe = "Battery (−)",
                keyPosition = "Key ON · Engine Running",
                instruction = "Back-probe the sensor ground pin under load. High return voltage offsets every sensor reading upward.",
                unit = "V",
                minPass = 0.0,
                maxPass = 0.12,
                warnMargin = 0.13,
                passHint = "Excellent sensor ground return with minimal offset.",
                failHint = "Bad sensor return ground! Expect skewed MAP/TPS/O2 readings until ground splice is cleaned.",
                quickPresets = listOf("0.04V" to 0.04, "0.18V" to 0.18, "0.45V" to 0.45, "0.90V" to 0.90),
                isVoltageDropTest = true,
            ),
            ContinuityStepDefinition(
                id = "sg_ecu_gnd_drop",
                order = 2,
                title = "ECU Case / Ground Strap Drop",
                meterMode = ProbeMeterMode.VOLTAGE_DROP,
                redProbe = "ECU Ground Pin",
                blackProbe = "Battery (−)",
                keyPosition = "Key ON · Headlights ON",
                instruction = "Load the chassis with headlights/blower and measure drop from ECU ground to battery negative.",
                unit = "V",
                minPass = 0.0,
                maxPass = 0.15,
                warnMargin = 0.15,
                passHint = "Engine block & ECU earth straps are carrying full load cleanly.",
                failHint = "High drop on main ground strap — clean chassis stud, block strap, and negative terminal.",
                quickPresets = listOf("0.05V" to 0.05, "0.22V" to 0.22, "0.55V" to 0.55),
                isVoltageDropTest = true,
            ),
            ContinuityStepDefinition(
                id = "sg_continuity_ohm",
                order = 3,
                title = "Sensor Ground Continuity",
                meterMode = ProbeMeterMode.OHMS,
                redProbe = "Sensor Ground Pin",
                blackProbe = "ECU Low-Ref Pin",
                keyPosition = "KEY OFF · Unplugged",
                instruction = "Measure resistance along the sensor low-reference return wire while wiggling the harness.",
                unit = "Ω",
                minPass = 0.0,
                maxPass = 0.5,
                warnMargin = 0.8,
                passHint = "Return wire has clean end-to-end continuity.",
                failHint = "Corroded splice or broken return wire — inspect factory ground junction pack.",
                quickPresets = listOf("0.15Ω" to 0.15, "0.9Ω" to 0.9, "12Ω" to 12.0),
            ),
        )

        ContinuityTestScenario.POWER_FEED_DROP -> listOf(
            ContinuityStepDefinition(
                id = "pwr_batt_ocv",
                order = 1,
                title = "Battery Source Voltage",
                meterMode = ProbeMeterMode.DC_VOLTS,
                redProbe = "Battery (+)",
                blackProbe = "Battery (−)",
                keyPosition = "Key ON · Engine OFF",
                instruction = "Establish loaded battery source voltage before checking downstream fuse and relay drops.",
                unit = "V",
                minPass = 12.2,
                maxPass = 14.8,
                warnMargin = 0.5,
                passHint = "Healthy source voltage.",
                failHint = "Battery weak or alternator fault — fix source before checking harness drop.",
                quickPresets = listOf("12.6V" to 12.6, "11.9V" to 11.9, "11.2V" to 11.2),
            ),
            ContinuityStepDefinition(
                id = "pwr_fuse_drop",
                order = 2,
                title = "Fuse Box Feed Voltage Drop",
                meterMode = ProbeMeterMode.VOLTAGE_DROP,
                redProbe = "Battery (+)",
                blackProbe = "Fuse Output Blade",
                keyPosition = "Key ON · Load Active",
                instruction = "Measure across the positive cable and fuse blades to catch oxidation or weak fuse crimps.",
                unit = "V",
                minPass = 0.0,
                maxPass = 0.20,
                warnMargin = 0.15,
                passHint = "B+ cable and fuse socket are clean.",
                failHint = "Drop across positive feed or fuse socket — inspect fusible link and oxidized blades.",
                quickPresets = listOf("0.06V" to 0.06, "0.28V" to 0.28, "0.85V" to 0.85),
                isVoltageDropTest = true,
            ),
            ContinuityStepDefinition(
                id = "pwr_relay_drop",
                order = 3,
                title = "Main Relay Contact Drop",
                meterMode = ProbeMeterMode.VOLTAGE_DROP,
                redProbe = "Relay Pin 30 (In)",
                blackProbe = "Relay Pin 87 (Out)",
                keyPosition = "Key ON · Relay Energized",
                instruction = "Test across the closed main EFI relay contacts. Pitted contacts often cause random stalls & low 5V.",
                unit = "V",
                minPass = 0.0,
                maxPass = 0.15,
                warnMargin = 0.15,
                passHint = "Relay contacts closed with minimal resistance.",
                failHint = "Burnt/pitted main relay contacts! Swap with identical known-good relay to confirm.",
                quickPresets = listOf("0.04V" to 0.04, "0.24V" to 0.24, "1.10V" to 1.10),
                isVoltageDropTest = true,
            ),
            ContinuityStepDefinition(
                id = "pwr_dlc_drop",
                order = 4,
                title = "DLC Pin 16 Total Drop",
                meterMode = ProbeMeterMode.VOLTAGE_DROP,
                redProbe = "Battery (+)",
                blackProbe = "OBD DLC Pin 16",
                keyPosition = "Key ON · Adapter Plugged In",
                instruction = "Measure total positive supply drop from battery post to OBD-II DLC Pin 16.",
                unit = "V",
                minPass = 0.0,
                maxPass = 0.30,
                warnMargin = 0.20,
                passHint = "OBD DLC Pin 16 receives solid full voltage.",
                failHint = "High drop into DLC port — inspect CIG/OBD fuse and Pin 16 back-terminal tension.",
                quickPresets = listOf("0.08V" to 0.08, "0.38V" to 0.38, "1.20V" to 1.20),
                isVoltageDropTest = true,
            ),
        )

        ContinuityTestScenario.CAN_CONTINUITY -> listOf(
            ContinuityStepDefinition(
                id = "can_term_pair",
                order = 1,
                title = "CAN Termination (Pin 6 to 14)",
                meterMode = ProbeMeterMode.OHMS,
                redProbe = "DLC Pin 6 (CAN-H)",
                blackProbe = "DLC Pin 14 (CAN-L)",
                keyPosition = "KEY OFF · Wait 2 min",
                instruction = "Healthy dual-terminated CAN-HS reads ~60 Ω. 120 Ω indicates an open branch or dead module.",
                unit = "Ω",
                minPass = 55.0,
                maxPass = 65.0,
                warnMargin = 15.0,
                passHint = "Both 120 Ω terminating resistors are online in parallel (~60 Ω).",
                failHint = "120 Ω = open branch/resistor; < 45 Ω = short between CAN-H & CAN-L or failed transceiver.",
                quickPresets = listOf("60Ω" to 60.0, "120Ω (Open)" to 120.0, "2Ω (Short)" to 2.0),
            ),
            ContinuityStepDefinition(
                id = "can_h_gnd_iso",
                order = 2,
                title = "CAN-H Short-to-Ground Check",
                meterMode = ProbeMeterMode.OHMS,
                redProbe = "DLC Pin 6 (CAN-H)",
                blackProbe = "DLC Pin 4 (CGND)",
                keyPosition = "KEY OFF · Wait 2 min",
                instruction = "Check high-speed CAN-H line isolation from chassis earth (should read high Ω / OL).",
                unit = "Ω",
                minPass = 500.0,
                maxPass = 99999.0,
                warnMargin = 300.0,
                passHint = "CAN-H is cleanly isolated from chassis ground.",
                failHint = "CAN-H is leaking or shorted to ground! Unplug modules one by one to isolate.",
                quickPresets = listOf("1.2Ω (Short)" to 1.2, "250Ω" to 250.0, "5000Ω (OL)" to 5000.0),
            ),
            ContinuityStepDefinition(
                id = "can_h_bias",
                order = 3,
                title = "CAN-H Recessive Voltage",
                meterMode = ProbeMeterMode.DC_VOLTS,
                redProbe = "DLC Pin 6 (CAN-H)",
                blackProbe = "DLC Pin 5 (SGND)",
                keyPosition = "Key ON",
                instruction = "Confirm average DC bias on CAN-H sits slightly above 2.5V (typically 2.6–3.1V).",
                unit = "V",
                minPass = 2.4,
                maxPass = 3.2,
                warnMargin = 0.4,
                passHint = "CAN-H bias voltage is normal.",
                failHint = "CAN-H pulled too high (short to B+) or too low (short to ground / dead driver).",
                quickPresets = listOf("2.7V" to 2.7, "0.2V" to 0.2, "12.0V" to 12.0),
            ),
            ContinuityStepDefinition(
                id = "can_l_bias",
                order = 4,
                title = "CAN-L Recessive Voltage",
                meterMode = ProbeMeterMode.DC_VOLTS,
                redProbe = "DLC Pin 14 (CAN-L)",
                blackProbe = "DLC Pin 5 (SGND)",
                keyPosition = "Key ON",
                instruction = "Confirm average DC bias on CAN-L mirrors CAN-H slightly below 2.5V (typically 1.9–2.4V).",
                unit = "V",
                minPass = 1.8,
                maxPass = 2.6,
                warnMargin = 0.4,
                passHint = "CAN-L bias voltage is balanced with CAN-H (~5.0V sum).",
                failHint = "CAN-L imbalance detected — inspect connectors for water intrusion or shorted transceiver.",
                quickPresets = listOf("2.3V" to 2.3, "0.1V" to 0.1, "4.9V" to 4.9),
            ),
        )
    }

    fun evaluateStep(step: ContinuityStepDefinition, measuredValue: Double?): WireCheckStatus {
        val v = measuredValue ?: return WireCheckStatus.UNKNOWN
        return when {
            v in step.minPass..step.maxPass -> WireCheckStatus.PASS
            v in (step.minPass - step.warnMargin)..(step.maxPass + step.warnMargin) -> WireCheckStatus.WARN
            else -> WireCheckStatus.FAULT
        }
    }

    fun evaluateBranchIsolation(
        baselineRefV: Double?,
        branchReadings: Map<String, Double>,
    ): List<SensorBranchIsolationState> {
        val railWasLow = baselineRefV != null && baselineRefV < 4.70
        return DEFAULT_SENSOR_BRANCHES.map { name ->
            val v = branchReadings[name]
            val (status, note) = when {
                v == null -> BranchIsolationStatus.UNTESTED to "Unplug & re-read 5V rail"
                v in 4.80..5.20 && railWasLow ->
                    BranchIsolationStatus.RAIL_RECOVERED_CULPRIT to
                        String.format(Locale.US, "Rail jumped %.2fV → %.2fV! Likely shorted sensor.", baselineRefV, v)
                v in 4.80..5.20 ->
                    BranchIsolationStatus.RAIL_NORMAL to String.format(Locale.US, "Rail normal (%.2fV)", v)
                else ->
                    BranchIsolationStatus.RAIL_STILL_LOW to
                        String.format(Locale.US, "Still dragged down (%.2fV) — reconnect & try next", v)
            }
            SensorBranchIsolationState(
                sensorName = name,
                measuredRefV = v,
                status = status,
                note = note,
            )
        }
    }

    fun extractObdSensorCues(
        snapshot: VehicleHealthSnapshot?,
        isConnected: Boolean,
        dtcs: List<DtcRecord>,
    ): List<LiveObdSensorCue> {
        val codes = dtcs.map { it.code.uppercase(Locale.US) }.distinct()
        val refDtcs = codes.filter { it.startsWith("P064") || it.startsWith("P065") || it.startsWith("P069") }
        val sensorLowDtcs = codes.filter { it in setOf("P0107", "P0122", "P0192", "P0222", "P0102", "P0112", "P0117") }
        val cues = mutableListOf<LiveObdSensorCue>()

        if (!isConnected && snapshot == null) {
            cues.add(
                LiveObdSensorCue(
                    id = "obd_offline",
                    label = "OBD Feedback",
                    valueText = "Offline",
                    status = WireCheckStatus.UNKNOWN,
                    note = "Connect OBD to watch live MAP, TPS & voltage while wiggle-testing",
                )
            )
            return cues
        }

        val v = snapshot?.voltageV
        if (v != null) {
            val st = when {
                v < 11.6 || v > 15.2 -> WireCheckStatus.FAULT
                v < 12.1 || v > 14.9 -> WireCheckStatus.WARN
                else -> WireCheckStatus.PASS
            }
            cues.add(
                LiveObdSensorCue(
                    id = "obd_voltage",
                    label = "OBD Voltage",
                    valueText = String.format(Locale.US, "%.2f V", v),
                    status = st,
                    note = if (st == WireCheckStatus.PASS) "Stable supply" else "Low/high supply skews 5V",
                    rawValue = v,
                )
            )
        }

        val map = snapshot?.mapKpa
        if (map != null) {
            val rpm = snapshot.rpm ?: 0.0
            val mapSuspiciousLow = map < 18.0 || (rpm < 200.0 && map < 70.0)
            cues.add(
                LiveObdSensorCue(
                    id = "obd_map",
                    label = "MAP",
                    valueText = String.format(Locale.US, "%.0f kPa", map),
                    status = if (mapSuspiciousLow) WireCheckStatus.FAULT else WireCheckStatus.PASS,
                    note = if (mapSuspiciousLow) "Abnormally low — check 5V ref" else "Signal plausible",
                    rawValue = map,
                )
            )
        }

        val tps = snapshot?.throttlePercent
        if (tps != null) {
            val rpm = snapshot.rpm ?: 0.0
            val tpsSuspicious = tps < 0.5 || (rpm < 100.0 && tps > 95.0)
            cues.add(
                LiveObdSensorCue(
                    id = "obd_tps",
                    label = "TPS",
                    valueText = String.format(Locale.US, "%.1f%%", tps),
                    status = if (tpsSuspicious) WireCheckStatus.WARN else WireCheckStatus.PASS,
                    note = if (tpsSuspicious) "Near rail limit — watch Δ during wiggle" else "Normal idle/off reading",
                    rawValue = tps,
                )
            )
        }

        val maf = snapshot?.mafGramsPerSec
        if (maf != null) {
            val rpm = snapshot.rpm ?: 0.0
            val mafDead = rpm > 600.0 && maf < 0.8
            cues.add(
                LiveObdSensorCue(
                    id = "obd_maf",
                    label = "MAF",
                    valueText = String.format(Locale.US, "%.1f g/s", maf),
                    status = if (mafDead) WireCheckStatus.FAULT else WireCheckStatus.PASS,
                    note = if (mafDead) "Flatline while running — check MAF 5V/GND" else "Live airflow OK",
                    rawValue = maf,
                )
            )
        }

        if (refDtcs.isNotEmpty() || sensorLowDtcs.isNotEmpty()) {
            cues.add(
                LiveObdSensorCue(
                    id = "obd_ref_dtcs",
                    label = "Ref/Low DTCs",
                    valueText = "${(refDtcs + sensorLowDtcs).size} active",
                    status = if (refDtcs.isNotEmpty()) WireCheckStatus.FAULT else WireCheckStatus.WARN,
                    note = (refDtcs + sensorLowDtcs).take(4).joinToString(", "),
                )
            )
        }
        return cues
    }

    fun diagnose(
        scenario: ContinuityTestScenario,
        stepReadings: Map<String, Double>,
        branchReadings: Map<String, Double>,
        snapshot: VehicleHealthSnapshot?,
        isConnected: Boolean,
        dtcs: List<DtcRecord>,
    ): ContinuityDiagnosticVerdict {
        val steps = stepsFor(scenario)
        val completedCount = steps.count { stepReadings.containsKey(it.id) }
        val obdCues = extractObdSensorCues(snapshot, isConnected, dtcs)
        val correlations = obdCues
            .filter { it.status == WireCheckStatus.FAULT || it.status == WireCheckStatus.WARN }
            .map { "${it.label}: ${it.valueText} — ${it.note}" }

        // Compute direct voltage drop where possible
        val computedDropV: Double? = when (scenario) {
            ContinuityTestScenario.SENSOR_REF_5V -> {
                stepReadings["ref_wire_drop"] ?: run {
                    val ecu = stepReadings["ref_ecu_out"]
                    val sens = stepReadings["ref_sensor_end"]
                    if (ecu != null && sens != null) abs(ecu - sens) else null
                }
            }
            ContinuityTestScenario.SENSOR_GROUND_RETURN ->
                stepReadings["sg_return_drop"] ?: stepReadings["sg_ecu_gnd_drop"]
            ContinuityTestScenario.POWER_FEED_DROP ->
                stepReadings["pwr_dlc_drop"] ?: stepReadings["pwr_relay_drop"] ?: stepReadings["pwr_fuse_drop"]
            ContinuityTestScenario.CAN_CONTINUITY -> null
        }

        // Special high-confidence isolation for 5V Reference rail culprit
        if (scenario == ContinuityTestScenario.SENSOR_REF_5V) {
            val baseRef = stepReadings["ref_ecu_out"] ?: stepReadings["ref_sensor_end"]
            val branches = evaluateBranchIsolation(baseRef, branchReadings)
            val culprit = branches.firstOrNull { it.status == BranchIsolationStatus.RAIL_RECOVERED_CULPRIT }
            if (culprit != null) {
                return ContinuityDiagnosticVerdict(
                    severity = WireCheckStatus.FAULT,
                    headline = "Shorted 5V branch isolated: ${culprit.sensorName}",
                    rootCause = "Unplugging ${culprit.sensorName} restored the shared 5V rail to ${String.format(Locale.US, "%.2fV", culprit.measuredRefV)}. An internal sensor short or damaged pigtail was dragging down the entire reference bus.",
                    recommendedAction = "Inspect ${culprit.sensorName} connector for oil/water intrusion or bent pins; if harness tests clean, replace ${culprit.sensorName}.",
                    culpritSensor = culprit.sensorName,
                    computedDropV = computedDropV,
                    completedCount = completedCount,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
            }

            val wireDrop = stepReadings["ref_wire_drop"]
            val shortGnd = stepReadings["ref_short_gnd"]
            val ecuOut = stepReadings["ref_ecu_out"]
            val contOhm = stepReadings["ref_ohm_cont"]

            return when {
                shortGnd != null && shortGnd < 20.0 -> ContinuityDiagnosticVerdict(
                    severity = WireCheckStatus.FAULT,
                    headline = "5V harness wire shorted to chassis ground",
                    rootCause = String.format(Locale.US, "Isolated wire reads only %.1f Ω to ground with sensors unplugged.", shortGnd),
                    recommendedAction = "Trace the 5V loom for pinched insulation against engine brackets, exhaust heat shields, or firewall grommets.",
                    computedDropV = computedDropV,
                    completedCount = completedCount,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
                wireDrop != null && wireDrop > 0.25 -> ContinuityDiagnosticVerdict(
                    severity = WireCheckStatus.FAULT,
                    headline = String.format(Locale.US, "High harness voltage drop (%.2fV loss)", wireDrop),
                    rootCause = "Excessive resistance between the ECU 5V output pin and sensor connector under load.",
                    recommendedAction = "Repair corroded splices, clean connector terminals, and re-test loaded drop (< 0.15V target).",
                    computedDropV = wireDrop,
                    completedCount = completedCount,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
                contOhm != null && contOhm > 2.0 -> ContinuityDiagnosticVerdict(
                    severity = WireCheckStatus.FAULT,
                    headline = String.format(Locale.US, "Open or high-resistance 5V wire (%.1f Ω)", contOhm),
                    rootCause = "Broken conductor strands or spread terminal drag between ECU and sensor.",
                    recommendedAction = "Overlay a temporary jumper to confirm recovery, then splice/replace the damaged segment.",
                    computedDropV = computedDropV,
                    completedCount = completedCount,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
                ecuOut != null && ecuOut < 4.70 -> ContinuityDiagnosticVerdict(
                    severity = WireCheckStatus.FAULT,
                    headline = String.format(Locale.US, "Sagging 5V reference rail (%.2fV)", ecuOut),
                    rootCause = "Something on the shared 5V bus is pulling the rail down (or the ECM internal regulator is weak).",
                    recommendedAction = "Use the Sensor Branch Unplug Isolator below to disconnect MAP/TPS/APP/MAF one by one until the rail snaps back to ~5.0V.",
                    computedDropV = computedDropV,
                    completedCount = completedCount,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
                completedCount == 0 -> ContinuityDiagnosticVerdict(
                    severity = if (correlations.isNotEmpty()) WireCheckStatus.WARN else WireCheckStatus.UNKNOWN,
                    headline = if (correlations.isNotEmpty()) "OBD cues suggest checking the 5V rail" else "Ready to run guided 5V reference test",
                    rootCause = if (correlations.isNotEmpty()) correlations.first() else "No multimeter readings logged yet for this workflow.",
                    recommendedAction = "Start at Step 1 and enter your multimeter values while watching live OBD cues.",
                    completedCount = 0,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
                steps.any { evaluateStep(it, stepReadings[it.id]) == WireCheckStatus.WARN } -> ContinuityDiagnosticVerdict(
                    severity = WireCheckStatus.WARN,
                    headline = "Marginal 5V reference reading detected",
                    rootCause = "One or more voltage or resistance checks sit near the tolerance limit.",
                    recommendedAction = "Wiggle-test the sensor harness while monitoring live OBD MAP/TPS values for sudden jumps.",
                    computedDropV = computedDropV,
                    completedCount = completedCount,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
                else -> ContinuityDiagnosticVerdict(
                    severity = WireCheckStatus.PASS,
                    headline = if (completedCount == steps.size) "5V reference & continuity passed" else "No 5V rail faults so far ($completedCount/${steps.size})",
                    rootCause = "Recorded voltages, loaded drop, and continuity are within factory spec.",
                    recommendedAction = if (completedCount < steps.size) "Complete the remaining steps to rule out intermittent shorts." else "Reassemble connectors and clear/verify DTCs after a test drive.",
                    computedDropV = computedDropV,
                    completedCount = completedCount,
                    totalSteps = steps.size,
                    obdCorrelations = correlations,
                )
            }
        }

        // Generic structured verdict for Ground Return, 12V Feed Drop, and CAN Continuity
        val evaluated = steps.map { it to evaluateStep(it, stepReadings[it.id]) }
        val firstFault = evaluated.firstOrNull { it.second == WireCheckStatus.FAULT }
        val firstWarn = evaluated.firstOrNull { it.second == WireCheckStatus.WARN }

        return when {
            firstFault != null -> ContinuityDiagnosticVerdict(
                severity = WireCheckStatus.FAULT,
                headline = "Fault at Step ${firstFault.first.order}: ${firstFault.first.title}",
                rootCause = firstFault.first.failHint,
                recommendedAction = "Verify probe contact, repair the flagged section (${firstFault.first.redProbe} → ${firstFault.first.blackProbe}), and re-test.",
                computedDropV = computedDropV,
                completedCount = completedCount,
                totalSteps = steps.size,
                obdCorrelations = correlations,
            )
            firstWarn != null -> ContinuityDiagnosticVerdict(
                severity = WireCheckStatus.WARN,
                headline = "Marginal reading at Step ${firstWarn.first.order}: ${firstWarn.first.title}",
                rootCause = firstWarn.first.failHint,
                recommendedAction = "Clean contacts and flex harness while observing live OBD feedback.",
                computedDropV = computedDropV,
                completedCount = completedCount,
                totalSteps = steps.size,
                obdCorrelations = correlations,
            )
            completedCount == 0 -> ContinuityDiagnosticVerdict(
                severity = WireCheckStatus.UNKNOWN,
                headline = "Ready to start ${scenario.shortLabel} wizard",
                rootCause = "Log multimeter values step-by-step to compute exact resistance & drop.",
                recommendedAction = "Follow safety key position shown on Step 1 before connecting meter leads.",
                completedCount = 0,
                totalSteps = steps.size,
                obdCorrelations = correlations,
            )
            else -> ContinuityDiagnosticVerdict(
                severity = WireCheckStatus.PASS,
                headline = if (completedCount == steps.size) "${scenario.shortLabel} passed all checks" else "Healthy so far ($completedCount/${steps.size} done)",
                rootCause = "Measured values sit cleanly inside target specifications.",
                recommendedAction = if (completedCount < steps.size) "Continue remaining steps to confirm complete circuit integrity." else "Circuit verified — clear codes and re-check live OBD readings.",
                computedDropV = computedDropV,
                completedCount = completedCount,
                totalSteps = steps.size,
                obdCorrelations = correlations,
            )
        }
    }

    fun buildShareReport(
        vehicleTitle: String,
        scenario: ContinuityTestScenario,
        stepReadings: Map<String, Double>,
        branchReadings: Map<String, Double>,
        verdict: ContinuityDiagnosticVerdict,
    ): String = buildString {
        appendLine("OpenOBD AI — Guided Continuity & Voltage Drop Report")
        appendLine("Vehicle: $vehicleTitle")
        appendLine("Workflow: ${scenario.title}")
        appendLine("Status: ${verdict.severity} — ${verdict.headline}")
        verdict.computedDropV?.let {
            appendLine(String.format(Locale.US, "Computed Drop: %.2f V", it))
        }
        appendLine("Root Cause: ${verdict.rootCause}")
        appendLine("Action: ${verdict.recommendedAction}")
        appendLine()
        appendLine("Step Readings:")
        for (step in stepsFor(scenario)) {
            val valStr = stepReadings[step.id]?.let { String.format(Locale.US, "%.2f %s", it, step.unit) } ?: "Not recorded"
            val st = evaluateStep(step, stepReadings[step.id])
            appendLine("  ${step.order}. ${step.title}: $valStr [$st]")
        }
        if (branchReadings.isNotEmpty()) {
            appendLine()
            appendLine("5V Sensor Branch Unplug Readings:")
            branchReadings.forEach { (sensor, v) ->
                appendLine(String.format(Locale.US, "  - %s: %.2f V", sensor, v))
            }
        }
        if (verdict.obdCorrelations.isNotEmpty()) {
            appendLine()
            appendLine("Live OBD Correlations:")
            verdict.obdCorrelations.forEach { appendLine("  - $it") }
        }
    }
}
