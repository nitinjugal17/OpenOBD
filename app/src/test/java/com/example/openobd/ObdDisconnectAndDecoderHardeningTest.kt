package com.example.openobd

import com.example.openobd.domain.obd.CustomPidDefinition
import com.example.openobd.domain.obd.CustomPidProtocolParser
import com.example.openobd.domain.obd.DpfDecoder
import com.example.openobd.domain.obd.DtcDecoder
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.VinAndEcuDecoder
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for OBD disconnect safety and multi-ECU / padded-frame / NRC decoding fixes.
 */
class ObdDisconnectAndDecoderHardeningTest {

    @Test
    fun dtcDecoder_handlesPaddedCanCountedFrameWithoutGhostDtcs() {
        val raw = "7E8 06 43 02 01 71 03 00 00"
        val dtcs = DtcDecoder.decodeResponse(DtcMode.STORED_03, raw)
        assertEquals(listOf("P0171", "P0300"), dtcs.map { it.code })
    }

    @Test
    fun dtcDecoder_preservesSecondaryEcuDtcsAcrossLines() {
        val raw = "7E8 02 43 00\n7E9 04 43 01 07 00"
        val dtcs = DtcDecoder.decodeResponse(DtcMode.STORED_03, raw)
        assertEquals(listOf("P0700"), dtcs.map { it.code })
    }

    @Test
    fun dtcDecoder_rejectsNegativeAndDisconnectResponses() {
        assertTrue(DtcDecoder.decodeResponse(DtcMode.STORED_03, "7E8 03 7F 03 22").isEmpty())
        assertTrue(DtcDecoder.decodeResponse(DtcMode.STORED_03, "DISCONNECTED").isEmpty())
        assertTrue(DtcDecoder.decodeResponse(DtcMode.STORED_03, "TIMEOUT").isEmpty())
    }

    @Test
    fun vinAndEcuDecoder_rejectsNegativeAndStatusResponses() {
        assertNull(VinAndEcuDecoder.decodeVinResponse("DISCONNECTED"))
        assertNull(VinAndEcuDecoder.decodeVinResponse("TIMEOUT"))
        assertNull(VinAndEcuDecoder.decodeVinResponse("STOPPED"))
        assertNull(VinAndEcuDecoder.decodeVinResponse("7E8 03 7F 09 12"))
        assertNull(VinAndEcuDecoder.decodeMilAndReadiness("7E8 03 7F 01 12"))
        assertNull(VinAndEcuDecoder.decodeObdStandard("CAN ERROR"))
        assertNull(VinAndEcuDecoder.decodeFuelType("TIMEOUT"))
    }

    @Test
    fun customPidParser_decodesPositiveReplyAfterResponsePending7F78() {
        val pid = CustomPidDefinition(
            id = 1L,
            name = "Trans Temp",
            shortName = "TFT",
            headerHex = "7E1",
            commandHex = "221E1C",
            equation = "A-40",
            unit = "C",
        )
        val raw = "7E9 03 7F 22 78\n7E9 04 62 1E 1C 7D"
        val reading = CustomPidProtocolParser.decodeResponse(pid, raw)
        assertNull(reading.errorMessage)
        assertNotNull(reading.value)
        assertEquals(85.0, reading.value ?: 0.0, 0.01)
    }

    @Test
    fun dpfDecoder_rejectsNegativeAndDisconnectResponses() {
        assertNull(DpfDecoder.decodeDiffPressureKpa("DISCONNECTED"))
        assertNull(DpfDecoder.decodeDiffPressureKpa("TIMEOUT"))
        assertNull(DpfDecoder.decodeDiffPressureKpa("STOPPED"))
        assertNull(DpfDecoder.decodeDiffPressureKpa("7E8 03 7F 22 31"))
        assertNull(DpfDecoder.decodePercentDid("7E8 03 7F 22 31", listOf("62114F")))
        assertNull(DpfDecoder.decodePercentDid("DISCONNECTED", listOf("62114F")))
    }

    @Test
    fun protocolEngine_flagsLinkLostOnDisconnectedDtcRead() = runTest {
        val engine = Elm327ProtocolEngine()
        val incoming = MutableSharedFlow<String>(extraBufferCapacity = 8)
        val state = MutableStateFlow(ConnectionState.DISCONNECTED)
        val deadTransport = object : ObdTransport {
            override val device = ObdDevice(
                id = "dead_stub",
                name = "DeadStub",
                address = "00:00:00:00:00:00",
                transportType = TransportType.BLE,
            )
            override val connectionState: StateFlow<ConnectionState> = state
            override val incomingData: Flow<String> = incoming
            override suspend fun connect() { state.value = ConnectionState.CONNECTED }
            override suspend fun sendCommand(rawCommand: String) {
                throw java.io.IOException("Link lost")
            }
            override suspend fun disconnect() { state.value = ConnectionState.DISCONNECTED }
        }
        engine.attachTransport(deadTransport)
        val dtcs = engine.readAllDtcs()
        assertTrue(dtcs.isEmpty())
        assertTrue(engine.lastDtcReadLinkLost)
        engine.detachTransport()
        assertFalse(engine.lastDtcReadLinkLost)
    }
}
