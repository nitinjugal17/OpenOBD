package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.settings.SettingsRepository
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.transport.UsbElmCatalog
import com.example.openobd.domain.transport.UsbProtocolMath
import com.example.openobd.domain.transport.UsbSerialFamily
import com.example.openobd.domain.transport.VehicleLinkStatus
import com.example.openobd.domain.transport.VehicleLinkStatusResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UsbElmTransportTest {

    @Test
    fun catalog_identifiesAllMajorUsbElmChipsetsAndRejectsStorage() {
        val ftdi = UsbElmCatalog.identify(0x0403, 0x6001)
        assertNotNull(ftdi)
        assertEquals(UsbSerialFamily.FTDI, ftdi?.family)
        assertEquals("0403:6001", ftdi?.vidPidHex)

        val vLinker = UsbElmCatalog.identify(0x0403, 0x6015, productName = "OBDLink EX")
        assertEquals(UsbSerialFamily.FTDI, vLinker?.family)
        assertEquals("OBDLINK", vLinker?.suggestedSignature)

        val cp2102 = UsbElmCatalog.identify(0x10C4, 0xEA60)
        assertEquals(UsbSerialFamily.CP210X, cp2102?.family)

        val ch340 = UsbElmCatalog.identify(0x1A86, 0x7523)
        assertEquals(UsbSerialFamily.CH34X, ch340?.family)

        val ch9102 = UsbElmCatalog.identify(0x1A86, 0x55D4)
        assertEquals("CH9102/CH343 USB-C must use CDC-ACM", UsbSerialFamily.CDC_ACM, ch9102?.family)

        val pl2303 = UsbElmCatalog.identify(0x067B, 0x2303)
        assertEquals(UsbSerialFamily.PL2303, pl2303?.family)

        val pl2303g = UsbElmCatalog.identify(0x067B, 0x23A3)
        assertEquals(UsbSerialFamily.PL2303, pl2303g?.family)

        val stm32 = UsbElmCatalog.identify(0x0483, 0x5740)
        assertEquals(UsbSerialFamily.CDC_ACM, stm32?.family)

        val genericCdc = UsbElmCatalog.identify(
            vendorId = 0x1234,
            productId = 0x5678,
            deviceClass = 0,
            interfaceClasses = listOf(2, 10),
            productName = "Custom ELM327 USB",
        )
        assertEquals(UsbSerialFamily.CDC_ACM, genericCdc?.family)
        assertTrue(genericCdc?.isKnownObdCable == true)

        // USB Mass Storage flash drive MUST be rejected
        val flashDrive = UsbElmCatalog.identify(
            vendorId = 0x0781,
            productId = 0x5583,
            deviceClass = 0,
            interfaceClasses = listOf(8),
            productName = "SanDisk Ultra",
        )
        assertNull(flashDrive)
    }

    @Test
    fun protocolMath_ftdiDivisorsAreWithinTwoPercentAcrossAllStandardBauds() {
        for (baud in UsbElmCatalog.SUPPORTED_BAUD_RATES) {
            val div = UsbProtocolMath.computeFtdiDivisor(baud)
            val errPct = kotlin.math.abs(div.actualBaud - baud) * 100.0 / baud
            assertTrue("FTDI baud $baud error too high: $errPct% (actual=${div.actualBaud})", errPct < 2.0)
        }
        assertEquals(0x0000, UsbProtocolMath.computeFtdiDivisor(3_000_000).value)
        assertEquals(0x0001, UsbProtocolMath.computeFtdiDivisor(2_000_000).value)
    }

    @Test
    fun protocolMath_ch34xMatchesLinuxKernelCh341Registers() {
        val b9600 = UsbProtocolMath.computeCh34xDivisor(9600)
        assertEquals(0xB202, b9600.reg1312)
        assertEquals(0x000C, b9600.reg0F2C)

        val b38400 = UsbProtocolMath.computeCh34xDivisor(38400)
        assertEquals(0x6403, b38400.reg1312)
        assertEquals(0x0018, b38400.reg0F2C)

        val b115200 = UsbProtocolMath.computeCh34xDivisor(115200)
        assertEquals(0xCC03, b115200.reg1312)
        assertEquals(0x0008, b115200.reg0F2C)
    }

    @Test
    fun protocolMath_lineCodingAndUint32LittleEndian() {
        assertArrayEquals(
            byteArrayOf(0x00, 0x96.toByte(), 0x00, 0x00, 0x00, 0x00, 0x08),
            UsbProtocolMath.encodeLineCoding8N1(38400),
        )
        assertArrayEquals(
            byteArrayOf(0x00, 0xC2.toByte(), 0x01, 0x00),
            UsbProtocolMath.encodeUint32Le(115200),
        )
    }

    @Test
    fun protocolMath_stripsFtdiTwoByteHeadersAcrossPacketBoundaries() {
        // Keepalive status-only packet (2 bytes)
        assertEquals(0, UsbProtocolMath.stripFtdiPacketHeaders(byteArrayOf(0x01, 0x60), 2, 64).size)

        // Single packet with ASCII payload "ELM327>"
        val single = byteArrayOf(0x01, 0x60) + "ELM327>".toByteArray(Charsets.US_ASCII)
        assertEquals(
            "ELM327>",
            String(UsbProtocolMath.stripFtdiPacketHeaders(single, single.size, 64), Charsets.US_ASCII),
        )

        // Multi-packet boundary (64-byte full-speed packet + second packet + 2-byte keepalive tail)
        val pkt1Payload = ByteArray(62) { 'A'.code.toByte() }
        val pkt2Payload = "OK>".toByteArray(Charsets.US_ASCII)
        val pkt1 = byteArrayOf(0x01, 0x60) + pkt1Payload
        val pkt2 = byteArrayOf(0x01, 0x60) + pkt2Payload
        val combined = pkt1 + pkt2
        val stripped = String(UsbProtocolMath.stripFtdiPacketHeaders(combined, combined.size, 64), Charsets.US_ASCII)
        assertEquals("A".repeat(62) + "OK>", stripped)
    }

    @Test
    fun elmVersionAndBaudHelpers_behaveCleanly() {
        assertEquals(UsbElmCatalog.SUPPORTED_BAUD_RATES, UsbElmCatalog.resolveBaudProbeOrder(null))
        assertEquals(UsbElmCatalog.SUPPORTED_BAUD_RATES, UsbElmCatalog.resolveBaudProbeOrder(0))
        assertEquals(listOf(115200), UsbElmCatalog.resolveBaudProbeOrder(115200))
        assertEquals("Auto", UsbElmCatalog.formatBaudOption(0))
        assertEquals("38400", UsbElmCatalog.formatBaudOption(38400))

        assertTrue(UsbElmCatalog.isElm327VersionReply("ATI\rELM327 v1.5\r>"))
        assertTrue(UsbElmCatalog.isElm327VersionReply("STN1110 v4.0.2\r>"))
        assertTrue(UsbElmCatalog.isElm327VersionReply("OBDLink EX\r>"))
        assertTrue(UsbElmCatalog.isProbablePromptReply("AT\r?\r>"))
        assertFalse(UsbElmCatalog.isElm327VersionReply("\u0000\u00FF garbage"))
    }

    @Test
    fun linkStatusResolver_treatsUsbAsRealVehicleAndTranslatesUsbErrors() {
        val live = VehicleLinkStatusResolver.resolve(
            state = ConnectionState.CONNECTED,
            transportType = TransportType.USB,
            activeDeviceName = "USB ELM327 (CH340/CH341)",
            hasLiveData = true,
        )
        assertEquals(VehicleLinkStatus.LIVE_VEHICLE, live.status)
        assertTrue(live.isRealVehicleConnected)
        assertTrue(live.blocksSimulations)
        assertFalse(live.isSimulator)

        assertTrue(
            VehicleLinkStatusResolver.describeConnectionError("USB permission denied", "CH340")
                .contains("Allow", ignoreCase = true)
        )
        assertTrue(
            VehicleLinkStatusResolver.describeConnectionError("USB adapter detached", "FT232R")
                .contains("OTG", ignoreCase = true)
        )
        assertTrue(
            VehicleLinkStatusResolver.describeConnectionError("no response at any baud (38400/115200)", "CP2102")
                .contains("38400", ignoreCase = true)
        )
        assertTrue(
            VehicleLinkStatusResolver.describeConnectionError("USB bulkTransfer write failed (-1)", "CH340")
                .contains("baud", ignoreCase = true)
        )
    }

    @Test
    fun settingsRepository_persistsUsbBaudRate() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(ctx)
        repo.setUsbBaudRate(115200)
        assertEquals(115200, repo.settings.value.usbBaudRate)
        val reloaded = SettingsRepository(ctx)
        assertEquals(115200, reloaded.settings.value.usbBaudRate)
        reloaded.setUsbBaudRate(UsbElmCatalog.BAUD_AUTO)
        assertEquals(UsbElmCatalog.BAUD_AUTO, reloaded.settings.value.usbBaudRate)
    }

    @Test
    fun protocolEngine_initializesOverUsbTransport() = runBlocking {
        val fake = FakeUsbObdTransport()
        val engine = Elm327ProtocolEngine()
        engine.attachTransport(fake)
        fake.awaitSubscriber()
        val report = engine.initialize()
        assertTrue("Expected ELM327 in '${report.adapterVersion}'", report.adapterVersion.contains("ELM327"))
        assertTrue("Expected PID 0x0C in ${report.supportedPids}", report.supportedPids.contains(0x0C))
        assertTrue("Expected PID 0x0D in ${report.supportedPids}", report.supportedPids.contains(0x0D))
        engine.release()
    }

    private class FakeUsbObdTransport : ObdTransport {
        override val device = ObdDevice(
            id = "usb:/dev/bus/usb/001/002",
            name = "USB ELM327 (FTDI FT232R)",
            address = "USB 0403:6001",
            transportType = TransportType.USB,
            matchedSignature = "ELM327",
            usbChipset = "FTDI FT232R",
            usbVendorId = 0x0403,
            usbProductId = 0x6001,
        )
        private val _state = MutableStateFlow(ConnectionState.CONNECTED)
        override val connectionState: StateFlow<ConnectionState> = _state
        private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 16)
        override val incomingData: Flow<String> = _incoming

        override suspend fun connect() { _state.value = ConnectionState.CONNECTED }
        override suspend fun disconnect() { _state.value = ConnectionState.DISCONNECTED }
        suspend fun awaitSubscriber() { _incoming.subscriptionCount.first { it > 0 } }
        override suspend fun sendCommand(rawCommand: String) {
            awaitSubscriber()
            val reply = when (rawCommand.trim().uppercase(java.util.Locale.US)) {
                "ATZ" -> "ELM327 v1.5\r>"
                "ATDP" -> "ISO 15765-4 (CAN 11/500)\r>"
                "0100" -> "4100BE1FA813\r>"
                else -> "OK\r>"
            }
            _incoming.tryEmit(reply)
        }
    }
}
