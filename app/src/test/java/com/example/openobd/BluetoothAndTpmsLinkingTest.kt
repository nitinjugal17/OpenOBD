package com.example.openobd

import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.SavedTpmsSensorsCodec
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TpmsDecoderProfile
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.transport.ObdSignatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothAndTpmsLinkingTest {

    @Test
    fun obdSignaturesMatchNamesAndBleServiceUuids() {
        assertEquals("VLINKER", ObdSignatures.match("vLinker MC+"))
        assertEquals("VGATE", ObdSignatures.match("Vgate iCar Pro"))
        assertEquals("SK201", ObdSignatures.match("SK201"))
        assertEquals("BLE-FFF0", ObdSignatures.matchServiceUuids(listOf("0000fff0-0000-1000-8000-00805f9b34fb")))
        assertEquals("NORDIC-UART", ObdSignatures.matchServiceUuids(listOf("6e400001-b5a3-f393-e0a9-e50e24dcca9e")))
        assertEquals("BLE-FFE0", ObdSignatures.matchAdapter(null, listOf("0000ffe0-0000-1000-8000-00805f9b34fb")))
        assertEquals("OBDLINK", ObdSignatures.matchAdapter("OBDLink CX", listOf("000018f0-0000-1000-8000-00805f9b34fb")))
        assertNull(ObdSignatures.matchAdapter("Kitchen Speaker", listOf("0000180d-0000-1000-8000-00805f9b34fb")))
        // Generic Classic BT SPP (0x1101) must not flag headphones or thermal printers as OBD adapters.
        assertNull(ObdSignatures.matchAdapter("Powerbeats Pro", listOf("00001101-0000-1000-8000-00805f9b34fb")))
        assertNull(ObdSignatures.matchAdapter("PeriPage+71CE", listOf("00001101-0000-1000-8000-00805f9b34fb")))
        assertEquals("KONNWEI", ObdSignatures.matchAdapter("KONNWEI", listOf("00001101-0000-1000-8000-00805f9b34fb")))
    }

    @Test
    fun tpmsParserDetectsExpandedNamesAndUuids() {
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("Steelmate-TP1"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("BLE-TP-02"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("Unknown Sensor", listOf("0000fff0-0000-1000-8000-00805f9b34fb")))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("ESP32-Receiver", listOf("6e400001-b5a3-f393-e0a9-e50e24dcca9e")))
        assertFalse(TpmsProtocolParser.isLikelyTpmsDevice("Kitchen Timer"))
    }

    @Test
    fun tpmsAsciiLineGuardRejectsBinaryPacketsContainingDelimiterBytes() {
        // Binary 18-byte packet where byte 1 is 0x2C (',') and byte 2 is 0x3D ('=') and byte 17 is 0x00
        val binaryFrame = byteArrayOf(
            0x80.toByte(), 0x2C, 0x3D, 0x7B,
            0x00, 0x00, 0x00, 0x00,
            0x88.toByte(), 0x80.toByte(), 0x03, 0x00, // 229,512 -> 229.5 kPa (~33.3 PSI)
            0x28, 0x0A, 0x00, 0x00, // 2600 -> 26.0 C
            91, 0x00,
        )
        assertFalse(TpmsProtocolParser.isLikelyAsciiLine(binaryFrame))
        val parsed = TpmsProtocolParser.parseManufacturerAdvertisement(binaryFrame, "AA:BB:CC:DD:EE:01")
        assertNotNull(parsed)
        assertEquals(TirePosition.FL, parsed!!.position)

        val jsonBytes = """{"pos":"RL","psi":32.5,"t":24.0}""".toByteArray(Charsets.UTF_8)
        assertTrue(TpmsProtocolParser.isLikelyAsciiLine(jsonBytes))

        val csvBytes = "FR,33.2,27,89\n".toByteArray(Charsets.UTF_8)
        assertTrue(TpmsProtocolParser.isLikelyAsciiLine(csvBytes))
    }

    @Test
    fun tpmsNormalizeAddressOrSensorId() {
        assertEquals("AA:BB:CC:DD:EE:FF", TpmsProtocolParser.normalizeTpmsAddressOrId("aa-bb-cc-dd-ee-ff"))
        assertEquals("11:22:33:44:55:66", TpmsProtocolParser.normalizeTpmsAddressOrId("112233445566"))
        assertEquals("A10F21", TpmsProtocolParser.normalizeTpmsAddressOrId(" a10f21 "))
        assertNull(TpmsProtocolParser.normalizeTpmsAddressOrId("ZZ:11"))
        assertNull(TpmsProtocolParser.normalizeTpmsAddressOrId("12"))
        assertNull(TpmsProtocolParser.normalizeTpmsAddressOrId(""))
    }

    @Test
    fun tpmsSavedSensorResolutionAndCodecRoundTrip() {
        val saved = listOf(
            SavedTpmsSensor(
                address = "AA:BB:CC:DD:EE:01",
                name = "Front Left Valve",
                sensorId = "A10F21",
                position = TirePosition.RR,
                isReceiverGatt = false,
                lastPressurePsi = 33.4,
            ),
            SavedTpmsSensor(
                address = "11:22:33:44:55:66",
                name = "ESP32 TPMS Bridge",
                position = TirePosition.FL,
                isReceiverGatt = true,
            ),
        )
        val encoded = SavedTpmsSensorsCodec.encode(saved)
        val decoded = SavedTpmsSensorsCodec.decode(encoded)
        assertEquals(2, decoded.size)
        assertEquals(TirePosition.RR, decoded[0].position)
        assertTrue(decoded[1].isReceiverGatt)

        // Match by MAC overrides heuristic position
        val byMac = TpmsProtocolParser.resolveSavedSensor(decoded, "aa-bb-cc-dd-ee-01")
        assertNotNull(byMac)
        assertEquals(TirePosition.RR, byMac!!.position)

        // Match by sensor ID fallback
        val byId = TpmsProtocolParser.resolveSavedSensor(decoded, "00:00:00:00:00:00", sensorId = "a10f21")
        assertNotNull(byId)
        assertEquals("Front Left Valve", byId!!.name)

        // Unknown sensor returns null
        assertNull(TpmsProtocolParser.resolveSavedSensor(decoded, "99:88:77:66:55:44", sensorId = "FFFFFF"))
    }

    @Test
    fun tpmsExtendedBrandsAndStepneyAliasesWork() {
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("Treel-Valve-05"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("JK-TPMS-RR"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("70mai-TPMS"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("Baseus Tire Sensor"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("Stepney-BLE"))
        assertFalse(TpmsProtocolParser.isLikelyTpmsDevice("Kitchen Timer"))

        listOf("SP", "spare", "STEPNEY", "stephany", "ST", "5", "05", "84", "trunk").forEach { alias ->
            assertEquals("Alias '$alias' must map to SPARE", TirePosition.SPARE, TpmsProtocolParser.parsePosition(alias))
        }
    }

    @Test
    fun tpmsDecodesStripped16ByteFrameAndBigEndianCloneAndSpare() {
        // 16-byte BR frame with stripped 2-byte company ID, index 0x84 (SPARE), p=248000 Pa (~35.97 PSI), t=2500 (25.0 C), batt=87
        val stripped16 = byteArrayOf(
            0x84.toByte(), 0x12, 0x34, 0x56,
            0x00, 0x00,
            0xC0.toByte(), 0xC8.toByte(), 0x03, 0x00, // 248,000 LE
            0xC4.toByte(), 0x09, 0x00, 0x00,          // 2,500 LE
            87, 0x00,
        )
        val dec16 = TpmsProtocolParser.parseManufacturerAdvertisement(stripped16, "AA:11:22:33:44:55")
        assertNotNull(dec16)
        assertEquals(TirePosition.SPARE, dec16!!.position)
        assertEquals(35.97, dec16.pressurePsi, 0.15)
        assertEquals(25.0, dec16.temperatureC, 0.1)
        assertEquals(87, dec16.batteryPct)
        assertEquals("BR-16B", dec16.decoderUsed)

        // 9-byte Big-Endian kPa*10 valve clone: pos=0x84 (SPARE), id=A1 B2 C3, p=2400 (240 kPa = 34.8 PSI), t=66 (26 C), batt=93
        val beClone = byteArrayOf(
            0x84.toByte(), 0xA1.toByte(), 0xB2.toByte(), 0xC3.toByte(),
            0x09, 0x60, // 2400 BE
            66,         // 66 - 40 = 26 C
            93,         // 93%
            0x00,
        )
        val decBe = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = beClone,
            deviceAddress = "BB:11:22:33:44:55",
            forcedProfile = TpmsDecoderProfile.SYST_BE_KPA_X10,
        )
        assertNotNull(decBe)
        assertEquals(TirePosition.SPARE, decBe!!.position)
        assertEquals(34.8, decBe.pressurePsi, 0.15)
        assertEquals(26.0, decBe.temperatureC, 0.1)
        assertEquals("BE-KPA10", decBe.decoderUsed)

        // Random MAC hashes should never auto-assign to SPARE
        for (i in 0 until 50) {
            val addr = "AA:BB:CC:DD:EE:%02X".format(i)
            val frame = byteArrayOf(0xFF.toByte(), 0x01, 0x02, 0x03, 0x09, 0x60, 65, 90, 0x00)
            val r = TpmsProtocolParser.parseManufacturerAdvertisement(frame, addr)
            assertNotNull(r)
            assertTrue("Hash fallback must stay on road wheels for $addr", r!!.position != TirePosition.SPARE)
        }
    }

    @Test
    fun tpmsCalibrationAndBackupBundleAndLegacyJsonCompatibility() {
        val rawLegacyJson = """[{"address":"AA:BB:CC:DD:EE:09","name":"Old FL","position":"FL"}]"""
        val legacyDecoded = SavedTpmsSensorsCodec.decode(rawLegacyJson)
        assertEquals(1, legacyDecoded.size)
        assertTrue(legacyDecoded[0].enabled)
        assertEquals(TpmsDecoderProfile.AUTO, legacyDecoded[0].decoderProfile)
        assertEquals(0.0, legacyDecoded[0].pressureOffsetPsi, 0.001)

        val savedSpare = SavedTpmsSensor(
            address = "AA:BB:CC:DD:EE:05",
            name = "Stepney Valve",
            sensorId = "SP0005",
            position = TirePosition.SPARE,
            decoderProfile = TpmsDecoderProfile.BR_16_18B_LE,
            pressureOffsetPsi = 1.5,
            tempOffsetC = -2.0,
            notes = "Boot under floor",
            enabled = true,
        )
        val cfg = TpmsMonitoringConfig(
            spareEnabled = true,
            spareTargetPsi = 42.0,
            isSpaceSaverSpare = false,
            maxPressureDeltaPsi = 2.5,
            maxTempDeltaC = 8.0,
            staleTimeoutSec = 90,
            lowBatteryThresholdPct = 25,
            continuousMonitorEnabled = true,
            autoIncludeAllBleSensors = true,
        )
        val backupJson = SavedTpmsSensorsCodec.encodeBackup(listOf(savedSpare), cfg)
        val restored = SavedTpmsSensorsCodec.decodeBackup(backupJson)
        assertNotNull(restored)
        assertEquals(1, restored!!.sensors.size)
        assertEquals(TirePosition.SPARE, restored.sensors[0].position)
        assertEquals(TpmsDecoderProfile.BR_16_18B_LE, restored.sensors[0].decoderProfile)
        assertEquals(1.5, restored.sensors[0].pressureOffsetPsi, 0.001)
        assertEquals(-2.0, restored.sensors[0].tempOffsetC, 0.001)
        assertEquals(42.0, restored.monitoringConfig.spareTargetPsi, 0.001)

        val rawReading = TpmsProtocolParser.parseOpenHardwareLine("""{"pos":"FL","psi":34.5,"t":30.0,"bat":85}""")!!
        val calibrated = TpmsProtocolParser.applySensorCalibration(rawReading, savedSpare, "AA:BB:CC:DD:EE:05")
        assertEquals(TirePosition.SPARE, calibrated.position)
        assertEquals(36.0, calibrated.pressurePsi, 0.01)
        assertEquals(28.0, calibrated.temperatureC, 0.01)
    }

    @Test
    fun tpmsObdDidParserSupports5WheelIncludingSpare() {
        // 10-byte BE kPa*10 reply: FL=2200, FR=2200, RL=2150, RR=2150, SPARE=2500
        val tenByteBe = "62 C0 0B 08 98 08 98 08 66 08 66 09 C4"
        val map5Be = TpmsProtocolParser.parseObdTpmsDidResponse(tenByteBe)
        assertEquals(5, map5Be.size)
        assertEquals(36.26, map5Be[TirePosition.SPARE]!!, 0.15)

        // 5-byte psi*4 reply: FL=128(32), FR=132(33), RL=124(31), RR=128(32), SPARE=160(40)
        val fiveBytePsi = "62 28 13 80 84 7C 80 A0"
        val map5Psi = TpmsProtocolParser.parseObdTpmsDidResponse(fiveBytePsi)
        assertEquals(5, map5Psi.size)
        assertEquals(40.0, map5Psi[TirePosition.SPARE]!!, 0.01)
    }
}
