package com.example.openobd

import com.example.openobd.data.androidauto.AndroidAutoLoopbackTestRunner
import com.example.openobd.data.androidauto.AndroidAutoTlsContext
import com.example.openobd.domain.androidauto.AaDayNightMode
import com.example.openobd.domain.androidauto.AaDriverPosition
import com.example.openobd.domain.androidauto.AaFrameRate
import com.example.openobd.domain.androidauto.AaSensorSnapshot
import com.example.openobd.domain.androidauto.AaVideoResolution
import com.example.openobd.domain.androidauto.AapConstants
import com.example.openobd.domain.androidauto.AapFrameCodec
import com.example.openobd.domain.androidauto.AapFrameDefragmenter
import com.example.openobd.domain.androidauto.AapFrameHeader
import com.example.openobd.domain.androidauto.AapSessionEngine
import com.example.openobd.domain.androidauto.AndroidAutoConfig
import com.example.openobd.domain.androidauto.AndroidAutoConfigCodec
import com.example.openobd.domain.androidauto.AoapProtocol
import com.example.openobd.domain.androidauto.ProtoReader
import com.example.openobd.domain.androidauto.ProtoWriter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAutoProtocolTest {

    @Test
    fun protoWriterAndReader_roundTripsAllPrimitivesAndNested() {
        val bytes = ProtoWriter().apply {
            writeInt32(1, 150)
            writeSInt32(2, -42)
            writeBool(3, true)
            writeString(4, "OpenOBD-AA")
            writeBytes(5, byteArrayOf(1, 2, 3, 4))
            writePackedVarints(6, intArrayOf(3, 4, 84))
            writeMessage(7) {
                writeInt32(1, 1280)
                writeInt32(2, 720)
            }
        }.toByteArray()

        val reader = ProtoReader(bytes)
        val seen = mutableMapOf<Int, Any>()
        while (reader.hasMore()) {
            val tag = reader.readTag() ?: break
            when (tag.first) {
                1 -> seen[1] = reader.readInt32()
                2 -> seen[2] = reader.readSInt32()
                3 -> seen[3] = reader.readBool()
                4 -> seen[4] = reader.readString()
                5 -> seen[5] = reader.readBytes()
                6 -> seen[6] = reader.readBytes()
                7 -> seen[7] = reader.readBytes()
                else -> reader.skipField(tag.second)
            }
        }
        assertEquals(150, seen[1])
        assertEquals(-42, seen[2])
        assertEquals(true, seen[3])
        assertEquals("OpenOBD-AA", seen[4])
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), seen[5] as ByteArray)
        assertTrue((seen[6] as ByteArray).isNotEmpty())
        assertTrue((seen[7] as ByteArray).size >= 6)
    }

    @Test
    fun frameHeaderFlags_encodeAndDecodeAccurately() {
        val hdr = AapFrameHeader(
            channelId = AapConstants.CH_VIDEO,
            frameType = AapConstants.FRAME_FIRST,
            encrypted = true,
            isControlMessage = true,
        )
        val decoded = AapFrameHeader.decode(hdr.channelId.toByte(), hdr.encodeFlags())
        assertEquals(AapConstants.CH_VIDEO, decoded.channelId)
        assertEquals(AapConstants.FRAME_FIRST, decoded.frameType)
        assertTrue(decoded.encrypted)
        assertTrue(decoded.isControlMessage)
    }

    @Test
    fun frameDefragmenter_reassemblesMultiChunkPayload() {
        val payload = ByteArray(40_000) { idx -> (idx % 251).toByte() }
        val frames = AapFrameCodec.buildRawFrames(
            channelId = AapConstants.CH_VIDEO,
            isControlMessage = false,
            encrypted = true,
            messagePayload = payload,
            maxChunkSize = 16_384,
        )
        assertEquals(3, frames.size)
        assertEquals(AapConstants.FRAME_FIRST, frames[0].header.frameType)
        assertEquals(40_000, frames[0].totalLength)
        assertEquals(AapConstants.FRAME_MIDDLE, frames[1].header.frameType)
        assertEquals(AapConstants.FRAME_LAST, frames[2].header.frameType)

        val defrag = AapFrameDefragmenter()
        assertNull(defrag.feed(frames[0].header, frames[0].payload, frames[0].totalLength))
        assertNull(defrag.feed(frames[1].header, frames[1].payload, frames[1].totalLength))
        val reassembled = defrag.feed(frames[2].header, frames[2].payload, frames[2].totalLength)
        assertNotNull(reassembled)
        assertArrayEquals(payload, reassembled)
    }

    @Test
    fun serviceDiscoveryAndSensorBatch_encodeExpectedFields() {
        val cfg = AndroidAutoConfig(
            resolution = AaVideoResolution.R_1920x1080,
            frameRate = AaFrameRate.FPS_60,
            dpi = 220,
            driverPosition = AaDriverPosition.RHD,
        )
        val sd = AapFrameCodec.encodeServiceDiscoveryResponse(cfg)
        assertTrue(sd.size > 100)
        // Parse top-level driver_position (field 6)
        val r = ProtoReader(sd)
        var driverPos = -1
        var channelCount = 0
        while (r.hasMore()) {
            val tag = r.readTag() ?: break
            when (tag.first) {
                1 -> { channelCount++; r.skipField(tag.second) }
                6 -> driverPos = r.readInt32()
                else -> r.skipField(tag.second)
            }
        }
        assertEquals(AaDriverPosition.RHD.wireCode, driverPos)
        assertEquals(7, channelCount) // Sensor, Video, 3 Audio, Input, Mic

        val batch = AapFrameCodec.encodeSensorBatch(
            snapshot = AaSensorSnapshot(
                speedKmh = 72.0,
                rpm = 2400.0,
                fuelLevelPct = 10.0,
                parkingBrake = false,
                gearCode = AapConstants.GEAR_DRIVE,
                nightMode = true,
                ambientTempC = 28.5,
                latitude = 28.6139,
                longitude = 77.2090,
            ),
            requestedTypes = emptySet(),
        )
        assertTrue(batch.size > 30)
    }

    @Test
    fun touchScalingAndRfcommFraming_andAoapRules() {
        assertEquals(0 to 0, AapSessionEngine.scaleTouchToVideo(50f, 50f, 0, 0, 1280, 720))
        val (x, y) = AapSessionEngine.scaleTouchToVideo(500f, 250f, 1000, 500, 1280, 720)
        assertEquals(640, x)
        assertEquals(360, y)

        val pkt = AapFrameCodec.encodeWifiStartRequest("192.168.43.1", 5277)
        val len = ((pkt[0].toInt() and 0xFF) shl 8) or (pkt[1].toInt() and 0xFF)
        val msgId = ((pkt[2].toInt() and 0xFF) shl 8) or (pkt[3].toInt() and 0xFF)
        assertEquals(AapConstants.AAW_WIFI_START_REQUEST, msgId)
        val (ip, port) = AapFrameCodec.parseWifiStartRequest(pkt.copyOfRange(4, 4 + len))
        assertEquals("192.168.43.1", ip)
        assertEquals(5277, port)

        assertTrue(AoapProtocol.isAoapDevice(0x18D1, 0x2D00))
        assertTrue(AoapProtocol.isAoapDevice(0x18D1, 0x2D01))
        assertFalse(AoapProtocol.isAoapDevice(0x1A86, 0x7523)) // CH340 ELM327
        assertFalse(AoapProtocol.isPhoneCandidate(0x1A86, 0x7523, 0x02, listOf(0x02)))
        assertFalse(AoapProtocol.isPhoneCandidate(0x046D, 0x0825, 0xEF, listOf(0x0E))) // UVC cam
        assertTrue(AoapProtocol.isPhoneCandidate(0x04E8, 0x6860, 0x00, listOf(0x06, 0xFF))) // Samsung phone
        assertEquals(2, AoapProtocol.parseProtocolVersion(byteArrayOf(0x02, 0x00)))
    }

    @Test
    fun configCodecAndDayNightMode_handleDefaultsAndBounds() {
        val decodedCorrupt = AndroidAutoConfigCodec.decode("{not-json")
        assertEquals(AndroidAutoConfig.DEFAULT, decodedCorrupt)

        val encoded = AndroidAutoConfigCodec.encode(
            AndroidAutoConfig(dpi = 999, wirelessPort = 0, driverPosition = AaDriverPosition.LHD),
        )
        val decoded = AndroidAutoConfigCodec.decode(encoded)
        assertEquals(320, decoded.dpi)
        assertEquals(5277, decoded.wirelessPort)
        assertEquals(AaDriverPosition.LHD, decoded.driverPosition)

        assertFalse(AapSessionEngine.evaluateNightMode(AaDayNightMode.DAY, 23, 0))
        assertTrue(AapSessionEngine.evaluateNightMode(AaDayNightMode.NIGHT, 12, 0))
        assertFalse(AapSessionEngine.evaluateNightMode(AaDayNightMode.AUTO_TIME, 12, 0))
        assertTrue(AapSessionEngine.evaluateNightMode(AaDayNightMode.AUTO_TIME, 19, 0))
        assertTrue(AapSessionEngine.evaluateNightMode(AaDayNightMode.AUTO_TIME, 4, 30))
        assertTrue(AapSessionEngine.evaluateNightMode(AaDayNightMode.AUTO_LIGHT, 12, 0, ambientLux = 15f))
        assertFalse(AapSessionEngine.evaluateNightMode(AaDayNightMode.AUTO_LIGHT, 12, 0, ambientLux = 250f))
        assertTrue(AapSessionEngine.evaluateNightMode(AaDayNightMode.AUTO_LIGHT, 12, 0, ambientLux = 500f, headlightsOn = true))
    }

    @Test
    fun selfSignedTlsAndLoopbackHandshake_passAllSevenStages() = runBlocking {
        val mat = AndroidAutoTlsContext.createSelfSignedMaterial()
        assertNotNull(mat.sslContext)
        assertFalse(mat.isCustom)

        val report = AndroidAutoLoopbackTestRunner.run(
            config = AndroidAutoConfig.DEFAULT,
            snapshot = AaSensorSnapshot(speedKmh = 58.0, rpm = 1950.0, fuelLevelPct = 72.0, nightMode = true),
        )
        assertTrue("Expected loopback pass, got: ${report.summary} / ${report.steps}", report.passed)
        assertEquals(7, report.steps.size)
        assertTrue(report.steps.all { it.passed })
    }
}
