package com.example.openobd.domain.caruspex

import java.util.Locale

data class CaruspexBrand(
    val name: String,
    val country: String,
    val group: String,
)

data class CaruspexDimensions(
    val lengthMm: Int,
    val widthMm: Int,
    val heightMm: Int,
    val wheelbaseMm: Int,
    val trackMm: Int,
    val massKg: Int,
    val wikidataId: String,
    val sourceDoc: String,
)

data class CaruspexSocketInfo(
    val spotCode: String,
    val covered: Boolean,
) {
    val label: String
        get() = when (spotCode) {
            "dash_left" -> "Under dashboard, left of steering column"
            "dash_right" -> "Under dashboard, right of steering column"
            "above_pedals" -> "Above driver pedals"
            "below_column" -> "Under steering column (gateway module)"
            "footwell_left" -> "Left footwell kick panel (near hood release)"
            "fusebox_lower" -> "Behind lower-left fuse box lid"
            "console_front" -> "Center console, ahead of gear lever"
            "console_side" -> "Side of center console"
            "passenger" -> "Passenger footwell / glovebox area"
            "rear_console" -> "Rear of center console"
            "engine" -> "Engine bay"
            "seat" -> "Under seat (motorcycle)"
            else -> spotCode.replace('_', ' ').replaceFirstChar { it.uppercase(Locale.US) }
        } + if (covered) " (behind flap/cover)" else ""
}

data class CaruspexEngineCodes(
    val petrol: String,
    val diesel: String,
)

data class CaruspexObdbAlias(
    val repo: String,
    val brand: String,
    val model: String,
)

data class CaruspexGeneration(
    val brand: String,
    val model: String,
    val generation: String,
    val yearFrom: Int,
    val yearTo: Int,
    val bodyCode: Int,
    val powertrainMask: Int,
    val connectorCode: Int,
    val lateConnectorCode: Int,
    val connectorChangeYear: Int,
    val busCode: Int,
    val protocolOrder: String,
    val locationCode: Int,
    val note: String,
    val vinModelCodes: String,
    val aliases: String,
    val usMarket: Boolean,
    val socketSpot: CaruspexSocketInfo? = null,
    val dimensions: CaruspexDimensions? = null,
    val engines: CaruspexEngineCodes? = null,
) {
    val key: String get() = "$brand|$model|$generation"
    val displayTitle: String get() = "$brand $model ($generation)"
    val yearSpan: String
        get() = when {
            yearFrom <= 0 && yearTo <= 0 -> "—"
            yearTo <= 0 || yearTo >= 2027 -> "$yearFrom–present"
            else -> "$yearFrom–$yearTo"
        }

    val connectorLabel: String
        get() = when (connectorCode) {
            1 -> "OBD-II (16-pin)"
            2 -> "VAG 2x2"
            3 -> "BMW 20-pin (engine bay)"
            4 -> "Mercedes 38-pin (engine bay)"
            5 -> "Manufacturer socket"
            else -> "No standard socket"
        }

    val busLabel: String
        get() = when (busCode) {
            0 -> "K-Line (ISO 9141 / KWP2000)"
            1 -> "CAN (ISO 15765-4)"
            2 -> "SAE J1850 PWM"
            3 -> "SAE J1850 VPW"
            4 -> "Mixed (K-Line + CAN)"
            else -> "Unknown"
        }

    val powertrainSummary: String
        get() = buildList {
            if (powertrainMask and 1 != 0) add("Petrol")
            if (powertrainMask and 2 != 0) add("Diesel")
            if (powertrainMask and 4 != 0) add("Hybrid")
            if (powertrainMask and 8 != 0) add("PHEV")
            if (powertrainMask and 16 != 0) add("EV")
            if (powertrainMask and 32 != 0) add("LPG/CNG")
        }.joinToString(" · ").ifEmpty { "—" }

    val toolHint: String
        get() = when {
            connectorCode == 2 -> "KKL 409.1 cable + 2x2 adapter"
            connectorCode == 3 -> "BMW 20-pin adapter"
            connectorCode == 4 -> "Mercedes 38-pin adapter"
            connectorCode == 1 && busCode == 1 -> "ELM327 / STN / OBDLink (CAN)"
            connectorCode == 1 && busCode == 0 -> "ELM327 or KKL 409.1 (K-Line)"
            connectorCode == 1 -> "ELM327 / OBD-II adapter"
            else -> "OEM / manufacturer tool"
        }
}

data class CaruspexWmi(
    val wmi: String,
    val manufacturer: String,
    val brands: String,
    val yearRule: Int,
    val codeRule: Int,
    val countryOverride: String,
)

data class CaruspexCountry(
    val firstChar: String,
    val fromChar: String,
    val toChar: String,
    val country: String,
)

data class CaruspexVinModelRule(
    val wmi: String,
    val atIndex: Int,
    val codes: Set<String>,
    val brand: String,
    val model: String,
    val generation: String,
    val yearFrom: String,
    val yearTo: String,
)

data class CaruspexJdmFrameRule(
    val brand: String,
    val model: String,
    val generation: String,
    val yearFrom: String,
    val yearTo: String,
    val codes: Set<String>,
)

data class CaruspexVinDecodeResult(
    val input: String,
    val isJdmFrame: Boolean,
    val isValidFormat: Boolean,
    val checkDigitValid: Boolean?,
    val wmi: String,
    val manufacturer: String,
    val brands: String,
    val country: String,
    val modelYear: Int?,
    val modelCodeHint: String,
    val matchedGeneration: CaruspexGeneration?,
    val jdmMatches: List<CaruspexJdmFrameRule>,
)

data class CaruspexDtcDetail(
    val warningNote: String,
    val causes: List<String>,
    val checks: List<String>,
    val costClass: Int,
) {
    val costLabel: String
        get() = when (costClass) {
            1 -> "Low (< €200)"
            2 -> "Moderate (€200–€800)"
            3 -> "High (> €800)"
            else -> "Varies"
        }
}

data class CaruspexDtcEntry(
    val code: String,
    val description: String,
    val severity: Int,
    val systemName: String,
    val zoneHint: String,
    val detail: CaruspexDtcDetail?,
    val familyKey: String,
    val familyLabel: String,
    val isThrottleRelated: Boolean = false,
    val isUnconfirmed: Boolean = false,
    val variantNote: String = "",
    val scopeNote: String = "",
) {
    val severityLabel: String
        get() = when (severity) {
            0 -> "Note"
            1 -> "Low"
            2 -> "Medium"
            3 -> "High"
            4 -> "Critical"
            else -> "Unknown"
        }

    val driveAdvice: String
        get() = when (severity) {
            0 -> "Informational only — safe to continue driving."
            1 -> "Safe to continue driving. Check when convenient."
            2 -> "Safe to drive to a workshop soon; economy or emissions may suffer."
            3 -> "Drive gently on short distances only and inspect within days."
            4 -> "STOP driving as soon as safe, switch off engine, and seek help."
            else -> "Inspect with diagnostic equipment before long trips."
        }
}

data class CaruspexDtcFamily(
    val key: String,
    val label: String,
    val matchPattern: String,
    val codeCount: Int,
)

enum class TriageBucket(val label: String) {
    STOP_NOW("STOP NOW"),
    WORKSHOP_SOON("WORKSHOP SOON"),
    CAN_WAIT("CAN WAIT"),
}

data class CaruspexTriageItem(
    val code: String,
    val description: String,
    val bucket: TriageBucket,
    val severity: Int,
    val reason: String,
    val costLabel: String,
    val ecuLabel: String,
    val promotedByWarningLight: Boolean = false,
)

data class CaruspexRecall(
    val country: String, // "nl" or "us"
    val number: String,
    val date: String,
    val partsCodes: String,
    val riskCodes: String,
    val doNotDrive: Boolean,
    val parkOutside: Boolean,
    val text: String,
    val yearFrom: Int,
    val yearTo: Int,
) {
    val authorityLabel: String
        get() = if (country == "us") "NHTSA (US)" else "RDW (NL/EU)"

    val url: String
        get() = if (country == "us") {
            "https://www.nhtsa.gov/recalls?nhtsaId=$number"
        } else {
            "https://terugroepregister.rdw.nl/terugroepacties/$number"
        }

    val partsText: String
        get() = partsCodes.map { ch ->
            when (ch) {
                'a' -> "Airbags & belts"
                'm' -> "Engine & cooling"
                'f' -> "Fuel system"
                'e' -> "Electrical"
                'b' -> "Brakes"
                'w' -> "Wheels & tyres"
                's' -> "Steering"
                'u' -> "Suspension"
                'd' -> "Transmission & drive"
                'o' -> "Doors, lids & locks"
                'v' -> "Windows & wipers"
                't' -> "Seats"
                'l' -> "Lights"
                'c' -> "Body"
                'h' -> "Tow bar"
                'g' -> "Throttle & cruise"
                'k' -> "Rear camera"
                'r' -> "Driver assistance"
                'y' -> "Hybrid / HV drive"
                else -> "Other"
            }
        }.distinct().joinToString(", ")

    val riskText: String
        get() = riskCodes.mapNotNull { ch ->
            when (ch) {
                'c' -> "Crash risk"
                'i' -> "Injury risk"
                'f' -> "Fire risk"
                'p' -> "Emissions / pollution"
                else -> null
            }
        }.distinct().joinToString(", ")
}

data class CaruspexEcuAddress(
    val brand: String,
    val kind: String,
    val requestHex: String,
    val responseHex: String,
    val bits: Int,
    val name: String,
    val note: String,
)

data class CaruspexPidDef(
    val name: String,
    val shortName: String,
    val modePid: String,
    val equation: String,
    val min: Double,
    val max: Double,
    val unit: String,
    val header: String,
    val response: String,
)

data class CaruspexPidPack(
    val id: String,
    val title: String,
    val category: String,
    val license: String,
    val matches: List<String>,
    val source: String,
    val pids: List<CaruspexPidDef>,
)

data class CaruspexServiceGuide(
    val brand: String,
    val model: String,
    val generation: String,
    val years: List<Int>,
    val market: String,
    val resets: String,
    val look: String,
    val steps: List<String>,
    val notes: List<String>,
    val sources: List<String>,
    val workshopOnly: Boolean,
    val advisedAgainst: Boolean,
) {
    val yearSummary: String
        get() = if (years.isEmpty()) "All cited" else years.joinToString(", ")
}

data class CaruspexStats(
    val brands: Int = 0,
    val generations: Int = 0,
    val wmis: Int = 0,
    val sockets: Int = 0,
    val genericDtcs: Int = 0,
    val brandDtcs: Int = 0,
    val dtcFamilies: Int = 0,
    val recallBrands: Int = 0,
    val recallsFetchedDate: String = "",
    val ecuBrands: Int = 0,
    val ecuAddresses: Int = 0,
    val pidPacks: Int = 0,
    val pidCount: Int = 0,
    val vinModelRules: Int = 0,
    val jdmFrameRules: Int = 0,
    val serviceGuides: Int = 0,
    val workshopOnlyGuides: Int = 0,
    val obdbAliases: Int = 0,
) {
    val totalDtcs: Int get() = genericDtcs + brandDtcs
}
