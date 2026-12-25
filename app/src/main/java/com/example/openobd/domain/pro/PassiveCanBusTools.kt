package com.example.openobd.domain.pro

import com.example.openobd.domain.opendbc.DbcFile
import com.example.openobd.domain.opendbc.OpendbcParser
import java.util.Locale

/**
 * Signal domain classifier matching passive CAN bus traffic decoded via `commaai/opendbc`
 * (without sending any diagnostic requests over the bus).
 */
enum class CanSignalDomain(val label: String) {
    ALL("All"),
    STEERING("Steering"),
    WHEEL_SPEED("Wheel Spd"),
    RADAR_ADAS("Radar / ADAS"),
    BODY_DOORS("Body / Doors"),
    POWERTRAIN("Powertrain"),
}

object CanSignalDomainClassifier {
    private val radarExact = setOf("radar", "acc", "adas", "cmbs", "fcw", "aeb", "lead", "dsu", "lane", "lidar", "object", "objects", "camera", "cam")
    private val radarPrefixes = listOf("radar_", "acc_", "adas_", "rel_dist", "rel_vel", "lead_", "target_dist", "target_rel", "lane_")
    private val steeringExact = setOf("steer", "steering", "eps", "sas", "angle", "mdps", "lkas", "column")
    private val steeringPrefixes = listOf("steer_", "eps_", "sas_", "torque_driver", "mdps_", "lkas_")
    private val wheelExact = setOf("wheel", "wheels", "whl", "vsa", "abs", "esp", "esc", "yaw")
    private val wheelPrefixes = listOf("wheel_", "whl_", "lat_accel", "long_accel", "brake_press", "speed_fl", "speed_fr", "speed_rl", "speed_rr", "wheel_speed")
    private val bodyExact = setOf("door", "doors", "belt", "seat", "lamp", "light", "lights", "blink", "blinker", "turn", "wiper", "wipers", "lock", "trunk", "hood", "window", "bcm", "hvac", "button")
    private val bodyPrefixes = listOf("door_", "seat_", "brake_switch", "ac_", "hvac_", "bcm_", "turn_sig", "high_beam", "low_beam")
    private val powertrainExact = setOf("engine", "rpm", "throttle", "gas", "pedal", "fuel", "gear", "trans", "transmission", "coolant", "boost", "torque", "motor", "soc", "hv", "bms", "powertrain", "camshaft", "crankshaft")
    private val powertrainPrefixes = listOf("eng_", "engine_", "pcm_", "ecm_", "pedal_", "gas_", "gear_", "coolant_", "fuel_", "rpm_")

    fun classifyMessage(messageName: String, signalNames: List<String> = emptyList()): CanSignalDomain {
        val rawLower = ("$messageName " + signalNames.joinToString(" ")).lowercase(Locale.US)
        val tokens = rawLower.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        fun matches(exact: Set<String>, prefixes: List<String>): Boolean =
            tokens.any { it in exact } || prefixes.any { p -> rawLower.contains(p) }
        return when {
            matches(radarExact, radarPrefixes) -> CanSignalDomain.RADAR_ADAS
            matches(steeringExact, steeringPrefixes) -> CanSignalDomain.STEERING
            matches(wheelExact, wheelPrefixes) -> CanSignalDomain.WHEEL_SPEED
            matches(bodyExact, bodyPrefixes) -> CanSignalDomain.BODY_DOORS
            matches(powertrainExact, powertrainPrefixes) -> CanSignalDomain.POWERTRAIN
            else -> CanSignalDomain.ALL
        }
    }
}

/**
 * Honest coverage summary for reverse-engineered `commaai/opendbc` platforms bundled offline.
 */
data class OpendbcPlatformCoverage(
    val platform: String,
    val bundledCount: Int,
    val note: String,
)

object OpendbcPlatformGuide {
    val COVERAGE: List<OpendbcPlatformCoverage> = listOf(
        OpendbcPlatformCoverage("Honda / Acura", 15, "11 Honda + 4 Acura DBCs bundled (steering, wheel speed, radar, body, CAN-FD)"),
        OpendbcPlatformCoverage("Toyota / Lexus", 10, "TNGA, TSS2, ADAS, Prius, SecOC & Radar DBCs bundled"),
        OpendbcPlatformCoverage("Hyundai / Kia", 7, "CCAN, MCAN, CAN-FD, i30, Palisade & Santa Fe DBCs bundled"),
        OpendbcPlatformCoverage("MG", 1, "MG DBC bundled; 17 OBDb repos also available"),
        OpendbcPlatformCoverage("Maruti Suzuki", 0, "Not in upstream opendbc — import custom .dbc + use OBDb (16 repos), Caruspex (176 Suzuki gens) & UDS 0x7E0/760/720/7A0"),
        OpendbcPlatformCoverage("Mahindra / Tata", 0, "Not in upstream opendbc — import custom .dbc + use OBDb (6 repos), Caruspex (66 gens) & UDS 0x7E0/760/720/7A0"),
    )

    /**
     * Strictly listen-only SLCAN (Lawicel) init commands for a reflashed TKD01 / CANable USB-CAN adapter.
     * Uses `L` (Listen-Only) rather than `O` (Normal), so the adapter sends ZERO ACKs and ZERO diagnostic requests.
     */
    const val TKD01_SLCAN_LISTEN_ONLY_COMMANDS =
        "C\r    # Close channel\nS6\r   # 500 kbps powertrain CAN (S5=250k, S8=1M)\nL\r    # OPEN LISTEN-ONLY (silent, zero TX / zero ACK)"

    /** ELM327 passive monitor init sequence for silent bus capture without sending diagnostic requests. */
    val ELM327_SILENT_MONITOR_CMDS: List<String> = listOf(
        "ATSP6",   // ISO 15765-4 CAN 11-bit 500 kbps (use ATSP7 for Honda 29-bit)
        "ATE0",    // Echo off
        "ATH1",    // Headers ON
        "ATS0",    // Spaces off
        "ATCAF0",  // CAN auto-format off (raw payloads)
        "ATCSM0",  // CAN silent monitoring ON (zero ACKs)
        "ATMA",    // Monitor All (stop by sending any char)
    )
}

data class CandumpImportSummary(
    val frames: List<CanFrame>,
    val slcanCount: Int,
    val candumpCount: Int,
    val elmCount: Int,
    val ignoredLines: Int,
    val decodedCount: Int,
    val domainCounts: Map<CanSignalDomain, Int>,
)

/**
 * Unified offline parser supporting:
 * 1. SLCAN / Lawicel frames from reflashed TKD01 / CANable (`t17C80102...`, `T18DAF11080102...`)
 * 2. Linux SocketCAN `candump -L` log lines (`(1700000000.123456) can0 17C#0102030405060708`)
 * 3. Linux SocketCAN `candump` console lines (`can0  17C  [8]  01 02 03 04 05 06 07 08`)
 * 4. ELM327 `ATMA` monitor hex lines (`7E804410C1AF8000000`)
 */
object SlcanAndCandumpParser {

    private val slcanStdRegex = Regex("""^t([0-9A-Fa-f]{3})([0-8])([0-9A-Fa-f]{0,16})$""")
    private val slcanExtRegex = Regex("""^T([0-9A-Fa-f]{8})([0-8])([0-9A-Fa-f]{0,16})$""")
    private val candumpLogRegex = Regex("""^(?:\(([0-9.]+)\)\s+)?[A-Za-z0-9_]+\s+([0-9A-Fa-f]{3,8})#([0-9A-Fa-f]{0,16})(?:##[0-9A-Fa-f]*)?$""")
    private val candumpConsoleRegex = Regex("""^(?:\([0-9.]+\)\s+)?[A-Za-z0-9_]+\s+([0-9A-Fa-f]{3,8})\s+\[(\d{1,2})\]\s+((?:[0-9A-Fa-f]{2}\s*)+)$""")

    enum class LineSource { SLCAN, CANDUMP, ELM }

    fun parseLine(rawLine: String, previousById: Map<String, CanFrame> = emptyMap()): Pair<CanFrame, LineSource>? {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) return null

        // 1. SLCAN / Lawicel standard (11-bit) or extended (29-bit) frame from reflashed TKD01 / CANable
        slcanStdRegex.matchEntire(line)?.let { m ->
            val id = m.groupValues[1].uppercase(Locale.US)
            val idVal = id.toLongOrNull(16) ?: return null
            if (idVal > 0x7FFL) return null
            val dlc = m.groupValues[2].toIntOrNull() ?: return null
            val payload = m.groupValues[3].uppercase(Locale.US)
            if (payload.length != dlc * 2) return null
            return buildFrame(id, payload, isExtended = false, previousById) to LineSource.SLCAN
        }
        slcanExtRegex.matchEntire(line)?.let { m ->
            val id = m.groupValues[1].uppercase(Locale.US)
            val idVal = id.toLongOrNull(16) ?: return null
            if (idVal > 0x1FFFFFFFL) return null
            val dlc = m.groupValues[2].toIntOrNull() ?: return null
            val payload = m.groupValues[3].uppercase(Locale.US)
            if (payload.length != dlc * 2) return null
            return buildFrame(id, payload, isExtended = true, previousById) to LineSource.SLCAN
        }

        // 2. SocketCAN candump -L logfile format
        candumpLogRegex.matchEntire(line)?.let { m ->
            val tsSec = m.groupValues[1].toDoubleOrNull()
            val id = m.groupValues[2].uppercase(Locale.US)
            val idVal = id.toLongOrNull(16) ?: return null
            val payload = m.groupValues[3].uppercase(Locale.US)
            if (payload.length % 2 != 0) return null
            val isExt = id.length > 3
            if ((isExt && idVal > 0x1FFFFFFFL) || (!isExt && idVal > 0x7FFL)) return null
            val paddedId = if (isExt) id.padStart(8, '0') else id.padStart(3, '0')
            val tsMs = tsSec?.let { (it * 1000.0).toLong() } ?: System.currentTimeMillis()
            return buildFrame(paddedId, payload, isExt, previousById, tsMs) to LineSource.CANDUMP
        }

        // 3. SocketCAN candump console format
        candumpConsoleRegex.matchEntire(line)?.let { m ->
            val id = m.groupValues[1].uppercase(Locale.US)
            val dlc = m.groupValues[2].toIntOrNull() ?: return null
            val payload = m.groupValues[3].replace(Regex("\\s+"), "").uppercase(Locale.US)
            if (payload.length != dlc * 2) return null
            val isExt = id.length > 3
            val paddedId = if (isExt) id.padStart(8, '0') else id.padStart(3, '0')
            return buildFrame(paddedId, payload, isExt, previousById) to LineSource.CANDUMP
        }

        // 4. Fallback: compact ELM327 ATMA line
        CanFrameParser.parseMonitorLine(line, previousById)?.let { elmFrame ->
            return elmFrame to LineSource.ELM
        }
        return null
    }

    fun importLogText(rawText: String, activeDbc: DbcFile? = null, maxFrames: Int = 500): CandumpImportSummary {
        val latestById = mutableMapOf<String, CanFrame>()
        val out = mutableListOf<CanFrame>()
        var slcanCnt = 0
        var candumpCnt = 0
        var elmCnt = 0
        var ignored = 0
        var decoded = 0
        val domainCounts = linkedMapOf<CanSignalDomain, Int>()

        for (line in rawText.lineSequence()) {
            if (out.size >= maxFrames) break
            val parsed = parseLine(line, latestById)
            if (parsed == null) {
                if (line.isNotBlank()) ignored++
                continue
            }
            val (frame, src) = parsed
            latestById[frame.arbId] = frame
            out.add(frame)
            when (src) {
                LineSource.SLCAN -> slcanCnt++
                LineSource.CANDUMP -> candumpCnt++
                LineSource.ELM -> elmCnt++
            }
            if (activeDbc != null) {
                val dec = OpendbcParser.decodeFrame(activeDbc, frame.arbId, frame.dataHex)
                if (dec != null) {
                    decoded++
                    val domain = CanSignalDomainClassifier.classifyMessage(dec.messageName, dec.signals.map { it.name })
                    domainCounts[domain] = (domainCounts[domain] ?: 0) + 1
                }
            }
        }
        return CandumpImportSummary(out, slcanCnt, candumpCnt, elmCnt, ignored, decoded, domainCounts)
    }

    /**
     * Generates realistic offline `candump -L` sample frames using REAL message IDs from the attached
     * `opendbc` DBC (preferring steering, wheel speed, radar, body, and powertrain messages) so users
     * can test passive decoding & domain filtering before plugging into a car.
     */
    fun buildSampleCandumpForDbc(dbc: DbcFile, maxMessages: Int = 8): String {
        val ranked = dbc.messagesByAddress.values
            .filter { it.size in 1..8 && it.signals.isNotEmpty() }
            .sortedBy { msg ->
                when (CanSignalDomainClassifier.classifyMessage(msg.name, msg.signals.map { it.name })) {
                    CanSignalDomain.STEERING -> 0
                    CanSignalDomain.WHEEL_SPEED -> 1
                    CanSignalDomain.RADAR_ADAS -> 2
                    CanSignalDomain.BODY_DOORS -> 3
                    CanSignalDomain.POWERTRAIN -> 4
                    CanSignalDomain.ALL -> 5
                }
            }
        val selected = mutableListOf<com.example.openobd.domain.opendbc.DbcMessage>()
        val usedDomains = mutableSetOf<CanSignalDomain>()
        // Pick one per domain first so every domain chip lights up cleanly
        for (msg in ranked) {
            val d = CanSignalDomainClassifier.classifyMessage(msg.name, msg.signals.map { it.name })
            if (d != CanSignalDomain.ALL && usedDomains.add(d)) {
                selected.add(msg)
            }
            if (selected.size >= maxMessages) break
        }
        for (msg in ranked) {
            if (selected.size >= maxMessages) break
            if (selected.none { it.address == msg.address }) selected.add(msg)
        }
        val baseSec = 1735120000.0
        return selected.mapIndexed { idx, msg ->
            val ts = String.format(Locale.US, "%.6f", baseSec + idx * 0.020)
            val id = if (msg.isExtended) String.format(Locale.US, "%08X", msg.address) else String.format(Locale.US, "%03X", msg.address)
            val payload = ByteArray(msg.size) { b -> ((idx * 37 + b * 19 + 0x12) and 0xFF).toByte() }
                .joinToString("") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
            "($ts) can0 $id#$payload"
        }.joinToString("\n")
    }

    private fun buildFrame(
        id: String,
        payloadHex: String,
        isExtended: Boolean,
        previousById: Map<String, CanFrame>,
        timestampMs: Long = System.currentTimeMillis(),
    ): CanFrame {
        val bytes = payloadHex.chunked(2)
        val prev = previousById[id]?.byteList
        val deltas = if (prev != null) {
            bytes.indices.filter { i -> i >= prev.size || prev[i] != bytes[i] }.toSet()
        } else emptySet()
        return CanFrame(
            timestampMs = timestampMs,
            arbId = id,
            dataHex = bytes.joinToString(" "),
            isExtended = isExtended,
            direction = "RX",
            deltaBytes = deltas,
        )
    }
}
