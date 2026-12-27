package com.example.openobd.domain.obdb

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin port of the official OBDb v3 signalset parser, bit extractor, formula engine,
 * year-range resolver, and 11-bit/29-bit CAN addressing resolver.
 * Reference: https://github.com/OBDb/.schemas (`python/can/signals.py`, `python/signalsets/year_range.py`)
 * Licensed under CC BY-SA 4.0; see THIRD_PARTY_NOTICES.md.
 */
object ObdbSignalDecoder {

    private val ALLOWED_READ_SERVICES = setOf("01", "21", "22")
    private val DOUBLE_EPSILON = Math.ulp(1.0)
    private val YEAR_RANGE_REGEX = Regex("^(\\d{4})-(\\d{4})\\.json$", RegexOption.IGNORE_CASE)

    private val tolerantJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Strictly permits only read-only OBDb services (`01`, `21`, `22`). */
    fun isAllowedReadService(service: String): Boolean = service.uppercase(Locale.US) in ALLOWED_READ_SERVICES

    /**
     * Parses an OBDb `signalsets/v3/<variant>.json` document tolerantly (unknown future schema fields
     * are ignored so upstream schema additions never break older app builds).
     */
    fun parseSignalSetJson(repo: String, variant: String, rawJson: String): ObdbSignalSet {
        val root = tolerantJson.parseToJsonElement(rawJson).jsonObject
        val notice = root["notice"]?.asStringOrNull()

        val ecus = (root["ecu"] as? JsonArray)?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val hdr = obj["hdr"]?.asStringOrNull() ?: return@mapNotNull null
            ObdbEcuEntry(
                hdr = hdr.uppercase(Locale.US),
                eax = obj["eax"]?.asStringOrNull()?.uppercase(Locale.US),
                rax = obj["rax"]?.asStringOrNull()?.uppercase(Locale.US),
                filter = (obj["filter"] as? JsonObject)?.let(::parseYearFilter),
                type = obj["type"]?.asStringOrNull() ?: "unknown",
            )
        }.orEmpty()

        val commandsArray = root["commands"] as? JsonArray
            ?: throw IllegalArgumentException("OBDb signalset missing required 'commands' array")

        val commands = commandsArray.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val hdr = obj["hdr"]?.asStringOrNull()?.uppercase(Locale.US) ?: return@mapNotNull null
            val cmdObj = obj["cmd"] as? JsonObject ?: return@mapNotNull null
            val (service, pidRaw) = extractServiceAndPid(cmdObj) ?: return@mapNotNull null
            val signalsArr = obj["signals"] as? JsonArray ?: return@mapNotNull null
            val signals = signalsArr.mapNotNull { sEl -> parseSignalDef(sEl as? JsonObject) }
            if (signals.isEmpty()) return@mapNotNull null

            ObdbCommandDef(
                hdr = hdr,
                rax = obj["rax"]?.asStringOrNull()?.uppercase(Locale.US),
                eax = obj["eax"]?.asStringOrNull()?.uppercase(Locale.US),
                pri = obj["pri"]?.asStringOrNull()?.uppercase(Locale.US),
                tst = obj["tst"]?.asStringOrNull()?.uppercase(Locale.US),
                tmo = obj["tmo"]?.asStringOrNull()?.uppercase(Locale.US),
                fcm1 = obj["fcm1"]?.asBooleanOrNull() ?: false,
                proto = obj["proto"]?.asStringOrNull(),
                din = obj["din"]?.asStringOrNull()?.uppercase(Locale.US),
                dout = obj["dout"]?.asStringOrNull()?.uppercase(Locale.US),
                baud = obj["baud"]?.asIntOrNull(),
                service = service,
                pidHex = pidRaw.uppercase(Locale.US),
                freq = obj["freq"]?.asDoubleOrNull() ?: 1.0,
                filter = (obj["filter"] as? JsonObject)?.let(::parseYearFilter),
                signals = signals,
            )
        }

        val groups = (root["signalGroups"] as? JsonArray)?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.asStringOrNull() ?: return@mapNotNull null
            val regex = obj["matchingRegex"]?.asStringOrNull() ?: return@mapNotNull null
            ObdbSignalGroup(
                id = id,
                name = obj["name"]?.asStringOrNull(),
                path = obj["path"]?.asStringOrNull(),
                matchingRegex = regex,
                suggestedMetricGroup = obj["suggestedMetricGroup"]?.asStringOrNull(),
            )
        }.orEmpty()

        return ObdbSignalSet(
            repo = repo,
            variant = variant,
            notice = notice,
            ecus = ecus,
            commands = commands,
            signalGroups = groups,
        )
    }

    private fun extractServiceAndPid(cmdObj: JsonObject): Pair<String, String>? {
        for (svc in listOf("21", "22", "01")) {
            val raw = cmdObj[svc] ?: continue
            val pidHex = when (raw) {
                is JsonPrimitive -> if (raw.isString) {
                    raw.content
                } else {
                    raw.intOrNull?.let { v ->
                        if (svc == "22") String.format(Locale.US, "%04X", v) else String.format(Locale.US, "%02X", v)
                    }
                }
                else -> null
            } ?: continue
            return svc to pidHex
        }
        return null
    }

    private fun parseYearFilter(obj: JsonObject): ObdbYearFilter = ObdbYearFilter(
        from = obj["from"]?.asIntOrNull(),
        to = obj["to"]?.asIntOrNull(),
        years = (obj["years"] as? JsonArray)?.mapNotNull { it.asIntOrNull() },
    )

    private fun parseSignalDef(obj: JsonObject?): ObdbSignalDef? {
        if (obj == null) return null
        val id = obj["id"]?.asStringOrNull() ?: return null
        val name = obj["name"]?.asStringOrNull() ?: id
        val fmtObj = obj["fmt"] as? JsonObject ?: return null
        val len = fmtObj["len"]?.asIntOrNull() ?: return null
        val mapObj = fmtObj["map"] as? JsonObject
        val enumMap = linkedMapOf<String, ObdbEnumValue>()
        if (mapObj != null) {
            for ((k, v) in mapObj) {
                val entry = when (v) {
                    is JsonObject -> ObdbEnumValue(
                        value = v["value"]?.asStringOrNull() ?: "",
                        description = v["description"]?.asStringOrNull() ?: "",
                    )
                    is JsonPrimitive -> ObdbEnumValue(value = v.content, description = v.content)
                    else -> ObdbEnumValue(value = v.toString(), description = "")
                }
                enumMap[k] = entry
            }
        }
        val fmt = ObdbSignalFormat(
            bix = fmtObj["bix"]?.asIntOrNull() ?: 0,
            len = len,
            blsb = fmtObj["blsb"]?.asBooleanOrNull() ?: false,
            sign = fmtObj["sign"]?.asBooleanOrNull() ?: false,
            min = fmtObj["min"]?.asDoubleOrNull() ?: 0.0,
            max = fmtObj["max"]?.asDoubleOrNull(),
            add = fmtObj["add"]?.asDoubleOrNull() ?: 0.0,
            mul = fmtObj["mul"]?.asDoubleOrNull() ?: 1.0,
            div = fmtObj["div"]?.asDoubleOrNull() ?: 1.0,
            unit = fmtObj["unit"]?.asStringOrNull() ?: "",
            nullmin = fmtObj["nullmin"]?.asDoubleOrNull(),
            nullmax = fmtObj["nullmax"]?.asDoubleOrNull(),
            omin = fmtObj["omin"]?.asDoubleOrNull(),
            omax = fmtObj["omax"]?.asDoubleOrNull(),
            oval = fmtObj["oval"]?.asDoubleOrNull(),
            map = enumMap,
        )
        return ObdbSignalDef(
            id = id,
            name = name,
            description = obj["description"]?.asStringOrNull(),
            path = obj["path"]?.asStringOrNull(),
            hidden = obj["hidden"]?.asBooleanOrNull() ?: false,
            suggestedMetric = obj["suggestedMetric"]?.asStringOrNull(),
            fmt = fmt,
        )
    }

    /**
     * Exact port of `OBDb/.schemas/python/can/signals.py::_extract_bits`.
     * MSB-first bit numbering; when `bytesLsb` is true and `bitLength > 8`, reverses only
     * the byte slice spanned by `[startBit, startBit + bitLength)`.
     */
    fun extractBits(data: ByteArray, bitOffset: Int, bitLength: Int, bytesLsb: Boolean = false): Long {
        require(bitOffset >= 0 && bitLength in 1..62) {
            "Unsupported bit range: offset=$bitOffset len=$bitLength"
        }
        val totalBits = data.size * 8
        val endBit = bitOffset + bitLength
        require(endBit <= totalBits) {
            "Not enough data: need $endBit bits, have $totalBits"
        }

        val working = data.copyOf()
        if (bytesLsb && bitLength > 8) {
            val startByte = bitOffset / 8
            val endByte = min((endBit - 1) / 8 + 1, working.size)
            var l = startByte
            var r = endByte - 1
            while (l < r) {
                val tmp = working[l]
                working[l] = working[r]
                working[r] = tmp
                l++
                r--
            }
        }

        var result = 0L
        for (i in bitOffset until endBit) {
            val byteIdx = i / 8
            val bitIdx = 7 - (i % 8)
            if ((working[byteIdx].toInt() and (1 shl bitIdx)) != 0) {
                result = result or (1L shl (endBit - i - 1))
            }
        }
        return result
    }

    fun twosComplement(value: Long, bits: Int): Long {
        if (bits !in 1..62) return value
        val signBit = 1L shl (bits - 1)
        return if ((value and signBit) != 0L) value - (1L shl bits) else value
    }

    /** Decodes a single OBDb signal definition against a response payload buffer. */
    fun decodeSignal(signal: ObdbSignalDef, data: ByteArray): ObdbDecodedReading {
        val fmt = signal.fmt
        return try {
            if (fmt.isEnum) {
                val raw = extractBits(data, fmt.bix, fmt.len, bytesLsb = fmt.blsb)
                val signedRaw = if (fmt.sign) twosComplement(raw, fmt.len) else raw
                val entry = fmt.map[signedRaw.toString()] ?: fmt.map[raw.toString()]
                ObdbDecodedReading(
                    signalId = signal.id,
                    name = signal.name,
                    numericValue = signedRaw.toDouble(),
                    enumValue = entry,
                    formattedValue = entry?.value ?: "Unmapped ($signedRaw)",
                    unitLabel = "",
                )
            } else {
                var raw = extractBits(data, fmt.bix, fmt.len, bytesLsb = fmt.blsb)
                if (fmt.sign) raw = twosComplement(raw, fmt.len)
                val divisor = if (fmt.div == 0.0) 1.0 else fmt.div
                var value = (raw.toDouble() * fmt.mul / divisor) + fmt.add
                val maxVal = fmt.max
                if (maxVal != null && maxVal > fmt.min) {
                    value = max(fmt.min, min(value, maxVal))
                }
                val isNull = (fmt.nullmin != null && value <= fmt.nullmin + DOUBLE_EPSILON) ||
                    (fmt.nullmax != null && value >= fmt.nullmax - DOUBLE_EPSILON)
                val unit = shortUnit(fmt.unit)
                if (isNull) {
                    ObdbDecodedReading(
                        signalId = signal.id,
                        name = signal.name,
                        numericValue = null,
                        enumValue = null,
                        formattedValue = "N/A",
                        unitLabel = unit,
                        isNullBound = true,
                    )
                } else {
                    ObdbDecodedReading(
                        signalId = signal.id,
                        name = signal.name,
                        numericValue = value,
                        enumValue = null,
                        formattedValue = formatValue(value, fmt.unit),
                        unitLabel = unit,
                    )
                }
            }
        } catch (e: Exception) {
            ObdbDecodedReading(
                signalId = signal.id,
                name = signal.name,
                numericValue = null,
                enumValue = null,
                formattedValue = "--",
                unitLabel = shortUnit(fmt.unit),
                error = e.message ?: "Decode error",
            )
        }
    }

    /**
     * Exact port of `OBDb/.schemas/python/can/signals.py::Command.from_json` 29-bit/11-bit header mapping.
     * Returns `(txHeaderHex, rxHeaderHexOrNull)`.
     */
    fun resolveCanHeaders(cmd: ObdbCommandDef): Pair<String, String?> {
        val hexRe = Regex("^[0-9A-Fa-f]{3,8}$")
        if (cmd.hdr.length == 3 && !cmd.is29Bit) {
            val tx = cmd.hdr.uppercase(Locale.US).takeIf { hexRe.matches(it) } ?: "7DF"
            val rx = cmd.rax?.uppercase(Locale.US)?.takeIf { hexRe.matches(it) }
            return tx to rx
        }
        val hdrVal = cmd.hdr.toLongOrNull(16) ?: return "7DF" to null
        val priVal = (cmd.pri?.toLongOrNull(16) ?: 0x18L) and 0x1FL
        val txId = if (cmd.hdr.length <= 4) {
            (priVal shl 24) or ((hdrVal and 0xFFFFL) shl 8) or 0xF1L
        } else {
            hdrVal and 0x1FFFFFFFL
        }
        val rxHex = cmd.rax?.let { rawRax ->
            val raxVal = rawRax.toLongOrNull(16) ?: return@let null
            val rxId = when {
                raxVal > 0xFFFFFFL -> raxVal and 0x1FFFFFFFL
                raxVal <= 0xFFL -> (priVal shl 24) or 0x00DAF100L or (raxVal and 0xFFL)
                cmd.pri != null -> (priVal shl 24) or (raxVal and 0xFFFFFFL)
                else -> (0x18L shl 24) or (raxVal and 0xFFFFFFL)
            }
            String.format(Locale.US, "%08X", rxId)
        }
        return String.format(Locale.US, "%08X", txId) to rxHex
    }

    /**
     * Exact port of `OBDb/.schemas/python/signalsets/loader.py::find_signalset_for_year`.
     * Picks the narrowest `YYYY-YYYY.json` covering `modelYear`, else `default.json`.
     */
    fun selectVariantFile(availableFiles: List<String>, modelYear: Int?): String {
        if (availableFiles.isEmpty()) return "default.json"
        if (modelYear != null) {
            val best = availableFiles.mapNotNull { file ->
                val m = YEAR_RANGE_REGEX.matchEntire(file) ?: return@mapNotNull null
                val start = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val end = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                if (modelYear in start..end) Triple(file, end - start, start) else null
            }.minByOrNull { it.second }
            if (best != null) return best.first
        }
        return availableFiles.firstOrNull { it.equals("default.json", ignoreCase = true) }
            ?: availableFiles.first()
    }

    fun formatValue(value: Double, rawUnit: String): String {
        if (!value.isFinite()) return value.toString()
        val numStr = if (value == floor(value) && abs(value) < 1e15) {
            String.format(Locale.US, "%.0f", value)
        } else {
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }
        val unit = shortUnit(rawUnit)
        return if (unit.isNotEmpty()) "$numStr $unit" else numStr
    }

    fun shortUnit(rawUnit: String): String = when (rawUnit) {
        "celsius" -> "°C"
        "fahrenheit" -> "°F"
        "kelvin" -> "K"
        "percent" -> "%"
        "volts" -> "V"
        "millivolts" -> "mV"
        "kilovolts" -> "kV"
        "amps" -> "A"
        "milliamps" -> "mA"
        "kiloamps" -> "kA"
        "ampereHours" -> "Ah"
        "milliampereHours" -> "mAh"
        "kilowatts" -> "kW"
        "watts" -> "W"
        "kilowattHours" -> "kWh"
        "rpm" -> "RPM"
        "kilometers" -> "km"
        "miles" -> "mi"
        "kilometersPerHour" -> "km/h"
        "milesPerHour" -> "mph"
        "metersPerSecond" -> "m/s"
        "kilopascal" -> "kPa"
        "psi" -> "psi"
        "bars" -> "bar"
        "liters" -> "L"
        "gallons" -> "gal"
        "litersPerHour" -> "L/h"
        "gramsPerSecond" -> "g/s"
        "newtonMeters" -> "Nm"
        "poundFoot" -> "lb-ft"
        "degrees" -> "°"
        "seconds" -> "s"
        "milliseconds" -> "ms"
        "minutes" -> "min"
        "hours" -> "h"
        "ohms" -> "Ω"
        "milliohms" -> "mΩ"
        "kiloohms" -> "kΩ"
        "hertz" -> "Hz"
        "kilohertz" -> "kHz"
        "scalar", "unknown", "normal", "onoff", "offon", "yesno", "noyes", "ascii", "hex", "" -> ""
        else -> rawUnit
    }

    /** Formats a live response prefix (`62XXXX` / `41XX` / `61XX`) check helper. */
    fun extractObdbPayload(rawResponse: String, cmd: ObdbCommandDef): ByteArray? {
        val upper = rawResponse.uppercase(Locale.US)
        if (listOf("NO DATA", "UNABLE TO CONNECT", "ERROR", "STOPPED").any { upper.contains(it) }) return null
        val (_, rxHeader) = resolveCanHeaders(cmd)
        val sourceAddr = if (cmd.is29Bit && rxHeader != null && rxHeader.length == 8) {
            rxHeader.takeLast(2).toIntOrNull(16)
        } else {
            null
        }
        val prefix = cmd.expectedPositivePrefix
        // Reject negative responses (7F <sid> <nrc>) even when CAN headers are echoed
        val negSid = "7F${cmd.service.uppercase(Locale.US).padStart(2, '0')}"
        val compactUpper = upper.replace(Regex("[^0-9A-F]"), "")
        if (compactUpper.contains(negSid) && !compactUpper.contains(prefix)) return null
        val afterPrefix = com.example.openobd.domain.honda.HondaVcan.extractIsoTp29BitPayload(
            rawResponse = upper,
            expectedPrefix = prefix,
            sourceAddress = sourceAddr,
        )
        return afterPrefix
    }

    private fun JsonElement.asStringOrNull(): String? = (this as? JsonPrimitive)?.takeIf { !it.isString || it.content.isNotEmpty() }?.content
    private fun JsonElement.asIntOrNull(): Int? = (this as? JsonPrimitive)?.intOrNull
    private fun JsonElement.asDoubleOrNull(): Double? = (this as? JsonPrimitive)?.doubleOrNull
    private fun JsonElement.asBooleanOrNull(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
}
