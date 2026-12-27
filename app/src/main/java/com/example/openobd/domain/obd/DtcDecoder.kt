package com.example.openobd.domain.obd

import kotlinx.serialization.Serializable

@Serializable
enum class DtcMode(val command: String, val responsePrefix: String, val displayLabel: String) {
    STORED_03("03", "43", "Stored (03)"),
    PENDING_07("07", "47", "Pending (07)"),
    PERMANENT_0A("0A", "4A", "Permanent (0A)"),
}

@Serializable
data class DtcRecord(
    val code: String,
    val mode: DtcMode,
    val description: String,
    val system: String,
)

/**
 * Decodes ISO 15765-4 / SAE J1979 DTC responses for Modes 03, 07, and 0A.
 */
object DtcDecoder {

    private val dtcDictionary: Map<String, Pair<String, String>> = mapOf(
        "P0100" to ("Air/Fuel Metering" to "Mass or Volume Air Flow (MAF) Circuit Malfunction"),
        "P0101" to ("Air/Fuel Metering" to "MAF Sensor Range/Performance Problem"),
        "P0102" to ("Air/Fuel Metering" to "MAF Sensor Circuit Low Input"),
        "P0103" to ("Air/Fuel Metering" to "MAF Sensor Circuit High Input"),
        "P0106" to ("Air/Fuel Metering" to "MAP Sensor Range/Performance Problem"),
        "P0113" to ("Air/Fuel Metering" to "Intake Air Temp (IAT) Sensor High Input"),
        "P0118" to ("Cooling System" to "Engine Coolant Temp (ECT) Sensor High Input"),
        "P0128" to ("Cooling System" to "Coolant Thermostat Below Regulating Temperature"),
        "P0130" to ("O2 Sensor" to "O2 Sensor Circuit Malfunction (Bank 1 Sensor 1)"),
        "P0133" to ("O2 Sensor" to "O2 Sensor Slow Response (Bank 1 Sensor 1)"),
        "P0171" to ("Fuel Trim" to "System Too Lean (Bank 1) — Vacuum leak, weak pump, or dirty MAF"),
        "P0172" to ("Fuel Trim" to "System Too Rich (Bank 1) — Leaking injector, stuck purge, or skewed MAF"),
        "P0174" to ("Fuel Trim" to "System Too Lean (Bank 2)"),
        "P0175" to ("Fuel Trim" to "System Too Rich (Bank 2)"),
        "P0217" to ("Cooling System" to "Engine Overtemperature Condition"),
        "P0300" to ("Ignition / Misfire" to "Random / Multiple Cylinder Misfire Detected"),
        "P0301" to ("Ignition / Misfire" to "Cylinder 1 Misfire Detected"),
        "P0302" to ("Ignition / Misfire" to "Cylinder 2 Misfire Detected"),
        "P0303" to ("Ignition / Misfire" to "Cylinder 3 Misfire Detected"),
        "P0304" to ("Ignition / Misfire" to "Cylinder 4 Misfire Detected"),
        "P0305" to ("Ignition / Misfire" to "Cylinder 5 Misfire Detected"),
        "P0306" to ("Ignition / Misfire" to "Cylinder 6 Misfire Detected"),
        "P0335" to ("Ignition / Timing" to "Crankshaft Position Sensor 'A' Circuit Malfunction"),
        "P0340" to ("Ignition / Timing" to "Camshaft Position Sensor 'A' Circuit Malfunction"),
        "P0401" to ("Emissions / EGR" to "Exhaust Gas Recirculation Flow Insufficient"),
        "P0420" to ("Emissions / Catalyst" to "Catalyst System Efficiency Below Threshold (Bank 1)"),
        "P0430" to ("Emissions / Catalyst" to "Catalyst System Efficiency Below Threshold (Bank 2)"),
        "P0442" to ("EVAP System" to "EVAP Emission Control System Small Leak"),
        "P0455" to ("EVAP System" to "EVAP Emission Control System Large Leak"),
        "P0456" to ("EVAP System" to "EVAP System Very Small Leak Detected"),
        "P0507" to ("Idle Control" to "Idle Air Control System RPM Higher Than Expected"),
        "P0562" to ("Charging System" to "System Voltage Low — Weak battery or failing alternator"),
        "P0563" to ("Charging System" to "System Voltage High — Overcharging regulator"),
        "P0700" to ("Transmission" to "Transmission Control System Malfunction (MIL Request)"),
        "C0035" to ("Chassis / ABS" to "Left Front Wheel Speed Sensor Circuit"),
        "B0001" to ("Body / Airbag" to "Driver Frontal Stage 1 Deployment Control"),
        "U0100" to ("Network / CAN" to "Lost Communication with ECM/PCM 'A'"),
        "U0101" to ("Network / CAN" to "Lost Communication with TCM"),
        "P2002" to ("DPF / Exhaust" to "Diesel Particulate Filter Efficiency Below Threshold (Bank 1)"),
        "P242F" to ("DPF / Exhaust" to "Diesel Particulate Filter Restriction — Ash Accumulation"),
        "P2452" to ("DPF / Exhaust" to "DPF Differential Pressure Sensor 'A' Circuit"),
        "P2453" to ("DPF / Exhaust" to "DPF Differential Pressure Sensor 'A' Range/Performance"),
        "P2463" to ("DPF / Exhaust" to "Diesel Particulate Filter Restriction — Soot Accumulation"),
    )

    fun decodeResponse(mode: DtcMode, rawResponse: String): List<DtcRecord> {
        if (rawResponse.isBlank()) return emptyList()
        val upper = rawResponse.uppercase(java.util.Locale.US)
        if (upper.contains("DISCONNECTED") || upper.contains("TIMEOUT")) return emptyList()

        // Preserve line boundaries while stripping ISO-TP multi-frame prefixes (`0:`, `1:`, `2:`)
        // and standalone length headers (`00E`), plus ELM327 status strings.
        val cleanedLines = ObdPidRegistry.sanitizeResponse(
            upper
                .replace(Regex("(?m)^\\s*[0-9A-F]{1,2}:\\s*"), "")
                .replace(Regex("\\b[0-9A-F]:"), " ")
                .replace(Regex("(?m)^\\s*0[0-9A-F]{2}\\s*$"), "")
        )
            .split(Regex("[\r\n]+"))
            .map { it.replace(Regex("[^0-9A-F]"), "") }
            .filter { it.isNotEmpty() }

        if (cleanedLines.isEmpty()) return emptyList()

        // Stitch continuation lines for single-ECU ISO-TP multi-frame responses (same ECU header or headerless).
        // Group by distinct ECU header ID so a single ECU returning multiple ATH1 lines still stitches cleanly!
        val headerRegex = Regex("^(7E[8-F]|18DAF1[0-9A-F]{2})")
        val distinctEcuHeaders = cleanedLines.mapNotNull { headerRegex.find(it)?.groupValues?.getOrNull(1) }.toSet()
        var isIsoTpMultiFrame = false
        val candidateLines = when {
            cleanedLines.size <= 1 -> cleanedLines
            distinctEcuHeaders.size <= 1 -> {
                val firstNoHdr = headerRegex.find(cleanedLines.first())?.groupValues?.getOrNull(1)
                    ?.let { cleanedLines.first().removePrefix(it) } ?: cleanedLines.first()
                isIsoTpMultiFrame = Regex("^1[0-9A-F]{3}").containsMatchIn(firstNoHdr)
                listOf(
                    cleanedLines.mapIndexed { idx, line ->
                        val hdr = headerRegex.find(line)?.groupValues?.getOrNull(1)
                        val body = if (hdr != null && distinctEcuHeaders.size == 1) line.removePrefix(hdr) else line
                        when {
                            idx == 0 && isIsoTpMultiFrame && body.length > 4 -> body.substring(4)
                            idx > 0 && isIsoTpMultiFrame && body.length > 2 && body[0] == '2' -> body.substring(2)
                            else -> body
                        }
                    }.joinToString(""),
                )
            }
            else -> cleanedLines
        }

        val negRegex = Regex("7F${mode.command}[0-9A-F]{2}")
        val results = mutableListOf<DtcRecord>()

        for (line in candidateLines) {
            if (line.startsWith("7F") || (negRegex.containsMatchIn(line) && !line.contains(mode.responsePrefix))) {
                continue
            }
            val idx = findDtcHeaderIndex(line, mode.responsePrefix)
            if (idx < 0) continue

            val payload = line.substring(idx + 2)
            if (payload.length < 2) continue

            // Handle ISO 15765-4 CAN frames with 1-byte DTC count after 43/47/4A,
            // including padded 7-byte CAN frames (e.g., 43 02 01 71 03 00 00 -> payload length 12).
            val bytesHex = extractDtcBytesAfterHeader(payload, isIsoTpMultiFrame)
            if (bytesHex.isEmpty()) continue

            var i = 0
            while (i + 3 < bytesHex.length) {
                val chunk = bytesHex.substring(i, i + 4)
                i += 4
                if (chunk == "0000") continue
                val code = decodePairToCode(chunk) ?: continue
                val (system, description) = lookup(code)
                if (results.none { it.code == code }) {
                    results.add(
                        DtcRecord(
                            code = code,
                            mode = mode,
                            description = description,
                            system = system,
                        )
                    )
                }
            }
        }
        return results
    }

    private fun findDtcHeaderIndex(hexOnly: String, responsePrefix: String): Int {
        var searchFrom = 0
        while (searchFrom <= hexOnly.length - responsePrefix.length) {
            val idx = hexOnly.indexOf(responsePrefix, searchFrom)
            if (idx < 0) return -1
            if (ObdPidRegistry.isValidFrameHeaderPosition(hexOnly, idx)) return idx
            searchFrom = idx + 1
        }
        return -1
    }

    private fun extractDtcBytesAfterHeader(payload: String, isCanIsoTp: Boolean = false): String {
        val count = payload.substring(0, 2).toIntOrNull(16)
        if (payload.length % 4 == 2) {
            if (count == null || count == 0) return ""
            return payload.substring(2)
        }
        // Only treat the first byte as a CAN DTC count when:
        // - It came from an explicit ISO-TP multi-frame (10xx / 21..) AND trailing bytes are all 00 pad, OR
        // - Single-frame 7-byte CAN has EXACTLY 1 trailing "00" pad byte (never misread ISO 9141-2 6-byte padded frames
        //   like 43 01 71 00 00 00 00 -> P0171 or 43 02 01 00 00 00 00 -> P0201!).
        if (count != null && count in 1..0x3F && payload.length >= 2 + count * 4) {
            val expectedEnd = 2 + count * 4
            val trailing = payload.substring(expectedEnd)
            val lastSlot = payload.substring(expectedEnd - 4, expectedEnd)
            val validPad = if (isCanIsoTp) {
                trailing.all { it == '0' } && lastSlot != "0000"
            } else {
                trailing == "00" && lastSlot != "0000"
            }
            if (validPad) {
                return payload.substring(2, expectedEnd)
            }
        }
        return payload
    }

    fun lookup(code: String, makeHint: String? = null): Pair<String, String> {
        val normalized = code.uppercase(java.util.Locale.US)
        val mfr = DtcManufacturer.fromMakeHint(makeHint)
        DtcDatabase.lookupBest(normalized, mfr)?.let { entry ->
            val tag = if (entry.scope == DtcScope.MANUFACTURER) " [${entry.manufacturer.shortLabel}]" else ""
            return entry.system to "${entry.title}$tag — ${entry.description}"
        }
        dtcDictionary[normalized]?.let { return it }
        DtcDatabase.decodeStructure(normalized)?.let { structure ->
            val scopeNote = if (structure.scope == DtcScope.MANUFACTURER) "OEM-specific" else "SAE generic"
            return structure.subsystemLabel to "$scopeNote ${structure.categoryLabel.substringBefore(" ")} code $normalized — verify exact OEM definition in manual"
        }
        val system = when {
            normalized.startsWith("P01") || normalized.startsWith("P02") -> "Fuel & Air Metering"
            normalized.startsWith("P03") -> "Ignition / Misfire"
            normalized.startsWith("P04") -> "Auxiliary Emissions"
            normalized.startsWith("P05") -> "Vehicle Speed & Idle / Electrical"
            normalized.startsWith("P06") -> "Computer & Output Circuits"
            normalized.startsWith("P07") || normalized.startsWith("P08") -> "Transmission"
            normalized.startsWith("C") -> "Chassis / ABS"
            normalized.startsWith("B") -> "Body / Restraints"
            normalized.startsWith("U") -> "CAN / Network Bus"
            else -> "Powertrain"
        }
        return system to "Diagnostic trouble code $normalized (verify exact OEM definition in manual or official source)"
    }

    private fun decodePairToCode(fourHex: String): String? {
        val a = fourHex.substring(0, 2).toIntOrNull(16) ?: return null
        val b = fourHex.substring(2, 4).toIntOrNull(16) ?: return null
        val typeChar = when ((a ushr 6) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val secondDigit = (a ushr 4) and 0x03
        val thirdChar = "%X".format(java.util.Locale.US, a and 0x0F)
        val rest = "%02X".format(java.util.Locale.US, b)
        return "$typeChar$secondDigit$thirdChar$rest"
    }
}
