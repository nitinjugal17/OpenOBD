package com.example.openobd

import com.example.openobd.domain.anomaly.LiveAnomalyDetector
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.ObdBatteryParser
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.obd.ComprehensiveSensorCatalog
import com.example.openobd.domain.obd.EcuModuleTarget
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.ObdPidRegistry
import com.example.openobd.domain.obd.PidId
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.transport.VehicleLinkStatusResolver
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LiveDataRobustnessTest {

    private class FakeBleTransport(
        private val handler: suspend (String, MutableSharedFlow<String>) -> Unit,
    ) : ObdTransport {
        val sent = mutableListOf<String>()
        override val device = ObdDevice(
            id = "ble-test",
            name = "KONNWEI SK201",
            address = "AA:BB:CC:DD:EE:FF",
            transportType = TransportType.BLE,
            matchedSignature = "KONNWEI",
        )
        private val _state = MutableStateFlow(ConnectionState.CONNECTED)
        override val connectionState: StateFlow<ConnectionState> = _state.asStateFlow()
        private val _incoming = MutableSharedFlow<String>(
            replay = 0,
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val incomingData: Flow<String> = _incoming.asSharedFlow()

        override suspend fun connect() { _state.value = ConnectionState.CONNECTED }
        override suspend fun sendCommand(rawCommand: String) {
            sent.add(rawCommand)
            handler(rawCommand, _incoming)
        }
        override suspend fun disconnect() { _state.value = ConnectionState.DISCONNECTED }
    }

    @Test
    fun pidRegistryHandlesFramesNegativeResponsesAndOddNibbleAlignment() {
        // Valid compact CAN, spaced CAN, command echo, and ISO 9141
        assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, "7E804410C1AF8") ?: -1.0, 0.01)
        assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, "7E8 04 41 0C 1A F8") ?: -1.0, 0.01)
        assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, "010C\r410C1AF8") ?: -1.0, 0.01)
        assertEquals(1000.0, ObdPidRegistry.parseDouble(PidId.RPM, "48 6B 10 41 0C 0F A0 C2") ?: -1.0, 0.01)

        // Odd-nibble false hit inside unrelated payload must be rejected
        assertNull(ObdPidRegistry.parseDouble(PidId.RPM, "04 10 C1 AF"))

        // Negative responses (bare and CAN-headered) must be rejected
        assertNull(ObdPidRegistry.parseDouble(PidId.RPM, "7F 01 12"))
        assertNull(ObdPidRegistry.parseDouble(PidId.RPM, "7E8 03 7F 01 31"))
        assertNull(ObdPidRegistry.parseDouble(PidId.RPM, "7E8037F0131"))

        // Status text must never fuse into fake hex
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "SEARCHING... NO DATA"))
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "BUS INIT: ... ERROR"))
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "CAN ERROR"))

        // Valid zero & negative temperatures must be preserved
        assertEquals(0.0, ObdPidRegistry.parseDouble(PidId.SPEED, "410D00") ?: -1.0, 0.01)
        assertEquals(-10.0, ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "41051E") ?: 999.0, 0.01)
    }

    @Test
    fun pidRegistryCombinesMultiEcuSupportedPidBitmasks() {
        val raw = "7E806410080000000\r7E906410000000010"
        val supported = ObdPidRegistry.parseSupportedPidsBitmask(0x00, raw)
        assertTrue("Expected PID 0x01 from 7E8", 0x01 in supported)
        assertTrue("Expected PID 0x1C from 7E9", 0x1C in supported)
    }

    @Test
    fun atrvVoltageParsersRejectBannersAndAcceptCommaDecimals() {
        assertNull(ObdPidRegistry.parseAtrvVoltage("ELM327 v4.2"))
        assertNull(ObdPidRegistry.parseAtrvVoltage("TIMEOUT"))
        assertNull(ObdPidRegistry.parseAtrvVoltage("DISCONNECTED"))
        assertNull(ObdPidRegistry.parseAtrvVoltage("NO DATA"))
        assertEquals(14.2, ObdPidRegistry.parseAtrvVoltage("14.2V") ?: 0.0, 0.01)
        assertEquals(12.6, ObdPidRegistry.parseAtrvVoltage("12,6 V") ?: 0.0, 0.01)

        assertNull(ObdBatteryParser.parseAtrvVoltage("ELM327 v4.2"))
        assertNull(ObdBatteryParser.parseAtrvVoltage("DISCONNECTED"))
        assertEquals(12.6, ObdBatteryParser.parseAtrvVoltage("12,6V") ?: 0.0, 0.01)
    }

    @Test
    fun turkishLocaleAndComprehensiveCatalogNegativeChecks() {
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals(1000.0, ObdPidRegistry.parseDouble(PidId.RPM, "410c0fa0") ?: -1.0, 0.01)
            assertTrue(ComprehensiveSensorCatalog.isNegativeOrEmpty("7E8 03 7F 22 31"))
            assertTrue(ComprehensiveSensorCatalog.isNegativeOrEmpty("BUFFER FULL"))
            assertTrue(ComprehensiveSensorCatalog.isNegativeOrEmpty("DISCONNECTED"))

            val ecm = EcuModuleTarget("ECM", "Engine", "Powertrain", "7E0", "7E8", supportsObdModes = true)
            val rec = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x0C, "410c0fa0", UnitSystem.METRIC)
            assertNotNull(rec)
            assertEquals("1000", rec!!.decodedValue)
            assertNull(ComprehensiveSensorCatalog.decodeMode01(ecm, 0x0C, "7E8 03 7F 01 12", UnitSystem.METRIC))
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun protocolEngineStripsControlGarbageAndBacksOffNegativePid() = runBlocking {
        val transport = FakeBleTransport { cmd, incoming ->
            when (cmd) {
                "010C" -> incoming.tryEmit("41\u00000C0FA0\u0007>") // 1000 RPM with UART noise
                "010D" -> incoming.tryEmit("410D00>")
                "0110" -> incoming.tryEmit("7E8 03 7F 01 12>") // Negative unsupported response
                "ATRV" -> incoming.tryEmit("14.0V>")
                else -> incoming.tryEmit("NO DATA>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val pids = setOf(PidId.RPM.pidByte, PidId.SPEED.pidByte, PidId.MAF.pidByte)
            repeat(3) {
                val snap = engine.pollSnapshot(pids)
                assertEquals(1000.0, snap.rpm ?: -1.0, 0.01)
                assertNull(snap.mafGramsPerSec)
            }
            assertEquals(3, transport.sent.count { it == "0110" })
            val snap4 = engine.pollSnapshot(pids)
            assertEquals(1000.0, snap4.rpm ?: -1.0, 0.01)
            assertEquals("Negative-response non-critical PID should back off", 3, transport.sent.count { it == "0110" })
        } finally {
            engine.release()
        }
    }

    @Test
    fun nullRpmIsNotTreatedAsEngineOffInAlertsOrRuntimeTimer() {
        val detector = LiveAnomalyDetector(thermostatMinRuntimeMs = 10_000L)
        // Missing RPM at 11.8V must NOT fire BATTERY_LOW_OFF
        val unknownRpmAlerts = detector.ingest(
            VehicleHealthSnapshot(timestampMs = 1_000L, rpm = null, voltageV = 11.8)
        )
        assertTrue(unknownRpmAlerts.none { it.ruleId == "BATTERY_LOW_OFF" })
        assertFalse(
            TelemetryMetric.BATTERY_VOLT.isAlert(
                VehicleHealthSnapshot(timestampMs = 1_000L, rpm = null, voltageV = 11.8)
            )
        )

        // Explicit 0 RPM at 11.8V MUST fire BATTERY_LOW_OFF
        val offAlerts = detector.ingest(
            VehicleHealthSnapshot(timestampMs = 2_000L, rpm = 0.0, voltageV = 11.8)
        )
        assertTrue(offAlerts.any { it.ruleId == "BATTERY_LOW_OFF" })
        assertTrue(
            TelemetryMetric.BATTERY_VOLT.isAlert(
                VehicleHealthSnapshot(timestampMs = 2_000L, rpm = 0.0, voltageV = 11.8)
            )
        )

        // Single missed RPM poll must NOT reset thermostat runtime timer
        val timerDetector = LiveAnomalyDetector(thermostatMinRuntimeMs = 10_000L)
        timerDetector.ingest(VehicleHealthSnapshot(timestampMs = 0L, rpm = 1200.0, coolantTempC = 55.0))
        timerDetector.ingest(VehicleHealthSnapshot(timestampMs = 5_000L, rpm = null, coolantTempC = 56.0))
        val after = timerDetector.ingest(VehicleHealthSnapshot(timestampMs = 12_000L, rpm = 1200.0, coolantTempC = 57.0))
        assertTrue("Expected THERMOSTAT_STUCK_OPEN despite one null RPM sample", after.any { it.ruleId == "THERMOSTAT_STUCK_OPEN" })
    }

    @Test
    fun fuelTrimOnlySnapshotIsNotConsideredEmpty() {
        assertFalse(
            VehicleLinkStatusResolver.isEmptyVehicleSnapshot(
                VehicleHealthSnapshot(timestampMs = 1L, stftPercent = 2.3)
            )
        )
        assertFalse(
            VehicleLinkStatusResolver.isEmptyVehicleSnapshot(
                VehicleHealthSnapshot(timestampMs = 1L, ltftPercent = -1.5)
            )
        )
    }
}
