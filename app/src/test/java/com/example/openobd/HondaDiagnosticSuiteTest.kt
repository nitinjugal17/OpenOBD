package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.honda.HondaDatabaseStore
import com.example.openobd.domain.honda.HondaConverter
import com.example.openobd.domain.honda.HondaConverterState
import com.example.openobd.domain.honda.HondaDiagHDtcBit
import com.example.openobd.domain.honda.HondaDiagHDtcDecoder
import com.example.openobd.domain.honda.HondaEcuEntry
import com.example.openobd.domain.honda.HondaIdentityDecoder
import com.example.openobd.domain.honda.HondaPresets
import com.example.openobd.domain.honda.HondaRuleEvaluator
import com.example.openobd.domain.honda.HondaSignal
import com.example.openobd.domain.honda.HondaSignalDecoder
import com.example.openobd.domain.honda.HondaSignalPart
import com.example.openobd.domain.honda.HondaUdsAllowlist
import com.example.openobd.domain.honda.HondaValueConverter
import com.example.openobd.domain.honda.HondaVcan
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HondaDiagnosticSuiteTest {

    @Test
    fun vcanAddressing_matchesHonda29BitSpec() {
        assertEquals(0x18DA0EF1L, HondaVcan.txId(0x0E))
        assertEquals(0x18DAF10EL, HondaVcan.rxId(0x0E))
        assertEquals("18DA0EF1", HondaVcan.txHeaderHex(0x0E))
        assertEquals("18DAF10E", HondaVcan.rxHeaderHex(0x0E))
        assertEquals(0x18DBEFF1L, HondaVcan.FUNCTIONAL_ID)
        assertEquals(0x18DB33F1L, HondaVcan.OBD_FUNCTIONAL_ID)
    }

    @Test
    fun ruleEvaluator_handlesCommsDidFlagsAndComparisons() {
        val evBat = HondaRuleEvaluator("comms_ok & did:2003=ok")
        assertTrue(evBat.matches(true) { did -> if (did == 0x2003) byteArrayOf(0x01) else null })
        assertFalse(evBat.matches(false) { byteArrayOf(0x01) })
        assertFalse(evBat.matches(true) { null })

        val aima2 = HondaRuleEvaluator(
            "comms_ok & did:2003=noreply & did:2801=ok & l_8 == 4",
        )
        assertTrue(aima2.matches(true) { did -> if (did == 0x2801) byteArrayOf(0x00, 0x00, 0x00, 0x04) else null })
        assertFalse(aima2.matches(true) { did -> if (did == 0x2801) byteArrayOf(0x00, 0x00, 0x00, 0x05) else null })

        // Flag bit 0x400000 reads only the first byte instead of 4-byte word.
        val flagged = HondaRuleEvaluator("did:2001=ok(flag=0x400000) & l_8 == 9")
        assertTrue(flagged.flagged())
        assertTrue(flagged.matches(true) { byteArrayOf(0x09, 0xAA.toByte(), 0xBB.toByte()) })
        assertFalse(HondaRuleEvaluator("comms_failed").matches(true) { byteArrayOf(0x01) })
    }

    @Test
    fun valueConverter_supportsAllHdsEquationsAndStates() {
        val eq0 = HondaConverter(1, 0, "lin", "V", listOf(0.5, -1.0), emptyList(), emptyList())
        assertEquals(4.0, HondaValueConverter.convert(eq0, listOf(10.0))!!, 1e-6)

        val eq1 = HondaConverter(2, 1, "recip", "ms", listOf(1.0, 0.0, 1863.7), emptyList(), emptyList())
        assertEquals(186.37, HondaValueConverter.convert(eq1, listOf(10.0))!!, 1e-4)
        assertNull(HondaValueConverter.convert(eq1, listOf(0.0)))

        val eq2 = HondaConverter(3, 2, "diff", "kPa", listOf(1.0, -1.0, 5.0), emptyList(), emptyList())
        assertEquals(8.0, HondaValueConverter.convert(eq2, listOf(10.0, 7.0))!!, 1e-6)

        // Step-aware piecewise map interpolation (equation -1)
        val mapConv = HondaConverter(
            4, -1, "map", "deg", emptyList(),
            listOf(0.0 to -3.0, 2.0 to 1.0, 2.0 to 5.0, 4.0 to 9.0),
            emptyList(),
        )
        assertEquals(-1.0, HondaValueConverter.convert(mapConv, listOf(1.0))!!, 1e-6)
        assertEquals(5.0, HondaValueConverter.convert(mapConv, listOf(2.0))!!, 1e-6)
        assertEquals(9.0, HondaValueConverter.convert(mapConv, listOf(4.0))!!, 1e-6)
        assertEquals(0.0, HondaValueConverter.convert(mapConv, listOf(5.0))!!, 1e-6)

        // Equation 3 (HcbConversion) intentionally returns null.
        val eq3 = HondaConverter(5, 3, "Hcb", "", emptyList(), emptyList(), emptyList())
        assertNull(HondaValueConverter.convert(eq3, listOf(1.0)))

        val stateConv = HondaConverter(
            6, 0, "sw", "", emptyList(), emptyList(),
            listOf(HondaConverterState(0.0, 0.0, "OFF", 0), HondaConverterState(1.0, 1.0, "ON", 1)),
        )
        assertEquals("ON", HondaValueConverter.stateText(stateConv, 1.0))
        assertNull(HondaValueConverter.stateText(stateConv, 2.0))
    }

    @Test
    fun signalDecoder_extractsBitfieldsAndMultiPartBigValues() {
        val conv = HondaConverter(10, 0, "scale", "%", listOf(0.5, 0.0), emptyList(), emptyList())
        val sig = HondaSignal(
            system = "CANFI",
            did = 0x2610,
            id = 1,
            symbol = "ABSTH",
            description = "TP Sensor",
            unit = "%",
            parts = listOf(HondaSignalPart(offset = 1, mask = 0x0FL), HondaSignalPart(offset = 2, mask = 0xF0L)),
            converters = listOf(conv),
        )
        // Byte1 low nibble = 0x0A, Byte2 high nibble = 0x50 -> shifted 0x05 -> combined 0xA5 = 165 -> 82.5 %
        val reading = HondaSignalDecoder.decode(sig, byteArrayOf(0x00, 0xFA.toByte(), 0x5F))
        assertEquals("165", reading.rawText)
        assertEquals(82.5, reading.value!!, 1e-6)
        assertEquals("82.5 %", reading.display())

        val shortReading = HondaSignalDecoder.decode(sig, byteArrayOf(0x00))
        assertTrue(shortReading.error.contains("too short"))
    }

    @Test
    fun identityDecoder_distinguishesVinJdmChassisPartNumberAndWildcards() {
        val jdmBytes = HondaSignalDecoder.parseHexBytes(HondaPresets.JDM_F190_SAMPLE_HEX)
        assertNull(HondaIdentityDecoder.vinOf(jdmBytes))
        assertEquals("GK3-1234567", HondaIdentityDecoder.chassisOf(jdmBytes))

        val vinBytes = HondaSignalDecoder.parseHexBytes(HondaPresets.US_VIN_F190_SAMPLE_HEX)
        assertEquals("1HGCR2F3XFA000000", HondaIdentityDecoder.vinOf(vinBytes))
        assertNull(HondaIdentityDecoder.chassisOf(vinBytes))

        assertEquals("78100-T2F-A71 0M1", HondaIdentityDecoder.hondaPartNumber("78100T2FA710M1"))
        assertEquals("37820-RAA-A51", HondaIdentityDecoder.hondaPartNumber("37820RAAA51"))

        val ecus = listOf(
            HondaEcuEntry("CANFI", "**********", "ALL cars"), // 100% wildcards -> rejected
            HondaEcuEntry("CANFI", "37805*****", "Generic PCM"), // 50% wildcards -> rejected
            HondaEcuEntry("CANFI", "378055****", "Accord K24W1 PCM"), // 40% wildcards -> accepted
            HondaEcuEntry("CANFI", "378055A2**", "Accord 2015 CVT PCM"), // 20% wildcards -> wins
        )
        assertEquals("Accord 2015 CVT PCM", HondaIdentityDecoder.matchEcuEntry(ecus, "378055A2A5")?.name)
    }

    @Test
    fun diaghDecoder_separatesSingleBitMultiBitAndUnread() {
        val map = listOf(
            HondaDiagHDtcBit(11, 1, "11-1", 0, 0x01),
            HondaDiagHDtcBit(12, 1, "12-1", 0, 0x02),
            HondaDiagHDtcBit(13, 1, "13-1", 0, 0x06), // multi-bit -> uncertain
            HondaDiagHDtcBit(21, 1, "21-1", 1, 0x01), // addr 1 unread
        )
        val decoded = HondaDiagHDtcDecoder.decode(map, HondaDiagHDtcDecoder.parseAddressBytes("0:02"))
        assertEquals(listOf("12-1"), decoded.present.map { it.codeLabel })
        assertEquals(listOf("13-1"), decoded.uncertain.map { it.codeLabel })
        assertEquals(setOf(1), decoded.unreadAddresses)
    }

    @Test
    fun udsAllowlist_blocksUnsafeServicesAndParsesDtcs() {
        assertTrue(HondaUdsAllowlist.check(byteArrayOf(0x10, 0x01)).allowed)
        assertTrue(HondaUdsAllowlist.check(byteArrayOf(0x10, 0x03)).allowed)
        assertFalse(HondaUdsAllowlist.check(byteArrayOf(0x10, 0x02)).allowed) // programming forbidden
        assertTrue(HondaUdsAllowlist.check(byteArrayOf(0x22, 0xF1.toByte(), 0x90.toByte())).allowed)
        assertTrue(HondaUdsAllowlist.check(byteArrayOf(0x19, 0x02, 0xFF.toByte())).allowed)
        assertTrue(HondaUdsAllowlist.check(byteArrayOf(0x3E, 0x00)).allowed)

        assertFalse(HondaUdsAllowlist.check(byteArrayOf(0x27, 0x01)).allowed)
        assertFalse(HondaUdsAllowlist.check(byteArrayOf(0x2E, 0xF1.toByte(), 0x90.toByte())).allowed)
        assertFalse(HondaUdsAllowlist.check(byteArrayOf(0x2F, 0x10, 0x00, 0x03)).allowed)
        assertFalse(HondaUdsAllowlist.check(byteArrayOf(0x31, 0x01, 0x0F, 0x02)).allowed)
        assertFalse(HondaUdsAllowlist.check(HondaUdsAllowlist.CLEAR_ALL_REQUEST, allowClear = false).allowed)
        assertFalse(HondaUdsAllowlist.check(HondaUdsAllowlist.CLEAR_ALL_REQUEST, allowClear = true, functional = true).allowed)
        assertTrue(HondaUdsAllowlist.check(HondaUdsAllowlist.CLEAR_ALL_REQUEST, allowClear = true, functional = false).allowed)

        val records = HondaUdsAllowlist.parseDtcRecords(byteArrayOf(0x04, 0x20, 0x00, 0x88.toByte(), 0x41, 0x00, 0x13, 0x04))
        assertEquals(2, records.size)
        assertEquals("P0420", records[0].code)
        assertEquals("confirmed", records[0].kind())
        assertEquals("C0100", records[1].code)
        assertEquals("pending", records[1].kind())
        assertEquals("securityAccessDenied", HondaUdsAllowlist.nrcName(0x33))
    }

    @Test
    fun bundledDatabase_extractsAndServesRealHdsQueries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = HondaDatabaseStore(context)
        try {
            val stats = store.stats()
            assertEquals(182, stats.systems)
            assertEquals(36_000, stats.dtcs)
            assertEquals(25_833, stats.signals)
            assertEquals(35_397, stats.helpEntries)
            assertEquals(9_373, stats.signalHelpEntries)
            assertEquals(16_031, stats.ecuPatterns)
            assertEquals(1_984, stats.diaghBits)
            assertEquals(118, stats.canRules)
            assertTrue(stats.source.contains("HDS 3.105.12"))

            val p0420 = store.lookupDtc("P0420", system = "CANFI")
            assertTrue(p0420.isNotEmpty())
            assertEquals("CANFI", p0420.first().system)
            assertTrue(p0420.first().description.contains("CATALYST", ignoreCase = true))
            assertTrue(p0420.first().helpText.contains("P0420"))

            val p0171Search = store.searchDtcs("P0171")
            assertTrue(p0171Search.isNotEmpty())
            assertEquals("CANFI", p0171Search.first().system)
            assertFalse(p0171Search.first().description.startsWith("Do not diagnose", ignoreCase = true))

            val ecuMatch = store.matchEcu("CANFI", HondaPresets.ECU_ID_SAMPLE)
            assertNotNull(ecuMatch)
            assertEquals("RNF-U710", ecuMatch!!.name)

            val signals = store.signalsForDid("CANFI", 0x2610)
            assertTrue(signals.isNotEmpty())
            val absth = signals.firstOrNull { it.symbol == "ABSTH" }
            assertNotNull(absth)
            val sampleBytes = HondaSignalDecoder.parseHexBytes(HondaPresets.SIGNAL_SAMPLES.first().sampleHex)
            val decoded = HondaSignalDecoder.decode(absth!!, sampleBytes)
            assertEquals("", decoded.error)
            assertNotNull(decoded.value)

            val help = store.signalHelp("CANFI", "ABSTH")
            assertNotNull(help)
            assertTrue(help!!.body.contains("Throttle", ignoreCase = true))

            val diagh = store.diaghDtcMap("ABSNK12")
            assertTrue(diagh.isNotEmpty())
            val diaghDecoded = HondaDiagHDtcDecoder.decode(diagh, mapOf(0 to 0x07))
            assertTrue(diaghDecoded.present.isNotEmpty())

        val canRules = store.canRules()
        assertTrue(canRules.containsKey(1))

        // Regression: LIKE wildcard escaping ('_' must match literal underscore, not any char)
        val meterSystems = store.systems(query = "CAN_METER")
        assertEquals(listOf("CAN_METER"), meterSystems.map { it.name })

        // Regression: 'Has Help' must exclude orphan help_key entries missing from help table
        val withHelp = store.searchDtcs(query = "", onlyWithHelp = true, limit = 30)
        assertTrue(withHelp.isNotEmpty())
        assertTrue(withHelp.all { it.helpText.isNotBlank() })

        // Regression: searchSignals must NOT truncate wide 62-part signals like IBATMONOUT
        val ibat = store.searchSignals(system = "CANFI", query = "IBATMONOUT", limit = 10)
        assertEquals(3, ibat.size)
        assertEquals(62, ibat.first { it.symbol == "IBATMONOUT" }.parts.size)

        // Verify P0171 CANFI has duplicate logical keys in source DB (handled safely by itemsIndexed in UI)
        val p0171Canfi = store.searchDtcs(query = "P0171", systemFilter = "CANFI", hideTemporary = true, limit = 20)
        assertTrue(p0171Canfi.size >= 2)
        } finally {
            store.close()
        }
    }

    @Test
    fun vcanIsoTp29BitParser_reassemblesFlattenedMultiFrameAndRejectsFalsePositives() {
        // False-positive regression: CAN header containing '7E' or error banner must NOT match TesterPresent
        assertFalse(HondaVcan.isTesterPresentResponse("18DAF17E NO DATA"))
        assertFalse(HondaVcan.isTesterPresentResponse("UNABLE TO CONNECT"))
        assertTrue(HondaVcan.isTesterPresentResponse("18DAF10E027E00"))
        assertTrue(HondaVcan.isTesterPresentResponse("18DAF10E037F3E12"))
        assertEquals(listOf(0x0E, 0x18), HondaVcan.extractRespondingAddresses("18DAF10E027E00 18DAF118027E00 18DAF10E027E00"))

        // Multi-frame 22 F1 90 flattened onto one line (as Elm327ProtocolEngine.onChunkReceived emits)
        val mfVin = "18DAF10E101462F190314847 18DAF10E2143523246335846 18DAF10E2241303030303030"
        val vinPayload = HondaVcan.extractIsoTp29BitPayload(mfVin, "62F190", sourceAddress = 0x0E)
        assertNotNull(vinPayload)
        assertEquals("1HGCR2F3XFA000000", HondaIdentityDecoder.vinOf(vinPayload!!))

        // Single-frame 19 02 FF reply with trailing padding
        val sfDtc = "18DAF10E075902FF0420008800"
        val dtcPayload = HondaVcan.extractIsoTp29BitPayload(sfDtc, "5902", sourceAddress = 0x0E)
        assertNotNull(dtcPayload)
        assertEquals(5, dtcPayload!!.size) // availability + 1 DTC record (padding stripped)
        val dtcs = HondaUdsAllowlist.parseDtcRecords(dtcPayload.copyOfRange(1, dtcPayload.size))
        assertEquals("P0420", dtcs.single().code)
        assertEquals("confirmed", dtcs.single().kind())

        // Negative response rejected
        assertNull(HondaVcan.extractIsoTp29BitPayload("18DAF10E037F2231", "62F190", sourceAddress = 0x0E))
    }
}
