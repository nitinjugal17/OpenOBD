package com.example.openobd.domain.stack

import com.example.openobd.domain.opendbc.DbcFile
import kotlinx.serialization.Serializable
import java.util.Locale

enum class SystemPriority(val label: String, val queryHint: String) {
    ALL("All Systems", "service repair manual"),
    ECU_PINOUTS("ECU Pinouts", "ECM pinout connector"),
    POWERTRAIN_WIRING("Powertrain Wiring", "engine wiring diagram"),
    SENSOR_IC_DATASHEETS("Sensor & IC Datasheets", "sensor electrical diagram"),
}

@Serializable
data class SeededOemPartLink(
    val oemPartNo: String,
    val twinIds: List<String>,
    val systemGroup: String,
    val priority: String,
    val oesSupplier: String,
    val icMpns: List<String>,
    val dtcPrefixes: List<String>,
    val notes: String,
)

@Serializable
data class JoinedOemPartIcRow(
    val oemPartNo: String,
    val twinId: String,
    val systemGroup: String,
    val oesSupplier: String,
    val boodmoUrl: String,
    val notes: String,
    val linkedIcMpns: List<String>,
)

@Serializable
data class FederatedDbSummary(
    val dbPath: String = "",
    val dbSizeBytes: Long = 0L,
    val vehicleTwins: Int = 0,
    val manualSources: Int = 0,
    val busSignalMaps: Int = 0,
    val oemParts: Int = 0,
    val icComponents: Int = 0,
    val partIcLinks: Int = 0,
    val materialSpecs: Int = 0,
    val dtcGraphEdges: Int = 0,
) {
    val totalRows: Int
        get() = vehicleTwins + manualSources + busSignalMaps + oemParts + icComponents + partIcLinks + materialSpecs + dtcGraphEdges
}

@Serializable
enum class StackCollisionSeverity(val label: String) {
    CRITICAL("CRITICAL"),
    WARN("WARN"),
    INFO("INFO"),
}

@Serializable
data class StackCollisionFinding(
    val id: String,
    val category: String,
    val severity: StackCollisionSeverity,
    val title: String,
    val detail: String,
    val resolution: String,
)

/**
 * Pure-Kotlin OEM-Part ↔ Internal-IC seed table + cross-source **Collision & Mismatch Auditor**
 * checking CAN arbitration ID collisions (`commaai/opendbc` vs `OVCS`), year gaps, RHD/LHD
 * market differences, fuel mismatches, and addressing incompatibilities.
 */
object StackCollisionAndOemCatalog {

    val SEEDED_OEM_PART_LINKS: List<SeededOemPartLink> = listOf(
        SeededOemPartLink(
            oemPartNo = "Bosch ME17.9.61 / 33920-69L00",
            twinIds = listOf("maruti_swift_k12", "maruti_k15_suv"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Bosch / Denso",
            icMpns = listOf("TC1797", "L9788", "L9958", "TJA1042", "CJ125"),
            dtcPrefixes = listOf("P060", "P012", "P013", "P020", "P030", "U01"),
            notes = "K12M/K15B petrol ECM; 5V sensor rail, TriCore MCU + smart power stage + H-bridge throttle.",
        ),
        SeededOemPartLink(
            oemPartNo = "Marelli 6JF / 8DF (D13A)",
            twinIds = listOf("maruti_swift_k12", "maruti_k15_suv"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Magneti Marelli",
            icMpns = listOf("MPC5606B", "TJA1042", "LM2904", "L9958"),
            dtcPrefixes = listOf("P008", "P020", "P033", "P040", "U01"),
            notes = "1.3L DDiS/MultiJet diesel ECM; high-side injector stage, EGR H-bridge, VR crank op-amp.",
        ),
        SeededOemPartLink(
            oemPartNo = "Kefico/Bosch ME17.9.11",
            twinIds = listOf("hyundai_i20_kappa", "kia_seltos_sonet"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Bosch / Kefico",
            icMpns = listOf("TC1797", "L9788", "L9958", "TJA1042"),
            dtcPrefixes = listOf("P060", "P012", "P030", "U01"),
            notes = "Hyundai Kappa G4LA/G4LC petrol ECM (0x7E0); shares pinout family with global Accent/i20.",
        ),
        SeededOemPartLink(
            oemPartNo = "Bosch EDC17C53 / C57 (U2 CRDi)",
            twinIds = listOf("hyundai_i20_kappa", "hyundai_creta_verna", "kia_seltos_sonet"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Bosch",
            icMpns = listOf("TC1797", "CJ125", "L9958", "TJA1042", "TLF35584"),
            dtcPrefixes = listOf("P008", "P013", "P040", "P200", "U01"),
            notes = "1.4/1.5/1.6 U2 CRDi diesel ECM; wideband LSU 4.9 lambda + swirl/EGR H-bridge.",
        ),
        SeededOemPartLink(
            oemPartNo = "Keihin 37820 PGM-FI",
            twinIds = listOf("honda_city_amaze", "honda_civic_crv"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Keihin / Denso",
            icMpns = listOf("TJA1042", "L9958", "CJ125", "LM2904", "BTS50055"),
            dtcPrefixes = listOf("P012", "P013", "P030", "P048", "U01"),
            notes = "Honda 29-bit VCAN (0x18DA10F1) ECM used across City/Jazz/WR-V/Civic/CR-V.",
        ),
        SeededOemPartLink(
            oemPartNo = "Bosch EDC17C58 (Honda i-DTEC)",
            twinIds = listOf("honda_city_amaze"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Bosch",
            icMpns = listOf("TC1797", "CJ125", "TJA1042", "L9958"),
            dtcPrefixes = listOf("P008", "P013", "P040", "P246"),
            notes = "1.5L N15A1 diesel ECM; shares Bosch TriCore architecture.",
        ),
        SeededOemPartLink(
            oemPartNo = "Bosch ME17.9.71 / MG1 (Revotron)",
            twinIds = listOf("tata_revotron_kryotec"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Bosch",
            icMpns = listOf("TC1797", "TC275", "TLF35584", "TJA1042", "L9958"),
            dtcPrefixes = listOf("P060", "P023", "P012", "U01"),
            notes = "Tata 1.2T Revotron petrol ECM (MG1 uses AURIX TC275 + TLF35584 safety SBC).",
        ),
        SeededOemPartLink(
            oemPartNo = "Bosch EDC17C55 / C63 / MD1 (mHawk)",
            twinIds = listOf("mahindra_mhawk_mstallion", "tata_revotron_kryotec"),
            systemGroup = "ECU / Engine Management",
            priority = SystemPriority.ECU_PINOUTS.name,
            oesSupplier = "Bosch",
            icMpns = listOf("TC1797", "TC275", "TLF35584", "CJ125", "TJA1042"),
            dtcPrefixes = listOf("P008", "P040", "P060", "P200", "U01"),
            notes = "Mahindra mHawk & Tata Kryotec diesel Bosch EDC17/MD1 family.",
        ),
        SeededOemPartLink(
            oemPartNo = "Denso 89661 Engine Control",
            twinIds = listOf("toyota_innova_fortuner"),
            systemGroup = "Powertrain Wiring",
            priority = SystemPriority.POWERTRAIN_WIRING.name,
            oesSupplier = "Denso",
            icMpns = listOf("TJA1042", "TJA1050", "L9958", "CJ125", "LM2904"),
            dtcPrefixes = listOf("P011", "P013", "P030", "P060", "U01"),
            notes = "Toyota IMV/GD-FTV/Corolla Denso engine control harnesses; extensive opendbc coverage.",
        ),
        SeededOemPartLink(
            oemPartNo = "Bosch LSU 4.9 / 0 258 017 xxx",
            twinIds = listOf("maruti_swift_k12", "hyundai_i20_kappa", "honda_city_amaze", "vw_skoda_mqb_a0", "tata_revotron_kryotec"),
            systemGroup = "Sensors / Switches / Relays",
            priority = SystemPriority.SENSOR_IC_DATASHEETS.name,
            oesSupplier = "Bosch",
            icMpns = listOf("CJ125", "L9788"),
            dtcPrefixes = listOf("P013", "P014", "P015", "P017", "P223", "P224"),
            notes = "Wideband 5-wire O2 lambda sensor; pump current & Nernst cell driven by Bosch CJ125 IC.",
        ),
        SeededOemPartLink(
            oemPartNo = "Bosch HFM5 / Denso MAF Sensor",
            twinIds = listOf("hyundai_creta_verna", "toyota_innova_fortuner", "mahindra_mhawk_mstallion", "vw_skoda_mqb_a0"),
            systemGroup = "Sensors / Switches / Relays",
            priority = SystemPriority.SENSOR_IC_DATASHEETS.name,
            oesSupplier = "Bosch / Denso",
            icMpns = listOf("LM2904", "MLX90316"),
            dtcPrefixes = listOf("P010", "P011", "P017"),
            notes = "5V/12V hot-film mass airflow + NTC IAT; analog voltage conditioned by op-amp stage.",
        ),
        SeededOemPartLink(
            oemPartNo = "Bosch iBooster Gen2 / ABS Node",
            twinIds = listOf("vw_skoda_mqb_a0", "toyota_innova_fortuner", "honda_civic_crv"),
            systemGroup = "ABS / Braking / Chassis",
            priority = SystemPriority.POWERTRAIN_WIRING.name,
            oesSupplier = "Bosch",
            icMpns = listOf("TC275", "TLF35584", "TJA1042", "DRV8701", "MLX90316"),
            dtcPrefixes = listOf("C00", "C01", "U01", "U04"),
            notes = "Electromechanical brake booster (OVCS MIT DBC available for CAN signal comparison).",
        ),
    )

    /** Detects CAN arbitration ID collisions & overlapping message definitions across two DBC files. */
    fun auditDbcCollisions(primary: DbcFile, secondary: DbcFile): List<StackCollisionFinding> {
        if (primary.name.equals(secondary.name, ignoreCase = true)) return emptyList()
        val findings = mutableListOf<StackCollisionFinding>()
        val sharedIds = primary.messagesByAddress.keys.intersect(secondary.messagesByAddress.keys).sorted()
        for (addr in sharedIds.take(12)) {
            val mA = primary.messagesByAddress[addr] ?: continue
            val mB = secondary.messagesByAddress[addr] ?: continue
            val hex = "0x${addr.toString(16).uppercase(Locale.US)}"
            val nameDiff = !mA.name.equals(mB.name, ignoreCase = true)
            val dlcDiff = mA.size != mB.size
            val extDiff = mA.isExtended != mB.isExtended
            val sigOverlap = mA.signals.any { sA ->
                mB.signals.any { sB ->
                    val aEnd = sA.startBit + sA.size
                    val bEnd = sB.startBit + sB.size
                    sA.startBit < bEnd && sB.startBit < aEnd && !sA.name.equals(sB.name, ignoreCase = true)
                }
            }
            if (nameDiff || dlcDiff || extDiff || sigOverlap) {
                val sev = if (dlcDiff || extDiff || sigOverlap) StackCollisionSeverity.CRITICAL else StackCollisionSeverity.WARN
                findings += StackCollisionFinding(
                    id = "dbc_${primary.name}_${secondary.name}_$hex",
                    category = "CAN ID Collision",
                    severity = sev,
                    title = "Arbitration ID $hex collision (${primary.name} vs ${secondary.name})",
                    detail = "${primary.name}: '${mA.name}' (DLC ${mA.size}, ${mA.signals.size} sigs) vs " +
                        "${secondary.name}: '${mB.name}' (DLC ${mB.size}, ${mB.signals.size} sigs)" +
                        if (sigOverlap) " — overlapping bit-ranges!" else "",
                    resolution = "Do NOT merge both DBCs on the same bus channel; assign per-bus source filter before decoding.",
                )
            }
        }
        if (sharedIds.isEmpty()) {
            findings += StackCollisionFinding(
                id = "dbc_clean_${primary.name}_${secondary.name}",
                category = "CAN Check",
                severity = StackCollisionSeverity.INFO,
                title = "No CAN ID collisions (${primary.name} vs ${secondary.name})",
                detail = "Checked ${primary.messageCount} vs ${secondary.messageCount} messages — 0 overlapping arbitration IDs.",
                resolution = "Safe to inspect side-by-side (verify bus baud rate & extended 29-bit flags).",
            )
        }
        return findings
    }

    /** Checks cross-source model-year, market (RHD/LHD), fuel, and addressing mismatches. */
    fun auditVehicleAndSourceMismatches(
        vehicleLabel: String,
        requestedYear: Int?,
        manualSourceName: String,
        matchedManualYear: Int?,
        twin: IndianGlobalTwin?,
        detectedFuel: String,
        opendbcSampleNames: List<String>,
        isHondaPlatform: Boolean,
    ): List<StackCollisionFinding> {
        val out = mutableListOf<StackCollisionFinding>()

        // 1. Model year gap vs archive coverage
        if (requestedYear != null && matchedManualYear != null) {
            val gap = kotlin.math.abs(requestedYear - matchedManualYear)
            if (gap > 0) {
                out += StackCollisionFinding(
                    id = "year_gap_${requestedYear}_$matchedManualYear",
                    category = "Year Mismatch",
                    severity = if (gap >= 3) StackCollisionSeverity.WARN else StackCollisionSeverity.INFO,
                    title = "Model Year Gap: Requested $requestedYear vs $manualSourceName $matchedManualYear ($gap yr)",
                    detail = "Connector pinouts & ECU revisions often shift mid-generation across $gap years.",
                    resolution = "Switch archive to LEMON (1960–2025) for exact MY $requestedYear coverage, or verify wire colors on harness.",
                )
            } else {
                out += StackCollisionFinding(
                    id = "year_exact_$requestedYear",
                    category = "Year Match",
                    severity = StackCollisionSeverity.INFO,
                    title = "Exact Model Year Match: MY $requestedYear ($manualSourceName)",
                    detail = "Matched manual archive year aligns with the vehicle's model year.",
                    resolution = "Still confirm regional trim & engine code before probing.",
                )
            }
        }

        // 2. Indian RHD vs US/CA LHD manual archive market mismatch
        val isIndianVehicle = vehicleLabel.contains("india", true) ||
            vehicleLabel.contains("maruti", true) ||
            vehicleLabel.contains("tata", true) ||
            vehicleLabel.contains("mahindra", true) ||
            twin != null
        if (isIndianVehicle) {
            out += StackCollisionFinding(
                id = "market_rhd_lhd",
                category = "Market / RHD",
                severity = StackCollisionSeverity.WARN,
                title = "Indian RHD vs US/Canada LHD Reference Archive",
                detail = "CHARM & LEMON host US/CA LHD manuals; Indian-market models mirror steering column, firewall & fusebox routing (and may differ on emission gear).",
                resolution = "Verify pin numbering on the physical connector; cross-check part numbers on boodmo (RHD) before ordering.",
            )
        }

        // 3. Fuel / powertrain mismatch against opendbc file names
        val fuelLow = detectedFuel.lowercase(Locale.US)
        val isDiesel = fuelLow.contains("diesel") ||
            listOf("d13a", "i-dtec", "crdi", "mhawk", "kryotec", "gd-ftv", "k9k").any { vehicleLabel.lowercase(Locale.US).contains(it) }
        if (isDiesel && opendbcSampleNames.any { it.contains("hybrid", true) || it.contains("ev", true) || it.contains("phev", true) }) {
            out += StackCollisionFinding(
                id = "fuel_dbc_mismatch",
                category = "Fuel / DBC Mismatch",
                severity = StackCollisionSeverity.CRITICAL,
                title = "Diesel Vehicle Matched to Hybrid/EV DBC",
                detail = "Matched DBCs (${opendbcSampleNames.take(2).joinToString(", ")}) target hybrid/EV powertrains while vehicle indicates diesel.",
                resolution = "Ignore hybrid-only battery/inverter signals; select a combustion or UDS 0x7E0 diesel profile.",
            )
        }

        // 4. Honda 29-bit VCAN vs standard 11-bit addressing note
        if (isHondaPlatform) {
            out += StackCollisionFinding(
                id = "addr_honda_29bit",
                category = "Addressing",
                severity = StackCollisionSeverity.INFO,
                title = "Honda 29-bit VCAN (0x18DAxxF1) vs Standard 11-bit (0x7E0)",
                detail = "Many Asian/Indian cars use 11-bit UDS (0x7E0/0x760), while Honda HDS uses 29-bit VCAN addressing.",
                resolution = "Use Honda HDS suite for body/ABS/SRS modules; verify transceiver IC (TJA1042/TJA1050) on CANH/CANL.",
            )
        }

        // 5. Blocked external catalogs honest reminder
        out += StackCollisionFinding(
            id = "ext_403_shareback",
            category = "External Sources",
            severity = StackCollisionSeverity.INFO,
            title = "cardiagn.com / AllDataSheet / SamacSys / MatWeb require Browser Share-Back",
            detail = "Those hosts return HTTP 403 to automated clients. LEMON (1960–2025) & CHARM (1982–2014) auto-fetch directly.",
            resolution = "Save PDFs/images in Chrome → tap Share → OpenOBD AI to index them into the Offline Vault & SQLite DB.",
        )

        return out
    }
}
