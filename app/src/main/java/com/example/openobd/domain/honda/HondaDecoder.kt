package com.example.openobd.domain.honda

import java.math.BigInteger
import java.util.Locale
import kotlin.math.floor

/**
 * Pure Kotlin ports of HondaDiagnosticSuite core protocol and decoder logic:
 * - 29-bit Honda VCAN addressing & HDS discovery rule evaluator (`honda.rs`)
 * - Live-data converter equations & bitmask multi-part decoding (`livedata.rs`, `big.rs`)
 * - Vehicle identity helpers: VIN, JDM chassis F190, 5-3-3 part number, wildcard ECU match (`ident.rs`)
 * - DIAG-H bit-mapped DTC decoder (`diagh_dtc.rs`)
 * - Read-only UDS safety allowlist, NRC lookup, and 19 02 DTC parser (`uds.rs`)
 *
 * Licensed under GPL-3.0-or-later; see THIRD_PARTY_NOTICES.md.
 */
object HondaVcan {
    const val FUNCTIONAL_ID: Long = 0x18DBEFF1L
    const val OBD_FUNCTIONAL_ID: Long = 0x18DB33F1L
    val ENGINE_TYPES: Set<String> = setOf("PGM-FI", "DIESEL")

    /** Common Honda VCAN module addresses for quick read-only probing. */
    val COMMON_PROBE_ADDRESSES: List<Int> = listOf(0x0E, 0x10, 0x18, 0x20, 0x28, 0x30, 0x58, 0x60)

    fun txId(addr: Int): Long = 0x18DA00F1L or ((addr.toLong() and 0xFFL) shl 8)
    fun rxId(addr: Int): Long = 0x18DAF100L or (addr.toLong() and 0xFFL)

    fun txHeaderHex(addr: Int): String = String.format(Locale.US, "%08X", txId(addr))
    fun rxHeaderHex(addr: Int): String = String.format(Locale.US, "%08X", rxId(addr))

    private val HEADER_REGEX = Regex("18DAF1([0-9A-F]{2})")
    private val ERROR_TOKENS = listOf("NO DATA", "UNABLE TO CONNECT", "CAN ERROR", "BUS INIT", "STOPPED", "BUFFER FULL", "ERROR")

    /**
     * Parses distinct 29-bit Honda ECU response addresses (`0x18DAF1XX`) from an `ATH1` ELM327 reply
     * (even when `Elm327ProtocolEngine` has flattened `\r`/`\n` into spaces).
     */
    fun extractRespondingAddresses(rawResponse: String): List<Int> {
        val upper = rawResponse.uppercase(Locale.US)
        if (ERROR_TOKENS.any { upper.contains(it) }) return emptyList()
        val compact = upper.replace(Regex("[^0-9A-F]"), "")
        return HEADER_REGEX.findAll(compact)
            .mapNotNull { it.groupValues[1].toIntOrNull(16) }
            .distinct()
            .toList()
    }

    /**
     * Strict check for a TesterPresent (`3E 00`) response (positive `7E 00` or NRC `7F 3E ..`),
     * rejecting false positives from CAN headers like `18DAF17E` or error banners.
     */
    fun isTesterPresentResponse(rawResponse: String): Boolean {
        val upper = rawResponse.uppercase(Locale.US)
        if (ERROR_TOKENS.any { upper.contains(it) }) return false
        val frames = splitIsoTp29BitFrames(upper)
        if (frames.isEmpty()) {
            val compact = upper.replace(Regex("[^0-9A-F]"), "")
            return compact == "7E00" || compact.startsWith("027E00") || compact.startsWith("7F3E") || compact.startsWith("037F3E")
        }
        return frames.any { frame ->
            val data = frame.dataHex
            when {
                data.startsWith("027E00") || data.startsWith("017E") -> true
                data.startsWith("037F3E") -> true
                else -> false
            }
        }
    }

    /**
     * Reassembles a single-frame or multi-frame ISO 15765-4 29-bit (`18DAF1XX`) UDS response
     * (handles `ATH1` replies flattened onto one line as well as `ATS0` compact or spaced frames),
     * slices to the declared ISO-TP length, rejects `7F` negative responses, and strips `expectedPrefix`.
     */
    fun extractIsoTp29BitPayload(
        rawResponse: String,
        expectedPrefix: String,
        sourceAddress: Int? = null,
    ): ByteArray? {
        val upper = rawResponse.uppercase(Locale.US)
        if (ERROR_TOKENS.any { upper.contains(it) }) return null
        val prefix = expectedPrefix.uppercase(Locale.US).replace(Regex("[^0-9A-F]"), "")

        val frames = splitIsoTp29BitFrames(upper)
            .let { list -> if (sourceAddress != null) list.filter { it.address == (sourceAddress and 0xFF) } else list }

        val reassembledHex: String = if (frames.isNotEmpty()) {
            // Reassemble per-ECU ISO-TP payload starting at SF (0x0N) or FF (0x1NNN) + CF (0x21..0x2F).
            val targetAddr = frames.first().address
            val ecuFrames = frames.filter { it.address == targetAddr }
            val out = StringBuilder()
            var expectedBytes = -1
            var inMultiFrame = false
            for (f in ecuFrames) {
                val d = f.dataHex
                if (d.length < 2) continue
                val pci = d.substring(0, 2).toIntOrNull(16) ?: continue
                val frameType = pci ushr 4
                when {
                    frameType == 0 && !inMultiFrame -> {
                        val len = pci and 0x0F
                        if (len == 0 || d.length < 2 + len * 2) continue
                        out.setLength(0)
                        out.append(d.substring(2, 2 + len * 2))
                        expectedBytes = len
                        break
                    }
                    frameType == 1 && !inMultiFrame -> {
                        if (d.length < 4) continue
                        val len = ((pci and 0x0F) shl 8) or (d.substring(2, 4).toIntOrNull(16) ?: 0)
                        if (len <= 0) continue
                        expectedBytes = len
                        inMultiFrame = true
                        out.setLength(0)
                        out.append(d.substring(4))
                    }
                    frameType == 2 && inMultiFrame -> {
                        out.append(d.substring(2))
                        if (expectedBytes > 0 && out.length >= expectedBytes * 2) break
                    }
                }
            }
            if (expectedBytes > 0 && out.length >= expectedBytes * 2) {
                out.substring(0, expectedBytes * 2)
            } else {
                out.toString()
            }
        } else {
            // Fallback when headers are disabled (e.g., simulator or ELM ignoring ATH1)
            upper
                .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")
                .replace(Regex("\\b[0-9A-F]:"), " ")
                .replace(Regex("(?m)^\\s*0[0-9A-F]{2}\\s*$"), "")
                .replace(Regex("[^0-9A-F]"), "")
        }

        if (reassembledHex.isEmpty() || reassembledHex.startsWith("7F")) return null
        val idx = if (reassembledHex.startsWith(prefix)) 0 else reassembledHex.indexOf(prefix)
        if (idx < 0) return null
        val payloadHex = reassembledHex.substring(idx + prefix.length)
        return HondaSignalDecoder.parseHexBytes(payloadHex)
    }

    private data class Can29Frame(val address: Int, val dataHex: String)

    private fun splitIsoTp29BitFrames(upper: String): List<Can29Frame> {
        // Match each `18DAF1XX` token followed by hex payload up to the next `18DAF1XX` token (or end).
        val matches = Regex("18DAF1([0-9A-F]{2})").findAll(upper.replace(Regex("[^0-9A-F]"), "")).toList()
        if (matches.isEmpty()) return emptyList()
        val compact = upper.replace(Regex("[^0-9A-F]"), "")
        val frames = ArrayList<Can29Frame>(matches.size)
        for (i in matches.indices) {
            val m = matches[i]
            val addr = m.groupValues[1].toIntOrNull(16) ?: continue
            val dataStart = m.range.last + 1
            val dataEnd = if (i + 1 < matches.size) matches[i + 1].range.first else compact.length
            if (dataEnd > dataStart) {
                frames.add(Can29Frame(addr, compact.substring(dataStart, dataEnd)))
            }
        }
        return frames
    }
}

/**
 * Evaluates HDS `can_addresses.rule` decision-tree expressions (`comms_ok`, `did:XXXX=ok|noreply(flag=0xHEX)`, `l_8 OP N`).
 */
class HondaRuleEvaluator(val text: String) {
    val terms: List<String> = if (text.isBlank() || text == "always") {
        emptyList()
    } else {
        text.split('&').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun flagged(): Boolean = terms.any { parseDidTerm(it)?.flag != null }

    fun dids(): List<Int> = terms.mapNotNull { parseDidTerm(it)?.did }

    fun matches(commsOk: Boolean, probe: (Int) -> ByteArray?): Boolean {
        var last: Long? = null
        for (term in terms) {
            when {
                term == "comms_ok" -> if (!commsOk) return false
                term == "comms_failed" -> return false
                else -> {
                    val didTerm = parseDidTerm(term)
                    if (didTerm != null) {
                        val value = probe(didTerm.did)
                        if ((value != null) != didTerm.wantsReply) return false
                        if (value != null && value.isNotEmpty()) {
                            last = if (didTerm.flag != null && (didTerm.flag and 0x400000L) != 0L) {
                                (value[0].toInt() and 0xFF).toLong()
                            } else {
                                var acc = 0L
                                val count = minOf(4, value.size)
                                for (i in 0 until count) {
                                    acc = (acc shl 8) or (value[i].toInt() and 0xFF).toLong()
                                }
                                acc
                            }
                        }
                        continue
                    }
                    val l8 = parseL8(term)
                    if (l8 != null) {
                        val current = last ?: return false
                        val ok = when (l8.op) {
                            "==" -> current == l8.value
                            "!=" -> current != l8.value
                            "<=" -> current <= l8.value
                            ">=" -> current >= l8.value
                            "<" -> current < l8.value
                            ">" -> current > l8.value
                            else -> false
                        }
                        if (!ok) return false
                        continue
                    }
                    return false
                }
            }
        }
        return true
    }

    private data class DidTerm(val did: Int, val wantsReply: Boolean, val flag: Long?)
    private data class L8Term(val op: String, val value: Long)

    companion object {
        private val VALID_OPS = setOf("==", "!=", "<=", ">=", "<", ">")

        private fun parseDidTerm(term: String): DidTerm? {
            if (!term.startsWith("did:")) return null
            val rest = term.removePrefix("did:")
            if (rest.length < 5) return null
            val didHex = rest.substring(0, 4)
            if (didHex.any { it !in '0'..'9' && it !in 'A'..'F' && it !in 'a'..'f' }) return null
            val did = didHex.toIntOrNull(16) ?: return null
            val afterDid = rest.substring(4)
            if (!afterDid.startsWith("=")) return null
            val afterEq = afterDid.substring(1)
            val wantsReply: Boolean
            val tail: String
            when {
                afterEq.startsWith("noreply") -> {
                    wantsReply = false
                    tail = afterEq.removePrefix("noreply")
                }
                afterEq.startsWith("ok") -> {
                    wantsReply = true
                    tail = afterEq.removePrefix("ok")
                }
                else -> return null
            }
            if (tail.isEmpty()) return DidTerm(did, wantsReply, null)
            if (!tail.startsWith("(flag=0x") || !tail.endsWith(")")) return null
            val flagHex = tail.removePrefix("(flag=0x").removeSuffix(")")
            if (flagHex.isEmpty() || flagHex.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
                return null
            }
            val flag = flagHex.toLongOrNull(16) ?: return null
            return DidTerm(did, wantsReply, flag)
        }

        private fun parseL8(term: String): L8Term? {
            if (!term.startsWith("l_8 ")) return null
            val rest = term.removePrefix("l_8 ")
            val spaceIdx = rest.indexOf(' ')
            if (spaceIdx <= 0) return null
            val op = rest.substring(0, spaceIdx)
            val numStr = rest.substring(spaceIdx + 1)
            if (op !in VALID_OPS || numStr.isEmpty()) return null
            val digits = if (numStr.startsWith("-")) numStr.substring(1) else numStr
            if (digits.isEmpty() || digits.any { it !in '0'..'9' }) return null
            val value = numStr.toLongOrNull() ?: return null
            return L8Term(op, value)
        }
    }
}

/**
 * Exact port of HDS `Converter.dll` equations verified in `HondaDiagnosticSuite/hondascan/src/livedata.rs`.
 */
object HondaValueConverter {
    fun convert(converter: HondaConverter, xs: List<Double>): Double? {
        val c = converter.coefficients
        val x = xs.firstOrNull() ?: return null
        return when (converter.equation) {
            0 -> if (c.size == 2) c[0] * x + c[1] else 0.0
            1 -> {
                if (c.size != 3) return 0.0
                val denom = c[0] * x + c[1]
                if (denom != 0.0) c[2] / denom else null
            }
            2 -> if (c.size != 3 || xs.size < 2) 0.0 else c[0] * xs[0] + c[1] * xs[1] + c[2]
            -1 -> {
                val p = converter.points
                if (p.size < 2 || x < p.first().first || x > p.last().first) return 0.0
                val idx = p.indexOfFirst { it.first > x }
                if (idx < 0) return p.last().second
                val (x0, y0) = p[idx - 1]
                val (x1, y1) = p[idx]
                if (x1 == x0) y0 else y0 + (y1 - y0) / (x1 - x0) * (x - x0)
            }
            else -> null // Equation 3 (HcbConversion) is proprietary DLL logic and intentionally unsupported.
        }
    }

    fun stateText(converter: HondaConverter, value: Double): String? =
        converter.states.firstOrNull { value >= it.low && value <= it.high }?.text

    fun describeFormula(converter: HondaConverter): String = when (converter.equation) {
        0 -> if (converter.coefficients.size == 2) {
            String.format(Locale.US, "y = %.4g * x + %.4g", converter.coefficients[0], converter.coefficients[1])
        } else {
            "Linear (missing coeffs)"
        }
        1 -> if (converter.coefficients.size == 3) {
            String.format(Locale.US, "y = %.4g / (%.4g * x + %.4g)", converter.coefficients[2], converter.coefficients[0], converter.coefficients[1])
        } else {
            "Reciprocal (missing coeffs)"
        }
        2 -> if (converter.coefficients.size == 3) {
            String.format(Locale.US, "y = %.4g * x0 + %.4g * x1 + %.4g", converter.coefficients[0], converter.coefficients[1], converter.coefficients[2])
        } else {
            "Two-input linear"
        }
        -1 -> "Piecewise lookup (${converter.points.size} pts)"
        3 -> "HCB proprietary conversion (unsupported)"
        else -> "Equation ${converter.equation}"
    }
}

/**
 * Decodes raw Honda DID payload bytes into `HondaSignalReading` using `BigInteger` for wide multi-part signals.
 */
object HondaSignalDecoder {
    fun extractRawParts(signal: HondaSignal, data: ByteArray): List<Int>? {
        val out = ArrayList<Int>(signal.parts.size)
        for (part in signal.parts) {
            if (part.offset < 0 || part.offset >= data.size) return null
            val mask = part.mask and 0xFFFFFFFFL
            val shift = if (mask != 0L) mask.countTrailingZeroBits() else 0
            val byteUnsigned = (data[part.offset].toInt() and 0xFF).toLong()
            val extracted = ((byteUnsigned and mask) ushr shift).toInt() and 0xFF
            out.add(extracted)
        }
        return out
    }

    fun combineRaw(signal: HondaSignal, rawParts: List<Int>): BigInteger {
        var value = BigInteger.ZERO
        val limit = minOf(signal.parts.size, rawParts.size)
        for (i in 0 until limit) {
            val bits = (signal.parts[i].mask and 0xFFFFFFFFL).countOneBits()
            value = value.shiftLeft(bits).or(BigInteger.valueOf((rawParts[i] and 0xFF).toLong()))
        }
        return value
    }

    fun decode(signal: HondaSignal, data: ByteArray): HondaSignalReading {
        val outUnit = signal.outUnit
        val rawParts = extractRawParts(signal, data)
            ?: return HondaSignalReading(
                symbol = signal.symbol,
                unit = outUnit,
                rawParts = emptyList(),
                rawText = "--",
                value = null,
                stateText = null,
                error = "DID data too short (need > ${signal.parts.maxOfOrNull { it.offset } ?: 0} bytes, got ${data.size})",
            )

        val converter = signal.converters.firstOrNull()
        if (converter == null) {
            val rawBig = combineRaw(signal, rawParts)
            return HondaSignalReading(
                symbol = signal.symbol,
                unit = outUnit,
                rawParts = rawParts,
                rawText = rawBig.toString(),
                value = rawBig.toDouble(),
                stateText = null,
            )
        }

        val xsBig: List<BigInteger> = if (converter.equation == 2) {
            rawParts.map { BigInteger.valueOf((it and 0xFF).toLong()) }
        } else {
            listOf(combineRaw(signal, rawParts))
        }
        val xsDouble = xsBig.map { it.toDouble() }
        val rawText = if (xsBig.size == 1) xsBig[0].toString() else xsBig.joinToString(", ")

        if (converter.states.isNotEmpty()) {
            val state = HondaValueConverter.stateText(converter, xsDouble[0])
            return HondaSignalReading(
                symbol = signal.symbol,
                unit = outUnit,
                rawParts = rawParts,
                rawText = rawText,
                value = xsDouble[0],
                stateText = state,
            )
        }

        return HondaSignalReading(
            symbol = signal.symbol,
            unit = outUnit,
            rawParts = rawParts,
            rawText = rawText,
            value = HondaValueConverter.convert(converter, xsDouble),
            stateText = null,
        )
    }

    fun formatReading(reading: HondaSignalReading): String {
        if (reading.error.isNotEmpty()) return reading.error
        if (reading.stateText != null) return reading.stateText
        val value = reading.value ?: return "---"
        if (!value.isFinite()) return value.toString()
        val numStr = if (value == floor(value) && kotlin.math.abs(value) < 1e15) {
            String.format(Locale.US, "%.0f", value)
        } else {
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }
        val unit = reading.effectiveUnit
        return if (unit.isNotEmpty() && unit != "<no units>" && unit != "-1") {
            "$numStr $unit"
        } else {
            numStr
        }
    }

    fun parseHexBytes(hex: String): ByteArray {
        val clean = hex.replace(Regex("[^0-9A-Fa-f]"), "")
        if (clean.length < 2) return ByteArray(0)
        val count = clean.length / 2
        return ByteArray(count) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}

/**
 * Port of `HondaDiagnosticSuite/hondascan/src/ident.rs` vehicle/ECU identity decoders.
 */
object HondaIdentityDecoder {
    fun stripTrailingPadding(data: ByteArray): ByteArray {
        var end = data.size
        while (end > 0) {
            val b = data[end - 1].toInt() and 0xFF
            if (b == 0x00 || b == 0xFF || b == ' '.code) end-- else break
        }
        return data.copyOf(end)
    }

    fun asciiReplace(data: ByteArray): String = buildString(data.size) {
        for (b in data) {
            val v = b.toInt() and 0xFF
            append(if (v < 0x80) v.toChar() else '\uFFFD')
        }
    }

    fun decodeText(data: ByteArray): String {
        val s = asciiReplace(stripTrailingPadding(data))
        return if (s.isNotEmpty() && s.all { it.code in 0x20..0x7E }) {
            s
        } else {
            data.joinToString(" ") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
        }
    }

    /** Strictly 17-character ISO 3779 VIN (rejects I, O, Q and JDM chassis numbers). */
    fun vinOf(data: ByteArray): String? {
        val candidate = asciiReplace(data).filter { it.isLetterOrDigit() }.uppercase(Locale.US)
        return if (candidate.length == 17 && candidate.none { it == 'I' || it == 'O' || it == 'Q' }) {
            candidate
        } else {
            null
        }
    }

    /** JDM Honda `F190` chassis number: `[len, ASCII..., 0x00...]` e.g. `GK3-1234567`. */
    fun chassisOf(data: ByteArray): String? {
        if (data.isEmpty()) return null
        val len = data[0].toInt() and 0xFF
        if (len == 0 || 1 + len > data.size) return null
        for (i in (1 + len) until data.size) {
            if (data[i] != 0.toByte()) return null
        }
        val body = data.copyOfRange(1, 1 + len)
        val dash = body.indexOf('-'.code.toByte())
        if (dash < 0) return null
        val prefix = body.copyOfRange(0, dash)
        val serial = body.copyOfRange(dash + 1, body.size)
        val okPrefix = prefix.size in 2..6 &&
            (prefix[0].toInt() in 'A'.code..'Z'.code) &&
            prefix.drop(1).all { val c = it.toInt(); c in 'A'.code..'Z'.code || c in '0'.code..'9'.code }
        val okSerial = serial.size in 5..8 && serial.all { it.toInt() in '0'.code..'9'.code }
        if (!okPrefix || !okSerial) return null
        return String(body, Charsets.US_ASCII)
    }

    /** Formats `78100T2FA710M1` -> `78100-T2F-A71 0M1` (Honda 5-3-3 layout). */
    fun hondaPartNumber(rawText: String): String {
        val text = rawText.trim().uppercase(Locale.US)
        if (text.length < 11) return rawText.trim()
        val first5Digits = (0 until 5).all { text[it] in '0'..'9' }
        val restAlnum = (5 until text.length).all { text[it] in '0'..'9' || text[it] in 'A'..'Z' }
        if (!first5Digits || !restAlnum) return rawText.trim()
        val a = text.substring(0, 5)
        val b = text.substring(5, 8)
        val c = text.substring(8, 11)
        val rest = text.substring(11)
        return if (rest.isEmpty()) "$a-$b-$c" else "$a-$b-$c $rest"
    }

    /**
     * Picks the most specific HDS `ecus` entry whose wildcard pattern (`*` = any single char)
     * matches `ecuId`, requiring strictly `< 50%` wildcards.
     */
    fun matchEcuEntry(entries: List<HondaEcuEntry>, ecuId: String): HondaEcuEntry? {
        val id = ecuId.trim().uppercase(Locale.US)
        if (id.isEmpty()) return null
        var bestWild = Int.MAX_VALUE
        var best: HondaEcuEntry? = null
        for (entry in entries) {
            val pattern = entry.idPattern.uppercase(Locale.US)
            if (pattern.length != id.length) continue
            var matches = true
            var wild = 0
            for (i in pattern.indices) {
                val p = pattern[i]
                if (p == '*') {
                    wild++
                } else if (p != id[i]) {
                    matches = false
                    break
                }
            }
            if (matches && wild * 2 < pattern.length && wild < bestWild) {
                bestWild = wild
                best = entry
            }
        }
        return best
    }
}

/**
 * Port of `HondaDiagnosticSuite/hondascan/src/diagh_dtc.rs`: applies HDS bit-mapped DIAG-H DTC tables
 * to module bytes already read.
 */
object HondaDiagHDtcDecoder {
    fun requiredAddresses(map: List<HondaDiagHDtcBit>): Set<Int> = map.mapTo(sortedSetOf()) { it.address }

    fun decode(map: List<HondaDiagHDtcBit>, bytesByAddress: Map<Int, Int>): HondaDiagHDecoded {
        val presentByKey = linkedMapOf<Pair<Int, Int>, HondaDiagHDtcBit>()
        val maybeByKey = linkedMapOf<Pair<Int, Int>, HondaDiagHDtcBit>()
        val unread = sortedSetOf<Int>()

        for (bit in map) {
            val byteVal = bytesByAddress[bit.address]
            if (byteVal == null) {
                unread.add(bit.address)
                continue
            }
            if ((byteVal and bit.mask) == 0) continue
            val key = bit.main to bit.sub
            if (bit.singleBit) {
                presentByKey.putIfAbsent(key, bit)
            } else {
                maybeByKey.putIfAbsent(key, bit)
            }
        }

        val comparator = compareBy<HondaDiagHDtcBit>({ it.main }, { it.sub })
        val present = presentByKey.values.sortedWith(comparator)
        val uncertain = maybeByKey.filterKeys { it !in presentByKey }.values.sortedWith(comparator)
        return HondaDiagHDecoded(present = present, uncertain = uncertain, unreadAddresses = unread)
    }

    /** Parses text such as `0:07, 1:20` or `0x00=0x07 0x01=0x04` into `{address -> byte}`. */
    fun parseAddressBytes(input: String): Map<Int, Int> {
        val result = linkedMapOf<Int, Int>()
        val tokens = input.split(',', ';', '\n', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        for (token in tokens) {
            val sep = when {
                ':' in token -> ':'
                '=' in token -> '='
                else -> continue
            }
            val (rawAddr, rawByte) = token.split(sep, limit = 2)
            val addr = parseIntFlexible(rawAddr) ?: continue
            val value = parseIntFlexible(rawByte) ?: continue
            result[addr and 0xFF] = value and 0xFF
        }
        return result
    }

    private fun parseIntFlexible(text: String): Int? {
        val clean = text.trim()
        return if (clean.startsWith("0x", ignoreCase = true)) {
            clean.substring(2).toIntOrNull(16)
        } else {
            clean.toIntOrNull(16)
        }
    }
}

/**
 * Safety-first read-only ISO 14229 (UDS) allowlist ported from `HondaDiagnosticSuite/hondascan/src/uds.rs`.
 * Blocks programming sessions (`10 02`), write-data (`2E`), security access (`27`), IO control (`2F`),
 * routines (`31`), and firmware transfer (`34`/`36`/`37`).
 */
object HondaUdsAllowlist {
    const val DIAG_SESSION: Int = 0x10
    const val CLEAR_DTC: Int = 0x14
    const val READ_DTC_INFO: Int = 0x19
    const val READ_DID: Int = 0x22
    const val TESTER_PRESENT: Int = 0x3E

    val CLEAR_ALL_REQUEST: ByteArray = byteArrayOf(0x14, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())

    private val ALLOWED_SESSIONS = setOf(0x01, 0x03)
    private val ALLOWED_READ_DTC_SUBS = setOf(0x01, 0x02, 0x04, 0x06, 0x0A)
    private val ALLOWED_TESTER_PRESENT_SUBS = setOf(0x00, 0x80)

    data class PolicyDecision(val allowed: Boolean, val reason: String)

    data class ServiceRuleSummary(val sidHex: String, val name: String, val policy: String, val allowed: Boolean)

    val POLICY_MATRIX: List<ServiceRuleSummary> = listOf(
        ServiceRuleSummary("0x10", "DiagnosticSessionControl", "0x01 default & 0x03 extended only (0x02 programming BLOCKED)", true),
        ServiceRuleSummary("0x19", "ReadDTCInformation", "Sub-functions 0x01, 0x02, 0x04, 0x06, 0x0A only", true),
        ServiceRuleSummary("0x22", "ReadDataByIdentifier", "Allowed (read-only)", true),
        ServiceRuleSummary("0x3E", "TesterPresent", "Sub-functions 0x00, 0x80 only", true),
        ServiceRuleSummary("0x14", "ClearDiagnosticInformation", "14 FF FF FF only, explicit confirmation + physical addr only", false),
        ServiceRuleSummary("0x27", "SecurityAccess", "BLOCKED in OpenOBD read-only Honda mode", false),
        ServiceRuleSummary("0x2E", "WriteDataByIdentifier", "BLOCKED (no ECU writes)", false),
        ServiceRuleSummary("0x2F", "InputOutputControlById", "BLOCKED (no actuator override)", false),
        ServiceRuleSummary("0x31", "RoutineControl", "BLOCKED (no factory routines)", false),
        ServiceRuleSummary("0x34/36/37", "RequestDownload / TransferData / Exit", "BLOCKED (no ECU flashing)", false),
    )

    fun check(request: ByteArray, allowClear: Boolean = false, functional: Boolean = false): PolicyDecision {
        if (request.isEmpty()) return PolicyDecision(false, "Empty request")
        val sid = request[0].toInt() and 0xFF
        return when (sid) {
            DIAG_SESSION -> {
                val sub = if (request.size >= 2) request[1].toInt() and 0x7F else -1
                if (request.size == 2 && sub in ALLOWED_SESSIONS) {
                    PolicyDecision(true, "Read-only session 0x${sub.toString(16).uppercase(Locale.US)} allowed")
                } else {
                    PolicyDecision(false, "Session sub-function blocked (only 0x01/0x03 allowed; 0x02 programming forbidden)")
                }
            }
            READ_DTC_INFO -> {
                val sub = if (request.size >= 2) request[1].toInt() and 0x7F else -1
                if (request.size >= 2 && sub in ALLOWED_READ_DTC_SUBS) {
                    PolicyDecision(true, "ReadDTCInformation 0x19 0x${sub.toString(16).uppercase(Locale.US)} allowed")
                } else {
                    PolicyDecision(false, "ReadDTCInformation sub-function not in allowlist")
                }
            }
            READ_DID -> if (request.size >= 3) {
                PolicyDecision(true, "ReadDataByIdentifier allowed")
            } else {
                PolicyDecision(false, "ReadDataByIdentifier requires 2-byte DID")
            }
            TESTER_PRESENT -> {
                val sub = if (request.size >= 2) request[1].toInt() and 0xFF else -1
                if (request.size == 2 && sub in ALLOWED_TESTER_PRESENT_SUBS) {
                    PolicyDecision(true, "TesterPresent allowed")
                } else {
                    PolicyDecision(false, "TesterPresent sub-function must be 0x00 or 0x80")
                }
            }
            CLEAR_DTC -> when {
                !allowClear -> PolicyDecision(false, "Clearing DTCs requires explicit user confirmation (allowClear=true)")
                functional -> PolicyDecision(false, "Refusing 0x14 clear on functional broadcast ID")
                !request.contentEquals(CLEAR_ALL_REQUEST) -> PolicyDecision(false, "Only 14 FF FF FF is allowed")
                else -> PolicyDecision(true, "Explicit physical DTC clear allowed")
            }
            else -> PolicyDecision(
                false,
                String.format(Locale.US, "Service 0x%02X is blocked by OpenOBD read-only Honda safety policy", sid),
            )
        }
    }

    fun nrcName(nrc: Int): String = when (nrc and 0xFF) {
        0x10 -> "generalReject"
        0x11 -> "serviceNotSupported"
        0x12 -> "subFunctionNotSupported"
        0x13 -> "incorrectMessageLengthOrInvalidFormat"
        0x14 -> "responseTooLong"
        0x21 -> "busyRepeatRequest"
        0x22 -> "conditionsNotCorrect"
        0x24 -> "requestSequenceError"
        0x31 -> "requestOutOfRange"
        0x33 -> "securityAccessDenied"
        0x35 -> "invalidKey"
        0x36 -> "exceedNumberOfAttempts"
        0x37 -> "requiredTimeDelayNotExpired"
        0x72 -> "generalProgrammingFailure"
        0x78 -> "responsePending"
        0x7E -> "subFunctionNotSupportedInActiveSession"
        0x7F -> "serviceNotSupportedInActiveSession"
        else -> ""
    }

    fun saeCode(hi: Int, mid: Int): String {
        val h = hi and 0xFF
        val m = mid and 0xFF
        val prefix = charArrayOf('P', 'C', 'B', 'U')[(h ushr 6) and 0x03]
        val value = ((h and 0x3F) shl 8) or m
        return String.format(Locale.US, "%c%04X", prefix, value)
    }

    /** Parses the 4-byte-per-record payload following `59 02 <availabilityMask>`. */
    fun parseDtcRecords(data: ByteArray): List<HondaUdsDtcRecord> {
        val out = ArrayList<HondaUdsDtcRecord>(data.size / 4)
        var i = 0
        while (i + 3 < data.size) {
            val c0 = data[i].toInt() and 0xFF
            val c1 = data[i + 1].toInt() and 0xFF
            val c2 = data[i + 2].toInt() and 0xFF
            val c3 = data[i + 3].toInt() and 0xFF
            if (c0 == 0 && c1 == 0 && c2 == 0) {
                i += 4
                continue
            }
            out.add(
                HondaUdsDtcRecord(
                    code = saeCode(c0, c1),
                    failureType = c2,
                    status = c3,
                    raw = data.copyOfRange(i, i + 4),
                ),
            )
            i += 4
        }
        return out
    }
}
