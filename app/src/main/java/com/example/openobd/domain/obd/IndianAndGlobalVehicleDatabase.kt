package com.example.openobd.domain.obd

import kotlinx.serialization.Serializable

@Serializable
enum class EcuTypeClassification(val displayName: String, val architectureSummary: String) {
    GASOLINE_EFI_ECM(
        "Gasoline EFI Engine ECM",
        "Spark-ignition multi-point/direct injection controller (fuel, spark, lambda, catalyst, EVAP).",
    ),
    DIESEL_CRDI_ECM(
        "Diesel CRDi Engine ECM",
        "Compression-ignition common-rail diesel controller (rail pressure, VGT turbo, EGR, DPF, SCR/AdBlue).",
    ),
    CNG_LPG_BIFUEL_ECM(
        "CNG / LPG Bifuel ECM",
        "Dual-fuel gas/petrol controller (gas rail pressure, injector trim switching, cold-start petrol map).",
    ),
    HYBRID_POWERTRAIN_ECU(
        "Hybrid Powertrain / HCU",
        "Coordinated ICE + electric traction inverter/HV battery supervisory controller.",
    ),
    EV_VCU_BMS(
        "EV Vehicle Control / BMS",
        "Zero-emission traction VCU & high-voltage Battery Management System (cell balance, thermal, DCFC).",
    ),
    UNKNOWN_GENERIC_ECU(
        "Generic OBD-II / Powertrain ECU",
        "Standard emission-compliant powertrain module (connect ignition ON to read full fuel & PID metadata).",
    ),
}

@Serializable
data class EcuVendorHint(
    val vendorName: String,
    val confidenceLabel: String,
    val note: String,
)

@Serializable
data class IndianMarketProfile(
    val brandName: String,
    val commonCompliance: String,
    val typicalSuppliers: String,
    val diagnosticNotes: String,
)

/**
 * Rich WMI manufacturer directory prioritizing major Indian passenger, SUV, EV, LCV, and HCV brands
 * alongside global OEMs, plus ECU type classification & supplier inference.
 */
object IndianAndGlobalVehicleDatabase {

    /**
     * Expanded 3-char WMI lookup covering all major Indian vehicle makers and global OEMs.
     */
    val indianAndExtraWmis: Map<String, String> = mapOf(
        // --- Major Indian Passenger, SUV, EV & Commercial Manufacturers ---
        "MA3" to "Maruti Suzuki",
        "MBH" to "Maruti Suzuki",
        "MA4" to "Maruti Suzuki",
        "MAT" to "Tata Motors",
        "MA1" to "Mahindra & Mahindra",
        "MAL" to "Hyundai India",
        "MZB" to "Kia India",
        "MAK" to "Honda Cars India",
        "MBJ" to "Toyota Kirloskar India",
        "MEE" to "Renault India",
        "MDH" to "Nissan India",
        "MEX" to "Volkswagen / Škoda India",
        "MZ7" to "MG Motor India",
        "MCA" to "Fiat / Jeep India",
        "MAJ" to "Ford India",
        "MZZ" to "Citroën India",
        "MBR" to "Mercedes-Benz India",
        "MB7" to "Mahindra Reva EV",
        "MBX" to "Piaggio India",
        "MCB" to "General Motors India",
        "MA6" to "Chevrolet India",
        "MA7" to "Mitsubishi / Hindustan Motors",
        "MB1" to "Ashok Leyland",
        "MC2" to "Eicher / VE Commercial",
        "MD2" to "Bajaj Auto",
        "MD6" to "TVS Motor",
        "MBL" to "Hero MotoCorp",
        "ME4" to "Honda Motorcycle India",
        "ME3" to "Royal Enfield",
        "ME1" to "Yamaha Motor India",
        "MB8" to "Suzuki Motorcycle India",
        "MY6" to "Ather / Indian EV",
        "P6N" to "Ola Electric",
        // --- Global Expansion (Additional Asia/EU/US coverage) ---
        "MLH" to "Honda Thailand",
        "MRH" to "Honda Thailand",
        "MHR" to "Honda Indonesia",
        "MR0" to "Toyota Thailand",
        "MP1" to "Isuzu",
        "MMB" to "Mitsubishi Thailand",
        "MNB" to "Ford Thailand",
        "MNT" to "Nissan Thailand",
        "KL1" to "Chevrolet Korea",
        "KNA" to "Kia",
        "KND" to "Kia",
        "KMT" to "Genesis",
        "LZW" to "SAIC-GM-Wuling",
        "LFV" to "FAW-Volkswagen",
        "LDC" to "Dongfeng Peugeot-Citroën",
        "LB3" to "Geely",
        "LMG" to "GAC / Trumpchi",
        "LVV" to "Chery",
        "LSG" to "SAIC-GM",
        "TSM" to "Suzuki Hungary",
        "VSK" to "Nissan Spain",
        "SJN" to "Nissan UK",
        "SB1" to "Toyota UK",
        "SHH" to "Honda UK",
        "TM9" to "Škoda / EU",
        "U5Y" to "Kia Slovakia",
        "TMA" to "Hyundai Czech",
        "NLH" to "Hyundai Turkey",
        "WF0" to "Ford Europe",
        "WFO" to "Ford Europe",
        "WVG" to "Volkswagen SUV",
        "WV3" to "Volkswagen Commercial",
        "WUA" to "Audi Sport",
        "WME" to "smart",
        "WDF" to "Mercedes-Benz Commercial",
        "WDB" to "Mercedes-Benz",
        "ZAC" to "Jeep / Fiat",
        "ZFA" to "Fiat",
        "VR3" to "Peugeot",
        "VX1" to "Yugo / Zastava",
    )

    val indianPrefixFallback: Map<String, String> = mapOf(
        "MA" to "Indian Manufacturer",
        "MB" to "Indian Manufacturer",
        "MC" to "Indian Commercial / Auto",
        "MD" to "Indian Auto / 2-Wheeler",
        "ME" to "Indian / Asian OEM",
        "MZ" to "Indian JV (Kia / MG)",
    )

    private val indianProfiles: Map<String, IndianMarketProfile> = mapOf(
        "Maruti Suzuki" to IndianMarketProfile(
            brandName = "Maruti Suzuki",
            commonCompliance = "India BS4 / BS6 / BS6 Phase 2 (OBD2-B)",
            typicalSuppliers = "Bosch / Denso / Magneti Marelli",
            diagnosticNotes = "K-Series petrol & S-CNG use 11-bit CAN 500k (older Alto/Swift pre-2010 may use KWP2000). Check CNG rail pressure & trims on dual-fuel variants.",
        ),
        "Tata Motors" to IndianMarketProfile(
            brandName = "Tata Motors",
            commonCompliance = "India BS6 / BS6.2 / EV (Ziptron / acti.ev)",
            typicalSuppliers = "Bosch EDC17/MD1 / Continental / Delphi",
            diagnosticNotes = "Revotorq diesel requires DPF soot-load monitoring; Nexon/Tiago/Punch EV expose BMS via manufacturer UDS gateways.",
        ),
        "Mahindra & Mahindra" to IndianMarketProfile(
            brandName = "Mahindra & Mahindra",
            commonCompliance = "India BS6 / BS6.2 (mHawk / mStallion)",
            typicalSuppliers = "Bosch EDC17/MED17/MD1 / Marelli",
            diagnosticNotes = "Newer XUV700, Scorpio-N, Thar use secured CAN gateways (read-only OBD-II standard; OEM tool needed for actuator coding).",
        ),
        "Hyundai India" to IndianMarketProfile(
            brandName = "Hyundai India",
            commonCompliance = "India BS6 / BS6.2 / Hybrid & EV",
            typicalSuppliers = "Kefico / Continental / Bosch",
            diagnosticNotes = "Supports rich Mode 01/09 OBD-II & UDS DIDs; CRDi diesels monitor DPF regeneration and SCR/AdBlue levels.",
        ),
        "Kia India" to IndianMarketProfile(
            brandName = "Kia India",
            commonCompliance = "India BS6 / BS6.2 / EV",
            typicalSuppliers = "Kefico / Bosch / Continental",
            diagnosticNotes = "Shares diagnostic architecture with Hyundai; verify SGW/gateway locks before attempting body-module commands.",
        ),
        "Honda Cars India" to IndianMarketProfile(
            brandName = "Honda Cars India",
            commonCompliance = "India BS6 / BS6.2 / e:HEV Hybrid",
            typicalSuppliers = "Keihin / Bosch",
            diagnosticNotes = "i-VTEC engines commonly use 29-bit CAN (ATSP7) on select models or 11-bit CAN (ATSP6) with Keihin ECM naming.",
        ),
        "Toyota Kirloskar India" to IndianMarketProfile(
            brandName = "Toyota Kirloskar India",
            commonCompliance = "India BS6 / BS6.2 / Strong Hybrid",
            typicalSuppliers = "Denso / Bosch",
            diagnosticNotes = "Strong hybrids report multiple ECUs (7E8 ECM + 7EA Hybrid HV Controller) under ATH1 discovery.",
        ),
        "Volkswagen / Škoda India" to IndianMarketProfile(
            brandName = "Volkswagen / Škoda India",
            commonCompliance = "India BS6 / BS6.2 (TSI / TDI)",
            typicalSuppliers = "Bosch MED17/MG1 / Continental Simos",
            diagnosticNotes = "MQB-A0-IN models (Slavia, Virtus, Kushaq, Taigun) respond cleanly on CAN 11/500; SFD gateway restricts deep coding.",
        ),
        "Renault India" to IndianMarketProfile(
            brandName = "Renault India",
            commonCompliance = "India BS6 / BS6.2",
            typicalSuppliers = "Valeo / Continental / Bosch",
            diagnosticNotes = "Kwid/Triber/Kiger support standard OBD-II CAN 11/500; pre-BS6 dCi diesels use Delphi/Continental.",
        ),
        "Nissan India" to IndianMarketProfile(
            brandName = "Nissan India",
            commonCompliance = "India BS6 / BS6.2",
            typicalSuppliers = "Hitachi / Bosch / Continental",
            diagnosticNotes = "Magnite/Kicks use standard CAN 11/500 with solid Mode 01/03/09 telemetry coverage.",
        ),
        "MG Motor India" to IndianMarketProfile(
            brandName = "MG Motor India",
            commonCompliance = "India BS6 / BS6.2 / EV",
            typicalSuppliers = "Bosch / Continental / SAIC BMS",
            diagnosticNotes = "ZS EV / Comet EV expose limited Mode 01 emissions PIDs; check battery voltage (ATRV) and UDS gateway reply.",
        ),
        "Ashok Leyland" to IndianMarketProfile(
            brandName = "Ashok Leyland",
            commonCompliance = "India BS6 HCV / LCV (J1939 / ISO 15765)",
            typicalSuppliers = "Bosch / Delphi / Cummins",
            diagnosticNotes = "Heavy-duty trucks often use 250k CAN (ATSP8/9) or J1939 adapter protocols; inspect SCR/DPF codes carefully.",
        ),
        "Eicher / VE Commercial" to IndianMarketProfile(
            brandName = "Eicher / VE Commercial",
            commonCompliance = "India BS6 HCV / LCV",
            typicalSuppliers = "Bosch / Delphi / Volvo Group",
            diagnosticNotes = "Commercial platforms may run 250k CAN; ensure battery supply is 24V-rated adapter safe before plugging in!",
        ),
        "Ford India" to IndianMarketProfile(
            brandName = "Ford India",
            commonCompliance = "India BS4 / BS6 (EcoBoost / TDCi)",
            typicalSuppliers = "Bosch / Continental / Delphi",
            diagnosticNotes = "EcoSport/Endeavour/Figo use standard 11-bit CAN 500k (ATSP6) with rich Mode 01/09 and ABS/BCM UDS coverage (0x760/0x726).",
        ),
        "Fiat / Jeep India" to IndianMarketProfile(
            brandName = "Fiat / Jeep India",
            commonCompliance = "India BS6 / BS6.2 (Multijet / Turbo Petrol)",
            typicalSuppliers = "Magneti Marelli / Bosch",
            diagnosticNotes = "Compass/Meridian/Linea/Punto use CAN 11/500 or 29-bit CAN; newer Jeep platforms employ a Security Gateway (SGW) for writes.",
        ),
        "Citroën India" to IndianMarketProfile(
            brandName = "Citroën India",
            commonCompliance = "India BS6.2 (PureTech / ë-C3 EV)",
            typicalSuppliers = "Bosch / Valeo / Continental",
            diagnosticNotes = "C3/C3 Aircross/Basalt support CAN 11/500 OBD-II; ë-C3 EV exposes minimal emissions PIDs — monitor HV BMS via UDS.",
        ),
    )

    fun lookupIndianProfile(manufacturer: String?): IndianMarketProfile? {
        if (manufacturer.isNullOrBlank()) return null
        val norm = com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(manufacturer).lowercase(java.util.Locale.US)
        return indianProfiles.entries.firstOrNull { (brand, _) ->
            val normBrand = com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(brand).lowercase(java.util.Locale.US)
            norm.contains(normBrand) ||
                normBrand.contains(norm.take(5)) ||
                ("maruti" in norm && "maruti" in normBrand) ||
                ("skoda" in norm && "skoda" in normBrand) ||
                ("citroen" in norm && "citroen" in normBrand)
        }?.value
    }

    fun classifyEcuType(
        fuelTypeLabel: String?,
        milCompressionIgnition: Boolean?,
        ecuName: String?,
        detectedModules: List<String>,
        obdStandardLabel: String?,
    ): EcuTypeClassification {
        val fuel = fuelTypeLabel.orEmpty().lowercase()
        val name = ecuName.orEmpty().lowercase()
        val hasHvModule = detectedModules.any { it.contains("HV", ignoreCase = true) || it.contains("7EA") }
        val std = obdStandardLabel.orEmpty().lowercase()

        return when {
            fuel.contains("electric (ev)") || name.contains("bms") || name.contains("vcu") || name.contains("ev-") ->
                EcuTypeClassification.EV_VCU_BMS
            fuel.contains("hybrid") || hasHvModule || name.contains("hybrid") || name.contains("hcu") ->
                EcuTypeClassification.HYBRID_POWERTRAIN_ECU
            fuel.contains("cng") || fuel.contains("lpg") || fuel.contains("propane") || fuel.contains("bifuel") ->
                EcuTypeClassification.CNG_LPG_BIFUEL_ECM
            fuel.contains("diesel") || milCompressionIgnition == true || name.contains("edc") || name.contains("crdi") ->
                EcuTypeClassification.DIESEL_CRDI_ECM
            fuel.contains("gasoline") || fuel.contains("ethanol") || fuel.contains("methanol") ||
                (milCompressionIgnition == false && (std.contains("obd") || name.contains("ecm"))) ->
                EcuTypeClassification.GASOLINE_EFI_ECM
            else -> EcuTypeClassification.UNKNOWN_GENERIC_ECU
        }
    }

    fun inferVendorFamily(
        calibrationId: String?,
        hardwarePartNumber: String?,
        ecuName: String?,
        manufacturer: String?,
    ): EcuVendorHint {
        val combined = listOfNotNull(calibrationId, hardwarePartNumber, ecuName).joinToString(" ").uppercase()
        return when {
            combined.contains("EDC") || combined.contains("MED") || combined.contains("MG1") ||
                combined.contains("MD1") || combined.contains("ME17") || combined.contains("BOSCH") ||
                combined.contains("0281") || combined.contains("0261") ->
                EcuVendorHint("Bosch", "PATTERN MATCH", "Identified from Bosch calibration/hardware signature.")
            combined.contains("DENSO") || combined.contains("89661") || combined.contains("89663") ->
                EcuVendorHint("Denso", "PATTERN MATCH", "Common Toyota / Lexus / Maruti Suzuki / Subaru supplier.")
            combined.contains("KEIHIN") || combined.contains("37805") || combined.contains("37820") ->
                EcuVendorHint("Keihin", "PATTERN MATCH", "Common Honda / Acura ECM hardware/calibration prefix.")
            combined.contains("KEFICO") || combined.contains("39110") || combined.contains("39120") ->
                EcuVendorHint("Hyundai Kefico", "PATTERN MATCH", "Common Hyundai / Kia India & global ECM supplier.")
            combined.contains("SIMOS") || combined.contains("SIEMENS") || combined.contains("CONTINENTAL") ||
                combined.contains("EMS") || combined.contains("SID") ->
                EcuVendorHint("Continental / Vitesco", "PATTERN MATCH", "Matched Continental/Siemens ECM family signature.")
            combined.contains("MARELLI") || combined.contains("IAW") || combined.contains("MJD") ->
                EcuVendorHint("Magneti Marelli", "PATTERN MATCH", "Common Fiat / Jeep / Maruti DDiS / Tata supplier.")
            combined.contains("DELPHI") || combined.contains("DCM") || combined.contains("APTIV") ->
                EcuVendorHint("Delphi / Aptiv", "PATTERN MATCH", "Common Tata / Renault / GM / commercial diesel supplier.")
            combined.contains("HITACHI") || combined.contains("MEC") ->
                EcuVendorHint("Hitachi Astemo", "PATTERN MATCH", "Common Nissan / Infiniti / Subaru supplier.")
            combined.contains("CUMMINS") || combined.contains("CM2") ->
                EcuVendorHint("Cummins", "PATTERN MATCH", "Heavy-duty / commercial BS6 diesel controller.")
            else -> {
                val indian = lookupIndianProfile(manufacturer)
                if (indian != null) {
                    EcuVendorHint(indian.typicalSuppliers, "OEM TYPICAL", "Typical supplier(s) used by ${indian.brandName}; verify physical ECU label.")
                } else {
                    EcuVendorHint("Unknown / OEM", "UNVERIFIED", "ECU did not expose a recognizable supplier ID string.")
                }
            }
        }
    }

    fun inferComplianceLabel(obdStandardLabel: String?, region: String?, manufacturer: String?): String {
        val std = obdStandardLabel.orEmpty()
        val indian = lookupIndianProfile(manufacturer)
        if (std.contains("IOBD", ignoreCase = true)) return "India BS6 / $std"
        if (region.equals("Asia", ignoreCase = true) || region.equals("India", ignoreCase = true) || indian != null) {
            return if (std.isNotBlank()) "$std · ${indian?.commonCompliance ?: "India/Global OBD"}"
            else indian?.commonCompliance ?: "India BS4/BS6 (Check RC/VIN)"
        }
        return std.ifBlank { "Global OBD-II / EOBD" }
    }
}
