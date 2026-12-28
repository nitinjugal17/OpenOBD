package com.example.openobd

import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.DriveCondition
import com.example.openobd.domain.acoustics.ZoneNoiseSummary
import com.example.openobd.domain.acoustics.ZoneSeverity
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.BatteryTesterUiState
import com.example.openobd.domain.battery.LiveBatteryReading
import com.example.openobd.domain.car3d.Car3dCamera
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dProjectionMath
import com.example.openobd.domain.car3d.Car3dTelemetryAssembler
import com.example.openobd.domain.car3d.PartHealth
import com.example.openobd.domain.car3d.ProjectedPin
import com.example.openobd.domain.car3d.ValueBasis
import com.example.openobd.domain.car3d.Vec3
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.gforce.GForceUiState
import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.VehicleDetectionResult
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.TpmsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Car3dXRayTest {

    @Test
    fun projectionMath_projectsRotatesZoomsAndShortestPathLerps() {
        val front = Vec3(0f, 0f, 2f)
        val center = Vec3(0f, 0f, 0f)
        val cam0 = Car3dCamera(yawDeg = 0f, pitchDeg = 0f, zoom = 1f)
        val pCenter = Car3dProjectionMath.project(center, cam0, 1000f, 600f)
        val pFront = Car3dProjectionMath.project(front, cam0, 1000f, 600f)
        assertTrue(pCenter.visible && pFront.visible)
        assertTrue("Front (+Z) must be closer (lower depth) than origin at yaw 0", pFront.depth < pCenter.depth)
        assertEquals(500f, pCenter.x, 0.5f)

        // Zoom increases perspective scale
        val pZoomed = Car3dProjectionMath.project(front, cam0.copy(zoom = 1.6f), 1000f, 600f)
        assertTrue(pZoomed.scale > pFront.scale)

        // Behind camera guard
        val pBehind = Car3dProjectionMath.project(Vec3(0f, 0f, 20f), cam0, 1000f, 600f)
        assertFalse(pBehind.visible)

        // Shortest-path yaw lerp across ±180° wrap boundary
        val midYaw = Car3dCamera.lerpAngleDeg(175f, -175f, 0.5f)
        assertTrue("Expected wrap across ±180°, got $midYaw", abs(midYaw) >= 179.9f)

        // CAD Mesh zoom reaches MICRO-DETAIL LOD (>=2.0×) and optimalFocusFor covers all 22 parts
        val maxCadZoom = Car3dCamera(zoom = 5.0f).clamped().zoom
        assertEquals(3.40f, maxCadZoom, 0.01f)
        assertEquals(com.example.openobd.domain.car3d.DetailLod.COMPONENT, com.example.openobd.domain.car3d.DetailLod.fromZoom(maxCadZoom))
        Car3dPartId.entries.forEach { pid ->
            val focus = Car3dCamera.optimalFocusFor(pid)
            assertTrue("Focus zoom for $pid should enter COMPONENT/SUBSYSTEM LOD", focus.zoom >= 1.90f)
        }

        // Declutter & Hit-test
        val rawPins = listOf(
            ProjectedPin(Car3dPartId.ENGINE_BLOCK, 500f, 300f, 500f, 300f, 5f, 1f),
            ProjectedPin(Car3dPartId.INTAKE_TURBO, 504f, 302f, 504f, 302f, 6f, 1f),
        )
        val spaced = Car3dProjectionMath.declutterPins(rawPins, 1000f, 600f, 80f, 30f, 40f, 20f)
        assertTrue("Overlapping pins must separate vertically", abs(spaced[0].labelY - spaced[1].labelY) >= 15f)
        assertEquals(Car3dPartId.ENGINE_BLOCK, Car3dProjectionMath.hitTestPin(500f, 300f, rawPins, 50f))
        assertNull(Car3dProjectionMath.hitTestPin(100f, 100f, rawPins, 40f))
    }

    @Test
    fun modulePowerEstimator_honorsOfflineState_dynamicLoads_andMeasuredClampCurrent() {
        val offline = Car3dTelemetryAssembler.estimateModulePower(
            snapshot = null,
            batteryUiState = BatteryTesterUiState(),
            detectedVehicle = VehicleDetectionResult(),
            fullScanReport = null,
            gForceUiState = GForceUiState(),
            isConnected = false,
            isSimulated = false,
        )
        assertFalse(offline.hasLiveVehicle)
        assertNull(offline.busVoltageV)
        assertNull(offline.totalCurrentA)
        assertEquals(ValueBasis.OFFLINE, offline.basis)

        // Cool idle vs hot coolant fan step-up + high-G EPS draw
        val coolIdle = Car3dTelemetryAssembler.estimateModulePower(
            snapshot = VehicleHealthSnapshot(rpm = 850.0, speedKmh = 0.0, coolantTempC = 78.0, engineLoadPercent = 20.0, voltageV = 14.0),
            batteryUiState = BatteryTesterUiState(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
            fullScanReport = null,
            gForceUiState = GForceUiState(currentLateralG = 0f),
            isConnected = true,
            isSimulated = false,
        )
        val hotCorner = Car3dTelemetryAssembler.estimateModulePower(
            snapshot = VehicleHealthSnapshot(rpm = 3200.0, speedKmh = 55.0, coolantTempC = 104.0, engineLoadPercent = 65.0, voltageV = 13.8),
            batteryUiState = BatteryTesterUiState(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
            fullScanReport = null,
            gForceUiState = GForceUiState(currentLateralG = 0.75f),
            isConnected = true,
            isSimulated = false,
        )
        assertTrue(coolIdle.hasLiveVehicle)
        val coolFan = coolIdle.items.first { it.id == "cooling" }.currentA ?: 0.0
        val hotFan = hotCorner.items.first { it.id == "cooling" }.currentA ?: 0.0
        assertTrue("Expected cooling fan draw to jump at 104°C ($hotFan > $coolFan)", hotFan > coolFan + 15.0)
        val straightEps = coolIdle.items.first { it.id == "eps" }.currentA ?: 0.0
        val turnEps = hotCorner.items.first { it.id == "eps" }.currentA ?: 0.0
        assertTrue("Expected EPS draw to jump under 0.75G turn ($turnEps > $straightEps)", turnEps > straightEps + 10.0)
        assertEquals(100.0, coolIdle.items.sumOf { it.sharePct }, 0.5)
        assertEquals(coolIdle.totalCurrentA ?: 0.0, coolIdle.items.sumOf { it.currentA ?: 0.0 }, 0.2)

        // Measured BLE clamp current overrides total with MEASURED basis
        val withClamp = Car3dTelemetryAssembler.estimateModulePower(
            snapshot = VehicleHealthSnapshot(rpm = 850.0, voltageV = 14.1),
            batteryUiState = BatteryTesterUiState(liveReading = LiveBatteryReading(voltageV = 14.1, currentA = 42.5)),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.DIESEL),
            fullScanReport = null,
            gForceUiState = GForceUiState(),
            isConnected = true,
            isSimulated = false,
        )
        assertEquals(ValueBasis.MEASURED, withClamp.basis)
        assertEquals(42.5, withClamp.totalCurrentA ?: 0.0, 0.01)
    }

    @Test
    fun assembleScene_truthfullyMapsOffline_Diesel_Ev_Dtcs_Tpms_AndAcoustics() {
        // Disconnected: every part shows NO_DATA / OFFLINE (zero fabricated numbers)
        val offlineScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = false,
            isSimulated = false,
            vehicleTitle = "Offline",
            unitSystem = UnitSystem.METRIC,
            snapshot = null,
            ecuInfo = null,
            dtcs = emptyList(),
            fullScanReport = null,
            allSensorsReport = null,
            dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(),
            livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(),
            acousticUiState = AcousticAnalyzerUiState(),
            noiseEventLog = emptyList(),
        )
        assertFalse(offlineScene.isConnected)
        assertTrue(offlineScene.parts.all { it.health == PartHealth.NO_DATA && it.basis == ValueBasis.OFFLINE })

        // Connected EV with HV pack, TPMS FL reading, active DTC P0301, and mapped Engine Bay abnormal noise
        val evScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true,
            isSimulated = false,
            vehicleTitle = "Tata Nexon EV",
            unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(speedKmh = 42.0, coolantTempC = 36.0, voltageV = 13.9),
            ecuInfo = null,
            dtcs = listOf(DtcRecord("P0301", DtcMode.STORED_03, "Cylinder 1 misfire", "Test")),
            fullScanReport = null,
            allSensorsReport = null,
            dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(
                readings = mapOf(
                    TirePosition.FL to TpmsSensorReading(TirePosition.FL, "AA01", 34.0, 29.0, 88),
                )
            ),
            batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(),
            livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.EV, hybridBatteryPct = 76.0),
            acousticUiState = AcousticAnalyzerUiState(
                isCapturing = true,
                zoneSummaries = listOf(
                    ZoneNoiseSummary(
                        zoneName = AcousticZone.ENGINE_BAY.name,
                        driveConditionName = DriveCondition.CRUISING.name,
                        sampleCount = 6,
                        avgSplDb = 79.4,
                        peakSplDb = 84.1,
                        avgCrestDb = 11.2,
                        dominantFreqHz = 2350.0,
                        avgBandLevels = List(7) { 0.3 },
                        severityName = ZoneSeverity.ABNORMAL.name,
                    )
                ),
            ),
            noiseEventLog = emptyList(),
        )
        assertNotNull(evScene.partById(Car3dPartId.HV_BATTERY_BMS))
        assertEquals("76", evScene.partById(Car3dPartId.HV_BATTERY_BMS)?.badgeValue)
        assertFalse(evScene.partById(Car3dPartId.FUEL_INJECTION)?.isFuelApplicable ?: true)
        assertFalse(evScene.partById(Car3dPartId.EXHAUST_CAT_DPF)?.isFuelApplicable ?: true)
        assertEquals("34", evScene.partById(Car3dPartId.WHEEL_FL)?.badgeValue)
        assertEquals("psi", evScene.partById(Car3dPartId.WHEEL_FL)?.badgeUnit)
        assertTrue(evScene.partById(Car3dPartId.ENGINE_BLOCK)?.relatedDtcs?.contains("P0301") == true)
        assertEquals(79.4, evScene.partById(Car3dPartId.ENGINE_BLOCK)?.noiseDb ?: 0.0, 0.1)

        // Diesel exposes DPF soot badge cleanly
        val dieselScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true,
            isSimulated = false,
            vehicleTitle = "Hyundai Creta Diesel",
            unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(rpm = 1800.0, speedKmh = 60.0, coolantTempC = 90.0, voltageV = 14.2),
            ecuInfo = null,
            dtcs = emptyList(),
            fullScanReport = null,
            allSensorsReport = null,
            dpfSnapshot = DpfSnapshot(supported = true, isDieselEngine = true, sootLoadPct = 58.0, diffPressureKpa = 6.2),
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(),
            livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.DIESEL),
            acousticUiState = AcousticAnalyzerUiState(),
            noiseEventLog = emptyList(),
        )
        assertEquals("58", dieselScene.partById(Car3dPartId.EXHAUST_CAT_DPF)?.badgeValue)
        assertEquals("% soot", dieselScene.partById(Car3dPartId.EXHAUST_CAT_DPF)?.badgeUnit)
    }

    @Test
    fun engineInternalsCalculator_computesAccurateBoreStrokeKinematics_Valves_AndCylinderFaults() {
        val spec = com.example.openobd.domain.car3d.EngineInternalsCalculator.resolveSpec(
            displacementLitersHint = 2.0,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
        )
        assertEquals(4, spec.cylinderCount)
        assertEquals("I4", spec.layoutLabel)
        assertEquals("1-3-4-2", spec.firingOrderText)
        assertEquals(2000.0, spec.totalDisplacementCc, 25.0)
        assertTrue("Bore ${spec.boreMm}mm in automotive range", spec.boreMm in 75.0..95.0)
        assertTrue("Stroke ${spec.strokeMm}mm in automotive range", spec.strokeMm in 75.0..98.0)

        val snap = com.example.openobd.domain.car3d.EngineInternalsCalculator.calculate(
            spec = spec,
            snapshot = VehicleHealthSnapshot(rpm = 3000.0, mapKpa = 72.0, engineLoadPercent = 55.0, coolantTempC = 90.0),
            egtUiState = EgtMonitorUiState(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
            dtcs = listOf(
                DtcRecord("P0302", DtcMode.STORED_03, "Cylinder 2 misfire", "Engine"),
                DtcRecord("P0011", DtcMode.STORED_03, "Camshaft timing over-advanced", "Engine"),
            ),
            crankAngleDeg = 0.0,
            isConnected = true,
            isSimulated = false,
        )
        // Mean piston speed = 2 * stroke_m * RPM / 60
        val expectedMeanSpeed = (2.0 * (spec.strokeMm / 1000.0) * 3000.0) / 60.0
        assertEquals(expectedMeanSpeed, snap.meanPistonSpeedMs ?: 0.0, 0.05)

        // Cylinder #1 at 0° TDC should be at ~0 mm displacement (intake start)
        val c1 = snap.cylinders.first { it.cylinderNumber == 1 }
        assertEquals(0.0, c1.pistonDisplacementMm, 0.5)
        // Cylinder #2 must flag MISFIRE from P0302
        val c2 = snap.cylinders.first { it.cylinderNumber == 2 }
        assertEquals(com.example.openobd.domain.car3d.CylinderHealthStatus.MISFIRE, c2.health)
        assertTrue(c2.relatedDtcs.contains("P0302"))
        // Cam timing alert from P0011
        assertTrue(snap.valveTimingStatus.contains("P0011"))
        assertTrue(snap.engineIssues.any { it.contains("P0302") })
        assertTrue(snap.engineIssues.any { it.contains("P0011") })

        // Valve lift bell profile: closed outside window, positive at midpoint
        assertEquals(0.0, com.example.openobd.domain.car3d.EngineInternalsCalculator.computeValveLiftNormalized(300.0, 0.0, 205.0), 0.001)
        assertTrue(com.example.openobd.domain.car3d.EngineInternalsCalculator.computeValveLiftNormalized(102.5, 0.0, 205.0) > 0.9)
    }

    @Test
    fun electricalCableTopology_reportsConnectivity_Amps_DropWarn_AndOfflineTruth() {
        val offlineScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = false, isSimulated = false, vehicleTitle = "Offline", unitSystem = UnitSystem.METRIC,
            snapshot = null, ecuInfo = null, dtcs = emptyList(), fullScanReport = null, allSensorsReport = null,
            dpfSnapshot = null, egtUiState = EgtMonitorUiState(), tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(), fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(), livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(), acousticUiState = AcousticAnalyzerUiState(), noiseEventLog = emptyList(),
        )
        val offlineTopo = com.example.openobd.domain.car3d.ElectricalCableTopologyBuilder.build(
            scene = offlineScene, fullScanReport = null, adapterLinkLabel = "DISCONNECTED", protocolLabel = "NO LINK",
        )
        assertFalse(offlineTopo.hasLiveVehicle)
        assertEquals(0, offlineTopo.onlineModuleCount)
        assertTrue(offlineTopo.cables.all { it.health == com.example.openobd.domain.car3d.CableHealthState.OFFLINE })

        val dropScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true, isSimulated = false, vehicleTitle = "Honda City", unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(rpm = 900.0, coolantTempC = 92.0, voltageV = 13.4),
            ecuInfo = null, dtcs = emptyList(), fullScanReport = null, allSensorsReport = null,
            dpfSnapshot = null, egtUiState = EgtMonitorUiState(), tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(
                obdBatterySnapshot = com.example.openobd.domain.battery.ObdBatterySnapshot(
                    adapterPin16VoltageV = 14.0, ecuModuleVoltageV = 13.4, harnessDropV = 0.60,
                )
            ),
            fuelEconomy = FuelEconomySnapshot(), gForceUiState = GForceUiState(), livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
            acousticUiState = AcousticAnalyzerUiState(), noiseEventLog = emptyList(),
        )
        val liveTopo = com.example.openobd.domain.car3d.ElectricalCableTopologyBuilder.build(
            scene = dropScene, fullScanReport = null, adapterLinkLabel = "BLE", protocolLabel = "ISO 15765-4 CAN",
        )
        assertTrue(liveTopo.hasLiveVehicle)
        assertTrue((liveTopo.totalCurrentA ?: 0.0) > 10.0)
        assertEquals(com.example.openobd.domain.car3d.CableHealthState.DROP_WARN, liveTopo.cables.first { it.id == "c_main_feed" }.health)
        assertEquals(com.example.openobd.domain.car3d.CableHealthState.DROP_WARN, liveTopo.cables.first { it.id == "c_obd_dlc" }.health)
        assertTrue(liveTopo.summaryIssues.any { it.contains("drop", ignoreCase = true) })
        assertTrue(liveTopo.nodes.any { it.id == "ac" })
        assertTrue(liveTopo.nodes.any { it.id == "doors" })
        assertTrue(liveTopo.nodes.any { it.id == "lights" })
        assertTrue(liveTopo.nodes.any { it.id == "media" })
    }

    @Test
    fun engineInternalsCalculator_prioritizesVehicleCard_Caruspex_HardwareCounts_AndDualIntake() {
        val calc = com.example.openobd.domain.car3d.EngineInternalsCalculator

        // 1. Vehicle Card overrides default 2.0L dyno config
        val k24 = calc.resolveSpec(
            displacementLitersHint = 2.0,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL, make = "Honda", model = "Accord"),
            vehicleProfile = com.example.openobd.domain.manual.VehicleProfile(make = "Honda", model = "Accord", engine = "2.4L K24Z3"),
        )
        assertEquals(2.4, k24.displacementLiters, 0.01)
        assertEquals(4, k24.pistonCount)
        assertEquals(16, k24.valveCount)
        assertEquals(4, k24.sparkCount)
        assertEquals(4, k24.injectorCount)
        assertEquals("Vehicle Card", k24.specSourceLabel)
        assertFalse(k24.hasDualIntake)

        // 2. Honda 1HGCM8 VIN resolves 3.0L V6 with dual intake & 6 pistons / 24 valves even if newer oil-catalog string is passed
        val v6 = calc.resolveSpec(
            displacementLitersHint = 2.0,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL, make = "Honda", model = "Accord", year = "2003", vin = "1HGCM82633A004352"),
            oilCatalogEngine = "1.5L VTEC Turbo",
        )
        assertEquals(3.0, v6.displacementLiters, 0.01)
        assertEquals("V6", v6.layoutLabel)
        assertEquals("VIN Pattern", v6.specSourceLabel)
        assertEquals(6, v6.pistonCount)
        assertEquals(24, v6.valveCount)
        assertTrue(v6.hasDualIntake)
        assertTrue(v6.hasDualBank)
        assertEquals(
            "hn-accord-v6-03",
            com.example.openobd.domain.oil.CarOilCapacityCatalog.findMatchForVehicle(
                make = "Honda", model = "Accord", fuelTypeHint = com.example.openobd.domain.oil.OilFuelType.PETROL, year = "2003",
            )?.id
        )
        assertNull(
            com.example.openobd.domain.oil.CarOilCapacityCatalog.findMatchForVehicle(
                make = "Honda", model = "Accord", fuelTypeHint = com.example.openobd.domain.oil.OilFuelType.PETROL, year = "1995",
            )
        )

        // 3. Supported OBD PID 0108 / 0166 flags Dual Intake even on I4
        val dualPid = calc.resolveSpec(
            displacementLitersHint = null,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.TURBO_PETROL),
            caruspexEngineText = "1.5L L15B7 Turbo",
            supportedPids = setOf(0x08, 0x66),
        )
        assertEquals("Caruspex", dualPid.specSourceLabel)
        assertEquals(1.5, dualPid.displacementLiters, 0.01)
        assertTrue(dualPid.hasDualIntake)
        assertTrue(dualPid.dualIntakeEvidence.contains("0166"))

        // 4. Twin-Spark (2x sparks) + CNG Bi-Fuel (2x injectors) + Diesel (glow plugs) + EV (zero ICE hardware)
        val twinSpark = calc.resolveSpec(
            displacementLitersHint = null,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
            oilCatalogEngine = "1.2L i-DSI Twin-Spark",
        )
        assertEquals(8, twinSpark.sparkCount)
        assertEquals(8, twinSpark.valveCount)

        val cng = calc.resolveSpec(
            displacementLitersHint = null,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.CNG),
            oilCatalogEngine = "1.0L K10C CNG",
        )
        assertEquals(3, cng.pistonCount)
        assertEquals(6, cng.injectorCount)

        val diesel = calc.resolveSpec(
            displacementLitersHint = null,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.DIESEL),
            oilCatalogEngine = "2.8L 1GD-FTV",
        )
        assertEquals(0, diesel.sparkCount)
        assertEquals(4, diesel.glowPlugCount)
        assertEquals(2.8, diesel.displacementLiters, 0.01)

        val ev = calc.resolveSpec(
            displacementLitersHint = 2.0,
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.EV),
        )
        assertEquals(0, ev.pistonCount)
        assertEquals(0, ev.sparkCount)
        assertEquals(0, ev.injectorCount)
        assertEquals("EV", ev.layoutLabel)
    }

    @Test
    fun assembleScene_andAccessoryToggles_updateCoolingChargingDoorsTpmsSpareAndLiveAmps() {
        val baseScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true, isSimulated = false, vehicleTitle = "Test Sedan", unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(rpm = 1200.0, coolantTempC = 99.0, voltageV = 14.3, intakeAirTempC = 32.0),
            ecuInfo = null,
            dtcs = listOf(DtcRecord("B1234", DtcMode.STORED_03, "Door lock actuator", "BCM")),
            fullScanReport = null, allSensorsReport = null, dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(
                readings = mapOf(
                    TirePosition.FL to TpmsSensorReading(TirePosition.FL, "A1", 33.0, 28.0, 90),
                    TirePosition.FR to TpmsSensorReading(TirePosition.FR, "A2", 33.0, 28.0, 88),
                    TirePosition.RL to TpmsSensorReading(TirePosition.RL, "A3", 32.0, 27.0, 85),
                    TirePosition.RR to TpmsSensorReading(TirePosition.RR, "A4", 32.0, 27.0, 86),
                    TirePosition.SPARE to TpmsSensorReading(TirePosition.SPARE, "A5", 42.0, 25.0, 92),
                )
            ),
            batteryUiState = BatteryTesterUiState(
                healthResult = com.example.openobd.domain.battery.BatteryHealthResult(
                    restingVoltageV = 12.6, socPct = 92.0, sohPct = 88.0, measuredCca = 540,
                    internalResistanceMohm = 4.2, verdict = com.example.openobd.domain.battery.BatteryOverallVerdict.GOOD,
                    recommendation = "Healthy",
                )
            ),
            fuelEconomy = FuelEconomySnapshot(), gForceUiState = GForceUiState(), livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL, vin = "1HGCM82633A004352"),
            acousticUiState = AcousticAnalyzerUiState(), noiseEventLog = emptyList(),
            lockState = com.example.openobd.domain.obd.VehicleLockState(doorsLocked = true, autoLockAtSpeed = true, lockHornChirp = false),
            accessoryLoads = com.example.openobd.domain.car3d.AccessoryLoadState(
                headlightsOn = false, interiorLightsOn = false, acOn = false, acFanLevel = 0, multimediaOn = false, rearDefogOn = false,
            ),
        )
        assertTrue(baseScene.isCoolingActive)
        assertEquals("ACTIVE HIGH", baseScene.isCoolingStatusLabel)
        assertTrue(baseScene.isChargingActive)
        assertEquals("CHARGING OK", baseScene.isChargingStatusLabel)
        assertEquals("LOCKED", baseScene.doorLockLabel)
        assertTrue(baseScene.hasDualIntake)
        assertTrue(baseScene.hasSpareTpms)
        assertNotNull(baseScene.partById(Car3dPartId.WHEEL_SPARE))
        assertNotNull(baseScene.partById(Car3dPartId.DOORS_AND_LOCKS))
        assertNotNull(baseScene.partById(Car3dPartId.AC_CLIMATE_UNIT))
        assertNotNull(baseScene.partById(Car3dPartId.INTERIOR_LIGHTING))
        assertNotNull(baseScene.partById(Car3dPartId.MULTIMEDIA_AUDIO))
        assertTrue(baseScene.partById(Car3dPartId.DOORS_AND_LOCKS)?.relatedDtcs?.contains("B1234") == true)
        assertTrue(baseScene.partById(Car3dPartId.BATTERY_12V_ALT)?.metrics?.any { it.label == "Measured CCA" && it.value == "540" } == true)

        val heavyLoadScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true, isSimulated = false, vehicleTitle = "Test Sedan", unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(rpm = 1200.0, coolantTempC = 99.0, voltageV = 14.3, intakeAirTempC = 32.0),
            ecuInfo = null, dtcs = emptyList(), fullScanReport = null, allSensorsReport = null, dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(), tpmsUiState = TpmsUiState(), batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(), gForceUiState = GForceUiState(), livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
            acousticUiState = AcousticAnalyzerUiState(), noiseEventLog = emptyList(),
            accessoryLoads = com.example.openobd.domain.car3d.AccessoryLoadState(
                headlightsOn = true, interiorLightsOn = true, acOn = true, acFanLevel = 4, multimediaOn = true, rearDefogOn = true,
            ),
        )
        val lightAmps = baseScene.powerBreakdown.totalCurrentA ?: 0.0
        val heavyAmps = heavyLoadScene.powerBreakdown.totalCurrentA ?: 0.0
        assertTrue("Expected accessory toggles to add >30A ($heavyAmps vs $lightAmps)", heavyAmps > lightAmps + 30.0)
        assertEquals("ON · F4", heavyLoadScene.acStatusLabel)
        assertEquals("ON", heavyLoadScene.interiorLightsLabel)
        assertEquals("ON", heavyLoadScene.multimediaLabel)
    }

    @Test
    fun turntableEngine_handlesWrapBlending_FocalZoom_LodTiers_AndOptimalFocus() {
        val tt = com.example.openobd.domain.car3d.Car3dTurntableEngine

        // Continuous wrap across 350° -> 10° (FRONT_LEFT_315 <-> FRONT_0)
        val bWrap = tt.resolveBlend(355f)
        assertEquals(com.example.openobd.domain.car3d.TurntableAngleFrame.FRONT_0, bWrap.primary)
        assertTrue(bWrap.secondaryWeight < 0.1f)
        val bMid = tt.resolveBlend(22.5f)
        assertEquals(0.5f, bMid.secondaryWeight, 0.05f)

        // All 8 calibrated frames have valid normalized anchors inside [0, 1]
        for (frame in com.example.openobd.domain.car3d.TurntableAngleFrame.RING) {
            val eng = tt.projectAnchorForYaw(Car3dPartId.ENGINE_BLOCK, frame.yawDeg)
            assertTrue("Engine X out of bounds at ${frame.yawDeg}°: ${eng.normX}", eng.normX in 0.05f..0.95f)
            assertTrue("Engine Y out of bounds at ${frame.yawDeg}°: ${eng.normY}", eng.normY in 0.05f..0.95f)
        }
        val topHv = tt.projectAnchorForYaw(Car3dPartId.HV_BATTERY_BMS, 0f, isTopDown = true)
        assertTrue(topHv.normX in 0.2f..0.7f)

        // Focal-point pinch zoom clamps cleanly in [1.0, 4.0]
        val zoomed = tt.applyFocalZoom(
            current = com.example.openobd.domain.car3d.PanZoomState(1f, 0f, 0f),
            zoomFactor = 2.5f, panDx = 0f, panDy = 0f,
            focalX = 800f, focalY = 400f, viewW = 1000f, viewH = 600f,
        )
        assertEquals(2.5f, zoomed.zoom, 0.01f)
        val capped = tt.applyFocalZoom(zoomed, 5f, 0f, 0f, 500f, 300f, 1000f, 600f)
        assertEquals(tt.MAX_ZOOM, capped.zoom, 0.01f)

        // 3-tier semantic LOD progression
        assertEquals(com.example.openobd.domain.car3d.DetailLod.OVERVIEW, com.example.openobd.domain.car3d.DetailLod.fromZoom(1.0f))
        assertEquals(com.example.openobd.domain.car3d.DetailLod.SUBSYSTEM, com.example.openobd.domain.car3d.DetailLod.fromZoom(1.6f))
        assertEquals(com.example.openobd.domain.car3d.DetailLod.COMPONENT, com.example.openobd.domain.car3d.DetailLod.fromZoom(2.2f))
        assertFalse(tt.shouldShowPartAtLod(Car3dPartId.INTERIOR_LIGHTING, com.example.openobd.domain.car3d.DetailLod.OVERVIEW, com.example.openobd.domain.car3d.PinDisplayMode.KEY, null))
        assertTrue(tt.shouldShowPartAtLod(Car3dPartId.INTERIOR_LIGHTING, com.example.openobd.domain.car3d.DetailLod.SUBSYSTEM, com.example.openobd.domain.car3d.PinDisplayMode.KEY, null))

        // Optimal focus routes Radiator to Front (0°), Exhaust to Rear 3/4 (135°), HV Pack to Top-Down
        assertEquals(0f, tt.optimalFocusFor(Car3dPartId.COOLING_RADIATOR).yawDeg, 0.1f)
        assertEquals(135f, tt.optimalFocusFor(Car3dPartId.EXHAUST_CAT_DPF).yawDeg, 0.1f)
        assertTrue(tt.optimalFocusFor(Car3dPartId.HV_BATTERY_BMS).isTopDown)
    }

    @Test
    fun hubGuideEngine_guidesUserEndToEnd_andCollectsAllInternalLibraries() {
        val hub = com.example.openobd.domain.car3d.Car3dHubGuideEngine
        val offlineScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = false, isSimulated = false, vehicleTitle = "Offline", unitSystem = UnitSystem.METRIC,
            snapshot = null, ecuInfo = null, dtcs = emptyList(), fullScanReport = null, allSensorsReport = null,
            dpfSnapshot = null, egtUiState = EgtMonitorUiState(), tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(), fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(), livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(), acousticUiState = AcousticAnalyzerUiState(), noiseEventLog = emptyList(),
        )
        val offlineSteps = hub.buildWorkflowGuide(offlineScene, null, null, VehicleDetectionResult(), oilCatalogMatched = false, oneClickDone = false)
        assertEquals(com.example.openobd.domain.car3d.Car3dGuideAction.START_DEMO, hub.primaryNextStep(offlineSteps).action)

        val liveScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true, isSimulated = false, vehicleTitle = "Honda Accord", unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(rpm = 900.0, coolantTempC = 91.0, voltageV = 14.0),
            ecuInfo = com.example.openobd.domain.obd.EcuDeepInfo(supportedMode01Pids = setOf(0x0C, 0x05, 0x66)),
            dtcs = listOf(DtcRecord("P0301", DtcMode.STORED_03, "Cyl 1 misfire", "Engine")),
            fullScanReport = null, allSensorsReport = null, dpfSnapshot = null, egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(), batteryUiState = BatteryTesterUiState(), fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(), livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(
                fuelType = DetectedFuelType.PETROL, isHondaPlatform = true,
                matchedObdbRepo = "Honda-Accord", matchedDbcName = "honda_bosch_radarless_generated",
                matchedCaruspexGen = "Honda Accord VII",
            ),
            acousticUiState = AcousticAnalyzerUiState(), noiseEventLog = emptyList(),
        )
        val libs = hub.buildLibraryCards(
            scene = liveScene,
            ecuInfo = com.example.openobd.domain.obd.EcuDeepInfo(supportedMode01Pids = setOf(0x0C, 0x05, 0x66)),
            detectedVehicle = VehicleDetectionResult(
                fuelType = DetectedFuelType.PETROL, isHondaPlatform = true,
                matchedObdbRepo = "Honda-Accord", matchedDbcName = "honda_bosch_radarless_generated",
                matchedCaruspexGen = "Honda Accord VII",
            ),
            fullScanReport = null,
            oilCatalogSpecLabel = "Honda Accord 3.0L · 5W-20",
            wiringMatched = true,
            oneClickSummary = "12/14 checks passed",
            caruspexEngineText = "J30A",
        )
        assertEquals(14, libs.size)
        assertEquals(9, libs.count { it.status == com.example.openobd.domain.car3d.InternalLibStatus.ACTIVE })
        assertEquals(26, hub.ALL_APP_MODULES.size)
        val engPart = liveScene.partById(Car3dPartId.ENGINE_BLOCK)
        assertNotNull(engPart)
        assertEquals(3, engPart?.let { hub.guideStepsForPart(it, liveScene, null).size })
    }

    @Test
    fun allCarsModules_includeSrsExtLightsObcGatewayBmsSteering_andCrossLibDirectory() {
        val iceScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true,
            isSimulated = false,
            vehicleTitle = "2022 Honda City",
            unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(rpm = 820.0, coolantTempC = 89.0, voltageV = 14.1, speedKmh = 0.0),
            ecuInfo = com.example.openobd.domain.obd.EcuDeepInfo(protocolName = "ISO 15765-4 CAN"),
            dtcs = listOf(
                com.example.openobd.domain.obd.DtcRecord(
                    code = "B0001",
                    mode = com.example.openobd.domain.obd.DtcMode.STORED_03,
                    description = "Driver Frontal Airbag Deployment",
                    system = "SRS",
                ),
            ),
            fullScanReport = null,
            allSensorsReport = com.example.openobd.domain.obd.AllUnitsSensorReport(
                sensors = listOf(
                    com.example.openobd.domain.obd.DiscoveredSensorRecord(
                        id = "sas_deg",
                        unitId = "EPS",
                        unitName = "EPS Steering",
                        txHeader = "730",
                        rxHeader = "738",
                        command = "220140",
                        sourceType = com.example.openobd.domain.obd.SensorSourceType.UDS_22,
                        category = com.example.openobd.domain.obd.SensorCategory.CHASSIS,
                        label = "Steering Angle",
                        status = com.example.openobd.domain.obd.SensorDecodeStatus.DECODED,
                        decodedValue = "-24.5",
                        unit = "deg",
                        rawResponse = "620140FF0B",
                        payloadHex = "FF0B",
                        payloadBytes = listOf(0xFF, 0x0B),
                        formulaNote = "Signed deg",
                    ),
                ),
            ),
            dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(),
            livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL, make = "Honda", model = "City"),
            acousticUiState = AcousticAnalyzerUiState(),
            noiseEventLog = emptyList(),
            caruspexEcus = listOf(
                com.example.openobd.domain.caruspex.CaruspexEcuAddress(
                    brand = "Honda", kind = "SRS", requestHex = "7B0", responseHex = "7B8", bits = 11, name = "Airbag SRS Control", note = "Restraints ECU",
                ),
            ),
            hondaSystems = listOf(
                com.example.openobd.domain.honda.HondaSystem(name = "SRS", display = "SRS Airbag System", family = "BODY", type = "ECU", propsJson = "{}"),
            ),
            opendbcMessageNames = listOf("0x14A STEERING_SENSORS", "0x305 WHEEL_SPEEDS"),
            matchedDbcName = "honda_city_2022",
        )

        // All 26 core physical modules are always present (25 without spare TPMS), incl. SRS, Ext Lights, BMS, OBC, Gateway
        assertNotNull(iceScene.partById(Car3dPartId.SRS_AIRBAG))
        assertNotNull(iceScene.partById(Car3dPartId.EXTERIOR_LIGHTING_LCM))
        assertNotNull(iceScene.partById(Car3dPartId.OBC_CHARGER_DCDC))
        assertNotNull(iceScene.partById(Car3dPartId.GATEWAY_CAN_GW))
        assertNotNull(iceScene.partById(Car3dPartId.HV_BATTERY_BMS))

        // ICE cars explicitly report N/A for HV BMS / OBC instead of fabricating SOC or hiding them
        assertEquals("N/A", iceScene.partById(Car3dPartId.HV_BATTERY_BMS)?.badgeValue)
        assertEquals("N/A", iceScene.partById(Car3dPartId.OBC_CHARGER_DCDC)?.badgeValue)
        assertEquals("N/A (ICE)", iceScene.bmsStatusLabel)

        // SRS fault DTC B0001 triggers FAULT state on the 3D SRS/Airbag module
        assertEquals(PartHealth.FAULT, iceScene.partById(Car3dPartId.SRS_AIRBAG)?.health)
        assertTrue(iceScene.srsStatusLabel.contains("DTC"))

        // Steering Angle decoded from AllUnitsSensorReport flows into EPS/SAS 3D pin
        assertEquals(-24.5, iceScene.steeringAngleDeg ?: 0.0, 0.1)
        // "%.0f°" rounds -24.5 half-away-from-zero to "-25°"
        assertEquals("-25°", iceScene.partById(Car3dPartId.EPS_STEERING)?.badgeValue)

        // Cross-library unified directory combines physical 3D parts + Caruspex + Honda HDS + OpenDBC
        assertTrue(iceScene.moduleDirectory.any { it.sourceBadge == "CPX" })
        assertTrue(iceScene.moduleDirectory.any { it.sourceBadge == "HDS" })
        assertTrue(iceScene.moduleDirectory.any { it.sourceBadge == "DBC" })
        assertEquals(2, iceScene.matchedDbcMessageCount)

        // Electrical harness includes SRS, LCM (Ext Lights) & Central Gateway nodes/cables
        val topo = com.example.openobd.domain.car3d.ElectricalCableTopologyBuilder.build(iceScene, null, "BLE", "CAN 500k")
        assertTrue(topo.nodes.any { it.id == "srs" })
        assertTrue(topo.nodes.any { it.id == "lcm" })
        assertTrue(topo.nodes.any { it.id == "gw" })
        assertTrue(topo.cables.any { it.id == "c_srs" })
        assertTrue(topo.cables.any { it.id == "c_lcm" })
        assertTrue(topo.cables.any { it.id == "c_gw" })

        // Verify EV car activates HV BMS & OBC/DC-DC cables cleanly
        val evScene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true,
            isSimulated = false,
            vehicleTitle = "Tata Nexon EV",
            unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(speedKmh = 40.0, voltageV = 13.8),
            ecuInfo = com.example.openobd.domain.obd.EcuDeepInfo(hybridBatteryPct = 76.0),
            dtcs = emptyList(),
            fullScanReport = null,
            allSensorsReport = null,
            dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(),
            livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.EV, make = "Tata", model = "Nexon EV"),
            acousticUiState = AcousticAnalyzerUiState(),
            noiseEventLog = emptyList(),
        )
        assertEquals("76", evScene.partById(Car3dPartId.HV_BATTERY_BMS)?.badgeValue)
        assertTrue(evScene.partById(Car3dPartId.OBC_CHARGER_DCDC)?.isFuelApplicable == true)
        val evTopo = com.example.openobd.domain.car3d.ElectricalCableTopologyBuilder.build(evScene, null, "BLE", "CAN 500k")
        assertTrue(evTopo.nodes.any { it.id == "obc" })
        assertTrue(evTopo.cables.any { it.id == "c_obc" })

        // Verify 29-bit CAN protocol updates Engine/ECM/Gateway display addresses cleanly
        val can29Scene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true,
            isSimulated = false,
            vehicleTitle = "2016 Honda",
            unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(rpm = 0.0, coolantTempC = 21.0, voltageV = 12.0),
            ecuInfo = com.example.openobd.domain.obd.EcuDeepInfo(protocolName = "ISO 15765-4 (CAN 29/500)", protocolCode = "7"),
            dtcs = emptyList(),
            fullScanReport = null,
            allSensorsReport = null,
            dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(),
            livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.DIESEL, make = "Honda"),
            acousticUiState = AcousticAnalyzerUiState(),
            noiseEventLog = emptyList(),
        )
        assertEquals("0x18DA10F1 → 18DAF110", can29Scene.partById(Car3dPartId.ENGINE_BLOCK)?.ecuAddress)
        assertEquals("0x18DA10F1 → 18DAF110", can29Scene.partById(Car3dPartId.ECU_POWERTRAIN_ECM)?.ecuAddress)
        assertEquals("0x18DB33F1 (29-bit)", can29Scene.partById(Car3dPartId.GATEWAY_CAN_GW)?.ecuAddress)
        val can29Topo = com.example.openobd.domain.car3d.ElectricalCableTopologyBuilder.build(can29Scene, null, "BT SPP", "ISO 15765-4 (CAN 29/500)")
        assertEquals("0x18DB33F1", can29Topo.nodes.first { it.id == "obd" }.ecuAddress)
        assertEquals("0x18DA10F1→18DAF110", can29Topo.nodes.first { it.id == "ecm" }.ecuAddress)
        assertEquals("0x18DB33F1 (29-bit)", can29Topo.nodes.first { it.id == "gw" }.ecuAddress)
    }
}
