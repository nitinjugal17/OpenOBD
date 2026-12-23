package com.example.openobd.domain.obd

import kotlin.math.roundToInt

enum class PidId(
    val command: String,
    val label: String,
    val pidByte: Int,
) {
    ENGINE_LOAD("0104", "Engine Load", 0x04),
    COOLANT_TEMP("0105", "Coolant Temp", 0x05),
    STFT_BANK1("0106", "STFT Bank 1", 0x06),
    LTFT_BANK1("0107", "LTFT Bank 1", 0x07),
    MAP("010B", "Intake MAP", 0x0B),
    RPM("010C", "Engine RPM", 0x0C),
    SPEED("010D", "Vehicle Speed", 0x0D),
    IAT("010F", "Intake Air Temp", 0x0F),
    MAF("0110", "MAF Air Flow", 0x10),
    THROTTLE("0111", "Throttle Pos", 0x11),
    CONTROL_MODULE_VOLTAGE("0142", "Battery Voltage", 0x42),
}

/**
 * Formulas and parsers for core SAE J1979 Mode 01 live PIDs and ELM327 ATRV voltage fallback.
 */
object ObdPidRegistry {

    /**
     * Parses a `0100`, `0120`, or `0140` supported-PID bitmask frame into the set of supported PID bytes.
     * Example: "4100BE3EB813" -> PIDs 01..20 supported according to MSB-first bit positions.
     */
    fun parseSupportedPidsBitmask(basePid: Int, rawResponse: String): Set<Int> {
        val hex = stripHeader(rawResponse, "41%02X".format(basePid)) ?: return emptySet()
        if (hex.length < 8) return emptySet()
        val mask = hex.substring(0, 8).toLongOrNull(16) ?: return emptySet()
        val supported = mutableSetOf<Int>()
        for (bit in 0 until 32) {
            if (((mask ushr (31 - bit)) and 1L) == 1L) {
                supported.add(basePid + bit + 1)
            }
        }
        return supported
    }

    fun parseDouble(pid: PidId, rawResponse: String): Double? {
        val expectedHeader = "41%02X".format(pid.pidByte)
        val hex = stripHeader(rawResponse, expectedHeader) ?: return null
        val bytes = hexToBytes(hex)
        return when (pid) {
            PidId.RPM -> if (bytes.size >= 2) ((bytes[0] * 256) + bytes[1]) / 4.0 else null
            PidId.SPEED -> if (bytes.isNotEmpty()) bytes[0].toDouble() else null
            PidId.COOLANT_TEMP -> if (bytes.isNotEmpty()) (bytes[0] - 40).toDouble() else null
            PidId.IAT -> if (bytes.isNotEmpty()) (bytes[0] - 40).toDouble() else null
            PidId.MAF -> if (bytes.size >= 2) ((bytes[0] * 256) + bytes[1]) / 100.0 else null
            PidId.THROTTLE -> if (bytes.isNotEmpty()) (bytes[0] * 100.0) / 255.0 else null
            PidId.ENGINE_LOAD -> if (bytes.isNotEmpty()) (bytes[0] * 100.0) / 255.0 else null
            PidId.STFT_BANK1 -> if (bytes.isNotEmpty()) (bytes[0] - 128) * 100.0 / 128.0 else null
            PidId.LTFT_BANK1 -> if (bytes.isNotEmpty()) (bytes[0] - 128) * 100.0 / 128.0 else null
            PidId.MAP -> if (bytes.isNotEmpty()) bytes[0].toDouble() else null
            PidId.CONTROL_MODULE_VOLTAGE -> if (bytes.size >= 2) ((bytes[0] * 256) + bytes[1]) / 1000.0 else null
        }
    }

    fun parseAtrvVoltage(rawResponse: String): Double? {
        val regex = Regex("""(\d{1,2}\.\d{1,2})\s*V?""", RegexOption.IGNORE_CASE)
        val match = regex.find(rawResponse) ?: return null
        return match.groupValues[1].toDoubleOrNull()?.takeIf { it in 4.0..24.0 }
    }

    fun formatRpm(rpm: Double?): String = rpm?.roundToInt()?.toString() ?: "--"

    private fun stripHeader(rawResponse: String, expectedHeader: String): String? {
        val cleaned = rawResponse
            .uppercase()
            .replace("SEARCHING...", "")
            .replace(Regex("[^0-9A-F]"), "")
        val idx = cleaned.indexOf(expectedHeader)
        if (idx < 0) return null
        return cleaned.substring(idx + expectedHeader.length)
    }

    private fun hexToBytes(hex: String): List<Int> {
        val list = mutableListOf<Int>()
        var i = 0
        while (i + 1 < hex.length) {
            hex.substring(i, i + 2).toIntOrNull(16)?.let(list::add)
            i += 2
        }
        return list
    }
}
