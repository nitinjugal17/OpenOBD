package com.example.openobd.domain.tpms

import java.util.Locale

/**
 * Pure parsers for aftermarket BLE TPMS valve sensors (BR / 0x00AC / TPMS advertisement frames),
 * open-hardware ESP32-TPMS JSON/CSV/KV receivers, and OBD-II/UDS TPMS ECU probe responses.
 */
object TpmsProtocolParser {

    private val TPMS_NAME_HINTS = listOf(
        "TPMS", "TIRE", "TYRE", "BR", "FOBO", "SYST", "BLE_TP", "DONGLE", "JANSITE", "SCHRADER", "OPEN-TPMS",
    )

    fun isLikelyTpmsDevice(name: String, serviceUuids: List<String> = emptyList()): Boolean {
        val up = name.uppercase(Locale.US)
        if (TPMS_NAME_HINTS.any { up.contains(it) }) return true
        return serviceUuids.any { it.contains("fbb0", ignoreCase = true) || it.contains("ffe0", ignoreCase = true) }
    }

    /**
     * Parses common 16–18 byte BR/Jansite/generic BLE TPMS manufacturer advertisement payload.
     * Layout (company ID stripped or 0x00AC/0x0100 prefix):
     *   [0] sensorIndex (0x80..0x83 or 0x01..0x04)
     *   [1..3] sensorId
     *   [8..11] pressure in kPa * 1000 (little-endian uint32) OR pressure in kPa uint16 fallback
     *   [12..15] temp in °C * 100 (little-endian int32) OR single byte °C
     *   [16] battery % (0..100)
     *   [17] alarm/leak flag bitmask
     */
    fun parseManufacturerAdvertisement(
        bytes: ByteArray,
        deviceAddress: String,
    ): TpmsSensorReading? {
        if (bytes.size < 6) return null
        val hex = bytes.joinToString(" ") { "%02X".format(java.util.Locale.US, it) }

        // Standard 18-byte BR/SYST/Jansite format
        if (bytes.size >= 18) {
            val idxRaw = bytes[0].toInt() and 0xFF
            val pos = when (idxRaw) {
                0x80, 0x00, 0x01 -> TirePosition.FL
                0x81, 0x02 -> TirePosition.FR
                0x82, 0x03 -> TirePosition.RL
                0x83, 0x04 -> TirePosition.RR
                else -> posFromAddressHash(deviceAddress)
            }
            val sensorId = "%02X%02X%02X".format(java.util.Locale.US, bytes[1], bytes[2], bytes[3])
            val pLe = ((bytes[8].toInt() and 0xFF)) or
                ((bytes[9].toInt() and 0xFF) shl 8) or
                ((bytes[10].toInt() and 0xFF) shl 16) or
                ((bytes[11].toInt() and 0xFF) shl 24)
            val pressureKpa = if (pLe in 50_000..900_000) pLe / 1000.0 else ((bytes[4].toInt() and 0xFF) shl 8 or (bytes[5].toInt() and 0xFF)) / 10.0
            val pressurePsi = pressureKpa * 0.1450377
            if (pressurePsi !in 5.0..120.0) return null

            val tLe = ((bytes[12].toInt() and 0xFF)) or
                ((bytes[13].toInt() and 0xFF) shl 8) or
                ((bytes[14].toInt() and 0xFF) shl 16) or
                ((bytes[15].toInt() and 0xFF) shl 24)
            val tempC = if (tLe in -4000..15000) tLe / 100.0 else (bytes[6].toInt() and 0xFF) - 40.0
            val batt = (bytes[16].toInt() and 0xFF).takeIf { it in 0..100 }
            val flags = bytes[17].toInt() and 0xFF
            return TpmsSensorReading(
                position = pos,
                sensorId = sensorId,
                pressurePsi = pressurePsi,
                temperatureC = tempC.coerceIn(-40.0, 140.0),
                batteryPct = batt,
                isLeaking = (flags and 0x01) != 0,
                isFastLeak = (flags and 0x02) != 0,
                sourceLabel = "BLE-ADV",
                rawFrame = hex,
            )
        }

        // Compact 6-10 byte generic payload: [pos/id, pHi, pLo (kPa*10), temp+40, batt, flags]
        val pos = when (bytes[0].toInt() and 0x03) {
            0 -> TirePosition.FL
            1 -> TirePosition.FR
            2 -> TirePosition.RL
            else -> TirePosition.RR
        }
        val pKpa = (((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)) / 10.0
        val psi = pKpa * 0.1450377
        if (psi !in 5.0..120.0) return null
        val tempC = (bytes[3].toInt() and 0xFF) - 40.0
        val batt = bytes.getOrNull(4)?.let { (it.toInt() and 0xFF).takeIf { b -> b in 0..100 } }
        val flags = bytes.getOrNull(5)?.let { it.toInt() and 0xFF } ?: 0
        return TpmsSensorReading(
            position = pos,
            sensorId = deviceAddress.takeLast(5).replace(":", ""),
            pressurePsi = psi,
            temperatureC = tempC.coerceIn(-40.0, 140.0),
            batteryPct = batt,
            isLeaking = (flags and 0x01) != 0,
            isFastLeak = (flags and 0x02) != 0,
            sourceLabel = "BLE-ADV",
            rawFrame = hex,
        )
    }

    /**
     * Parses open-hardware UTF-8 JSON/KV/CSV frames, e.g.:
     *   {"pos":"FL","psi":33.4,"t":26.0,"bat":92,"id":"A1B2"}
     *   FL,33.4,26.0,92
     *   POS=FR;KPA=228;T=25;BAT=88
     */
    fun parseOpenHardwareLine(line: String): TpmsSensorReading? {
        val clean = line.trim()
        if (clean.isEmpty()) return null

        // JSON style
        if (clean.startsWith("{") && clean.endsWith("}")) {
            val posStr = extractJsonString(clean, "pos") ?: extractJsonString(clean, "wheel") ?: return null
            val pos = parsePosition(posStr) ?: return null
            val psi = extractJsonDouble(clean, "psi")
                ?: extractJsonDouble(clean, "kpa")?.let { it * 0.1450377 }
                ?: extractJsonDouble(clean, "bar")?.let { it * 14.5038 }
                ?: return null
            if (psi !in 5.0..120.0) return null
            val tempC = extractJsonDouble(clean, "t") ?: extractJsonDouble(clean, "temp") ?: 22.0
            val batt = extractJsonDouble(clean, "bat")?.toInt() ?: extractJsonDouble(clean, "batt")?.toInt()
            val id = extractJsonString(clean, "id") ?: "ESP-${pos.shortLabel}"
            val leak = clean.contains("\"leak\":true", ignoreCase = true)
            return TpmsSensorReading(
                position = pos,
                sensorId = id,
                pressurePsi = psi,
                temperatureC = tempC,
                batteryPct = batt?.coerceIn(0, 100),
                isLeaking = leak,
                sourceLabel = "OPEN-HW",
                rawFrame = clean,
            )
        }

        // KV style: POS=FL;PSI=33.1;T=27;BAT=90
        if (clean.contains("=")) {
            val map = clean.split(";", ",", " ").mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null else part.substring(0, idx).uppercase(Locale.US).trim() to part.substring(idx + 1).trim()
            }.toMap()
            val pos = map["POS"]?.let(::parsePosition) ?: map["WHEEL"]?.let(::parsePosition) ?: return null
            val psi = map["PSI"]?.toDoubleOrNull()
                ?: map["KPA"]?.toDoubleOrNull()?.let { it * 0.1450377 }
                ?: map["BAR"]?.toDoubleOrNull()?.let { it * 14.5038 }
                ?: return null
            if (psi !in 5.0..120.0) return null
            return TpmsSensorReading(
                position = pos,
                sensorId = map["ID"] ?: "HW-${pos.shortLabel}",
                pressurePsi = psi,
                temperatureC = map["T"]?.toDoubleOrNull() ?: map["TEMP"]?.toDoubleOrNull() ?: 22.0,
                batteryPct = map["BAT"]?.toIntOrNull()?.coerceIn(0, 100),
                isLeaking = map["LEAK"] == "1" || map["LEAK"].equals("true", ignoreCase = true),
                sourceLabel = "OPEN-HW",
                rawFrame = clean,
            )
        }

        // CSV style: FL,33.4,26.0,92
        val parts = clean.split(",").map { it.trim() }
        if (parts.size >= 3) {
            val pos = parsePosition(parts[0]) ?: return null
            val pVal = parts[1].toDoubleOrNull() ?: return null
            val psi = if (pVal > 110.0) pVal * 0.1450377 else pVal // auto kPa if > 110
            if (psi !in 5.0..120.0) return null
            val tempC = parts[2].toDoubleOrNull() ?: 22.0
            val batt = parts.getOrNull(3)?.toIntOrNull()?.coerceIn(0, 100)
            return TpmsSensorReading(
                position = pos,
                sensorId = "CSV-${pos.shortLabel}",
                pressurePsi = psi,
                temperatureC = tempC,
                batteryPct = batt,
                sourceLabel = "OPEN-HW",
                rawFrame = clean,
            )
        }
        return null
    }

    /**
     * Parses a UDS `62 xx xx` 4-wheel TPMS pressure response when bytes hold 4 kPa or 4 psi*10 values.
     */
    fun parseObdTpmsDidResponse(raw: String): Map<TirePosition, Double> {
        val up = raw.uppercase(Locale.US)
        if (up.contains("NO DATA") || up.contains("ERROR") || up.contains("7F 22") || up.contains("7F22")) {
            return emptyMap()
        }
        val tokens = up.replace("\r", " ").replace("\n", " ").replace(">", " ")
            .split(Regex("\\s+"))
            .filter { it.length == 2 && it.all { c -> c in '0'..'9' || c in 'A'..'F' } }
        val idx = tokens.indexOf("62")
        if (idx < 0 || tokens.size < idx + 7) return emptyMap()
        val data = tokens.drop(idx + 3).mapNotNull { it.toIntOrNull(16) }
        if (data.size < 4) return emptyMap()

        // Try 4-byte (each byte kPa * 1.379 or direct kPa) then 8-byte (kPa uint16 big-endian)
        val out = linkedMapOf<TirePosition, Double>()
        if (data.size >= 8) {
            val vals = (0 until 4).map { i -> ((data[i * 2] shl 8) or data[i * 2 + 1]) / 10.0 }
            if (vals.all { it in 100.0..600.0 }) {
                TirePosition.entries.forEachIndexed { i, pos -> out[pos] = vals[i] * 0.1450377 }
                return out
            }
        }
        // Fallback: 1 byte per wheel in kPa (scaled x2.5 or direct psi*4)
        val singlePsi = data.take(4).map { it / 4.0 }
        if (singlePsi.all { it in 15.0..90.0 }) {
            TirePosition.entries.forEachIndexed { i, pos -> out[pos] = singlePsi[i] }
        }
        return out
    }

    private fun parsePosition(raw: String): TirePosition? = when (raw.uppercase(Locale.US).trim()) {
        "FL", "LF", "0", "1", "FRONT_LEFT" -> TirePosition.FL
        "FR", "RF", "2", "FRONT_RIGHT" -> TirePosition.FR
        "RL", "LR", "3", "REAR_LEFT" -> TirePosition.RL
        "RR", "4", "REAR_RIGHT" -> TirePosition.RR
        else -> null
    }

    private fun posFromAddressHash(addr: String): TirePosition {
        val h = kotlin.math.abs(addr.hashCode()) % 4
        return TirePosition.entries[h]
    }

    private fun extractJsonString(json: String, key: String): String? {
        val m = Regex(""""$key"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE).find(json)
        return m?.groupValues?.get(1)
    }

    private fun extractJsonDouble(json: String, key: String): Double? {
        val m = Regex(""""$key"\s*:\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(json)
        return m?.groupValues?.get(1)?.toDoubleOrNull()
    }
}
