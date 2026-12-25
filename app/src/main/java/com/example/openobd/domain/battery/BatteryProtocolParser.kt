package com.example.openobd.domain.battery

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/**
 * Signatures and multi-protocol frame decoder for:
 * 1. KONNWEI battery testers (BK100, BK200, KW208, KW210, KW600, KW650, KW680, KW710)
 * 2. BM2 / BM6 / Ancel BM200 BLE battery monitors
 * 3. Open-hardware DIY testers (ESP32/Arduino/nRF52 + INA219/INA226) sending JSON, KV, or CSV
 * 4. Standard BLE Battery Service (0x180F / 0x2A19)
 */
object BatteryProtocolParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val konnweiSignatures = listOf(
        "BK100", "BK200", "KW208", "KW210", "KW510", "KW600", "KW650", "KW680", "KW710",
        "KONNWEI", "KDIAG", "BATT TEST",
    )

    private val bmSignatures = listOf(
        "BM2", "BM6", "BM200", "BM300", "ANCEL", "BATTERY MONITOR", "BATMON",
    )

    private val openHwSignatures = listOf(
        "OPENBATT", "BATT-LAB", "BATT_LAB", "INA219", "INA226", "ESP32-BATT", "ESP32_BATT",
        "HM-10", "HM10", "JDY-", "NRF52", "OPENHW",
    )

    fun classifyDeviceName(name: String?): Pair<BatteryProtocolKind, Boolean> {
        val upper = name.orEmpty().uppercase(Locale.US)
        if (konnweiSignatures.any { upper.contains(it) }) {
            return BatteryProtocolKind.KONNWEI_BLE to true
        }
        if (bmSignatures.any { upper.contains(it) }) {
            return BatteryProtocolKind.BM2_BM6_BLE to true
        }
        if (openHwSignatures.any { upper.contains(it) } || upper.contains("BATT")) {
            return BatteryProtocolKind.OPEN_HW_JSON_CSV to true
        }
        return BatteryProtocolKind.OPEN_HW_JSON_CSV to false
    }

    /**
     * Parses incoming raw BLE notification bytes into a normalized [LiveBatteryReading].
     * Handles binary Konnwei/BM2 frames, standard 1-byte Battery Service %, JSON, key=value, and plain voltage strings.
     */
    fun parseFrame(
        bytes: ByteArray,
        protocolHint: BatteryProtocolKind,
        isStandardBatteryLevelChar: Boolean = false,
        config: BatteryConfig = BatteryConfig(),
    ): LiveBatteryReading? {
        if (bytes.isEmpty()) return null

        val hex = bytes.joinToString(" ") { "%02X".format(java.util.Locale.US, it) }

        // 1. Standard BLE Battery Service 0x2A19 (single byte 0..100%)
        if (isStandardBatteryLevelChar && bytes.size == 1) {
            val soc = (bytes[0].toInt() and 0xFF).coerceIn(0, 100).toDouble()
            val estV = config.chemistry.nominalEmptyV + (config.chemistry.nominalFullV - config.chemistry.nominalEmptyV) * (soc / 100.0)
            return LiveBatteryReading(
                voltageV = estV,
                reportedSocPct = soc,
                protocolKind = BatteryProtocolKind.STANDARD_BLE_BAS,
                rawFrame = "HEX:$hex",
            )
        }

        // 2. Check for printable ASCII / UTF-8 frames first (Open-HW JSON/CSV, KW ASCII, AT/ELM ATRV)
        val printableRatio = bytes.count { b ->
            val v = b.toInt() and 0xFF
            v in 0x20..0x7E || v == 0x0A || v == 0x0D || v == 0x09
        }.toDouble() / bytes.size.toDouble()

        if (printableRatio >= 0.85) {
            val text = bytes.toString(Charsets.UTF_8).trim()
            parseTextPayload(text, protocolHint)?.let { return it }
        }

        // 3. Binary KONNWEI BK100/BK200 style frames:
        //    Common frames start with AA 01 / F5 / 0x01 and encode voltage in big/little-endian mV or 0.01V.
        if (bytes.size >= 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF

            // Frame variant A: [0xF5, len, ..., vHigh, vLow (0.01V or mV)] or [0xAA, 0x01, vHigh, vLow, ...]
            if ((b0 == 0xAA || b0 == 0xA5 || b0 == 0x55) && bytes.size >= 4) {
                val mvBe = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
                val v = normalizeRawVoltage(mvBe)
                if (v != null) {
                    val tempC = if (bytes.size >= 5) {
                        val rawT = bytes[4].toInt()
                        if (rawT in -35..95) rawT.toDouble() else null
                    } else null
                    val rMohm = if (bytes.size >= 7) {
                        val rawR = ((bytes[5].toInt() and 0xFF) shl 8) or (bytes[6].toInt() and 0xFF)
                        (rawR / 100.0).takeIf { it in 0.5..99.0 }
                    } else null
                    val cca = if (bytes.size >= 9) {
                        (((bytes[7].toInt() and 0xFF) shl 8) or (bytes[8].toInt() and 0xFF)).takeIf { it in 50..2500 }
                    } else null
                    return LiveBatteryReading(
                        voltageV = v,
                        temperatureC = tempC,
                        resistanceMohm = rMohm,
                        reportedCca = cca,
                        protocolKind = if (b0 == 0xAA) BatteryProtocolKind.KONNWEI_BLE else protocolHint,
                        rawFrame = "HEX:$hex",
                    )
                }
            }

            // Frame variant B: BM2/BM6 binary packet where bytes 1..2 or 2..3 carry millivolts or centivolts
            if (protocolHint == BatteryProtocolKind.BM2_BM6_BLE || b0 == 0xD1 || b1 == 0x55) {
                val mvCandidate = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
                val v = normalizeRawVoltage(mvCandidate)
                if (v != null) {
                    return LiveBatteryReading(
                        voltageV = v,
                        protocolKind = BatteryProtocolKind.BM2_BM6_BLE,
                        rawFrame = "HEX:$hex",
                    )
                }
            }
        }

        // 4. Compact 2-byte big-endian millivolt / centivolt fallback (e.g., open-hardware minimal BLE)
        if (bytes.size == 2) {
            val raw = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)
            val v = normalizeRawVoltage(raw)
            if (v != null) {
                return LiveBatteryReading(
                    voltageV = v,
                    protocolKind = protocolHint,
                    rawFrame = "HEX:$hex",
                )
            }
        }

        return null
    }

    fun parseTextPayload(
        rawText: String,
        protocolHint: BatteryProtocolKind = BatteryProtocolKind.OPEN_HW_JSON_CSV,
    ): LiveBatteryReading? {
        val text = rawText.trim()
        if (text.isEmpty()) return null

        // JSON payload from open hardware: {"v":12.64,"i":-0.12,"t":24.5,"r":4.1,"cca":615,"soc":92,"soh":89}
        if (text.startsWith("{") && text.endsWith("}")) {
            val parsed = runCatching {
                val obj = json.parseToJsonElement(text).jsonObject
                val v = obj["v"]?.jsonPrimitive?.doubleOrNull
                    ?: obj["voltage"]?.jsonPrimitive?.doubleOrNull
                    ?: obj["volt"]?.jsonPrimitive?.doubleOrNull
                    ?: return@runCatching null
                if (v !in 3.0..36.0) return@runCatching null
                LiveBatteryReading(
                    voltageV = v,
                    currentA = obj["i"]?.jsonPrimitive?.doubleOrNull ?: obj["current"]?.jsonPrimitive?.doubleOrNull ?: obj["a"]?.jsonPrimitive?.doubleOrNull,
                    temperatureC = obj["t"]?.jsonPrimitive?.doubleOrNull ?: obj["temp"]?.jsonPrimitive?.doubleOrNull,
                    resistanceMohm = obj["r"]?.jsonPrimitive?.doubleOrNull ?: obj["ir"]?.jsonPrimitive?.doubleOrNull ?: obj["mohm"]?.jsonPrimitive?.doubleOrNull,
                    reportedCca = obj["cca"]?.jsonPrimitive?.intOrNull,
                    reportedSocPct = obj["soc"]?.jsonPrimitive?.doubleOrNull?.coerceIn(0.0, 100.0),
                    reportedSohPct = obj["soh"]?.jsonPrimitive?.doubleOrNull?.coerceIn(0.0, 100.0),
                    protocolKind = BatteryProtocolKind.OPEN_HW_JSON_CSV,
                    rawFrame = text,
                )
            }.getOrNull()
            if (parsed != null) return parsed
        }

        // Key=Value payload: "V=12.64,I=0.25,R=4.2,T=23.5,CCA=620,SOC=95,SOH=91"
        val kvMatches = Regex("([A-Za-z]+)\\s*[:=]\\s*(-?\\d+(?:\\.\\d+)?)").findAll(text).toList()
        if (kvMatches.isNotEmpty()) {
            val map = kvMatches.associate { it.groupValues[1].uppercase(Locale.US) to it.groupValues[2].toDoubleOrNull() }
            val v = map["V"] ?: map["VOLT"] ?: map["VOLTAGE"] ?: map["VBAT"]
            if (v != null && v in 3.0..36.0) {
                return LiveBatteryReading(
                    voltageV = v,
                    currentA = map["I"] ?: map["AMP"] ?: map["AMPS"] ?: map["CURRENT"] ?: map["A"],
                    temperatureC = map["T"] ?: map["TEMP"] ?: map["C"],
                    resistanceMohm = map["R"] ?: map["IR"] ?: map["RES"] ?: map["MOHM"],
                    reportedCca = (map["CCA"] ?: map["EN"])?.toInt()?.takeIf { it in 50..3000 },
                    reportedSocPct = map["SOC"]?.coerceIn(0.0, 100.0),
                    reportedSohPct = map["SOH"]?.coerceIn(0.0, 100.0),
                    protocolKind = protocolHint,
                    rawFrame = text,
                )
            }
        }

        // Plain numeric voltage string (e.g., "12.62V" or "12.62" from ATRV or simple serial meter)
        val vMatch = Regex("^(\\d{1,2}\\.\\d{1,3})\\s*[Vv]?$").find(text)
        if (vMatch != null) {
            val v = vMatch.groupValues[1].toDoubleOrNull()
            if (v != null && v in 3.0..36.0) {
                return LiveBatteryReading(
                    voltageV = v,
                    protocolKind = protocolHint,
                    rawFrame = text,
                )
            }
        }

        return null
    }

    private fun normalizeRawVoltage(rawUnsigned: Int): Double? {
        return when {
            rawUnsigned in 5000..18000 -> rawUnsigned / 1000.0 // mV (e.g., 12640 -> 12.64 V)
            rawUnsigned in 500..1800 -> rawUnsigned / 100.0    // 0.01 V (e.g., 1264 -> 12.64 V)
            else -> null
        }
    }
}
