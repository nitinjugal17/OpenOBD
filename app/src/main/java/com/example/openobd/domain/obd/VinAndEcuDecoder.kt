package com.example.openobd.domain.obd

/**
 * Pure-Kotlin universal decoder for:
 * - Mode 09 PID 02 (17-character ISO 3779 VIN across CAN multi-frame, KWP, and ISO 9141-2)
 * - Mode 09 PID 04 (Calibration ID), PID 06 (CVN), PID 0A (ECU Name)
 * - Mode 01 PID 01 (MIL status, DTC count, spark/compression readiness monitors)
 * - Mode 01 PID 1C (OBD Standard), PID 51 (Fuel Type), PID 1F/21/30/31/4E (counters/distances)
 * - Mode 02 PID 02 (Freeze Frame DTC)
 * - WMI manufacturer & ISO 3779 model year / check-digit validation
 */
object VinAndEcuDecoder {

    private val validVinChars = setOf(
        '0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
        'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'J', 'K', 'L', 'M', 'N',
        'P', 'R', 'S', 'T', 'U', 'V', 'W', 'X', 'Y', 'Z',
    )

    private val vinTransliteration = mapOf(
        'A' to 1, 'B' to 2, 'C' to 3, 'D' to 4, 'E' to 5, 'F' to 6, 'G' to 7, 'H' to 8,
        'J' to 1, 'K' to 2, 'L' to 3, 'M' to 4, 'N' to 5, 'P' to 7, 'R' to 9,
        'S' to 2, 'T' to 3, 'U' to 4, 'V' to 5, 'W' to 6, 'X' to 7, 'Y' to 8, 'Z' to 9,
    )

    private val vinWeights = intArrayOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)

    private val wmiManufacturers: Map<String, String> = mapOf(
        // North America
        "1FA" to "Ford", "1FB" to "Ford", "1FC" to "Ford", "1FD" to "Ford", "1FM" to "Ford", "1FT" to "Ford",
        "1F1" to "Ford", "1ZV" to "Ford", "2FA" to "Ford", "2FM" to "Ford", "3FA" to "Ford",
        "1LN" to "Lincoln", "5LM" to "Lincoln", "1G1" to "Chevrolet", "1GC" to "Chevrolet", "1GN" to "Chevrolet",
        "2G1" to "Chevrolet", "3G1" to "Chevrolet", "3GC" to "Chevrolet", "1GT" to "GMC", "2GT" to "GMC", "3GT" to "GMC",
        "1G6" to "Cadillac", "1GY" to "Cadillac", "1G4" to "Buick", "2G4" to "Buick",
        "1G0" to "Opel", "1C3" to "Chrysler", "2C3" to "Chrysler", "1C4" to "Jeep", "1J4" to "Jeep", "1J8" to "Jeep",
        "1C6" to "Ram", "3C6" to "Ram", "1B3" to "Dodge", "2B3" to "Dodge", "2C4" to "Dodge", "3D7" to "Ram",
        "1HG" to "Honda", "19X" to "Honda", "2HG" to "Honda", "5FN" to "Honda", "5J6" to "Honda",
        "19U" to "Acura", "2HN" to "Acura", "5FR" to "Acura",
        "1N4" to "Nissan", "1N6" to "Nissan", "3N1" to "Nissan", "5N1" to "Nissan",
        "1NX" to "Toyota", "2T1" to "Toyota", "2T2" to "Lexus", "4T1" to "Toyota", "4T3" to "Toyota",
        "5TB" to "Toyota", "5TD" to "Toyota", "5TF" to "Toyota", "5YF" to "Toyota",
        "4S3" to "Subaru", "4S4" to "Subaru", "4US" to "BMW", "5UX" to "BMW", "5YM" to "BMW",
        "4JG" to "Mercedes-Benz", "55S" to "Mercedes-Benz", "1VW" to "Volkswagen", "3VW" to "Volkswagen",
        "5YJ" to "Tesla", "7SA" to "Tesla", "XP7" to "Tesla", "LRW" to "Tesla", "7PD" to "Rivian",
        "5NP" to "Hyundai", "5NM" to "Hyundai", "5XX" to "Kia", "5XY" to "Kia", "7JR" to "Volvo",
        "1YV" to "Mazda", "3MZ" to "Mazda", "4T4" to "Toyota",
        // Japan
        "JHM" to "Honda", "JHL" to "Honda", "JH4" to "Acura",
        "JT2" to "Toyota", "JT3" to "Toyota", "JTD" to "Toyota", "JTE" to "Toyota", "JTM" to "Toyota", "JTN" to "Toyota",
        "JTH" to "Lexus", "JTJ" to "Lexus", "JT8" to "Lexus",
        "JN1" to "Nissan", "JN8" to "Nissan", "JNK" to "Infiniti",
        "JM1" to "Mazda", "JM3" to "Mazda", "JF1" to "Subaru", "JF2" to "Subaru",
        "JA3" to "Mitsubishi", "JA4" to "Mitsubishi", "JMB" to "Mitsubishi",
        "JS1" to "Suzuki", "JS2" to "Suzuki", "JS3" to "Suzuki",
        // Korea
        "KMH" to "Hyundai", "KM8" to "Hyundai", "KMT" to "Genesis", "KMU" to "Genesis",
        "KNA" to "Kia", "KND" to "Kia", "KNE" to "Kia", "KNM" to "Renault Korea", "KL1" to "Chevrolet Korea",
        // Europe
        "WBA" to "BMW", "WBS" to "BMW M", "WBX" to "BMW", "WBY" to "BMW i", "WMW" to "MINI",
        "WDB" to "Mercedes-Benz", "WDC" to "Mercedes-Benz", "WDD" to "Mercedes-Benz", "W1K" to "Mercedes-Benz", "W1N" to "Mercedes-Benz",
        "WVW" to "Volkswagen", "WV1" to "Volkswagen", "WV2" to "Volkswagen", "WAU" to "Audi", "WU1" to "Audi Sport", "TRU" to "Audi",
        "WP0" to "Porsche", "WP1" to "Porsche", "W0L" to "Opel", "W0V" to "Opel",
        "YV1" to "Volvo", "YV4" to "Volvo", "YS3" to "Saab",
        "SAJ" to "Jaguar", "SAL" to "Land Rover", "SAR" to "MG Rover", "SCC" to "Lotus", "SCB" to "Bentley", "SCF" to "Aston Martin",
        "ZFA" to "Fiat", "ZAR" to "Alfa Romeo", "ZFF" to "Ferrari", "ZLA" to "Lancia", "ZHW" to "Lamborghini", "ZAM" to "Maserati",
        "VF1" to "Renault", "VF3" to "Peugeot", "VF7" to "Citroën", "VR1" to "DS Automobiles",
        "VSS" to "SEAT", "TMB" to "Škoda", "NMT" to "Toyota Turkey", "NM0" to "Ford Turkey",
        // India / China / Australia / South America
        "MAT" to "Tata Motors", "MA1" to "Mahindra", "MA3" to "Maruti Suzuki", "MBH" to "Maruti Suzuki",
        "MAK" to "Honda India", "MAL" to "Hyundai India", "MEE" to "Renault India", "MZB" to "Kia India",
        "LGX" to "BYD", "LSJ" to "MG Motor", "LSV" to "SAIC-VW", "LVG" to "Toyota China", "LVS" to "Ford China",
        "6G1" to "Holden", "6FP" to "Ford Australia", "6T1" to "Toyota Australia",
        "9BW" to "Volkswagen Brazil", "9BG" to "Chevrolet Brazil", "9BF" to "Ford Brazil", "9BD" to "Fiat Brazil",
    )

    private val wmiPrefixFallback: Map<String, String> = mapOf(
        "1F" to "Ford", "1G" to "General Motors", "1H" to "Honda", "1J" to "Jeep", "1N" to "Nissan",
        "2T" to "Toyota", "3V" to "Volkswagen", "4T" to "Toyota", "5Y" to "Tesla / Toyota",
        "JH" to "Honda", "JT" to "Toyota", "JN" to "Nissan", "JM" to "Mazda", "JF" to "Subaru",
        "KM" to "Hyundai", "KN" to "Kia", "MA" to "Indian Manufacturer",
        "WB" to "BMW", "WD" to "Mercedes-Benz", "W1" to "Mercedes-Benz", "WV" to "Volkswagen",
        "WA" to "Audi", "WP" to "Porsche", "YV" to "Volvo", "VF" to "French OEM (Renault/PSA)",
        "SA" to "British OEM (JLR)", "ZF" to "Fiat / Ferrari", "TM" to "Škoda", "VS" to "SEAT",
    )

    private fun resolveIsoModelYear(yearChar: Char, seventhChar: Char?): Int? =
        com.example.openobd.domain.caruspex.CaruspexVinDecoder.decodeModelYear(yearChar, seventhChar)

    private val modelYearMap: Map<Char, Int> = mapOf(
        'A' to 2010, 'B' to 2011, 'C' to 2012, 'D' to 2013, 'E' to 2014,
        'F' to 2015, 'G' to 2016, 'H' to 2017, 'J' to 2018, 'K' to 2019,
        'L' to 2020, 'M' to 2021, 'N' to 2022, 'P' to 2023, 'R' to 2024,
        'S' to 2025, 'T' to 2026, 'V' to 2027, 'W' to 2028, 'X' to 2029,
        'Y' to 2030, '1' to 2001, '2' to 2002, '3' to 2003, '4' to 2004,
        '5' to 2005, '6' to 2006, '7' to 2007, '8' to 2008, '9' to 2009,
    )

    fun parseSupportedMode09Pids(rawResponse: String): Set<Int> {
        val cleaned = rawResponse.uppercase(java.util.Locale.US).replace("SEARCHING...", "").replace(Regex("[^0-9A-F]"), "")
        val idx = cleaned.indexOf("4900")
        if (idx < 0 || cleaned.length < idx + 12) return emptySet()
        // Handle optional frame count byte ("490001XXXXXXXX") or direct ("4900XXXXXXXX")
        val after = cleaned.substring(idx + 4)
        val maskHex = if (after.length >= 10 && after.startsWith("01")) after.substring(2, 10) else after.take(8)
        if (maskHex.length < 8) return emptySet()
        val mask = maskHex.toLongOrNull(16) ?: return emptySet()
        val out = mutableSetOf<Int>()
        for (bit in 0 until 32) {
            if (((mask ushr (31 - bit)) and 1L) == 1L) out.add(bit + 1)
        }
        return out
    }

    /**
     * Parses a 17-character VIN from Mode 09 PID 02 across:
     * - ISO 15765-4 CAN multi-frame (`014 0: 49 02 01 ... 1: ... 2: ...`)
     * - Stripped hex stream (`490201...`)
     * - ISO 9141-2 / KWP2000 multi-line (`49 02 01 00 00 00 31 ... 49 02 02 ...`)
     */
    fun decodeVinResponse(rawResponse: String): DecodedVinInfo? {
        if (rawResponse.isBlank()) return null
        val upper = rawResponse.uppercase(java.util.Locale.US)
        if (upper.contains("NO DATA") || upper.contains("UNABLE TO CONNECT") || upper.contains("ERROR") ||
            upper.contains("DISCONNECTED") || upper.contains("TIMEOUT") || upper.contains("STOPPED")
        ) {
            return null
        }

        val payloadBytes = extractMode09AsciiBytes(upper, pidHex = "02")
        val ascii = payloadBytes
            .filter { it in 0x20..0x7E }
            .map { it.toChar() }
            .joinToString("")
            .uppercase(java.util.Locale.US)

        val vinMatch = Regex("[A-HJ-NPR-Z0-9]{17}").find(ascii) ?: return null
        return decodeVinString(vinMatch.value, sourceCommand = "0902")
    }

    fun decodeVinString(rawVin: String, sourceCommand: String = "0902"): DecodedVinInfo? {
        val vin = rawVin.trim().uppercase(java.util.Locale.US).filter { it in validVinChars }
        if (vin.length != 17) return null

        val wmi = vin.substring(0, 3)
        val manufacturer = IndianAndGlobalVehicleDatabase.indianAndExtraWmis[wmi]
            ?: wmiManufacturers[wmi]
            ?: IndianAndGlobalVehicleDatabase.indianPrefixFallback[vin.substring(0, 2)]
            ?: wmiPrefixFallback[vin.substring(0, 2)]
            ?: "Unknown Manufacturer ($wmi)"
        val region = decodeRegion(vin[0])
        val modelYear = decodeModelYear(vin[9])
        val plantCode = vin[10].toString()
        val serial = vin.substring(11, 17)
        val checkValid = validateCheckDigit(vin)

        return DecodedVinInfo(
            vin = vin,
            wmi = wmi,
            manufacturer = manufacturer,
            region = region,
            modelYear = modelYear,
            plantCode = plantCode,
            serialNumber = serial,
            checkDigitValid = checkValid,
            sourceCommand = sourceCommand,
        )
    }

    fun decodeRegion(firstChar: Char): String = when (firstChar) {
        in '1'..'5' -> "North America"
        '6', '7' -> "Oceania"
        '8', '9' -> "South America"
        'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H' -> "Africa"
        'J', 'K', 'L', 'M', 'N', 'P', 'R' -> "Asia"
        'S', 'T', 'U', 'V', 'W', 'X', 'Y', 'Z' -> "Europe"
        else -> "Global"
    }

    fun decodeModelYear(yearChar: Char, seventhChar: Char? = null): String? {
        val yr = resolveIsoModelYear(yearChar, seventhChar) ?: modelYearMap[yearChar] ?: return null
        return yr.toString()
    }

    fun validateCheckDigit(vin: String): Boolean? {
        if (vin.length != 17) return null
        var sum = 0
        for (i in 0 until 17) {
            val ch = vin[i]
            val value = if (ch.isDigit()) ch.digitToInt() else vinTransliteration[ch] ?: return null
            sum += value * vinWeights[i]
        }
        val remainder = sum % 11
        val expected = if (remainder == 10) 'X' else ('0' + remainder)
        return vin[8] == expected
    }

    fun decodeMode09Ascii(rawResponse: String, pidHex: String): String? {
        if (rawResponse.isBlank()) return null
        val upper = rawResponse.uppercase(java.util.Locale.US)
        if (upper.contains("NO DATA") || upper.contains("ERROR") || upper.contains("DISCONNECTED") ||
            upper.contains("TIMEOUT") || upper.contains("STOPPED")
        ) return null
        val bytes = extractMode09AsciiBytes(upper, pidHex)
        val text = bytes
            .filter { it in 0x20..0x7E }
            .map { it.toChar() }
            .joinToString("")
            .trim()
            .replace(Regex("\\s{2,}"), " ")
        return text.takeIf { it.length >= 2 }
    }

    fun decodeMode09Cvn(rawResponse: String): String? {
        val upper = rawResponse.uppercase(java.util.Locale.US)
        if (upper.contains("NO DATA") || upper.contains("ERROR") || upper.contains("DISCONNECTED") ||
            upper.contains("TIMEOUT") || upper.contains("STOPPED") || upper.trim().startsWith("7F")
        ) {
            return null
        }
        val cleaned = upper
            .replace("SEARCHING...", " ")
            // Strip ISO-TP multi-frame indices both with and without spaces (ATS0 vs ATS1).
            .replace(Regex("\\b[0-9A-F]{1,2}:\\s*"), " ")
            .replace(Regex("\\b0[0-9A-F]{2}\\b"), " ")
            .replace(Regex("[^0-9A-F]"), "")
        if (cleaned.startsWith("7F")) return null
        val idx = cleaned.indexOf("4906")
        if (idx < 0) return null
        val after = cleaned.substring(idx + 4)
        // Skip optional 1-byte item count (01)
        val payload = if (after.length >= 10 && after.startsWith("01")) after.substring(2) else after
        return payload.take(8).takeIf { it.length == 8 && it != "00000000" }
    }

    private fun extractMode09AsciiBytes(upperRaw: String, pidHex: String): List<Int> {
        // Strip ISO-TP frame headers like `014 `, `0:`, `1:`, `2:` and spaces/newlines
        val sanitized = upperRaw
            .replace("SEARCHING...", " ")
            .replace(Regex("\\b0[0-9A-F]{2}\\b"), " ")
            .replace(Regex("\\b[0-9A-F]:"), " ")
            .replace(Regex("[^0-9A-F]"), "")

        val marker = "49$pidHex"
        val idx = sanitized.indexOf(marker)
        if (idx < 0) return emptyList()

        // Drop "49XX" and the 1-byte message count (e.g. "01")
        val afterMarker = sanitized.substring(idx + 4)
        val hexPayload = if (afterMarker.length >= 4 && afterMarker.startsWith("01")) {
            afterMarker.substring(2)
        } else if (afterMarker.length >= 2) {
            afterMarker.substring(2)
        } else {
            return emptyList()
        }

        // Parse pairs of hex digits, skipping repeated "49XX02", "49XX03" headers if ISO 9141/KWP multi-line
        val cleanedPayload = hexPayload.replace(Regex("49$pidHex[0-9A-F]{2}"), "")
        val bytes = mutableListOf<Int>()
        var i = 0
        while (i + 1 < cleanedPayload.length) {
            val b = cleanedPayload.substring(i, i + 2).toIntOrNull(16)
            if (b != null && b != 0x00) bytes.add(b)
            i += 2
        }
        return bytes
    }

    /**
     * Decodes SAE J1979 Mode 01 PID 01 (Monitor Status Since DTCs Cleared).
     */
    fun decodeMilAndReadiness(rawResponse: String): MilAndReadinessSnapshot? {
        val hex = stripHeader(rawResponse, "4101") ?: return null
        if (hex.length < 8) return null
        val a = hex.substring(0, 2).toIntOrNull(16) ?: return null
        val b = hex.substring(2, 4).toIntOrNull(16) ?: return null
        val c = hex.substring(4, 6).toIntOrNull(16) ?: return null
        val d = hex.substring(6, 8).toIntOrNull(16) ?: return null

        val milOn = (a and 0x80) != 0
        val dtcCount = a and 0x7F
        val compressionIgnition = (b and 0x08) != 0

        val monitors = mutableListOf<ReadinessMonitorStatus>()
        fun addContinuous(name: String, supportedBit: Int, incompleteBit: Int) {
            monitors.add(
                ReadinessMonitorStatus(
                    name = name,
                    supported = (b and supportedBit) != 0,
                    complete = (b and incompleteBit) == 0,
                    isContinuous = true,
                )
            )
        }
        addContinuous("Misfire", 0x01, 0x10)
        addContinuous("Fuel System", 0x02, 0x20)
        addContinuous("Components", 0x04, 0x40)

        fun addNonContinuous(name: String, bitMask: Int) {
            monitors.add(
                ReadinessMonitorStatus(
                    name = name,
                    supported = (c and bitMask) != 0,
                    complete = (d and bitMask) == 0,
                    isContinuous = false,
                )
            )
        }
        if (!compressionIgnition) {
            addNonContinuous("Catalyst", 0x01)
            addNonContinuous("Heated Catalyst", 0x02)
            addNonContinuous("EVAP System", 0x04)
            addNonContinuous("Secondary Air", 0x08)
            addNonContinuous("O2 Sensor", 0x20)
            addNonContinuous("O2 Heater", 0x40)
            addNonContinuous("EGR / VVT", 0x80)
        } else {
            addNonContinuous("NMHC Catalyst", 0x01)
            addNonContinuous("NOx / SCR", 0x02)
            addNonContinuous("Boost Pressure", 0x08)
            addNonContinuous("Exhaust Gas Sensor", 0x20)
            addNonContinuous("PM Filter", 0x40)
            addNonContinuous("EGR / VVT", 0x80)
        }

        return MilAndReadinessSnapshot(
            milOn = milOn,
            storedDtcCount = dtcCount,
            compressionIgnition = compressionIgnition,
            monitors = monitors,
            rawHex = hex.take(8),
        )
    }

    fun decodeObdStandard(rawResponse: String): String? {
        val hex = stripHeader(rawResponse, "411C") ?: return null
        val code = hex.take(2).toIntOrNull(16) ?: return null
        return when (code) {
            1 -> "OBD-II (CARB)"
            2 -> "OBD (EPA Federal)"
            3 -> "OBD & OBD-II"
            4 -> "OBD-I"
            5 -> "Not OBD Compliant"
            6 -> "EOBD (Europe)"
            7 -> "EOBD & OBD-II"
            8 -> "EOBD & OBD"
            9 -> "EOBD, OBD & OBD-II"
            10 -> "JOBD (Japan)"
            11 -> "JOBD & OBD-II"
            12 -> "JOBD & EOBD"
            13 -> "JOBD, EOBD & OBD-II"
            17 -> "EMD (Heavy Duty)"
            20 -> "OBD-II (Heavy Duty)"
            28 -> "OBDBr-1 (Brazil)"
            29 -> "OBDBr-2 (Brazil)"
            30 -> "KOBD (Korea)"
            31 -> "IOBD-I (India)"
            32 -> "IOBD-II (India)"
            33 -> "HD EOBD-VI"
            else -> "OBD Std (Code $code)"
        }
    }

    fun decodeFuelType(rawResponse: String): String? {
        val hex = stripHeader(rawResponse, "4151") ?: return null
        val code = hex.take(2).toIntOrNull(16) ?: return null
        return when (code) {
            1 -> "Gasoline"
            2 -> "Methanol"
            3 -> "Ethanol (E85)"
            4 -> "Diesel"
            5 -> "LPG"
            6 -> "CNG"
            7 -> "Propane"
            8 -> "Electric (EV)"
            9 -> "Bifuel (Gasoline)"
            10 -> "Bifuel (Methanol)"
            11 -> "Bifuel (Ethanol)"
            12 -> "Bifuel (LPG)"
            13 -> "Bifuel (CNG)"
            14 -> "Bifuel (Propane)"
            15 -> "Bifuel (Electric)"
            17 -> "Hybrid (Gasoline)"
            18 -> "Hybrid (Ethanol)"
            19 -> "Hybrid (Diesel)"
            20 -> "Hybrid (Electric)"
            23 -> "Hybrid (Regenerative)"
            else -> "Fuel Code $code"
        }
    }

    fun decodeTwoByteUInt(expectedHeader: String, rawResponse: String): Int? {
        val hex = stripHeader(rawResponse, expectedHeader) ?: return null
        if (hex.length < 4) return null
        return hex.substring(0, 4).toIntOrNull(16)
    }

    fun decodeOneByteUInt(expectedHeader: String, rawResponse: String): Int? {
        val hex = stripHeader(rawResponse, expectedHeader) ?: return null
        if (hex.length < 2) return null
        return hex.substring(0, 2).toIntOrNull(16)
    }

    fun decodeFreezeFrameDtc(rawResponse: String): String? {
        val hex = stripHeader(rawResponse, "4202") ?: return null
        // Skip optional frame byte `00` if present (`420200XXXX`)
        val pair = if (hex.length >= 6 && hex.startsWith("00")) hex.substring(2, 6) else hex.take(4)
        if (pair.length < 4 || pair == "0000") return null
        val a = pair.substring(0, 2).toIntOrNull(16) ?: return null
        val b = pair.substring(2, 4).toIntOrNull(16) ?: return null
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

    /**
     * Identifies CAN responder ECU IDs from an `ATH1` response to `0100`.
     */
    fun parseDetectedCanModules(rawWithHeaders: String): List<String> {
        val found = linkedSetOf<String>()
        val upper = rawWithHeaders.uppercase(java.util.Locale.US)
        val idMatches = Regex("(?:^|\\s)(7E[8-F]|18DAF1[0-9A-F]{2})").findAll(upper)
        for (match in idMatches) {
            val id = match.groupValues[1]
            val label = when {
                id == "7E8" || id.endsWith("10") -> "$id · Engine ECM"
                id == "7E9" || id.endsWith("18") -> "$id · Transmission TCM"
                id == "7EA" -> "$id · Hybrid / HV Controller"
                id == "7EB" -> "$id · Powertrain Aux"
                id == "7EC" -> "$id · Chassis / Battery"
                id == "7ED" -> "$id · Brake / ABS Module"
                id == "7EE" -> "$id · Body / Gateway"
                id == "7EF" -> "$id · Auxiliary ECU"
                else -> "$id · ECU Module"
            }
            found.add(label)
        }
        return found.toList()
    }

    private fun stripHeader(rawResponse: String, expectedHeader: String): String? {
        return ObdPidRegistry.extractAllPayloadsAfterHeader(rawResponse, expectedHeader).firstOrNull()
    }
}
