package com.example.openobd.domain.oil

import java.util.Locale

enum class OilFuelType(val label: String, val shortLabel: String) {
    PETROL("Petrol (NA)", "PETROL"),
    DIESEL("Diesel (CRDi / DPF)", "DIESEL"),
    TURBO_PETROL("Turbo Petrol (GDI / TGDI)", "TURBO GDI"),
    HYBRID("Hybrid (HEV)", "HEV"),
    HYBRID_DIESEL("Diesel Hybrid", "D-HYB"),
    PHEV("Plug-in Hybrid (PHEV)", "PHEV"),
    CNG("CNG / Bi-Fuel", "CNG"),
    LPG("LPG / Bi-Fuel", "LPG"),
    E20_FLEX("E20 Ethanol Blend", "E20"),
    E85("Flex-Fuel (E85 / High Ethanol)", "E85"),
    EV("Electric (BEV — No Engine Oil)", "EV");

    val hasEngineOil: Boolean get() = this != EV
    val isCompressionIgnition: Boolean get() = this == DIESEL || this == HYBRID_DIESEL
    val isEthanolBlend: Boolean get() = this == E20_FLEX || this == E85
    val isGaseousBiFuel: Boolean get() = this == CNG || this == LPG
    val isHybridIce: Boolean get() = this == HYBRID || this == PHEV || this == HYBRID_DIESEL
}

enum class OilSpecMatchSource(val badge: String, val description: String) {
    MANUAL_CUSTOM("CUSTOM", "User-entered custom specification"),
    MANUAL_SELECTION("MANUAL", "Manually selected from oil catalog"),
    LIVE_VIN_CARUSPEX("VIN MATCH", "Auto-matched from live ECU VIN via Caruspex"),
    CONNECTED_PROFILE("AUTO MATCH", "Auto-matched from connected vehicle details"),
    ECU_ESTIMATE("ECU ESTIMATE", "Estimated from live ECU fuel, VIN & displacement (not in static catalog)"),
    CATALOG_DEFAULT("DEFAULT", "Default placeholder — connect OBD or pick your car"),
}

/**
 * Research-backed engine oil degradation chemistry, specification requirements,
 * and duty-cycle interval adjustments per fuel & powertrain type.
 */
data class FuelOilScienceProfile(
    val fuelType: OilFuelType,
    val primaryDegradationRisk: String,
    val recommendedSpecSummary: String,
    val severeIntervalFactor: Double,
    val timeLimitDominates: Boolean,
    val visualColorReliable: Boolean,
    val keyCareRules: List<String>,
)

object OilFuelScienceCatalog {
    fun forFuel(fuelType: OilFuelType): FuelOilScienceProfile = when (fuelType) {
        OilFuelType.PETROL -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Thermal oxidation, sludge in short trips & additive depletion",
            recommendedSpecSummary = "API SP / SQ · ILSAC GF-6 / GF-7 (0W-16, 0W-20, or 5W-30 per OEM)",
            severeIntervalFactor = 0.80,
            timeLimitDominates = false,
            visualColorReliable = false,
            keyCareRules = listOf(
                "Port-injected NA petrol burns cleanly with low soot; change by mileage or 12 months, whichever comes first.",
                "Frequent short trips under 10 min prevent boiling off condensation — follow severe-duty schedule.",
                "Dark amber oil color alone does NOT prove failure; modern detergents darken quickly while holding contaminants safely.",
            ),
        )
        OilFuelType.TURBO_PETROL -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "LSPI, turbo-bearing coking, shear thinning & GDI fuel dilution",
            recommendedSpecSummary = "API SP / SQ · ILSAC GF-7 · ACEA C5 (LSPI-safe low-calcium detergent)",
            severeIntervalFactor = 0.75,
            timeLimitDominates = false,
            visualColorReliable = false,
            keyCareRules = listOf(
                "Direct-injection turbos suffer cylinder-wall fuel wash; thin oil loses HTHS film strength faster.",
                "Use LSPI-protected API SP/SQ oil strictly (aged oil LSPI resistance drops over mileage).",
                "Idle 30–60 s after hard highway runs so oil cools turbo bearings and avoids coking.",
                "Check dipstick every 1,500 km for consumption or rising fuel-diluted level.",
            ),
        )
        OilFuelType.DIESEL -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Heavy soot loading, abrasive wear & DPF post-injection fuel dilution",
            recommendedSpecSummary = "ACEA C2 / C3 Low/Mid-SAPS (sulfated ash ≤0.8%) for BS6 / Euro 6 DPF",
            severeIntervalFactor = 0.75,
            timeLimitDominates = false,
            visualColorReliable = false,
            keyCareRules = listOf(
                "Diesel oil turns pitch black within a few hundred km due to suspended soot — black color is normal, NOT a change trigger.",
                "Aborted DPF regenerations dump unburned diesel into the sump, raising oil level & thinning viscosity rapidly.",
                "Mandatory Low/Mid-SAPS (ACEA C2/C3): high-ash oil permanently clogs BS6/Euro 6 DPFs.",
                "Short city trips cap safe diesel interval near 7,500–10,000 km even on long-life labels.",
            ),
        )
        OilFuelType.HYBRID_DIESEL -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "DPF soot/regen fuel dilution combined with hybrid cold-start moisture",
            recommendedSpecSummary = "ACEA C2 / C3 Low-SAPS synthetic",
            severeIntervalFactor = 0.75,
            timeLimitDominates = true,
            visualColorReliable = false,
            keyCareRules = listOf(
                "Diesel ICE cycles off frequently, leaving oil below 90°C and trapping both water and DPF regen fuel.",
                "Always obey the 12-month calendar cap even with low odometer mileage.",
            ),
        )
        OilFuelType.HYBRID -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Frequent cold starts, low oil temp & condensation/fuel dilution",
            recommendedSpecSummary = "API SP / SQ · ILSAC GF-6B / GF-7B (0W-8, 0W-16, or 0W-20 rapid flow)",
            severeIntervalFactor = 0.85,
            timeLimitDominates = true,
            visualColorReliable = false,
            keyCareRules = listOf(
                "ICE shuts off often and fires under load while cool; combustion water accumulates inside the sump.",
                "Take a 20–30 km continuous highway drive weekly to heat oil past 90°C and evaporate moisture.",
                "Change at least once every 12 months even if total km looks low.",
            ),
        )
        OilFuelType.PHEV -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Extended EV-only dormant spells + abrupt cold ICE load & heavy moisture",
            recommendedSpecSummary = "API SP / SQ · ILSAC GF-6B / GF-7B (corrosion-inhibited low viscosity)",
            severeIntervalFactor = 0.80,
            timeLimitDominates = true,
            visualColorReliable = false,
            keyCareRules = listOf(
                "Time beats mileage: even 3,000 km/yr on EV-heavy commuting still ages oil with condensation & acids.",
                "Do NOT wait for 10,000 km — change strictly every 12 months (or 9 mo in humid short-trip use).",
                "Run ICE to full operating temp periodically to prevent milky emulsion under the oil cap.",
            ),
        )
        OilFuelType.CNG -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Dry high-temp combustion causing rapid nitration & TBN depletion",
            recommendedSpecSummary = "API SP / SQ synthetic with strong TBN & thermal/nitration stability",
            severeIntervalFactor = 0.85,
            timeLimitDominates = false,
            visualColorReliable = false,
            keyCareRules = listOf(
                "TRAP: CNG oil stays honey-clear because it produces almost zero soot — do NOT skip changes based on clean color!",
                "Nitration and TBN acid-neutralizer depletion happen invisibly at higher dry-combustion temperatures.",
                "Stick conservatively to 10,000 km / 12 months (shorter in heavy city heat or taxi duty).",
            ),
        )
        OilFuelType.LPG -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Higher dry-flame heat, nitration, oxidation & valve-seat thermal stress",
            recommendedSpecSummary = "API SP / SQ synthetic with high-TBN & oxidation inhibitors",
            severeIntervalFactor = 0.85,
            timeLimitDominates = false,
            visualColorReliable = false,
            keyCareRules = listOf(
                "Like CNG, LPG keeps oil looking deceptively clean — follow km/months strictly, not visual color.",
                "Monitor coolant temperature and spark plugs; hotter LPG burn accelerates additive exhaustion.",
            ),
        )
        OilFuelType.E20_FLEX -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Hygroscopic ethanol moisture uptake, organic acids & short-trip blow-by",
            recommendedSpecSummary = "API SP / SQ full synthetic (shear-stable, corrosion-inhibited)",
            severeIntervalFactor = 0.75,
            timeLimitDominates = false,
            visualColorReliable = false,
            keyCareRules = listOf(
                "BS6 Phase-2 E20 vehicles keep OEM interval on warm trips, but shorten 20–25% for trips under 7 km.",
                "Ethanol absorbs ambient humidity; weekly 20–30 km highway drive boils off sump moisture via PCV.",
                "Keep OEM viscosity (0W-16/0W-20/5W-30) — do NOT thicken oil to compensate for E20.",
            ),
        )
        OilFuelType.E85 -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "Severe ethanol dilution (30–40% more fuel volume), acid corrosion & water",
            recommendedSpecSummary = "API SP / SQ full synthetic with high corrosion & emulsion protection",
            severeIntervalFactor = 0.70,
            timeLimitDominates = true,
            visualColorReliable = false,
            keyCareRules = listOf(
                "High-ethanol fuel (E50–E85) requires ~30% shorter oil-change intervals than pure petrol.",
                "Unburned alcohol does not flash off during short cold trips and corrodes bearings if oil ages.",
                "Watch live Mode 0152 Ethanol % and negative LTFT trims closely.",
            ),
        )
        OilFuelType.EV -> FuelOilScienceProfile(
            fuelType = fuelType,
            primaryDegradationRisk = "No combustion oil! Reduction gear oil experiences shear & wear debris only",
            recommendedSpecSummary = "OEM EV Transaxle / Reduction Gear Fluid (1.0–2.5 L typically) — NO engine oil",
            severeIntervalFactor = 1.0,
            timeLimitDominates = false,
            visualColorReliable = false,
            keyCareRules = listOf(
                "Battery Electric Vehicles (BEVs) have NO engine oil sump, NO oil filter, and NO dipstick.",
                "Service the single-speed reduction gearbox / transaxle fluid roughly every 60,000–120,000 km (check OEM manual).",
                "Monitor HV battery & inverter thermal coolant level and 12V auxiliary battery health instead.",
            ),
        )
    }
}

/**
 * OEM engine oil capacity, viscosity grade, specification, and service interval for a car model.
 * Quantities are expressed in Liters (US Quarts derived as L * 1.0566882).
 */
data class CarOilSpec(
    val id: String,
    val make: String,
    val model: String,
    val years: String,
    val engine: String,
    val fuelType: OilFuelType,
    val capacityWithFilterL: Double,
    val capacityWithoutFilterL: Double,
    val viscosity: String,
    val specStandard: String,
    val normalIntervalKm: Int,
    val normalIntervalMonths: Int,
    val notes: String = "",
    val isEstimated: Boolean = false,
) {
    val displayTitle: String get() = "$make $model ($engine)"
    val capacityWithFilterQt: Double get() = capacityWithFilterL * LITERS_TO_US_QUARTS
    val capacityWithoutFilterQt: Double get() = capacityWithoutFilterL * LITERS_TO_US_QUARTS

    fun formatQuantityWithFilter(): String =
        if (!fuelType.hasEngineOil || capacityWithFilterL <= 0.0) {
            "None (BEV)"
        } else {
            String.format(Locale.US, "%.1f L (%.1f qt)", capacityWithFilterL, capacityWithFilterQt)
        }

    fun formatQuantityWithoutFilter(): String =
        if (!fuelType.hasEngineOil || capacityWithoutFilterL <= 0.0) {
            "Gear Fluid Only"
        } else {
            String.format(Locale.US, "%.1f L (%.1f qt)", capacityWithoutFilterL, capacityWithoutFilterQt)
        }

    companion object {
        const val LITERS_TO_US_QUARTS = 1.0566882
    }
}

/**
 * Reference catalog of engine oil capacities, grades, specs, and intervals across popular
 * Indian, Asian, European, and North American passenger car models (including EV reduction-gear entries).
 * Always verify the exact refill level on the dipstick or electronic oil gauge and confirm against the owner's manual.
 */
object CarOilCapacityCatalog {

    val allModels: List<CarOilSpec> = listOf(
        // --- MARUTI SUZUKI ---
        CarOilSpec("ms-alto-k10", "Maruti Suzuki", "Alto K10", "2022–2025", "1.0L K10C", OilFuelType.PETROL, 2.8, 2.6, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12, "Replace crush washer every drain."),
        CarOilSpec("ms-wagonr-10", "Maruti Suzuki", "WagonR", "2019–2025", "1.0L K10C S-CNG", OilFuelType.CNG, 2.8, 2.6, "0W-20", "API SP / ILSAC GF-6", 10_000, 12, "CNG oil stays clear — never skip interval by color."),
        CarOilSpec("ms-wagonr-12", "Maruti Suzuki", "WagonR", "2019–2025", "1.2L K12N", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-swift-12", "Maruti Suzuki", "Swift", "2018–2024", "1.2L K12M/K12N", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12, "Use OEM Suzuki Ecstar oil filter."),
        CarOilSpec("ms-swift-z12e", "Maruti Suzuki", "Swift", "2024–2025", "1.2L Z12E 3-Cyl", OilFuelType.E20_FLEX, 3.3, 3.1, "0W-16", "API SP / ILSAC GF-6B", 10_000, 12, "BS6 Ph-2 E20 compatible; weekly highway drive helps boil off moisture."),
        CarOilSpec("ms-baleno-12", "Maruti Suzuki", "Baleno", "2015–2025", "1.2L K12M/K12N", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-dzire-12", "Maruti Suzuki", "Dzire", "2017–2025", "1.2L K12 / Z12E", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-dzire-cng", "Maruti Suzuki", "Dzire / Baleno", "2022–2025", "1.2L K12 / Z12E S-CNG", OilFuelType.CNG, 3.3, 3.1, "0W-20", "API SP / ILSAC GF-6", 10_000, 12, "Keep 10k/12mo despite clean-looking oil."),
        CarOilSpec("ms-brezza-15", "Maruti Suzuki", "Brezza", "2020–2025", "1.5L K15B/K15C", OilFuelType.PETROL, 3.7, 3.5, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-ertiga-15", "Maruti Suzuki", "Ertiga / XL6", "2018–2025", "1.5L K15B/K15C", OilFuelType.PETROL, 3.7, 3.5, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-ertiga-cng", "Maruti Suzuki", "Ertiga / XL6", "2019–2025", "1.5L K15 S-CNG", OilFuelType.CNG, 3.7, 3.5, "0W-20", "API SP / ILSAC GF-6", 10_000, 12, "Heavy fleet/taxi duty: shorten to 7,500 km."),
        CarOilSpec("ms-ciaz-15", "Maruti Suzuki", "Ciaz", "2018–2025", "1.5L K15B", OilFuelType.PETROL, 3.7, 3.5, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-grand-vitara-h", "Maruti Suzuki", "Grand Vitara", "2022–2025", "1.5L Strong Hybrid", OilFuelType.HYBRID, 3.6, 3.3, "0W-16", "API SP / ILSAC GF-6B", 10_000, 12, "Frequent cold starts make moisture check important."),
        CarOilSpec("ms-fronx-10t", "Maruti Suzuki", "Fronx", "2023–2025", "1.0L BoosterJet Turbo", OilFuelType.TURBO_PETROL, 3.1, 2.9, "0W-20 / 5W-30", "API SP", 10_000, 12, "Idle 30–60s after highway run to protect turbo."),
        CarOilSpec("ms-jimny-15", "Maruti Suzuki", "Jimny", "2023–2025", "1.5L K15B", OilFuelType.PETROL, 3.9, 3.7, "0W-20 / 5W-30", "API SP / ILSAC GF-6", 10_000, 12, "Shorten to 7,500 km for off-road or dusty use."),

        // --- HYUNDAI ---
        CarOilSpec("hy-i10-nios", "Hyundai", "Grand i10 Nios", "2019–2025", "1.2L Kappa", OilFuelType.PETROL, 3.5, 3.2, "0W-20 / 5W-30", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hy-i10-cng", "Hyundai", "Grand i10 Nios / Aura", "2020–2025", "1.2L Kappa Hy-CNG", OilFuelType.CNG, 3.5, 3.2, "0W-20 / 5W-30", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hy-i20-12", "Hyundai", "i20", "2020–2025", "1.2L Kappa", OilFuelType.PETROL, 3.5, 3.2, "0W-20 / 5W-30", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hy-i20-10t", "Hyundai", "i20 N Line / Turbo", "2020–2025", "1.0L T-GDi", OilFuelType.TURBO_PETROL, 3.6, 3.3, "0W-20", "API SP / ACEA C5", 10_000, 12, "Use LSPI-safe API SP oil for GDI turbo protection."),
        CarOilSpec("hy-venue-15d", "Hyundai", "Venue", "2020–2025", "1.5L U2 CRDi", OilFuelType.DIESEL, 4.8, 4.5, "0W-30 / 5W-30", "ACEA C2 / C3 Low-SAPS", 10_000, 12, "Low-SAPS oil required for BS6 DPF."),
        CarOilSpec("hy-creta-15p", "Hyundai", "Creta", "2020–2025", "1.5L Smartstream MPi", OilFuelType.PETROL, 3.8, 3.5, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hy-creta-15t", "Hyundai", "Creta", "2024–2025", "1.5L T-GDi", OilFuelType.TURBO_PETROL, 4.2, 3.9, "0W-20", "API SP / ACEA C5", 10_000, 12, "Check oil level every 1,500 km on turbo engines."),
        CarOilSpec("hy-creta-15d", "Hyundai", "Creta", "2020–2025", "1.5L U2 CRDi", OilFuelType.DIESEL, 4.8, 4.5, "0W-30 / 5W-30", "ACEA C2 / C3 Low-SAPS", 10_000, 12, "Low-SAPS required to prevent DPF ash build-up."),
        CarOilSpec("hy-verna-15t", "Hyundai", "Verna", "2023–2025", "1.5L T-GDi", OilFuelType.TURBO_PETROL, 4.2, 3.9, "0W-20", "API SP / ACEA C5", 10_000, 12),
        CarOilSpec("hy-alcazar-15d", "Hyundai", "Alcazar", "2021–2025", "1.5L U2 CRDi", OilFuelType.DIESEL, 4.8, 4.5, "0W-30 / 5W-30", "ACEA C2 / C3 Low-SAPS", 10_000, 12),
        CarOilSpec("hy-tucson-20d", "Hyundai", "Tucson", "2022–2025", "2.0L R CRDi", OilFuelType.DIESEL, 6.2, 5.8, "0W-30 / 5W-30", "ACEA C2 / C3", 10_000, 12),
        CarOilSpec("hy-elantra-20", "Hyundai", "Elantra", "2021–2025", "2.0L Smartstream", OilFuelType.PETROL, 4.2, 3.9, "0W-20", "API SP / ILSAC GF-6", 12_000, 12),
        CarOilSpec("hy-sonata-25", "Hyundai", "Sonata", "2020–2025", "2.5L Smartstream", OilFuelType.PETROL, 5.8, 5.4, "0W-20", "API SP / ILSAC GF-6", 12_000, 12),
        CarOilSpec("hy-ioniq5-ev", "Hyundai", "Ioniq 5 / Kona EV", "2022–2025", "BEV Single-Speed Reducer", OilFuelType.EV, 0.0, 0.0, "ATF/EV Gear Oil (~1.0–1.5 L)", "OEM EV Reduction Fluid", 90_000, 72, "No engine oil — check coolant & 12V battery."),

        // --- TATA MOTORS ---
        CarOilSpec("tt-tiago-12", "Tata", "Tiago / Tigor", "2018–2025", "1.2L Revotron", OilFuelType.PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SN+ / SP", 10_000, 12, "Wait 5 min after shutdown before dipstick check."),
        CarOilSpec("tt-tiago-cng", "Tata", "Tiago / Punch / Altroz", "2022–2025", "1.2L iCNG Bi-Fuel", OilFuelType.CNG, 3.2, 3.0, "0W-20 / 5W-30", "API SP", 10_000, 12, "High-TBN synthetic protects against dry CNG nitration."),
        CarOilSpec("tt-punch-12", "Tata", "Punch", "2021–2025", "1.2L Revotron", OilFuelType.PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("tt-altroz-12", "Tata", "Altroz", "2020–2025", "1.2L Revotron / i-Turbo", OilFuelType.PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("tt-altroz-15d", "Tata", "Altroz", "2020–2025", "1.5L Revotorq", OilFuelType.DIESEL, 4.0, 3.7, "5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("tt-nexon-12t", "Tata", "Nexon", "2020–2025", "1.2L Revotron Turbo", OilFuelType.TURBO_PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SP", 10_000, 12, "Severe city traffic: change every 7,500 km."),
        CarOilSpec("tt-nexon-15d", "Tata", "Nexon", "2020–2025", "1.5L Revotorq", OilFuelType.DIESEL, 4.0, 3.7, "5W-30", "ACEA C3 Low-SAPS", 10_000, 12, "Use DPF-compatible ACEA C3 oil."),
        CarOilSpec("tt-nexon-ev", "Tata", "Nexon EV / Tiago EV / Punch EV", "2020–2025", "Ziptron / acti.ev BEV", OilFuelType.EV, 0.0, 0.0, "EV Transaxle Fluid (~1.1 L)", "OEM EV Gear Oil", 60_000, 48, "No engine oil — check battery coolant & brake fluid."),
        CarOilSpec("tt-harrier-20d", "Tata", "Harrier", "2019–2025", "2.0L Kryotec", OilFuelType.DIESEL, 5.2, 4.8, "0W-30 / 5W-30", "ACEA C2 / C3", 15_000, 12, "Recommended 10,000 km interval in Indian city heat."),
        CarOilSpec("tt-safari-20d", "Tata", "Safari", "2021–2025", "2.0L Kryotec", OilFuelType.DIESEL, 5.2, 4.8, "0W-30 / 5W-30", "ACEA C2 / C3", 15_000, 12),

        // --- MAHINDRA ---
        CarOilSpec("mh-bolero-15d", "Mahindra", "Bolero / Neo", "2020–2025", "1.5L mHawk", OilFuelType.DIESEL, 5.5, 5.0, "5W-30 / 15W-40", "API CI-4+ / ACEA C3", 10_000, 12),
        CarOilSpec("mh-scorpio-c", "Mahindra", "Scorpio Classic", "2022–2025", "2.2L mHawk", OilFuelType.DIESEL, 6.0, 5.5, "5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("mh-scorpion-20t", "Mahindra", "Scorpio-N", "2022–2025", "2.0L mStallion Turbo", OilFuelType.TURBO_PETROL, 5.5, 5.1, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("mh-scorpion-22d", "Mahindra", "Scorpio-N", "2022–2025", "2.2L mHawk", OilFuelType.DIESEL, 6.0, 5.5, "0W-30 / 5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("mh-xuv3xo-12t", "Mahindra", "XUV300 / XUV 3XO", "2019–2025", "1.2L Turbo / TGDi", OilFuelType.TURBO_PETROL, 3.8, 3.5, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("mh-xuv3xo-15d", "Mahindra", "XUV300 / XUV 3XO", "2019–2025", "1.5L Diesel", OilFuelType.DIESEL, 5.3, 4.9, "0W-30 / 5W-30", "ACEA C2 / C3", 10_000, 12),
        CarOilSpec("mh-xuv400-ev", "Mahindra", "XUV400 EV", "2023–2025", "BEV Reduction Gear", OilFuelType.EV, 0.0, 0.0, "OEM EV Gear Oil (~1.0 L)", "OEM EV Transaxle", 60_000, 48, "No engine oil — inspect thermal coolant."),
        CarOilSpec("mh-xuv700-20t", "Mahindra", "XUV700", "2021–2025", "2.0L mStallion TGDi", OilFuelType.TURBO_PETROL, 5.5, 5.1, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("mh-xuv700-22d", "Mahindra", "XUV700", "2021–2025", "2.2L mHawk", OilFuelType.DIESEL, 6.0, 5.5, "0W-30 / 5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("mh-thar-22d", "Mahindra", "Thar", "2020–2025", "2.2L mHawk", OilFuelType.DIESEL, 6.0, 5.5, "5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("mh-thar-20t", "Mahindra", "Thar", "2020–2025", "2.0L mStallion Turbo", OilFuelType.TURBO_PETROL, 5.5, 5.1, "0W-20 / 5W-30", "API SP", 10_000, 12),

        // --- KIA ---
        CarOilSpec("ki-sonet-12", "Kia", "Sonet", "2020–2025", "1.2L Smartstream", OilFuelType.PETROL, 3.5, 3.2, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ki-sonet-10t", "Kia", "Sonet", "2020–2025", "1.0L T-GDi", OilFuelType.TURBO_PETROL, 3.6, 3.3, "0W-20", "API SP / ACEA C5", 10_000, 12),
        CarOilSpec("ki-seltos-15p", "Kia", "Seltos", "2019–2025", "1.5L Smartstream", OilFuelType.PETROL, 3.8, 3.5, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ki-seltos-15d", "Kia", "Seltos", "2019–2025", "1.5L CRDi VGT", OilFuelType.DIESEL, 4.8, 4.5, "0W-30 / 5W-30", "ACEA C2 / C3 Low-SAPS", 10_000, 12),
        CarOilSpec("ki-carens-15t", "Kia", "Carens", "2023–2025", "1.5L T-GDi", OilFuelType.TURBO_PETROL, 4.2, 3.9, "0W-20", "API SP / ACEA C5", 10_000, 12),
        CarOilSpec("ki-carnival-22d", "Kia", "Carnival", "2020–2025", "2.2L Smartstream D", OilFuelType.DIESEL, 5.6, 5.2, "0W-30 / 5W-30", "ACEA C2 / C3", 10_000, 12),
        CarOilSpec("ki-sportage-25", "Kia", "Sportage", "2022–2025", "2.5L Smartstream", OilFuelType.PETROL, 5.8, 5.4, "0W-20", "API SP / ILSAC GF-6", 12_000, 12),
        CarOilSpec("ki-ev6-ev", "Kia", "EV6", "2022–2025", "BEV E-GMP Reducer", OilFuelType.EV, 0.0, 0.0, "OEM EV Gear Oil (~1.0–2.0 L)", "OEM E-GMP Fluid", 90_000, 72, "No engine oil — inspect EV coolant."),

        // --- HONDA ---
        CarOilSpec("hn-amaze-12", "Honda", "Amaze", "2018–2025", "1.2L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-jazz-12", "Honda", "Jazz / Fit", "2015–2024", "1.2L / 1.5L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-city-15", "Honda", "City", "2014–2025", "1.5L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12, "VTEC solenoids depend on clean oil & full level."),
        CarOilSpec("hn-city-15d", "Honda", "City / Amaze / WR-V", "2014–2023", "1.5L i-DTEC", OilFuelType.DIESEL, 4.1, 3.8, "0W-20 / 5W-30", "ACEA C2 / C3 Low-SAPS", 10_000, 12, "i-DTEC requires genuine Honda low-ash synthetic."),
        CarOilSpec("hn-city-ehev", "Honda", "City e:HEV", "2022–2025", "1.5L Atkinson Hybrid", OilFuelType.HYBRID, 3.5, 3.3, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-elevate-15", "Honda", "Elevate", "2023–2025", "1.5L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-civic-15t", "Honda", "Civic", "2016–2025", "1.5L VTEC Turbo", OilFuelType.TURBO_PETROL, 3.5, 3.2, "0W-20", "API SP / ILSAC GF-6", 8_000, 12, "Watch for fuel dilution in short cold trips."),
        CarOilSpec("hn-civic-20", "Honda", "Civic", "2016–2025", "2.0L i-VTEC", OilFuelType.PETROL, 4.2, 4.0, "0W-20", "API SP / ILSAC GF-6", 12_000, 12),
        CarOilSpec("hn-accord-v6-03", "Honda", "Accord", "2003–2007", "3.0L V6 J30A", OilFuelType.PETROL, 4.3, 4.0, "5W-20", "API SM / SN / SP", 8_000, 12, "V6 SOHC VTEC — verify exact level on dipstick."),
        CarOilSpec("hn-accord-24-03", "Honda", "Accord", "2003–2007", "2.4L K24A", OilFuelType.PETROL, 4.2, 4.0, "5W-20", "API SM / SN / SP", 8_000, 12, "K24 timing chain tensioner relies on clean oil & full level."),
        CarOilSpec("hn-accord-15t", "Honda", "Accord", "2018–2025", "1.5L VTEC Turbo", OilFuelType.TURBO_PETROL, 3.5, 3.2, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-crv-15t", "Honda", "CR-V", "2017–2025", "1.5L VTEC Turbo", OilFuelType.TURBO_PETROL, 3.5, 3.2, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),

        // --- TOYOTA ---
        CarOilSpec("ty-glanza-12", "Toyota", "Glanza", "2019–2025", "1.2L K12N", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ty-hyryder-h", "Toyota", "Urban Cruiser Hyryder", "2022–2025", "1.5L Strong Hybrid", OilFuelType.HYBRID, 3.6, 3.3, "0W-16", "API SP / ILSAC GF-6B", 10_000, 12),
        CarOilSpec("ty-innova-crysta", "Toyota", "Innova Crysta", "2016–2025", "2.4L 2GD-FTV", OilFuelType.DIESEL, 7.5, 7.0, "0W-30 / 5W-30", "ACEA C2 / API CF-4", 10_000, 12, "Large sump protects heavy highway loads."),
        CarOilSpec("ty-innova-hycross", "Toyota", "Innova Hycross", "2023–2025", "2.0L M20A Hybrid", OilFuelType.HYBRID, 4.3, 4.0, "0W-16", "API SP / ILSAC GF-6B", 10_000, 12),
        CarOilSpec("ty-fortuner-28d", "Toyota", "Fortuner / Hilux", "2016–2025", "2.8L 1GD-FTV", OilFuelType.DIESEL, 7.5, 7.0, "0W-30 / 5W-30", "ACEA C2 / C3 Low-SAPS", 10_000, 12, "Shorten to 7,500 km for heavy towing."),
        CarOilSpec("ty-fortuner-27p", "Toyota", "Fortuner", "2016–2025", "2.7L 2TR-FE", OilFuelType.PETROL, 5.6, 5.3, "0W-20 / 5W-30", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ty-corolla-18h", "Toyota", "Corolla", "2019–2025", "1.8L Hybrid", OilFuelType.HYBRID, 4.2, 3.9, "0W-16", "API SP / ILSAC GF-6B", 12_000, 12),
        CarOilSpec("ty-camry-25h", "Toyota", "Camry", "2018–2025", "2.5L A25A Hybrid", OilFuelType.HYBRID, 4.5, 4.2, "0W-16", "API SP / ILSAC GF-6B", 12_000, 12),
        CarOilSpec("ty-rav4-phev", "Toyota", "RAV4 Prime / Prius Prime", "2021–2025", "2.5L / 2.0L PHEV", OilFuelType.PHEV, 4.5, 4.2, "0W-16", "API SP / ILSAC GF-6B", 10_000, 12, "Change annually even with mostly EV driving."),
        CarOilSpec("ty-rav4-25", "Toyota", "RAV4", "2019–2025", "2.5L A25A / Hybrid", OilFuelType.HYBRID, 4.5, 4.2, "0W-16", "API SP / ILSAC GF-6B", 12_000, 12),

        // --- VOLKSWAGEN ---
        CarOilSpec("vw-polo-10t", "Volkswagen", "Polo / Vento", "2020–2023", "1.0L TSI", OilFuelType.TURBO_PETROL, 4.0, 3.7, "0W-20 / 5W-40", "VW 508.00 / 502.00", 15_000, 12, "Check exact VW oil norm sticker under hood."),
        CarOilSpec("vw-virtus-10t", "Volkswagen", "Virtus / Taigun", "2022–2025", "1.0L TSI", OilFuelType.TURBO_PETROL, 4.0, 3.7, "0W-20", "VW 508.00/509.00", 15_000, 12, "Recommend 10,000 km in hot dusty traffic."),
        CarOilSpec("vw-virtus-15t", "Volkswagen", "Virtus / Taigun GT", "2022–2025", "1.5L TSI EVO", OilFuelType.TURBO_PETROL, 4.3, 4.0, "0W-20", "VW 508.00/509.00", 15_000, 12),
        CarOilSpec("vw-tiguan-20t", "Volkswagen", "Tiguan", "2021–2025", "2.0L TSI EA888", OilFuelType.TURBO_PETROL, 5.7, 5.3, "0W-20 / 5W-30", "VW 508.00 / 504.00", 15_000, 12),
        CarOilSpec("vw-golf-15t", "Volkswagen", "Golf / Jetta", "2019–2025", "1.4L / 1.5L TSI", OilFuelType.TURBO_PETROL, 4.3, 4.0, "0W-20", "VW 508.00", 15_000, 12),

        // --- SKODA ---
        CarOilSpec("sk-slavia-10t", "Skoda", "Slavia / Kushaq", "2021–2025", "1.0L TSI", OilFuelType.TURBO_PETROL, 4.0, 3.7, "0W-20", "VW 508.00/509.00", 15_000, 12),
        CarOilSpec("sk-slavia-15t", "Skoda", "Slavia / Kushaq", "2021–2025", "1.5L TSI EVO", OilFuelType.TURBO_PETROL, 4.3, 4.0, "0W-20", "VW 508.00/509.00", 15_000, 12),
        CarOilSpec("sk-octavia-20t", "Skoda", "Octavia / Superb", "2020–2025", "2.0L TSI EA888", OilFuelType.TURBO_PETROL, 5.7, 5.3, "0W-20 / 5W-30", "VW 508.00 / 504.00", 15_000, 12),
        CarOilSpec("sk-kodiaq-20t", "Skoda", "Kodiaq", "2022–2025", "2.0L TSI", OilFuelType.TURBO_PETROL, 5.7, 5.3, "0W-20 / 5W-30", "VW 508.00 / 504.00", 15_000, 12),

        // --- RENAULT / NISSAN / MG ---
        CarOilSpec("rn-kwid-10", "Renault", "Kwid / Triber", "2019–2025", "1.0L BR10", OilFuelType.PETROL, 3.0, 2.8, "5W-30", "API SN+ / SP", 10_000, 12),
        CarOilSpec("rn-kiger-10t", "Renault", "Kiger", "2021–2025", "1.0L Turbo", OilFuelType.TURBO_PETROL, 3.8, 3.5, "5W-30", "RN0710 / API SP", 10_000, 12),
        CarOilSpec("ns-magnite-10", "Nissan", "Magnite", "2020–2025", "1.0L NA / Turbo", OilFuelType.PETROL, 3.0, 2.8, "5W-30 / 0W-20", "API SP", 10_000, 12, "Turbo variant requires ~3.8 L with filter."),
        CarOilSpec("ns-altima-25", "Nissan", "Altima / Rogue", "2019–2025", "2.5L PR25DD", OilFuelType.PETROL, 5.1, 4.8, "0W-20", "API SP / ILSAC GF-6", 12_000, 12),
        CarOilSpec("ns-leaf-ev", "Nissan", "Leaf", "2018–2025", "BEV Reduction Gear", OilFuelType.EV, 0.0, 0.0, "Nissan Matic S (~1.0 L)", "OEM EV Reducer Fluid", 60_000, 60, "No engine oil — check brake fluid & coolant."),
        CarOilSpec("mg-hector-15t", "MG", "Hector", "2019–2025", "1.5L Turbo", OilFuelType.TURBO_PETROL, 4.0, 3.7, "5W-30 / 0W-20", "API SP / ACEA C5", 10_000, 12),
        CarOilSpec("mg-hector-20d", "MG", "Hector", "2019–2025", "2.0L Multijet II", OilFuelType.DIESEL, 5.2, 4.8, "0W-30 / 5W-30", "ACEA C2 / C3", 15_000, 12),
        CarOilSpec("mg-zsev-ev", "MG", "ZS EV / Comet EV", "2021–2025", "BEV Reduction Gear", OilFuelType.EV, 0.0, 0.0, "OEM EV Gear Oil (~1.0–1.2 L)", "OEM EV Transaxle", 60_000, 48, "No engine oil — monitor HV coolant."),
        CarOilSpec("mg-gloster-20d", "MG", "Gloster", "2020–2025", "2.0L Bi-Turbo D", OilFuelType.DIESEL, 5.6, 5.2, "5W-30", "ACEA C3 Low-SAPS", 15_000, 12),

        // --- FORD / CHEVROLET / JEEP / TESLA ---
        CarOilSpec("fd-ecosport-15p", "Ford", "EcoSport", "2018–2021", "1.5L Dragon", OilFuelType.PETROL, 4.1, 3.8, "5W-20", "WSS-M2C948-B", 10_000, 12),
        CarOilSpec("fd-ecosport-15d", "Ford", "EcoSport", "2013–2021", "1.5L TDCi", OilFuelType.DIESEL, 3.9, 3.6, "5W-20 / 5W-30", "WSS-M2C913-D", 10_000, 12),
        CarOilSpec("fd-endeavour-20d", "Ford", "Endeavour / Everest", "2020–2025", "2.0L EcoBlue", OilFuelType.DIESEL, 6.5, 6.0, "0W-30", "WSS-M2C950-A", 10_000, 12),
        CarOilSpec("fd-f150-35", "Ford", "F-150", "2018–2025", "3.5L EcoBoost", OilFuelType.TURBO_PETROL, 5.7, 5.2, "5W-30", "WSS-M2C961-A1 / API SP", 12_000, 12),
        CarOilSpec("fd-f150-50-ffv", "Ford", "F-150 Flex-Fuel", "2018–2025", "5.0L Coyote E85", OilFuelType.E85, 8.3, 7.8, "5W-30", "WSS-M2C961-A1 / API SP", 9_000, 12, "Running E85 shortens interval by ~30%."),
        CarOilSpec("fd-mustang-50", "Ford", "Mustang GT", "2018–2025", "5.0L Coyote V8", OilFuelType.PETROL, 9.5, 9.0, "5W-30", "WSS-M2C961-A1", 12_000, 12),
        CarOilSpec("ch-cruze-20d", "Chevrolet", "Cruze", "2012–2019", "2.0L VCDi", OilFuelType.DIESEL, 5.6, 5.2, "5W-30", "GM dexos2", 10_000, 12),
        CarOilSpec("ch-silverado-53", "Chevrolet", "Silverado 1500", "2019–2025", "5.3L EcoTec3 V8", OilFuelType.PETROL, 7.6, 7.1, "0W-20", "dexos1 Gen 3", 12_000, 12),
        CarOilSpec("jp-compass-20d", "Jeep", "Compass / Meridian", "2017–2025", "2.0L Multijet II", OilFuelType.DIESEL, 5.2, 4.8, "0W-30", "ACEA C2 / Fiat 9.55535-DS1", 15_000, 12),
        CarOilSpec("jp-compass-14t", "Jeep", "Compass", "2017–2023", "1.4L MultiAir Turbo", OilFuelType.TURBO_PETROL, 3.8, 3.5, "0W-30 / 5W-40", "ACEA C3 / Fiat 9.55535-S2", 15_000, 12),
        CarOilSpec("jp-wrangler-20t", "Jeep", "Wrangler", "2018–2025", "2.0L Turbo", OilFuelType.TURBO_PETROL, 4.7, 4.4, "5W-30", "MS-13340 / API SP", 12_000, 12),
        CarOilSpec("ts-model3y-ev", "Tesla", "Model 3 / Model Y", "2018–2025", "BEV Drive Unit", OilFuelType.EV, 0.0, 0.0, "Tesla EDF / ATF (~1.9–2.6 L)", "OEM Drive Unit Oil", 100_000, 96, "No engine oil — check cabin filter & coolant."),

        // --- BMW / MERCEDES / AUDI ---
        CarOilSpec("bmw-3-b48", "BMW", "3 Series / X1 / X3", "2019–2025", "2.0L B48 Turbo", OilFuelType.TURBO_PETROL, 5.25, 4.9, "0W-20 / 0W-30", "BMW LL-17 FE+ / LL-04", 15_000, 12, "No dipstick — verify via iDrive oil menu."),
        CarOilSpec("bmw-3-b47", "BMW", "3 / 5 Series / X1", "2019–2025", "2.0L B47 Diesel", OilFuelType.DIESEL, 5.2, 4.8, "0W-30 / 5W-30", "BMW LL-04 Low-SAPS", 15_000, 12),
        CarOilSpec("bmw-b58", "BMW", "340i / X5 / 540i", "2019–2025", "3.0L B58 I6 Turbo", OilFuelType.TURBO_PETROL, 6.5, 6.1, "0W-20 / 0W-30", "BMW LL-17 FE+ / LL-04", 15_000, 12),
        CarOilSpec("mb-c-m254", "Mercedes-Benz", "C / E / GLC", "2021–2025", "2.0L M254 Turbo", OilFuelType.TURBO_PETROL, 6.0, 5.5, "0W-20 / 5W-30", "MB-Approval 229.71 / 229.51", 15_000, 12, "Check oil via steering wheel service menu."),
        CarOilSpec("mb-e-om654", "Mercedes-Benz", "C / E / GLC", "2018–2025", "2.0L OM654 Diesel", OilFuelType.DIESEL, 6.0, 5.6, "5W-30 / 0W-30", "MB-Approval 229.52", 15_000, 12),
        CarOilSpec("au-a4-20t", "Audi", "A4 / A6 / Q3 / Q5", "2018–2025", "2.0L TFSI EA888", OilFuelType.TURBO_PETROL, 5.2, 4.8, "0W-20", "VW 508.00/509.00", 15_000, 12),
        CarOilSpec("au-q7-30t", "Audi", "Q7 / A8", "2019–2025", "3.0L TFSI V6", OilFuelType.TURBO_PETROL, 7.2, 6.8, "0W-20", "VW 508.00/509.00", 15_000, 12),

        // --- MAZDA / SUBARU ---
        CarOilSpec("mz-cx5-25", "Mazda", "Mazda3 / CX-5", "2018–2025", "2.5L Skyactiv-G", OilFuelType.PETROL, 4.5, 4.2, "0W-20", "API SP / ILSAC GF-6", 12_000, 12),
        CarOilSpec("mz-cx5-25t", "Mazda", "CX-5 / CX-50 Turbo", "2019–2025", "2.5L Skyactiv-G Turbo", OilFuelType.TURBO_PETROL, 4.8, 4.5, "5W-30", "API SP / ILSAC GF-6", 8_000, 12),
        CarOilSpec("sb-forester-25", "Subaru", "Forester / Outback", "2019–2025", "2.5L FB25 Boxer", OilFuelType.PETROL, 4.2, 3.9, "0W-20", "API SP / ILSAC GF-6", 10_000, 12, "Check Boxer oil level on flat ground."),
    )

    val makes: List<String> by lazy {
        allModels.map { it.make }.distinct().sorted()
    }

    fun findById(id: String): CarOilSpec? = allModels.firstOrNull { it.id == id }

    fun search(query: String, makeFilter: String? = null, fuelFilter: OilFuelType? = null): List<CarOilSpec> {
        val q = query.trim().lowercase(Locale.US)
        return allModels.filter { spec ->
            val makeOk = makeFilter.isNullOrBlank() || spec.make.equals(makeFilter, ignoreCase = true)
            if (!makeOk) return@filter false
            val fuelOk = fuelFilter == null || spec.fuelType == fuelFilter
            if (!fuelOk) return@filter false
            if (q.isEmpty()) return@filter true
            spec.make.lowercase(Locale.US).contains(q) ||
                spec.model.lowercase(Locale.US).contains(q) ||
                spec.engine.lowercase(Locale.US).contains(q) ||
                spec.fuelType.label.lowercase(Locale.US).contains(q) ||
                spec.viscosity.lowercase(Locale.US).contains(q)
        }
    }

    /** Finds the best catalog oil spec matching a connected vehicle's make/model/engine/fuel/year (null if unmatched). */
    fun findMatchForVehicle(
        make: String,
        model: String,
        engine: String = "",
        fuelTypeHint: OilFuelType? = null,
        year: String = "",
    ): CarOilSpec? {
        val mk = normalizeForMatch(make)
        val md = normalizeForMatch(model)
        val eng = normalizeForMatch(engine)
        val yr = year.trim().toIntOrNull()
        if (mk.isBlank() && md.isBlank()) return null

        val scored = allModels.mapNotNull { spec ->
            if (yr != null && !matchesYearSpan(spec.years, yr)) return@mapNotNull null
            val smk = normalizeForMatch(spec.make)
            val smd = normalizeForMatch(spec.model)
            val seng = normalizeForMatch(spec.engine)
            val makeOk = mk.isNotBlank() && (smk.contains(mk) || mk.contains(smk.substringBefore(' ')))
            val modelToken = md.substringBefore(' ')
            val modelOk = md.isNotBlank() && (
                smd.contains(md) ||
                    md.contains(smd.substringBefore(' ')) ||
                    (modelToken.length >= 3 && smd.contains(modelToken))
                )
            if (mk.isNotBlank() && !makeOk) return@mapNotNull null
            if (!makeOk && !modelOk) return@mapNotNull null

            var score = 0
            if (makeOk) score += 12
            if (modelOk) score += 24
            if (md.isNotBlank() && smd == md) score += 6
            if (eng.isNotBlank()) {
                val disp = Regex("""\d\.\d""").find(eng)?.value
                val specDisp = Regex("""\d\.\d""").find(seng)?.value
                if (disp != null && specDisp == disp) score += 12
                else if (seng.contains(eng.take(4))) score += 8
            }
            if (fuelTypeHint != null) {
                when {
                    spec.fuelType == fuelTypeHint -> score += 16
                    fuelTypeHint == OilFuelType.E20_FLEX && spec.fuelType == OilFuelType.PETROL -> score += 10
                    fuelTypeHint.hasEngineOil != spec.fuelType.hasEngineOil -> score -= 40
                    fuelTypeHint.isCompressionIgnition != spec.fuelType.isCompressionIgnition -> score -= 25
                }
            }
            if (yr != null) score += 4
            spec to score
        }.maxByOrNull { it.second }
        return scored?.takeIf { it.second >= 30 }?.first
    }

    /**
     * Generates an honest estimated oil spec when a connected OBD vehicle is NOT in the static catalog.
     * Prevents mislabeling e.g. a connected 2003 Honda Accord V6 or EV as "Maruti Suzuki Swift 1.2L".
     */
    fun buildEstimatedSpec(
        make: String,
        model: String,
        year: String,
        engineHint: String,
        fuelType: OilFuelType,
        displacementLiters: Double? = null,
    ): CarOilSpec {
        val cleanMake = make.trim().ifBlank { "Connected" }
        val cleanModel = model.trim().ifBlank { "Vehicle" }
        val cleanYear = year.trim().ifBlank { "Detected" }
        val disp = displacementLiters ?: Regex("""(\d\.\d)\s*l""", RegexOption.IGNORE_CASE)
            .find(engineHint)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val engLabel = engineHint.trim().ifBlank {
            if (!fuelType.hasEngineOil) "BEV Drive Unit"
            else if (disp != null) String.format(Locale.US, "%.1fL %s", disp, fuelType.shortLabel)
            else fuelType.label
        }

        if (!fuelType.hasEngineOil) {
            return CarOilSpec(
                id = "est-ev",
                make = cleanMake,
                model = cleanModel,
                years = cleanYear,
                engine = engLabel,
                fuelType = OilFuelType.EV,
                capacityWithFilterL = 0.0,
                capacityWithoutFilterL = 0.0,
                viscosity = "EV Gear Oil (~1.0–2.5 L)",
                specStandard = "OEM EV Transaxle Fluid",
                normalIntervalKm = 80_000,
                normalIntervalMonths = 60,
                notes = "Estimated EV spec — no engine oil sump. Confirm reduction-gear fluid in owner's manual.",
                isEstimated = true,
            )
        }

        val estCapL = when {
            disp == null -> if (fuelType.isCompressionIgnition) 5.2 else 4.0
            disp <= 1.0 -> 3.0
            disp <= 1.3 -> if (fuelType.isCompressionIgnition) 4.0 else 3.4
            disp <= 1.6 -> if (fuelType.isCompressionIgnition) 4.8 else 3.8
            disp <= 2.1 -> if (fuelType.isCompressionIgnition) 5.6 else 4.5
            disp <= 2.6 -> if (fuelType.isCompressionIgnition) 6.5 else 4.8
            disp <= 3.2 -> if (fuelType.isCompressionIgnition) 7.0 else 5.2
            else -> if (fuelType.isCompressionIgnition) 8.5 else 6.8
        }
        val (visc, std, baseKm) = when (fuelType) {
            OilFuelType.DIESEL, OilFuelType.HYBRID_DIESEL -> Triple("0W-30 / 5W-30", "ACEA C2 / C3 Low-SAPS", 10_000)
            OilFuelType.TURBO_PETROL -> Triple("0W-20 / 5W-30", "API SP / SQ · ACEA C5", 10_000)
            OilFuelType.HYBRID, OilFuelType.PHEV -> Triple("0W-16 / 0W-20", "API SP / SQ · ILSAC GF-6B/7B", 10_000)
            OilFuelType.E85 -> Triple("0W-20 / 5W-30", "API SP / SQ (Corrosion-Inhibited)", 7_500)
            OilFuelType.CNG, OilFuelType.LPG -> Triple("0W-20 / 5W-30", "API SP / SQ (High-TBN Synthetic)", 10_000)
            OilFuelType.E20_FLEX -> Triple("0W-20 / 5W-30", "API SP / SQ · ILSAC GF-6/7", 10_000)
            else -> Triple("0W-20 / 5W-30", "API SP / SQ · ILSAC GF-6/7", 10_000)
        }
        return CarOilSpec(
            id = "est-${cleanMake.lowercase(Locale.US)}-${fuelType.name.lowercase(Locale.US)}",
            make = cleanMake,
            model = cleanModel,
            years = cleanYear,
            engine = engLabel,
            fuelType = fuelType,
            capacityWithFilterL = estCapL,
            capacityWithoutFilterL = (estCapL - 0.3).coerceAtLeast(1.8),
            viscosity = visc,
            specStandard = std,
            normalIntervalKm = baseKm,
            normalIntervalMonths = 12,
            notes = "Estimated from detected vehicle/fuel/displacement — confirm exact refill liters in owner's manual or dipstick.",
            isEstimated = true,
        )
    }

    private fun normalizeForMatch(raw: String): String =
        raw.trim().lowercase(Locale.US)
            .replace('š', 's')
            .replace('ë', 'e')
            .replace('é', 'e')
            .replace(Regex("""[^a-z0-9. ]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun matchesYearSpan(yearsText: String, targetYear: Int): Boolean {
        val nums = Regex("""\b(19\d{2}|20\d{2})\b""").findAll(yearsText)
            .mapNotNull { it.value.toIntOrNull() }
            .toList()
        if (nums.isEmpty()) return true
        val start = nums.first()
        val end = if (nums.size >= 2) nums.last() else start
        return targetYear in (start - 1)..(end + 1)
    }

    fun defaultSpec(): CarOilSpec = findById("ms-swift-12") ?: allModels.first()
}
