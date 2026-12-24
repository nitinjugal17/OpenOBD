package com.example.openobd.domain.caruspex

import com.example.openobd.domain.opendbc.OpendbcParser
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/**
 * Pure-Kotlin recursive-descent evaluator for Torque-style OBD-II equations used
 * across Caruspex's 35 bundled EV & manufacturer PID packs (454 equations).
 *
 * Also bridges Caruspex's inline `DBC:<start>|<len>@<1|0><+|->(<factor>,<offset>)`
 * broadcast-CAN specs (e.g. Tesla Model 3/Y) straight into [OpendbcParser] —
 * supporting semicolon-separated multiplexed variants (`m<lo>[-<hi>]@<bit>|<len>`).
 */
object TorqueExpressionEvaluator {

    private val DBC_SPEC_REGEX = Regex(
        """DBC:(\d+)\|(\d+)@([01])([+-])\(([^,]+),([^)]+)\)(.*)""",
        RegexOption.IGNORE_CASE,
    )
    private val MUX_COND_REGEX = Regex("""m(\d+)(?:-(\d+))?@(\d+)\|(\d+)""")

    fun evaluate(equation: String, bytes: ByteArray): Result<Double> = runCatching {
        val cleaned = equation.trim()
        require(cleaned.isNotEmpty()) { "Empty equation" }
        if (cleaned.startsWith("DBC:", ignoreCase = true)) {
            return@runCatching evaluateDbcSpec(cleaned, bytes)
        }
        val parser = Parser(cleaned, bytes)
        val value = parser.parseExpr()
        parser.skipWs()
        require(parser.isAtEnd) { "Unexpected trailing token at pos ${parser.pos} in '$cleaned'" }
        if (value.isNaN() || value.isInfinite()) 0.0 else value
    }

    private fun evaluateDbcSpec(spec: String, bytes: ByteArray): Double {
        val variants = spec.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        var fallback: (() -> Double)? = null
        for (variant in variants) {
            val m = DBC_SPEC_REGEX.matchEntire(variant) ?: continue
            val startBit = m.groupValues[1].toInt()
            val size = m.groupValues[2].toInt()
            val endian = m.groupValues[3]
            val sign = m.groupValues[4]
            val factor = m.groupValues[5].trim()
            val offset = m.groupValues[6].trim()
            val evalFn = { decodeViaOpendbc(startBit, size, endian, sign, factor, offset, bytes) }
            if (fallback == null) fallback = evalFn
            val conds = MUX_COND_REGEX.findAll(m.groupValues[7]).toList()
            val allMatch = conds.all { cm ->
                val lo = cm.groupValues[1].toLong()
                val hi = cm.groupValues[2].takeIf { it.isNotEmpty() }?.toLong() ?: lo
                val mStart = cm.groupValues[3].toInt()
                val mSize = cm.groupValues[4].toInt()
                val muxVal = decodeViaOpendbc(mStart, mSize, endian, "+", "1", "0", bytes).toLong()
                muxVal in lo..hi
            }
            if (conds.isEmpty() || allMatch) return evalFn()
        }
        return (fallback ?: error("Invalid DBC equation: $spec"))()
    }

    private fun decodeViaOpendbc(
        startBit: Int,
        size: Int,
        endian: String,
        sign: String,
        factor: String,
        offset: String,
        bytes: ByteArray,
    ): Double {
        val padded = if (bytes.size >= 8) bytes else bytes.copyOf(8)
        val dbcText = "BO_ 1 Inline: ${padded.size} ECU\n SG_ sig : $startBit|$size@$endian$sign ($factor,$offset) [0|0] \"\" ECU\n"
        val dbc = OpendbcParser.parse("inline", dbcText)
        val msg = dbc.messagesByAddress[1L] ?: return 0.0
        return OpendbcParser.decodeMessage(msg, padded).signals.firstOrNull()?.physicalValue ?: 0.0
    }

    fun formatValue(value: Double, unit: String): String {
        val num = when {
            value == floor(value) && abs(value) < 1e9 -> value.toLong().toString()
            abs(value) >= 100 -> String.format(Locale.US, "%.1f", value)
            abs(value) >= 1 -> String.format(Locale.US, "%.2f", value)
            else -> String.format(Locale.US, "%.3f", value)
        }
        return if (unit.isBlank()) num else "$num $unit"
    }

    fun variableToIndex(name: String): Int {
        var idx = 0
        for (ch in name.uppercase(Locale.US)) {
            require(ch in 'A'..'Z') { "Invalid byte variable: $name" }
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return idx - 1
    }

    private fun byteAt(bytes: ByteArray, index: Int): Int {
        return if (index in bytes.indices) bytes[index].toInt() and 0xFF else 0
    }

    private class Parser(private val src: String, private val bytes: ByteArray) {
        var pos: Int = 0
        val isAtEnd: Boolean get() = pos >= src.length

        fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        fun parseExpr(): Double = parseBitOr()

        private fun parseBitOr(): Double {
            var left = parseShift()
            while (true) {
                skipWs()
                if (peek() == '|') {
                    pos++
                    val right = parseShift()
                    left = (left.toLong() or right.toLong()).toDouble()
                } else {
                    return left
                }
            }
        }

        private fun parseShift(): Double {
            var left = parseAddSub()
            while (true) {
                skipWs()
                if (peek() == '<') {
                    pos++
                    if (peek() == '<') pos++
                    val right = parseAddSub().toInt().coerceIn(0, 62)
                    left = (left.toLong() shl right).toDouble()
                } else {
                    return left
                }
            }
        }

        private fun parseAddSub(): Double {
            var left = parseMulDiv()
            while (true) {
                skipWs()
                when (peek()) {
                    '+' -> {
                        pos++
                        left += parseMulDiv()
                    }
                    '-' -> {
                        pos++
                        left -= parseMulDiv()
                    }
                    else -> return left
                }
            }
        }

        private fun parseMulDiv(): Double {
            var left = parseUnary()
            while (true) {
                skipWs()
                when (peek()) {
                    '*' -> {
                        pos++
                        left *= parseUnary()
                    }
                    '/' -> {
                        pos++
                        val right = parseUnary()
                        left = if (right == 0.0) 0.0 else left / right
                    }
                    else -> return left
                }
            }
        }

        private fun parseUnary(): Double {
            skipWs()
            return when (peek()) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    -parseUnary()
                }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipWs()
            val c = peek()
            return when {
                c == '(' -> {
                    pos++
                    val v = parseExpr()
                    skipWs()
                    require(peek() == ')') { "Missing ')' at pos $pos" }
                    pos++
                    v
                }
                c == '{' -> parseBitExtract()
                c == '[' -> parseBracketByte()
                c.isDigit() || c == '.' -> parseNumber()
                c.isLetter() -> parseIdentOrCall()
                else -> error("Unexpected char '$c' at pos $pos in '$src'")
            }
        }

        private fun parseBitExtract(): Double {
            pos++ // '{'
            skipWs()
            val byteVal = if (peek() == '[') {
                parseBracketByte().toInt()
            } else {
                val start = pos
                while (pos < src.length && src[pos].isLetter()) pos++
                val name = src.substring(start, pos)
                byteAt(bytes, variableToIndex(name))
            }
            skipWs()
            require(peek() == ':') { "Expected ':' in bit extract at pos $pos" }
            pos++
            skipWs()
            val bit = parseNumber().toInt().coerceIn(0, 7)
            skipWs()
            require(peek() == '}') { "Expected '}' in bit extract at pos $pos" }
            pos++
            return ((byteVal shr bit) and 1).toDouble()
        }

        private fun parseBracketByte(): Double {
            pos++ // '['
            skipWs()
            val idx = parseNumber().toInt()
            skipWs()
            require(peek() == ']') { "Expected ']' at pos $pos" }
            pos++
            return byteAt(bytes, idx).toDouble()
        }

        private fun parseNumber(): Double {
            skipWs()
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            return src.substring(start, pos).toDouble()
        }

        private fun parseIdentOrCall(): Double {
            val start = pos
            while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
            val ident = src.substring(start, pos)
            skipWs()
            if (peek() != '(') {
                return byteAt(bytes, variableToIndex(ident)).toDouble()
            }
            pos++ // '('
            val args = mutableListOf<Double>()
            skipWs()
            if (peek() != ')') {
                args.add(parseExpr())
                while (true) {
                    skipWs()
                    if (peek() == ':' || peek() == ',') {
                        pos++
                        args.add(parseExpr())
                    } else {
                        break
                    }
                }
            }
            skipWs()
            require(peek() == ')') { "Missing ')' after $ident( at pos $pos" }
            pos++
            return applyFunction(ident.uppercase(Locale.US), args)
        }

        private fun applyFunction(fn: String, args: List<Double>): Double = when (fn) {
            "INT" -> floor(args.firstOrNull() ?: 0.0)
            "ABS" -> abs(args.firstOrNull() ?: 0.0)
            "MIN" -> args.minOrNull() ?: 0.0
            "MAX" -> args.maxOrNull() ?: 0.0
            "SIGNED" -> {
                val raw = (args.firstOrNull() ?: 0.0).toInt() and 0xFF
                if (raw >= 128) (raw - 256).toDouble() else raw.toDouble()
            }
            "SIGNED16" -> {
                val raw = (args.firstOrNull() ?: 0.0).toInt() and 0xFFFF
                if (raw >= 32768) (raw - 65536).toDouble() else raw.toDouble()
            }
            "INT16" -> {
                val hi = (args.getOrNull(0) ?: 0.0).toInt() and 0xFF
                val lo = (args.getOrNull(1) ?: 0.0).toInt() and 0xFF
                ((hi shl 8) or lo).toDouble()
            }
            "INT24" -> {
                val b0 = (args.getOrNull(0) ?: 0.0).toLong() and 0xFF
                val b1 = (args.getOrNull(1) ?: 0.0).toLong() and 0xFF
                val b2 = (args.getOrNull(2) ?: 0.0).toLong() and 0xFF
                ((b0 shl 16) or (b1 shl 8) or b2).toDouble()
            }
            "INT32" -> {
                val b0 = (args.getOrNull(0) ?: 0.0).toLong() and 0xFF
                val b1 = (args.getOrNull(1) ?: 0.0).toLong() and 0xFF
                val b2 = (args.getOrNull(2) ?: 0.0).toLong() and 0xFF
                val b3 = (args.getOrNull(3) ?: 0.0).toLong() and 0xFF
                ((b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3).toDouble()
            }
            else -> error("Unsupported Torque function: $fn")
        }
    }
}
