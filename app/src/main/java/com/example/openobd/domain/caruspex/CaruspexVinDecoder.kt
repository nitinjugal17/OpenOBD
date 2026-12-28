package com.example.openobd.domain.caruspex

import java.util.Locale

/**
 * Offline ISO 3779 VIN decoder + Japanese domestic frame-code (e.g. GK5, FD2, NHP10)
 * resolver backed by Caruspex's WMI (1,279), country (79), VIN model rules (5,086),
 * and JDM frame rules (759).
 */
object CaruspexVinDecoder {

    private val TRANSLITERATION = mapOf(
        'A' to 1, 'B' to 2, 'C' to 3, 'D' to 4, 'E' to 5, 'F' to 6, 'G' to 7, 'H' to 8,
        'J' to 1, 'K' to 2, 'L' to 3, 'M' to 4, 'N' to 5, 'P' to 7, 'R' to 9,
        'S' to 2, 'T' to 3, 'U' to 4, 'V' to 5, 'W' to 6, 'X' to 7, 'Y' to 8, 'Z' to 9,
    )
    private val WEIGHTS = intArrayOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)
    private const val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY123456789"

    fun computeCheckDigit(vin17: String): Char? {
        if (vin17.length != 17) return null
        var sum = 0
        for (i in 0 until 17) {
            val ch = vin17[i]
            val v = when {
                ch in '0'..'9' -> ch - '0'
                else -> TRANSLITERATION[ch] ?: return null
            }
            sum += v * WEIGHTS[i]
        }
        val rem = sum % 11
        return if (rem == 10) 'X' else ('0' + rem)
    }

    fun decodeModelYear(code: Char, seventhChar: Char? = null): Int? {
        val idx = YEAR_CODES.indexOf(code)
        if (idx < 0) return null
        val base = 1980 + idx
        val maxYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) + 1
        // ISO 3779: Position 7 letter forces 2010–2039 cycle in North America.
        // Outside NA (EU/Asia/India), digit pos 7 is still valid for 2010–2039 models, so prefer
        // the modern +30 cycle whenever (base + 30) <= currentYear + 1 and base < 2000.
        val shifted = base + 30
        val use2010Plus = seventhChar != null && seventhChar in 'A'..'Z'
        return when {
            use2010Plus && base < 2010 && shifted <= maxYear -> shifted
            base < 2000 && shifted <= maxYear -> shifted
            base > maxYear -> base - 30
            else -> base
        }
    }

    fun decode(
        rawInput: String,
        wmiMap: Map<String, CaruspexWmi>,
        countries: List<CaruspexCountry>,
        modelRules: List<CaruspexVinModelRule>,
        jdmFrames: List<CaruspexJdmFrameRule>,
        generationsByKey: Map<String, CaruspexGeneration>,
    ): CaruspexVinDecodeResult {
        val clean = rawInput.trim().uppercase(Locale.US).replace(" ", "")
        if (clean.isEmpty()) {
            return CaruspexVinDecodeResult(
                input = "", isJdmFrame = false, isValidFormat = false, checkDigitValid = null,
                wmi = "", manufacturer = "", brands = "", country = "", modelYear = null,
                modelCodeHint = "", matchedGeneration = null, jdmMatches = emptyList(),
            )
        }

        // Check JDM chassis frame format (e.g. GK5-1001234, NHP10-2345678, or bare GK5/FD2)
        val framePrefix = clean.substringBefore('-').trim()
        if (clean.length < 17) {
            val hits = jdmFrames.filter { rule ->
                rule.codes.any { code ->
                    framePrefix == code || (framePrefix.length >= 3 && framePrefix.startsWith(code) && code.length >= 3)
                }
            }.take(8)
            val firstGen = hits.firstOrNull()?.let { generationsByKey["${it.brand}|${it.model}|${it.generation}"] }
            return CaruspexVinDecodeResult(
                input = clean,
                isJdmFrame = hits.isNotEmpty(),
                isValidFormat = hits.isNotEmpty(),
                checkDigitValid = null,
                wmi = framePrefix,
                manufacturer = hits.firstOrNull()?.brand ?: "",
                brands = hits.map { it.brand }.distinct().joinToString(", "),
                country = if (hits.isNotEmpty()) "Japan (JDM frame)" else "",
                modelYear = null,
                modelCodeHint = framePrefix,
                matchedGeneration = firstGen,
                jdmMatches = hits,
            )
        }

        // Standard 17-character ISO 3779 VIN
        val validChars = clean.length == 17 && clean.all { (it in '0'..'9' || it in 'A'..'Z') && it !in "IOQ" }
        val wmi3 = clean.take(3)
        val wmiEntry = wmiMap[wmi3] ?: wmiMap[clean.take(2)]
        val country = wmiEntry?.countryOverride?.takeIf { it.isNotBlank() }
            ?: lookupCountry(clean, countries)
        val expectedCheck = if (validChars) computeCheckDigit(clean) else null
        val checkValid = expectedCheck?.let { it == clean[8] }
        val year = if (wmiEntry?.yearRule == 2) null else decodeModelYear(clean[9], clean[6])

        // Model code extraction from position rules (strict brand guard when WMI unknown)
        val matchedRule = modelRules.firstOrNull { rule ->
            val wmiOk = rule.wmi.isEmpty() || wmi3.startsWith(rule.wmi) || clean.startsWith(rule.wmi)
            if (!wmiOk) return@firstOrNull false
            val at = rule.atIndex - 1 // CSV "at" is 1-indexed (e.g. 4 = VIN positions 4..6)
            if (at < 0 || at >= clean.length) return@firstOrNull false
            // Prevent empty-WMI rules from falsely matching unrelated unknown WMIs
            if (wmiEntry == null && rule.wmi.isEmpty()) return@firstOrNull false
            val brandOk = wmiEntry == null ||
                com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(wmiEntry.brands)
                    .lowercase(Locale.US)
                    .contains(com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(rule.brand).lowercase(Locale.US))
            if (!brandOk && rule.wmi.isEmpty()) return@firstOrNull false
            rule.codes.any { code ->
                at + code.length <= clean.length && clean.substring(at, at + code.length) == code
            }
        }
        val matchedGen = matchedRule?.let { generationsByKey["${it.brand}|${it.model}|${it.generation}"] }
        val modelCodeHint = when (wmiEntry?.codeRule) {
            1 -> clean.substring(6, 8) // VAG pos 7-8
            2 -> clean.substring(3, 6) // Mercedes pos 4-6
            3 -> clean.substring(6, 8) // Porsche pos 7-8
            4 -> clean.substring(3, 4) // Tesla pos 4
            5 -> clean.substring(3, 4) // Land Rover pos 4
            else -> clean.substring(3, 8)
        }

        return CaruspexVinDecodeResult(
            input = clean,
            isJdmFrame = false,
            isValidFormat = validChars,
            checkDigitValid = checkValid,
            wmi = wmi3,
            manufacturer = wmiEntry?.manufacturer ?: "",
            brands = wmiEntry?.brands ?: "",
            country = country,
            modelYear = year,
            modelCodeHint = modelCodeHint,
            matchedGeneration = matchedGen,
            jdmMatches = emptyList(),
        )
    }

    private const val VIN_ORDER = "ABCDEFGHJKLMNPRSTUVWXYZ1234567890"

    private fun lookupCountry(vin: String, countries: List<CaruspexCountry>): String {
        val c1 = vin[0].toString()
        val c2Rank = VIN_ORDER.indexOf(vin[1])
        if (c2Rank < 0) return "Unknown"
        return countries.firstOrNull { r ->
            val lo = if (r.fromChar.isEmpty()) 0 else VIN_ORDER.indexOf(r.fromChar[0])
            val hi = if (r.toChar.isEmpty()) VIN_ORDER.lastIndex else VIN_ORDER.indexOf(r.toChar[0])
            r.firstChar == c1 && lo >= 0 && hi >= 0 && c2Rank in lo..hi
        }?.country ?: "Unknown"
    }
}
