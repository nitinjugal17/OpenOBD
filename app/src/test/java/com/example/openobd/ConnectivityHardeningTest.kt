package com.example.openobd

import com.example.openobd.data.transport.WifiObdTransport
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ConnectivityHardeningTest {

    private class FakeObdTransport(
        override val device: ObdDevice,
        private val responder: (String) -> String?,
    ) : ObdTransport {
        private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
        override val connectionState: StateFlow<ConnectionState> = _state.asStateFlow()

        private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 64)
        override val incomingData: Flow<String> = _incoming.asSharedFlow()

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        override suspend fun connect() {
            _state.value = ConnectionState.CONNECTED
        }

        override suspend fun sendCommand(rawCommand: String) {
            val reply = responder(rawCommand.trim().uppercase()) ?: return
            scope.launch { _incoming.emit("$reply>") }
        }

        override suspend fun disconnect() {
            _state.value = ConnectionState.DISCONNECTED
        }
    }

    @Test
    fun initMarksAdapterRespondedFalseWhenEveryCommandTimesOut() = runBlocking {
        val dev = ObdDevice(
            id = "ble:AA:BB:CC:DD:EE:FF",
            name = "Silent Clone",
            address = "AA:BB:CC:DD:EE:FF",
            transportType = TransportType.BLE,
        )
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 150L, maxRetries = 0)
        val transport = FakeObdTransport(dev) { null }
        engine.attachTransport(transport)

        val report = engine.initialize()

        assertFalse("Silent adapter must not be reported as responsive", report.adapterResponded)
        assertTrue(
            "Init step log should record warning for unresponsive adapter",
            engine.initStepLog.value.any { it.contains("Warning", ignoreCase = true) },
        )
        engine.release()
    }

    @Test
    fun initMarksAdapterRespondedTrueWhenAdapterReplies() = runBlocking {
        val dev = ObdDevice(
            id = "spp:11:22:33:44:55:66",
            name = "KONNWEI KW902",
            address = "11:22:33:44:55:66",
            transportType = TransportType.SPP,
        )
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 400L, maxRetries = 0)
        val transport = FakeObdTransport(dev) { cmd ->
            when (cmd) {
                "ATZ" -> "ELM327 v1.5"
                "0100" -> "41 00 BE 1F A8 13"
                "ATDP" -> "ISO 15765-4 (CAN 11/500)"
                else -> "OK"
            }
        }
        engine.attachTransport(transport)

        val report = engine.initialize()

        assertTrue(report.adapterResponded)
        assertEquals("ELM327 v1.5", report.adapterVersion)
        assertTrue(0x0C in report.supportedPids)
        engine.release()
    }

    @Test(expected = IOException::class)
    fun wifiRejectsOutOfRangePort() = runBlocking {
        val dev = ObdDevice(
            id = "wifi:192.168.0.10:99999",
            name = "WiFi OBD",
            address = "192.168.0.10:99999",
            transportType = TransportType.WIFI,
        )
        val transport = WifiObdTransport(dev, host = "192.168.0.10", port = 99999)
        transport.connect()
    }
}
