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
     */
    fun decodeUds1902Response(rawResponse: String): List<DtcRecord> {
        val cleaned = rawResponse
            .uppercase()
            .replace("NO DATA", "")
            .replace("SEARCHING...", "")
            .replace(Regex("[^0-9A-F]"), "")
        val idx = cleaned.indexOf("5902")
        if (idx < 0) return emptyList()
        val afterPrefix = cleaned.substring(idx + 4)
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
            val third = "%X".format(a and 0x0F)
            val rest = "%02X".format(b)
            val code = "$typeChar$second$third$rest"
            val mode = when {
                (statusByte and 0x08) != 0 -> DtcMode.STORED_03 // confirmedDTC
                (statusByte and 0x04) != 0 -> DtcMode.PENDING_07 // pendingDTC
                (statusByte and 0x80) != 0 -> DtcMode.PERMANENT_0A // warningIndicatorRequested
                else -> DtcMode.PENDING_07
            }
            val (system, description) = DtcDecoder.lookup(code)
            if (records.none { it.code == code && it.mode == mode }) {
                records.add(DtcRecord(code = code, mode = mode, description = description, system = system))
            }
        }
        return records
    }
}
