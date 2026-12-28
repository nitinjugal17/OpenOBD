package com.example.openobd.domain.car3d

import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.ZoneNoiseSummary
import com.example.openobd.domain.acoustics.ZoneSeverity
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.BatteryTesterUiState
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.gforce.GForceUiState
import com.example.openobd.domain.obd.AllUnitsSensorReport
import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.obd.DpfHealthLevel
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.EcuLockCapability
import com.example.openobd.domain.obd.EcuModuleScanStatus
import com.example.openobd.domain.obd.FullVehicleScanReport
import com.example.openobd.domain.obd.VehicleDetectionResult
import com.example.openobd.domain.obd.VehicleLockState
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TpmsUiState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-Kotlin synthesizer uniting live OBD-II telemetry, multi-ECU scans, battery/clamp voltage,
 * DPF/EGT/TPMS/G-force, electrical module power estimation, and mapped acoustic zones into
 * [Car3dSceneSnapshot].
 *
 * Truthfulness rule: When disconnected (`isConnected == false` and no live battery reading),
 * every value is marked `OFFLINE` / `NO_DATA` with `--` rather than fabricating running data.
 */
object Car3dTelemetryAssembler {

    fun estimateModulePower(
        snapshot: VehicleHealthSnapshot?,
        batteryUiState: BatteryTesterUiState,
        detectedVehicle: VehicleDetectionResult,
        fullScanReport: FullVehicleScanReport?,
        gForceUiState: GForceUiState,
        isConnected: Boolean,
        isSimulated: Boolean,
        accessoryLoads: AccessoryLoadState = AccessoryLoadState(),
    ): ModulePowerBreakdown {
        val isNonSimClampUsable = batteryUiState.connectionStatus !=
            com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING &&
            !batteryUiState.isRunningTest
        val clampV = batteryUiState.liveReading?.voltageV
        val clampA = batteryUiState.liveReading?.currentA?.takeIf { isNonSimClampUsable }
        val obdSnap = batteryUiState.obdBatterySnapshot
        val busVoltageV = snapshot?.voltageV
            ?: obdSnap?.ecuModuleVoltageV
            ?: clampV
            ?: obdSnap?.adapterPin16VoltageV
        val busVoltageSource = when {
            snapshot?.voltageV != null -> "OBD 0142/ATRV"
            obdSnap?.ecuModuleVoltageV != null -> "OBD 0142"
            clampV != null -> "BLE Clamp"
            obdSnap?.adapterPin16VoltageV != null -> "OBD Pin 16"
            else -> "Offline"
        }
        val hasLive = isConnected || clampV != null
        if (!hasLive || busVoltageV == null) {
            return ModulePowerBreakdown(
                busVoltageV = null,
                busVoltageSource = "Offline",
                chargingStatusLabel = "OFFLINE",
                isChargingActive = false,
                basis = ValueBasis.OFFLINE,
                hasLiveVehicle = false,
                isSimulated = false,
                items = defaultOfflinePowerItems(),
            )
        }

        val fuel = detectedVehicle.fuelType
        val isEv = fuel == DetectedFuelType.EV
        val isDiesel = fuel.isCompressionIgnition
        val isHybrid = fuel.isHybrid
        val rpm = (snapshot?.rpm ?: 0.0).coerceAtLeast(0.0)
        val speedKmh = (snapshot?.speedKmh ?: 0.0).coerceAtLeast(0.0)
        val loadPct = (snapshot?.engineLoadPercent ?: if (rpm > 300) 22.0 else 0.0).coerceIn(0.0, 100.0)
        val coolantC = snapshot?.coolantTempC
        val iatC = snapshot?.intakeAirTempC
        val latG = abs(gForceUiState.currentLateralG)
        val brakeG = (-gForceUiState.currentLongitudinalG).coerceAtLeast(0f)
        val engineRunning = if (isEv || isHybrid) {
            busVoltageV >= 13.1 || speedKmh > 0.5 || rpm > 350.0
        } else {
            rpm > 350.0 || (snapshot?.rpm == null && busVoltageV >= 13.25)
        }
        val detectedModulesCount = fullScanReport?.respondingCount?.coerceAtLeast(1) ?: 0
        val altCapA = when {
            isEv || isHybrid -> 160.0
            isDiesel -> 150.0
            else -> 110.0
        }

        // Resolve actual usage toggles (null = auto-inferred from running state / ambient temp)
        val headlightsOn = accessoryLoads.headlightsOn ?: engineRunning
        val headlightsBasis = if (accessoryLoads.headlightsOn != null) ValueBasis.MEASURED else ValueBasis.ESTIMATED
        val interiorLightsOn = accessoryLoads.interiorLightsOn
        val acOn = accessoryLoads.acOn ?: (engineRunning && (iatC == null || iatC >= 24.0))
        val fanLevel = accessoryLoads.acFanLevel.coerceIn(0, 4)
        val multimediaOn = accessoryLoads.multimediaOn
        val rearDefogOn = accessoryLoads.rearDefogOn

        // Honest modeled module draw (Amps) from live operating conditions + actual accessory usage
        val ecmAmps = when {
            isEv -> 1.8 + if (speedKmh > 1.0) 1.4 else 0.4
            engineRunning -> 3.6 + (rpm / 6500.0) * 5.2 + (loadPct / 100.0) * 2.4
            else -> 1.5
        }
        val fuelAmps = when {
            isEv -> 0.0
            engineRunning -> 4.2 + (loadPct / 100.0) * (if (isDiesel) 4.8 else 3.8)
            else -> 1.2
        }
        val coolingFanAmps = when {
            coolantC == null -> if (engineRunning) 1.2 else 0.0
            coolantC >= 102.0 -> 21.0
            coolantC >= 97.0 -> 14.5
            coolantC >= 92.0 -> 8.5
            coolantC >= 86.0 -> 2.8
            else -> 0.4
        }
        val epsAmps = when {
            !engineRunning -> 0.4
            latG > 0.35f -> 14.0 + (latG * 16.0).coerceAtMost(18.0)
            speedKmh in 1.0..28.0 -> 6.5
            speedKmh > 28.0 -> 2.4 + (latG * 10.0)
            else -> 2.2
        }
        val absAmps = when {
            brakeG > 0.35f -> 10.5 + (brakeG * 14.0).coerceAtMost(14.0)
            speedKmh > 5.0 -> 1.6
            else -> 0.9
        }
        val acClutchAmps = if (acOn && engineRunning) (if (isEv) 8.5 else 4.8) else 0.0
        val acBlowerAmps = if (acOn || fanLevel > 0) (fanLevel * 1.45).coerceAtLeast(if (acOn) 1.4 else 0.0) else 0.0
        val acClimateAmps = acClutchAmps + acBlowerAmps
        val headlightsAmps = if (headlightsOn) 8.5 else 0.0
        val interiorLightsAmps = if (interiorLightsOn) 2.2 else 0.0
        val multimediaAmps = if (multimediaOn) 3.4 else 0.2
        val rearDefogAmps = if (rearDefogOn) 14.0 else 0.0
        val bcmBaseAmps = (if (engineRunning) 2.4 else 1.4) + if (detectedModulesCount >= 5) 0.9 else 0.0
        val doorsAmps = 0.8
        val ipcAdasAmps = 1.8 + if (speedKmh > 5.0) 1.4 else 0.4

        data class RawRow(
            val id: String,
            val name: String,
            val shortName: String,
            val partId: Car3dPartId?,
            val amps: Double,
            val active: Boolean,
            val note: String,
            val basis: ValueBasis = ValueBasis.ESTIMATED,
        )

        val rows = buildList {
            add(
                RawRow(
                    id = "ecm_ign",
                    name = if (isEv) "VCU & Drive Control" else "ECM, Ignition & Sensors",
                    shortName = if (isEv) "VCU" else "ECM/Ign",
                    partId = Car3dPartId.ECU_POWERTRAIN_ECM,
                    amps = ecmAmps,
                    active = true,
                    note = if (isEv) "LV controller & inverters" else "Scales with RPM ${rpm.roundToInt()} & load ${loadPct.roundToInt()}%",
                )
            )
            if (!isEv) {
                add(
                    RawRow(
                        id = "fuel_sys",
                        name = if (isDiesel) "HPFP / Rail & Injectors" else "Fuel Pump & Injectors",
                        shortName = "Fuel Sys",
                        partId = Car3dPartId.FUEL_INJECTION,
                        amps = fuelAmps,
                        active = engineRunning,
                        note = if (engineRunning) "Active delivery (load ${loadPct.roundToInt()}%)" else "Prime / standby",
                    )
                )
            } else {
                add(
                    RawRow(
                        id = "bms_dcdc",
                        name = "HV BMS & DC-DC Support",
                        shortName = "HV BMS",
                        partId = Car3dPartId.HV_BATTERY_BMS,
                        amps = 2.6 + if (speedKmh > 1.0) 1.8 else 0.4,
                        active = true,
                        note = "HV contactor & thermal monitor",
                    )
                )
            }
            add(
                RawRow(
                    id = "cooling",
                    name = "Radiator Fan & Pump",
                    shortName = "Cooling",
                    partId = Car3dPartId.COOLING_RADIATOR,
                    amps = coolingFanAmps,
                    active = coolingFanAmps >= 2.0,
                    note = coolantC?.let { "Coolant ${it.roundToInt()}°C thermal duty" } ?: "No ECT PID — standby model",
                )
            )
            add(
                RawRow(
                    id = "eps",
                    name = "Electric Power Steering",
                    shortName = "EPS",
                    partId = Car3dPartId.EPS_STEERING,
                    amps = epsAmps,
                    active = epsAmps >= 2.0,
                    note = if (latG > 0.2f) String.format(Locale.US, "Turn assist (%.2f G lat)", latG) else "Center hold",
                )
            )
            add(
                RawRow(
                    id = "abs",
                    name = "ABS / ESP Hydraulics",
                    shortName = "ABS/ESP",
                    partId = Car3dPartId.ABS_ESP_MODULE,
                    amps = absAmps,
                    active = absAmps >= 2.0,
                    note = if (brakeG > 0.2f) String.format(Locale.US, "Pump active (%.2f G brake)", brakeG) else "Standby monitoring",
                )
            )
            add(
                RawRow(
                    id = "ac_climate",
                    name = "A/C Compressor & Blower",
                    shortName = "A/C Unit",
                    partId = Car3dPartId.AC_CLIMATE_UNIT,
                    amps = acClimateAmps,
                    active = acOn || fanLevel > 0,
                    note = when {
                        acOn -> "A/C ON · Fan Lv $fanLevel${iatC?.let { " · IAT ${it.roundToInt()}°C" }.orEmpty()}"
                        fanLevel > 0 -> "Vent only · Fan Lv $fanLevel"
                        else -> "Climate OFF"
                    },
                )
            )
            add(
                RawRow(
                    id = "headlights",
                    name = "Exterior Headlights / DRL",
                    shortName = "Ext Lights",
                    partId = Car3dPartId.CABIN_HVAC_BCM,
                    amps = headlightsAmps,
                    active = headlightsOn,
                    note = if (accessoryLoads.headlightsOn != null) "Manual switch (${if (headlightsOn) "ON" else "OFF"})" else if (headlightsOn) "Auto DRL/low-beam est." else "OFF",
                    basis = headlightsBasis,
                )
            )
            add(
                RawRow(
                    id = "interior_lights",
                    name = "Interior & Cabin Lighting",
                    shortName = "Int Lights",
                    partId = Car3dPartId.INTERIOR_LIGHTING,
                    amps = interiorLightsAmps,
                    active = interiorLightsOn,
                    note = if (interiorLightsOn) "Dome / footwell / ambient ON" else "Cabin lights OFF",
                )
            )
            add(
                RawRow(
                    id = "multimedia",
                    name = "Multimedia, Audio & Nav",
                    shortName = "Media",
                    partId = Car3dPartId.MULTIMEDIA_AUDIO,
                    amps = multimediaAmps,
                    active = multimediaOn,
                    note = if (multimediaOn) "Head unit, display & amp ON" else "Standby / screen OFF",
                )
            )
            if (rearDefogOn) {
                add(
                    RawRow(
                        id = "rear_defog",
                        name = "Rear Defogger & Mirror Heat",
                        shortName = "Defog",
                        partId = Car3dPartId.CABIN_HVAC_BCM,
                        amps = rearDefogAmps,
                        active = true,
                        note = "High-draw resistive grid ON",
                    )
                )
            }
            add(
                RawRow(
                    id = "bcm",
                    name = "BCM Relays & Gateway",
                    shortName = "BCM",
                    partId = Car3dPartId.CABIN_HVAC_BCM,
                    amps = bcmBaseAmps,
                    active = true,
                    note = if (detectedModulesCount > 0) "$detectedModulesCount ECU(s) online" else "Body control standby",
                )
            )
            add(
                RawRow(
                    id = "doors_locks",
                    name = "Door Locks & Latches",
                    shortName = "Doors",
                    partId = Car3dPartId.DOORS_AND_LOCKS,
                    amps = doorsAmps,
                    active = true,
                    note = "Central lock controller & ajar switches",
                )
            )
            add(
                RawRow(
                    id = "ipc",
                    name = "Cluster (IPC) & ADAS",
                    shortName = "IPC/ADAS",
                    partId = Car3dPartId.INSTRUMENT_CLUSTER_ADAS,
                    amps = ipcAdasAmps,
                    active = true,
                    note = if (speedKmh > 5.0) "Driving sensors active" else "Idle cockpit gauges",
                )
            )
        }

        val modeledTotalA = rows.sumOf { it.amps }
        val totalA = clampA?.let { abs(it).takeIf { a -> a > 0.05 } } ?: modeledTotalA
        val totalBasis = when {
            clampA != null && !isSimulated -> ValueBasis.MEASURED
            else -> ValueBasis.ESTIMATED
        }
        val totalW = totalA * busVoltageV
        val rpmFactor = com.example.openobd.domain.electrical.ElectricalPowerAndCrankEngine.computeAlternatorRpmFactor(
            rpm = if (engineRunning) rpm else 0.0,
            isEvOrHybrid = isEv || isHybrid,
        )
        val availAtRpmA = if (engineRunning) altCapA * rpmFactor else 0.0
        val headroomPct = if (availAtRpmA > 0.5) {
            (((availAtRpmA - totalA) / availAtRpmA) * 100.0).coerceIn(0.0, 100.0)
        } else 0.0
        val chargingActive = engineRunning && busVoltageV in 13.2..15.2
        val chargingStatus = when {
            !engineRunning && busVoltageV < 12.1 -> "LOW BATTERY"
            !engineRunning -> "BATTERY ONLY"
            busVoltageV < 12.7 -> "DISCHARGING"
            totalA >= altCapA * 0.85 -> "HEAVY LOAD"
            busVoltageV in 13.2..15.2 -> if (isEv || isHybrid) "DC-DC OK" else "CHARGING OK"
            busVoltageV > 15.2 -> "OVER-VOLTAGE"
            else -> "LOW CHARGE"
        }

        val items = rows.map { r ->
            val watts = r.amps * busVoltageV
            val share = if (modeledTotalA > 0.01) (r.amps / modeledTotalA) * 100.0 else 0.0
            ModulePowerItem(
                id = r.id,
                name = r.name,
                shortName = r.shortName,
                partId = r.partId,
                voltageV = busVoltageV,
                currentA = r.amps,
                powerW = watts,
                sharePct = share,
                basis = if (r.basis == ValueBasis.MEASURED) ValueBasis.ESTIMATED else r.basis,
                isActive = r.active,
                driverNote = r.note,
            )
        }.sortedByDescending { it.powerW ?: 0.0 }

        return ModulePowerBreakdown(
            busVoltageV = busVoltageV,
            busVoltageSource = busVoltageSource,
            harnessDropV = obdSnap?.harnessDropV,
            totalCurrentA = totalA,
            modeledLoadCurrentA = modeledTotalA,
            totalPowerW = totalW,
            alternatorCapacityA = altCapA,
            headroomPct = headroomPct,
            netBatteryCurrentA = clampA,
            chargingStatusLabel = chargingStatus,
            isChargingActive = chargingActive,
            resolvedHeadlightsOn = headlightsOn,
            resolvedInteriorLightsOn = interiorLightsOn,
            resolvedAcOn = acOn,
            resolvedAcFanLevel = fanLevel,
            resolvedMultimediaOn = multimediaOn,
            resolvedRearDefogOn = rearDefogOn,
            basis = totalBasis,
            hasLiveVehicle = true,
            isSimulated = isSimulated,
            items = items,
        )
    }

    fun assembleScene(
        isConnected: Boolean,
        isSimulated: Boolean,
        vehicleTitle: String,
        unitSystem: UnitSystem,
        snapshot: VehicleHealthSnapshot?,
        ecuInfo: EcuDeepInfo?,
        dtcs: List<DtcRecord>,
        fullScanReport: FullVehicleScanReport?,
        allSensorsReport: AllUnitsSensorReport?,
        dpfSnapshot: DpfSnapshot?,
        egtUiState: EgtMonitorUiState,
        tpmsUiState: TpmsUiState,
        batteryUiState: BatteryTesterUiState,
        fuelEconomy: FuelEconomySnapshot,
        gForceUiState: GForceUiState,
        livePowerPeak: LivePowerPeakSummary,
        detectedVehicle: VehicleDetectionResult,
        acousticUiState: AcousticAnalyzerUiState,
        noiseEventLog: List<AcousticNoiseLogEntry>,
        lockState: VehicleLockState = VehicleLockState(),
        accessoryLoads: AccessoryLoadState = AccessoryLoadState(),
        engineSpec: EngineGeometrySpec? = null,
        caruspexEcus: List<com.example.openobd.domain.caruspex.CaruspexEcuAddress> = emptyList(),
        hondaSystems: List<com.example.openobd.domain.honda.HondaSystem> = emptyList(),
        obdbLiveReadings: List<com.example.openobd.domain.obdb.ObdbDecodedReading> = emptyList(),
        opendbcMessageNames: List<String> = emptyList(),
        matchedDbcName: String = "",
    ): Car3dSceneSnapshot {
        val power = estimateModulePower(
            snapshot = snapshot,
            batteryUiState = batteryUiState,
            detectedVehicle = detectedVehicle,
            fullScanReport = fullScanReport,
            gForceUiState = gForceUiState,
            isConnected = isConnected,
            isSimulated = isSimulated,
            accessoryLoads = accessoryLoads,
        )
        val fuel = detectedVehicle.fuelType
        val isEv = fuel == DetectedFuelType.EV
        val isDiesel = fuel.isCompressionIgnition
        val isHvRelevant = fuel.isHighVoltageRelevant || ecuInfo?.hybridBatteryPct != null
        val basisForObd = if (isConnected) ValueBasis.MEASURED else ValueBasis.OFFLINE
        val defaultHealth = when {
            !isConnected -> PartHealth.NO_DATA
            isSimulated -> PartHealth.SIMULATED
            else -> PartHealth.OPTIMAL
        }

        val noiseByZone: Map<AcousticZone, ZoneNoiseSummary> = AcousticZone.entries.mapNotNull { z ->
            val best = acousticUiState.zoneSummaries.filter { it.zone == z }.maxByOrNull { it.avgSplDb }
            if (best != null) z to best else null
        }.toMap()

        val findingsByZone = acousticUiState.findings.groupBy { it.zone }

        val decodedSensors = allSensorsReport?.decodedSensors.orEmpty()
        fun findSensors(vararg keywords: String) = decodedSensors.filter { rec ->
            val hay = "${rec.unitName} ${rec.label} ${rec.category.name}".lowercase(Locale.US)
            keywords.any { hay.contains(it) }
        }
        fun findObdbReadings(vararg keywords: String) = obdbLiveReadings.filter { r ->
            val hay = "${r.signalId} ${r.name}".lowercase(Locale.US)
            keywords.any { hay.contains(it) } && !r.isNullBound
        }
        fun findDbcMsgs(vararg keywords: String) = opendbcMessageNames.filter { msg ->
            val hay = msg.lowercase(Locale.US)
            keywords.any { hay.contains(it) }
        }
        fun findScanModule(vararg terms: String) = fullScanReport?.modules?.firstOrNull { m ->
            val hay = "${m.module.id} ${m.module.name} ${m.module.category} ${m.module.txHeader}".lowercase(Locale.US)
            terms.any { hay.contains(it) }
        }
        fun findCpxEcu(vararg terms: String) = caruspexEcus.firstOrNull { e ->
            val hay = "${e.kind} ${e.name} ${e.note} ${e.requestHex}".lowercase(Locale.US)
            terms.any { hay.contains(it) }
        }
        val steeringSensors = findSensors("steer", "sas", "eps", "yaw")
        val steeringObdb = findObdbReadings("steer", "sas", "eps")
        val steeringAngleDeg: Double? = steeringSensors.firstNotNullOfOrNull { it.decodedValue?.replace(Regex("[^0-9.-]"), "")?.toDoubleOrNull()?.takeIf { v -> v in -900.0..900.0 } }
            ?: steeringObdb.firstNotNullOfOrNull { it.numericValue?.takeIf { v -> v in -900.0..900.0 } }
        val steeringDbcMsgs = findDbcMsgs("steer", "eps", "lkas", "torque")
        val srsSensors = findSensors("srs", "airbag", "seatbelt", "occupancy", "restraint", "crash")
        val srsScanMod = findScanModule("srs", "airbag", "rcm", "sdm", "acu", "7e3", "7b0")
        val srsCpx = findCpxEcu("srs", "airbag", "rcm", "sdm", "restraint", "occup")
        val srsDtcs = (dtcs.map { it.code } + fullScanReport?.allFindings?.map { it.dtc.code }.orEmpty()).distinct()
            .filter { it.startsWith("B00") || it.startsWith("B01") || it.startsWith("B18") || it.startsWith("B19") || it.startsWith("B22") || it == "U0151" }
        val lightsSensors = findSensors("light", "lamp", "headlight", "drl", "fog", "beam", "turn", "hazard", "brake light")
        val lightsDbcMsgs = findDbcMsgs("light", "lamp", "blinker", "turn", "headlight", "beam", "brake")
        val lightsScanMod = findScanModule("lcm", "light", "afl", "lamp", "7c4")
        val lightsCpx = findCpxEcu("light", "lamp", "lcm", "afl", "headlight")
        val gwScanMod = findScanModule("gw", "gateway", "gwm", "cgw", "710")
        val gwCpx = findCpxEcu("gateway", "gwm", "cgw", "can")
        val obcScanMod = findScanModule("obc", "charger", "dcdc", "dc-dc", "7e5", "764")
        val obcCpx = findCpxEcu("obc", "charger", "dcdc", "dc-dc", "inverter")
        val bmsScanMod = findScanModule("bms", "becm", "hv", "battery", "7e4", "7e6")
        val bmsCpx = findCpxEcu("bms", "becm", "hv ", "traction", "hybrid")
        val bmsDbcMsgs = findDbcMsgs("bms", "batt", "soc", "hv", "cell", "charge")
        val bmsSensors = findSensors("bms", "hv ", "soc", "cell", "traction", "pack", "hybrid")
        val bmsObdb = findObdbReadings("soc", "bms", "soh", "cell", "hv")

        val modulePowerByPart: Map<Car3dPartId, Pair<Double, Double>> = power.items
            .filter { it.partId != null && it.currentA != null && it.powerW != null }
            .groupBy { it.partId }
            .mapNotNull { (pid, list) ->
                if (pid == null) null
                else pid to (list.sumOf { it.currentA ?: 0.0 } to list.sumOf { it.powerW ?: 0.0 })
            }.toMap()

        // Match active DTCs to relevant physical part buckets
        val allDtcCodes = (dtcs.map { it.code } + fullScanReport?.allFindings?.map { it.dtc.code }.orEmpty()).distinct()
        fun dtcsMatching(predicate: (String) -> Boolean): List<String> = allDtcCodes.filter(predicate)

        val egtSample = egtUiState.latest
        val estimatedEgtC: Double? = when {
            egtSample != null -> egtSample.egtC
            dpfSnapshot?.egtBank1TempC != null -> dpfSnapshot.egtBank1TempC
            isConnected && !isEv && snapshot?.rpm != null -> {
                val rpmVal = (snapshot.rpm).coerceIn(0.0, 8000.0)
                val loadVal = (snapshot.engineLoadPercent ?: 22.0).coerceIn(0.0, 100.0)
                if (rpmVal < 300.0) (snapshot.coolantTempC ?: 30.0)
                else {
                    val base = if (isDiesel) 185.0 else 285.0
                    base + (loadVal / 100.0) * (if (isDiesel) 430.0 else 470.0) + (rpmVal / 6500.0) * 145.0
                }
            }
            else -> null
        }
        val egtIsEstimatedOnly = egtSample == null && dpfSnapshot?.egtBank1TempC == null && estimatedEgtC != null
        val hvSoc = ecuInfo?.hybridBatteryPct ?: detectedVehicle.hybridBatteryPct ?: batteryUiState.obdBatterySnapshot?.bmsSocPct

        val is29BitCan = ecuInfo?.let { info ->
            val pName = info.protocolName
            val pCode = info.protocolCode.uppercase(Locale.US).trim().removePrefix("A")
            pName.contains("29/", ignoreCase = true) ||
                pName.contains("29-BIT", ignoreCase = true) ||
                pName.contains("29 BIT", ignoreCase = true) ||
                pCode in setOf("7", "9", "B", "D")
        } == true

        fun resolveDisplayAddress(raw: String?): String? {
            if (!is29BitCan || raw == null) return raw
            return when {
                raw.startsWith("0x7E0") -> "0x18DA10F1 → 18DAF110"
                raw.startsWith("0x7E1") -> "0x18DA18F1 → 18DAF118"
                raw.startsWith("0x7E4") || raw.startsWith("0x7E6") -> "0x18DAEFF1 → 18DAF1EF"
                raw.startsWith("0x7E5") -> "0x18DAE7F1 → 18DAF1E7"
                raw.startsWith("0x7E3") || raw.startsWith("0x7B0") -> "0x18DA58F1 → 18DAF158"
                raw.startsWith("0x760") -> "0x18DA28F1 → 18DAF128"
                raw.startsWith("0x730") -> "0x18DA30F1 → 18DAF130"
                raw.startsWith("0x720") -> "0x18DA60F1 → 18DAF160"
                raw.startsWith("0x7A0") -> "0x18DA40F1 → 18DAF140"
                raw.startsWith("0x7C4") -> "0x18DA42F1 → 18DAF142"
                raw.contains("7DF") || raw.startsWith("0x710") -> "0x18DB33F1 (29-bit)"
                else -> raw
            }
        }

        fun buildPart(
            id: Car3dPartId,
            badgeValue: String,
            badgeUnit: String,
            health: PartHealth,
            basis: ValueBasis,
            metrics: List<Car3dPartMetric>,
            relatedDtcs: List<String>,
            summary: String,
            fuelApplicable: Boolean = true,
            titleOverride: String? = null,
            shortLabelOverride: String? = null,
        ): Car3dPartState {
            val zNoise = noiseByZone[id.acousticZone]
            val zFinding = findingsByZone[id.acousticZone]?.firstOrNull()
            val pPair = when (id) {
                Car3dPartId.ENGINE_BLOCK -> {
                    val ecmP = modulePowerByPart[Car3dPartId.ECU_POWERTRAIN_ECM]
                    val fuelP = modulePowerByPart[Car3dPartId.FUEL_INJECTION]
                    if (ecmP != null || fuelP != null) {
                        ((ecmP?.first ?: 0.0) + (fuelP?.first ?: 0.0)) to ((ecmP?.second ?: 0.0) + (fuelP?.second ?: 0.0))
                    } else null
                }
                else -> modulePowerByPart[id]
            }
            val finalHealth = when {
                relatedDtcs.isNotEmpty() && health != PartHealth.FAULT -> PartHealth.WARNING
                zNoise?.severity == ZoneSeverity.ABNORMAL && health in listOf(PartHealth.OPTIMAL, PartHealth.SIMULATED, PartHealth.NO_DATA) -> PartHealth.WARNING
                else -> health
            }
            return Car3dPartState(
                id = id,
                title = titleOverride ?: id.title,
                shortLabel = shortLabelOverride ?: id.shortLabel,
                group = id.group,
                ecuAddress = resolveDisplayAddress(id.ecuAddress),
                badgeValue = badgeValue,
                badgeUnit = badgeUnit,
                health = finalHealth,
                basis = basis,
                metrics = metrics,
                moduleVoltageV = power.busVoltageV,
                powerDrawAmps = pPair?.first,
                powerDrawWatts = pPair?.second,
                powerBasis = if (pPair != null) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                acousticZone = id.acousticZone,
                noiseDb = zNoise?.avgSplDb,
                dominantHz = zNoise?.dominantFreqHz,
                noiseSeverity = zNoise?.severity,
                noiseHint = zFinding?.title ?: zNoise?.severity?.label?.let { "Zone status: $it" },
                relatedDtcs = relatedDtcs,
                summary = summary,
                isFuelApplicable = fuelApplicable,
                actionTarget = id.defaultAction,
            )
        }

        fun wheelPart(id: Car3dPartId, pos: TirePosition): Car3dPartState {
            val reading = tpmsUiState.readings[pos]
            val hasTpms = reading != null && !reading.isStale
            val psi = reading?.pressurePsi
            val tempC = reading?.temperatureC
            val wheelHealth = when {
                reading?.isFastLeak == true -> PartHealth.FAULT
                reading?.isLeaking == true -> PartHealth.WARNING
                psi != null && (psi < 26.0 || psi > 42.0) -> PartHealth.WARNING
                tempC != null && tempC >= 65.0 -> PartHealth.WARNING
                hasTpms && reading.sourceLabel.contains("SIM", true) -> PartHealth.SIMULATED
                hasTpms -> PartHealth.OPTIMAL
                else -> PartHealth.NO_DATA
            }
            val wheelDtcs = dtcsMatching { it.startsWith("C00") }
            val metrics = buildList {
                add(Car3dPartMetric("Pressure", psi?.let { fmt(it, 1) } ?: "--", "psi", if (reading != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, wheelHealth))
                add(Car3dPartMetric("Temp", tempC?.let { UnitFormatter.formatTemp(it, unitSystem).first } ?: "--", if (unitSystem == UnitSystem.METRIC) "°C" else "°F", if (reading != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, wheelHealth))
                add(Car3dPartMetric("Sensor Batt", reading?.batteryPct?.toString() ?: "--", "%", if (reading?.batteryPct != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, if ((reading?.batteryPct ?: 100) < 25) PartHealth.WARNING else PartHealth.OPTIMAL))
                add(Car3dPartMetric("Source", reading?.sourceLabel ?: "No TPMS", "", if (reading != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, wheelHealth))
            }
            return buildPart(
                id = id,
                badgeValue = psi?.let { fmt(it, 0) } ?: (noiseByZone[id.acousticZone]?.avgSplDb?.let { fmt(it, 0) } ?: "--"),
                badgeUnit = if (psi != null) "psi" else if (noiseByZone[id.acousticZone] != null) "dB" else "",
                health = wheelHealth,
                basis = if (reading != null) ValueBasis.MEASURED else ValueBasis.OFFLINE,
                metrics = metrics,
                relatedDtcs = wheelDtcs,
                summary = if (reading != null) "Live tire sensor (${reading.decoderUsed.ifBlank { reading.sourceLabel }}) + bearing/brake acoustic zone." else "Pair BLE/JK TPMS sensors for live pressure & temp, or enable Noise Map for bearing/brake monitoring.",
            )
        }

        val ectFmt = UnitFormatter.formatTemp(snapshot?.coolantTempC, unitSystem)
        val iatFmt = UnitFormatter.formatTemp(snapshot?.intakeAirTempC, unitSystem)
        val egtFmt = UnitFormatter.formatTemp(estimatedEgtC, unitSystem)
        val speedFmt = UnitFormatter.formatSpeed(snapshot?.speedKmh, unitSystem)
        val mapFmt = UnitFormatter.formatPressure(snapshot?.mapKpa, unitSystem)

        val trimSum = snapshot?.combinedFuelTrimPercent
        val engineHealth = when {
            !isConnected -> PartHealth.NO_DATA
            dtcs.any { it.code.startsWith("P03") || it.code.startsWith("P02") } -> PartHealth.FAULT
            (snapshot?.coolantTempC ?: 0.0) >= fuel.coolantOverheatC -> PartHealth.FAULT
            trimSum != null && abs(trimSum) >= fuel.fuelTrimLimitPct -> PartHealth.WARNING
            else -> defaultHealth
        }

        val coolingHealth = when {
            snapshot?.coolantTempC == null -> PartHealth.NO_DATA
            snapshot.coolantTempC >= fuel.coolantOverheatC -> PartHealth.FAULT
            snapshot.coolantTempC >= fuel.coolantOverheatC - 5.0 -> PartHealth.WARNING
            else -> defaultHealth
        }

        val batteryHealth = when {
            power.busVoltageV == null -> PartHealth.NO_DATA
            power.busVoltageV < 11.8 || power.busVoltageV > 15.4 -> PartHealth.FAULT
            power.busVoltageV < 12.6 || power.chargingStatusLabel == "HEAVY LOAD" -> PartHealth.WARNING
            else -> if (isSimulated && batteryUiState.liveReading == null) PartHealth.SIMULATED else PartHealth.OPTIMAL
        }

        val exhaustHealth = when {
            dpfSnapshot?.healthLevel == DpfHealthLevel.CRITICAL_BLOCKED -> PartHealth.FAULT
            dpfSnapshot?.healthLevel == DpfHealthLevel.HIGH_SOOT -> PartHealth.WARNING
            egtSample?.alertZone?.name == "CRITICAL" -> PartHealth.FAULT
            egtSample?.alertZone?.name == "WARM" -> PartHealth.WARNING
            egtSample != null || dpfSnapshot?.supported == true -> if (isSimulated) PartHealth.SIMULATED else PartHealth.OPTIMAL
            else -> PartHealth.NO_DATA
        }

        val coolingC = snapshot?.coolantTempC
        val isCoolingActive = isConnected && coolingC != null && coolingC >= 86.0
        val isCoolingStatusLabel = when {
            !isConnected -> "OFF"
            coolingC == null -> "NO ECT"
            coolingC >= fuel.coolantOverheatC -> "OVERHEAT"
            coolingC >= 97.0 -> "ACTIVE HIGH"
            coolingC >= 92.0 -> "ACTIVE LOW"
            coolingC >= 86.0 -> "THERMOSTAT"
            coolingC < 72.0 -> "WARMING"
            else -> "STANDBY"
        }
        val doorLockLabel = when (lockState.doorsLocked) {
            true -> "LOCKED"
            false -> "UNLOCKED"
            null -> if (lockState.bodyCapability == EcuLockCapability.GATEWAY_READ_ONLY) "READ-ONLY" else "UNKNOWN"
        }
        val resolvedSpec = engineSpec ?: EngineInternalsCalculator.resolveSpec(
            displacementLitersHint = null,
            detectedVehicle = detectedVehicle,
            ecuInfo = ecuInfo,
        )
        val tpmsActiveCount = TirePosition.ROAD_WHEELS.count { tpmsUiState.readings[it]?.let { r -> !r.isStale } == true }
        val hasSpareTpms = tpmsUiState.readings[TirePosition.SPARE] != null

        val acStatusLabel = when {
            !power.hasLiveVehicle -> "OFF"
            power.resolvedAcOn -> "ON · F${power.resolvedAcFanLevel}"
            power.resolvedAcFanLevel > 0 -> "VENT F${power.resolvedAcFanLevel}"
            else -> "OFF"
        }
        val interiorLightsLabel = if (!power.hasLiveVehicle) "OFF" else if (power.resolvedInteriorLightsOn) "ON" else "OFF"
        val multimediaLabel = if (!power.hasLiveVehicle) "OFF" else if (power.resolvedMultimediaOn) "ON" else "STANDBY"
        val batteryHealthRes = batteryUiState.healthResult

        val srsStatusLabel = when {
            srsDtcs.isNotEmpty() || srsScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> "${maxOf(srsDtcs.size, srsScanMod?.findings?.size ?: 0)} DTC"
            srsScanMod?.status == EcuModuleScanStatus.CLEAN -> "CLEAN"
            srsScanMod?.status == EcuModuleScanStatus.NO_RESPONSE -> "NO RESP"
            isConnected -> "ARMED"
            else -> "--"
        }
        val lightsDtcs = dtcsMatching { it.startsWith("B14") || it.startsWith("B16") || it.startsWith("B25") || it.startsWith("B26") }
        val extLightsStatus = when {
            lightsDtcs.isNotEmpty() || lightsScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> "FAULT"
            !power.hasLiveVehicle -> "OFF"
            power.resolvedHeadlightsOn -> "ON/DRL"
            else -> "OFF"
        }
        val gwDtcs = dtcsMatching { it.startsWith("U00") || it.startsWith("U01") || it.startsWith("U02") }
        val gwStatusLabel = when {
            !isConnected -> "OFF"
            gwDtcs.isNotEmpty() -> "${gwDtcs.size} U-DTC"
            (power.harnessDropV ?: 0.0) >= 0.45 -> "V-DROP"
            else -> "ONLINE"
        }

        val parts = buildList {
            // 1. Engine Block
            add(
                buildPart(
                    id = Car3dPartId.ENGINE_BLOCK,
                    titleOverride = if (isEv) "Electric Drive Motor" else "Engine Block (${resolvedSpec.layoutLabel} ${String.format(Locale.US, "%.1fL", resolvedSpec.displacementLiters)})",
                    shortLabelOverride = if (isEv) "Motor" else "Engine",
                    badgeValue = if (isConnected) (snapshot?.rpm?.roundToInt()?.toString() ?: "--") else "--",
                    badgeUnit = if (isConnected && snapshot?.rpm != null) "RPM" else "",
                    health = engineHealth,
                    basis = basisForObd,
                    metrics = listOf(
                        Car3dPartMetric("RPM", snapshot?.rpm?.roundToInt()?.toString() ?: "--", "rpm", basisForObd, engineHealth),
                        Car3dPartMetric("Engine Load", snapshot?.engineLoadPercent?.let { fmt(it, 0) } ?: "--", "%", basisForObd, engineHealth),
                        Car3dPartMetric("Pistons", if (isEv) "0 (BEV)" else "${resolvedSpec.pistonCount} (${resolvedSpec.layoutLabel})", "", if (resolvedSpec.isEstimatedSpec) ValueBasis.ESTIMATED else ValueBasis.MEASURED, defaultHealth),
                        Car3dPartMetric("Valves", if (isEv) "0" else "${resolvedSpec.valveCount}V", "", if (resolvedSpec.isEstimatedSpec) ValueBasis.ESTIMATED else ValueBasis.MEASURED, defaultHealth),
                        Car3dPartMetric(
                            if (isDiesel) "Glow Plugs" else "Spark Plugs",
                            if (isEv) "0" else if (isDiesel) "${resolvedSpec.glowPlugCount}" else "${resolvedSpec.sparkCount}",
                            "",
                            if (resolvedSpec.isEstimatedSpec) ValueBasis.ESTIMATED else ValueBasis.MEASURED,
                            defaultHealth,
                        ),
                        Car3dPartMetric("Injectors", if (isEv) "0" else "${resolvedSpec.injectorCount}", resolvedSpec.injectorTypeLabel.substringBefore(' '), if (resolvedSpec.isEstimatedSpec) ValueBasis.ESTIMATED else ValueBasis.MEASURED, defaultHealth),
                        Car3dPartMetric("Peak Power", if (livePowerPeak.peakWheelHp > 0.5) fmt(livePowerPeak.peakWheelHp, 0) else "--", "WHP", if (livePowerPeak.peakWheelHp > 0.5) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Spec Source", resolvedSpec.specSourceLabel, "", if (resolvedSpec.isEstimatedSpec) ValueBasis.ESTIMATED else ValueBasis.MEASURED, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("P03") || it.startsWith("P00") || it.startsWith("P05") },
                    summary = if (isEv) "Electric traction unit monitored via HV BMS & vehicle speed." else "${resolvedSpec.layoutLabel} ${String.format(Locale.US, "%.1fL", resolvedSpec.displacementLiters)} (${resolvedSpec.specSourceLabel}) · ${resolvedSpec.pistonCount} pistons, ${resolvedSpec.valveCount} valves, ${if (isDiesel) "${resolvedSpec.glowPlugCount} glow plugs" else "${resolvedSpec.sparkCount} sparks"}, ${resolvedSpec.injectorCount} injectors.",
                )
            )
            // 2. Intake & Turbo (Dual Air Intake & Dual-Bank aware)
            add(
                buildPart(
                    id = Car3dPartId.INTAKE_TURBO,
                    titleOverride = if (resolvedSpec.hasDualIntake) "Dual Air Intake & Turbo / Banks" else "Air Intake & Turbocharger",
                    shortLabelOverride = if (resolvedSpec.hasDualIntake) "Dual Intake" else "Intake",
                    badgeValue = if (isConnected) (snapshot?.mafGramsPerSec?.let { fmt(it, 1) } ?: mapFmt.first) else "--",
                    badgeUnit = if (snapshot?.mafGramsPerSec != null) "g/s" else mapFmt.second,
                    health = if (isEv) PartHealth.NO_DATA else if (dtcs.any { it.code in setOf("P0299", "P0234", "P0101") }) PartHealth.WARNING else defaultHealth,
                    basis = if (isEv) ValueBasis.OFFLINE else basisForObd,
                    metrics = listOf(
                        Car3dPartMetric("Intake Config", if (isEv) "N/A" else if (resolvedSpec.hasDualIntake) "Dual Intake" else "Single Intake", if (resolvedSpec.hasDualBank) "B1+B2" else "B1", if (resolvedSpec.hasDualIntake) ValueBasis.MEASURED else ValueBasis.ESTIMATED, defaultHealth),
                        Car3dPartMetric("MAF Airflow", snapshot?.mafGramsPerSec?.let { fmt(it, 2) } ?: "--", "g/s", basisForObd, defaultHealth),
                        Car3dPartMetric("MAP Pressure", mapFmt.first, mapFmt.second, basisForObd, defaultHealth),
                        Car3dPartMetric("Intake Temp", iatFmt.first, iatFmt.second, basisForObd, defaultHealth),
                        Car3dPartMetric("Throttle", snapshot?.throttlePercent?.let { fmt(it, 0) } ?: "--", "%", basisForObd, defaultHealth),
                        Car3dPartMetric("Boost", egtSample?.boostPsi?.let { fmt(it, 1) } ?: "--", "psi", if (egtSample != null) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("P010") || it.startsWith("P011") || it in setOf("P0299", "P0234") },
                    summary = if (resolvedSpec.hasDualIntake) "Dual air intake / Bank 1+2 detected (${resolvedSpec.dualIntakeEvidence})." else "Single plenum air intake monitoring live airflow, pressure & intake temp.",
                    fuelApplicable = !isEv,
                )
            )
            // 3. Cooling & Radiator (explicit IS COOLING status)
            add(
                buildPart(
                    id = Car3dPartId.COOLING_RADIATOR,
                    badgeValue = if (isConnected) (if (isCoolingActive) "COOL" else ectFmt.first) else "--",
                    badgeUnit = if (isConnected) (if (isCoolingActive) ectFmt.first + ectFmt.second else ectFmt.second) else "",
                    health = coolingHealth,
                    basis = basisForObd,
                    metrics = listOf(
                        Car3dPartMetric("Is Cooling", isCoolingStatusLabel, "", basisForObd, coolingHealth),
                        Car3dPartMetric("Coolant (ECT)", ectFmt.first, ectFmt.second, basisForObd, coolingHealth),
                        Car3dPartMetric("Overheat Limit", UnitFormatter.formatTemp(fuel.coolantOverheatC, unitSystem).first, ectFmt.second, ValueBasis.ESTIMATED, defaultHealth),
                        Car3dPartMetric("Fan Draw", power.items.firstOrNull { it.id == "cooling" }?.currentA?.let { fmt(it, 1) } ?: "--", "A", power.basis, coolingHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("P011") || it.startsWith("P012") || it.startsWith("P048") },
                    summary = "Cooling state: $isCoolingStatusLabel. Thermostat opens ~86°C; radiator fan ramps up above 92°C.",
                )
            )
            // 4. Fuel Injection / Rail (live injector count & type)
            add(
                buildPart(
                    id = Car3dPartId.FUEL_INJECTION,
                    badgeValue = if (!isEv && trimSum != null) String.format(Locale.US, "%+.0f", trimSum) else "--",
                    badgeUnit = if (!isEv && trimSum != null) "%" else "",
                    health = when {
                        isEv -> PartHealth.NO_DATA
                        trimSum != null && abs(trimSum) >= fuel.fuelTrimLimitPct -> PartHealth.WARNING
                        else -> defaultHealth
                    },
                    basis = if (isEv) ValueBasis.OFFLINE else basisForObd,
                    metrics = listOf(
                        Car3dPartMetric("Injectors", if (isEv) "0" else "${resolvedSpec.injectorCount}", resolvedSpec.injectorTypeLabel.substringBefore(' '), if (resolvedSpec.isEstimatedSpec) ValueBasis.ESTIMATED else ValueBasis.MEASURED, defaultHealth),
                        Car3dPartMetric("STFT B1", snapshot?.stftPercent?.let { String.format(Locale.US, "%+.1f", it) } ?: "--", "%", basisForObd, defaultHealth),
                        Car3dPartMetric("LTFT B1", snapshot?.ltftPercent?.let { String.format(Locale.US, "%+.1f", it) } ?: "--", "%", basisForObd, defaultHealth),
                        Car3dPartMetric("Fuel Flow", fuelEconomy.fuelFlowLph?.let { fmt(it, 2) } ?: "--", fuel.flowUnitMetric, if (fuelEconomy.hasValidSample) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Ethanol (0152)", ecuInfo?.ethanolPct?.let { fmt(it, 0) } ?: "--", "%", if (ecuInfo?.ethanolPct != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("P017") || it.startsWith("P020") || it.startsWith("P008") },
                    summary = "${resolvedSpec.injectorCount}× ${resolvedSpec.injectorTypeLabel}. Tracks fuel trims & stoichiometric balance.",
                    fuelApplicable = !isEv,
                )
            )
            // 5. 12V Battery & Alternator (explicit IS CHARGING + SOH/SOC/CCA)
            add(
                buildPart(
                    id = Car3dPartId.BATTERY_12V_ALT,
                    badgeValue = power.busVoltageV?.let { fmt(it, 1) } ?: "--",
                    badgeUnit = if (power.busVoltageV != null) "V" else "",
                    health = batteryHealth,
                    basis = if (power.hasLiveVehicle) ValueBasis.MEASURED else ValueBasis.OFFLINE,
                    metrics = buildList {
                        add(Car3dPartMetric("Is Charging", if (!power.hasLiveVehicle) "OFF" else if (power.isChargingActive) "YES (${power.chargingStatusLabel})" else "NO (${power.chargingStatusLabel})", "", power.basis, batteryHealth))
                        add(Car3dPartMetric("Bus Voltage", power.busVoltageV?.let { fmt(it, 2) } ?: "--", "V", power.basis, batteryHealth))
                        add(Car3dPartMetric("Total Load", power.totalCurrentA?.let { fmt(it, 1) } ?: "--", "A", power.basis, batteryHealth))
                        add(Car3dPartMetric("Total Power", power.totalPowerW?.let { fmt(it, 0) } ?: "--", "W", power.basis, batteryHealth))
                        add(Car3dPartMetric("Alt Headroom", power.headroomPct?.let { fmt(it, 0) } ?: "--", "%", ValueBasis.ESTIMATED, batteryHealth))
                        batteryHealthRes?.let { bh ->
                            add(Car3dPartMetric("Batt SOC / SOH", "${bh.socPct.roundToInt()} / ${bh.sohPct.roundToInt()}", "%", ValueBasis.MEASURED, defaultHealth))
                            add(Car3dPartMetric("Measured CCA", "${bh.measuredCca}", "A", ValueBasis.MEASURED, defaultHealth))
                            add(Car3dPartMetric("Resistance", fmt(bh.internalResistanceMohm, 1), "mΩ", ValueBasis.MEASURED, defaultHealth))
                        }
                    },
                    relatedDtcs = dtcsMatching { it.startsWith("P056") || it.startsWith("P062") },
                    summary = "Charging: ${power.chargingStatusLabel} (${power.busVoltageSource}).${batteryHealthRes?.let { " SOH ${it.sohPct.roundToInt()}%, ${it.measuredCca} CCA." }.orEmpty()} Open Cables tab to toggle accessories.",
                )
            )
            // 6. ECM
            val ecmScanMod = fullScanReport?.modules?.firstOrNull { it.module.id.contains("ECM", true) || it.module.txHeader == "7E0" }
            add(
                buildPart(
                    id = Car3dPartId.ECU_POWERTRAIN_ECM,
                    badgeValue = when {
                        ecmScanMod != null && ecmScanMod.status == EcuModuleScanStatus.FAULTS_FOUND -> "${ecmScanMod.findings.size} DTC"
                        dtcs.isNotEmpty() -> "${dtcs.size} DTC"
                        isConnected -> "OK"
                        else -> "--"
                    },
                    badgeUnit = "",
                    health = if (dtcs.isNotEmpty()) PartHealth.WARNING else defaultHealth,
                    basis = basisForObd,
                    metrics = listOf(
                        Car3dPartMetric("VIN", ecuInfo?.vinInfo?.vin ?: "--", "", if (ecuInfo?.vinInfo != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("ECU Name", ecuInfo?.ecuName ?: "--", "", if (ecuInfo?.ecuName != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Cal ID", ecuInfo?.calibrationId ?: "--", "", if (ecuInfo?.calibrationId != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Protocol", ecuInfo?.protocolName ?: "--", "", if (ecuInfo?.protocolName != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = dtcs.map { it.code },
                    summary = "Main engine/powertrain computer handling OBD-II Mode 01/03/04/09 diagnostics and fuel/spark control.",
                )
            )
            // 7. EPS Steering + SAS (pulls live steering angle from All Sensors / OBDb / OpenDBC!)
            val epsScanMod = findScanModule("eps", "pscm", "steering", "sas", "730")
            val epsCpx = findCpxEcu("eps", "steer", "pscm", "sas")
            val epsDtcs = dtcsMatching { it.startsWith("C1") || it.startsWith("U0131") || it.startsWith("C046") }
            add(
                buildPart(
                    id = Car3dPartId.EPS_STEERING,
                    badgeValue = steeringAngleDeg?.let { String.format(Locale.US, "%+.0f°", it) }
                        ?: (power.items.firstOrNull { it.id == "eps" }?.currentA?.let { fmt(it, 1) } ?: "--"),
                    badgeUnit = if (steeringAngleDeg != null) "SAS" else if (power.hasLiveVehicle) "A" else "",
                    health = if (epsDtcs.isNotEmpty() || epsScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND) PartHealth.WARNING else defaultHealth,
                    basis = if (steeringAngleDeg != null || epsScanMod != null) ValueBasis.MEASURED else if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = buildList {
                        add(Car3dPartMetric("Steering Angle", steeringAngleDeg?.let { String.format(Locale.US, "%+.1f", it) } ?: "--", "deg", if (steeringAngleDeg != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth))
                        add(Car3dPartMetric("EPS Scan", epsScanMod?.status?.label ?: (epsCpx?.requestHex?.let { "Map $it" } ?: "Not scanned"), "", if (epsScanMod != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth))
                        add(Car3dPartMetric("Lat Grip", String.format(Locale.US, "%.2f", abs(gForceUiState.currentLateralG)), "G", if (gForceUiState.isLive) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth))
                        add(Car3dPartMetric("Speed", speedFmt.first, speedFmt.second, basisForObd, defaultHealth))
                        add(Car3dPartMetric("OpenDBC Steer", if (steeringDbcMsgs.isNotEmpty()) "${steeringDbcMsgs.size} msg" else "--", "", if (steeringDbcMsgs.isNotEmpty()) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth))
                        steeringSensors.take(2).forEach { s ->
                            add(Car3dPartMetric(s.label.take(18), s.decodedValue ?: "--", s.unit, ValueBasis.MEASURED, defaultHealth))
                        }
                    },
                    relatedDtcs = epsDtcs,
                    summary = buildString {
                        append("Electric power steering & SAS (${epsCpx?.let { "${it.requestHex}→${it.responseHex}" } ?: "0x730→738"}). ")
                        if (steeringDbcMsgs.isNotEmpty()) append("DBC maps: ${steeringDbcMsgs.take(2).joinToString()}. ")
                        append("Draw peaks during parking turns and high lateral-G cornering.")
                    },
                )
            )
            // 8. ABS / ESP
            val absScanMod = fullScanReport?.modules?.firstOrNull { it.module.id.contains("ABS", true) || it.module.txHeader == "760" }
            val absDtcs = dtcsMatching { it.startsWith("C0") || it.startsWith("U0121") }
            add(
                buildPart(
                    id = Car3dPartId.ABS_ESP_MODULE,
                    badgeValue = when {
                        absScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> "${absScanMod.findings.size} DTC"
                        absScanMod?.status == EcuModuleScanStatus.CLEAN -> "CLEAN"
                        isConnected -> "READY"
                        else -> "--"
                    },
                    badgeUnit = "",
                    health = if (absScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND || absDtcs.isNotEmpty()) PartHealth.WARNING else defaultHealth,
                    basis = if (absScanMod != null) ValueBasis.MEASURED else if (isConnected) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("Scan Status", absScanMod?.status?.label ?: "Not scanned", "", if (absScanMod != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Brake G", String.format(Locale.US, "%.2f", (-gForceUiState.currentLongitudinalG).coerceAtLeast(0f)), "G", if (gForceUiState.isLive) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = absDtcs,
                    summary = "Anti-lock braking & stability module (standard UDS 0x760→768). Run Full Scan to query stored chassis faults.",
                )
            )
            // 9. Transmission / TCM
            val tcmScanMod = fullScanReport?.modules?.firstOrNull { it.module.id.contains("TCM", true) || it.module.txHeader == "7E1" }
            val tcmDtcs = dtcsMatching { it.startsWith("P07") || it.startsWith("P08") }
            add(
                buildPart(
                    id = Car3dPartId.TRANSMISSION_TCM,
                    badgeValue = speedFmt.first,
                    badgeUnit = speedFmt.second,
                    health = if (tcmDtcs.isNotEmpty() || tcmScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND) PartHealth.WARNING else defaultHealth,
                    basis = basisForObd,
                    metrics = listOf(
                        Car3dPartMetric("Vehicle Speed", speedFmt.first, speedFmt.second, basisForObd, defaultHealth),
                        Car3dPartMetric("TCM Status", tcmScanMod?.status?.label ?: "Not scanned", "", if (tcmScanMod != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = tcmDtcs,
                    summary = if (isEv) "Single-speed reduction gear & output torque path." else "Gearbox & shift controller (OBD 0x7E1→7E9).",
                )
            )
            // 10. HV Battery / BMS (ALWAYS available: live BMS on EV/PHEV/HEV, explicit N/A ICE on petrol/diesel/CNG)
            val bmsHealth = when {
                !isHvRelevant -> PartHealth.NO_DATA
                bmsScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> PartHealth.WARNING
                hvSoc == null -> PartHealth.NO_DATA
                hvSoc < 18.0 -> PartHealth.WARNING
                else -> defaultHealth
            }
            val bmsDtcs = dtcsMatching { it.startsWith("P0A") || it.startsWith("P1A") || it.startsWith("P0D") }
            add(
                buildPart(
                    id = Car3dPartId.HV_BATTERY_BMS,
                    titleOverride = if (isHvRelevant) "HV Traction Pack & BMS" else "BMS / HV Pack (12V-Only ICE)",
                    shortLabelOverride = if (isHvRelevant) "BMS/HV" else "BMS (N/A)",
                    badgeValue = when {
                        !isHvRelevant -> "N/A"
                        hvSoc != null -> fmt(hvSoc, 0)
                        bmsScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> "${bmsScanMod.findings.size} DTC"
                        bmsScanMod != null -> bmsScanMod.status.label
                        else -> "--"
                    },
                    badgeUnit = if (isHvRelevant && hvSoc != null) "%" else "",
                    health = if (bmsDtcs.isNotEmpty()) PartHealth.WARNING else bmsHealth,
                    basis = if (hvSoc != null || bmsScanMod != null || bmsSensors.isNotEmpty()) ValueBasis.MEASURED else ValueBasis.OFFLINE,
                    metrics = buildList {
                        add(Car3dPartMetric("BMS Status", if (!isHvRelevant) "N/A (ICE 12V)" else (bmsScanMod?.status?.label ?: if (hvSoc != null) "LIVE" else "Not scanned"), "", if (bmsScanMod != null || hvSoc != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, bmsHealth))
                        add(Car3dPartMetric("HV SOC (015B)", hvSoc?.let { fmt(it, 1) } ?: "--", "%", if (hvSoc != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, bmsHealth))
                        add(Car3dPartMetric("DC-DC / Bus", power.busVoltageV?.let { fmt(it, 2) } ?: "--", "V", power.basis, batteryHealth))
                        add(Car3dPartMetric("ECU Map", bmsCpx?.let { "${it.requestHex}→${it.responseHex}" } ?: "0x7E4→7EC", "", if (bmsCpx != null) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, bmsHealth))
                        if (bmsDbcMsgs.isNotEmpty()) add(Car3dPartMetric("OpenDBC BMS", "${bmsDbcMsgs.size} msg", "", ValueBasis.ESTIMATED, bmsHealth))
                        bmsSensors.take(2).forEach { s ->
                            add(Car3dPartMetric(s.label.take(18), s.decodedValue ?: "--", s.unit, ValueBasis.MEASURED, bmsHealth))
                        }
                        bmsObdb.take(2).forEach { r ->
                            add(Car3dPartMetric(r.name.take(18), r.formattedValue, r.unitLabel, ValueBasis.MEASURED, bmsHealth))
                        }
                    },
                    relatedDtcs = bmsDtcs,
                    summary = if (isHvRelevant) {
                        "Under-floor HV traction pack & BMS (${bmsCpx?.let { "${it.requestHex}→${it.responseHex}" } ?: "0x7E4→7EC"}). Keeps the 12V bus charged via DC-DC."
                    } else {
                        "Pure ${fuel.shortBadge} car — no HV traction BMS fitted. Inspect 12V Battery & Alternator instead."
                    },
                    fuelApplicable = isHvRelevant,
                )
            )
            // 11. BCM Relays & Gateway
            val bcmScanMod = fullScanReport?.modules?.firstOrNull { it.module.id.contains("BCM", true) || it.module.txHeader == "7A0" }
            add(
                buildPart(
                    id = Car3dPartId.CABIN_HVAC_BCM,
                    badgeValue = if (power.hasLiveVehicle) (if (power.resolvedHeadlightsOn) "DRL ON" else "READY") else "--",
                    badgeUnit = "",
                    health = if (bcmScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND) PartHealth.WARNING else defaultHealth,
                    basis = if (bcmScanMod != null) ValueBasis.MEASURED else if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("BCM Status", bcmScanMod?.status?.label ?: "Not scanned", "", if (bcmScanMod != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Ext Lights", if (power.resolvedHeadlightsOn) "ON" else "OFF", "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Rear Defog", if (power.resolvedRearDefogOn) "ON" else "OFF", "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Cabin Noise", noiseByZone[AcousticZone.CABIN_FRONT]?.avgSplDb?.let { fmt(it, 1) } ?: "--", "dB", if (noiseByZone[AcousticZone.CABIN_FRONT] != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("B") },
                    summary = "Body control module (0x7A0→7A8), exterior lighting relays, rear defogger & body gateway.",
                )
            )
            // 11b. A/C Compressor & Climate Unit
            add(
                buildPart(
                    id = Car3dPartId.AC_CLIMATE_UNIT,
                    badgeValue = acStatusLabel,
                    badgeUnit = "",
                    health = defaultHealth,
                    basis = if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("A/C Clutch", if (!power.hasLiveVehicle) "OFF" else if (power.resolvedAcOn) "ENGAGED" else "OFF", "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Blower Fan", if (power.hasLiveVehicle) "Level ${power.resolvedAcFanLevel}/4" else "--", "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Ambient/IAT", iatFmt.first, iatFmt.second, basisForObd, defaultHealth),
                        Car3dPartMetric("A/C Draw", power.items.firstOrNull { it.id == "ac_climate" }?.powerW?.let { fmt(it, 0) } ?: "--", "W", power.basis, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("B10") || it.startsWith("B12") },
                    summary = "Dedicated A/C compressor clutch + cabin blower fan load. Toggle A/C usage live inside Part or Cables tab.",
                )
            )
            // 11c. Interior & Cabin Lighting
            add(
                buildPart(
                    id = Car3dPartId.INTERIOR_LIGHTING,
                    badgeValue = interiorLightsLabel,
                    badgeUnit = "",
                    health = defaultHealth,
                    basis = if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("Dome / Cabin", interiorLightsLabel, "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Est. Draw", power.items.firstOrNull { it.id == "interior_lights" }?.currentA?.let { fmt(it, 1) } ?: "--", "A", power.basis, defaultHealth),
                        Car3dPartMetric("Power", power.items.firstOrNull { it.id == "interior_lights" }?.powerW?.let { fmt(it, 0) } ?: "--", "W", power.basis, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("B14") || it.startsWith("B16") },
                    summary = "Interior dome, map, footwell & ambient cabin lamps fed by BCM 10A circuit.",
                )
            )
            // 11d. Multimedia, Audio & Nav
            add(
                buildPart(
                    id = Car3dPartId.MULTIMEDIA_AUDIO,
                    badgeValue = multimediaLabel,
                    badgeUnit = "",
                    health = defaultHealth,
                    basis = if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("Head Unit", multimediaLabel, "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Est. Draw", power.items.firstOrNull { it.id == "multimedia" }?.currentA?.let { fmt(it, 1) } ?: "--", "A", power.basis, defaultHealth),
                        Car3dPartMetric("Power", power.items.firstOrNull { it.id == "multimedia" }?.powerW?.let { fmt(it, 0) } ?: "--", "W", power.basis, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("U01") || it.startsWith("B1A") },
                    summary = "Infotainment touchscreen, amplifier, Bluetooth & navigation module on body/accessory bus.",
                )
            )
            // 11e. Doors, Latches & Central Locks (driven by live VehicleLockState)
            val doorHealth = when {
                !isConnected -> PartHealth.NO_DATA
                dtcs.any { it.code.startsWith("B1") } -> PartHealth.WARNING
                lockState.bodyCapability == EcuLockCapability.GATEWAY_READ_ONLY -> PartHealth.WATCH
                else -> defaultHealth
            }
            add(
                buildPart(
                    id = Car3dPartId.DOORS_AND_LOCKS,
                    badgeValue = if (isConnected) doorLockLabel else "--",
                    badgeUnit = "",
                    health = doorHealth,
                    basis = if (lockState.doorsLocked != null) ValueBasis.MEASURED else if (isConnected) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("Doors State", doorLockLabel, "", if (lockState.doorsLocked != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, doorHealth),
                        Car3dPartMetric("Auto-Lock", lockState.autoLockAtSpeed?.let { if (it) "ON" else "OFF" } ?: "--", "", if (lockState.autoLockAtSpeed != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Horn Chirp", lockState.lockHornChirp?.let { if (it) "ON" else "OFF" } ?: "--", "", if (lockState.lockHornChirp != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Safety Lock", if (lockState.ecuSettingsLocked) "LOCKED" else "ARMED", "", ValueBasis.MEASURED, defaultHealth),
                        Car3dPartMetric("BCM Access", lockState.bodyCapability.badge, "", if (isConnected) ValueBasis.MEASURED else ValueBasis.OFFLINE, doorHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("B1") },
                    summary = lockState.lastActionMessage ?: "Central door lock actuators & ajar switches (UDS 0x7A0). Open ECU & Locks to probe or control.",
                )
            )
            // 12. IPC / ADAS
            val ipcScanMod = fullScanReport?.modules?.firstOrNull { it.module.id.contains("IPC", true) || it.module.txHeader == "720" }
            add(
                buildPart(
                    id = Car3dPartId.INSTRUMENT_CLUSTER_ADAS,
                    badgeValue = allSensorsReport?.sensors?.count { !it.decodedValue.isNullOrBlank() && it.decodedValue != "--" }?.toString()
                        ?: if (isConnected) "ON" else "--",
                    badgeUnit = if (allSensorsReport != null) "PIDs" else "",
                    health = if (ipcScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND) PartHealth.WARNING else defaultHealth,
                    basis = if (allSensorsReport != null) ValueBasis.MEASURED else if (isConnected) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("IPC Status", ipcScanMod?.status?.label ?: "Not scanned", "", if (ipcScanMod != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Aux Draw", power.items.firstOrNull { it.id == "ipc" }?.powerW?.let { fmt(it, 0) } ?: "--", "W", power.basis, defaultHealth),
                        Car3dPartMetric("Mapped Zones", "${noiseByZone.size}/${AcousticZone.entries.size}", "", if (noiseByZone.isNotEmpty()) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("U0") },
                    summary = "Instrument cluster (0x720→728), infotainment, cameras/ADAS sensors, and driver warning alerts.",
                )
            )
            // 13. Exhaust / Catalyst / DPF
            add(
                buildPart(
                    id = Car3dPartId.EXHAUST_CAT_DPF,
                    titleOverride = if (isDiesel) "Exhaust, Turbo & DPF Filter" else "Exhaust & Catalytic Converter",
                    shortLabelOverride = if (isDiesel) "DPF/EGT" else "Exhaust",
                    badgeValue = if (isEv) "N/A" else (dpfSnapshot?.sootLoadPct?.let { fmt(it, 0) } ?: egtFmt.first),
                    badgeUnit = if (isEv) "" else if (dpfSnapshot?.sootLoadPct != null) "% soot" else egtFmt.second,
                    health = if (isEv) PartHealth.NO_DATA else exhaustHealth,
                    basis = when {
                        isEv -> ValueBasis.OFFLINE
                        dpfSnapshot?.supported == true || dpfSnapshot?.egtBank1TempC != null -> ValueBasis.MEASURED
                        egtSample != null || egtIsEstimatedOnly -> ValueBasis.ESTIMATED
                        else -> ValueBasis.OFFLINE
                    },
                    metrics = listOf(
                        Car3dPartMetric("EGT (B1S1)", egtFmt.first, egtFmt.second, if (dpfSnapshot?.egtBank1TempC != null) ValueBasis.MEASURED else if (estimatedEgtC != null) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, exhaustHealth),
                        Car3dPartMetric("Exhaust Flow", egtSample?.exhaustMassFlowGps?.let { fmt(it, 1) } ?: "--", "g/s", if (egtSample != null) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("DPF Soot", dpfSnapshot?.sootLoadPct?.let { fmt(it, 0) } ?: "--", "%", if (dpfSnapshot?.sootLoadPct != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, exhaustHealth),
                        Car3dPartMetric("Diff Press", dpfSnapshot?.diffPressureKpa?.let { fmt(it, 1) } ?: "--", "kPa", if (dpfSnapshot?.diffPressureKpa != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, exhaustHealth),
                        Car3dPartMetric("AdBlue/DEF", dpfSnapshot?.adblueLevelPct?.let { fmt(it, 0) } ?: "--", "%", if (dpfSnapshot?.adblueLevelPct != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                    ),
                    relatedDtcs = dtcsMatching { it.startsWith("P042") || it.startsWith("P200") || it.startsWith("P246") },
                    summary = if (isEv) "Zero-emission BEV — no exhaust/catalyst/DPF fitted." else "Thermal exhaust & emissions line with live EGT, catalyst/DPF soot, and exhaust acoustic monitoring.",
                    fuelApplicable = !isEv,
                )
            )
            // 14–17. 4 Exterior Wheels / Brakes / TPMS / Bearings (+ Spare if present)
            add(wheelPart(Car3dPartId.WHEEL_FL, TirePosition.FL))
            add(wheelPart(Car3dPartId.WHEEL_FR, TirePosition.FR))
            add(wheelPart(Car3dPartId.WHEEL_RL, TirePosition.RL))
            add(wheelPart(Car3dPartId.WHEEL_RR, TirePosition.RR))
            if (hasSpareTpms) {
                add(wheelPart(Car3dPartId.WHEEL_SPARE, TirePosition.SPARE))
            }
            // 18. Airbag / SRS Restraints Module
            val srsHealth = when {
                srsDtcs.isNotEmpty() || srsScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> PartHealth.FAULT
                srsScanMod?.status == EcuModuleScanStatus.CLEAN -> PartHealth.OPTIMAL
                srsScanMod?.status == EcuModuleScanStatus.NO_RESPONSE -> PartHealth.WATCH
                else -> defaultHealth
            }
            add(
                buildPart(
                    id = Car3dPartId.SRS_AIRBAG,
                    badgeValue = srsStatusLabel,
                    badgeUnit = "",
                    health = srsHealth,
                    basis = if (srsScanMod != null || srsSensors.isNotEmpty()) ValueBasis.MEASURED else if (isConnected) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = buildList {
                        add(Car3dPartMetric("SRS / Airbag", srsStatusLabel, "", if (srsScanMod != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, srsHealth))
                        add(Car3dPartMetric("ECU Address", srsCpx?.let { "${it.requestHex}→${it.responseHex}" } ?: (srsScanMod?.module?.txHeader?.let { "0x$it→${srsScanMod.module.rxHeader}" } ?: "0x7E3 / 7B0"), "", ValueBasis.ESTIMATED, srsHealth))
                        add(Car3dPartMetric("Airbag DTCs", "${srsDtcs.size}", "", if (isConnected) ValueBasis.MEASURED else ValueBasis.OFFLINE, if (srsDtcs.isNotEmpty()) PartHealth.FAULT else srsHealth))
                        add(Car3dPartMetric("Sensors Read", "${srsSensors.size}", "", if (allSensorsReport != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, srsHealth))
                        srsSensors.take(3).forEach { s ->
                            add(Car3dPartMetric(s.label.take(18), s.decodedValue ?: "--", s.unit, ValueBasis.MEASURED, srsHealth))
                        }
                    },
                    relatedDtcs = srsDtcs,
                    summary = "Safety Restraint System covering driver/passenger/side/curtain airbags, clockspring & pretensioners. Never probe yellow connectors with a multimeter.",
                )
            )
            // 19. Exterior Lighting & LCM Module
            add(
                buildPart(
                    id = Car3dPartId.EXTERIOR_LIGHTING_LCM,
                    badgeValue = extLightsStatus,
                    badgeUnit = "",
                    health = if (lightsDtcs.isNotEmpty() || lightsScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND) PartHealth.WARNING else defaultHealth,
                    basis = if (lightsScanMod != null || lightsSensors.isNotEmpty() || accessoryLoads.headlightsOn != null) ValueBasis.MEASURED else if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = buildList {
                        add(Car3dPartMetric("Low Beam / DRL", if (power.resolvedHeadlightsOn) "ON" else "OFF", "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth))
                        add(Car3dPartMetric("Rear Defog", if (power.resolvedRearDefogOn) "ON" else "OFF", "", if (power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth))
                        add(Car3dPartMetric("Light Draw", power.items.firstOrNull { it.id == "headlights" }?.currentA?.let { fmt(it, 1) } ?: "--", "A", power.basis, defaultHealth))
                        add(Car3dPartMetric("ECU Map", lightsCpx?.let { "${it.requestHex}→${it.responseHex}" } ?: "0x7A0 / 7C4", "", ValueBasis.ESTIMATED, defaultHealth))
                        if (lightsDbcMsgs.isNotEmpty()) add(Car3dPartMetric("OpenDBC Lamps", "${lightsDbcMsgs.size} msg", "", ValueBasis.ESTIMATED, defaultHealth))
                        lightsSensors.take(2).forEach { s ->
                            add(Car3dPartMetric(s.label.take(18), s.decodedValue ?: "--", s.unit, ValueBasis.MEASURED, defaultHealth))
                        }
                    },
                    relatedDtcs = lightsDtcs,
                    summary = "Exterior lighting module (DRL, low/high beam, fog, brake, turn/hazard & auto-leveling). Toggle Headlights in Cables tab.",
                )
            )
            // 20. On-Board Charger & DC-DC Converter
            val obcDtcs = dtcsMatching { it.startsWith("P0D") || it.startsWith("P0A0") || it.startsWith("P0A9") }
            add(
                buildPart(
                    id = Car3dPartId.OBC_CHARGER_DCDC,
                    badgeValue = when {
                        !isHvRelevant -> "N/A"
                        obcScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> "${obcScanMod.findings.size} DTC"
                        power.isChargingActive -> "DC-DC"
                        else -> "READY"
                    },
                    badgeUnit = "",
                    health = if (!isHvRelevant) PartHealth.NO_DATA else if (obcDtcs.isNotEmpty() || obcScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND) PartHealth.WARNING else defaultHealth,
                    basis = if (obcScanMod != null) ValueBasis.MEASURED else if (isHvRelevant && power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("Converter", if (!isHvRelevant) "N/A (ICE)" else if (power.isChargingActive) "ACTIVE" else "STANDBY", "", if (isHvRelevant && power.hasLiveVehicle) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("12V Output", power.busVoltageV?.let { fmt(it, 2) } ?: "--", "V", power.basis, batteryHealth),
                        Car3dPartMetric("ECU Map", obcCpx?.let { "${it.requestHex}→${it.responseHex}" } ?: "0x7E5 / 764", "", ValueBasis.ESTIMATED, defaultHealth),
                    ),
                    relatedDtcs = obcDtcs,
                    summary = if (isHvRelevant) "AC on-board charger & HV→12V DC-DC converter keeping the auxiliary battery charged." else "Not fitted on pure ${fuel.shortBadge} vehicles — 12V Alternator handles charging.",
                    fuelApplicable = isHvRelevant,
                )
            )
            // 21. Central Gateway & OBD-II DLC
            add(
                buildPart(
                    id = Car3dPartId.GATEWAY_CAN_GW,
                    badgeValue = gwStatusLabel,
                    badgeUnit = "",
                    health = when {
                        !isConnected -> PartHealth.NO_DATA
                        gwDtcs.isNotEmpty() || gwScanMod?.status == EcuModuleScanStatus.FAULTS_FOUND -> PartHealth.WARNING
                        (power.harnessDropV ?: 0.0) >= 0.45 -> PartHealth.WARNING
                        else -> defaultHealth
                    },
                    basis = if (isConnected) ValueBasis.MEASURED else ValueBasis.OFFLINE,
                    metrics = listOf(
                        Car3dPartMetric("Protocol", ecuInfo?.protocolName ?: if (isConnected) "AUTO" else "--", "", basisForObd, defaultHealth),
                        Car3dPartMetric("ECUs Scanned", "${fullScanReport?.respondingCount ?: 0}/${fullScanReport?.modules?.size ?: 0}", "", if (fullScanReport != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Lib ECU Maps", "${caruspexEcus.size + hondaSystems.size}", "", if (caruspexEcus.isNotEmpty() || hondaSystems.isNotEmpty()) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("OpenDBC Msgs", "${opendbcMessageNames.size}", "", if (opendbcMessageNames.isNotEmpty()) ValueBasis.ESTIMATED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Decoded PIDs", "${decodedSensors.size}", "", if (allSensorsReport != null) ValueBasis.MEASURED else ValueBasis.OFFLINE, defaultHealth),
                        Car3dPartMetric("Harness Drop", power.harnessDropV?.let { fmt(it, 2) } ?: "--", "V", power.basis, defaultHealth),
                    ),
                    relatedDtcs = gwDtcs,
                    summary = "Central CAN gateway (${gwCpx?.let { "${it.requestHex}→${it.responseHex}" } ?: if (is29BitCan) "0x18DB33F1 (29-bit)" else "0x710 / 7DF"}) bridging HS-CAN, Body/MS-CAN, OBD-II DLC & offline libraries.",
                )
            )
        }

        // Build unified All-Cars Module Directory uniting 3D parts + FullScan + Caruspex ECUs + Honda HDS + OpenDBC
        val moduleDirectory = buildList {
            fun catForPart(id: Car3dPartId): ModuleDirectoryCategory = when (id) {
                Car3dPartId.ENGINE_BLOCK, Car3dPartId.INTAKE_TURBO, Car3dPartId.COOLING_RADIATOR,
                Car3dPartId.FUEL_INJECTION, Car3dPartId.ECU_POWERTRAIN_ECM, Car3dPartId.TRANSMISSION_TCM,
                Car3dPartId.EXHAUST_CAT_DPF -> ModuleDirectoryCategory.POWERTRAIN
                Car3dPartId.HV_BATTERY_BMS, Car3dPartId.OBC_CHARGER_DCDC -> ModuleDirectoryCategory.BMS_EV
                Car3dPartId.EPS_STEERING, Car3dPartId.ABS_ESP_MODULE -> ModuleDirectoryCategory.CHASSIS_EPS
                Car3dPartId.SRS_AIRBAG -> ModuleDirectoryCategory.SRS_SAFETY
                Car3dPartId.CABIN_HVAC_BCM, Car3dPartId.AC_CLIMATE_UNIT, Car3dPartId.INTERIOR_LIGHTING,
                Car3dPartId.EXTERIOR_LIGHTING_LCM, Car3dPartId.MULTIMEDIA_AUDIO, Car3dPartId.DOORS_AND_LOCKS,
                Car3dPartId.INSTRUMENT_CLUSTER_ADAS, Car3dPartId.GATEWAY_CAN_GW, Car3dPartId.BATTERY_12V_ALT -> ModuleDirectoryCategory.BCM_LIGHTS
                Car3dPartId.WHEEL_FL, Car3dPartId.WHEEL_FR, Car3dPartId.WHEEL_RL, Car3dPartId.WHEEL_RR, Car3dPartId.WHEEL_SPARE -> ModuleDirectoryCategory.TPMS
            }
            fun catForText(raw: String): ModuleDirectoryCategory {
                val k = raw.lowercase(Locale.US)
                return when {
                    k.contains("srs") || k.contains("airbag") || k.contains("rcm") || k.contains("restraint") || k.contains("occup") -> ModuleDirectoryCategory.SRS_SAFETY
                    k.contains("bms") || k.contains("hv") || k.contains("ev") || k.contains("obc") || k.contains("charger") || k.contains("dcdc") || k.contains("hybrid") -> ModuleDirectoryCategory.BMS_EV
                    k.contains("tpms") || k.contains("tire") || k.contains("tyre") -> ModuleDirectoryCategory.TPMS
                    k.contains("eps") || k.contains("steer") || k.contains("abs") || k.contains("esp") || k.contains("vsa") || k.contains("brake") || k.contains("epb") || k.contains("sas") -> ModuleDirectoryCategory.CHASSIS_EPS
                    k.contains("bcm") || k.contains("light") || k.contains("lcm") || k.contains("hvac") || k.contains("ac") || k.contains("door") || k.contains("ipc") || k.contains("cluster") || k.contains("media") || k.contains("gw") || k.contains("gateway") -> ModuleDirectoryCategory.BCM_LIGHTS
                    k.contains("ecm") || k.contains("pcm") || k.contains("eng") || k.contains("tcm") || k.contains("trans") || k.contains("fuel") || k.contains("dpf") -> ModuleDirectoryCategory.POWERTRAIN
                    else -> ModuleDirectoryCategory.LIBRARY_ECUS
                }
            }
            for (p in parts) {
                add(
                    Car3dModuleDirectoryEntry(
                        id = "part_${p.id.name}",
                        name = p.title,
                        shortCode = p.shortLabel,
                        category = catForPart(p.id),
                        addressHex = p.ecuAddress ?: p.group.label,
                        sourceBadge = if (!p.isFuelApplicable) "N/A" else if (p.basis == ValueBasis.MEASURED) (if (isSimulated) "SIM" else "LIVE") else p.basis.badge,
                        statusLabel = if (!p.isFuelApplicable) "N/A (ICE)" else p.health.label,
                        health = p.health,
                        headlineValue = if (p.badgeUnit.isNotBlank()) "${p.badgeValue} ${p.badgeUnit}" else p.badgeValue,
                        detailNote = p.summary,
                        dtcCount = p.relatedDtcs.size,
                        sensorCount = p.metrics.size,
                        linkedPartId = p.id,
                        actionTarget = p.actionTarget,
                    )
                )
            }
            // Extra ECUs returned by live FullVehicleScanReport
            val existingAddrs = parts.mapNotNull { it.ecuAddress?.uppercase(Locale.US) }.toSet()
            fullScanReport?.modules.orEmpty().forEach { res ->
                val addr = "0x${res.module.txHeader}→${res.module.rxHeader}"
                val matchedPart = when {
                    res.module.id.contains("SRS", true) || res.module.name.contains("Airbag", true) -> Car3dPartId.SRS_AIRBAG
                    res.module.id.contains("ABS", true) -> Car3dPartId.ABS_ESP_MODULE
                    res.module.id.contains("EPS", true) || res.module.id.contains("PSCM", true) -> Car3dPartId.EPS_STEERING
                    res.module.id.contains("BCM", true) -> Car3dPartId.CABIN_HVAC_BCM
                    res.module.id.contains("BMS", true) || res.module.id.contains("HV", true) -> Car3dPartId.HV_BATTERY_BMS
                    res.module.id.contains("TPMS", true) -> Car3dPartId.WHEEL_FL
                    res.module.id.contains("ECM", true) || res.module.txHeader == "7E0" -> Car3dPartId.ECU_POWERTRAIN_ECM
                    res.module.id.contains("TCM", true) || res.module.txHeader == "7E1" -> Car3dPartId.TRANSMISSION_TCM
                    res.module.id.contains("IPC", true) -> Car3dPartId.INSTRUMENT_CLUSTER_ADAS
                    res.module.id.contains("GW", true) -> Car3dPartId.GATEWAY_CAN_GW
                    else -> null
                }
                val h = when (res.status) {
                    EcuModuleScanStatus.FAULTS_FOUND -> PartHealth.FAULT
                    EcuModuleScanStatus.CLEAN -> if (isSimulated) PartHealth.SIMULATED else PartHealth.OPTIMAL
                    EcuModuleScanStatus.NO_RESPONSE -> PartHealth.NO_DATA
                    else -> PartHealth.WATCH
                }
                add(
                    Car3dModuleDirectoryEntry(
                        id = "scan_${res.module.txHeader}_${res.module.id}",
                        name = res.module.name,
                        shortCode = res.module.id.take(8),
                        category = catForText("${res.module.id} ${res.module.name} ${res.module.category}"),
                        addressHex = addr,
                        sourceBadge = "SCAN",
                        statusLabel = res.status.label,
                        health = h,
                        headlineValue = if (res.findings.isNotEmpty()) "${res.findings.size} DTC" else res.status.label,
                        detailNote = "${res.module.category} · ${res.responseMs} ms${res.rawSummary.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                        dtcCount = res.findings.size,
                        linkedPartId = matchedPart,
                        actionTarget = Car3dDetailTarget.FULL_SCAN,
                    )
                )
            }
            // Brand-specific UDS ECU addresses from Caruspex (625 ECUs across 35 brands)
            caruspexEcus.take(36).forEach { ecu ->
                val addr = "0x${ecu.requestHex}→${ecu.responseHex}"
                if (addr.uppercase(Locale.US) !in existingAddrs) {
                    add(
                        Car3dModuleDirectoryEntry(
                            id = "cpx_${ecu.brand}_${ecu.requestHex}_${ecu.name.hashCode()}",
                            name = ecu.name.ifBlank { ecu.kind },
                            shortCode = ecu.kind.take(8).uppercase(Locale.US),
                            category = catForText("${ecu.kind} ${ecu.name} ${ecu.note}"),
                            addressHex = "$addr (${ecu.bits}-bit)",
                            sourceBadge = "CPX",
                            statusLabel = "CATALOG",
                            health = PartHealth.NO_DATA,
                            headlineValue = ecu.requestHex,
                            detailNote = "${ecu.brand}${ecu.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}",
                            linkedPartId = when (catForText("${ecu.kind} ${ecu.name}")) {
                                ModuleDirectoryCategory.SRS_SAFETY -> Car3dPartId.SRS_AIRBAG
                                ModuleDirectoryCategory.BMS_EV -> Car3dPartId.HV_BATTERY_BMS
                                ModuleDirectoryCategory.TPMS -> Car3dPartId.WHEEL_FL
                                ModuleDirectoryCategory.CHASSIS_EPS -> Car3dPartId.EPS_STEERING
                                ModuleDirectoryCategory.BCM_LIGHTS -> Car3dPartId.CABIN_HVAC_BCM
                                ModuleDirectoryCategory.POWERTRAIN -> Car3dPartId.ECU_POWERTRAIN_ECM
                                else -> null
                            },
                            actionTarget = Car3dDetailTarget.CARUSPEX,
                        )
                    )
                }
            }
            // Honda HDS Systems (when Honda/Acura vehicle)
            hondaSystems.take(28).forEach { sys ->
                add(
                    Car3dModuleDirectoryEntry(
                        id = "hds_${sys.name}",
                        name = sys.display.ifBlank { sys.name },
                        shortCode = sys.name.take(8).uppercase(Locale.US),
                        category = catForText("${sys.name} ${sys.display} ${sys.family}"),
                        addressHex = "HDS ${sys.family.ifBlank { sys.type }}",
                        sourceBadge = "HDS",
                        statusLabel = "SYSTEM",
                        health = PartHealth.NO_DATA,
                        headlineValue = sys.family.ifBlank { "SYS" },
                        detailNote = "Honda HDS 3.105 · ${sys.type}",
                        linkedPartId = when (catForText("${sys.name} ${sys.display}")) {
                            ModuleDirectoryCategory.SRS_SAFETY -> Car3dPartId.SRS_AIRBAG
                            ModuleDirectoryCategory.BMS_EV -> Car3dPartId.HV_BATTERY_BMS
                            ModuleDirectoryCategory.TPMS -> Car3dPartId.WHEEL_FL
                            ModuleDirectoryCategory.CHASSIS_EPS -> Car3dPartId.EPS_STEERING
                            ModuleDirectoryCategory.BCM_LIGHTS -> Car3dPartId.CABIN_HVAC_BCM
                            ModuleDirectoryCategory.POWERTRAIN -> Car3dPartId.ECU_POWERTRAIN_ECM
                            else -> null
                        },
                        actionTarget = Car3dDetailTarget.HONDA_HDS,
                    )
                )
            }
            // OpenDBC matched CAN bus summary row
            if (opendbcMessageNames.isNotEmpty()) {
                add(
                    Car3dModuleDirectoryEntry(
                        id = "dbc_summary",
                        name = "OpenDBC Signals (${matchedDbcName.ifBlank { "CAN Bus" }})",
                        shortCode = "CAN DBC",
                        category = ModuleDirectoryCategory.LIBRARY_ECUS,
                        addressHex = "CAN 500k",
                        sourceBadge = "DBC",
                        statusLabel = "OFFLINE",
                        health = PartHealth.NO_DATA,
                        headlineValue = "${opendbcMessageNames.size} msgs",
                        detailNote = opendbcMessageNames.take(4).joinToString(", "),
                        sensorCount = opendbcMessageNames.size,
                        linkedPartId = Car3dPartId.GATEWAY_CAN_GW,
                        actionTarget = Car3dDetailTarget.OPENDBC,
                    )
                )
            }
        }

        val latestNoise = acousticUiState.latestFrame
        val latestNoiseZone = latestNoise?.let { f -> AcousticZone.entries.firstOrNull { it.name == f.zone } }
        val latestNoiseSev = latestNoiseZone?.let { noiseByZone[it]?.severity }

        return Car3dSceneSnapshot(
            parts = parts,
            powerBreakdown = power,
            fuelType = fuel,
            vehicleTitle = vehicleTitle.ifBlank { "No Vehicle Connected" },
            isConnected = isConnected,
            isSimulated = isSimulated,
            activeDtcCount = allDtcCodes.size,
            rpm = snapshot?.rpm,
            speedKmh = snapshot?.speedKmh,
            coolantTempC = snapshot?.coolantTempC,
            egtTempC = estimatedEgtC,
            busVoltageV = power.busVoltageV,
            hybridSocPct = hvSoc,
            activeNoiseDb = latestNoise?.estimatedSplDb,
            activeNoiseZone = latestNoiseZone,
            activeNoiseSeverity = latestNoiseSev,
            micCount = acousticUiState.availableMics.size,
            isNoiseMappingOn = acousticUiState.isCapturing,
            isSimulatingNoise = acousticUiState.isSimulating,
            hasMicPermission = acousticUiState.hasMicPermission,
            noiseFindings = acousticUiState.findings,
            noiseEventLog = noiseEventLog,
            brakingIntensity = (-gForceUiState.currentLongitudinalG).coerceIn(0f, 1.5f),
            lateralG = gForceUiState.currentLateralG,
            longitudinalG = gForceUiState.currentLongitudinalG,
            isCoolingActive = isCoolingActive,
            isCoolingStatusLabel = isCoolingStatusLabel,
            isChargingActive = power.isChargingActive,
            isChargingStatusLabel = power.chargingStatusLabel,
            hasDualIntake = resolvedSpec.hasDualIntake,
            hasDualBank = resolvedSpec.hasDualBank,
            dualIntakeLabel = if (resolvedSpec.hasDualIntake) "Dual Intake" else "Single Intake",
            doorLockLabel = doorLockLabel,
            acStatusLabel = acStatusLabel,
            interiorLightsLabel = interiorLightsLabel,
            multimediaLabel = multimediaLabel,
            tpmsActiveCount = tpmsActiveCount,
            hasSpareTpms = hasSpareTpms,
            accessoryLoads = accessoryLoads,
            specSourceLabel = resolvedSpec.specSourceLabel,
            moduleDirectory = moduleDirectory,
            steeringAngleDeg = steeringAngleDeg,
            srsStatusLabel = srsStatusLabel,
            exteriorLightsLabel = extLightsStatus,
            bmsStatusLabel = if (!isHvRelevant) "N/A (ICE)" else (hvSoc?.let { "${it.roundToInt()}%" } ?: (bmsScanMod?.status?.label ?: "OFF")),
            gatewayStatusLabel = gwStatusLabel,
            totalDiscoveredEcuCount = (fullScanReport?.respondingCount ?: 0) + caruspexEcus.size + hondaSystems.size,
            matchedDbcMessageCount = opendbcMessageNames.size,
            decodedSensorCount = decodedSensors.size,
        )
    }

    private fun defaultOfflinePowerItems(): List<ModulePowerItem> = listOf(
        ModulePowerItem("ecm_ign", "ECM, Ignition & Sensors", "ECM/Ign", Car3dPartId.ECU_POWERTRAIN_ECM, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("fuel_sys", "Fuel Pump & Injectors", "Fuel Sys", Car3dPartId.FUEL_INJECTION, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("cooling", "Radiator Fan & Pump", "Cooling", Car3dPartId.COOLING_RADIATOR, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("eps", "Electric Power Steering", "EPS", Car3dPartId.EPS_STEERING, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("abs", "ABS / ESP Hydraulics", "ABS/ESP", Car3dPartId.ABS_ESP_MODULE, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("ac_climate", "A/C Compressor & Blower", "A/C Unit", Car3dPartId.AC_CLIMATE_UNIT, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("headlights", "Exterior Headlights / DRL", "Ext Lights", Car3dPartId.CABIN_HVAC_BCM, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("interior_lights", "Interior & Cabin Lighting", "Int Lights", Car3dPartId.INTERIOR_LIGHTING, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("multimedia", "Multimedia, Audio & Nav", "Media", Car3dPartId.MULTIMEDIA_AUDIO, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("bcm", "BCM Relays & Gateway", "BCM", Car3dPartId.CABIN_HVAC_BCM, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("doors_locks", "Door Locks & Latches", "Doors", Car3dPartId.DOORS_AND_LOCKS, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
        ModulePowerItem("ipc", "Cluster (IPC) & ADAS", "IPC/ADAS", Car3dPartId.INSTRUMENT_CLUSTER_ADAS, null, null, null, 0.0, ValueBasis.OFFLINE, false, "Connect vehicle to measure"),
    )

    private fun fmt(v: Double, decimals: Int): String = String.format(Locale.US, "%.${decimals}f", v)
}
