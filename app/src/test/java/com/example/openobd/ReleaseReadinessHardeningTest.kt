package com.example.openobd

import com.example.openobd.domain.anomaly.LiveAnomalyDetector
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.BatteryConfig
import com.example.openobd.domain.battery.BatteryTesterUiState
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.Car3dTelemetryAssembler
import com.example.openobd.domain.car3d.ElectricalCableTopologyBuilder
import com.example.openobd.domain.car3d.ModulePowerBreakdown
import com.example.openobd.domain.car3d.PartHealth
import com.example.openobd.domain.car3d.ValueBasis
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.electrical.AlternatorHealthState
import com.example.openobd.domain.electrical.AmpMeasurementBasis
import com.example.openobd.domain.electrical.CrankBreakoutEventRecord
import com.example.openobd.domain.electrical.ElectricalExporter
import com.example.openobd.domain.electrical.ElectricalPowerAndCrankEngine
import com.example.openobd.domain.electrical.LiveElectricalSnapshot
import com.example.openobd.domain.fuel.FuelEconomyEngine
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.gforce.GForceUiState
import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.EcuModuleTarget
import com.example.openobd.domain.obd.EcuModuleScanResult
import com.example.openobd.domain.obd.EcuModuleScanStatus
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.probeTpmsDidReadOnly
import com.example.openobd.domain.obd.FullVehicleScanReport
import com.example.openobd.domain.obd.VehicleDetectionResult
import com.example.openobd.domain.oil.OilHealthEngine
import com.example.openobd.domain.oil.OilSensorProbeResult
import com.example.openobd.domain.oil.OilServiceProfile
import com.example.openobd.domain.tpms.TpmsUiState
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.vitals.VitalSnapshotExporter
import com.example.openobd.domain.vitals.VitalTripRecord
import com.example.openobd.domain.vitals.VehicleVitalSnapshot
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReleaseReadinessHardeningTest {

    @Test
    fun filePathsIncludesVitalAndElectricalExportCaches() {
        val xml = File("src/main/res/xml/file_paths.xml").readText(Charsets.UTF_8)
        assertTrue("Missing vital_exports cache path", xml.contains("path=\"vital_exports/\""))
        assertTrue("Missing electrical_exports cache path", xml.contains("path=\"electrical_exports/\""))
        assertTrue("Missing telemetry_exports cache path", xml.contains("path=\"telemetry_exports/\""))
    }

    @Test
    fun bleClampDoesNotDoubleCountModeledLoadInAlternatorBalance() {
        val power = ModulePowerBreakdown(
            busVoltageV = 14.2,
            busVoltageSource = "BLE Clamp",
            totalCurrentA = 12.0,          // net clamp charging current (into battery)
            modeledLoadCurrentA = 31.5,    // true vehicle load
            alternatorCapacityA = 110.0,
            basis = ValueBasis.MEASURED,
            hasLiveVehicle = true,
            isSimulated = false,
            items = emptyList(),
        )
        val bal = ElectricalPowerAndCrankEngine.computeLiveBalance(
            power = power,
            rpm = 1800.0,
            fuelType = DetectedFuelType.PETROL,
            measuredClampBatteryA = 12.0,
            socHintPct = 80.0,
            isSimulated = false,
        )
        assertEquals(31.5, bal.ampsUsedA, 0.05)
        assertEquals(43.5, bal.ampsGeneratedA, 0.05)
        assertEquals(12.0, bal.netBatteryCurrentA, 0.05)
        assertEquals(AmpMeasurementBasis.MEASURED, bal.basis)
    }

    @Test
    fun evKeyOnReadyOffReportsBatteryOnly() {
        val power = ModulePowerBreakdown(
            busVoltageV = 12.2,
            busVoltageSource = "OBD 0142/ATRV",
            totalCurrentA = 9.0,
            modeledLoadCurrentA = 9.0,
            alternatorCapacityA = 160.0,
            basis = ValueBasis.ESTIMATED,
            hasLiveVehicle = true,
            isSimulated = false,
            items = emptyList(),
        )
        val bal = ElectricalPowerAndCrankEngine.computeLiveBalance(
            power = power,
            rpm = null,
            fuelType = DetectedFuelType.EV,
            measuredClampBatteryA = null,
            socHintPct = 70.0,
            isSimulated = false,
            speedKmh = 0.0,
        )
        assertEquals(AlternatorHealthState.BATTERY_ONLY, bal.altState)
        assertEquals(0.0, bal.ampsGeneratedA, 0.01)
    }

    @Test
    fun monitorResetSessionClearsCountersAndPreservesMeasuredBasis() {
        val monitor = ElectricalPowerAndCrankEngine.LiveCrankBreakoutMonitor()
        monitor.startSession(
            sessionKey = "s1",
            vehicleKey = "V1",
            vehicleLabel = "Test Car",
            vin = "1HGCM82633A004352",
            adapterName = "KW903",
            protocolName = "ISO 15765-4",
            isSimulated = false,
            nowMs = 1_000L,
        )
        val power = ModulePowerBreakdown(
            busVoltageV = 14.1,
            busVoltageSource = "BLE Clamp",
            totalCurrentA = 10.0,
            modeledLoadCurrentA = 25.0,
            alternatorCapacityA = 110.0,
            basis = ValueBasis.MEASURED,
            hasLiveVehicle = true,
            isSimulated = false,
            items = emptyList(),
        )
        monitor.onSample(
            nowMs = 2_000L,
            power = power,
            rpm = 1200.0,
            fuelType = DetectedFuelType.PETROL,
            batteryConfig = BatteryConfig(),
            measuredClampBatteryA = 10.0,
            measuredResistanceMohm = 5.5,
            socHintPct = 85.0,
            resetBannerSeen = false,
        )
        val summary = monitor.buildTripSummary(3_000L, ended = true)
        assertNotNull(summary)
        assertEquals(AmpMeasurementBasis.MEASURED, summary?.basis)

        monitor.resetSession()
        assertEquals("", monitor.currentSessionKey())
        assertEquals(0, monitor.sampleCount)
        assertEquals(0, monitor.crankCount)
        assertEquals(0.0, monitor.tripAhUsed, 0.0001)
    }

    @Test
    fun car3dAssemblerExposesModeledLoad29BitAddressesAndOfflineDbcHealth() {
        val ecuInfo = EcuDeepInfo(
            adapterVersion = "ELM327 v1.5",
            protocolName = "ISO 15765-4 (CAN 29/500)",
            protocolCode = "A7",
        )
        val report = FullVehicleScanReport(
            vehicleLabel = "Honda City",
            protocolName = "CAN 29/500",
            modules = listOf(
                EcuModuleScanResult(
                    module = EcuModuleTarget("ABS", "ABS/ESP", "Chassis", "760", "768"),
                    status = EcuModuleScanStatus.CLEAN,
                    responseMs = 35L,
                ),
                EcuModuleScanResult(
                    module = EcuModuleTarget("SRS", "Airbag", "Safety", "7E3", "7EB"),
                    status = EcuModuleScanStatus.NO_RESPONSE,
                    responseMs = 0L,
                ),
            ),
        )
        val scene = Car3dTelemetryAssembler.assembleScene(
            isConnected = true,
            isSimulated = false,
            vehicleTitle = "Honda City",
            unitSystem = UnitSystem.METRIC,
            snapshot = VehicleHealthSnapshot(timestampMs = 1000L, rpm = 800.0, speedKmh = 0.0, voltageV = 14.1),
            ecuInfo = ecuInfo,
            dtcs = emptyList(),
            fullScanReport = report,
            allSensorsReport = null,
            dpfSnapshot = null,
            egtUiState = EgtMonitorUiState(),
            tpmsUiState = TpmsUiState(),
            batteryUiState = BatteryTesterUiState(),
            fuelEconomy = FuelEconomySnapshot(),
            gForceUiState = GForceUiState(),
            livePowerPeak = LivePowerPeakSummary(),
            detectedVehicle = VehicleDetectionResult(fuelType = DetectedFuelType.PETROL),
            acousticUiState = AcousticAnalyzerUiState(),
            noiseEventLog = emptyList(),
            opendbcMessageNames = listOf("0x17C ENGINE_DATA"),
            matchedDbcName = "honda_civic",
        )
        assertNotNull(scene.powerBreakdown.modeledLoadCurrentA)
        assertEquals(1, scene.totalDiscoveredEcuCount)
        assertEquals("0x18DA28F1 → 18DAF128", scene.partById(Car3dPartId.ABS_ESP_MODULE)?.ecuAddress)
        assertEquals("0x18DA58F1 → 18DAF158", scene.partById(Car3dPartId.SRS_AIRBAG)?.ecuAddress)
        val dbcRow = scene.moduleDirectory.firstOrNull { it.id == "dbc_summary" }
        assertEquals(PartHealth.NO_DATA, dbcRow?.health)

        val liveElec = LiveElectricalSnapshot(
            timestampMs = 1000L,
            busVoltageV = 14.1,
            ampsUsedA = 28.0,
            ampsGeneratedA = 41.0,
            netBatteryCurrentA = 13.0,
            headroomPct = 24.0,
            crankWatchStatus = "ARMED",
            altState = AlternatorHealthState.CHARGING_HEALTHY,
            hasLiveVehicle = true,
        )
        val topo = ElectricalCableTopologyBuilder.build(
            scene = scene.copy(fuelType = DetectedFuelType.EV, hybridSocPct = null),
            fullScanReport = report,
            adapterLinkLabel = "BLE",
            protocolLabel = "CAN 29/500",
            liveElectricalSnapshot = liveElec,
        )
        assertEquals(41.0, topo.ampsGeneratedA ?: -1.0, 0.01)
        assertEquals(13.0, topo.netBatteryCurrentA ?: -1.0, 0.01)
        assertEquals("ARMED", topo.crankWatchStatus)
        assertTrue(topo.nodes.first { it.id == "fuel" }.note.contains("SOC --"))
        assertFalse(topo.nodes.first { it.id == "fuel" }.note.contains("SOC 0%"))
    }

    @Test
    fun csvExportersNeutralizeFormulaInjectionPrefixes() {
        val trip = VitalTripRecord(
            id = 1L,
            tripKey = "k1",
            vehicleKey = "v1",
            vehicleLabel = "=CMD()",
            vin = "+123",
            startedAtMs = 100L,
        )
        val snap = VehicleVitalSnapshot(
            id = 1L,
            tripId = 1L,
            timestampMs = 100L,
            elapsedSec = 0L,
            vehicleKey = "v1",
            triggerReason = "@EVT",
        )
        val vitalCsv = VitalSnapshotExporter.exportSnapshotsToCsv(mapOf(1L to trip), listOf(snap))
        assertTrue(vitalCsv.contains("'=CMD()"))
        assertTrue(vitalCsv.contains("'+123"))
        assertTrue(vitalCsv.contains("'@EVT"))

        val ev = CrankBreakoutEventRecord(
            sessionKey = "s1",
            vehicleKey = "v1",
            vehicleLabel = "-BAD",
            startedAtMs = 1_000L,
            preCrankVoltageV = 12.6,
            minVoltageV = 10.4,
            recoveryVoltageV = 14.1,
            sagDropV = 2.2,
            assumedResistanceMohm = 11.0,
            peakCrankAmpsA = 200.0,
            avgCrankAmpsA = 140.0,
            crankAmpSeconds = 180.0,
            crankMahUsed = 50.0,
            headline = "=SUM(A1)",
            recommendation = "\tTAB",
        )
        val elecCsv = ElectricalExporter.exportCrankEventsToCsv(listOf(ev))
        assertTrue(elecCsv.contains("'-BAD"))
        assertTrue(elecCsv.contains("'=SUM(A1)"))
        assertTrue(elecCsv.contains("'\tTAB"))
    }

    @Test
    fun fuelEconomyOilAndAnomalyGuardsHandleHybridAndEdgeValues() {
        val fuel = FuelEconomyEngine()
        fuel.configureForFuel(stoichAfr = 14.7, fuelDensityGramsPerLiter = 745.0, isHybrid = true)
        val hyb = fuel.ingest(VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 0.0, speedKmh = 45.0, mafGramsPerSec = Double.NaN))
        assertEquals(0.0, hyb.fuelFlowLph ?: -1.0, 0.001)

        val assessment = OilHealthEngine.assess(
            profile = OilServiceProfile(),
            probe = OilSensorProbeResult(oemOilLifePercent = Double.NaN),
        )
        assertTrue(assessment.remainingLifePercent in 0..100)

        val detector = LiveAnomalyDetector()
        val missedPollAlerts = detector.ingest(VehicleHealthSnapshot(timestampMs = 10_000L, rpm = null, voltageV = 11.7))
        assertTrue(missedPollAlerts.none { it.ruleId == "BATTERY_LOW_OFF" })
        val engineOffAlerts = detector.ingest(VehicleHealthSnapshot(timestampMs = 11_000L, rpm = 50.0, voltageV = 11.7))
        assertTrue(engineOffAlerts.any { it.ruleId == "BATTERY_LOW_OFF" })
    }

    @Test
    fun nonCanProtocolSkipsTpmsHeadersAndDetachUnblocksPendingCommand() = runBlocking {
        val fake = FakeTransport(
            device = ObdDevice("ble:test", "K-Line Sim", "AA:BB:CC:DD:EE:FF", TransportType.BLE),
            responder = { cmd ->
                when (cmd.uppercase()) {
                    "ATDP" -> "ISO 9141-2\r>"
                    "ATDPN" -> "A3\r>"
                    "ATI" -> "ELM327 v1.5\r>"
                    "0100" -> "41 00 BE 1F A8 13\r>"
                    else -> "OK\r>"
                }
            },
        )
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 4_000L, maxRetries = 0)
        try {
            engine.attachTransport(fake)
            val init = engine.initialize()
            assertEquals("Expected ATDP ISO 9141-2", "ISO 9141-2", init.protocolDescription)
            val tpmsRes = engine.probeTpmsDidReadOnly()
            assertTrue("Expected Non-CAN skip note, got: ${tpmsRes.skippedNote}", tpmsRes.skippedNote.contains("Non-CAN", ignoreCase = true))
            assertFalse(fake.sentCommands.any { it.startsWith("ATSH") })

            val silent = FakeTransport(
                device = ObdDevice("ble:hang", "Silent Adapter", "11:22:33:44:55:66", TransportType.BLE),
                responder = { null },
            )
            engine.attachTransport(silent)
            val deferred = async { engine.sendCommand("010C", timeoutMs = 4_000L, retries = 0) }
            delay(120L)
            engine.detachTransport()
            assertEquals("DISCONNECTED", deferred.await())
        } finally {
            engine.release()
        }
    }

    private class FakeTransport(
        override val device: ObdDevice,
        private val responder: (String) -> String?,
    ) : ObdTransport {
        val sentCommands = mutableListOf<String>()
        override val connectionState: StateFlow<ConnectionState> = MutableStateFlow(ConnectionState.CONNECTED)
        private val incoming = MutableSharedFlow<String>(extraBufferCapacity = 32)
        override val incomingData: Flow<String> = incoming

        override suspend fun connect() = Unit
        override suspend fun disconnect() = Unit
        override suspend fun sendCommand(rawCommand: String) {
            sentCommands.add(rawCommand)
            val reply = responder(rawCommand)
            if (reply != null) incoming.tryEmit(reply)
        }
    }
}
