package com.example.openobd.domain.obd

import java.util.Locale

enum class DtcScope(val label: String, val shortLabel: String) {
    GENERIC("Generic (SAE J2012)", "SAE"),
    MANUFACTURER("Manufacturer-Specific", "OEM"),
}

enum class DtcCategory(val prefix: Char, val label: String) {
    POWERTRAIN('P', "Powertrain"),
    CHASSIS('C', "Chassis / ABS"),
    BODY('B', "Body / SRS"),
    NETWORK('U', "Network / CAN"),
}

enum class DtcManufacturer(val displayName: String, val shortLabel: String) {
    GENERIC("Generic / All Makes", "ALL"),
    TOYOTA_LEXUS("Toyota / Lexus", "Toyota"),
    HONDA_ACURA("Honda / Acura", "Honda"),
    FORD_LINCOLN("Ford / Lincoln", "Ford"),
    GM_CHEVROLET("GM / Chevrolet", "GM"),
    VOLKSWAGEN_AUDI("VW / Audi / Porsche", "VAG"),
    BMW_MINI("BMW / MINI", "BMW"),
    MERCEDES("Mercedes-Benz", "MB"),
    NISSAN_INFINITI("Nissan / Infiniti", "Nissan"),
    HYUNDAI_KIA("Hyundai / Kia", "Hyundai"),
    SUBARU("Subaru", "Subaru"),
    MAZDA("Mazda", "Mazda"),
    CHRYSLER_DODGE_JEEP("Chrysler / Dodge / Jeep", "CDJR"),
    SUZUKI_MARUTI("Maruti Suzuki / Suzuki", "Suzuki"),
    MAHINDRA("Mahindra", "Mahindra"),
    TATA("Tata Motors", "Tata"),
    MG("MG Motor", "MG"),
    RENAULT_DACIA("Renault / Dacia", "Renault"),
    SKODA_SEAT("Škoda / SEAT", "Škoda"),
    MITSUBISHI("Mitsubishi", "Mitsubishi"),
    ISUZU("Isuzu", "Isuzu"),
    FIAT_STELLANTIS("Fiat / Stellantis", "Fiat"),
    ;

    companion object {
        fun fromMakeHint(makeHint: String?): DtcManufacturer? {
            val k = makeHint?.trim()?.lowercase(Locale.US).orEmpty()
            if (k.isBlank()) return null
            return when {
                k.contains("hyundai") || k.contains("kia") || k.contains("genesis") -> HYUNDAI_KIA
                k.contains("honda") || k.contains("acura") -> HONDA_ACURA
                k.contains("toyota") || k.contains("lexus") || k.contains("scion") -> TOYOTA_LEXUS
                k.contains("ford") || k.contains("lincoln") -> FORD_LINCOLN
                k.contains("chevy") || k.contains("chevrolet") || k.contains("gmc") || k.contains("cadillac") || k.contains("buick") || k == "gm" -> GM_CHEVROLET
                k.contains("skoda") || k.contains("škoda") || k.contains("seat") || k.contains("cupra") -> SKODA_SEAT
                k.contains("volkswagen") || k == "vw" || k.contains("audi") || k.contains("porsche") -> VOLKSWAGEN_AUDI
                k.contains("bmw") || k.contains("mini") -> BMW_MINI
                k.contains("mercedes") || k.contains("benz") || k.contains("amg") -> MERCEDES
                k.contains("nissan") || k.contains("infiniti") || k.contains("datsun") -> NISSAN_INFINITI
                k.contains("subaru") -> SUBARU
                k.contains("mazda") -> MAZDA
                k.contains("chrysler") || k.contains("dodge") || k.contains("jeep") || k.contains("ram") -> CHRYSLER_DODGE_JEEP
                k.contains("suzuki") || k.contains("maruti") -> SUZUKI_MARUTI
                k.contains("mahindra") -> MAHINDRA
                k.contains("tata") -> TATA
                k == "mg" || k.contains("mg motor") || k.contains("morris") -> MG
                k.contains("renault") || k.contains("dacia") -> RENAULT_DACIA
                k.contains("mitsubishi") -> MITSUBISHI
                k.contains("isuzu") -> ISUZU
                k.contains("fiat") || k.contains("peugeot") || k.contains("citroen") || k.contains("citroën") || k.contains("alfa") -> FIAT_STELLANTIS
                else -> null
            }
        }
    }
}

data class DtcEntry(
    val code: String,
    val title: String,
    val description: String,
    val system: String,
    val scope: DtcScope,
    val manufacturer: DtcManufacturer = DtcManufacturer.GENERIC,
    val severity: DtcSeverity = DtcSeverity.MODERATE,
    val symptoms: List<String> = emptyList(),
    val commonCauses: List<String> = emptyList(),
    val diagnosticSteps: List<String> = emptyList(),
    val relatedPids: List<String> = emptyList(),
) {
    val category: DtcCategory
        get() = when (code.firstOrNull()?.uppercaseChar()) {
            'C' -> DtcCategory.CHASSIS
            'B' -> DtcCategory.BODY
            'U' -> DtcCategory.NETWORK
            else -> DtcCategory.POWERTRAIN
        }

    fun buildShareText(): String = buildString {
        appendLine("[$code] $title")
        appendLine("Scope: ${scope.label} · Make: ${manufacturer.displayName}")
        appendLine("System: $system · Severity: ${severity.label}")
        appendLine()
        appendLine(description)
        if (symptoms.isNotEmpty()) {
            appendLine()
            appendLine("Symptoms:")
            symptoms.forEach { appendLine("• $it") }
        }
        if (commonCauses.isNotEmpty()) {
            appendLine()
            appendLine("Common Causes:")
            commonCauses.forEach { appendLine("• $it") }
        }
        if (diagnosticSteps.isNotEmpty()) {
            appendLine()
            appendLine("Diagnostic Steps:")
            diagnosticSteps.forEachIndexed { idx, s -> appendLine("${idx + 1}. $s") }
        }
        if (relatedPids.isNotEmpty()) {
            appendLine()
            appendLine("Related Live PIDs: ${relatedPids.joinToString(", ")}")
        }
    }.trimEnd()

    fun buildAiPrompt(): String = buildString {
        appendLine("Explain diagnostic trouble code $code ($title) in detail.")
        appendLine("- Manufacturer: ${manufacturer.displayName} (${scope.label})")
        appendLine("- System: $system · Severity: ${severity.label}")
        appendLine("- Offline definition: $description")
        if (commonCauses.isNotEmpty()) {
            appendLine("- Known causes: ${commonCauses.joinToString("; ")}")
        }
        append("Give a prioritized diagnostic test plan, expected live sensor values, and common pitfalls before replacing parts.")
    }
}

data class DtcCodeStructure(
    val normalizedCode: String,
    val categoryChar: Char,
    val categoryLabel: String,
    val scope: DtcScope,
    val scopeExplanation: String,
    val subsystemChar: Char,
    val subsystemLabel: String,
    val faultIndexHex: String,
)

data class DtcDatabaseStats(
    val totalEntries: Int,
    val genericCount: Int,
    val manufacturerCount: Int,
    val powertrainCount: Int,
    val manufacturersCovered: Int,
)

/**
 * Comprehensive 100% offline DTC lookup database covering SAE J2012 generic
 * powertrain/chassis/body/network codes and OEM-specific P1xxx codes.
 */
object DtcDatabase {

    private val dtcCodeRegex = Regex("^[PCBU][0-3][0-9A-F]{3}$")

    val allEntries: List<DtcEntry> by lazy {
        DtcGenericPowertrainCatalog.entries + DtcManufacturerCatalog.entries
    }

    private val byCode: Map<String, List<DtcEntry>> by lazy {
        allEntries.groupBy { it.code.uppercase(Locale.US) }
    }

    val stats: DtcDatabaseStats by lazy {
        val list = allEntries
        DtcDatabaseStats(
            totalEntries = list.size,
            genericCount = list.count { it.scope == DtcScope.GENERIC },
            manufacturerCount = list.count { it.scope == DtcScope.MANUFACTURER },
            powertrainCount = list.count { it.category == DtcCategory.POWERTRAIN },
            manufacturersCovered = list.map { it.manufacturer }.filter { it != DtcManufacturer.GENERIC }.distinct().size,
        )
    }

    val availableSystems: List<String> by lazy {
        allEntries.map { it.system }.distinct().sorted()
    }

    fun normalizeCode(input: String): String =
        input.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")

    fun isValidDtcCode(input: String): Boolean =
        dtcCodeRegex.matches(normalizeCode(input))

    fun lookupExact(code: String, manufacturer: DtcManufacturer? = null): List<DtcEntry> {
        val norm = normalizeCode(code)
        val matches = byCode[norm].orEmpty()
        if (matches.isEmpty()) return emptyList()
        if (manufacturer == null || manufacturer == DtcManufacturer.GENERIC) return matches
        val exactMake = matches.filter { it.manufacturer == manufacturer }
        return if (exactMake.isNotEmpty()) exactMake else matches
    }

    fun lookupBest(code: String, manufacturer: DtcManufacturer? = null): DtcEntry? {
        val matches = lookupExact(code, manufacturer)
        if (matches.isEmpty()) return null
        if (manufacturer != null && manufacturer != DtcManufacturer.GENERIC) {
            matches.firstOrNull { it.manufacturer == manufacturer }?.let { return it }
            // Skoda/SEAT share VAG P1xxx codes as fallback
            if (manufacturer == DtcManufacturer.SKODA_SEAT) {
                matches.firstOrNull { it.manufacturer == DtcManufacturer.VOLKSWAGEN_AUDI }?.let { return it }
            }
        }
        return matches.firstOrNull { it.scope == DtcScope.GENERIC } ?: matches.first()
    }

    /**
     * Offline search matching code prefix/substring (with or without leading P/C/B/U),
     * title, description, system, manufacturer name, symptoms, and common causes.
     */
    fun search(
        query: String = "",
        scopeFilter: DtcScope? = null,
        categoryFilter: DtcCategory? = null,
        manufacturerFilter: DtcManufacturer? = null,
        systemFilter: String? = null,
        severityFilter: DtcSeverity? = null,
        onlyCodes: Set<String>? = null,
    ): List<DtcEntry> {
        val qRaw = query.trim().lowercase(Locale.US)
        val qCode = normalizeCode(query)

        return allEntries.asSequence()
            .filter { entry -> scopeFilter == null || entry.scope == scopeFilter }
            .filter { entry -> categoryFilter == null || entry.category == categoryFilter }
            .filter { entry ->
                manufacturerFilter == null || entry.manufacturer == manufacturerFilter
            }
            .filter { entry -> systemFilter == null || entry.system == systemFilter }
            .filter { entry -> severityFilter == null || entry.severity == severityFilter }
            .filter { entry -> onlyCodes == null || entry.code.uppercase(Locale.US) in onlyCodes }
            .mapNotNull { entry ->
                if (qRaw.isEmpty()) {
                    entry to 0
                } else {
                    val score = scoreMatch(entry, qRaw, qCode)
                    if (score > 0) entry to score else null
                }
            }
            .sortedWith(
                compareByDescending<Pair<DtcEntry, Int>> { it.second }
                    .thenBy { it.first.code }
                    .thenBy { it.first.manufacturer.ordinal }
            )
            .map { it.first }
            .toList()
    }

    private fun scoreMatch(entry: DtcEntry, qRaw: String, qCode: String): Int {
        val codeUp = entry.code.uppercase(Locale.US)
        var score = 0
        if (qCode.isNotEmpty()) {
            when {
                codeUp == qCode -> score += 100
                codeUp.startsWith(qCode) -> score += 70
                codeUp.contains(qCode) -> score += 45
                // Support searching just numeric digits like "0420" or "1320"
                qCode.length >= 3 && codeUp.drop(1).startsWith(qCode) -> score += 60
            }
        }
        val titleLower = entry.title.lowercase(Locale.US)
        val descLower = entry.description.lowercase(Locale.US)
        val sysLower = entry.system.lowercase(Locale.US)
        val makeLower = entry.manufacturer.displayName.lowercase(Locale.US)
        val shortMakeLower = entry.manufacturer.shortLabel.lowercase(Locale.US)

        if (titleLower.contains(qRaw)) score += 35
        if (sysLower.contains(qRaw)) score += 22
        if (makeLower.contains(qRaw) || shortMakeLower == qRaw) score += 20
        if (descLower.contains(qRaw)) score += 15
        if (entry.symptoms.any { it.lowercase(Locale.US).contains(qRaw) }) score += 10
        if (entry.commonCauses.any { it.lowercase(Locale.US).contains(qRaw) }) score += 10
        if (entry.relatedPids.any { it.lowercase(Locale.US).contains(qRaw) }) score += 8

        // Multi-token AND match for queries like "toyota cam" or "honda vtec"
        if (score == 0 && qRaw.contains(' ')) {
            val tokens = qRaw.split(Regex("\\s+")).filter { it.length >= 2 }
            if (tokens.isNotEmpty()) {
                val haystack = buildString {
                    append(entry.code).append(' ')
                    append(titleLower).append(' ')
                    append(descLower).append(' ')
                    append(sysLower).append(' ')
                    append(makeLower).append(' ')
                    append(entry.symptoms.joinToString(" ").lowercase(Locale.US)).append(' ')
                    append(entry.commonCauses.joinToString(" ").lowercase(Locale.US))
                }
                if (tokens.all { haystack.contains(it) }) {
                    score = 18
                }
            }
        }
        return score
    }

    /**
     * Breaks down ANY valid 5-character SAE J2012 DTC (even if uncatalogued) into
     * its structural parts so users always get offline context.
     */
    fun decodeStructure(rawCode: String): DtcCodeStructure? {
        val code = normalizeCode(rawCode)
        if (!dtcCodeRegex.matches(code)) return null
        val c0 = code[0]
        val c1 = code[1]
        val c2 = code[2]

        val categoryLabel = when (c0) {
            'P' -> "Powertrain (Engine, Transmission & Emissions)"
            'C' -> "Chassis (ABS, Traction, Steering & Suspension)"
            'B' -> "Body (Airbags/SRS, HVAC, Lighting & Doors)"
            'U' -> "Network / Communications (CAN, LIN & FlexRay)"
            else -> "Unknown Category"
        }

        val (scope, scopeExplanation) = when (c0) {
            'P' -> when (c1) {
                '0', '2' -> DtcScope.GENERIC to "SAE J2012 / ISO 15031-6 standardized powertrain code"
                '1' -> DtcScope.MANUFACTURER to "OEM manufacturer-specific powertrain code"
                '3' -> if (c2 in '0'..'3') {
                    DtcScope.MANUFACTURER to "OEM-specific / jointly defined powertrain range (P3000–P33FF)"
                } else {
                    DtcScope.GENERIC to "SAE reserved / standardized powertrain range (P3400–P3FFF)"
                }
                else -> DtcScope.GENERIC to "Standardized code"
            }
            else -> when (c1) {
                '0', '3' -> DtcScope.GENERIC to "SAE J2012 standardized ${categoryLabel.substringBefore(" ")} code"
                else -> DtcScope.MANUFACTURER to "OEM manufacturer-specific ${categoryLabel.substringBefore(" ")} code"
            }
        }

        val subsystemLabel = when (c0) {
            'P' -> when (c2) {
                '0' -> "Fuel & Air Metering / Auxiliary Emissions (ISO/SAE)"
                '1' -> "Fuel & Air Metering (Sensors, Injectors, O2, Trims)"
                '2' -> "Fuel & Air Metering (Injector Circuit & Boost/Thermal)"
                '3' -> "Ignition System & Misfire Detection"
                '4' -> "Auxiliary Emissions Controls (EGR, Cat, EVAP, DPF)"
                '5' -> "Vehicle Speed, Idle Control & Auxiliary Inputs"
                '6' -> "Computer (ECM/PCM) & Output Circuits"
                '7', '8', '9' -> "Transmission, Clutch & Drivetrain Controls"
                'A', 'B', 'C' -> "Hybrid / Electric Propulsion System"
                else -> "Manufacturer / Extended Powertrain Subsystem"
            }
            'C' -> when (c2) {
                '0' -> "Braking, Wheel Speed & Stability Control"
                '1' -> "OEM Chassis / Brake Control"
                '2' -> "Suspension & Steering Control"
                else -> "Extended Chassis Subsystem"
            }
            'B' -> when (c2) {
                '0' -> "Restraints / Airbags (SRS) & Seatbelts"
                '1' -> "OEM Body, Security & Convenience"
                '2' -> "Lighting, Wipers & Instrumentation"
                else -> "Extended Body Subsystem"
            }
            'U' -> when (c2) {
                '0' -> "Standard CAN / Network Bus Communication"
                '1', '2' -> "OEM Network / Module Communication"
                else -> "Extended Network / Software Integrity"
            }
            else -> "General Subsystem"
        }

        return DtcCodeStructure(
            normalizedCode = code,
            categoryChar = c0,
            categoryLabel = categoryLabel,
            scope = scope,
            scopeExplanation = scopeExplanation,
            subsystemChar = c2,
            subsystemLabel = subsystemLabel,
            faultIndexHex = code.substring(3, 5),
        )
    }
}
