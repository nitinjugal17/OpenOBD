package com.example.openobd.domain.obd

import com.example.openobd.domain.transport.BleLinkDiagnostics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class AuditVerdict(val label: String) {
    PASS("PASS"),
    WARN("WARN"),
    MISMATCH("MISMATCH"),
    NO_DATA("NO DATA"),
    ERROR("ERROR"),
}

data class ObdProtocolSpec(
    val code: String,
    val name: String,
    val busType: String,
    val bitrate: String,
    val headerBits: String,
    val isAutoDetected: Boolean,
    val vehicleNotes: String,
)

data class CaptureFrameEntry(
    val timestampMs: Long,
    val command: String,
    val rawReply: String,
    val latencyMs: Long,
    val status: String, // "OK" | "NO_DATA" | "NEG_7F" | "TIMEOUT" | "ERROR"
)

data class SensorDecodeCheck(
    val command: String,
    val label: String,
    val formula: String,
    val rawReply: String,
    val payloadHex: String,
    val primaryValue: String,
    val catalogValue: String,
    val unit: String,
    val latencyMs: Long,
    val verdict: AuditVerdict,
    val note: String,
)

data class LiveCaptureReport(
    val startedAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null,
    val isRunning: Boolean = false,
    val adapterName: String = "",
    val transportLabel: String = "",
    val isSimulator: Boolean = false,
    val adapterVersion: String = "—",
    val batteryVoltageV: Double? = null,
    val protocolSpec: ObdProtocolSpec = LiveCaptureProtocolAnalyzer.decodeProtocolCode("", ""),
    val supportedPidCount: Int = 0,
    val supportedPidsHex: List<String> = emptyList(),
    val bleDiagnostics: BleLinkDiagnostics? = null,
    val frames: List<CaptureFrameEntry> = emptyList(),
    val sensorChecks: List<SensorDecodeCheck> = emptyList(),
    val summaryNote: String = "",
) {
    val passCount: Int get() = sensorChecks.count { it.verdict == AuditVerdict.PASS }
    val warnCount: Int get() = sensorChecks.count { it.verdict == AuditVerdict.WARN }
    val mismatchCount: Int get() = sensorChecks.count { it.verdict == AuditVerdict.MISMATCH }
    val noDataCount: Int get() = sensorChecks.count { it.verdict == AuditVerdict.NO_DATA || it.verdict == AuditVerdict.ERROR }
    val avgLatencyMs: Long
        get() = if (frames.isEmpty()) 0L else frames.map { it.latencyMs }.average().toLong()

    fun buildShareReportText(): String = buildString {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(completedAtMs ?: startedAtMs))
        appendLine("=== OPENOBD AI LIVE PROTOCOL & SENSOR DECODE REPORT ===")
        appendLine("Time     : $ts")
        appendLine("Adapter  : $adapterName ($transportLabel)${if (isSimulator) " [SIMULATOR]" else ""}")
        appendLine("Firmware : $adapterVersion")
        appendLine("Protocol : [${protocolSpec.code}] ${protocolSpec.name} (${protocolSpec.bitrate}, ${protocolSpec.headerBits})")
        appendLine("Battery  : ${batteryVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}")
        appendLine("PIDs     : $supportedPidCount supported · avg latency ${avgLatencyMs} ms")
        appendLine("Audit    : $passCount pass · $warnCount warn · $mismatchCount mismatch · $noDataCount no-data/err")
        bleDiagnostics?.let { b ->
            appendLine("BLE GATT : svc=${b.serviceUuid} | tx=${b.writeCharUuid} (${b.writeMode}) | rx=${b.notifyCharUuid} (${b.notifyMode}) | mtuPayload=${b.negotiatedMtuPayload}B | cccd=${b.cccdEnabled} | TX=${b.txBytes}B RX=${b.rxBytes}B")
        }
        appendLine("--------------------------------------------------------")
        appendLine("SENSOR DECODING AUDIT:")
        sensorChecks.forEach { c ->
            appendLine("• ${c.command} ${c.label}: [${c.verdict.label}] ${c.primaryValue} ${c.unit} (cat=${c.catalogValue}) | HEX=${c.payloadHex.ifBlank { "—" }} | ${c.formula} | ${c.latencyMs}ms | ${c.note}")
        }
        appendLine("--------------------------------------------------------")
        appendLine("RAW TX -> RX LOG (${frames.size} frames):")
        frames.forEach { f ->
            val singleLine = f.rawReply.replace('\n', ' ').replace('\r', ' ').trim()
            appendLine("> ${f.command} [${f.status}, ${f.latencyMs}ms] => $singleLine")
        }
    }.trimEnd()
}

/**
 * Pure-Kotlin live capture protocol decoder and dual-parser sensor verification engine.
 * Cross-checks [ObdPidRegistry] against [ComprehensiveSensorCatalog] on every real or
 * simulated response to surface odd-nibble glitches, negative 7F frames, formula drift,
 * and implausible sensor values immediately.
 */
object LiveCaptureProtocolAnalyzer {

    fun decodeProtocolCode(rawAtdpn: String, rawAtdp: String): ObdProtocolSpec {
        val cleanN = rawAtdpn.uppercase(Locale.US)
            .replace("SEARCHING...", "")
            .replace(Regex("[^0-9A-C]"), "")
        val auto = cleanN.startsWith("A") && cleanN.length >= 2
        val digit = when {
            auto -> cleanN.substring(1, 2)
            cleanN.isNotEmpty() -> cleanN.takeLast(1)
            else -> ""
        }
        val atdpClean = rawAtdp.replace('\r', ' ').replace('\n', ' ').trim()
        return when (digit) {
            "1" -> ObdProtocolSpec("1", "SAE J1850 PWM", "PWM", "41.6 kbps", "3-byte header", auto, "Classic Ford (pre-2008). Cheap ELM clones often omit PWM hardware.")
            "2" -> ObdProtocolSpec("2", "SAE J1850 VPW", "VPW", "10.4 kbps", "3-byte header", auto, "Classic GM/Chrysler (pre-2008). Requires J1850 transceiver chip.")
            "3" -> ObdProtocolSpec("3", "ISO 9141-2", "K-Line", "10.4 kbps", "5-baud init", auto, "Pre-2008 Honda/Toyota/Euro/Asian. Fake v2.1 clones often fail 5-baud init.")
            "4" -> ObdProtocolSpec("4", "ISO 14230-4 KWP2000 (5-baud)", "K-Line", "10.4 kbps", "5-baud init", auto, "Early 2000s Asian/Euro KWP2000 ECUs (e.g. older Maruti/Hyundai/VW).")
            "5" -> ObdProtocolSpec("5", "ISO 14230-4 KWP2000 (Fast Init)", "K-Line", "10.4 kbps", "25ms fast init", auto, "Common on pre-CAN Indian & Euro ECUs (supports Pro → KWP2000 setup).")
            "6" -> ObdProtocolSpec("6", "ISO 15765-4 CAN (11-bit, 500k)", "CAN", "500 kbps", "11-bit (7E0→7E8)", auto, "Most common modern protocol (2008+ petrol/diesel, Maruti, Hyundai, Toyota, VW).")
            "7" -> ObdProtocolSpec("7", "ISO 15765-4 CAN (29-bit, 500k)", "CAN", "500 kbps", "29-bit (18DA00F1)", auto, "Common on Honda HDS VCAN, FCA, Volvo & newer extended-header ECUs.")
            "8" -> ObdProtocolSpec("8", "ISO 15765-4 CAN (11-bit, 250k)", "CAN", "250 kbps", "11-bit", auto, "Less common passenger 250 kbps CAN / certain hybrid & fleet ECUs.")
            "9" -> ObdProtocolSpec("9", "ISO 15765-4 CAN (29-bit, 250k)", "CAN", "250 kbps", "29-bit", auto, "Commercial, heavy-duty & specialty 250 kbps CAN buses.")
            "A" -> ObdProtocolSpec("A", "SAE J1939 CAN", "J1939", "250 kbps", "29-bit PGN", auto, "Commercial trucks/buses/agricultural machinery (standard J1939 PGNs).")
            "B" -> ObdProtocolSpec("B", "USER1 CAN (11-bit, 125k)", "CAN", "125 kbps", "11-bit", auto, "Custom MS-CAN / low-speed body bus (e.g. Ford/Mazda interior CAN).")
            "C" -> ObdProtocolSpec("C", "USER2 CAN (11-bit, 50k)", "CAN", "50 kbps", "11-bit", auto, "Custom single-wire / fault-tolerant body bus.")
            else -> ObdProtocolSpec(
                code = if (digit.isNotEmpty()) digit else "0",
                name = if (atdpClean.isNotBlank() && !atdpClean.equals("ERROR", true)) atdpClean else "AUTO / Not locked yet",
                busType = if (atdpClean.contains("CAN", true)) "CAN" else if (atdpClean.contains("ISO", true) || atdpClean.contains("KWP", true)) "K-Line" else "Unknown",
                bitrate = if (atdpClean.contains("500")) "500 kbps" else if (atdpClean.contains("250")) "250 kbps" else "—",
                headerBits = if (atdpClean.contains("29")) "29-bit" else if (atdpClean.contains("11")) "11-bit" else "—",
                isAutoDetected = auto || digit.isEmpty(),
                vehicleNotes = "Ignition ON + engine awake is required for AUTO protocol locking.",
            )
        }
    }

    fun classifyReplyStatus(rawReply: String): String {
        val u = rawReply.trim().uppercase(Locale.US)
        return when {
            u.isEmpty() || u == "TIMEOUT" -> "TIMEOUT"
            u == "DISCONNECTED" -> "ERROR"
            u.contains("7F") && Regex("""7F[0-9A-F]{4}""").containsMatchIn(u.replace(" ", "")) && !u.contains("41") && !u.contains("62") -> "NEG_7F"
            u.contains("NO DATA") -> "NO_DATA"
            u.contains("ERROR") || u.contains("UNABLE") || u == "?" -> "ERROR"
            else -> "OK"
        }
    }

    fun auditSensorResponse(
        pid: PidId,
        rawReply: String,
        latencyMs: Long,
        unitSystem: com.example.openobd.domain.anomaly.UnitSystem = com.example.openobd.domain.anomaly.UnitSystem.METRIC,
    ): SensorDecodeCheck {
        val spec = ComprehensiveSensorCatalog.MODE_01_SPECS[pid.pidByte]
        val formula = spec?.formulaNote ?: "SAE J1979 Mode 01"
        val status = classifyReplyStatus(rawReply)
        val unitTarget = EcuModuleTarget("ECM", "Engine Control Module", "Powertrain", "7E0", "7E8", supportsObdModes = true)

        val primaryVal = ObdPidRegistry.parseDouble(pid, rawReply)
        val catalogRec = ComprehensiveSensorCatalog.decodeMode01(unitTarget, pid.pidByte, rawReply, unitSystem)

        if (primaryVal == null && catalogRec?.status != SensorDecodeStatus.DECODED) {
            val verdict = if (status == "NO_DATA" || status == "TIMEOUT") AuditVerdict.NO_DATA else AuditVerdict.ERROR
            return SensorDecodeCheck(
                command = pid.command,
                label = pid.label,
                formula = formula,
                rawReply = rawReply.trim(),
                payloadHex = catalogRec?.payloadHex.orEmpty(),
                primaryValue = "—",
                catalogValue = "—",
                unit = defaultUnit(pid),
                latencyMs = latencyMs,
                verdict = verdict,
                note = when (status) {
                    "NO_DATA" -> "ECU did not return data for ${pid.command} (unsupported or sleeping)."
                    "TIMEOUT" -> "Adapter timed out waiting for ${pid.command}."
                    "NEG_7F" -> "Negative ECU response (7F 01 xx)."
                    else -> "Invalid/unparseable response."
                },
            )
        }

        val catDouble = catalogRec?.decodedValue
            ?.replace("+", "")
            ?.replace(Regex("[^0-9.-]"), "")
            ?.toDoubleOrNull()
        val primaryFmt = primaryVal?.let { formatPrimary(pid, it) } ?: "—"
        val catFmt = catalogRec?.decodedValue ?: "—"

        // Cross-decoder consistency check (compare in metric base units)
        val mismatch = if (primaryVal != null && catDouble != null && unitSystem == com.example.openobd.domain.anomaly.UnitSystem.METRIC) {
            val tol = when (pid) {
                PidId.RPM, PidId.SPEED, PidId.COOLANT_TEMP, PidId.IAT, PidId.MAP -> 1.1
                PidId.MAF, PidId.CONTROL_MODULE_VOLTAGE -> 0.06
                else -> 0.25
            }
            abs(primaryVal - catDouble) > tol
        } else {
            primaryVal == null || catalogRec?.status != SensorDecodeStatus.DECODED
        }

        val (plausWarn, plausMsg) = if (primaryVal != null) {
            checkPlausibility(pid, primaryVal)
        } else {
            true to "Primary parser rejected value"
        }

        val verdict = when {
            mismatch -> AuditVerdict.MISMATCH
            plausWarn -> AuditVerdict.WARN
            else -> AuditVerdict.PASS
        }
        val note = when {
            mismatch -> "Decoder mismatch: ObdPidRegistry=$primaryFmt vs Catalog=$catFmt."
            plausWarn -> plausMsg
            else -> "Cross-decoder verified & in plausible operating range."
        }
        return SensorDecodeCheck(
            command = pid.command,
            label = pid.label,
            formula = formula,
            rawReply = rawReply.trim(),
            payloadHex = catalogRec?.payloadHex.orEmpty(),
            primaryValue = primaryFmt,
            catalogValue = catFmt,
            unit = catalogRec?.unit?.ifBlank { defaultUnit(pid) } ?: defaultUnit(pid),
            latencyMs = latencyMs,
            verdict = verdict,
            note = note,
        )
    }

    private fun defaultUnit(pid: PidId): String = when (pid) {
        PidId.RPM -> "rpm"
        PidId.SPEED -> "km/h"
        PidId.COOLANT_TEMP, PidId.IAT -> "°C"
        PidId.MAF -> "g/s"
        PidId.MAP -> "kPa"
        PidId.THROTTLE, PidId.ENGINE_LOAD, PidId.STFT_BANK1, PidId.LTFT_BANK1 -> "%"
        PidId.CONTROL_MODULE_VOLTAGE -> "V"
    }

    private fun formatPrimary(pid: PidId, v: Double): String = when (pid) {
        PidId.RPM, PidId.SPEED, PidId.COOLANT_TEMP, PidId.IAT, PidId.MAP -> String.format(Locale.US, "%.0f", v)
        PidId.MAF, PidId.CONTROL_MODULE_VOLTAGE -> String.format(Locale.US, "%.2f", v)
        PidId.STFT_BANK1, PidId.LTFT_BANK1 -> String.format(Locale.US, "%+.1f", v)
        PidId.THROTTLE, PidId.ENGINE_LOAD -> String.format(Locale.US, "%.1f", v)
    }

    private fun checkPlausibility(pid: PidId, v: Double): Pair<Boolean, String> = when (pid) {
        PidId.RPM -> if (v in 0.0..8500.0) false to "OK" else true to "Unusual RPM ($v)"
        PidId.COOLANT_TEMP -> if (v in -20.0..115.0) false to "OK" else true to "Extreme coolant temp ($v°C)"
        PidId.IAT -> if (v in -25.0..95.0) false to "OK" else true to "Extreme intake air temp ($v°C)"
        PidId.CONTROL_MODULE_VOLTAGE -> when {
            v < 11.4 -> true to "Low voltage (<11.4V) — battery weak or discharged"
            v > 15.2 -> true to "High voltage (>15.2V) — check alternator regulator"
            else -> false to "OK"
        }
        PidId.STFT_BANK1, PidId.LTFT_BANK1 ->
            if (abs(v) > 20.0) true to "High fuel trim (${String.format(Locale.US, "%+.1f%%", v)}) — leak/sensor bias?" else false to "OK"
        PidId.MAP -> if (v in 15.0..110.0) false to "OK" else true to "MAP outside NA idle/WOT norm (${v.toInt()} kPa) — boost or sensor check"
        PidId.MAF -> if (v in 0.0..350.0) false to "OK" else true to "MAF unusually high ($v g/s)"
        else -> false to "OK"
    }
}
