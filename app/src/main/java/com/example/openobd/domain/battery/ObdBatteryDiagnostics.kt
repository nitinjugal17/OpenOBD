package com.example.openobd.domain.battery

import java.util.Locale
import kotlin.math.abs

/**
 * Snapshot gathered directly from an OBD-II / ELM327 adapter for battery, starter,
 * alternator, and BMS diagnostics without requiring an external BLE battery clamp.
 */
data class ObdBatterySnapshot(
    val adapterPin16VoltageV: Double? = null,
    val ecuModuleVoltageV: Double? = null,
    val harnessDropV: Double? = null,
    val engineRpm: Int? = null,
    val ambientTempC: Double? = null,
    val bmsSocPct: Double? = null,
    val bmsTempC: Double? = null,
    val bmsModuleFound: Boolean = false,
    val enginePhaseLabel: String = "KEY ON / CHECKING",
    val bmsProbeSummary: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Pure ELM327 / OBD-II / UDS response parsers for battery & charging diagnostics.
 */
object ObdBatteryParser {

    /**
     * Parses `ATRV` output such as `12.6V`, `14.23 V`, `12.6`, etc.
     */
    fun parseAtrvVoltage(raw: String): Double? {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.isEmpty() ||
            clean.contains("NO DATA") ||
            clean.contains("ERROR") ||
            clean.contains("UNABLE") ||
            clean.contains("TIMEOUT") ||
            clean.contains("DISCONNECTED") ||
            clean.contains("STOPPED") ||
            clean.contains("BUFFER FULL") ||
            clean.contains("BUS INIT") ||
            clean.contains("ELM327") ||
            clean.contains("?")
        ) {
            return null
        }
        val match = Regex("""(?<![A-Z0-9])(\d{1,2}[.,]\d{1,3})\s*V?(?![A-Z0-9])""").find(clean) ?: return null
        val v = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return v.takeIf { it in 4.0..20.0 }
    }

    /**
     * Parses Mode 01 PID 42 (`41 42 AA BB`) Control Module Voltage = ((A*256)+B)/1000 V.
     */
    fun parsePid42Voltage(raw: String): Double? {
        val bytes = extractHexBytesAfterPrefix(raw, listOf("41", "42")) ?: return null
        if (bytes.size < 2) return null
        val v = ((bytes[0] * 256) + bytes[1]) / 1000.0
        return v.takeIf { it in 4.0..20.0 }
    }

    /**
     * Parses Mode 01 PID 0C (`41 0C AA BB`) Engine RPM = ((A*256)+B)/4.
     */
    fun parsePid0CRpm(raw: String): Int? {
        val bytes = extractHexBytesAfterPrefix(raw, listOf("41", "0C")) ?: return null
        if (bytes.size < 2) return null
        val rpm = ((bytes[0] * 256) + bytes[1]) / 4
        return rpm.takeIf { it in 0..16000 }
    }

    /**
     * Parses Mode 01 PID 46 (`41 46 AA`) Ambient Air Temp = A - 40 °C.
     */
    fun parsePid46AmbientTempC(raw: String): Double? {
        val bytes = extractHexBytesAfterPrefix(raw, listOf("41", "46")) ?: return null
        if (bytes.isEmpty()) return null
        val t = bytes[0] - 40.0
        return t.takeIf { it in -40.0..85.0 }
    }

    /**
     * Parses generic UDS positive response `62 HH LL ...` returning payload bytes after DID.
     */
    fun parseUdsDidPayload(raw: String, didHighHex: String, didLowHex: String): List<Int>? {
        val clean = raw.uppercase(Locale.US)
        if (clean.contains("NO DATA") || clean.contains("ERROR") || clean.contains("7F 22") || clean.contains("7F22")) {
            return null
        }
        return extractHexBytesAfterPrefix(
            clean,
            listOf("62", didHighHex.uppercase(Locale.US), didLowHex.uppercase(Locale.US)),
        )
    }

    /**
     * Computes absolute voltage drop between OBD pin-16 (`ATRV`) and ECU module (`0142`).
     */
    fun computeHarnessDropV(adapterV: Double?, ecuV: Double?): Double? {
        if (adapterV == null || ecuV == null) return null
        return abs(adapterV - ecuV).takeIf { it in 0.0..6.0 }
    }

    /**
     * Classifies vehicle engine phase from RPM and terminal voltage.
     */
    fun classifyEnginePhase(rpm: Int?, voltageV: Double?): String = when {
        rpm == null && voltageV != null && voltageV >= 13.3 -> "ENGINE RUNNING (CHARGING)"
        rpm == null && voltageV != null && voltageV < 10.8 -> "CRANKING / HEAVY LOAD"
        rpm == null -> "KEY ON / UNKNOWN RPM"
        rpm == 0 -> "ENGINE OFF (KEY ON)"
        rpm in 1..480 -> "CRANKING STARTER"
        rpm in 481..1199 -> "ENGINE IDLE"
        rpm in 1200..1899 -> "FAST IDLE"
        else -> "ELEVATED RPM (LOADED)"
    }

    /**
     * Builds a diagnostic raw line for logging OBD battery probe reads.
     */
    fun formatSnapshotRaw(snap: ObdBatterySnapshot): String = buildString {
        append("OBD")
        snap.adapterPin16VoltageV?.let { append(" ATRV=${"%.2f".format(Locale.US, it)}V") }
        snap.ecuModuleVoltageV?.let { append(" 0142=${"%.2f".format(Locale.US, it)}V") }
        snap.harnessDropV?.let { append(" ΔV=${"%.2f".format(Locale.US, it)}V") }
        snap.engineRpm?.let { append(" RPM=$it") }
        snap.bmsSocPct?.let { append(" BMS_SOC=${it.toInt()}%") }
        snap.ambientTempC?.let { append(" AMB=${it.toInt()}°C") }
    }

    private fun extractHexBytesAfterPrefix(raw: String, prefix: List<String>): List<Int>? {
        val hexOnly = raw.uppercase(Locale.US)
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(">", " ")
        val tokens = hexOnly.split(Regex("\\s+")).filter { it.isNotEmpty() }
        // Handle compact hex without spaces (e.g. "414231A0")
        val byteTokens = if (tokens.any { it.length > 2 && it.all { ch -> ch in '0'..'9' || ch in 'A'..'F' } }) {
            tokens.flatMap { tok ->
                if (tok.length > 2 && tok.length % 2 == 0 && tok.all { ch -> ch in '0'..'9' || ch in 'A'..'F' }) {
                    tok.chunked(2)
                } else {
                    listOf(tok)
                }
            }
        } else {
            tokens
        }

        val pLen = prefix.size
        for (i in 0..byteTokens.size - pLen) {
            val matched = (0 until pLen).all { offset -> byteTokens[i + offset] == prefix[offset] }
            if (matched) {
                return byteTokens.drop(i + pLen)
                    .takeWhile { it.length == 2 && it.all { ch -> ch in '0'..'9' || ch in 'A'..'F' } }
                    .mapNotNull { it.toIntOrNull(16) }
            }
        }
        return null
    }
}
