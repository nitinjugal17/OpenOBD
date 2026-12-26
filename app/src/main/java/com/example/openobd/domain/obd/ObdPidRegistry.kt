package com.example.openobd.domain.obd

import java.util.Locale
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
 *
 * Hardened for real hardware quirks:
 * - Locale.US safe uppercasing and formatting (no Turkish-locale hex corruption).
 * - Removes ELM327 status strings before extracting hex bytes so words like "CAN ERROR"
 *   or "NO DATA" never fuse into fake hex payloads.
 * - Rejects negative responses (7F 01 xx), including CAN-headered frames.
 * - Matches response headers on byte boundaries (never odd-nibble false hits).
 * - Combines multi-ECU bitmasks on 0100/0120/0140 responses.
 */
object ObdPidRegistry {

    private val STATUS_WORD_REGEX = Regex(
        """(SEARCHING\.{0,3}|BUS\s*INIT:[^0-9A-F]{0,6}(?:\.{3})?(?:OK|ERROR)?|BUS\s*BUSY|NO\s+RESPONSE|NO\s+CONNECT|UNABLE\s+TO\s+CONNECT|NO\s+DATA|BUFFER\s+FULL|FB\s+ERROR|CAN\s+ERROR|DATA\s+ERROR|RX\s+ERROR|ERR\d{2}|ACT\s+ALERT|LP\s+ALERT|LV\s+RESET|STOPPED|DISCONNECTED|TIMEOUT|CONNECTING|ELM327(?:\s+V[\d.]+)?|OBDLINK|STN\d+|OK|\?)""",
        RegexOption.IGNORE_CASE,
    )

    private val NEGATIVE_MODE01_REGEX = Regex("""(?:^|[\s\r\n]|7E[8-F][0-9A-F]{2}|0[0-7])7F01[0-9A-F]{2}""")
    private val ATRV_REJECT_REGEX = Regex(
        """(NO\s*DATA|ERROR|UNABLE|TIMEOUT|DISCONNECTED|STOPPED|BUFFER\s*FULL|BUS\s*INIT|ELM327|STN\d|OBDLINK|\?)""",
        RegexOption.IGNORE_CASE,
    )
    private val ATRV_VALUE_REGEX = Regex("""(?<![A-Z0-9])(\d{1,2}[.,]\d{1,3})\s*V?(?![A-Z0-9])""", RegexOption.IGNORE_CASE)

    /**
     * Parses a `0100`, `0120`, or `0140` supported-PID bitmask frame into the set of supported PID bytes.
     * Combines bitmasks from all responding ECUs (e.g. ECM 7E8 + TCM 7E9).
     */
    fun parseSupportedPidsBitmask(basePid: Int, rawResponse: String): Set<Int> {
        val header = String.format(Locale.US, "41%02X", basePid)
        val payloads = extractAllPayloadsAfterHeader(rawResponse, header)
        if (payloads.isEmpty()) return emptySet()
        val supported = mutableSetOf<Int>()
        for (hex in payloads) {
            if (hex.length < 8) continue
            val mask = hex.substring(0, 8).toLongOrNull(16) ?: continue
            for (bit in 0 until 32) {
                if (((mask ushr (31 - bit)) and 1L) == 1L) {
                    supported.add(basePid + bit + 1)
                }
            }
        }
        return supported
    }

    fun parseDouble(pid: PidId, rawResponse: String): Double? {
        val expectedHeader = String.format(Locale.US, "41%02X", pid.pidByte)
        val hex = stripHeader(rawResponse, expectedHeader) ?: return null
        val bytes = hexToBytes(hex)
        return when (pid) {
            PidId.RPM -> if (bytes.size >= 2) {
                (((bytes[0] * 256) + bytes[1]) / 4.0).takeIf { it in 0.0..11_000.0 }
            } else null
            PidId.SPEED -> if (bytes.isNotEmpty()) {
                bytes[0].toDouble().takeIf { it in 0.0..255.0 }
            } else null
            PidId.COOLANT_TEMP -> if (bytes.isNotEmpty()) {
                (bytes[0] - 40).toDouble().takeIf { it in -40.0..160.0 }
            } else null
            PidId.IAT -> if (bytes.isNotEmpty()) {
                (bytes[0] - 40).toDouble().takeIf { it in -40.0..140.0 }
            } else null
            PidId.MAF -> if (bytes.size >= 2) {
                (((bytes[0] * 256) + bytes[1]) / 100.0).takeIf { it in 0.0..600.0 }
            } else null
            PidId.THROTTLE -> if (bytes.isNotEmpty()) {
                ((bytes[0] * 100.0) / 255.0).takeIf { it in 0.0..100.0 }
            } else null
            PidId.ENGINE_LOAD -> if (bytes.isNotEmpty()) {
                ((bytes[0] * 100.0) / 255.0).takeIf { it in 0.0..100.0 }
            } else null
            PidId.STFT_BANK1 -> if (bytes.isNotEmpty()) {
                ((bytes[0] - 128) * 100.0 / 128.0).takeIf { it in -50.0..50.0 }
            } else null
            PidId.LTFT_BANK1 -> if (bytes.isNotEmpty()) {
                ((bytes[0] - 128) * 100.0 / 128.0).takeIf { it in -50.0..50.0 }
            } else null
            PidId.MAP -> if (bytes.isNotEmpty()) {
                bytes[0].toDouble().takeIf { it in 0.0..255.0 }
            } else null
            PidId.CONTROL_MODULE_VOLTAGE -> if (bytes.size >= 2) {
                (((bytes[0] * 256) + bytes[1]) / 1000.0).takeIf { it in 6.0..20.0 }
            } else null
        }
    }

    fun parseAtrvVoltage(rawResponse: String): Double? {
        val upper = rawResponse.trim().uppercase(Locale.US)
        if (upper.isEmpty() || ATRV_REJECT_REGEX.containsMatchIn(upper)) return null
        val match = ATRV_VALUE_REGEX.find(upper) ?: return null
        return match.groupValues[1].replace(',', '.').toDoubleOrNull()?.takeIf { it in 4.0..24.0 }
    }

    fun formatRpm(rpm: Double?): String = rpm?.roundToInt()?.toString() ?: "--"

    internal fun sanitizeResponse(rawResponse: String): String {
        return rawResponse
            .replace('\u0000', ' ')
            .uppercase(Locale.US)
            .replace(STATUS_WORD_REGEX, " ")
            .trim()
    }

    internal fun isNegativeMode01(rawResponse: String): Boolean {
        val upper = rawResponse.uppercase(Locale.US).replace(Regex("[^0-9A-F\\s\\r\\n]"), " ")
        val compactLines = upper.split(Regex("[\r\n]+"))
            .map { it.replace(Regex("\\s+"), "") }
            .filter { it.isNotEmpty() }
        if (compactLines.isEmpty()) return false
        return compactLines.all { line ->
            NEGATIVE_MODE01_REGEX.containsMatchIn(line)
        }
    }

    internal fun isNegativeMode01Line(line: String): Boolean {
        val compact = line.uppercase(Locale.US).replace(Regex("[^0-9A-F]"), "")
        return compact.isNotEmpty() && NEGATIVE_MODE01_REGEX.containsMatchIn(compact)
    }

    private fun stripHeader(rawResponse: String, expectedHeader: String): String? {
        return extractAllPayloadsAfterHeader(rawResponse, expectedHeader).firstOrNull()
    }

    internal fun extractAllPayloadsAfterHeader(rawResponse: String, expectedHeader: String): List<String> {
        if (rawResponse.isBlank()) return emptyList()

        val sanitized = sanitizeResponse(rawResponse)
        if (sanitized.isBlank()) return emptyList()

        val results = mutableListOf<String>()
        val tokens = sanitized.split(Regex("[\r\n]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sortedBy { line ->
                // Prefer primary Engine Control Module (7E8 / 18DAF110) or headerless replies
                // over secondary ECUs (e.g. TCM 7E9 returning 0000).
                val compact = line.replace(Regex("\\s+"), "")
                when {
                    compact.startsWith("7E8") || compact.startsWith("18DAF110") -> 0
                    compact.startsWith(expectedHeader) -> 1
                    else -> 2
                }
            }

        for (line in tokens) {
            if (isNegativeMode01Line(line)) continue
            val hexOnly = line.replace(Regex("[^0-9A-F]"), "")
            if (hexOnly.length < expectedHeader.length) continue

            // Search for strictly validated frame-header occurrences of expectedHeader inside this line.
            // Handles compact CAN headers (7E8064100...), spaced frames (7E8 06 41 00...),
            // command echo (010C 410C1AF8), and multi-ECU lines (7E8064100... 7E9064100...).
            var searchFrom = 0
            while (searchFrom <= hexOnly.length - expectedHeader.length) {
                val idx = hexOnly.indexOf(expectedHeader, searchFrom)
                if (idx < 0) break
                if (isValidFrameHeaderPosition(hexOnly, idx)) {
                    val tail = hexOnly.substring(idx + expectedHeader.length)
                    if (tail.isNotEmpty()) {
                        results.add(tail)
                    }
                    searchFrom = idx + expectedHeader.length
                } else {
                    searchFrom = idx + 1
                }
            }
        }
        return results
    }

    /**
     * Checks that `expectedHeader` starts at a real frame header position:
     * - index 0 (raw response: `410C1AF8`)
     * - even byte offset (spaced/ISO-9141/echoed/29-bit CAN frame: `010C410C1AF8`, `03410C1AF8`, `486B10410C1AF8`)
     * - odd offset preceded strictly by an 11-bit CAN ID (`7E8`–`7EF`) with or without 1-byte PCI length (`7E804410C`, `7E8410C`)
     * Never accepts arbitrary odd-nibble matches inside payloads or VIN strings.
     */
    internal fun isValidFrameHeaderPosition(hexOnly: String, idx: Int): Boolean {
        if (idx == 0) return true
        if (idx % 2 == 0) return true
        if (idx >= 5) {
            val canId = hexOnly.substring(idx - 5, idx - 2)
            val pci = hexOnly.substring(idx - 2, idx)
            if (isCanResponseId11Bit(canId) && pci.length == 2 && pci[0] == '0') return true
        }
        if (idx >= 3) {
            val canId = hexOnly.substring(idx - 3, idx)
            if (isCanResponseId11Bit(canId)) return true
        }
        return false
    }

    private fun isCanResponseId11Bit(prefix: String): Boolean {
        if (prefix.length != 3 || !prefix.startsWith("7E")) return false
        val last = prefix[2]
        return last in '8'..'9' || last in 'A'..'F'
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

/**
 * Prevents gauges from flickering to "--" on a single transient Bluetooth miss, rejects isolated
 * single-frame decode glitches via two-sample confirmation, and applies light adaptive EMA
 * smoothing so live needles glide smoothly without lagging behind real throttle/rev changes.
 */
class SnapshotContinuityMerger(
    private val fastHoldMs: Long = 3_500L,
    private val slowHoldMs: Long = 10_000L,
) {
    private val values = mutableMapOf<String, Double>()
    private val updatedAtMs = mutableMapOf<String, Long>()
    private val pendingOutliers = mutableMapOf<String, Double>()

    fun reset() {
        values.clear()
        updatedAtMs.clear()
        pendingOutliers.clear()
    }

    fun merge(
        raw: com.example.openobd.domain.anomaly.VehicleHealthSnapshot,
        nowMs: Long = raw.timestampMs,
    ): com.example.openobd.domain.anomaly.VehicleHealthSnapshot {
        fun resolve(
            key: String,
            fresh: Double?,
            maxHoldMs: Long,
            maxSingleJump: Double,
            baseAlpha: Double,
            snapJumpThreshold: Double,
        ): Double? {
            val prev = values[key]
            val lastTs = updatedAtMs[key]
            val prevIsFresh = prev != null && lastTs != null && (nowMs - lastTs in 0L..maxHoldMs)

            if (fresh == null || !fresh.isFinite()) {
                pendingOutliers.remove(key)
                return if (prevIsFresh) prev else {
                    values.remove(key)
                    updatedAtMs.remove(key)
                    null
                }
            }

            if (!prevIsFresh) {
                pendingOutliers.remove(key)
                values[key] = fresh
                updatedAtMs[key] = nowMs
                return fresh
            }

            val delta = kotlin.math.abs(fresh - prev)
            if (delta > maxSingleJump) {
                val priorOutlier = pendingOutliers[key]
                val confirmed = priorOutlier != null && kotlin.math.abs(fresh - priorOutlier) <= maxSingleJump * 0.5
                if (!confirmed) {
                    // Hold previous value for 1 cycle; if the next frame agrees, accept it immediately.
                    pendingOutliers[key] = fresh
                    return prev
                }
                pendingOutliers.remove(key)
                values[key] = fresh
                updatedAtMs[key] = nowMs
                return fresh
            }

            pendingOutliers.remove(key)
            // Adaptive EMA: smooth small clone jitter, snap quickly on genuine transients
            val alpha = if (delta >= snapJumpThreshold) 0.85 else baseAlpha
            val smoothed = prev + alpha * (fresh - prev)
            values[key] = smoothed
            updatedAtMs[key] = nowMs
            return smoothed
        }

        return com.example.openobd.domain.anomaly.VehicleHealthSnapshot(
            timestampMs = raw.timestampMs,
            rpm = resolve("rpm", raw.rpm, fastHoldMs, maxSingleJump = 3_500.0, baseAlpha = 0.58, snapJumpThreshold = 450.0),
            speedKmh = resolve("speed", raw.speedKmh, fastHoldMs, maxSingleJump = 60.0, baseAlpha = 0.65, snapJumpThreshold = 10.0),
            coolantTempC = resolve("coolant", raw.coolantTempC, slowHoldMs, maxSingleJump = 20.0, baseAlpha = 0.35, snapJumpThreshold = 6.0),
            intakeAirTempC = resolve("iat", raw.intakeAirTempC, slowHoldMs, maxSingleJump = 25.0, baseAlpha = 0.35, snapJumpThreshold = 8.0),
            mafGramsPerSec = resolve("maf", raw.mafGramsPerSec, fastHoldMs, maxSingleJump = 180.0, baseAlpha = 0.55, snapJumpThreshold = 15.0),
            throttlePercent = resolve("throttle", raw.throttlePercent, fastHoldMs, maxSingleJump = 85.0, baseAlpha = 0.65, snapJumpThreshold = 12.0),
            engineLoadPercent = resolve("load", raw.engineLoadPercent, fastHoldMs, maxSingleJump = 80.0, baseAlpha = 0.55, snapJumpThreshold = 15.0),
            stftPercent = resolve("stft", raw.stftPercent, slowHoldMs, maxSingleJump = 25.0, baseAlpha = 0.40, snapJumpThreshold = 8.0),
            ltftPercent = resolve("ltft", raw.ltftPercent, slowHoldMs, maxSingleJump = 20.0, baseAlpha = 0.30, snapJumpThreshold = 6.0),
            mapKpa = resolve("map", raw.mapKpa, fastHoldMs, maxSingleJump = 120.0, baseAlpha = 0.55, snapJumpThreshold = 18.0),
            voltageV = resolve("voltage", raw.voltageV, slowHoldMs, maxSingleJump = 2.5, baseAlpha = 0.40, snapJumpThreshold = 0.8),
        )
    }
}
