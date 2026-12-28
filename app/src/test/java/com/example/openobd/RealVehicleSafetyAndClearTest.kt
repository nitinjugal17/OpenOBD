package com.example.openobd

import com.example.openobd.domain.obd.CommandRiskLevel
import com.example.openobd.domain.obd.CustomPidDefinition
import com.example.openobd.domain.obd.DtcCleanupOutcome
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.ObdCommandCatalog
import com.example.openobd.domain.obd.VehicleLockState
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class RecordingFakeTransport(
    private val responder: (String) -> String,
) : ObdTransport {
    override val device = ObdDevice(
        id = "fake:00:11:22:33:44:55",
        name = "Fake Real HW",
        address = "00:11:22:33:44:55",
        transportType = TransportType.BLE,
    )
    private val _state = MutableStateFlow(ConnectionState.CONNECTED)
    override val connectionState: StateFlow<ConnectionState> = _state.asStateFlow()
    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 32)
    override val incomingData: Flow<String> = _incoming.asSharedFlow()

    val txLog = mutableListOf<String>()

    override suspend fun connect() {
        _state.value = ConnectionState.CONNECTED
    }

    override suspend fun sendCommand(rawCommand: String) {
        txLog.add(rawCommand)
        val reply = responder(rawCommand.trim())
        _incoming.tryEmit("$reply>")
    }

    override suspend fun disconnect() {
        _state.value = ConnectionState.DISCONNECTED
    }
}

class RealVehicleSafetyAndClearTest {

    @Test
    fun vehicleLockState_defaultsToLocked() {
        val state = VehicleLockState()
        assertTrue("dtcClearLocked must default to true", state.dtcClearLocked)
        assertTrue("ecuSettingsLocked must default to true", state.ecuSettingsLocked)
    }

    @Test
    fun customPid_classifiesMode04And08AsWriteServices() {
        val mode04 = CustomPidDefinition(name = "Clear", commandHex = "04", equation = "A")
        val mode08 = CustomPidDefinition(name = "Actuator", commandHex = "0801", equation = "A")
        val mode01 = CustomPidDefinition(name = "RPM", commandHex = "010C", equation = "(A*256+B)/4")
        assertTrue(mode04.isWriteService)
        assertTrue(mode08.isWriteService)
        assertFalse(mode01.isWriteService)
    }

    @Test
    fun commandCatalog_classifiesSensitiveWriteAndConfigCommands() {
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("08"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("0801"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("3D0010"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("2801"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("8501"))
        assertEquals(CommandRiskLevel.CONFIG, ObdCommandCatalog.classifyCommandRisk("ATD"))
        assertEquals(CommandRiskLevel.CONFIG, ObdCommandCatalog.classifyCommandRisk("ATPP"))
        assertEquals(CommandRiskLevel.CONFIG, ObdCommandCatalog.classifyCommandRisk("ATWM"))
    }

    @Test
    fun protocolEngine_blocksBlankAndUnprivilegedWriteCommands() = runBlocking {
        val transport = RecordingFakeTransport { "OK" }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 400L, maxRetries = 0)
        engine.attachTransport(transport)

        val blankRes = engine.sendCommand("   ")
        val clearBlocked = engine.sendCommand("04")
        val udsClearBlocked = engine.sendCommand("14FFFFFF")
        val ioBlocked = engine.sendCommand("2FF0100301")
        val (_, termBlocked) = engine.executeTerminalCommand("04", allowWrite = false)
        val (bcmOk, _) = engine.sendBodyControlCommand("2FF0100301", "6FF0100301", settingsLocked = true)
        val pidReading = engine.pollCustomPid(
            CustomPidDefinition(name = "Bad", commandHex = "04", equation = "A"),
            allowWrite = false,
        )

        engine.release()

        assertTrue(blankRes.contains("BLOCKED", ignoreCase = true))
        assertTrue(clearBlocked.contains("BLOCKED", ignoreCase = true))
        assertTrue(udsClearBlocked.contains("BLOCKED", ignoreCase = true))
        assertTrue(ioBlocked.contains("BLOCKED", ignoreCase = true))
        assertTrue(termBlocked.contains("BLOCKED", ignoreCase = true))
        assertFalse(bcmOk)
        assertTrue(pidReading.rawResponse.contains("BLOCKED", ignoreCase = true))
        assertTrue("No dangerous command may reach transport: ${transport.txLog}", transport.txLog.isEmpty())
    }

    @Test
    fun performFullDtcCleanup_sendsMode04OnceAndFlushesRepeatBufferWithAtrv() = runBlocking {
        val transport = RecordingFakeTransport { cmd ->
            when (cmd) {
                "04" -> "18DAF110 01 44"
                "ATRV" -> "12.5V"
                "03" -> "43 00"
                "07" -> "47 00"
                "0A" -> "4A 00"
                "0101" -> "41 01 00 00 00 00"
                "0131" -> "41 31 00 00"
                "020200", "0202" -> "NO DATA"
                else -> "OK"
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        engine.attachTransport(transport)
        val (report, afterDtcs, _) = engine.performFullDtcCleanupAndSync(clearLocked = false) {}
        engine.release()

        assertEquals(DtcCleanupOutcome.VERIFIED_CLEAN, report.outcome)
        assertTrue(afterDtcs.isEmpty())
        val clearIndexes = transport.txLog.mapIndexedNotNull { idx, c -> if (c.trim() == "04") idx else null }
        assertEquals("Mode 04 must be sent exactly once", 1, clearIndexes.size)
        val afterClearCmd = transport.txLog.getOrNull(clearIndexes.first() + 1)?.trim()
        assertEquals("ATRV must immediately flush ELM327 repeat buffer after Mode 04", "ATRV", afterClearCmd)
    }

    @Test
    fun performFullDtcCleanup_acceptsMultiEcuMixedNoDataAndRejectsNrc22() = runBlocking {
        suspend fun runWith(reply04: String): DtcCleanupOutcome {
            val t = RecordingFakeTransport { cmd ->
                when (cmd) {
                    "04" -> reply04
                    "ATRV" -> "12.6V"
                    "03" -> "43 00"
                    "07" -> "47 00"
                    "0A" -> "4A 00"
                    "0101" -> "41 01 00 00 00 00"
                    else -> "NO DATA"
                }
            }
            val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
            engine.attachTransport(t)
            val (report, _, _) = engine.performFullDtcCleanupAndSync(clearLocked = false) {}
            engine.release()
            return report.outcome
        }

        // Real-world multi-ECU responses
        assertEquals(DtcCleanupOutcome.VERIFIED_CLEAN, runWith("7E8 01 44\rNO DATA"))
        assertEquals(DtcCleanupOutcome.VERIFIED_CLEAN, runWith("0144"))
        // NRC 0x22 Conditions not correct must fail
        assertEquals(DtcCleanupOutcome.CLEAR_FAILED, runWith("7E8 03 7F 04 22"))
    }

    @Test
    fun clearUdsModuleDtcs_respectsLockAndRestoresHeaders() = runBlocking {
        val t = RecordingFakeTransport { cmd ->
            when (cmd) {
                "14FFFFFF" -> "768 01 54"
                "ATRV" -> "12.7V"
                else -> "OK"
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        engine.attachTransport(t)

        val (lockedOk, _) = engine.clearUdsModuleDtcs("760", "768", clearLocked = true)
        assertFalse(lockedOk)
        assertTrue(t.txLog.isEmpty())

        val (ok, msg) = engine.clearUdsModuleDtcs("760", "768", clearLocked = false)
        engine.release()
        assertTrue("Expected success but got: $msg", ok)
        assertTrue(t.txLog.any { it.trim() == "ATSH760" })
        assertTrue(t.txLog.any { it.trim() == "ATCRA768" })
        assertTrue(t.txLog.any { it.trim() == "14FFFFFF" })
        assertTrue(t.txLog.any { it.trim() == "ATSH7DF" })
    }
}
