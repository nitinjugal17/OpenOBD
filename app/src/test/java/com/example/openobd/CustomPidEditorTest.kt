package com.example.openobd

import com.example.openobd.data.settings.UserSettings
import com.example.openobd.domain.obd.CustomPidDefinition
import com.example.openobd.domain.obd.CustomPidJsonCodec
import com.example.openobd.domain.obd.CustomPidPresets
import com.example.openobd.domain.obd.CustomPidProtocolParser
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomPidEditorTest {

    @Test
    fun keepScreenAwakeDefaultsToTrueForAlwaysOnDisplay() {
        assertTrue(UserSettings().keepScreenAwake)
    }

    @Test
    fun computesExpectedResponseHeadersForStandardAndManufacturerModes() {
        assertEquals("410C", CustomPidProtocolParser.computeExpectedResponseHeader("010C"))
        assertEquals("4902", CustomPidProtocolParser.computeExpectedResponseHeader("09 02"))
        assertEquals("6182", CustomPidProtocolParser.computeExpectedResponseHeader("2182"))
        assertEquals("621234", CustomPidProtocolParser.computeExpectedResponseHeader("0x221234"))
        assertEquals("62F010", CustomPidProtocolParser.computeExpectedResponseHeader("22 F0 10"))
        assertNull(CustomPidProtocolParser.computeExpectedResponseHeader("221"))
    }

    @Test
    fun extractsPayloadFromRawCanCompactEchoedAndMultiFrameReplies() {
        val rawBytes = CustomPidProtocolParser.extractPayloadBytes("62 12 34 0A 4F", "221234")
        assertNotNull(rawBytes)
        assertEquals(2, rawBytes!!.size)
        assertEquals(0x0A, rawBytes[0].toInt() and 0xFF)
        assertEquals(0x4F, rawBytes[1].toInt() and 0xFF)

        val compactCan = CustomPidProtocolParser.extractPayloadBytes("7E8056212340A4F", "221234")
        assertNotNull(compactCan)
        assertEquals(0x0A, compactCan!![0].toInt() and 0xFF)

        val noisy = CustomPidProtocolParser.extractPayloadBytes(
            "SEARCHING...\r221234\r7E9 04 62 21 01 01 5A",
            "222101",
        )
        assertNotNull(noisy)
        assertEquals(0x01, noisy!![0].toInt() and 0xFF)
        assertEquals(0x5A, noisy[1].toInt() and 0xFF)

        val nrc = CustomPidProtocolParser.extractPayloadBytes("7F 22 31", "221234")
        assertNull(nrc)
        assertTrue(CustomPidProtocolParser.describeUdsNrc("7F 22 31", "221234")!!.contains("0x31"))
    }

    @Test
    fun validatesDefinitionsAndDetectsWriteServices() {
        val valid = CustomPidDefinition(
            name = "ECM Ref",
            commandHex = "221234",
            headerHex = "7E0",
            equation = "(A*256+B)/100",
            unit = "bar",
            minValue = 0.0,
            maxValue = 50.0,
        )
        assertTrue(CustomPidProtocolParser.validate(valid).isEmpty())
        assertFalse(valid.isWriteService)

        val bad = valid.copy(commandHex = "221", headerHex = "7E", equation = "(A+")
        assertTrue(CustomPidProtocolParser.validate(bad).size >= 3)

        val writeCmd = valid.copy(commandHex = "2EF02001")
        assertTrue(writeCmd.isWriteService)
        assertTrue(CustomPidProtocolParser.isWriteCommand("31010F01"))
        assertTrue(CustomPidProtocolParser.isWriteCommand("14FFFFFF"))
    }

    @Test
    fun dryRunCalculatorAndJsonCodecRoundTrip() {
        val eval = CustomPidProtocolParser.evaluateTestSample("(A*256+B)/100", "0A 4F", "bar")
        assertTrue(eval.isSuccess)
        assertEquals(26.39, eval.getOrThrow().first, 1e-6)
        assertEquals("26.39 bar", eval.getOrThrow().second)

        val defs = CustomPidPresets.ALL.take(3).map { it.toDefinition() }
        val encoded = CustomPidJsonCodec.encode(defs)
        val decoded = CustomPidJsonCodec.decode(encoded)
        assertTrue(decoded.isSuccess)
        assertEquals(3, decoded.getOrThrow().size)
        assertEquals("221234", decoded.getOrThrow()[0].normalizedCommand)
    }

    @Test
    fun pollCustomPidSwitchesHeaderAndAlwaysRestores7df() = runBlocking {
        val commandsSent = mutableListOf<String>()
        var header = "7DF"
        val transport = object : ObdTransport {
            override val device = ObdDevice("sim:1", "Sim", "SIM", TransportType.SIMULATOR)
            private val _state = MutableStateFlow(ConnectionState.CONNECTED)
            override val connectionState: StateFlow<ConnectionState> = _state.asStateFlow()
            private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 32)
            override val incomingData: Flow<String> = _incoming.asSharedFlow()
            private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

            override suspend fun connect() { _state.value = ConnectionState.CONNECTED }
            override suspend fun disconnect() { _state.value = ConnectionState.DISCONNECTED }
            override suspend fun sendCommand(rawCommand: String) {
                val cmd = rawCommand.trim().uppercase()
                commandsSent.add(cmd)
                val resp = when {
                    cmd.startsWith("ATSH") -> {
                        header = cmd.removePrefix("ATSH")
                        "OK"
                    }
                    header == "7E1" && cmd == "222101" -> "622101015A"
                    else -> "NO DATA"
                }
                scope.launch { _incoming.emit("$resp>") }
            }
        }

        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        engine.attachTransport(transport)

        val def = CustomPidDefinition(
            id = 42L,
            name = "TCM Fluid Temp",
            commandHex = "222101",
            headerHex = "7E1",
            equation = "(A*256+B)/10",
            unit = "°C",
        )
        val reading = engine.pollCustomPid(def)

        assertNull(reading.errorMessage)
        assertEquals(34.6, reading.value!!, 1e-6)
        assertEquals("01 5A", reading.extractedBytesHex)
        assertEquals(listOf("ATSH7E1", "222101", "ATSH7DF"), commandsSent)
        assertEquals("7DF", header)
        engine.release()
    }
}
