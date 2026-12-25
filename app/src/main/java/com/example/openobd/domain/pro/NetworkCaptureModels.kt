package com.example.openobd.domain.pro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

@Serializable
data class CanFrame(
    val timestampMs: Long,
    val arbId: String, // e.g., "7E8", "0CF00400"
    val dataHex: String, // e.g., "04 41 0C 1A F8 00 00 00"
    val isExtended: Boolean = false,
    val direction: String = "RX",
    val deltaBytes: Set<Int> = emptySet(),
) {
    val byteList: List<String>
        get() = dataHex.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    val dlc: Int get() = byteList.size
}

data class CanCaptureStats(
    val totalFrames: Int = 0,
    val uniqueIds: Int = 0,
    val framesPerSec: Double = 0.0,
    val droppedFrames: Int = 0,
)

object CanFrameParser {
    private val stdPattern = Regex("^([0-9A-Fa-f]{3})([0-9A-Fa-f]{2,16})$")
    private val extPattern = Regex("^([0-9A-Fa-f]{8})([0-9A-Fa-f]{2,16})$")

    /**
     * Parses an ELM327 CAN monitor line (with ATH1/ATS0 or spaced bytes) into a structured CanFrame.
     */
    fun parseMonitorLine(rawLine: String, previousById: Map<String, CanFrame>): CanFrame? {
        val trimmed = rawLine.trim().uppercase(Locale.US)
        if (trimmed.isEmpty() || !trimmed.all { it in '0'..'9' || it in 'A'..'F' || it == ' ' || it == '\t' }) return null
        val compact = trimmed.replace(Regex("[\\s]+"), "")
        if (compact.length < 5) return null
        val match = when {
            compact.length >= 10 && extPattern.matches(compact) && compact.length % 2 == 0 -> {
                val m = extPattern.matchEntire(compact) ?: return null
                Triple(m.groupValues[1], m.groupValues[2], true)
            }
            stdPattern.matches(compact) && (compact.length - 3) % 2 == 0 -> {
                val m = stdPattern.matchEntire(compact) ?: return null
                Triple(m.groupValues[1], m.groupValues[2], false)
            }
            else -> return null
        }
        val (id, payload, isExt) = match
        val bytes = payload.chunked(2)
        val prevBytes = previousById[id]?.byteList
        val deltas = if (prevBytes != null) {
            bytes.indices.filter { i -> i >= prevBytes.size || prevBytes[i] != bytes[i] }.toSet()
        } else {
            emptySet()
        }
        return CanFrame(
            timestampMs = System.currentTimeMillis(),
            arbId = id,
            dataHex = bytes.joinToString(" "),
            isExtended = isExt,
            deltaBytes = deltas,
        )
    }

    fun exportFramesCsv(frames: List<CanFrame>): String {
        val sb = StringBuilder()
        sb.appendLine("timestamp_ms,arb_id,extended,dlc,data_hex")
        frames.forEach { f ->
            sb.appendLine("${f.timestampMs},${f.arbId},${f.isExtended},${f.dlc},\"${f.dataHex}\"")
        }
        return sb.toString().trimEnd()
    }

    private val prettyJson = Json { prettyPrint = true }

    fun exportFramesJson(frames: List<CanFrame>): String =
        prettyJson.encodeToString(frames)
}

/**
 * ISO 13400 (DoIP - Diagnostics over IP) frame builder & real UDP Vehicle Identification client.
 */
object DoipProtocolHelper {
    const val DEFAULT_PORT = 13400
    const val PROTO_VERSION: Byte = 0x02
    const val INV_PROTO_VERSION: Byte = 0xFD.toByte()

    /** Builds the 8-byte DoIP Vehicle Identification Request (payload type 0x0001). */
    fun buildVehicleIdRequest(): ByteArray = byteArrayOf(
        PROTO_VERSION,
        INV_PROTO_VERSION,
        0x00, 0x01,
        0x00, 0x00, 0x00, 0x00,
    )

    /** Builds a DoIP Routing Activation Request (payload type 0x0005). */
    fun buildRoutingActivationRequest(sourceAddress: Int = 0x0E80): ByteArray {
        val saHi = ((sourceAddress ushr 8) and 0xFF).toByte()
        val saLo = (sourceAddress and 0xFF).toByte()
        return byteArrayOf(
            PROTO_VERSION, INV_PROTO_VERSION,
            0x00, 0x05,
            0x00, 0x00, 0x00, 0x07, // 7-byte payload
            saHi, saLo,
            0x00, // default activation type
            0x00, 0x00, 0x00, 0x00, // reserved
        )
    }

    /** Formats a DoIP diagnostic message header + UDS payload preview. */
    fun buildDiagnosticMessageHex(sourceAddr: Int, targetAddr: Int, udsHex: String): String {
        val clean = udsHex.uppercase(Locale.US).replace(Regex("[^0-9A-F]"), "")
        val payloadLen = 4 + clean.length / 2
        return String.format(
            Locale.US,
            "02FD8001%08X%04X%04X%s",
            payloadLen,
            sourceAddr and 0xFFFF,
            targetAddr and 0xFFFF,
            clean,
        )
    }

    /** Performs a real UDP port 13400 Vehicle Identification discovery probe. */
    suspend fun discoverGateway(targetIp: String, timeoutMs: Int = 1800): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            runCatching {
                DatagramSocket().use { socket ->
                    socket.soTimeout = timeoutMs
                    socket.broadcast = targetIp == "255.255.255.255"
                    val addr = InetAddress.getByName(targetIp.trim())
                    val req = buildVehicleIdRequest()
                    socket.send(DatagramPacket(req, req.size, addr, DEFAULT_PORT))
                    val buf = ByteArray(256)
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    val hex = buf.take(resp.length).joinToString("") { "%02X".format(Locale.US, it) }
                    true to "DoIP gateway responded from ${resp.address.hostAddress}: $hex"
                }
            }.getOrElse { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                false to "No DoIP gateway reachable at $targetIp:$DEFAULT_PORT (${err.javaClass.simpleName}: ${err.message ?: "timeout"})."
            }
        }

    /** Attempts a real TCP handshake + routing activation probe against a DoIP gateway. */
    suspend fun testTcpRoutingActivation(targetIp: String, port: Int = DEFAULT_PORT, sourceAddress: Int = 0x0E80): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(targetIp.trim(), port), 2000)
                    socket.soTimeout = 2000
                    val frame = buildRoutingActivationRequest(sourceAddress)
                    socket.getOutputStream().write(frame)
                    socket.getOutputStream().flush()
                    val buf = ByteArray(64)
                    val read = socket.getInputStream().read(buf)
                    if (read > 0) {
                        val hex = buf.take(read).joinToString("") { "%02X".format(Locale.US, it) }
                        true to "TCP DoIP routing response ($read B): $hex"
                    } else {
                        false to "TCP connected to $targetIp:$port, but gateway returned 0 bytes."
                    }
                }
            }.getOrElse { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                false to "TCP DoIP connection failed ($targetIp:$port): ${err.message ?: err.javaClass.simpleName}"
            }
        }
}

/**
 * ISO 14230 (KWP2000) configuration & ELM327 command helper.
 */
object Kwp2000Helper {
    enum class InitMode(val label: String, val atProtocol: String, val note: String) {
        FIVE_BAUD("5-Baud Slow Init (ATSP4)", "ATSP4", "ISO 14230-4 KWP 5-baud init (legacy European/Asian ECUs)"),
        FAST_INIT("Fast Init (ATSP5)", "ATSP5", "ISO 14230-4 KWP fast init (25 ms wakeup pulse)"),
    }

    fun buildSetupCommands(mode: InitMode, ecuAddressHex: String = "10", testerAddressHex: String = "F1"): List<String> {
        val ecu = ecuAddressHex.uppercase().padStart(2, '0').takeLast(2)
        val tester = testerAddressHex.uppercase().padStart(2, '0').takeLast(2)
        return listOf(
            mode.atProtocol,
            "ATSH81${ecu}${tester}",
            "ATWM81${ecu}${tester}3E",
            "81", // StartCommunication
        )
    }
}

@Serializable
data class J2534CanProfile(
    val bridgeHost: String = "192.168.0.10",
    val bridgePort: Int = 35000,
    val protocol: String = "ISO15765 (CAN only)",
    val baudRate: Int = 500_000,
    val extended29Bit: Boolean = false,
    val flowControlTxId: String = "7E0",
    val flowControlRxId: String = "7E8",
    val paddingEnabled: Boolean = true,
) {
    fun buildInitSummary(): String =
        "$protocol · ${baudRate / 1000} kbps · ${if (extended29Bit) "29-bit" else "11-bit"} · FC $flowControlTxId→$flowControlRxId"

    companion object {
        val BAUD_OPTIONS = listOf(125_000, 250_000, 500_000, 1_000_000)
    }
}
