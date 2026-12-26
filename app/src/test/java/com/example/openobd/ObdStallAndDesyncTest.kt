package com.example.openobd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.ComprehensiveSensorCatalog
import com.example.openobd.domain.obd.CustomPidProtocolParser
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.ObdPidRegistry
import com.example.openobd.domain.obd.PidId
import com.example.openobd.domain.obd.SnapshotContinuityMerger
import com.example.openobd.domain.oil.OilSensorParsers
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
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
import java.io.IOException

class ObdStallAndDesyncTest {

    private class FakeObdTransport(
        private val handler: suspend (String, MutableSharedFlow<String>) -> Unit,
    ) : ObdTransport {
        val sent = mutableListOf<String>()
        override val device = ObdDevice(
            id = "ble-stall-test",
            name = "ELM327 BLE",
            address = "AA:BB:CC:DD:EE:FF",
            transportType = TransportType.BLE,
            matchedSignature = "ELM327",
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
    fun shiftedLateMode01FrameDoesNotDesyncNextPid() = runBlocking {
        val transport = FakeObdTransport { cmd, incoming ->
            if (cmd == "0105") {
                // Late reply from a previous timed-out 010C followed by the real 0105 reply
                incoming.tryEmit("410C1AF8>410582>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val reply = engine.sendCommand("0105", timeoutMs = 500L, retries = 0)
            assertEquals("410582", reply)
            assertEquals(90.0, ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, reply) ?: -999.0, 0.01)
        } finally {
            engine.release()
        }
    }

    @Test
    fun pidRegistryParsesCanFrameWithoutPciAndIgnoresNewStatusWords() {
        assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, "7E8 41 0C 1A F8") ?: -1.0, 0.01)
        assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, "7E8410C1AF8") ?: -1.0, 0.01)
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "BUS BUSY"))
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "NO CONNECT"))
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "ERR01"))
    }

    @Test
    fun recoverBusSyncRestoresHeadersAndQueries0100() = runBlocking {
        val transport = FakeObdTransport { cmd, incoming ->
            when (cmd) {
                "0100" -> incoming.tryEmit("4100BE1FA813>")
                else -> incoming.tryEmit("OK>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 400L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            assertTrue(engine.recoverBusSync())
            assertTrue(transport.sent.containsAll(listOf("ATE0", "ATH0", "ATCAF1", "ATSH7DF", "0100")))
            assertFalse(engine.lastPollLinkLost)
        } finally {
            engine.release()
        }
    }

    @Test
    fun pollSnapshotTieredModeAndAtrvOnlyHealthFlag() = runBlocking {
        var ecuAlive = true
        val transport = FakeObdTransport { cmd, incoming ->
            when (cmd) {
                "010C" -> if (ecuAlive) incoming.tryEmit("410C0FA0>") else incoming.tryEmit("NO DATA>")
                "010D" -> if (ecuAlive) incoming.tryEmit("410D32>") else incoming.tryEmit("NO DATA>")
                "0105" -> if (ecuAlive) incoming.tryEmit("410582>") else incoming.tryEmit("NO DATA>")
                "ATRV" -> incoming.tryEmit("13.9V>")
                else -> incoming.tryEmit("NO DATA>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val pids = setOf(PidId.RPM.pidByte, PidId.SPEED.pidByte, PidId.COOLANT_TEMP.pidByte)

            // Fast-only cycle skips slow PID 0105 and ATRV
            val fastSnap = engine.pollSnapshot(pids, includeSlowPids = false)
            assertEquals(1000.0, fastSnap.rpm ?: -1.0, 0.01)
            assertNull(fastSnap.coolantTempC)
            assertTrue(engine.lastPollHadEcuData)
            assertFalse(transport.sent.contains("0105"))

            // When ECU stops answering but ATRV still returns 13.9V, lastPollHadEcuData MUST be false
            ecuAlive = false
            val deadEcuSnap = engine.pollSnapshot(pids, includeSlowPids = true)
            assertNull(deadEcuSnap.rpm)
            assertEquals(13.9, deadEcuSnap.voltageV ?: -1.0, 0.01)
            assertFalse(engine.lastPollHadEcuData)
            assertFalse(engine.lastPollLinkLost)
        } finally {
            engine.release()
        }
    }

    @Test
    fun pollSnapshotFlagsLinkLostImmediatelyOnIoException() = runBlocking {
        val transport = FakeObdTransport { _, _ ->
            throw IOException("RFCOMM socket broken")
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val snap = engine.pollSnapshot(setOf(PidId.RPM.pidByte, PidId.SPEED.pidByte))
            assertNull(snap.rpm)
            assertTrue(engine.lastPollLinkLost)
            assertFalse(engine.lastPollHadEcuData)
        } finally {
            engine.release()
        }
    }

    @Test
    fun blockingTransportWriteTimesOutInsteadOfDeadlocking() = runBlocking {
        val transport = FakeObdTransport { _, _ ->
            delay(10_000L)
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 200L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val res = engine.sendCommand("010C", timeoutMs = 200L, retries = 0)
            assertEquals("TIMEOUT", res)
        } finally {
            engine.release()
        }
    }

    @Test
    fun snapshotContinuityMergerHoldsBrieflyAndExpiresStaleValues() {
        val merger = SnapshotContinuityMerger(fastHoldMs = 3_500L, slowHoldMs = 10_000L)
        val s1 = merger.merge(
            VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 1500.0, coolantTempC = 88.0),
        )
        assertEquals(1500.0, s1.rpm ?: -1.0, 0.01)
        assertEquals(88.0, s1.coolantTempC ?: -1.0, 0.01)

        // Within hold windows -> retained smoothly
        val s2 = merger.merge(VehicleHealthSnapshot(timestampMs = 3_000L))
        assertEquals(1500.0, s2.rpm ?: -1.0, 0.01)
        assertEquals(88.0, s2.coolantTempC ?: -1.0, 0.01)

        // Past fastHoldMs (3.5s) but within slowHoldMs (10s) -> RPM clears, coolant stays
        val s3 = merger.merge(VehicleHealthSnapshot(timestampMs = 6_000L))
        assertNull(s3.rpm)
        assertEquals(88.0, s3.coolantTempC ?: -1.0, 0.01)

        // Past slowHoldMs -> coolant clears too
        val s4 = merger.merge(VehicleHealthSnapshot(timestampMs = 12_000L))
        assertNull(s4.coolantTempC)
    }

    @Test
    fun strayEmptyPromptBeforeRealReplyIsIgnored() = runBlocking {
        val transport = FakeObdTransport { cmd, incoming ->
            when (cmd) {
                "010C" -> incoming.tryEmit(">410C1AF8>")
                "010D" -> incoming.tryEmit(" > >410D3C>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val rpmReply = engine.sendCommand("010C", timeoutMs = 500L, retries = 0)
            assertEquals("410C1AF8", rpmReply)
            assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, rpmReply) ?: -1.0, 0.01)

            val speedReply = engine.sendCommand("010D", timeoutMs = 500L, retries = 0)
            assertEquals("410D3C", speedReply)
            assertEquals(60.0, ObdPidRegistry.parseDouble(PidId.SPEED, speedReply) ?: -1.0, 0.01)
        } finally {
            engine.release()
        }
    }

    @Test
    fun drainsMultipleStaleShiftedFramesBeforeRealReply() = runBlocking {
        val transport = FakeObdTransport { cmd, incoming ->
            if (cmd == "0105") {
                incoming.tryEmit("410C1AF8>410D32>621234AB>410582>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val reply = engine.sendCommand("0105", timeoutMs = 500L, retries = 0)
            assertEquals("410582", reply)
            assertEquals(90.0, ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, reply) ?: -999.0, 0.01)
        } finally {
            engine.release()
        }
    }

    @Test
    fun shiftedObdFramesAreDiscardedForAtrvAndMode22() = runBlocking {
        val transport = FakeObdTransport { cmd, incoming ->
            when (cmd) {
                "ATRV" -> incoming.tryEmit("410C1AF8>14.1V>")
                "221234" -> incoming.tryEmit("410D32>62123400FF>")
                "0100" -> incoming.tryEmit("410C1AF8>4100BE1FA813>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val vReply = engine.sendCommand("ATRV", timeoutMs = 500L, retries = 0)
            assertEquals("14.1V", vReply)
            assertEquals(14.1, ObdPidRegistry.parseAtrvVoltage(vReply) ?: -1.0, 0.01)

            val didReply = engine.sendCommand("221234", timeoutMs = 500L, retries = 0)
            assertEquals("62123400FF", didReply)

            val p00Reply = engine.sendCommand("0100", timeoutMs = 500L, retries = 0)
            assertEquals("4100BE1FA813", p00Reply)
        } finally {
            engine.release()
        }
    }

    @Test
    fun shiftedFrameFollowedByTimeoutCleansUpPendingResponseForNextCommand() = runBlocking {
        var first = true
        val transport = FakeObdTransport { cmd, incoming ->
            if (cmd == "0105" && first) {
                first = false
                // Emit stale shifted RPM reply, then silence so the command times out
                incoming.tryEmit("410C1AF8>")
            } else if (cmd == "010C") {
                incoming.tryEmit("410C0FA0>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val timeoutReply = engine.sendCommand("0105", timeoutMs = 250L, retries = 0)
            assertEquals("TIMEOUT", timeoutReply)

            // Next command must still sync cleanly and receive its real RPM reply
            val rpmReply = engine.sendCommand("010C", timeoutMs = 500L, retries = 0)
            assertEquals("410C0FA0", rpmReply)
            assertEquals(1000.0, ObdPidRegistry.parseDouble(PidId.RPM, rpmReply) ?: -1.0, 0.01)
        } finally {
            engine.release()
        }
    }

    @Test
    fun rejectsOddNibbleFalseHeaderAndOutOfBoundsSentinelBytes() {
        // Odd offset 11 preceded by non-CAN bytes must NOT decode bogus RPM
        assertNull(ObdPidRegistry.parseDouble(PidId.RPM, "00000000001410C1AF8"))
        // Corrupted 0xFF bytes exceeding physical bounds
        assertNull(ObdPidRegistry.parseDouble(PidId.RPM, "410CFFFF"))       // 16383.75 RPM
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "4105FF")) // 215 C
        assertNull(ObdPidRegistry.parseDouble(PidId.LTFT_BANK1, "4107FF"))   // +99.2%
        assertNull(ObdPidRegistry.parseDouble(PidId.CONTROL_MODULE_VOLTAGE, "4142FFFF")) // 65.5V
        // Banner text with hex letters must never decode
        assertNull(ObdPidRegistry.parseDouble(PidId.RPM, "ELM327 v1.5"))
        assertNull(ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "NO RESPONSE"))
    }

    @Test
    fun multiEcuLinePreservationPrefersPrimaryEcm7E8() = runBlocking {
        val transport = FakeObdTransport { cmd, incoming ->
            if (cmd == "010C") {
                // Secondary module 7E9 arrives BEFORE primary ECM 7E8
                incoming.tryEmit("7E9 04 41 0C 00 00\r\n7E8 04 41 0C 1A F8\r\n>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val reply = engine.sendCommand("010C", timeoutMs = 500L, retries = 0)
            assertTrue(reply.contains("\n"))
            assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, reply) ?: -1.0, 0.01)
        } finally {
            engine.release()
        }
    }

    @Test
    fun continuityMergerRejectsSingleFrameSpikeConfirmsRealJumpAndSmoothsJitter() {
        val merger = SnapshotContinuityMerger(fastHoldMs = 3_500L, slowHoldMs = 10_000L)
        val base = merger.merge(VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 850.0, coolantTempC = 88.0))
        assertEquals(850.0, base.rpm ?: -1.0, 0.01)

        // Small jitter is smoothed (lands strictly between 850 and 950)
        val jitter = merger.merge(VehicleHealthSnapshot(timestampMs = 1_500L, rpm = 950.0, coolantTempC = 89.0))
        assertTrue((jitter.rpm ?: 0.0) in 851.0..949.0)

        // Isolated huge 1-frame spike (e.g. corrupt decode 9500 RPM / 145 C coolant) is rejected
        val held = merger.merge(VehicleHealthSnapshot(timestampMs = 2_000L, rpm = 9_500.0, coolantTempC = 145.0))
        assertTrue((held.rpm ?: 0.0) < 1_000.0)
        assertTrue((held.coolantTempC ?: 0.0) < 95.0)

        // Genuine sustained jump confirmed on 2nd consecutive frame is accepted immediately
        merger.merge(VehicleHealthSnapshot(timestampMs = 2_500L, rpm = 5_200.0))
        val confirmed = merger.merge(VehicleHealthSnapshot(timestampMs = 3_000L, rpm = 5_250.0))
        assertEquals(5_250.0, confirmed.rpm ?: -1.0, 0.01)
    }

    @Test
    fun multiEcuNegativeOnSecondaryDoesNotDiscardPositiveEcmReply() {
        val raw = "7E9 03 7F 01 12\r\n7E8 04 41 0C 1A F8"
        assertFalse(ObdPidRegistry.isNegativeMode01(raw))
        assertEquals(1726.0, ObdPidRegistry.parseDouble(PidId.RPM, raw) ?: -1.0, 0.01)
        assertTrue(ObdPidRegistry.isNegativeMode01("7E9 03 7F 01 12"))
    }

    @Test
    fun comprehensiveSensorCatalogHandlesPciLessCanAndMultiEcu7F() {
        val pciLess = ComprehensiveSensorCatalog.extractPayloadBytes("010C", "7E8410C1AF8", "410C")
        assertEquals(listOf(0x1A, 0xF8), pciLess)

        val multiEcu = ComprehensiveSensorCatalog.extractPayloadBytes(
            "010C",
            "7E9 03 7F 01 31\r\n7E8 04 41 0C 1A F8\r\n7EA 04 41 0C 00 00",
            "410C",
        )
        assertEquals(listOf(0x1A, 0xF8), multiEcu)

        val non7eHeader = ComprehensiveSensorCatalog.extractPayloadBytes("221234", "7C862123400AB", "621234")
        assertEquals(listOf(0x00, 0xAB), non7eHeader)
    }

    @Test
    fun customPidParserStripsIsoTpLengthLineAndHandlesMultiEcuNrc() {
        val multiFrame = "010\r\n0: 62 12 34 AA BB CC\r\n1: DD EE 00 00 00 00"
        val bytes = CustomPidProtocolParser.extractPayloadBytes(multiFrame, "221234")
        assertNotNull(bytes)
        assertEquals(listOf(0xAA, 0xBB, 0xCC, 0xDD, 0xEE, 0x00, 0x00, 0x00, 0x00), bytes!!.map { it.toInt() and 0xFF })

        val multiEcu = "7E9 03 7F 22 31\r\n7E8 05 62 12 34 01 F4"
        val ecmBytes = CustomPidProtocolParser.extractPayloadBytes(multiEcu, "221234")
        assertNotNull(ecmBytes)
        assertEquals(listOf(0x01, 0xF4), ecmBytes!!.map { it.toInt() and 0xFF })
    }

    @Test
    fun oilSensorParsersRejectOddNibbleFalseMatchAndPrefer7E8() {
        // Odd-offset "415C" inside garbage must NOT decode bogus oil temp
        assertNull(OilSensorParsers.parseOilTempC("00000000001415C82"))
        // Secondary 7E9 returning 0x00 (-40C) arrives before primary ECM 7E8 returning 0x82 (90C)
        val raw = "7E9 03 41 5C 00\r\n7E8 03 41 5C 82"
        assertEquals(90.0, OilSensorParsers.parseOilTempC(raw) ?: -999.0, 0.01)
    }

    @Test
    fun recoverBusSyncRejectsErrorWordsAndAcceptsValidDecodedPid() = runBlocking {
        var mode = "CAN_ERROR"
        val transport = FakeObdTransport { cmd, incoming ->
            when (cmd) {
                "0100" -> when (mode) {
                    "CAN_ERROR" -> incoming.tryEmit("CAN ERROR>")
                    "QM" -> incoming.tryEmit("?>")
                    "OK_ONLY" -> incoming.tryEmit("OK>")
                    else -> incoming.tryEmit("NO DATA>")
                }
                "010C" -> if (mode == "RPM_ONLY") incoming.tryEmit("410C0FA0>") else incoming.tryEmit("NO DATA>")
                else -> incoming.tryEmit("OK>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            mode = "CAN_ERROR"
            assertFalse(engine.recoverBusSync())
            mode = "QM"
            assertFalse(engine.recoverBusSync())
            mode = "OK_ONLY"
            assertFalse(engine.recoverBusSync())
            mode = "RPM_ONLY"
            assertTrue(engine.recoverBusSync())
        } finally {
            engine.release()
        }
    }

    @Test
    fun initializeFallsBackToAtsp6WhenAtsp0ReturnsNoData() = runBlocking {
        var protocol = "ATSP0"
        val transport = FakeObdTransport { cmd, incoming ->
            when (cmd) {
                "ATZ" -> incoming.tryEmit("ELM327 v1.5>")
                "ATSP0" -> {
                    protocol = "ATSP0"
                    incoming.tryEmit("OK>")
                }
                "ATSP6" -> {
                    protocol = "ATSP6"
                    incoming.tryEmit("OK>")
                }
                "ATDP" -> incoming.tryEmit(if (protocol == "ATSP6") "ISO 15765-4 (CAN 11/500)>" else "AUTO>")
                "0100" -> if (protocol == "ATSP6") incoming.tryEmit("4100BE1FA813>") else incoming.tryEmit("NO DATA>")
                else -> incoming.tryEmit("OK>")
            }
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 300L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val report = engine.initialize()
            assertTrue(transport.sent.contains("ATSP6"))
            assertTrue(report.supportedPids.contains(PidId.RPM.pidByte))
            assertTrue(report.protocolDescription.contains("CAN 11/500"))
        } finally {
            engine.release()
        }
    }

    @Test
    fun pollSnapshotStillReturnsAtrvVoltageWhenPidsTimeOut() = runBlocking {
        val transport = FakeObdTransport { cmd, incoming ->
            if (cmd == "ATRV") {
                incoming.tryEmit("12.6V>")
            }
            // All Mode 01 PIDs silently time out
        }
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 200L, maxRetries = 0)
        try {
            engine.attachTransport(transport)
            val snap = engine.pollSnapshot(
                supportedPids = setOf(PidId.RPM.pidByte, PidId.SPEED.pidByte, PidId.COOLANT_TEMP.pidByte),
                includeSlowPids = true,
            )
            assertEquals(12.6, snap.voltageV ?: -1.0, 0.01)
            assertFalse(engine.lastPollHadEcuData)
            assertFalse(engine.lastPollLinkLost)
        } finally {
            engine.release()
        }
    }
}
