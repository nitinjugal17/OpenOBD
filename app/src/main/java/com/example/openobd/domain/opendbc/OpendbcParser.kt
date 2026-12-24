package com.example.openobd.domain.opendbc

import com.example.openobd.domain.honda.HondaSignalDecoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/**
 * Pure Kotlin read-only DBC parser and CAN frame decoder ported from `commaai/opendbc` (`opendbc/can/dbc.py`).
 *
 * Supports:
 * - `BO_` messages (11-bit standard and 29-bit extended IDs with `0x80000000` flag)
 * - `SG_` signals including Intel (`@1`), Motorola (`@0`), signed (`-`), unsigned (`+`), factor/offset, min/max, unit
 * - Multiplexed signals (`M` selector and `mN` branches)
 * - `VAL_` enum lookup tables
 * - `CM_ BO_` / `CM_ SG_` comments
 * - Direct integration with OpenOBD `CanFrame` hex payloads
 *
 * Read-only by design: encodes zero transmit frames. MIT License; see THIRD_PARTY_NOTICES.md.
 */
object OpendbcParser {

    // Motorola / big-endian bit-numbering lookup table matching opendbc/can/dbc.py (supports CAN-FD up to 64 bytes).
    private val BE_BITS: IntArray = IntArray(64 * 8) { idx ->
        val byteIdx = idx / 8
        val bitInByte = 7 - (idx % 8)
        byteIdx * 8 + bitInByte
    }
    private val BE_BIT_INDEX: IntArray = IntArray(64 * 8).also { lut ->
        for (idx in BE_BITS.indices) {
            lut[BE_BITS[idx]] = idx
        }
    }

    private val BO_REGEX = Regex("^BO_\\s+(\\d+|0[xX][0-9A-Fa-f]+)\\s+(\\w+)\\s*:\\s*(\\d+)\\s+(\\S+)")
    private val SG_REGEX = Regex(
        "^SG_\\s+(\\w+)(?:\\s+(M|m\\d+))?\\s*:\\s*(\\d+)\\|(\\d+)@([01])([+-])\\s*\\(([0-9.+\\-eE]+),([0-9.+\\-eE]+)\\)\\s*\\[([0-9.+\\-eE]+)\\|([0-9.+\\-eE]+)\\]\\s*\"([^\"]*)\"",
    )
    private val VAL_REGEX = Regex("^VAL_\\s+(\\d+|0[xX][0-9A-Fa-f]+)\\s+(\\w+)\\s+(.*);\\s*$")
    private val VAL_PAIR_REGEX = Regex("(-?\\d+)\\s+\"([^\"]*)\"")
    private val CM_BO_REGEX = Regex("^CM_\\s+BO_\\s+(\\d+|0[xX][0-9A-Fa-f]+)\\s+\"(.*)\"\\s*;\\s*$")
    private val CM_SG_REGEX = Regex("^CM_\\s+SG_\\s+(\\d+|0[xX][0-9A-Fa-f]+)\\s+(\\w+)\\s+\"(.*)\"\\s*;\\s*$")

    private const val EXTENDED_FLAG = 0x80000000L
    private const val CAN_29BIT_MASK = 0x1FFFFFFFL

    fun parse(name: String, dbcText: String): DbcFile {
        val msgBuilders = linkedMapOf<Long, MsgBuilder>()
        val valTables = HashMap<Pair<Long, String>, MutableMap<Long, String>>()
        val msgComments = HashMap<Long, String>()
        val sigComments = HashMap<Pair<Long, String>, String>()

        var currentAddr: Long? = null
        val lines = dbcText.lineSequence()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("BO_ ") -> {
                    val m = BO_REGEX.find(line) ?: continue
                    val rawId = parseLongFlexible(m.groupValues[1]) ?: continue
                    val isExt = rawId >= EXTENDED_FLAG
                    val addr = rawId and CAN_29BIT_MASK
                    val msgName = m.groupValues[2]
                    val size = m.groupValues[3].toIntOrNull()?.coerceIn(0, 64) ?: 8
                    val sender = m.groupValues[4]
                    msgBuilders[addr] = MsgBuilder(addr, isExt, msgName, size, sender)
                    currentAddr = addr
                }
                line.startsWith("SG_ ") -> {
                    val addr = currentAddr ?: continue
                    val builder = msgBuilders[addr] ?: continue
                    val m = SG_REGEX.find(line) ?: continue
                    val sigName = m.groupValues[1]
                    val muxToken = m.groupValues[2]
                    val startBit = m.groupValues[3].toIntOrNull() ?: continue
                    val size = m.groupValues[4].toIntOrNull() ?: continue
                    if (size <= 0 || size > 64 || startBit < 0 || startBit >= BE_BITS.size) continue
                    val isLittleEndian = m.groupValues[5] == "1"
                    val isSigned = m.groupValues[6] == "-"
                    val factor = m.groupValues[7].toDoubleOrNull() ?: 1.0
                    val offset = m.groupValues[8].toDoubleOrNull() ?: 0.0
                    val min = m.groupValues[9].toDoubleOrNull() ?: 0.0
                    val max = m.groupValues[10].toDoubleOrNull() ?: 0.0
                    val unit = m.groupValues[11]

                    val lsb: Int
                    val msb: Int
                    if (isLittleEndian) {
                        lsb = startBit
                        msb = startBit + size - 1
                    } else {
                        val beIdx = BE_BIT_INDEX[startBit]
                        if (beIdx + size - 1 >= BE_BITS.size) continue
                        lsb = BE_BITS[beIdx + size - 1]
                        msb = startBit
                    }

                    val isMux = muxToken == "M"
                    val muxVal = if (muxToken.startsWith("m")) muxToken.substring(1).toIntOrNull() else null

                    builder.signals.add(
                        DbcSignal(
                            name = sigName,
                            startBit = startBit,
                            size = size,
                            isLittleEndian = isLittleEndian,
                            isSigned = isSigned,
                            factor = factor,
                            offset = offset,
                            min = min,
                            max = max,
                            unit = unit,
                            msb = msb,
                            lsb = lsb,
                            isMultiplexor = isMux,
                            muxSelectorValue = muxVal,
                        ),
                    )
                }
                line.startsWith("VAL_ ") -> {
                    val m = VAL_REGEX.find(line) ?: continue
                    val rawId = parseLongFlexible(m.groupValues[1]) ?: continue
                    val addr = rawId and CAN_29BIT_MASK
                    val sigName = m.groupValues[2]
                    val defs = m.groupValues[3]
                    val map = valTables.getOrPut(addr to sigName) { linkedMapOf() }
                    for (pair in VAL_PAIR_REGEX.findAll(defs)) {
                        val v = pair.groupValues[1].toLongOrNull() ?: continue
                        map[v] = pair.groupValues[2].trim()
                    }
                }
                line.startsWith("CM_ BO_ ") -> {
                    val m = CM_BO_REGEX.find(line) ?: continue
                    val addr = (parseLongFlexible(m.groupValues[1]) ?: continue) and CAN_29BIT_MASK
                    msgComments[addr] = m.groupValues[2]
                }
                line.startsWith("CM_ SG_ ") -> {
                    val m = CM_SG_REGEX.find(line) ?: continue
                    val addr = (parseLongFlexible(m.groupValues[1]) ?: continue) and CAN_29BIT_MASK
                    sigComments[addr to m.groupValues[2]] = m.groupValues[3]
                }
            }
        }

        val byAddr = linkedMapOf<Long, DbcMessage>()
        val byName = linkedMapOf<String, DbcMessage>()
        var totalSigs = 0
        for ((addr, b) in msgBuilders) {
            val enrichedSignals = b.signals.map { sig ->
                val cmt = sigComments[addr to sig.name].orEmpty()
                if (cmt.isEmpty()) sig else sig.copy(comment = cmt)
            }
            val msgVals = linkedMapOf<String, Map<Long, String>>()
            for (sig in enrichedSignals) {
                val t = valTables[addr to sig.name]
                if (!t.isNullOrEmpty()) msgVals[sig.name] = t
            }
            val msg = DbcMessage(
                address = addr,
                isExtended = b.isExtended,
                name = b.name,
                size = b.size,
                sender = b.sender,
                signals = enrichedSignals,
                valueTables = msgVals,
                comment = msgComments[addr].orEmpty(),
            )
            byAddr[addr] = msg
            byName[msg.name] = msg
            totalSigs += enrichedSignals.size
        }

        return DbcFile(
            name = name,
            messagesByAddress = byAddr,
            messagesByName = byName,
            totalSignals = totalSigs,
            valCount = valTables.size,
        )
    }

    /**
     * Exact port of `commaai/opendbc/opendbc/can/dbc.py::Signal.get_raw_value`.
     */
    fun extractRawValue(sig: DbcSignal, data: ByteArray): Long {
        if (data.isEmpty() || sig.size <= 0 || sig.size > 62) return 0L
        var ret = 0L
        var byteIdx = sig.msb / 8
        var bitsRemaining = sig.size
        while (byteIdx >= 0 && byteIdx < data.size && bitsRemaining > 0) {
            val lsbInFrame = if ((sig.lsb / 8) == byteIdx) sig.lsb else byteIdx * 8
            val msbInFrame = if ((sig.msb / 8) == byteIdx) sig.msb else (byteIdx + 1) * 8 - 1
            val chunkBits = msbInFrame - lsbInFrame + 1
            if (chunkBits <= 0 || chunkBits > 8) break
            val shiftInByte = lsbInFrame - (byteIdx * 8)
            val mask = (1L shl chunkBits) - 1L
            val extracted = ((data[byteIdx].toLong() and 0xFFL) ushr shiftInByte) and mask
            val shiftOut = bitsRemaining - chunkBits
            if (shiftOut >= 0) {
                ret = ret or (extracted shl shiftOut)
            }
            bitsRemaining -= chunkBits
            byteIdx = if (sig.isLittleEndian) byteIdx - 1 else byteIdx + 1
        }
        return ret
    }

    fun decodeSignal(sig: DbcSignal, data: ByteArray, valTable: Map<Long, String>? = null): DbcDecodedSignal {
        var raw = extractRawValue(sig, data)
        if (sig.isSigned && sig.size in 1..62) {
            val signBit = 1L shl (sig.size - 1)
            if ((raw and signBit) != 0L) {
                raw -= (1L shl sig.size)
            }
        }
        val physical = raw.toDouble() * sig.factor + sig.offset
        val enumLabel = valTable?.get(raw)
        val formatted = if (enumLabel != null) {
            enumLabel
        } else {
            val numStr = if (physical == floor(physical) && abs(physical) < 1e15) {
                String.format(Locale.US, "%.0f", physical)
            } else {
                String.format(Locale.US, "%.3f", physical).trimEnd('0').trimEnd('.')
            }
            if (sig.unit.isNotBlank()) "$numStr ${sig.unit}" else numStr
        }
        return DbcDecodedSignal(
            name = sig.name,
            rawValue = raw,
            physicalValue = physical,
            unit = sig.unit,
            enumLabel = enumLabel,
            formattedValue = formatted,
        )
    }

    /** Decodes all matching (including multiplexed!) signals of a `DbcMessage`. */
    fun decodeMessage(msg: DbcMessage, data: ByteArray): DbcDecodedMessage {
        val muxSig = msg.signals.firstOrNull { it.isMultiplexor }
        val activeMuxValue = muxSig?.let { extractRawValue(it, data).toInt() }
        val decoded = msg.signals
            .filter { it.muxSelectorValue == null || it.muxSelectorValue == activeMuxValue }
            .map { sig -> decodeSignal(sig, data, msg.valueTables[sig.name]) }
        return DbcDecodedMessage(
            address = msg.address,
            addressHex = msg.addressHex,
            isExtended = msg.isExtended,
            messageName = msg.name,
            signals = decoded,
        )
    }

    /** Decodes a raw OpenOBD `CanFrame` (`arbId` hex + `dataHex` payload) against an active DBC. */
    fun decodeFrame(dbc: DbcFile, arbIdHex: String, dataHex: String): DbcDecodedMessage? {
        val addr = arbIdHex.trim().removePrefix("0x").removePrefix("0X").toLongOrNull(16)
            ?.and(CAN_29BIT_MASK) ?: return null
        val msg = dbc.messagesByAddress[addr] ?: return null
        val bytes = HondaSignalDecoder.parseHexBytes(dataHex)
        if (bytes.isEmpty()) return null
        return decodeMessage(msg, bytes)
    }

    /** Produces a clean non-zero sample payload for quick interactive decoding inside the UI. */
    fun sampleHexForMessage(msg: DbcMessage): String {
        val size = msg.size.coerceIn(1, 8)
        return (0 until size).joinToString(" ") { idx ->
            val v = (0x12 + idx * 0x17) and 0xFF
            String.format(Locale.US, "%02X", v)
        }
    }

    private fun parseLongFlexible(raw: String): Long? =
        if (raw.startsWith("0x", ignoreCase = true)) {
            raw.substring(2).toLongOrNull(16)
        } else {
            raw.toLongOrNull(10)
        }

    private class MsgBuilder(
        val address: Long,
        val isExtended: Boolean,
        val name: String,
        val size: Int,
        val sender: String,
        val signals: MutableList<DbcSignal> = mutableListOf(),
    )
}
