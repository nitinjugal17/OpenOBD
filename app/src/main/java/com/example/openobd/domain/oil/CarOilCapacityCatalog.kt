package com.example.openobd.domain.oil

import java.util.Locale

enum class OilFuelType(val label: String) {
    PETROL("Petrol"),
    DIESEL("Diesel"),
    TURBO_PETROL("Turbo Petrol"),
    HYBRID("Hybrid"),
    CNG("CNG / Bi-Fuel"),
}

/**
 * OEM engine oil capacity, viscosity grade, specification, and service interval for a car model.
 * Quantities are expressed in Liters (US Quarts derived as L * 1.05669).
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
) {
    val displayTitle: String get() = "$make $model ($engine)"
    val capacityWithFilterQt: Double get() = capacityWithFilterL * LITERS_TO_US_QUARTS
    val capacityWithoutFilterQt: Double get() = capacityWithoutFilterL * LITERS_TO_US_QUARTS

    fun formatQuantityWithFilter(): String =
        String.format(Locale.US, "%.1f L (%.1f qt)", capacityWithFilterL, capacityWithFilterQt)

    fun formatQuantityWithoutFilter(): String =
        String.format(Locale.US, "%.1f L (%.1f qt)", capacityWithoutFilterL, capacityWithoutFilterQt)

    companion object {
        const val LITERS_TO_US_QUARTS = 1.0566882
    }
}

/**
 * Reference catalog of engine oil capacities, grades, specs, and intervals across popular
 * Indian, Asian, European, and North American passenger car models. Always verify the exact
 * refill level on the dipstick or electronic oil gauge and confirm against the owner's manual.
 */
object CarOilCapacityCatalog {

    val allModels: List<CarOilSpec> = listOf(
        // --- MARUTI SUZUKI ---
        CarOilSpec("ms-alto-k10", "Maruti Suzuki", "Alto K10", "2022–2025", "1.0L K10C", OilFuelType.PETROL, 2.8, 2.6, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12, "Replace crush washer every drain."),
        CarOilSpec("ms-wagonr-10", "Maruti Suzuki", "WagonR", "2019–2025", "1.0L K10C", OilFuelType.CNG, 2.8, 2.6, "0W-20", "API SP / ILSAC GF-6", 10_000, 12, "CNG models tolerate clean combustion; keep annual limit."),
        CarOilSpec("ms-wagonr-12", "Maruti Suzuki", "WagonR", "2019–2025", "1.2L K12N", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-swift-12", "Maruti Suzuki", "Swift", "2018–2024", "1.2L K12M/K12N", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12, "Use OEM Suzuki Ecstar oil filter."),
        CarOilSpec("ms-swift-z12e", "Maruti Suzuki", "Swift", "2024–2025", "1.2L Z12E 3-Cyl", OilFuelType.PETROL, 3.3, 3.1, "0W-16", "API SP / ILSAC GF-6B", 10_000, 12),
        CarOilSpec("ms-baleno-12", "Maruti Suzuki", "Baleno", "2015–2025", "1.2L K12M/K12N", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-dzire-12", "Maruti Suzuki", "Dzire", "2017–2025", "1.2L K12 / Z12E", OilFuelType.PETROL, 3.3, 3.1, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-brezza-15", "Maruti Suzuki", "Brezza", "2020–2025", "1.5L K15B/K15C", OilFuelType.PETROL, 3.7, 3.5, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-ertiga-15", "Maruti Suzuki", "Ertiga / XL6", "2018–2025", "1.5L K15B/K15C", OilFuelType.PETROL, 3.7, 3.5, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-ciaz-15", "Maruti Suzuki", "Ciaz", "2018–2025", "1.5L K15B", OilFuelType.PETROL, 3.7, 3.5, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("ms-grand-vitara-h", "Maruti Suzuki", "Grand Vitara", "2022–2025", "1.5L Strong Hybrid", OilFuelType.HYBRID, 3.6, 3.3, "0W-16", "API SP / ILSAC GF-6B", 10_000, 12, "Frequent cold starts make moisture check important."),
        CarOilSpec("ms-fronx-10t", "Maruti Suzuki", "Fronx", "2023–2025", "1.0L BoosterJet Turbo", OilFuelType.TURBO_PETROL, 3.1, 2.9, "0W-20 / 5W-30", "API SP", 10_000, 12, "Idle 30–60s after highway run to protect turbo."),
        CarOilSpec("ms-jimny-15", "Maruti Suzuki", "Jimny", "2023–2025", "1.5L K15B", OilFuelType.PETROL, 3.9, 3.7, "0W-20 / 5W-30", "API SP / ILSAC GF-6", 10_000, 12, "Shorten to 7,500 km for off-road or dusty use."),

        // --- HYUNDAI ---
        CarOilSpec("hy-i10-nios", "Hyundai", "Grand i10 Nios", "2019–2025", "1.2L Kappa", OilFuelType.PETROL, 3.5, 3.2, "0W-20 / 5W-30", "API SP / ILSAC GF-6", 10_000, 12),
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

        // --- TATA MOTORS ---
        CarOilSpec("tt-tiago-12", "Tata", "Tiago / Tigor", "2018–2025", "1.2L Revotron", OilFuelType.PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SN+ / SP", 10_000, 12, "Wait 5 min after shutdown before dipstick check."),
        CarOilSpec("tt-punch-12", "Tata", "Punch", "2021–2025", "1.2L Revotron", OilFuelType.PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("tt-altroz-12", "Tata", "Altroz", "2020–2025", "1.2L Revotron / i-Turbo", OilFuelType.PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("tt-altroz-15d", "Tata", "Altroz", "2020–2025", "1.5L Revotorq", OilFuelType.DIESEL, 4.0, 3.7, "5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("tt-nexon-12t", "Tata", "Nexon", "2020–2025", "1.2L Revotron Turbo", OilFuelType.TURBO_PETROL, 3.2, 3.0, "0W-20 / 5W-30", "API SP", 10_000, 12, "Severe city traffic: change every 7,500 km."),
        CarOilSpec("tt-nexon-15d", "Tata", "Nexon", "2020–2025", "1.5L Revotorq", OilFuelType.DIESEL, 4.0, 3.7, "5W-30", "ACEA C3 Low-SAPS", 10_000, 12, "Use DPF-compatible ACEA C3 oil."),
        CarOilSpec("tt-harrier-20d", "Tata", "Harrier", "2019–2025", "2.0L Kryotec", OilFuelType.DIESEL, 5.2, 4.8, "0W-30 / 5W-30", "ACEA C2 / C3", 15_000, 12, "Recommended 10,000 km interval in Indian city heat."),
        CarOilSpec("tt-safari-20d", "Tata", "Safari", "2021–2025", "2.0L Kryotec", OilFuelType.DIESEL, 5.2, 4.8, "0W-30 / 5W-30", "ACEA C2 / C3", 15_000, 12),

        // --- MAHINDRA ---
        CarOilSpec("mh-bolero-15d", "Mahindra", "Bolero / Neo", "2020–2025", "1.5L mHawk", OilFuelType.DIESEL, 5.5, 5.0, "5W-30 / 15W-40", "API CI-4+ / ACEA C3", 10_000, 12),
        CarOilSpec("mh-scorpio-c", "Mahindra", "Scorpio Classic", "2022–2025", "2.2L mHawk", OilFuelType.DIESEL, 6.0, 5.5, "5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("mh-scorpion-20t", "Mahindra", "Scorpio-N", "2022–2025", "2.0L mStallion Turbo", OilFuelType.TURBO_PETROL, 5.5, 5.1, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("mh-scorpion-22d", "Mahindra", "Scorpio-N", "2022–2025", "2.2L mHawk", OilFuelType.DIESEL, 6.0, 5.5, "0W-30 / 5W-30", "ACEA C3 Low-SAPS", 10_000, 12),
        CarOilSpec("mh-xuv3xo-12t", "Mahindra", "XUV300 / XUV 3XO", "2019–2025", "1.2L Turbo / TGDi", OilFuelType.TURBO_PETROL, 3.8, 3.5, "0W-20 / 5W-30", "API SP", 10_000, 12),
        CarOilSpec("mh-xuv3xo-15d", "Mahindra", "XUV300 / XUV 3XO", "2019–2025", "1.5L Diesel", OilFuelType.DIESEL, 5.3, 4.9, "0W-30 / 5W-30", "ACEA C2 / C3", 10_000, 12),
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

        // --- HONDA ---
        CarOilSpec("hn-amaze-12", "Honda", "Amaze", "2018–2025", "1.2L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-jazz-12", "Honda", "Jazz / Fit", "2015–2024", "1.2L / 1.5L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-city-15", "Honda", "City", "2014–2025", "1.5L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12, "VTEC solenoids depend on clean oil & full level."),
        CarOilSpec("hn-city-ehev", "Honda", "City e:HEV", "2022–2025", "1.5L Atkinson Hybrid", OilFuelType.HYBRID, 3.5, 3.3, "0W-16 / 0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-elevate-15", "Honda", "Elevate", "2023–2025", "1.5L i-VTEC", OilFuelType.PETROL, 3.6, 3.4, "0W-20", "API SP / ILSAC GF-6", 10_000, 12),
        CarOilSpec("hn-civic-15t", "Honda", "Civic", "2016–2025", "1.5L VTEC Turbo", OilFuelType.TURBO_PETROL, 3.5, 3.2, "0W-20", "API SP / ILSAC GF-6", 8_000, 12, "Watch for fuel dilution in short cold trips."),
        CarOilSpec("hn-civic-20", "Honda", "Civic", "2016–2025", "2.0L i-VTEC", OilFuelType.PETROL, 4.2, 4.0, "0W-20", "API SP / ILSAC GF-6", 12_000, 12),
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
        CarOilSpec("mg-hector-15t", "MG", "Hector", "2019–2025", "1.5L Turbo", OilFuelType.TURBO_PETROL, 4.0, 3.7, "5W-30 / 0W-20", "API SP / ACEA C5", 10_000, 12),
        CarOilSpec("mg-hector-20d", "MG", "Hector", "2019–2025", "2.0L Multijet II", OilFuelType.DIESEL, 5.2, 4.8, "0W-30 / 5W-30", "ACEA C2 / C3", 15_000, 12),
        CarOilSpec("mg-gloster-20d", "MG", "Gloster", "2020–2025", "2.0L Bi-Turbo D", OilFuelType.DIESEL, 5.6, 5.2, "5W-30", "ACEA C3 Low-SAPS", 15_000, 12),

        // --- FORD / CHEVROLET / JEEP ---
        CarOilSpec("fd-ecosport-15p", "Ford", "EcoSport", "2018–2021", "1.5L Dragon", OilFuelType.PETROL, 4.1, 3.8, "5W-20", "WSS-M2C948-B", 10_000, 12),
        CarOilSpec("fd-ecosport-15d", "Ford", "EcoSport", "2013–2021", "1.5L TDCi", OilFuelType.DIESEL, 3.9, 3.6, "5W-20 / 5W-30", "WSS-M2C913-D", 10_000, 12),
        CarOilSpec("fd-endeavour-20d", "Ford", "Endeavour / Everest", "2020–2025", "2.0L EcoBlue", OilFuelType.DIESEL, 6.5, 6.0, "0W-30", "WSS-M2C950-A", 10_000, 12),
        CarOilSpec("fd-f150-35", "Ford", "F-150", "2018–2025", "3.5L EcoBoost", OilFuelType.TURBO_PETROL, 5.7, 5.2, "5W-30", "WSS-M2C961-A1 / API SP", 12_000, 12),
        CarOilSpec("fd-mustang-50", "Ford", "Mustang GT", "2018–2025", "5.0L Coyote V8", OilFuelType.PETROL, 9.5, 9.0, "5W-30", "WSS-M2C961-A1", 12_000, 12),
        CarOilSpec("ch-cruze-20d", "Chevrolet", "Cruze", "2012–2019", "2.0L VCDi", OilFuelType.DIESEL, 5.6, 5.2, "5W-30", "GM dexos2", 10_000, 12),
        CarOilSpec("ch-silverado-53", "Chevrolet", "Silverado 1500", "2019–2025", "5.3L EcoTec3 V8", OilFuelType.PETROL, 7.6, 7.1, "0W-20", "dexos1 Gen 3", 12_000, 12),
        CarOilSpec("jp-compass-20d", "Jeep", "Compass / Meridian", "2017–2025", "2.0L Multijet II", OilFuelType.DIESEL, 5.2, 4.8, "0W-30", "ACEA C2 / Fiat 9.55535-DS1", 15_000, 12),
        CarOilSpec("jp-compass-14t", "Jeep", "Compass", "2017–2023", "1.4L MultiAir Turbo", OilFuelType.TURBO_PETROL, 3.8, 3.5, "0W-30 / 5W-40", "ACEA C3 / Fiat 9.55535-S2", 15_000, 12),
        CarOilSpec("jp-wrangler-20t", "Jeep", "Wrangler", "2018–2025", "2.0L Turbo", OilFuelType.TURBO_PETROL, 4.7, 4.4, "5W-30", "MS-13340 / API SP", 12_000, 12),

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

    fun search(query: String, makeFilter: String? = null): List<CarOilSpec> {
        val q = query.trim().lowercase(Locale.US)
        return allModels.filter { spec ->
            val makeOk = makeFilter.isNullOrBlank() || spec.make.equals(makeFilter, ignoreCase = true)
            if (!makeOk) return@filter false
            if (q.isEmpty()) return@filter true
            spec.make.lowercase(Locale.US).contains(q) ||
                spec.model.lowercase(Locale.US).contains(q) ||
                spec.engine.lowercase(Locale.US).contains(q) ||
                spec.fuelType.label.lowercase(Locale.US).contains(q) ||
                spec.viscosity.lowercase(Locale.US).contains(q)
        }
    }

    /** Finds the best catalog oil spec matching a connected vehicle's make/model/engine (null if unmatched). */
    fun findMatchForVehicle(make: String, model: String, engine: String = ""): CarOilSpec? {
        val mk = make.trim().lowercase(Locale.US)
        val md = model.trim().lowercase(Locale.US)
        val eng = engine.trim().lowercase(Locale.US)
        if (mk.isBlank() && md.isBlank()) return null
        val scored = allModels.mapNotNull { spec ->
            val smk = spec.make.lowercase(Locale.US)
            val smd = spec.model.lowercase(Locale.US)
            val seng = spec.engine.lowercase(Locale.US)
            val makeOk = mk.isNotBlank() && (smk.contains(mk) || mk.contains(smk.substringBefore(' ')))
            val modelOk = md.isNotBlank() && (smd.contains(md) || md.contains(smd.substringBefore(' ')))
            if (!makeOk && !modelOk) return@mapNotNull null
            var score = 0
            if (makeOk) score += 10
            if (modelOk) score += 20
            if (eng.isNotBlank() && seng.contains(eng.take(4))) score += 8
            spec to score
        }.maxByOrNull { it.second }
        return scored?.takeIf { it.second >= 20 }?.first
    }

    fun defaultSpec(): CarOilSpec = findById("ms-swift-12") ?: allModels.first()
}
