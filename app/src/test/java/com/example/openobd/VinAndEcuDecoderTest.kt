package com.example.openobd

import com.example.openobd.domain.obd.ElmProtocolOption
import com.example.openobd.domain.obd.VinAndEcuDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VinAndEcuDecoderTest {

    @Test
    fun decodesMultiFrameCanVinWithValidCheckDigit() {
        // 1HGCM82633A004352 (2003 Honda Accord, North America, valid ISO 3779 check digit '3')
        val canFrame = "014\r0: 49 02 01 31 48 47\r1: 43 4D 38 32 36 33 33\r2: 41 30 30 34 33 35 32"
        val info = VinAndEcuDecoder.decodeVinResponse(canFrame)

        assertNotNull(info)
        info!!
        assertEquals("1HGCM82633A004352", info.vin)
        assertEquals("1HG", info.wmi)
        assertEquals("Honda", info.manufacturer)
        assertEquals("North America", info.region)
        assertEquals("2003", info.modelYear)
        assertEquals("A", info.plantCode)
        assertEquals("004352", info.serialNumber)
        assertEquals(true, info.checkDigitValid)
    }

    @Test
    fun detectsInvalidVinCheckDigit() {
        // Flip check digit position 8 from '3' to '4'
        val info = VinAndEcuDecoder.decodeVinString("1HGCM82643A004352")
        assertNotNull(info)
        assertEquals(false, info!!.checkDigitValid)
    }

    @Test
    fun decodesGlobalWmiManufacturersAndYears() {
        val toyota = VinAndEcuDecoder.decodeVinString("JTDKN3DU0F0123456")
        assertNotNull(toyota)
        assertEquals("Toyota", toyota!!.manufacturer)
        assertEquals("Asia", toyota.region)
        assertEquals("2015", toyota.modelYear)

        val bmw = VinAndEcuDecoder.decodeVinString("WBA8E9G50HNU12345")
        assertNotNull(bmw)
        assertEquals("BMW", bmw!!.manufacturer)
        assertEquals("Europe", bmw.region)
        assertEquals("2017", bmw.modelYear)
    }

    @Test
    fun returnsNullOnNoDataVinResponse() {
        assertNull(VinAndEcuDecoder.decodeVinResponse("NO DATA"))
        assertNull(VinAndEcuDecoder.decodeVinResponse("UNABLE TO CONNECT"))
    }

    @Test
    fun decodesMode09CalIdCvnAndEcuName() {
        // "37805-RBB-A560" in hex
        val calHex = "37805-RBB-A560".map { "%02X".format(it.code) }.joinToString(" ")
        val calId = VinAndEcuDecoder.decodeMode09Ascii("49 04 01 $calHex", pidHex = "04")
        assertEquals("37805-RBB-A560", calId)

        val cvn = VinAndEcuDecoder.decodeMode09Cvn("49 06 01 A1 B2 C3 D4")
        assertEquals("A1B2C3D4", cvn)

        // "ECM-EngineCtrl" in hex
        val nameHex = "ECM-EngineCtrl".map { "%02X".format(it.code) }.joinToString(" ")
        val ecuName = VinAndEcuDecoder.decodeMode09Ascii("49 0A 01 $nameHex", pidHex = "0A")
        assertEquals("ECM-EngineCtrl", ecuName)
    }

    @Test
    fun decodesMode09SupportedPidBitmap() {
        val pids = VinAndEcuDecoder.parseSupportedMode09Pids("49 00 55 40 00 00")
        assertTrue(pids.contains(2)) // VIN
        assertTrue(pids.contains(4)) // Cal ID
        assertTrue(pids.contains(6)) // CVN
        assertTrue(pids.contains(8)) // IPT
        assertTrue(pids.contains(10)) // ECU Name
    }

    @Test
    fun decodesMilAndReadinessPreAndPostClear() {
        // MIL ON + 2 DTCs (0x82), spark continuous all supported & complete (0x07),
        // non-continuous supported: Cat, EVAP, O2, O2 Htr, EGR (0xE5), all complete (0x00)
        val dirty = VinAndEcuDecoder.decodeMilAndReadiness("41 01 82 07 E5 00")
        assertNotNull(dirty)
        dirty!!
        assertTrue(dirty.milOn)
        assertEquals(2, dirty.storedDtcCount)
        assertFalse(dirty.compressionIgnition)
        assertEquals(8, dirty.supportedCount)
        assertEquals(8, dirty.completeCount)
        assertTrue(dirty.allReady)

        // After Mode 04 clear: MIL OFF, 0 DTCs (0x00), Cat + EVAP + O2 incomplete (0x25)
        val postClear = VinAndEcuDecoder.decodeMilAndReadiness("41 01 00 07 E5 25")
        assertNotNull(postClear)
        postClear!!
        assertFalse(postClear.milOn)
        assertEquals(0, postClear.storedDtcCount)
        assertEquals(8, postClear.supportedCount)
        assertEquals(5, postClear.completeCount)
        assertFalse(postClear.allReady)
    }

    @Test
    fun decodesObdStandardFuelTypeAndFreezeFrameDtc() {
        assertEquals("OBD-II (CARB)", VinAndEcuDecoder.decodeObdStandard("41 1C 01"))
        assertEquals("EOBD (Europe)", VinAndEcuDecoder.decodeObdStandard("41 1C 06"))
        assertEquals("Gasoline", VinAndEcuDecoder.decodeFuelType("41 51 01"))
        assertEquals("Diesel", VinAndEcuDecoder.decodeFuelType("41 51 04"))
        assertEquals("P0171", VinAndEcuDecoder.decodeFreezeFrameDtc("42 02 01 71"))
        assertNull(VinAndEcuDecoder.decodeFreezeFrameDtc("42 02 00 00"))
    }

    @Test
    fun parsesCanModulesInSpacedAndCompactAts0Frames() {
        val compact = "7E8064100BE3FA813\r7E906410098180001"
        val modules = VinAndEcuDecoder.parseDetectedCanModules(compact)
        assertEquals(2, modules.size)
        assertTrue(modules.any { it.startsWith("7E8") && it.contains("Engine ECM") })
        assertTrue(modules.any { it.startsWith("7E9") && it.contains("Transmission TCM") })
    }

    @Test
    fun mapsAtdpnCodesToUniversalElmProtocols() {
        assertEquals(ElmProtocolOption.AUTO, ElmProtocolOption.fromAtdpn("0"))
        assertEquals(ElmProtocolOption.CAN_11_500, ElmProtocolOption.fromAtdpn("A6"))
        assertEquals(ElmProtocolOption.CAN_29_500, ElmProtocolOption.fromAtdpn("7"))
        assertEquals(ElmProtocolOption.ISO_9141, ElmProtocolOption.fromAtdpn("3"))
        assertEquals(ElmProtocolOption.KWP_FAST, ElmProtocolOption.fromAtdpn("A5"))
        assertEquals(ElmProtocolOption.AUTO, ElmProtocolOption.fromAtdpn("UNKNOWN"))
    }
}
