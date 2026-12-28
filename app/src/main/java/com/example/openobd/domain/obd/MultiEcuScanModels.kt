package com.example.openobd.domain.obd

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DtcSeverity(
    val label: String,
    val rank: Int,
    val shortAdvice: String,
) {
    CRITICAL(
        label = "Critical",
        rank = 4,
        shortAdvice = "Safety or severe damage risk — avoid driving until inspected.",
    ),
    HIGH(
        label = "High",
        rank = 3,
        shortAdvice = "Drivability or powertrain fault — diagnose and repair soon.",
    ),
    MODERATE(
        label = "Moderate",
        rank = 2,
        shortAdvice = "Emissions or efficiency issue — schedule service.",
    ),
    INFO(
        label = "Info",
        rank = 1,
        shortAdvice = "Advisory or minor subsystem code — monitor and verify.",
    ),
}

enum class EcuModuleScanStatus(val label: String) {
    PENDING("QUEUED"),
    SCANNING("SCANNING"),
    CLEAN("CLEAN"),
    FAULTS_FOUND("FAULTS"),
    NO_RESPONSE("NO RESP"),
}

data class EcuModuleTarget(
    val id: String,
    val name: String,
    val category: String,
    val txHeader: String,
    val rxHeader: String,
    val supportsObdModes: Boolean = false,
)

data class ModuleDtcFinding(
    val moduleId: String,
    val moduleName: String,
    val dtc: DtcRecord,
    val severity: DtcSeverity,
    val actionGuidance: String,
)

data class EcuModuleScanResult(
    val module: EcuModuleTarget,
    val status: EcuModuleScanStatus,
    val findings: List<ModuleDtcFinding> = emptyList(),
    val responseMs: Long = 0L,
    val rawSummary: String = "",
) {
    val worstSeverity: DtcSeverity?
        get() = findings.maxByOrNull { it.severity.rank }?.severity
}

data class FullVehicleScanReport(
    val startedAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null,
    val isScanning: Boolean = false,
    val progressFraction: Float = 0f,
    val currentModuleName: String = "",
    val vehicleLabel: String = "Vehicle",
    val protocolName: String = "AUTO",
    val modules: List<EcuModuleScanResult> = emptyList(),
    val isLoggedToHistory: Boolean = false,
) {
    val allFindings: List<ModuleDtcFinding>
        get() = modules
            .flatMap { it.findings }
            .sortedWith(compareByDescending<ModuleDtcFinding> { it.severity.rank }.thenBy { it.moduleId }.thenBy { it.dtc.code })

    val respondingCount: Int
        get() = modules.count { it.status == EcuModuleScanStatus.CLEAN || it.status == EcuModuleScanStatus.FAULTS_FOUND }

    val cleanCount: Int
        get() = modules.count { it.status == EcuModuleScanStatus.CLEAN }

    val faultModuleCount: Int
        get() = modules.count { it.status == EcuModuleScanStatus.FAULTS_FOUND }

    val criticalCount: Int get() = allFindings.count { it.severity == DtcSeverity.CRITICAL }
    val highCount: Int get() = allFindings.count { it.severity == DtcSeverity.HIGH }
    val moderateCount: Int get() = allFindings.count { it.severity == DtcSeverity.MODERATE }
    val infoCount: Int get() = allFindings.count { it.severity == DtcSeverity.INFO }

    val healthScore: Int
        get() {
            if (modules.isEmpty() || respondingCount == 0) return 0
            val penalty = criticalCount * 28 + highCount * 14 + moderateCount * 6 + infoCount * 2
            return (100 - penalty).coerceIn(0, 100)
        }

    val durationSec: Double
        get() = completedAtMs?.let { ((it - startedAtMs) / 1000.0).coerceAtLeast(0.0) } ?: 0.0

    fun buildHistorySummaryText(): String {
        val findings = allFindings
        return buildString {
            append("Full-Vehicle Scan: $respondingCount/${modules.size} ECUs responded, ")
            append("$cleanCount clean, $faultModuleCount with faults. Health $healthScore/100. ")
            append("Severity: C:$criticalCount H:$highCount M:$moderateCount I:$infoCount.")
            if (findings.isNotEmpty()) {
                append(" Codes: ")
                append(findings.joinToString(", ") { "[${it.moduleId}:${it.severity.label}] ${it.dtc.code}" })
            }
        }
    }

    fun buildShareReportText(): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(completedAtMs ?: startedAtMs))
        return buildString {
            appendLine("=== OPENOBD AI FULL-VEHICLE ECU SCAN ===")
            appendLine("Vehicle : $vehicleLabel")
            appendLine("Date    : $dateStr")
            appendLine("Protocol: $protocolName")
            appendLine("Health  : $healthScore / 100 ($respondingCount/${modules.size} ECUs responded)")
            appendLine("Summary : Critical $criticalCount | High $highCount | Moderate $moderateCount | Info $infoCount")
            appendLine("----------------------------------------")
            for (m in modules) {
                appendLine("[${m.module.id}] ${m.module.name} (${m.module.txHeader}→${m.module.rxHeader}): ${m.status.label} (${m.responseMs} ms)")
                for (f in m.findings) {
                    appendLine("   • ${f.severity.label.uppercase()} | ${f.dtc.code} (${f.dtc.mode.displayLabel}) — ${f.dtc.description}")
                    appendLine("     Action: ${f.actionGuidance}")
                }
            }
        }.trimEnd()
    }
}

enum class EcuScanProfile(
    val label: String,
    val shortLabel: String,
    val summary: String,
    val canBitrateKbps: Int = 500,
    val modules: List<EcuModuleTarget>,
) {
    STANDARD_ISO(
        label = "Standard ISO 14229",
        shortLabel = "ISO",
        summary = "Generic 11-bit UDS sweep (ECM 7E0, TCM 7E1, ABS 7E2, SRS 7E3, EPS 7E4, BCM 7C0, IPC 720)",
        modules = MultiEcuScannerCatalog.DEFAULT_MODULES,
    ),
    MARUTI_SUZUKI_INDIA(
        label = "Maruti Suzuki (UDS)",
        shortLabel = "Suzuki",
        summary = "Standard UDS addressing for Swift, Baleno, Fronx, Dzire, Brezza & Grand Vitara (0x7E0, 0x760, 0x720, 0x7A0)",
        modules = listOf(
            EcuModuleTarget("ECM", "Engine Control (ECM)", "Powertrain", "7E0", "7E8", supportsObdModes = true),
            EcuModuleTarget("TCM", "AMT / AT Transmission", "Powertrain", "7E1", "7E9", supportsObdModes = false),
            EcuModuleTarget("ABS", "ABS / ESP Module", "Chassis", "760", "768", supportsObdModes = false),
            EcuModuleTarget("IPC", "Instrument Cluster", "Body", "720", "728", supportsObdModes = false),
            EcuModuleTarget("BCM", "Body Control Module", "Body", "7A0", "7A8", supportsObdModes = false),
            EcuModuleTarget("AUX", "Secondary OBD Unit", "Other", "7E2", "7EA", supportsObdModes = false),
        ),
    ),
    HYUNDAI_KIA_UDS(
        label = "Hyundai / Kia (UDS)",
        shortLabel = "Hyundai",
        summary = "Combines standard UDS (0x7E0/760/720/7A0) with Caruspex Hyundai/Kia ECUs (ESC 7D1, MDPS 7D4, SRS 7D2, BMS 7E4)",
        modules = listOf(
            EcuModuleTarget("ECM", "Engine Control (ECM)", "Powertrain", "7E0", "7E8", supportsObdModes = true),
            EcuModuleTarget("TCM", "Transmission (TCM)", "Powertrain", "7E1", "7E9", supportsObdModes = false),
            EcuModuleTarget("ABS", "ABS / Brakes (Std)", "Chassis", "760", "768", supportsObdModes = false),
            EcuModuleTarget("ESC", "Brakes & ESC (H/K)", "Chassis", "7D1", "7D9", supportsObdModes = false),
            EcuModuleTarget("MDPS", "Power Steering (MDPS)", "Chassis", "7D4", "7DC", supportsObdModes = false),
            EcuModuleTarget("SRS", "Airbag / SRS (H/K)", "Safety", "7D2", "7DA", supportsObdModes = false),
            EcuModuleTarget("IPC", "Instrument Cluster", "Body", "720", "728", supportsObdModes = false),
            EcuModuleTarget("BCM", "Body Control (BCM)", "Body", "7A0", "7A8", supportsObdModes = false),
            EcuModuleTarget("HVAC", "Climate Control", "Comfort", "7B3", "7BB", supportsObdModes = false),
            EcuModuleTarget("BMS", "EV / Hybrid BMS", "High Voltage", "7E4", "7EC", supportsObdModes = false),
        ),
    ),
    TOYOTA_LEXUS_UDS(
        label = "Toyota / Lexus (UDS)",
        shortLabel = "Toyota",
        summary = "Caruspex Toyota addressing (ECM 7E0, TCM 7E1, ABS/VSC 7B0, Airbag 780, Cluster 7C0, BCM 750)",
        modules = listOf(
            EcuModuleTarget("ECM", "Engine Control (ECM)", "Powertrain", "7E0", "7E8", supportsObdModes = true),
            EcuModuleTarget("TCM", "Transmission (TCM)", "Powertrain", "7E1", "7E9", supportsObdModes = false),
            EcuModuleTarget("ABS", "ABS / VSC Brakes", "Chassis", "7B0", "7B8", supportsObdModes = false),
            EcuModuleTarget("SRS", "Airbag / SRS", "Safety", "780", "788", supportsObdModes = false),
            EcuModuleTarget("IPC", "Combination Meter", "Body", "7C0", "7C8", supportsObdModes = false),
            EcuModuleTarget("BCM", "Main Body ECU", "Body", "750", "758", supportsObdModes = false),
        ),
    ),
    MAHINDRA_TATA_INDIA(
        label = "Mahindra / Tata (UDS)",
        shortLabel = "Mah/Tata",
        summary = "Standard UDS addressing for Indian SUV & EV platforms (0x7E0, 0x760, 0x720, 0x7A0 + EV BMS 0x7E4)",
        modules = listOf(
            EcuModuleTarget("ECM", "Engine / VCU (ECM)", "Powertrain", "7E0", "7E8", supportsObdModes = true),
            EcuModuleTarget("TCM", "Transmission (TCM)", "Powertrain", "7E1", "7E9", supportsObdModes = false),
            EcuModuleTarget("ABS", "ABS / ESP Module", "Chassis", "760", "768", supportsObdModes = false),
            EcuModuleTarget("IPC", "Instrument Cluster", "Body", "720", "728", supportsObdModes = false),
            EcuModuleTarget("BCM", "Body Control (BCM)", "Body", "7A0", "7A8", supportsObdModes = false),
            EcuModuleTarget("SRS", "Airbag / Aux", "Safety", "7E2", "7EA", supportsObdModes = false),
            EcuModuleTarget("BMS", "EV Battery (BMS)", "High Voltage", "7E4", "7EC", supportsObdModes = false),
        ),
    ),
    ;

    companion object {
        fun suggestForVehicle(vehicleLabel: String, wmi: String = ""): EcuScanProfile {
            val l = com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(vehicleLabel).lowercase(Locale.US)
            val w = wmi.trim().uppercase(Locale.US)
            return when {
                w in setOf("MA3", "MBH", "MA4", "TSM", "JS1", "JS2", "JS3") ||
                    "suzuki" in l || "maruti" in l -> MARUTI_SUZUKI_INDIA
                w in setOf("MAL", "MZB", "KMH", "KM8", "KNA", "KND", "KNE", "5NP", "5NM", "5XX", "5XY", "U5Y", "TMA", "NLH") ||
                    "hyundai" in l || "kia" in l || "genesis" in l -> HYUNDAI_KIA_UDS
                w in setOf("MBJ", "JT2", "JT3", "JTD", "JTE", "JTM", "JTN", "JTH", "JTJ", "MR0", "NMT", "SB1", "4T1", "4T3", "5TD", "5TF", "5YF") ||
                    "toyota" in l || "lexus" in l -> TOYOTA_LEXUS_UDS
                w in setOf("MA1", "MAT", "MB7") ||
                    "mahindra" in l || "tata" in l -> MAHINDRA_TATA_INDIA
                else -> STANDARD_ISO
            }
        }
    }
}

/**
 * Generates strictly READ-ONLY Kali Linux SocketCAN + TKD01 SLCAN + CaringCaribou (`cc.py`)
 * companion commands tailored to the active [EcuScanProfile].
 * Never emits brute-force, security-access unlock, fuzzing, or ECU write commands.
 */
object CaringCaribouScriptBuilder {
    fun buildReadOnlyScript(profile: EcuScanProfile, interfaceName: String = "can0", serialDevice: String = "/dev/ttyACM0"): String {
        val slcanFlag = when (profile.canBitrateKbps) {
            250 -> "-s5"
            1000 -> "-s8"
            else -> "-s6"
        }
        return buildString {
            appendLine("# OpenOBD AI · Read-Only Kali Linux / CaringCaribou Companion (${profile.label})")
            appendLine("# SAFETY: Strictly read-only discovery, DTC reads & DID checks. ZERO writes/fuzz/unlocks.")
            appendLine()
            appendLine("# 1) Bring up reflashed TKD01 / CANable via SLCAN (-o open, -c close, $slcanFlag = ${profile.canBitrateKbps} kbps)")
            appendLine("sudo slcand -o -c $slcanFlag $serialDevice $interfaceName && sudo ip link set up $interfaceName")
            appendLine()
            appendLine("# 2) Passive listen-only capture -> import capture.log back into OpenOBD AI CAN Sniffer (opendbc)")
            appendLine("candump -L $interfaceName > capture.log")
            appendLine()
            appendLine("# 3) CaringCaribou read-only UDS module discovery")
            appendLine("caringcaribou -i $interfaceName uds discovery")
            appendLine()
            appendLine("# 4) Read DTCs & VIN (read-only) for ${profile.label}:")
            profile.modules.forEach { m ->
                appendLine("# ${m.id} — ${m.name}")
                appendLine("caringcaribou -i $interfaceName uds read_dtcs 0x${m.txHeader} 0x${m.rxHeader}")
            }
            appendLine()
            appendLine("# 5) Read common IDs on Engine (0x7E0 -> 0x7E8)")
            appendLine("caringcaribou -i $interfaceName uds dump_dids 0x7E0 0x7E8")
        }.trimEnd()
    }
}

object MultiEcuScannerCatalog {
    val DEFAULT_MODULES: List<EcuModuleTarget> = listOf(
        EcuModuleTarget("ECM", "Engine Control Module", "Powertrain", "7E0", "7E8", supportsObdModes = true),
        EcuModuleTarget("TCM", "Transmission Control", "Powertrain", "7E1", "7E9", supportsObdModes = false),
        EcuModuleTarget("ABS", "ABS / Stability (ESP)", "Chassis", "7E2", "7EA", supportsObdModes = false),
        EcuModuleTarget("SRS", "Airbag / Restraints", "Safety", "7E3", "7EB", supportsObdModes = false),
        EcuModuleTarget("EPS", "Electric Power Steering", "Chassis", "7E4", "7EC", supportsObdModes = false),
        EcuModuleTarget("HVAC", "Climate Control", "Comfort", "7E5", "7ED", supportsObdModes = false),
        EcuModuleTarget("BMS", "Hybrid / EV Battery", "High Voltage", "7E6", "7EE", supportsObdModes = false),
        EcuModuleTarget("BCM", "Body Control Module", "Body", "7C0", "7C8", supportsObdModes = false),
        EcuModuleTarget("IPC", "Instrument Cluster", "Body", "720", "728", supportsObdModes = false),
    )
}

object DtcSeverityClassifier {

    fun classify(dtc: DtcRecord, moduleId: String = "ECM"): Pair<DtcSeverity, String> {
        val code = dtc.code.trim().uppercase()
        var severity = baseSeverity(code, moduleId)
        // Downgrade non-critical pending faults by one step so confirmed issues stand out clearly
        if (dtc.mode == DtcMode.PENDING_07 && severity == DtcSeverity.HIGH) {
            severity = DtcSeverity.MODERATE
        }
        val advice = specificAdvice(code, severity)
        return severity to advice
    }

    private fun baseSeverity(code: String, moduleId: String): DtcSeverity {
        return when {
            // Overheating, oil pressure, active/multiple misfires, fuel rail loss
            code == "P0217" || code == "P0087" || code == "P0300" ||
                code.matches(Regex("P030[1-8]")) ||
                code.matches(Regex("P052[0-4]")) -> DtcSeverity.CRITICAL

            // Airbag / SRS deployment or restraint system faults
            code.startsWith("B00") || moduleId == "SRS" && code.startsWith("B") -> DtcSeverity.CRITICAL

            // ABS wheel speed / stability / hydraulic faults
            code.startsWith("C00") || code.startsWith("C01") -> DtcSeverity.CRITICAL

            // Critical CAN bus communication loss with core modules
            code in setOf("U0100", "U0101", "U0121", "U0140", "U0151") -> DtcSeverity.CRITICAL

            // Diesel DPF blockage / severe soot or ash accumulation
            code == "P2463" || code == "P242F" -> DtcSeverity.HIGH
            code == "P2002" || code == "P2452" || code == "P2453" -> DtcSeverity.MODERATE

            // Charging, crank/cam timing, transmission, fuel trims, MAF/MAP, ECT circuit
            code in setOf("P0562", "P0563", "P0335", "P0340", "P0118") -> DtcSeverity.HIGH
            code.startsWith("P07") || code.startsWith("P08") -> DtcSeverity.HIGH
            code in setOf("P0171", "P0172", "P0174", "P0175") -> DtcSeverity.HIGH
            code.startsWith("P010") -> DtcSeverity.HIGH
            code.startsWith("U0") -> DtcSeverity.HIGH
            code.startsWith("C") -> DtcSeverity.HIGH

            // Emissions, O2, catalyst, EGR, EVAP, thermostat, idle speed
            code.startsWith("P04") || code.startsWith("P013") || code.startsWith("P014") ||
                code.startsWith("P015") || code.startsWith("P016") ||
                code == "P0128" || code == "P0507" || code == "P0506" -> DtcSeverity.MODERATE

            // Minor / body comfort / unknown vendor codes
            code.startsWith("B1") || code.startsWith("B2") -> DtcSeverity.INFO
            else -> DtcSeverity.MODERATE
        }
    }

    private fun specificAdvice(code: String, severity: DtcSeverity): String = when {
        code == "P2463" -> "Run a stationary DPF Service Regeneration immediately once engine is warmed up (≥ 65 °C)."
        code == "P242F" -> "Oil ash load is high — DPF requires professional ash cleaning or replacement, then sensor reset."
        code == "P2002" -> "Inspect DPF soot load, differential pressure hoses, and perform a highway/service regeneration."
        code == "P2452" || code == "P2453" -> "Check DPF differential pressure sensor silicone hoses for cracks, blockage, or moisture."
        code == "P0217" -> "Pull over safely and shut off engine. Inspect coolant level, radiator fans, and thermostat."
        code.matches(Regex("P030[0-8]")) -> "Avoid hard acceleration to protect the catalytic converter. Inspect plugs, coils, and injectors."
        code.startsWith("B00") -> "Airbag/SRS restraint fault — have airbag system diagnosed before next trip."
        code.startsWith("C00") -> "ABS/stability control impaired — check wheel speed sensor, wiring, and hub ring."
        code in setOf("U0100", "U0101", "U0121", "U0140") -> "Check battery voltage, ground straps, CAN termination, and module connectors."
        code == "P0562" -> "Test battery resting voltage and alternator charging output (13.8–14.6 V running)."
        code in setOf("P0171", "P0174") -> "Inspect intake vacuum hoses, PCV valve, MAF sensor cleanliness, and fuel pressure."
        code.startsWith("P010") -> "Inspect MAF/MAP connector, air filter seating, and live airflow vs load readings."
        code.startsWith("P07") -> "Check transmission fluid level/condition and scan TCM live slip/solenoid data."
        code == "P0420" || code == "P0430" -> "Verify upstream vs downstream O2 waveforms before replacing the catalytic converter."
        code == "P0128" -> "Verify coolant warm-up curve; thermostat is likely stuck open."
        else -> severity.shortAdvice
    }

    /**
     * Decodes ISO 14229 UDS Service 0x19 Subfunction 0x02 (ReportDTCByStatusMask) frames:
     * Format: 59 02 <statusAvailabilityMask> [<hi> <mid> <lo> <statusByte> ...]
     * Properly strips ISO-TP frame indices (0:, 1:, 2:) & length headers (00E) and rejects 7F NRCs.
     */
    fun decodeUds1902Response(rawResponse: String, makeHint: String? = null): List<DtcRecord> {
        val rawUpper = rawResponse.uppercase(Locale.US)
            .replace("NO DATA", "")
            .replace("SEARCHING...", "")
            .replace("STOPPED", "")
        // Strip ISO-TP frame indices ("0:", "1:", "2:") and standalone 3-hex-char length headers ("00E")
        val strippedLines = rawUpper
            .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")
            .replace(Regex("\\b[0-9A-F]:"), " ")
            .replace(Regex("(?m)^\\s*0[0-9A-F]{2}\\s*$"), "")
            .split(Regex("[\r\n]+"))
            .map { line ->
                // Also drop leading 11-bit (7E8) or 29-bit (18DAF1xx) header if echoed on line
                val clean = line.replace(Regex("[^0-9A-F]"), "")
                when {
                    clean.length >= 11 && clean.startsWith("18DAF1") -> clean.substring(8)
                    clean.length >= 5 && clean.matches(Regex("^7[0-9A-F][8-F].*")) -> clean.substring(3)
                    else -> clean
                }
            }
            .filter { it.isNotEmpty() }
        if (strippedLines.isEmpty()) return emptyList()
        val joined = strippedLines.joinToString("")
        // Reject pure negative responses (7F 19 xx)
        if (joined.startsWith("7F19") && !joined.contains("5902")) return emptyList()
        val idx = joined.indexOf("5902")
        if (idx < 0) return emptyList()
        val afterPrefix = joined.substring(idx + 4)
        // Require at least 1 byte availability mask (2 hex chars)
        if (afterPrefix.length < 2) return emptyList()
        val dtcPayload = afterPrefix.substring(2)
        val records = mutableListOf<DtcRecord>()
        var i = 0
        while (i + 7 < dtcPayload.length) {
            val highMid = dtcPayload.substring(i, i + 4)
            val statusByte = dtcPayload.substring(i + 6, i + 8).toIntOrNull(16) ?: 0
            i += 8
            if (highMid == "0000") continue
            val a = highMid.substring(0, 2).toIntOrNull(16) ?: continue
            val b = highMid.substring(2, 4).toIntOrNull(16) ?: continue
            val typeChar = when ((a ushr 6) and 0x03) {
                0 -> 'P'
                1 -> 'C'
                2 -> 'B'
                else -> 'U'
            }
            val second = (a ushr 4) and 0x03
            val third = "%X".format(Locale.US, a and 0x0F)
            val rest = "%02X".format(Locale.US, b)
            val code = "$typeChar$second$third$rest"
            // ISO 14229 status bits: 0x01 testFailed (active fault), 0x08 confirmedDTC, 0x80 MIL requested
            // -> STORED_03 (never downgrade active testFailed to PENDING_07 or mislabel MIL bit as PERMANENT_0A!).
            // 0x04 pendingDTC -> PENDING_07.
            val mode = when {
                (statusByte and 0x08) != 0 || (statusByte and 0x01) != 0 || (statusByte and 0x80) != 0 -> DtcMode.STORED_03
                (statusByte and 0x04) != 0 -> DtcMode.PENDING_07
                else -> DtcMode.PENDING_07
            }
            val (system, description) = DtcDecoder.lookup(code, makeHint)
            if (records.none { it.code == code && it.mode == mode }) {
                records.add(DtcRecord(code = code, mode = mode, description = description, system = system))
            }
        }
        return records
    }
}
