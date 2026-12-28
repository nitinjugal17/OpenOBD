package com.example.openobd.domain.stack

import com.example.openobd.domain.bridge.VehicleMakeNormalizer
import com.example.openobd.domain.charm.OperationCharmParser
import com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
import com.example.openobd.domain.vpic.ExternalManualDocType
import com.example.openobd.domain.vpic.ExternalManualSearchBuilder
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure-Kotlin federated 4-layer vehicle intelligence engine linking:
 *  1) Factory Wiring & Manuals (Operation CHARM twin, CardiagN, iFixit, user PDFs)
 *  2) Electrical Bus & Signal Decoding (`commaai/opendbc`, `OBDb`, `Caruspex`, HDS, OVCS, BogGyver)
 *  3) Indian OEM Parts & OES Cross-Ref (`boodmo` browser handoff, Bosch/Denso/Uno Minda/Valeo/Continental)
 *  4) Internal ECU ICs, Sensors & Fluid/Material Specs (curated ref, live PubChem PUG REST,
 *     optional Nexar/DigiKey user-key APIs, AllDataSheet/SamacSys/MatWeb browser handoffs)
 *
 * Also exports normalized SQLite DDL & JSON graph artifacts for offline/Python pipelines.
 */
object FederatedStackEngine {
    const val OVCS_DBC_URL = "https://github.com/open-vehicle-control-system/dbc"
    const val BOGGYVER_OPENDBC_URL = "https://github.com/BogGyver/opendbc"
    const val BOODMO_HOME_URL = "https://boodmo.com/"
    const val BOODMO_VIN_URL = "https://boodmo.com/vehicles/vin/"
    const val PUBCHEM_API_BASE = "https://pubchem.ncbi.nlm.nih.gov/rest/pug"
    const val PUBCHEM_VIEW_BASE = "https://pubchem.ncbi.nlm.nih.gov/rest/pug_view"
    const val NEXAR_GRAPHQL_URL = "https://api.nexar.com/graphql"
    const val DIGIKEY_V4_BASE = "https://api.digikey.com/products/v4"

    private val jsonParser = Json { ignoreUnknownKeys = true; prettyPrint = true }

    val INDIAN_GLOBAL_TWINS: List<IndianGlobalTwin> = listOf(
        IndianGlobalTwin(
            id = "maruti_swift_k12",
            indianMake = "Maruti Suzuki",
            indianModels = listOf("Swift", "Dzire", "Baleno", "Ignis", "Fronx", "Wagon R", "Celerio"),
            engineCodes = listOf("K12M", "K12N", "K10B", "K10C", "D13A", "Z12E"),
            chassisHints = listOf("ZC31", "ZC72", "ZC82", "ZC83", "MA3"),
            globalTwinMake = "Suzuki",
            globalTwinModel = "Swift",
            charmYearHint = 2013,
            opendbcKeywords = listOf("suzuki", "swift", "toyota"),
            obdbKeywords = listOf("suzuki", "swift", "baleno"),
            ecuFamilies = listOf("Bosch ME17.9.61", "Denso 33920", "Marelli 6JF/8DF (D13A)"),
            oesSuppliers = listOf("Denso", "Bosch", "Uno Minda", "Valeo", "Continental"),
            architectureNotes = "K-series petrol shares sensor & harness architecture with global Suzuki Swift/SX4; D13A diesel is Fiat MultiJet 1.3.",
        ),
        IndianGlobalTwin(
            id = "maruti_k15_suv",
            indianMake = "Maruti Suzuki",
            indianModels = listOf("Ertiga", "Brezza", "Ciaz", "XL6", "Grand Vitara", "Jimny", "S-Cross", "SX4"),
            engineCodes = listOf("K15B", "K15C", "M16A", "D13A", "D16AA"),
            chassisHints = listOf("YB", "YA", "JB74", "MA3"),
            globalTwinMake = "Suzuki",
            globalTwinModel = "SX4",
            charmYearHint = 2013,
            opendbcKeywords = listOf("suzuki", "toyota", "rav4"),
            obdbKeywords = listOf("suzuki", "vitara", "jimny"),
            ecuFamilies = listOf("Bosch ME17.9.64", "Denso Hybrid ISG", "Marelli 8DF"),
            oesSuppliers = listOf("Denso", "Bosch", "Continental", "Uno Minda", "Motherson"),
            architectureNotes = "M16A/K15B share global Suzuki SX4/Vitara/Jimny electrical buses; Grand Vitara hybrid aligns with Toyota THS.",
        ),
        IndianGlobalTwin(
            id = "hyundai_i20_kappa",
            indianMake = "Hyundai",
            indianModels = listOf("i20", "Grand i10", "Nios", "Aura", "Exter", "Santro", "i10"),
            engineCodes = listOf("Kappa", "G4LA", "G4LF", "G4LC", "G4LD", "U2", "D3FA", "D4FC"),
            chassisHints = listOf("PB", "IB", "BI3", "BC3", "MAL"),
            globalTwinMake = "Hyundai",
            globalTwinModel = "Accent",
            charmYearHint = 2013,
            opendbcKeywords = listOf("hyundai", "kia"),
            obdbKeywords = listOf("hyundai", "i20", "accent"),
            ecuFamilies = listOf("Kefico/Bosch ME17.9.11", "Bosch EDC17C53 (U2)", "Continental SIM2K"),
            oesSuppliers = listOf("Bosch", "Kefico", "Mando", "Valeo", "Uno Minda"),
            architectureNotes = "Kappa/Gamma engines share Kefico/Bosch ME17 pinouts & UDS 0x7E0/0x7D1 addressing with global Hyundai Accent/i20.",
        ),
        IndianGlobalTwin(
            id = "hyundai_creta_verna",
            indianMake = "Hyundai",
            indianModels = listOf("Creta", "Verna", "Venue", "Alcazar", "Elantra", "Tucson", "Ioniq"),
            engineCodes = listOf("Gamma", "G4FG", "G4FJ", "G4FL", "G4FP", "U2", "D4FB", "D4FA", "CRDi"),
            chassisHints = listOf("GS", "SU2", "HC", "BN7", "QX", "MAL"),
            globalTwinMake = "Hyundai",
            globalTwinModel = "Elantra",
            charmYearHint = 2013,
            opendbcKeywords = listOf("hyundai", "elantra", "tucson", "palisade"),
            obdbKeywords = listOf("hyundai", "creta", "elantra", "ioniq"),
            ecuFamilies = listOf("Bosch MED17.9.8", "Continental SIM2K-25x", "Bosch EDC17C57"),
            oesSuppliers = listOf("Bosch", "Mando", "Mobis", "Denso", "Continental"),
            architectureNotes = "Extensive open-source CAN coverage in commaai/opendbc for Hyundai/Kia ADAS, radar, steering & powertrain.",
        ),
        IndianGlobalTwin(
            id = "honda_city_amaze",
            indianMake = "Honda",
            indianModels = listOf("City", "Amaze", "Jazz", "WR-V", "Elevate", "Brio", "Mobilio", "BR-V"),
            engineCodes = listOf("L12B", "L13A", "L15A", "L15Z", "L15B", "i-VTEC", "i-DTEC", "N15A1"),
            chassisHints = listOf("GM2", "GM6", "GN2", "GK5", "DD1", "DF1", "MAK"),
            globalTwinMake = "Honda",
            globalTwinModel = "Fit",
            charmYearHint = 2013,
            opendbcKeywords = listOf("honda", "fit", "civic", "accord"),
            obdbKeywords = listOf("honda", "fit", "civic", "city"),
            ecuFamilies = listOf("Keihin PGM-FI", "Bosch EDC17C58 (i-DTEC)"),
            oesSuppliers = listOf("Keihin", "Denso", "Bosch", "Nissin", "Uno Minda"),
            architectureNotes = "City/Jazz/WR-V share L-series Keihin PGM-FI, 29-bit HDS VCAN (0x18DAxxF1), and Fit/Grace chassis wiring.",
        ),
        IndianGlobalTwin(
            id = "honda_civic_crv",
            indianMake = "Honda",
            indianModels = listOf("Civic", "CR-V", "Accord"),
            engineCodes = listOf("R18A", "R18Z1", "R20A", "K20A", "K24Z", "K24W1", "LFA1"),
            chassisHints = listOf("FD1", "FB", "FC", "RM", "RW", "CR", "MAK"),
            globalTwinMake = "Honda",
            globalTwinModel = "Civic",
            charmYearHint = 2013,
            opendbcKeywords = listOf("honda", "civic", "crv", "accord"),
            obdbKeywords = listOf("honda", "civic", "cr-v", "accord"),
            ecuFamilies = listOf("Keihin PGM-FI", "Continental/Denso SRS"),
            oesSuppliers = listOf("Keihin", "Denso", "Bosch", "Nissin", "Stanley"),
            architectureNotes = "Direct global twin in Operation CHARM (up to 2013 Civic/CR-V/Accord, 2014 Accord Hybrid) + full HDS DB.",
        ),
        IndianGlobalTwin(
            id = "tata_revotron_kryotec",
            indianMake = "Tata",
            indianModels = listOf("Nexon", "Altroz", "Punch", "Tiago", "Tigor", "Harrier", "Safari", "Curvv"),
            engineCodes = listOf("Revotron", "Revotorq", "Kryotec", "1.2L", "1.5L", "2.0L", "JTP"),
            chassisHints = listOf("X451", "X104", "X445", "Q501", "MAT"),
            globalTwinMake = "Fiat",
            globalTwinModel = "500",
            charmYearHint = 2013,
            opendbcKeywords = listOf("fiat", "chrysler", "fca", "jeep"),
            obdbKeywords = listOf("tata", "fiat", "jeep"),
            ecuFamilies = listOf("Bosch ME17.9.71 / MG1", "Bosch EDC17C69 (Kryotec)", "Delphi DCM"),
            oesSuppliers = listOf("Bosch", "Delphi/Aptiv", "Valeo", "Uno Minda", "Continental"),
            architectureNotes = "Kryotec 2.0L diesel derives from Fiat/FCA MultiJet II (shared w/ Jeep Compass); Revotron uses Bosch EMS.",
        ),
        IndianGlobalTwin(
            id = "mahindra_mhawk_mstallion",
            indianMake = "Mahindra",
            indianModels = listOf("XUV700", "Scorpio", "Scorpio-N", "Thar", "XUV500", "XUV300", "XUV 3XO", "Bolero", "Roxx"),
            engineCodes = listOf("mHawk", "mStallion", "mFalcon", "m2DiCR", "D15", "G12"),
            chassisHints = listOf("W601", "Z101", "W501", "S201", "MA1"),
            globalTwinMake = "SsangYong",
            globalTwinModel = "Tivoli",
            charmYearHint = null,
            opendbcKeywords = listOf("mahindra", "ssangyong", "bosch"),
            obdbKeywords = listOf("mahindra", "xuv"),
            ecuFamilies = listOf("Bosch EDC17C55/C63/MD1", "Bosch MED17.8.32 (mStallion)", "Delphi DCM2.5"),
            oesSuppliers = listOf("Bosch", "Delphi/Aptiv", "Continental", "Valeo", "Uno Minda"),
            architectureNotes = "XUV300/3XO derives from SsangYong Tivoli (X100); mHawk/mStallion use standard Bosch UDS 0x7E0/0x760.",
        ),
        IndianGlobalTwin(
            id = "toyota_innova_fortuner",
            indianMake = "Toyota",
            indianModels = listOf("Innova", "Crysta", "Hycross", "Fortuner", "Hilux", "Etios", "Corolla", "Camry", "Glanza", "Hyryder"),
            engineCodes = listOf("2GD-FTV", "1GD-FTV", "2TR-FE", "2ZR-FE", "M20A", "1KD-FTV", "2KD-FTV", "K12N"),
            chassisHints = listOf("GUN1", "TGN1", "AN1", "MBJ", "NCP", "ZRE"),
            globalTwinMake = "Toyota",
            globalTwinModel = "Corolla",
            charmYearHint = 2013,
            opendbcKeywords = listOf("toyota", "corolla", "camry", "rav4", "prius"),
            obdbKeywords = listOf("toyota", "corolla", "camry", "hilux", "fortuner"),
            ecuFamilies = listOf("Denso 89661", "Denso GD-FTV"),
            oesSuppliers = listOf("Denso", "Aisin", "Bosch", "Advics", "Toyoda Gosei"),
            architectureNotes = "Best open-source CAN coverage in commaai/opendbc; Glanza/Hyryder share Maruti Suzuki Baleno/Grand Vitara platforms.",
        ),
        IndianGlobalTwin(
            id = "kia_seltos_sonet",
            indianMake = "Kia",
            indianModels = listOf("Seltos", "Sonet", "Carens", "Carnival", "Syros", "EV6"),
            engineCodes = listOf("Smartstream", "G1.5", "T-GDi", "G4FP", "U2", "D4FA", "CRDi"),
            chassisHints = listOf("SP2i", "QY", "KY", "MZB"),
            globalTwinMake = "Kia",
            globalTwinModel = "Soul",
            charmYearHint = 2013,
            opendbcKeywords = listOf("kia", "hyundai", "ev6", "niro"),
            obdbKeywords = listOf("kia", "seltos", "ev6", "niro"),
            ecuFamilies = listOf("Kefico/Bosch MG1/ME17", "Bosch EDC17C57"),
            oesSuppliers = listOf("Mobis", "Bosch", "Mando", "Continental", "Kefico"),
            architectureNotes = "Shares Hyundai-Kia powertrains, UDS ECU maps, and open-source commaai/opendbc CAN bus frames.",
        ),
        IndianGlobalTwin(
            id = "vw_skoda_mqb_a0",
            indianMake = "Volkswagen",
            indianModels = listOf("Polo", "Vento", "Virtus", "Taigun", "Slavia", "Kushaq", "Rapid", "Kodiaq", "Octavia", "Skoda"),
            engineCodes = listOf("EA211", "CJZA", "DLAA", "DADA", "DPCA", "CWVA", "CFWA", "CLNA", "1.0 TSI", "1.5 TSI"),
            chassisHints = listOf("6R", "MQB", "VW27", "MEX", "TMB"),
            globalTwinMake = "Volkswagen",
            globalTwinModel = "Jetta",
            charmYearHint = 2013,
            opendbcKeywords = listOf("vw", "volkswagen", "mqb", "skoda", "golf"),
            obdbKeywords = listOf("volkswagen", "vw", "skoda", "golf", "polo"),
            ecuFamilies = listOf("Bosch MED17.5.25/MG1", "Bosch EDC17C64", "Continental Simos 18"),
            oesSuppliers = listOf("Bosch", "Continental", "Valeo", "TRW/ZF", "Hella"),
            architectureNotes = "MQB-A0-IN shares VAG UDS diagnostics & commaai/opendbc VW MQB steering/wheel-speed/radar signals.",
        ),
        IndianGlobalTwin(
            id = "renault_nissan_cmf",
            indianMake = "Renault",
            indianModels = listOf("Kwid", "Triber", "Kiger", "Duster", "Magnite", "Kicks", "Micra", "Sunny"),
            engineCodes = listOf("BR10", "B4D", "HRA0", "HR15DE", "K9K", "H4M", "R9M"),
            chassisHints = listOf("B4D", "HBC", "DD0", "MEE", "MDH"),
            globalTwinMake = "Nissan-Datsun",
            globalTwinModel = "Versa",
            charmYearHint = 2013,
            opendbcKeywords = listOf("nissan", "renault"),
            obdbKeywords = listOf("nissan", "renault", "duster", "micra"),
            ecuFamilies = listOf("Continental EMS3125/3140", "Siemens SID305/307 (K9K)", "Bosch EDC17C42"),
            oesSuppliers = listOf("Continental", "Bosch", "Valeo", "Delphi/Aptiv", "Denso"),
            architectureNotes = "Alliance CMF-A/CMF-B & HR/K9K powertrains align with global Nissan Versa/Micra & Dacia Duster.",
        ),
        IndianGlobalTwin(
            id = "mg_saic",
            indianMake = "MG",
            indianModels = listOf("Hector", "Astor", "ZS", "Comet", "Gloster", "Windsor"),
            engineCodes = listOf("N15T", "1.5T", "D20", "TZ180", "2.0D"),
            chassisHints = listOf("CN202", "ZS11", "MZ7"),
            globalTwinMake = "Chevrolet",
            globalTwinModel = "Cruze",
            charmYearHint = 2013,
            opendbcKeywords = listOf("gm", "chevrolet", "mg"),
            obdbKeywords = listOf("mg", "zs", "chevrolet"),
            ecuFamilies = listOf("Bosch ME17.8.8 / MG1", "Delphi/UAES", "SAIC BMS"),
            oesSuppliers = listOf("Bosch", "UAES", "Continental", "CATL", "Valeo"),
            architectureNotes = "Hector/Baojun 530 shares GM/SGMW 1.5T lineage with Chevrolet Captiva/Cruze; ZS EV uses Caruspex EV PID packs.",
        ),
    )

    val AUTOMOTIVE_IC_SPECS: List<AutomotiveIcSpec> = listOf(
        AutomotiveIcSpec(
            partNumber = "TJA1042",
            manufacturer = "NXP",
            category = "CAN Transceiver",
            supplyVoltage = "4.5–5.5 V (VIO 2.8–5.5 V)",
            packageType = "SO8 / HVSON8",
            pinoutSummary = "1:TXD 2:GND 3:VCC 4:RXD 5:VIO/SPLIT 6:CANL 7:CANH 8:STB",
            typicalSystems = listOf("ECU CAN bus", "ABS/ESP", "Cluster", "BCM"),
            dtcPrefixes = listOf("U00", "U01", "U02", "U04"),
        ),
        AutomotiveIcSpec(
            partNumber = "TJA1050",
            manufacturer = "NXP",
            category = "CAN Transceiver",
            supplyVoltage = "4.75–5.25 V",
            packageType = "SO8",
            pinoutSummary = "1:TXD 2:GND 3:VCC 4:RXD 5:Vref 6:CANL 7:CANH 8:S (Silent)",
            typicalSystems = listOf("Legacy HS-CAN 1 Mbps", "OBD-II gateways"),
            dtcPrefixes = listOf("U00", "U01", "U02"),
        ),
        AutomotiveIcSpec(
            partNumber = "TJA1021",
            manufacturer = "NXP",
            category = "LIN Transceiver",
            supplyVoltage = "5.5–27 V (VBAT)",
            packageType = "SO8 / HVSON8",
            pinoutSummary = "1:RXD 2:SLP_N 3:WAKE_N 4:TXD 5:GND 6:LIN 7:VBAT 8:INH",
            typicalSystems = listOf("Alternator regulator", "Window/door BCM", "HVAC flaps", "Rain/light sensor"),
            dtcPrefixes = listOf("U1", "B1", "B2", "P062"),
        ),
        AutomotiveIcSpec(
            partNumber = "TC1797",
            manufacturer = "Infineon",
            category = "ECU TriCore MCU",
            supplyVoltage = "3.3 V / 1.3 V core (via SBC)",
            packageType = "LFBGA-292",
            pinoutSummary = "32-bit TriCore 180 MHz, 4 MB Flash, 3× MultiCAN, GTM/GPTA injector & ignition timers",
            typicalSystems = listOf("Bosch EDC17", "Bosch MED17", "Petrol/Diesel ECM"),
            dtcPrefixes = listOf("P060", "P061", "P062", "P020", "P030"),
        ),
        AutomotiveIcSpec(
            partNumber = "TC275",
            manufacturer = "Infineon",
            category = "AURIX Safety MCU",
            supplyVoltage = "3.3 V / 1.3 V (with TLF35584 SBC)",
            packageType = "LQFP-176 / LFBGA-292",
            pinoutSummary = "Triple-core AURIX ASIL-D, CAN-FD, FlexRay, ADC sync for motor/ABS/ECM",
            typicalSystems = listOf("Modern MG1/MD1 ECM", "ABS/ADAS", "EV Inverter/VCU"),
            dtcPrefixes = listOf("P060", "P0A", "C00", "U04"),
        ),
        AutomotiveIcSpec(
            partNumber = "S32K144",
            manufacturer = "NXP",
            category = "Body/Node ARM MCU",
            supplyVoltage = "2.7–5.5 V",
            packageType = "LQFP-100 / LQFP-64",
            pinoutSummary = "ARM Cortex-M4F 112 MHz, FlexCAN-FD, LIN/LPUART, AEC-Q100 Grade 1",
            typicalSystems = listOf("BCM", "TPMS Receiver", "Lighting", "Seat/HVAC node"),
            dtcPrefixes = listOf("B1", "B2", "U01", "C07"),
        ),
        AutomotiveIcSpec(
            partNumber = "MPC5606B",
            manufacturer = "NXP",
            category = "PowerPC Body/Chassis MCU",
            supplyVoltage = "3.3–5.5 V",
            packageType = "LQFP-144 / LQFP-100",
            pinoutSummary = "e200z0h Power Architecture, 6× FlexCAN, eMIOS PWM, 1 MB Flash",
            typicalSystems = listOf("BCM", "Gateway", "Cluster", "Airbag/SRS"),
            dtcPrefixes = listOf("B00", "B10", "U01"),
        ),
        AutomotiveIcSpec(
            partNumber = "L9958",
            manufacturer = "STMicroelectronics",
            category = "H-Bridge Throttle Driver",
            supplyVoltage = "4.0–28 V (SPI 5 V)",
            packageType = "PowerSO-20",
            pinoutSummary = "SPI-controlled 8.6 A DMOS H-bridge, thermal shutdown, open-load/short diagnostics",
            typicalSystems = listOf("Electronic Throttle Body (ETC)", "EGR valve actuator", "Intake swirl flap"),
            dtcPrefixes = listOf("P012", "P022", "P040", "P210", "P211"),
        ),
        AutomotiveIcSpec(
            partNumber = "L9788",
            manufacturer = "STMicroelectronics",
            category = "ECU Smart Power & Driver",
            supplyVoltage = "6–28 V (VBAT)",
            packageType = "TQFP-64EP",
            pinoutSummary = "5 V tracker regulators, K-line/ISO-9141 transceiver, relay/injector/O2 heater drivers",
            typicalSystems = listOf("Petrol ECM power stage", "Main relay", "Fuel pump relay", "O2 heater"),
            dtcPrefixes = listOf("P003", "P013", "P014", "P023", "P068"),
        ),
        AutomotiveIcSpec(
            partNumber = "CJ125",
            manufacturer = "Bosch",
            category = "Wideband Lambda IC",
            supplyVoltage = "5.0 V logic / 12 V pump",
            packageType = "TQFP-32",
            pinoutSummary = "SPI interface for LSU 4.2/4.9 wideband O2 sensor pump current, Nernst cell & heater diagnostics",
            typicalSystems = listOf("AFR / Lambda Control", "Catalyst monitoring", "GDI/CRDi trim"),
            dtcPrefixes = listOf("P013", "P014", "P015", "P017", "P223", "P224"),
        ),
        AutomotiveIcSpec(
            partNumber = "BTS50055",
            manufacturer = "Infineon",
            category = "PROFET High-Side Switch",
            supplyVoltage = "5.0–34 V",
            packageType = "TO-263-7",
            pinoutSummary = "Smart high-side MOSFET with current-sense (IS), short-circuit & thermal protection",
            typicalSystems = listOf("Radiator fan", "Headlamps", "Fuel pump", "Heater blower", "Glow plugs"),
            dtcPrefixes = listOf("P048", "P023", "P067", "B14", "B15"),
        ),
        AutomotiveIcSpec(
            partNumber = "MLX90316",
            manufacturer = "Melexis",
            category = "Triaxis Rotary Hall Sensor",
            supplyVoltage = "4.5–5.5 V",
            packageType = "SOIC-8 / TSSOP-16",
            pinoutSummary = "Contactless magnetic angle sensing (analog/PWM/SPI output) for pedal/TPS/steering",
            typicalSystems = listOf("APP Accelerator Pedal", "TPS Throttle", "Steering Angle (SAS)", "EGR feedback"),
            dtcPrefixes = listOf("P012", "P022", "P212", "P213", "C046"),
        ),
        AutomotiveIcSpec(
            partNumber = "MCP2515",
            manufacturer = "Microchip",
            category = "SPI CAN Controller",
            supplyVoltage = "2.7–5.5 V",
            packageType = "SOIC-18 / TSSOP-20",
            pinoutSummary = "CAN 2.0B controller via SPI (up to 10 MHz) paired with TJA1050/MCP2551 transceiver",
            typicalSystems = listOf("Aftermarket OBD tools", "DIY gateways", "Test benches"),
            dtcPrefixes = listOf("U00", "U01"),
        ),
        AutomotiveIcSpec(
            partNumber = "TLF35584",
            manufacturer = "Infineon",
            category = "ASIL-D Safety SBC",
            supplyVoltage = "3.0–40 V input",
            packageType = "VQFN-48",
            pinoutSummary = "Multi-rail buck/boost/LDO PMIC, windowed watchdog, ERR pin monitor for AURIX MCUs",
            typicalSystems = listOf("MG1/MD1 ECM power supply", "ADAS/ABS safety rail"),
            dtcPrefixes = listOf("P060", "P056", "P064", "P065"),
        ),
        AutomotiveIcSpec(
            partNumber = "LM2904",
            manufacturer = "Texas Instruments",
            category = "Dual Automotive Op-Amp",
            supplyVoltage = "3–32 V single supply",
            packageType = "SOIC-8 / TSSOP-8",
            pinoutSummary = "Dual differential op-amp conditioning VR crank/cam, knock, NTC coolant & shunt current signals",
            typicalSystems = listOf("CKP/CMP input stage", "Battery shunt", "Coolant/IAT conditioning"),
            dtcPrefixes = listOf("P011", "P033", "P034", "P032"),
        ),
        AutomotiveIcSpec(
            partNumber = "DRV8701",
            manufacturer = "Texas Instruments",
            category = "Brushed DC Gate Driver",
            supplyVoltage = "5.9–45 V",
            packageType = "VQFN-24",
            pinoutSummary = "External MOSFET H-bridge gate driver with current regulation & fault pin",
            typicalSystems = listOf("Wiper motor", "Power window", "ABS pump", "HVAC blend door"),
            dtcPrefixes = listOf("B1", "C01", "P09"),
        ),
    )

    val MATERIAL_PRESETS: List<AutomotiveMaterialPreset> = listOf(
        AutomotiveMaterialPreset("coolant_eg", "Ethylene Glycol (Coolant)", "Fluid", "ethylene glycol", "Engine antifreeze / OAT coolant base"),
        AutomotiveMaterialPreset("coolant_pg", "Propylene Glycol (Coolant)", "Fluid", "propylene glycol", "Low-toxicity engine coolant"),
        AutomotiveMaterialPreset("ac_r134a", "R-134a (A/C Refrigerant)", "Refrigerant", "1,1,1,2-tetrafluoroethane", "Automotive A/C HFC refrigerant (pre-2021)"),
        AutomotiveMaterialPreset("ac_r1234yf", "R-1234yf (A/C Refrigerant)", "Refrigerant", "2,3,3,3-tetrafluoroprop-1-ene", "Low-GWP HFO A/C refrigerant"),
        AutomotiveMaterialPreset("brake_dot4", "DOT 3/4 Glycol Ether", "Fluid", "diethylene glycol monobutyl ether", "Hydraulic brake/clutch fluid base"),
        AutomotiveMaterialPreset("adblue_urea", "Urea (AdBlue / DEF)", "Emission", "urea", "BS6/Euro-6 SCR diesel exhaust fluid (32.5%)"),
        AutomotiveMaterialPreset("fuel_petrol", "Isooctane (Petrol Ref)", "Fuel", "isooctane", "RON/MON 100 octane reference fuel"),
        AutomotiveMaterialPreset("fuel_diesel", "Hexadecane (Cetane Ref)", "Fuel", "hexadecane", "Diesel cetane 100 reference fuel"),
        AutomotiveMaterialPreset("wiper_ipa", "Isopropanol (Washer/Cleaner)", "Fluid", "isopropanol", "MAF/contact cleaner & washer fluid"),
        AutomotiveMaterialPreset("wire_pvc", "Vinyl Chloride (PVC Wire)", "Insulation", "vinyl chloride", "Monomer for PVC harness jacketing (verify polymerized MSDS)"),
        AutomotiveMaterialPreset("wire_xlpe", "Ethylene (XLPE Wire)", "Insulation", "ethylene", "Monomer for XLPE high-temp engine-bay wire insulation"),
        AutomotiveMaterialPreset("conn_pa66", "Adipic Acid (PA66 Nylon)", "Housing", "adipic acid", "Precursor for PA66-GF30 ECU/connector housings"),
        AutomotiveMaterialPreset("seal_silicone", "D4 Siloxane (Silicone)", "Sealant", "octamethylcyclotetrasiloxane", "Precursor for silicone gaskets/ignition boots"),
    )

    val OES_SUPPLIERS_BY_SYSTEM: Map<String, List<String>> = linkedMapOf(
        "ECU / Engine Management" to listOf("Bosch", "Denso", "Continental", "Keihin", "Delphi/Aptiv", "Marelli"),
        "Ignition & Fuel Injection" to listOf("Denso", "Bosch", "Delphi/Aptiv", "NGK", "Hitachi"),
        "Charging / Starter / Battery" to listOf("Bosch", "Lucas-TVS", "Valeo", "Denso", "Amaron/Exide"),
        "ABS / Braking / Chassis" to listOf("Bosch", "Continental", "Advics", "Mando", "TRW/ZF", "Nissin"),
        "Sensors / Switches / Relays" to listOf("Uno Minda", "Bosch", "Denso", "Hella", "Minda-Furukawa"),
        "Wiring Harness & Connectors" to listOf("Motherson Sumi", "Yazaki", "Aptiv/Delphi", "TE Connectivity", "Molex"),
        "Cooling / Thermal / HVAC" to listOf("Subros", "Denso", "Behr/Mahle", "Valeo", "Sanden"),
    )

    fun matchTwin(
        vehicleLabel: String,
        makeHint: String = "",
        modelHint: String = "",
        engineHint: String = "",
    ): IndianGlobalTwin? {
        val hay = "$vehicleLabel $makeHint $modelHint $engineHint".lowercase(Locale.US)
        if (hay.isBlank()) return null
        val hayTokens = hay.split(Regex("[^a-z0-9.]+")).filter { it.isNotEmpty() }.toSet()
        val (normMake, _) = CollatedVehicleIntelligenceEngine.normalizeQueryMakeAndModel(
            makeHint.ifBlank { VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel).first },
            modelHint.ifBlank { VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel).second },
        )
        val normMakeLow = normMake.lowercase(Locale.US)

        fun matchesPhraseOrToken(candidate: String): Boolean {
            val c = candidate.trim().lowercase(Locale.US)
            if (c.isEmpty()) return false
            return if (c.contains(' ') || c.contains('-')) {
                hay.contains(c)
            } else {
                c in hayTokens || (c.length >= 4 && hay.contains(c))
            }
        }

        var best: IndianGlobalTwin? = null
        var bestScore = 0
        for (twin in INDIAN_GLOBAL_TWINS) {
            var score = 0
            if (matchesPhraseOrToken(twin.indianMake) ||
                matchesPhraseOrToken(twin.globalTwinMake) ||
                (normMakeLow.length >= 3 && (twin.indianMake.lowercase(Locale.US).contains(normMakeLow) ||
                    twin.globalTwinMake.lowercase(Locale.US).contains(normMakeLow)))
            ) {
                score += 25
            }
            for (m in twin.indianModels) {
                if (matchesPhraseOrToken(m)) score += 40
            }
            for (eng in twin.engineCodes) {
                if (matchesPhraseOrToken(eng)) score += 50
            }
            for (ch in twin.chassisHints) {
                val cl = ch.lowercase(Locale.US)
                if (matchesPhraseOrToken(cl) || (cl.length >= 3 && hayTokens.any { it.startsWith(cl) })) {
                    score += 35
                }
            }
            if (score > bestScore && score >= 25) {
                bestScore = score
                best = twin
            }
        }
        return best
    }

    fun findRelatedIcs(activeDtcs: List<String>, query: String = ""): List<AutomotiveIcSpec> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isNotEmpty()) {
            return AUTOMOTIVE_IC_SPECS.filter { ic ->
                "${ic.partNumber} ${ic.manufacturer} ${ic.category} ${ic.pinoutSummary} ${ic.typicalSystems.joinToString(" ")} ${ic.dtcPrefixes.joinToString(" ")}"
                    .lowercase(Locale.US)
                    .contains(q)
            }
        }
        if (activeDtcs.isEmpty()) return AUTOMOTIVE_IC_SPECS.take(6)
        val codes = activeDtcs.map { it.trim().uppercase(Locale.US) }
        val scored = AUTOMOTIVE_IC_SPECS.map { ic ->
            val hits = codes.count { code -> ic.dtcPrefixes.any { pref -> code.startsWith(pref) } }
            ic to hits
        }
        val matched = scored.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        return if (matched.isNotEmpty()) matched else AUTOMOTIVE_IC_SPECS.take(6)
    }

    fun buildExternalLinks(
        vehicleLabel: String,
        vin: String = "",
        twin: IndianGlobalTwin? = null,
        partNumber: String = "",
        icPartNumber: String = "TJA1042",
        materialName: String = "ethylene glycol",
    ): StackExternalLinks {
        val cleanVin = vin.trim().uppercase(Locale.US).takeIf { it.length >= 11 }.orEmpty()
        val searchPart = partNumber.trim().ifBlank {
            listOfNotNull(twin?.indianMake ?: VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel).first.takeIf { it.isNotBlank() }, twin?.indianModels?.firstOrNull() ?: VehicleMakeNormalizer.splitMakeAndModel(vehicleLabel).second.takeIf { it.isNotBlank() })
                .joinToString(" ")
                .ifBlank { vehicleLabel.ifBlank { "auto parts" } }
        }
        val cleanIc = icPartNumber.trim().ifBlank { "TJA1042" }
        val cleanMat = materialName.trim().ifBlank { "ethylene glycol" }
        val encPart = URLEncoder.encode(searchPart, "UTF-8")
        val encIc = URLEncoder.encode(cleanIc, "UTF-8")
        val encMat = URLEncoder.encode(cleanMat, "UTF-8")
        val twinLabel = twin?.let { listOfNotNull(it.charmYearHint?.toString(), it.globalTwinMake, it.globalTwinModel).joinToString(" ") } ?: vehicleLabel
        val charmUrl = if (twin != null) {
            val mk = URLEncoder.encode(twin.globalTwinMake, "UTF-8").replace("+", "%20")
            val yr = twin.charmYearHint?.let { "$it/" }.orEmpty()
            "${OperationCharmParser.BASE_URL}/$mk/$yr"
        } else {
            OperationCharmParser.BASE_URL + "/"
        }
        val cardiagnLink = ExternalManualSearchBuilder.buildSearchLink(twinLabel, ExternalManualDocType.WIRING_DIAGRAM)
        return StackExternalLinks(
            boodmoHomeUrl = BOODMO_HOME_URL,
            boodmoVinUrl = if (cleanVin.isNotEmpty()) "${BOODMO_HOME_URL}search/$encPart/" else BOODMO_VIN_URL,
            boodmoSearchUrl = "${BOODMO_HOME_URL}search/$encPart/",
            allDataSheetUrl = "https://www.alldatasheet.com/view.jsp?Searchword=$encIc",
            samacSysUrl = "https://componentsearchengine.com/search?term=$encIc",
            matWebUrl = "https://www.matweb.com/search/QuickText.aspx?SearchText=$encMat",
            ovcsDbcUrl = OVCS_DBC_URL,
            bogGyverOpendbcUrl = BOGGYVER_OPENDBC_URL,
            charmTwinUrl = charmUrl,
            cardiagnTwinUrl = cardiagnLink.cardiagnUrl,
        )
    }

    fun buildFederatedTrace(
        vehicleLabel: String,
        vin: String,
        makeHint: String = "",
        modelHint: String = "",
        engineHint: String = "",
        partNumber: String = "",
        icQuery: String = "",
        materialName: String = "ethylene glycol",
        liveBus: StackLiveBusContext = StackLiveBusContext(),
    ): FederatedVehicleTrace {
        val twin = matchTwin(vehicleLabel, makeHint, modelHint, engineHint)
        val relatedIcs = findRelatedIcs(liveBus.activeDtcs, icQuery)
        val topIc = relatedIcs.firstOrNull()?.partNumber ?: "TJA1042"
        val links = buildExternalLinks(vehicleLabel, vin, twin, partNumber, topIc, materialName)
        val layer1 = if (twin != null) {
            "Global Twin: ${twin.globalTwinMake} ${twin.globalTwinModel}" +
                (twin.charmYearHint?.let { " (CHARM MY $it)" }.orEmpty()) +
                " · Engines: ${twin.engineCodes.take(5).joinToString(", ")}"
        } else {
            "Direct lookup in Operation CHARM (1982–2014), CardiagN (newer), and iFixit API 2.0."
        }
        val layer2 = buildString {
            append("opendbc: ${liveBus.opendbcMatchedCount} matched")
            if (liveBus.opendbcSampleNames.isNotEmpty()) append(" (${liveBus.opendbcSampleNames.take(2).joinToString(", ")})")
            append(" · OBDb: ${liveBus.obdbRepoCount} repos · Caruspex ECUs: ${liveBus.caruspexEcuCount}")
            if (liveBus.isHondaPlatform) append(" · Honda HDS 29-bit")
            if (liveBus.obdSocketLocation.isNotBlank()) append(" · DLC: ${liveBus.obdSocketLocation}")
        }
        val layer3 = buildString {
            append("boodmo compliant browser search")
            if (vin.isNotBlank()) append(" (VIN ${vin.take(8)}…)")
            if (twin != null) append(" · ECU: ${twin.ecuFamilies.firstOrNull().orEmpty()} · OES: ${twin.oesSuppliers.joinToString(", ")}")
        }
        val layer4 = "Linked ICs: ${relatedIcs.take(4).joinToString(", ") { it.partNumber }} · PubChem PUG REST (free, no key) + optional Nexar/DigiKey."
        val chains = liveBus.activeDtcs.take(5).map { dtc ->
            val icMatch = findRelatedIcs(listOf(dtc)).firstOrNull()
            val twinStr = twin?.let { "${it.globalTwinMake} ${it.globalTwinModel}" } ?: "CHARM/CardiagN"
            val oes = twin?.oesSuppliers?.firstOrNull() ?: "Bosch/Denso"
            "$dtc → $twinStr wiring → $oes OEM part → ${icMatch?.partNumber ?: "TJA1042"} (${icMatch?.category ?: "IC"})"
        }
        return FederatedVehicleTrace(
            vehicleLabel = vehicleLabel.ifBlank { "Set Vehicle Profile or Connect OBD" },
            normalizedVin = vin.trim().uppercase(Locale.US),
            matchedTwin = twin,
            layer1ManualsSummary = layer1,
            layer2BusSummary = layer2,
            layer3PartsSummary = layer3,
            layer4ElectronicsSummary = layer4,
            relatedIcs = relatedIcs,
            oesBySystem = OES_SUPPLIERS_BY_SYSTEM,
            externalLinks = links,
            liveBus = liveBus,
            dtcToIcChains = chains,
        )
    }

    /** Parses free NIH/NCBI PubChem PUG REST property JSON + optional Safety & Hazards JSON. */
    fun parsePubChemResponse(
        queryName: String,
        propertyJson: String,
        safetyJson: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): PubChemCompoundResult? {
        val root = runCatching { jsonParser.parseToJsonElement(propertyJson).jsonObject }.getOrNull() ?: return null
        val props = root["PropertyTable"]?.jsonObject?.get("Properties")?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val cid = props["CID"]?.jsonPrimitive?.longOrNull ?: return null
        val safety = if (!safetyJson.isNullOrBlank()) extractPubChemSafetySummary(safetyJson) else ""
        return PubChemCompoundResult(
            cid = cid,
            queryName = queryName,
            title = props["Title"]?.jsonPrimitive?.contentOrNull?.ifBlank { queryName } ?: queryName,
            molecularFormula = props["MolecularFormula"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            molecularWeight = props["MolecularWeight"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            iupacName = props["IUPACName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            xLogP = props["XLogP"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            safetySummary = safety,
            pubChemUrl = "https://pubchem.ncbi.nlm.nih.gov/compound/$cid",
            imageUrl = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/cid/$cid/PNG?image_size=400x400",
            fetchedAtMs = nowMs,
            isFromCache = false,
        )
    }

    private fun extractPubChemSafetySummary(safetyJson: String): String {
        val root = runCatching { jsonParser.parseToJsonElement(safetyJson).jsonObject }.getOrNull() ?: return ""
        val snippets = LinkedHashSet<String>()
        fun walk(el: Any?, depth: Int) {
            if (depth > 8 || snippets.size >= 5) return
            when (el) {
                is JsonObject -> {
                    val heading = el["TOCHeading"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val name = el["Name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (heading.contains("GHS", true) || heading.contains("Hazard", true) || name.contains("Hazard", true) || name.contains("Signal", true)) {
                        el["Value"]?.jsonObject?.get("StringWithMarkup")?.jsonArray?.forEach { item ->
                            val s = item.jsonObject["String"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                            if (s.isNotEmpty() && s.length <= 160 && !s.contains("http", true)) snippets.add(s)
                        }
                    }
                    el.values.forEach { walk(it, depth + 1) }
                }
                is JsonArray -> el.forEach { walk(it, depth + 1) }
                is JsonPrimitive -> Unit
            }
        }
        walk(root, 0)
        return snippets.take(4).joinToString(" · ")
    }

    /** Parses Nexar (Octopart) GraphQL `supSearchMpn` JSON response. */
    fun parseNexarGraphQlJson(body: String): List<ElectronicPartQuote> {
        val root = runCatching { jsonParser.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["data"]?.jsonObject?.get("supSearchMpn")?.jsonObject?.get("results")?.jsonArray ?: return emptyList()
        return results.mapNotNull { entry ->
            val part = entry.jsonObject["part"]?.jsonObject ?: return@mapNotNull null
            val mpn = part["mpn"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (mpn.isEmpty()) return@mapNotNull null
            val mfg = part["manufacturer"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
            val desc = part["shortDescription"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val ds = part["bestDatasheet"]?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
            val specs = part["specs"]?.jsonArray?.take(5)?.mapNotNull { sp ->
                val attr = sp.jsonObject["attribute"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                val v = sp.jsonObject["displayValue"]?.jsonPrimitive?.contentOrNull
                if (attr != null && v != null) "$attr: $v" else null
            }.orEmpty()
            ElectronicPartQuote(
                source = "Nexar / Octopart",
                mpn = mpn,
                manufacturer = mfg,
                description = desc,
                datasheetUrl = ds,
                keySpecs = specs,
            )
        }
    }

    /** Parses DigiKey Product Information v4 `productdetails` JSON response. */
    fun parseDigiKeyV4Json(body: String): List<ElectronicPartQuote> {
        val root = runCatching { jsonParser.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val prod = root["Product"]?.jsonObject ?: return emptyList()
        val mpn = prod["ManufacturerProductNumber"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (mpn.isEmpty()) return emptyList()
        val mfg = prod["Manufacturer"]?.jsonObject?.get("Name")?.jsonPrimitive?.contentOrNull.orEmpty()
        val desc = prod["Description"]?.jsonObject?.get("ProductDescription")?.jsonPrimitive?.contentOrNull.orEmpty()
        val ds = prod["DatasheetUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val status = prod["ProductStatus"]?.jsonObject?.get("Status")?.jsonPrimitive?.contentOrNull.orEmpty()
        val rohs = prod["Classifications"]?.jsonObject?.get("RohsStatus")?.jsonPrimitive?.contentOrNull.orEmpty()
        val specs = prod["Parameters"]?.jsonArray?.take(6)?.mapNotNull { p ->
            val name = p.jsonObject["ParameterText"]?.jsonPrimitive?.contentOrNull
            val v = p.jsonObject["ValueText"]?.jsonPrimitive?.contentOrNull
            if (name != null && v != null) "$name: $v" else null
        }.orEmpty()
        return listOf(
            ElectronicPartQuote(
                source = "DigiKey v4",
                mpn = mpn,
                manufacturer = mfg,
                description = desc,
                datasheetUrl = ds,
                lifecycleStatus = status,
                keySpecs = specs,
                rohsStatus = rohs,
            )
        )
    }

    /** Exports normalized SQLite relational/graph DDL linking all 4 layers (ready for Python or mobile). */
    fun exportSqliteSchemaDdl(): String = """
        -- OpenOBD AI Federated 4-Layer Vehicle Intelligence Schema (SQLite 3.x)
        PRAGMA foreign_keys = ON;

        CREATE TABLE IF NOT EXISTS vehicle_twins (
            twin_id TEXT PRIMARY KEY,
            indian_make TEXT NOT NULL,
            indian_models_csv TEXT NOT NULL,
            engine_codes_csv TEXT NOT NULL,
            chassis_hints_csv TEXT NOT NULL,
            global_twin_make TEXT NOT NULL,
            global_twin_model TEXT NOT NULL,
            charm_year_hint INTEGER,
            ecu_families_csv TEXT,
            oes_suppliers_csv TEXT
        );

        CREATE TABLE IF NOT EXISTS manual_sources (
            manual_id TEXT PRIMARY KEY,
            twin_id TEXT REFERENCES vehicle_twins(twin_id),
            source_kind TEXT NOT NULL CHECK(source_kind IN ('CHARM','CARDIAGN','IFIXIT','LOCAL_PDF')),
            model_year INTEGER,
            title TEXT NOT NULL,
            url_or_path TEXT NOT NULL,
            cached_sha256 TEXT
        );

        CREATE TABLE IF NOT EXISTS bus_signal_maps (
            signal_map_id TEXT PRIMARY KEY,
            twin_id TEXT REFERENCES vehicle_twins(twin_id),
            source_repo TEXT NOT NULL CHECK(source_repo IN ('OPENDBC','OBDB','CARUSPEX','HDS','OVCS_DBC')),
            asset_name TEXT NOT NULL,
            can_id_hex TEXT,
            ecu_tx_hex TEXT,
            signal_name TEXT
        );

        CREATE TABLE IF NOT EXISTS oem_parts (
            oem_part_no TEXT PRIMARY KEY,
            twin_id TEXT REFERENCES vehicle_twins(twin_id),
            system_group TEXT NOT NULL,
            oes_supplier TEXT,
            boodmo_lookup_url TEXT,
            notes TEXT
        );

        CREATE TABLE IF NOT EXISTS ic_components (
            mpn TEXT PRIMARY KEY,
            manufacturer TEXT NOT NULL,
            category TEXT NOT NULL,
            supply_voltage TEXT,
            package_type TEXT,
            pinout_summary TEXT,
            rohs_reach_status TEXT,
            datasheet_url TEXT
        );

        CREATE TABLE IF NOT EXISTS part_ic_links (
            oem_part_no TEXT NOT NULL REFERENCES oem_parts(oem_part_no),
            mpn TEXT NOT NULL REFERENCES ic_components(mpn),
            role TEXT NOT NULL,
            PRIMARY KEY (oem_part_no, mpn)
        );

        CREATE TABLE IF NOT EXISTS material_specs (
            pubchem_cid INTEGER PRIMARY KEY,
            name TEXT NOT NULL,
            formula TEXT,
            mol_weight REAL,
            automotive_use TEXT,
            ghs_summary TEXT,
            matweb_url TEXT
        );

        CREATE TABLE IF NOT EXISTS dtc_graph_edges (
            dtc_code TEXT NOT NULL,
            twin_id TEXT REFERENCES vehicle_twins(twin_id),
            manual_id TEXT REFERENCES manual_sources(manual_id),
            signal_map_id TEXT REFERENCES bus_signal_maps(signal_map_id),
            oem_part_no TEXT REFERENCES oem_parts(oem_part_no),
            mpn TEXT REFERENCES ic_components(mpn),
            PRIMARY KEY (dtc_code, twin_id, mpn)
        );

        CREATE INDEX IF NOT EXISTS idx_oem_parts_twin ON oem_parts(twin_id);
        CREATE INDEX IF NOT EXISTS idx_bus_maps_twin ON bus_signal_maps(twin_id);
        CREATE INDEX IF NOT EXISTS idx_dtc_edges_code ON dtc_graph_edges(dtc_code);
    """.trimIndent()

    /** Exports the active vehicle's federated 4-layer graph as clean JSON. */
    fun exportGraphJson(trace: FederatedVehicleTrace): String {
        val obj = buildJsonObject {
            put("vehicleLabel", trace.vehicleLabel)
            put("normalizedVin", trace.normalizedVin)
            trace.matchedTwin?.let { t ->
                put("indianGlobalTwin", buildJsonObject {
                    put("id", t.id)
                    put("indianMake", t.indianMake)
                    put("globalTwinMake", t.globalTwinMake)
                    put("globalTwinModel", t.globalTwinModel)
                    t.charmYearHint?.let { put("charmYearHint", it) }
                    put("engineCodes", buildJsonArray { t.engineCodes.forEach { add(JsonPrimitive(it)) } })
                    put("ecuFamilies", buildJsonArray { t.ecuFamilies.forEach { add(JsonPrimitive(it)) } })
                    put("oesSuppliers", buildJsonArray { t.oesSuppliers.forEach { add(JsonPrimitive(it)) } })
                })
            }
            put("layer1Manuals", trace.layer1ManualsSummary)
            put("layer2Bus", trace.layer2BusSummary)
            put("layer3Parts", trace.layer3PartsSummary)
            put("layer4Electronics", trace.layer4ElectronicsSummary)
            put("dtcToIcChains", buildJsonArray { trace.dtcToIcChains.forEach { add(JsonPrimitive(it)) } })
            put("linkedIcs", buildJsonArray {
                trace.relatedIcs.forEach { ic ->
                    add(buildJsonObject {
                        put("mpn", ic.partNumber)
                        put("manufacturer", ic.manufacturer)
                        put("category", ic.category)
                        put("supplyVoltage", ic.supplyVoltage)
                    })
                }
            })
            put("links", buildJsonObject {
                put("boodmoSearch", trace.externalLinks.boodmoSearchUrl)
                put("charmTwin", trace.externalLinks.charmTwinUrl)
                put("cardiagnTwin", trace.externalLinks.cardiagnTwinUrl)
                put("allDataSheet", trace.externalLinks.allDataSheetUrl)
                put("samacSys", trace.externalLinks.samacSysUrl)
                put("matWeb", trace.externalLinks.matWebUrl)
                put("ovcsDbc", trace.externalLinks.ovcsDbcUrl)
            })
        }
        return jsonParser.encodeToString(obj)
    }
}
