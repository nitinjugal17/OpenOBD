package com.example.openobd.domain.obd

import java.util.Locale

enum class CommandRiskLevel(val badge: String) {
    SAFE_READ("SAFE READ"),
    CONFIG("CONFIG"),
    WRITE_CAUTION("WRITE / CAUTION"),
    FLASH_CRITICAL("FLASH / CRITICAL"),
}

enum class CommandCategory(val label: String) {
    ELM_AT("ELM AT"),
    OBD_MODE_01("Live PIDs"),
    OBD_DTC_MODE("DTCs"),
    OBD_MODE_09("VIN / ID"),
    UDS_SESSION("UDS Diag"),
    UDS_FLASH("UDS Flash"),
}

data class ObdCommandSpec(
    val command: String,
    val title: String,
    val category: CommandCategory,
    val risk: CommandRiskLevel,
    val expectedResponse: String,
    val syntaxHint: String,
    val description: String,
    val keywords: List<String> = emptyList(),
) {
    val canQuickRun: Boolean
        get() = risk == CommandRiskLevel.SAFE_READ && !command.contains('X', ignoreCase = true) && !command.contains('<')
}

/**
 * Pure-Kotlin offline command assistant & frame decoder for ELM327 AT, OBD-II Modes 01-0A,
 * and ISO 14229 UDS diagnostic/flash commands.
 */
object ObdCommandCatalog {

    val commands: List<ObdCommandSpec> = listOf(
        // ELM327 AT Commands
        ObdCommandSpec("ATZ", "Reset Adapter", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "ELM327 v1.5 / v2.1", "ATZ", "Full hardware reset of the ELM327 adapter and protocol state.", listOf("reset", "reboot", "init", "version")),
        ObdCommandSpec("ATI", "Adapter Firmware ID", CommandCategory.ELM_AT, CommandRiskLevel.SAFE_READ, "ELM327 v1.5", "ATI", "Displays the adapter firmware version string.", listOf("info", "version", "id", "elm")),
        ObdCommandSpec("AT@1", "Device Description", CommandCategory.ELM_AT, CommandRiskLevel.SAFE_READ, "OBDII to RS232", "AT@1", "Returns the adapter manufacturer description string.", listOf("name", "manufacturer", "description")),
        ObdCommandSpec("ATRV", "Battery Voltage", CommandCategory.ELM_AT, CommandRiskLevel.SAFE_READ, "12.6V or 14.1V", "ATRV", "Reads pin-16 OBD-II supply voltage directly from the adapter ADC.", listOf("battery", "volt", "voltage", "power", "alternator")),
        ObdCommandSpec("ATDP", "Active Protocol Name", CommandCategory.ELM_AT, CommandRiskLevel.SAFE_READ, "AUTO, ISO 15765-4 (CAN 11/500)", "ATDP", "Describes the currently active vehicle bus protocol.", listOf("protocol", "can", "iso", "kwp", "bus")),
        ObdCommandSpec("ATDPN", "Protocol Number", CommandCategory.ELM_AT, CommandRiskLevel.SAFE_READ, "A6 (Auto + CAN 11/500)", "ATDPN", "Shows the numeric ELM327 protocol index (0-9, prefix A = auto).", listOf("protocol", "number", "can", "auto")),
        ObdCommandSpec("ATSP0", "Set Auto Protocol", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "OK", "ATSP<0-9>", "Restores automatic protocol detection (6=CAN11/500, 7=CAN29/500, 3=ISO9141, 5=KWP).", listOf("protocol", "auto", "can", "switch", "change")),
        ObdCommandSpec("ATE0", "Echo Off", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "OK", "ATE0 / ATE1", "Disables command echo for cleaner machine-parsed responses.", listOf("echo", "format")),
        ObdCommandSpec("ATH1", "Show CAN Headers", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "OK", "ATH1 / ATH0", "Includes ECU arbitration IDs (7E8 ECM, 7E9 TCM, 7EA HV) in replies. Turn off with ATH0.", listOf("header", "module", "ecu", "7e8", "7e9", "can")),
        ObdCommandSpec("ATH0", "Hide CAN Headers", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "OK", "ATH0", "Restores clean responses without CAN header bytes.", listOf("header", "reset", "off")),
        ObdCommandSpec("ATSH7DF", "Default Broadcast Header", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "OK", "ATSH<3-hex>", "Sets functional OBD-II CAN broadcast target (7DF = all emission ECUs).", listOf("header", "target", "7df", "broadcast", "reset")),
        ObdCommandSpec("ATSH7E0", "Target Engine ECM", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "OK", "ATSH7E0", "Targets physical Engine Control Module (responds on 7E8) for UDS queries.", listOf("ecm", "engine", "7e0", "7e8", "uds", "header")),
        ObdCommandSpec("ATSH7C0", "Target Body Control (BCM)", CommandCategory.ELM_AT, CommandRiskLevel.WRITE_CAUTION, "OK", "ATSH7C0", "Targets typical Body Control / Instrument module header (varies by OEM).", listOf("bcm", "body", "locks", "door", "7c0", "header")),
        ObdCommandSpec("ATS0", "Compact Spaces Off", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "OK", "ATS0 / ATS1", "Removes spaces between hex bytes to speed up polling.", listOf("space", "fast", "format")),
        ObdCommandSpec("ATWS", "Warm Start", CommandCategory.ELM_AT, CommandRiskLevel.CONFIG, "ELM327 v1.5", "ATWS", "Soft-resets the ELM327 without re-testing LEDs or full power cycle.", listOf("warm", "reset", "soft")),

        // OBD-II Mode 01 Live PIDs
        ObdCommandSpec("0100", "Supported PIDs (01-20)", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 00 BE 3F A8 13", "0100", "32-bit bitmask showing which live PIDs (0x01–0x20) the ECU supports.", listOf("supported", "pids", "mask", "list")),
        ObdCommandSpec("0101", "MIL & Readiness Status", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 01 00 07 E5 00", "0101", "Check Engine Light state, stored DTC count, and emission readiness monitors.", listOf("mil", "cel", "check engine", "readiness", "smog", "emissions")),
        ObdCommandSpec("0104", "Engine Load %", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 04 3F", "0104", "Calculated engine load percentage (A * 100 / 255).", listOf("load", "engine")),
        ObdCommandSpec("0105", "Coolant Temperature", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 05 82 (=90°C)", "0105", "Engine coolant temperature in °C (A - 40).", listOf("coolant", "temp", "temperature", "overheat", "ect")),
        ObdCommandSpec("010B", "Intake MAP / Boost", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 0B 65 (=101 kPa)", "010B", "Manifold Absolute Pressure in kPa (subtract 101.3 for vacuum/boost).", listOf("map", "boost", "vacuum", "pressure", "turbo")),
        ObdCommandSpec("010C", "Engine RPM", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 0C 1A F8 (=1726 rpm)", "010C", "Crankshaft speed in RPM (((A * 256) + B) / 4).", listOf("rpm", "speed", "idle", "tach")),
        ObdCommandSpec("010D", "Vehicle Speed", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 0D 3C (=60 km/h)", "010D", "Vehicle speed in km/h (single byte A).", listOf("speed", "vss", "kmh", "mph")),
        ObdCommandSpec("010E", "Timing Advance", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 0E 8A", "010E", "Ignition timing advance relative to #1 cylinder (A/2 - 64 deg).", listOf("timing", "spark", "ignition", "advance")),
        ObdCommandSpec("010F", "Intake Air Temp (IAT)", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 0F 48 (=32°C)", "010F", "Intake air temperature in °C (A - 40).", listOf("iat", "intake", "air", "temp")),
        ObdCommandSpec("0110", "MAF Airflow Rate", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 10 01 54 (=3.40 g/s)", "0110", "Mass Air Flow rate in g/s (((A*256)+B)/100).", listOf("maf", "air", "flow", "sensor", "fuel")),
        ObdCommandSpec("0111", "Throttle Position %", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 11 20 (=12.5%)", "0111", "Absolute throttle plate position (A * 100 / 255).", listOf("throttle", "tps", "pedal")),
        ObdCommandSpec("011C", "OBD Standard", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 1C 01 (CARB)", "011C", "Identifies regional standard (OBD-II, EOBD, JOBD, IOBD-II, KOBD).", listOf("standard", "eobd", "jobd", "carb", "compliance")),
        ObdCommandSpec("0121", "Distance With MIL On", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 21 00 2A (=42 km)", "0121", "Distance traveled while the Check Engine Light has been illuminated.", listOf("distance", "mil", "cel", "km")),
        ObdCommandSpec("0131", "Distance Since Clear", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 31 01 82 (=386 km)", "0131", "Distance driven since trouble codes were last cleared (Mode 04).", listOf("distance", "clear", "reset", "km")),
        ObdCommandSpec("0142", "ECU Module Voltage", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 42 35 A8 (=13.74V)", "0142", "Control module reference voltage (((A*256)+B)/1000 V).", listOf("voltage", "ecu", "battery", "volt")),
        ObdCommandSpec("0151", "Fuel Type", CommandCategory.OBD_MODE_01, CommandRiskLevel.SAFE_READ, "41 51 01 (Gasoline)", "0151", "Identifies fuel type (Gasoline, Diesel, E85, Hybrid, EV, LPG).", listOf("fuel", "gas", "diesel", "hybrid", "e85")),

        // DTC & Freeze Frame Modes
        ObdCommandSpec("020200", "Freeze Frame DTC", CommandCategory.OBD_DTC_MODE, CommandRiskLevel.SAFE_READ, "42 02 00 01 71", "020200", "Returns the DTC that triggered the stored freeze-frame snapshot.", listOf("freeze", "frame", "dtc", "code")),
        ObdCommandSpec("03", "Read Stored DTCs", CommandCategory.OBD_DTC_MODE, CommandRiskLevel.SAFE_READ, "43 01 71 00 00", "03", "Reads confirmed emissions-related fault codes (Mode 03).", listOf("dtc", "fault", "code", "stored", "check engine", "error")),
        ObdCommandSpec("07", "Read Pending DTCs", CommandCategory.OBD_DTC_MODE, CommandRiskLevel.SAFE_READ, "47 01 71 00 00", "07", "Reads intermittent / pending codes seen in the current drive cycle.", listOf("dtc", "pending", "fault", "code")),
        ObdCommandSpec("0A", "Read Permanent DTCs", CommandCategory.OBD_DTC_MODE, CommandRiskLevel.SAFE_READ, "4A 00 00", "0A", "Reads permanent codes retained until the ECU confirms repair.", listOf("dtc", "permanent", "0a", "fault")),
        ObdCommandSpec("04", "Clear All DTCs (Mode 04)", CommandCategory.OBD_DTC_MODE, CommandRiskLevel.WRITE_CAUTION, "44", "04", "Erases stored/pending DTCs, freeze frame, turns off MIL, and resets readiness monitors.", listOf("clear", "erase", "reset", "dtc", "mil", "cel")),

        // Mode 09 Vehicle Identification
        ObdCommandSpec("0900", "Supported Mode 09 PIDs", CommandCategory.OBD_MODE_09, CommandRiskLevel.SAFE_READ, "49 00 55 40 00 00", "0900", "Bitmask of supported vehicle information items (VIN, Cal ID, CVN, ECU Name).", listOf("mode 09", "vin", "supported", "info")),
        ObdCommandSpec("0902", "Read 17-Char VIN", CommandCategory.OBD_MODE_09, CommandRiskLevel.SAFE_READ, "014 0:490201...", "0902", "Reads ISO 3779 Vehicle Identification Number across multi-frame CAN/KWP.", listOf("vin", "chassis", "serial", "manufacturer")),
        ObdCommandSpec("0904", "Read Calibration ID", CommandCategory.OBD_MODE_09, CommandRiskLevel.SAFE_READ, "49 04 01 <ASCII>", "0904", "Reads factory ECU software calibration identifier string.", listOf("cal", "calibration", "software", "version", "firmware", "rom")),
        ObdCommandSpec("0906", "Read CVN Checksum", CommandCategory.OBD_MODE_09, CommandRiskLevel.SAFE_READ, "49 06 01 A1B2C3D4", "0906", "Reads Calibration Verification Number (used to detect modified/tuned ROMs).", listOf("cvn", "checksum", "verify", "tune", "flash", "rom")),
        ObdCommandSpec("090A", "Read ECU Name", CommandCategory.OBD_MODE_09, CommandRiskLevel.SAFE_READ, "49 0A 01 ECM-EngineCtrl", "090A", "Reads the human-readable ECU controller label.", listOf("ecu", "name", "module", "ecm")),

        // UDS Diagnostic Services (ISO 14229)
        ObdCommandSpec("1001", "UDS Default Session", CommandCategory.UDS_SESSION, CommandRiskLevel.CONFIG, "50 01 00 32 01 F4", "1001", "Returns the ECU to standard Default Diagnostic Session (safe exit).", listOf("uds", "session", "default", "exit", "normal")),
        ObdCommandSpec("1003", "UDS Extended Session", CommandCategory.UDS_SESSION, CommandRiskLevel.CONFIG, "50 03 00 32 01 F4", "1003", "Enters Extended Diagnostic Session for advanced readouts and tests.", listOf("uds", "session", "extended", "diagnostic")),
        ObdCommandSpec("22F190", "UDS Read VIN (DID F190)", CommandCategory.UDS_SESSION, CommandRiskLevel.SAFE_READ, "62 F1 90 <17 ASCII>", "22F190", "Reads VIN directly via UDS ReadDataByIdentifier (0x22).", listOf("uds", "vin", "did", "f190")),
        ObdCommandSpec("22F187", "UDS OEM Part Number", CommandCategory.UDS_SESSION, CommandRiskLevel.SAFE_READ, "62 F1 87 <ASCII>", "22F187", "Reads spare part number of the targeted ECU hardware/assembly.", listOf("uds", "part", "oem", "number", "f187")),
        ObdCommandSpec("22F188", "UDS Software Version", CommandCategory.UDS_SESSION, CommandRiskLevel.SAFE_READ, "62 F1 88 <ASCII>", "22F188", "Reads ECU software calibration number (F188).", listOf("uds", "software", "version", "cal", "f188")),
        ObdCommandSpec("3E00", "UDS Tester Present", CommandCategory.UDS_SESSION, CommandRiskLevel.SAFE_READ, "7E 00", "3E00", "Keeps an Extended/Programming UDS session alive without timing out.", listOf("uds", "keepalive", "tester", "present", "heartbeat")),
        ObdCommandSpec("14FFFFFF", "UDS Clear All DTCs", CommandCategory.UDS_SESSION, CommandRiskLevel.WRITE_CAUTION, "54", "14FFFFFF", "UDS ClearDiagnosticInformation targeting all fault groups (FFFF FFFF).", listOf("uds", "clear", "dtc", "erase")),

        // UDS Bootloader / Flash Services
        ObdCommandSpec("1002", "UDS Programming Session", CommandCategory.UDS_FLASH, CommandRiskLevel.FLASH_CRITICAL, "50 02 / 7F 10 22", "1002", "Requests bootloader Programming Session (requires engine OFF + security).", listOf("flash", "bootloader", "program", "session", "uds", "1002")),
        ObdCommandSpec("2701", "UDS Request Seed", CommandCategory.UDS_FLASH, CommandRiskLevel.FLASH_CRITICAL, "67 01 <seed bytes>", "2701", "Asks ECU for SecurityAccess seed challenge prior to protected writes/flashing.", listOf("flash", "security", "seed", "key", "unlock", "2701")),
        ObdCommandSpec("2702", "UDS Send Security Key", CommandCategory.UDS_FLASH, CommandRiskLevel.FLASH_CRITICAL, "67 02 / 7F 27 35", "2702<KEYHEX>", "Submits OEM-computed SecurityAccess key (wrong key triggers lockout delay).", listOf("flash", "security", "key", "unlock", "2702")),
        ObdCommandSpec("8502", "Disable DTC Setting", CommandCategory.UDS_FLASH, CommandRiskLevel.FLASH_CRITICAL, "C5 02", "8502 (restore 8501)", "Temporarily suppresses fault logging during reprogramming. Restore with 8501.", listOf("flash", "dtc", "off", "suppress", "8502")),
        ObdCommandSpec("340044", "UDS Request Download", CommandCategory.UDS_FLASH, CommandRiskLevel.FLASH_CRITICAL, "74 20 <maxBlock>", "34<FMT><ADDR><SIZE>", "Initiates ECU memory flash download stream (bootloader session required).", listOf("flash", "download", "write", "34", "firmware")),
        ObdCommandSpec("36", "UDS Transfer Data Block", CommandCategory.UDS_FLASH, CommandRiskLevel.FLASH_CRITICAL, "76 <seq>", "36<SEQ><PAYLOAD>", "Streams firmware binary blocks sequentially into ECU bootloader buffer.", listOf("flash", "transfer", "block", "36", "write")),
        ObdCommandSpec("37", "UDS Request Transfer Exit", CommandCategory.UDS_FLASH, CommandRiskLevel.FLASH_CRITICAL, "77", "37", "Closes firmware transfer and prepares ECU checksum verification.", listOf("flash", "exit", "finish", "37")),
        ObdCommandSpec("1101", "UDS ECU Hard Reset", CommandCategory.UDS_FLASH, CommandRiskLevel.WRITE_CAUTION, "51 01", "1101", "Reboots the target ECU module (do only when vehicle is stationary, engine OFF).", listOf("reset", "reboot", "ecu", "hard", "1101", "flash")),
    )

    private val udsNrcDescriptions: Map<String, String> = mapOf(
        "10" to "General Reject",
        "11" to "Service Not Supported by this ECU",
        "12" to "Sub-Function Not Supported",
        "13" to "Incorrect Message Length or Invalid Format",
        "14" to "Response Too Long",
        "21" to "Busy — Repeat Request",
        "22" to "Conditions Not Correct (check ignition ON, engine OFF, park/speed=0)",
        "24" to "Request Sequence Error",
        "31" to "Request Out Of Range (DID/address unsupported)",
        "33" to "Security Access Denied (requires 0x27 Seed/Key unlock)",
        "35" to "Invalid Security Key",
        "36" to "Exceeded Number of Attempts (ECU lockout active)",
        "37" to "Required Time Delay Not Expired",
        "70" to "Upload / Download Not Accepted",
        "71" to "Transfer Data Suspended",
        "72" to "General Programming Failure",
        "73" to "Wrong Block Sequence Counter",
        "78" to "Response Pending (ECU still processing)",
        "7E" to "Sub-Function Not Supported In Active Session",
        "7F" to "Service Not Supported In Active Session",
    )

    fun searchCommands(query: String, category: CommandCategory? = null): List<ObdCommandSpec> {
        val pool = if (category == null) commands else commands.filter { it.category == category }
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return pool
        val qCompact = q.replace(" ", "")
        return pool.mapNotNull { spec ->
            val cmdLower = spec.command.lowercase(Locale.US)
            val titleLower = spec.title.lowercase(Locale.US)
            val descLower = spec.description.lowercase(Locale.US)
            val score = when {
                cmdLower == qCompact -> 100
                cmdLower.startsWith(qCompact) -> 85
                qCompact.startsWith(cmdLower) && cmdLower.length >= 2 -> 75
                cmdLower.contains(qCompact) -> 60
                spec.keywords.any { it == q } -> 55
                spec.keywords.any { it.contains(q) } -> 42
                titleLower.contains(q) -> 38
                descLower.contains(q) -> 20
                else -> 0
            }
            if (score > 0) score to spec else null
        }.sortedWith(compareByDescending<Pair<Int, ObdCommandSpec>> { it.first }.thenBy { it.second.command })
            .map { it.second }
    }

    fun classifyCommandRisk(rawCommand: String): CommandRiskLevel {
        val cmd = rawCommand.trim().uppercase(Locale.US).replace(" ", "")
        if (cmd.isEmpty()) return CommandRiskLevel.SAFE_READ
        return when {
            cmd.startsWith("1002") || cmd.startsWith("1082") || cmd.startsWith("27") || cmd.startsWith("34") ||
                cmd.startsWith("35") || cmd.startsWith("36") || cmd.startsWith("37") ||
                cmd.startsWith("3D") ||
                (cmd.startsWith("85") && !cmd.startsWith("8501") && !cmd.startsWith("8581")) ||
                cmd.startsWith("31") -> CommandRiskLevel.FLASH_CRITICAL
            cmd.startsWith("04") || cmd.startsWith("08") || cmd.startsWith("14") || cmd.startsWith("28") ||
                cmd.startsWith("2E") || cmd.startsWith("2F") || cmd.startsWith("30") || cmd.startsWith("3B") ||
                cmd.startsWith("11") ||
                cmd.startsWith("8501") || cmd.startsWith("8581") || cmd.startsWith("ATSH7C") -> CommandRiskLevel.WRITE_CAUTION
            cmd.startsWith("ATZ") || cmd.startsWith("ATWS") || cmd.startsWith("ATD") ||
                cmd.startsWith("ATPP") || cmd.startsWith("ATWM") || cmd.startsWith("ATSP") ||
                cmd.startsWith("ATSH") || cmd.startsWith("ATH") || cmd.startsWith("ATE") ||
                cmd.startsWith("ATS") || cmd.startsWith("ATL") || cmd.startsWith("10") -> CommandRiskLevel.CONFIG
            else -> CommandRiskLevel.SAFE_READ
        }
    }

    /**
     * Decodes any raw ELM327 / OBD-II / UDS response into a concise, human-readable assistant explanation.
     */
    fun decodeResponseAssistant(txCommand: String, rxRaw: String): String {
        val tx = txCommand.trim().uppercase(Locale.US).replace(" ", "")
        val rx = rxRaw.trim()
        val rxUpper = rx.uppercase(Locale.US)
        val compact = rxUpper.replace("SEARCHING...", "").replace(Regex("[^0-9A-F]"), "")

        if (rx.isBlank()) return "Empty reply — adapter may have timed out or returned no bytes."
        if (rxUpper.contains("NO DATA")) return "NO DATA — ECU did not answer this PID/service (unsupported or wrong header/protocol)."
        if (rxUpper.contains("UNABLE TO CONNECT")) return "Unable to connect to vehicle bus. Confirm ignition ON and try another ATSP protocol."
        if (rxUpper.contains("CAN ERROR")) return "CAN bus error — check OBD-II pin seating, termination, or baud rate (ATSP6 vs ATSP7)."
        if (rxUpper.contains("BUS INIT")) return "Bus initialization issue — K-line/ISO wake-up failed; verify ignition ON."
        if (rxUpper.contains("STOPPED")) return "Command aborted or interrupted by bus activity."
        if (rxUpper == "?") return "Unknown AT command syntax — check the Command Help Assistant below."
        if (rxUpper.contains("ELM327")) return "Adapter reset & identified: $rx"
        if (rxUpper == "OK") return "Command accepted by ELM327 adapter."
        if (tx == "ATRV" || rxUpper.endsWith("V")) {
            val v = ObdPidRegistry.parseAtrvVoltage(rxUpper)
            if (v != null) {
                val note = when {
                    v >= 13.2 -> "Ideal charging / flash-maintainer voltage."
                    v >= 12.2 -> "Healthy resting battery (use maintainer before flashing)."
                    else -> "LOW VOLTAGE — do NOT clear/flash until battery is charged."
                }
                return "Supply Voltage: ${String.format(Locale.US, "%.1f V", v)} · $note"
            }
        }
        if (tx == "ATDP") return "Active vehicle protocol: $rx"
        if (tx == "ATDPN") {
            val proto = ElmProtocolOption.fromAtdpn(rx)
            return "Protocol #${rx.trim()} → ${proto.label} (${proto.regionHint})"
        }

        // UDS Negative Response (7F <service> <NRC>)
        val nrcIdx = compact.indexOf("7F")
        if (nrcIdx >= 0 && compact.length >= nrcIdx + 6) {
            val svc = compact.substring(nrcIdx + 2, nrcIdx + 4)
            val nrc = compact.substring(nrcIdx + 4, nrcIdx + 6)
            val meaning = udsNrcDescriptions[nrc] ?: "Manufacturer-specific NRC"
            return "UDS Negative Response on 0x$svc → NRC 0x$nrc: $meaning"
        }

        // Positive UDS & OBD decoding
        return when {
            compact.startsWith("410C") -> ObdPidRegistry.parseDouble(PidId.RPM, rx)
                ?.let { "Engine RPM = ${it.toInt()} rpm" } ?: "RPM frame received: $rx"
            compact.startsWith("410D") -> ObdPidRegistry.parseDouble(PidId.SPEED, rx)
                ?.let { "Vehicle Speed = ${it.toInt()} km/h" } ?: "Speed frame received."
            compact.startsWith("4105") -> ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, rx)
                ?.let { "Coolant Temp = ${it.toInt()} °C" } ?: "Coolant frame received."
            compact.startsWith("410B") -> ObdPidRegistry.parseDouble(PidId.MAP, rx)
                ?.let {
                    val boostBar = (it - 101.325) / 100.0
                    "Intake MAP = ${it.toInt()} kPa (${String.format(Locale.US, "%+.2f bar", boostBar)} boost/vac)"
                } ?: "MAP frame received."
            compact.startsWith("410F") -> ObdPidRegistry.parseDouble(PidId.IAT, rx)
                ?.let { "Intake Air Temp = ${it.toInt()} °C" } ?: "IAT frame received."
            compact.startsWith("4110") -> ObdPidRegistry.parseDouble(PidId.MAF, rx)
                ?.let { "MAF Airflow = ${String.format(Locale.US, "%.2f g/s", it)}" } ?: "MAF frame received."
            compact.startsWith("4111") -> ObdPidRegistry.parseDouble(PidId.THROTTLE, rx)
                ?.let { "Throttle Position = ${String.format(Locale.US, "%.1f%%", it)}" } ?: "Throttle frame received."
            compact.startsWith("4104") -> ObdPidRegistry.parseDouble(PidId.ENGINE_LOAD, rx)
                ?.let { "Engine Load = ${String.format(Locale.US, "%.1f%%", it)}" } ?: "Load frame received."
            compact.startsWith("4142") -> ObdPidRegistry.parseDouble(PidId.CONTROL_MODULE_VOLTAGE, rx)
                ?.let { "ECU Voltage = ${String.format(Locale.US, "%.2f V", it)}" } ?: "Voltage frame received."
            compact.startsWith("4101") -> VinAndEcuDecoder.decodeMilAndReadiness(rx)?.let {
                "MIL: ${if (it.milOn) "ON" else "OFF"} · DTCs: ${it.storedDtcCount} · Readiness: ${it.completeCount}/${it.supportedCount} complete"
            } ?: "MIL/Readiness frame received."
            compact.startsWith("411C") -> VinAndEcuDecoder.decodeObdStandard(rx)
                ?.let { "OBD Standard: $it" } ?: "OBD standard frame received."
            compact.startsWith("4151") -> VinAndEcuDecoder.decodeFuelType(rx)
                ?.let { "Fuel Type: $it" } ?: "Fuel type frame received."
            compact.startsWith("4100") || compact.startsWith("4120") || compact.startsWith("4140") ->
                "Supported PID bitmask returned (${rx.take(28)})."
            tx == "0902" -> VinAndEcuDecoder.decodeVinResponse(rx)
                ?.let { "VIN: ${it.vin} (${it.shortSummary}, check=${if (it.checkDigitValid == true) "OK" else "FAIL"})" }
                ?: "VIN response received (incomplete multi-frame)."
            tx == "0904" -> VinAndEcuDecoder.decodeMode09Ascii(rx, "04")
                ?.let { "Calibration ID: $it" } ?: "Calibration ID frame received."
            tx == "0906" -> VinAndEcuDecoder.decodeMode09Cvn(rx)
                ?.let { "CVN Checksum: $it" } ?: "CVN frame received."
            tx == "090A" -> VinAndEcuDecoder.decodeMode09Ascii(rx, "0A")
                ?.let { "ECU Name: $it" } ?: "ECU Name frame received."
            compact.startsWith("43") -> formatDtcSummary(rx, DtcMode.STORED_03)
            compact.startsWith("47") -> formatDtcSummary(rx, DtcMode.PENDING_07)
            compact.startsWith("4A") -> formatDtcSummary(rx, DtcMode.PERMANENT_0A)
            compact == "44" -> "Mode 04 accepted — stored & pending DTCs cleared. Re-read 03/07/0101 to verify."
            compact.startsWith("5001") -> "UDS Default Diagnostic Session active (0x01)."
            compact.startsWith("5002") -> "UDS Programming / Bootloader Session active (0x02)!"
            compact.startsWith("5003") -> "UDS Extended Diagnostic Session active (0x03)."
            compact.startsWith("5101") -> "UDS Hard ECU Reset acknowledged."
            compact == "54" -> "UDS ClearDiagnosticInformation succeeded."
            compact.startsWith("62F190") -> decodeUdsAscii(compact.removePrefix("62F190"))
                ?.let { "UDS VIN (F190): $it" } ?: "UDS F190 VIN frame received."
            compact.startsWith("62F187") -> decodeUdsAscii(compact.removePrefix("62F187"))
                ?.let { "UDS OEM Part Number (F187): $it" } ?: "UDS F187 frame received."
            compact.startsWith("62F188") -> decodeUdsAscii(compact.removePrefix("62F188"))
                ?.let { "UDS Software Version (F188): $it" } ?: "UDS F188 frame received."
            compact.startsWith("6701") -> "UDS Security Seed returned: ${compact.removePrefix("6701")} (OEM algorithm required for key)."
            compact.startsWith("6702") -> "UDS SecurityAccess unlocked!"
            compact.startsWith("6E") -> "UDS WriteDataByIdentifier acknowledged."
            compact.startsWith("6F") -> "UDS InputOutputControlByIdentifier acknowledged."
            compact.startsWith("74") -> "UDS RequestDownload accepted — bootloader ready for data blocks."
            compact.startsWith("76") -> "UDS TransferData block ${compact.drop(2).take(2)} acknowledged."
            compact.startsWith("77") -> "UDS RequestTransferExit acknowledged."
            compact.startsWith("7E00") -> "UDS TesterPresent keepalive OK."
            compact.startsWith("C501") -> "UDS DTC logging re-enabled."
            compact.startsWith("C502") -> "UDS DTC logging suppressed for programming."
            else -> "Raw frame received (${rx.length} chars). Tap Ask AI to analyze."
        }
    }

    private fun formatDtcSummary(raw: String, mode: DtcMode): String {
        val codes = DtcDecoder.decodeResponse(mode, raw)
        return if (codes.isEmpty()) "No ${mode.displayLabel} trouble codes reported."
        else "${mode.displayLabel} DTCs: ${codes.joinToString(", ") { it.code }}"
    }

    private fun decodeUdsAscii(hex: String): String? {
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < hex.length) {
            val b = hex.substring(i, i + 2).toIntOrNull(16)
            if (b != null && b in 0x20..0x7E) sb.append(b.toChar())
            i += 2
        }
        return sb.toString().trim().takeIf { it.length >= 2 }
    }
}
