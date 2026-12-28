package com.example.openobd

import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.PidId
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdSignatures
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class KonnweiTransportResilienceTest {

    private class FakeHardwareTransport(
        override val device: ObdDevice = ObdDevice(
            id = "konnwei-sk201",
            name = "KONNWEI SK201",
            address = "00:1D:A5:00:11:22",
            transportType = TransportType.BLE,
            matchedSignature = "KONNWEI",
        ),
        private val handler: suspend (String, MutableSharedFlow<String>) -> Unit,
    ) : ObdTransport {
        val sentCommands = mutableListOf<String>()
        private val _state = MutableStateFlow(ConnectionState.CONNECTED)
        override val connectionState: StateFlow<ConnectionState> = _state.asStateFlow()

        private val _incoming = MutableSharedFlow<String>(
            replay = 0,
            extraBufferCapacity = 32,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val incomingData: Flow<String> = _incoming.asSharedFlow()

        override suspend fun connect() {
            _state.value = ConnectionState.CONNECTED
        }

        override suspend fun sendCommand(rawCommand: String) {
            sentCommands.add(rawCommand)
            handler(rawCommand, _incoming)
        }

        override suspend fun disconnect() {
            _state.value = ConnectionState.DISCONNECTED
        }
    }

    @Test
    fun obdSignaturesMatchKonnweiAndSk201Variants() {
        assertEquals("KONNWEI", ObdSignatures.match("KONNWEI SK201"))
        assertEquals("KONWEI", ObdSignatures.match("KONWEI-BLE"))
        assertEquals("SK201", ObdSignatures.match("SK201 OBD"))
        assertEquals("KONNWEI", ObdSignatures.match("Konnwei KW902"))
        assertEquals("KDIAG", ObdSignatures.match("KDIAG"))
        assertNull(ObdSignatures.match("Living Room Speaker"))
    }

    @Test
    fun sendCommandReturnsTimeoutInsteadOfThrowingOnWriteTimeout() = runBlocking {
        val transport = FakeHardwareTransport { _, _ ->
            withTimeout(1L) {
                kotlinx.coroutines.delay(50L)
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 200L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val result = engine.sendCommand("010C", timeoutMs = 200L, retries = 0)
            assertEquals("TIMEOUT", result)
            assertEquals(listOf("010C"), transport.sentCommands)
        } finally {
            engine.release()
        }
    }

    @Test
    fun sendCommandReturnsDisconnectedOnIoException() = runBlocking {
        val transport = FakeHardwareTransport { _, _ ->
            throw IOException("GATT link dropped (status=8)")
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 200L, maxRetries = 2)
        try {
            engine.attachTransport(transport)
            val result = engine.sendCommand("010C", timeoutMs = 200L, retries = 2)
            assertEquals("DISCONNECTED", result)
            assertEquals(1, transport.sentCommands.size)
        } finally {
            engine.release()
        }
    }

    @Test
    fun sendCommandRetriesOnBufferFullAndStopped() = runBlocking {
        var attempt = 0
        val transport = FakeHardwareTransport { _, incoming ->
            attempt++
            val reply = when (attempt) {
                1 -> "BUFFER FULL>"
                2 -> "STOPPED>"
                else -> "410C1AF8>"
            }
            incoming.tryEmit(reply)
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 2)
        try {
            engine.attachTransport(transport)
            val result = engine.sendCommand("010C", timeoutMs = 500L, retries = 2)
            assertEquals("410C1AF8", result)
            assertEquals(3, transport.sentCommands.size)
        } finally {
            engine.release()
        }
    }

    @Test
    fun pollSnapshotAbortsEarlyAfterThreeConsecutiveTimeoutsWithAtrvCheck() = runBlocking {
        val transport = FakeHardwareTransport { _, _ ->
            // Simulate silent adapter returning no prompt delimiter
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 150L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val snap = engine.pollSnapshot(
                supportedPids = setOf(
                    PidId.RPM.pidByte,
                    PidId.SPEED.pidByte,
                    PidId.COOLANT_TEMP.pidByte,
                    PidId.MAF.pidByte,
                    PidId.THROTTLE.pidByte,
                ),
            )
            // Aborts remaining ECU PIDs (0111, 0105) after 3 consecutive timeouts, then still tries ATRV once
            assertNull(snap.rpm)
            assertNull(snap.speedKmh)
            assertNull(snap.voltageV)
            assertEquals(listOf("010C", "010D", "0110", "ATRV"), transport.sentCommands)
        } finally {
            engine.release()
        }
    }

    @Test
    fun pollSnapshotBacksOffFailingNonCriticalPidAfterThreeMisses() = runBlocking {
        val transport = FakeHardwareTransport { cmd, incoming ->
            when (cmd) {
                "010C" -> incoming.tryEmit("410C0FA0>") // 1000 RPM
                "010D" -> incoming.tryEmit("410D00>")   // 0 km/h
                "0110" -> incoming.tryEmit("NO DATA>")  // MAF unsupported
                "ATRV" -> incoming.tryEmit("14.1V>")
                else -> incoming.tryEmit("NO DATA>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val pids = setOf(PidId.RPM.pidByte, PidId.SPEED.pidByte, PidId.MAF.pidByte)

            repeat(3) {
                val snap = engine.pollSnapshot(pids)
                assertNotNull(snap.rpm)
                assertEquals(14.1, snap.voltageV ?: 0.0, 0.05)
            }
            val mafCallsAfterThree = transport.sentCommands.count { it == "0110" }
            assertEquals(3, mafCallsAfterThree)

            val snap4 = engine.pollSnapshot(pids)
            assertNotNull(snap4.rpm)
            assertEquals(3, transport.sentCommands.count { it == "0110" })
            assertTrue(transport.sentCommands.count { it == "010C" } == 4)
        } finally {
            engine.release()
        }
    }

    @Test
    fun sendCommandRecoversFromDirectTimeoutCancellationException() = runBlocking {
        var calls = 0
        val transport = FakeHardwareTransport { _, incoming ->
            calls++
            if (calls == 1) {
                // Force a real TimeoutCancellationException instance via withTimeout
                withTimeout(1L) { kotlinx.coroutines.delay(50L) }
            } else {
                incoming.tryEmit("410C0FA0>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 1)
        try {
            engine.attachTransport(transport)
            val result = engine.sendCommand("010C", timeoutMs = 300L, retries = 1)
            assertEquals("410C0FA0", result)
            assertEquals(2, calls)
        } finally {
            engine.release()
        }
    }

    @Test
    fun bleTimeoutMessageAndResolverMapCleanlyToActionableConnectionFailed() {
        val raw = "BLE connection timed out after 10s for KONNWEI (stage=GATT_CONNECT)"
        val described = com.example.openobd.domain.transport.VehicleLinkStatusResolver.describeConnectionError(raw, "KONNWEI")
        assertTrue(described.contains("Timed out reaching 'KONNWEI'"))
        val health = com.example.openobd.domain.transport.VehicleLinkStatusResolver.resolve(
            state = ConnectionState.ERROR,
            transportType = TransportType.BLE,
            activeDeviceName = "KONNWEI",
            errorMessage = raw,
        )
        assertEquals(com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTION_FAILED, health.status)
        assertTrue(health.showRetryAction)
        assertTrue(health.detail.contains("KONNWEI"))

        val connectingHealth = com.example.openobd.domain.transport.VehicleLinkStatusResolver.resolve(
            state = ConnectionState.CONNECTING,
            transportType = TransportType.BLE,
            activeDeviceName = "KONNWEI",
        )
        assertEquals(com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTING, connectingHealth.status)
        assertTrue(connectingHealth.headline.contains("KONNWEI"))
        assertTrue(connectingHealth.blocksSimulations)
    }

    @Test
    fun timeoutCancellationExceptionIsDistinguishedFromCallerCancellation() = runBlocking {
        var caughtAsTimeout = false
        var caughtAsCallerCancel = false
        try {
            withTimeout(10L) {
                kotlinx.coroutines.delay(500L)
            }
        } catch (te: TimeoutCancellationException) {
            caughtAsTimeout = true
        } catch (_: kotlinx.coroutines.CancellationException) {
            caughtAsCallerCancel = true
        }
        assertTrue(caughtAsTimeout)
        assertTrue(!caughtAsCallerCancel)
    }

    @Test
    fun can29BitProtocolUsesAtcpPlus6HexHeadersAndNeverSendsAtsh7dfOrBareAt() = runBlocking {
        val transport = FakeHardwareTransport { cmd, incoming ->
            val reply = when (cmd) {
                "ATZ" -> "KDIAG327 v1.5>"
                "ATE0", "ATL0", "ATS0", "ATSP0", "ATH0", "ATCAF1", "ATAT1", "ATCRA" -> "OK>"
                "ATDP" -> "ISO 15765-4 (CAN 29/500)>"
                "ATDPN" -> "7>"
                "ATI" -> "ELM327 v1.5>"
                "ATCP18" -> "OK>"
                "ATSHDB33F1", "ATSHDA10F1" -> "OK>"
                "ATSH18DB33F1", "ATSH18DA10F1" -> "?>" // Mimics real KDIAG327 v1.5 rejecting 8-hex ATSH!
                "0100" -> "4100BE1FA813>"
                "010C" -> "410C0FA0>" // 1000 RPM
                "0105" -> "NO DATA>"
                else -> "NO DATA>"
            }
            incoming.tryEmit(reply)
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val report = engine.initialize()
            assertEquals("ISO 15765-4 (CAN 29/500)", report.protocolDescription)
            assertTrue("Must NOT send 11-bit ATSH7DF on 29-bit CAN!", "ATSH7DF" !in transport.sentCommands)
            assertTrue("Must NOT send 8-hex ATSH18DB33F1 to v1.5 clones!", "ATSH18DB33F1" !in transport.sentCommands)
            assertTrue("Must use ATCP18 + ATSHDB33F1 on 29-bit CAN", transport.sentCommands.contains("ATCP18") && transport.sentCommands.contains("ATSHDB33F1"))

            // Trigger light ECU identity (falls back from 0902 to 22F190 on ECM physical header)
            transport.sentCommands.clear()
            engine.readLightEcuIdentity(report.adapterVersion, report.protocolDescription, report.supportedPids)
            assertTrue("Must NOT send 11-bit ATSH7E0 on 29-bit CAN!", "ATSH7E0" !in transport.sentCommands)
            assertTrue("Must NOT restore ATSH7DF on 29-bit CAN!", "ATSH7DF" !in transport.sentCommands)
            assertTrue("Must address 29-bit ECM via ATCP18 + ATSHDA10F1", "ATSHDA10F1" in transport.sentCommands)

            // Trigger bus sync recovery — must use ATI (not bare AT) and restore 18DB33F1
            transport.sentCommands.clear()
            assertTrue(engine.recoverBusSync())
            assertTrue("Must NOT send bare AT to KDIAG327 v1.5", "AT" !in transport.sentCommands)
            assertTrue("ATI" in transport.sentCommands)
            assertTrue("ATSHDB33F1" in transport.sentCommands)

            // Verify core PID 0105 is NOT permanently retired after 3 NO DATA misses (uses backoff only)
            repeat(3) { engine.pollSnapshot(setOf(PidId.RPM.pidByte, PidId.COOLANT_TEMP.pidByte)) }
            val callsAfter3 = transport.sentCommands.count { it == "0105" }
            assertEquals(3, callsAfter3)
            // After 6 backoff cycles it is retried automatically
            repeat(7) { engine.pollSnapshot(setOf(PidId.RPM.pidByte, PidId.COOLANT_TEMP.pidByte)) }
            assertTrue("Core PID 0105 must retry after backoff, never retire permanently", transport.sentCommands.count { it == "0105" } > callsAfter3)
        } finally {
            engine.release()
        }
    }
}
