package com.example.openobd.domain.car3d

import com.example.openobd.domain.obd.EcuModuleScanStatus
import com.example.openobd.domain.obd.FullVehicleScanReport

enum class CableBusType(val label: String) {
    POWER_12V("+12V Power"),
    GROUND("Ground / GND"),
    CAN_HS("HS-CAN (500k)"),
    CAN_BODY("Body / MS-CAN"),
    OBD_DIAG("OBD-II Diag"),
    HV_DC("HV Bus"),
}

enum class CableHealthState(val label: String) {
    OK("OK"),
    HIGH_LOAD("HIGH LOAD"),
    DROP_WARN("V-DROP"),
    FAULT("FAULT"),
    OFFLINE("OFF"),
}

enum class NodeConnectivityState(val label: String) {
    ONLINE("ONLINE"),
    FAULT("FAULT"),
    NO_RESPONSE("NO RESP"),
    BUS_ONLY("UNSCANNED"),
    OFFLINE("OFFLINE"),
}

data class ElectricalCableEdge(
    val id: String,
    val label: String,
    val fromNodeId: String,
    val toNodeId: String,
    val busType: CableBusType,
    val wireGaugeLabel: String, // e.g. "10 AWG (5.2 mm²)"
    val fuseRatingA: Int?,
    val voltageV: Double?,
    val currentA: Double?,
    val powerW: Double?,
    val basis: ValueBasis,
    val health: CableHealthState,
    val issueHint: String,
)

data class ElectricalHarnessNode(
    val id: String,
    val shortName: String,
    val fullName: String,
    val ecuAddress: String?,
    val normX: Float, // 0..1 layout coordinate inside schematic
    val normY: Float,
    val connectivity: NodeConnectivityState,
    val voltageV: Double?,
    val currentA: Double?,
    val powerW: Double?,
    val partId: Car3dPartId?,
    val note: String,
)

data class ElectricalTopologySnapshot(
    val nodes: List<ElectricalHarnessNode>,
    val cables: List<ElectricalCableEdge>,
    val adapterLinkLabel: String,
    val protocolLabel: String,
    val totalCurrentA: Double?,
    val totalPowerW: Double?,
    val busVoltageV: Double?,
    val harnessDropV: Double?,
    val alternatorCapacityA: Double,
    val headroomPct: Double?,
    val onlineModuleCount: Int,
    val totalScannedModules: Int,
    val chargingStatusLabel: String,
    val isChargingActive: Boolean = false,
    val ampsGeneratedA: Double? = null,
    val netBatteryCurrentA: Double? = null,
    val crankWatchStatus: String? = null,
    val isCoolingActive: Boolean = false,
    val isCoolingStatusLabel: String = "OFF",
    val resolvedHeadlightsOn: Boolean = false,
    val resolvedInteriorLightsOn: Boolean = false,
    val resolvedAcOn: Boolean = false,
    val resolvedAcFanLevel: Int = 0,
    val resolvedMultimediaOn: Boolean = false,
    val resolvedRearDefogOn: Boolean = false,
    val hasLiveVehicle: Boolean,
    val summaryIssues: List<String>,
)

/**
 * Pure-Kotlin builder for the all-in-one automotive electrical cable, amperage,
 * fuse/wire-gauge, and OBD-II / CAN-bus connectivity schematic.
 */
object ElectricalCableTopologyBuilder {

    fun build(
        scene: Car3dSceneSnapshot,
        fullScanReport: FullVehicleScanReport?,
        adapterLinkLabel: String,
        protocolLabel: String,
        liveElectricalSnapshot: com.example.openobd.domain.electrical.LiveElectricalSnapshot? = null,
    ): ElectricalTopologySnapshot {
        val power = scene.powerBreakdown
        val hasLive = liveElectricalSnapshot?.hasLiveVehicle ?: power.hasLiveVehicle
        val busV = liveElectricalSnapshot?.busVoltageV ?: power.busVoltageV
        val dropV = liveElectricalSnapshot?.harnessDropV ?: power.harnessDropV
        val dropHigh = (dropV ?: 0.0) >= 0.45
        val effectiveTotalA = liveElectricalSnapshot?.ampsUsedA?.takeIf { hasLive } ?: power.totalCurrentA
        val effectiveTotalW = liveElectricalSnapshot?.wattsUsedW?.takeIf { hasLive } ?: power.totalPowerW
        val effectiveHeadroomPct = liveElectricalSnapshot?.headroomPct?.takeIf { hasLive } ?: power.headroomPct
        val effectiveAltCapA = liveElectricalSnapshot?.alternatorCapacityA ?: power.alternatorCapacityA
        val effectiveChargeLabel = liveElectricalSnapshot?.altState?.label?.takeIf { hasLive } ?: power.chargingStatusLabel
        val effectiveChargingActive = if (liveElectricalSnapshot != null && hasLive) {
            (liveElectricalSnapshot.ampsGeneratedA ?: 0.0) > 0.5
        } else power.isChargingActive
        val effectiveGenA = liveElectricalSnapshot?.ampsGeneratedA?.takeIf { hasLive }
        val effectiveNetBattA = liveElectricalSnapshot?.netBatteryCurrentA?.takeIf { hasLive } ?: power.netBatteryCurrentA

        fun ampsFor(id: String): Double? = power.items.firstOrNull { it.id == id }?.currentA
        fun wattsFor(id: String): Double? = power.items.firstOrNull { it.id == id }?.powerW

        fun moduleStatus(txHeader: String, fallbackPartId: Car3dPartId): NodeConnectivityState {
            if (!scene.isConnected) return NodeConnectivityState.OFFLINE
            val normalizedTx = txHeader.uppercase(java.util.Locale.US).removePrefix("0X")
            val alt29Bit = when (normalizedTx) {
                "7E0" -> "18DA10F1"
                "7E1" -> "18DA18F1"
                "7E3", "7B0" -> "18DA58F1"
                "7E4", "7E6" -> "18DAEFF1"
                "7E5" -> "18DAE7F1"
                "760" -> "18DA28F1"
                "730" -> "18DA30F1"
                "720" -> "18DA60F1"
                "7A0" -> "18DA40F1"
                "7C4" -> "18DA42F1"
                else -> ""
            }
            val mod = fullScanReport?.modules?.firstOrNull { m ->
                val mh = m.module.txHeader.uppercase(java.util.Locale.US).removePrefix("0X")
                mh == normalizedTx || (alt29Bit.isNotEmpty() && mh == alt29Bit)
            }
            val part = scene.partById(fallbackPartId)
            return when {
                mod?.status == EcuModuleScanStatus.FAULTS_FOUND -> NodeConnectivityState.FAULT
                mod?.status == EcuModuleScanStatus.CLEAN -> NodeConnectivityState.ONLINE
                mod?.status == EcuModuleScanStatus.NO_RESPONSE -> NodeConnectivityState.NO_RESPONSE
                (part?.relatedDtcs?.isNotEmpty() == true) -> NodeConnectivityState.FAULT
                normalizedTx == "7E0" -> NodeConnectivityState.ONLINE // ECM responds to OBD-II live stream
                else -> NodeConnectivityState.BUS_ONLY
            }
        }

        val isEv = scene.fuelType.isElectricDrive && !scene.fuelType.isHybrid
        val isHv = scene.fuelType.isHighVoltageRelevant || scene.hybridSocPct != null
        val is29BitCan = protocolLabel.contains("29/", ignoreCase = true) ||
            protocolLabel.contains("29-BIT", ignoreCase = true) ||
            protocolLabel.contains("29 BIT", ignoreCase = true) ||
            scene.partById(Car3dPartId.ENGINE_BLOCK)?.ecuAddress?.contains("18DA") == true

        val ecmA = ampsFor("ecm_ign")
        val fuelA = if (isEv) ampsFor("bms_dcdc") else ampsFor("fuel_sys")
        val coolA = ampsFor("cooling")
        val epsA = ampsFor("eps")
        val absA = ampsFor("abs")
        val acA = ampsFor("ac_climate")
        val bcmA = ampsFor("bcm")
        val headlightsA = ampsFor("headlights")
        val defogA = ampsFor("rear_defog")
        val lightsA = ampsFor("interior_lights")
        val mediaA = ampsFor("multimedia")
        val doorsA = ampsFor("doors_locks")
        val ipcA = ampsFor("ipc")

        val bcmTotalA = if (hasLive) (bcmA ?: 0.0) + (headlightsA ?: 0.0) + (defogA ?: 0.0) else null
        val bcmTotalW = if (hasLive) (wattsFor("bcm") ?: 0.0) + (wattsFor("headlights") ?: 0.0) + (wattsFor("rear_defog") ?: 0.0) else null

        val nodes = buildList {
            // Row 1: Power Supply & OBD Gateway
            add(ElectricalHarnessNode("batt", "12V BATT", "12V Battery & Alt/DC-DC", null, 0.14f, 0.11f, if (hasLive) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, effectiveTotalA, effectiveTotalW, Car3dPartId.BATTERY_12V_ALT, effectiveChargeLabel))
            add(ElectricalHarnessNode("fuse", "FUSE BOX", "Main Power Distribution", null, 0.46f, 0.11f, if (hasLive) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, effectiveTotalA, effectiveTotalW, null, "Feeds all 12V rails & relays"))
            add(ElectricalHarnessNode("obd", "OBD-II", "DLC 16-Pin (P6/14/16/4-5)", if (is29BitCan) "0x18DB33F1" else "0x7DF", 0.80f, 0.11f, if (scene.isConnected) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, null, null, null, "$adapterLinkLabel · $protocolLabel"))
            // Row 2: Engine Bay & Thermal / Climate
            add(ElectricalHarnessNode("ecm", if (isEv) "VCU" else "ECM", "Engine Control Module", if (is29BitCan) "0x18DA10F1→18DAF110" else "0x7E0→7E8", 0.13f, 0.31f, moduleStatus("7E0", Car3dPartId.ECU_POWERTRAIN_ECM), busV, ecmA, wattsFor("ecm_ign"), Car3dPartId.ECU_POWERTRAIN_ECM, "Primary powertrain controller"))
            add(ElectricalHarnessNode("fuel", if (isEv) "HV BMS" else "FUEL/INJ", if (isEv) "HV BMS & DC-DC" else "Fuel Pump & Injectors", if (isEv) "0x7E4→7EC" else null, 0.37f, 0.31f, if (isEv) moduleStatus("7E4", Car3dPartId.HV_BATTERY_BMS) else if (hasLive) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, fuelA, if (isEv) wattsFor("bms_dcdc") else wattsFor("fuel_sys"), if (isEv) Car3dPartId.HV_BATTERY_BMS else Car3dPartId.FUEL_INJECTION, if (isEv) (scene.hybridSocPct?.let { "Traction pack SOC ${it.toInt()}%" } ?: "Traction pack SOC --") else "Fuel rail / pump relay"))
            add(ElectricalHarnessNode("cool", "FAN/ECT", "Radiator Cooling Fan", null, 0.62f, 0.31f, if (hasLive) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, coolA, wattsFor("cooling"), Car3dPartId.COOLING_RADIATOR, "Cooling: ${scene.isCoolingStatusLabel}"))
            add(ElectricalHarnessNode("ac", "A/C UNIT", "A/C Compressor & Blower", "0x7A0", 0.87f, 0.31f, if (hasLive) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, acA, wattsFor("ac_climate"), Car3dPartId.AC_CLIMATE_UNIT, scene.acStatusLabel))
            // Row 3: Chassis & Body Actuators
            add(ElectricalHarnessNode("abs", "ABS/ESP", "ABS / Stability Control", "0x760→768", 0.13f, 0.51f, moduleStatus("760", Car3dPartId.ABS_ESP_MODULE), busV, absA, wattsFor("abs"), Car3dPartId.ABS_ESP_MODULE, "Chassis brake hydraulics"))
            add(ElectricalHarnessNode("eps", "EPS", "Electric Power Steering", "0x730→738", 0.37f, 0.51f, moduleStatus("730", Car3dPartId.EPS_STEERING), busV, epsA, wattsFor("eps"), Car3dPartId.EPS_STEERING, "High-current steering rack"))
            add(ElectricalHarnessNode("bcm", "BCM/LGT", "Body Control & Ext Lights", "0x7A0→7A8", 0.62f, 0.51f, moduleStatus("7A0", Car3dPartId.CABIN_HVAC_BCM), busV, bcmTotalA, bcmTotalW, Car3dPartId.CABIN_HVAC_BCM, "DRL/Headlights, defog & relays"))
            add(ElectricalHarnessNode("doors", "DOORS", "Door Locks & Latches", "0x7A0", 0.87f, 0.51f, if (!scene.isConnected) NodeConnectivityState.OFFLINE else if (scene.doorLockLabel == "READ-ONLY") NodeConnectivityState.NO_RESPONSE else NodeConnectivityState.ONLINE, busV, doorsA, wattsFor("doors_locks"), Car3dPartId.DOORS_AND_LOCKS, "Doors: ${scene.doorLockLabel}"))
            // Row 4: Cabin Lighting, Cluster & Multimedia
            add(ElectricalHarnessNode("lights", "INT LGT", "Interior Cabin Lights", null, 0.25f, 0.71f, if (hasLive) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, lightsA, wattsFor("interior_lights"), Car3dPartId.INTERIOR_LIGHTING, "Cabin lights: ${scene.interiorLightsLabel}"))
            add(ElectricalHarnessNode("ipc", "IPC/ADAS", "Cluster & ADAS", "0x720→728", 0.54f, 0.71f, moduleStatus("720", Car3dPartId.INSTRUMENT_CLUSTER_ADAS), busV, ipcA, wattsFor("ipc"), Car3dPartId.INSTRUMENT_CLUSTER_ADAS, "Gauges & driver alerts"))
            add(ElectricalHarnessNode("media", "MEDIA", "Multimedia & Audio", "0x720", 0.82f, 0.71f, if (hasLive) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, mediaA, wattsFor("multimedia"), Car3dPartId.MULTIMEDIA_AUDIO, "Audio: ${scene.multimediaLabel}"))
            // Row 5: Safety (SRS/Airbag), Exterior Lighting (LCM), Central Gateway & OBC/DC-DC
            val srsState = if (!scene.isConnected) NodeConnectivityState.OFFLINE else if ((scene.partById(Car3dPartId.SRS_AIRBAG)?.relatedDtcs?.isNotEmpty() == true) || scene.srsStatusLabel.contains("DTC")) NodeConnectivityState.FAULT else moduleStatus("7E3", Car3dPartId.SRS_AIRBAG)
            add(ElectricalHarnessNode("srs", "SRS/AIR", "Airbag & Restraints", "0x7E3 / 7B0", 0.14f, 0.90f, srsState, busV, if (hasLive) 0.6 else null, if (hasLive && busV != null) 0.6 * busV else null, Car3dPartId.SRS_AIRBAG, "SRS: ${scene.srsStatusLabel}"))
            add(ElectricalHarnessNode("lcm", "EXT LGT", "Exterior Lighting / LCM", "0x7A0 / 7C4", 0.40f, 0.90f, moduleStatus("7C4", Car3dPartId.EXTERIOR_LIGHTING_LCM), busV, headlightsA, wattsFor("headlights"), Car3dPartId.EXTERIOR_LIGHTING_LCM, "Lights: ${scene.exteriorLightsLabel}"))
            add(ElectricalHarnessNode("gw", "CAN GW", "Central Gateway", if (is29BitCan) "0x18DB33F1 (29-bit)" else "0x710 / 7DF", 0.66f, 0.90f, if (scene.isConnected) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, busV, if (hasLive) 0.5 else null, if (hasLive && busV != null) 0.5 * busV else null, Car3dPartId.GATEWAY_CAN_GW, "${scene.gatewayStatusLabel} · ${scene.totalDiscoveredEcuCount} ECUs"))
            if (isHv) {
                add(ElectricalHarnessNode("obc", "OBC/DCDC", "Charger & DC-DC", "0x7E5 / 764", 0.90f, 0.90f, moduleStatus("7E5", Car3dPartId.OBC_CHARGER_DCDC), busV, if (hasLive) 1.5 else null, if (hasLive && busV != null) 1.5 * busV else null, Car3dPartId.OBC_CHARGER_DCDC, "BMS: ${scene.bmsStatusLabel}"))
            }
        }

        fun cableHealth(amps: Double?, fuseA: Int?, nodeState: NodeConnectivityState, isObdCable: Boolean = false): CableHealthState = when {
            !hasLive && !scene.isConnected -> CableHealthState.OFFLINE
            isObdCable && dropHigh -> CableHealthState.DROP_WARN
            nodeState == NodeConnectivityState.FAULT -> CableHealthState.FAULT
            amps != null && fuseA != null && amps >= fuseA * 0.78 -> CableHealthState.HIGH_LOAD
            else -> CableHealthState.OK
        }

        val cables = buildList {
            add(
                ElectricalCableEdge(
                    id = "c_main_feed",
                    label = "Main B+ Feed (Alt/Batt → Fuse)",
                    fromNodeId = "batt",
                    toNodeId = "fuse",
                    busType = CableBusType.POWER_12V,
                    wireGaugeLabel = "4 AWG (21 mm²)",
                    fuseRatingA = 120,
                    voltageV = busV,
                    currentA = power.totalCurrentA,
                    powerW = power.totalPowerW,
                    basis = power.basis,
                    health = when {
                        !hasLive -> CableHealthState.OFFLINE
                        dropHigh -> CableHealthState.DROP_WARN
                        (power.totalCurrentA ?: 0.0) >= power.alternatorCapacityA * 0.85 -> CableHealthState.HIGH_LOAD
                        else -> CableHealthState.OK
                    },
                    issueHint = if (dropHigh) String.format(java.util.Locale.US, "Harness voltage drop %.2fV — check main ground strap & B+ terminal.", dropV ?: 0.0) else "Check battery terminal torque and alternator output if voltage dips under load.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_obd_dlc",
                    label = "OBD-II DLC (Pin 16 +12V · Pin 6/14 CAN)",
                    fromNodeId = "fuse",
                    toNodeId = "obd",
                    busType = CableBusType.OBD_DIAG,
                    wireGaugeLabel = "20 AWG (0.5 mm²)",
                    fuseRatingA = 10,
                    voltageV = busV,
                    currentA = if (scene.isConnected) 0.15 else null,
                    powerW = if (busV != null && scene.isConnected) busV * 0.15 else null,
                    basis = if (scene.isConnected) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    health = cableHealth(if (scene.isConnected) 0.15 else null, 10, NodeConnectivityState.ONLINE, isObdCable = true),
                    issueHint = if (dropHigh) "Pin 16 vs ECU 0142 differs by >0.45V — clean Pin 4/5 ground or fuse." else "CAN-H/L termination should measure ~60 Ω (key off, battery disconnected).",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_ecm",
                    label = "ECM Power & Ignition Rail",
                    fromNodeId = "fuse",
                    toNodeId = "ecm",
                    busType = CableBusType.CAN_HS,
                    wireGaugeLabel = "14 AWG (2.1 mm²)",
                    fuseRatingA = 20,
                    voltageV = busV,
                    currentA = ecmA,
                    powerW = wattsFor("ecm_ign"),
                    basis = power.basis,
                    health = cableHealth(ecmA, 20, moduleStatus("7E0", Car3dPartId.ECU_POWERTRAIN_ECM)),
                    issueHint = "Main relay + HS-CAN 500 kbps link powering ECM, ignition coils & sensors.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_fuel",
                    label = if (isEv) "HV BMS Low-Voltage Feed" else "Fuel Pump & Injector Harness",
                    fromNodeId = "fuse",
                    toNodeId = "fuel",
                    busType = if (isHv && isEv) CableBusType.HV_DC else CableBusType.POWER_12V,
                    wireGaugeLabel = "14 AWG (2.1 mm²)",
                    fuseRatingA = 20,
                    voltageV = busV,
                    currentA = fuelA,
                    powerW = if (isEv) wattsFor("bms_dcdc") else wattsFor("fuel_sys"),
                    basis = power.basis,
                    health = cableHealth(fuelA, 20, if (isEv) moduleStatus("7E4", Car3dPartId.HV_BATTERY_BMS) else NodeConnectivityState.ONLINE),
                    issueHint = if (isEv) "Supports HV contactor coils & thermal pump." else "Check fuel pump relay & injector ground if rail pressure drops or P020x occurs.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_fan",
                    label = "Radiator Cooling Fan Power",
                    fromNodeId = "fuse",
                    toNodeId = "cool",
                    busType = CableBusType.POWER_12V,
                    wireGaugeLabel = "10 AWG (5.2 mm²)",
                    fuseRatingA = 40,
                    voltageV = busV,
                    currentA = coolA,
                    powerW = wattsFor("cooling"),
                    basis = power.basis,
                    health = cableHealth(coolA, 40, NodeConnectivityState.ONLINE),
                    issueHint = "High-current fan relay — inspect for melted connector pins when running hot.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_abs",
                    label = "ABS / ESP Pump + HS-CAN",
                    fromNodeId = "ecm",
                    toNodeId = "abs",
                    busType = CableBusType.CAN_HS,
                    wireGaugeLabel = "12 AWG (3.3 mm²)",
                    fuseRatingA = 30,
                    voltageV = busV,
                    currentA = absA,
                    powerW = wattsFor("abs"),
                    basis = power.basis,
                    health = cableHealth(absA, 30, moduleStatus("760", Car3dPartId.ABS_ESP_MODULE)),
                    issueHint = "Twin 30A/40A pump feed + wheel speed sensor twisted pair.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_eps",
                    label = "EPS High-Current Rack Feed",
                    fromNodeId = "fuse",
                    toNodeId = "eps",
                    busType = CableBusType.POWER_12V,
                    wireGaugeLabel = "8 AWG (8.4 mm²)",
                    fuseRatingA = 60,
                    voltageV = busV,
                    currentA = epsA,
                    powerW = wattsFor("eps"),
                    basis = power.basis,
                    health = cableHealth(epsA, 60, moduleStatus("730", Car3dPartId.EPS_STEERING)),
                    issueHint = "Peak steering torque draws 40–60 A briefly; weak batteries trigger EPS warnings first.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_ac",
                    label = "A/C Compressor & Climate Blower",
                    fromNodeId = "fuse",
                    toNodeId = "ac",
                    busType = CableBusType.POWER_12V,
                    wireGaugeLabel = "12 AWG (3.3 mm²)",
                    fuseRatingA = 25,
                    voltageV = busV,
                    currentA = acA,
                    powerW = wattsFor("ac_climate"),
                    basis = power.basis,
                    health = cableHealth(acA, 25, NodeConnectivityState.ONLINE),
                    issueHint = "Compressor clutch relay + blower resistor/MOSFET — high current on Fan Lv 4.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_bcm",
                    label = "BCM, Ext Lights & Defog Bus",
                    fromNodeId = "fuse",
                    toNodeId = "bcm",
                    busType = CableBusType.CAN_BODY,
                    wireGaugeLabel = "12 AWG (3.3 mm²)",
                    fuseRatingA = 35,
                    voltageV = busV,
                    currentA = bcmTotalA,
                    powerW = bcmTotalW,
                    basis = power.basis,
                    health = cableHealth(bcmTotalA, 35, moduleStatus("7A0", Car3dPartId.CABIN_HVAC_BCM)),
                    issueHint = "Exterior lighting relays and rear defogger grid draw significant current.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_doors",
                    label = "Doors & Central Lock Harness",
                    fromNodeId = "bcm",
                    toNodeId = "doors",
                    busType = CableBusType.CAN_BODY,
                    wireGaugeLabel = "16 AWG (1.3 mm²)",
                    fuseRatingA = 20,
                    voltageV = busV,
                    currentA = doorsA,
                    powerW = wattsFor("doors_locks"),
                    basis = power.basis,
                    health = cableHealth(doorsA, 20, if (scene.doorLockLabel == "READ-ONLY") NodeConnectivityState.NO_RESPONSE else NodeConnectivityState.ONLINE),
                    issueHint = "Door jamb rubber boot wires flex on every open/close — check for broken strands.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_lights",
                    label = "Interior Dome & Ambient Lighting",
                    fromNodeId = "bcm",
                    toNodeId = "lights",
                    busType = CableBusType.POWER_12V,
                    wireGaugeLabel = "20 AWG (0.5 mm²)",
                    fuseRatingA = 10,
                    voltageV = busV,
                    currentA = lightsA,
                    powerW = wattsFor("interior_lights"),
                    basis = power.basis,
                    health = cableHealth(lightsA, 10, NodeConnectivityState.ONLINE),
                    issueHint = "Switched courtesy/dome lighting circuit fed by BCM.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_ipc",
                    label = "Instrument Cluster (IPC) & ADAS",
                    fromNodeId = "bcm",
                    toNodeId = "ipc",
                    busType = CableBusType.CAN_BODY,
                    wireGaugeLabel = "18 AWG (0.8 mm²)",
                    fuseRatingA = 15,
                    voltageV = busV,
                    currentA = ipcA,
                    powerW = wattsFor("ipc"),
                    basis = power.basis,
                    health = cableHealth(ipcA, 15, moduleStatus("720", Car3dPartId.INSTRUMENT_CLUSTER_ADAS)),
                    issueHint = "Switched accessory feed + CAN gateway link to gauge cluster & cameras.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_media",
                    label = "Multimedia, Head Unit & Audio",
                    fromNodeId = "ipc",
                    toNodeId = "media",
                    busType = CableBusType.CAN_BODY,
                    wireGaugeLabel = "18 AWG (0.8 mm²)",
                    fuseRatingA = 15,
                    voltageV = busV,
                    currentA = mediaA,
                    powerW = wattsFor("multimedia"),
                    basis = power.basis,
                    health = cableHealth(mediaA, 15, NodeConnectivityState.ONLINE),
                    issueHint = "Accessory ACC power + CAN-B steering wheel control & audio amp link.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_srs",
                    label = "Airbag / SRS Safety Restraint Bus",
                    fromNodeId = "fuse",
                    toNodeId = "srs",
                    busType = CableBusType.CAN_HS,
                    wireGaugeLabel = "18 AWG (0.8 mm²)",
                    fuseRatingA = 10,
                    voltageV = busV,
                    currentA = if (hasLive) 0.6 else null,
                    powerW = if (hasLive && busV != null) 0.6 * busV else null,
                    basis = power.basis,
                    health = cableHealth(if (hasLive) 0.6 else null, 10, moduleStatus("7E3", Car3dPartId.SRS_AIRBAG)),
                    issueHint = "Dedicated yellow-loom SRS ignition rail + crash sensor CAN link. Never probe igniters with a meter.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_lcm",
                    label = "Exterior Headlights / DRL / Fog LCM",
                    fromNodeId = "bcm",
                    toNodeId = "lcm",
                    busType = CableBusType.POWER_12V,
                    wireGaugeLabel = "14 AWG (2.1 mm²)",
                    fuseRatingA = 20,
                    voltageV = busV,
                    currentA = headlightsA,
                    powerW = wattsFor("headlights"),
                    basis = power.basis,
                    health = cableHealth(headlightsA, 20, moduleStatus("7C4", Car3dPartId.EXTERIOR_LIGHTING_LCM)),
                    issueHint = "Low/high beam, DRL, fog & brake lamp control rail from BCM/LCM.",
                )
            )
            add(
                ElectricalCableEdge(
                    id = "c_gw",
                    label = "Central CAN Gateway Backbone",
                    fromNodeId = "obd",
                    toNodeId = "gw",
                    busType = CableBusType.OBD_DIAG,
                    wireGaugeLabel = "20 AWG (0.5 mm²)",
                    fuseRatingA = 10,
                    voltageV = busV,
                    currentA = if (hasLive) 0.5 else null,
                    powerW = if (hasLive && busV != null) 0.5 * busV else null,
                    basis = power.basis,
                    health = cableHealth(if (hasLive) 0.5 else null, 10, if (scene.isConnected) NodeConnectivityState.ONLINE else NodeConnectivityState.OFFLINE, isObdCable = true),
                    issueHint = "Routes HS-CAN (500k), Body/MS-CAN & OBD-II diagnostic requests across all ECUs.",
                )
            )
            if (isHv) {
                add(
                    ElectricalCableEdge(
                        id = "c_obc",
                        label = "OBC Charger & HV→12V DC-DC Link",
                        fromNodeId = "batt",
                        toNodeId = "obc",
                        busType = CableBusType.HV_DC,
                        wireGaugeLabel = "10 AWG (5.2 mm²)",
                        fuseRatingA = 40,
                        voltageV = busV,
                        currentA = if (hasLive) 1.5 else null,
                        powerW = if (hasLive && busV != null) 1.5 * busV else null,
                        basis = power.basis,
                        health = cableHealth(if (hasLive) 1.5 else null, 40, moduleStatus("7E5", Car3dPartId.OBC_CHARGER_DCDC)),
                        issueHint = "AC on-board charger & orange HV-interlocked DC-DC converter feeding the 12V bus.",
                    )
                )
            }
        }

        val onlineCount = nodes.count { it.connectivity == NodeConnectivityState.ONLINE || it.connectivity == NodeConnectivityState.FAULT }
        val scannedCount = fullScanReport?.modules?.size ?: 0
        val issues = buildList {
            if (!hasLive) {
                add("Vehicle offline — connect OBD-II or BLE clamp to monitor live amps, voltage & bus status.")
            } else {
                if (dropHigh) add(String.format(java.util.Locale.US, "Elevated harness voltage drop (%.2f V) between Pin 16 & ECU 0142.", dropV ?: 0.0))
                if (power.chargingStatusLabel in setOf("LOW BATTERY", "DISCHARGING", "LOW CHARGE")) {
                    add("Charging system below normal (${power.chargingStatusLabel}) — check alternator belt/regulator & battery health.")
                }
                if (power.chargingStatusLabel == "OVER-VOLTAGE") {
                    add("Over-voltage condition detected — stop running sensitive ECUs and inspect voltage regulator.")
                }
                val faultNodes = nodes.filter { it.connectivity == NodeConnectivityState.FAULT }
                if (faultNodes.isNotEmpty()) {
                    add("Fault codes reported on: ${faultNodes.joinToString { it.shortName }}.")
                }
                val highCables = cables.filter { it.health == CableHealthState.HIGH_LOAD }
                if (highCables.isNotEmpty()) {
                    add("High current draw on: ${highCables.joinToString { it.label }}.")
                }
            }
        }

        return ElectricalTopologySnapshot(
            nodes = nodes,
            cables = cables,
            adapterLinkLabel = adapterLinkLabel,
            protocolLabel = protocolLabel,
            totalCurrentA = effectiveTotalA,
            totalPowerW = effectiveTotalW,
            busVoltageV = busV,
            harnessDropV = dropV,
            alternatorCapacityA = effectiveAltCapA,
            headroomPct = effectiveHeadroomPct,
            onlineModuleCount = onlineCount,
            totalScannedModules = scannedCount,
            chargingStatusLabel = effectiveChargeLabel,
            isChargingActive = effectiveChargingActive,
            ampsGeneratedA = effectiveGenA,
            netBatteryCurrentA = effectiveNetBattA,
            crankWatchStatus = liveElectricalSnapshot?.crankWatchStatus,
            isCoolingActive = scene.isCoolingActive,
            isCoolingStatusLabel = scene.isCoolingStatusLabel,
            resolvedHeadlightsOn = power.resolvedHeadlightsOn,
            resolvedInteriorLightsOn = power.resolvedInteriorLightsOn,
            resolvedAcOn = power.resolvedAcOn,
            resolvedAcFanLevel = power.resolvedAcFanLevel,
            resolvedMultimediaOn = power.resolvedMultimediaOn,
            resolvedRearDefogOn = power.resolvedRearDefogOn,
            hasLiveVehicle = hasLive,
            summaryIssues = issues,
        )
    }
}
