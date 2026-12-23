package com.example.openobd

import com.example.openobd.domain.obd.CommandCategory
import com.example.openobd.domain.obd.CommandRiskLevel
import com.example.openobd.domain.obd.FirmwareFormat
import com.example.openobd.domain.obd.FirmwareInspector
import com.example.openobd.domain.obd.ObdCommandCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdCommandAndFlashTest {

    @Test
    fun searchesCommandsByPrefixKeywordAndCategory() {
        val exact = ObdCommandCatalog.searchCommands("010C")
        assertTrue(exact.isNotEmpty())
        assertEquals("010C", exact.first().command)

        val coolant = ObdCommandCatalog.searchCommands("coolant")
        assertTrue(coolant.any { it.command == "0105" })

        val flashOnly = ObdCommandCatalog.searchCommands("", CommandCategory.UDS_FLASH)
        assertTrue(flashOnly.any { it.command == "1002" })
        assertTrue(flashOnly.any { it.command == "2701" })
        assertTrue(flashOnly.all { it.category == CommandCategory.UDS_FLASH })
    }

    @Test
    fun classifiesCommandRiskLevelsSafely() {
        assertEquals(CommandRiskLevel.SAFE_READ, ObdCommandCatalog.classifyCommandRisk("010C"))
        assertEquals(CommandRiskLevel.SAFE_READ, ObdCommandCatalog.classifyCommandRisk("ATRV"))
        assertEquals(CommandRiskLevel.CONFIG, ObdCommandCatalog.classifyCommandRisk("ATSH7E0"))
        assertEquals(CommandRiskLevel.CONFIG, ObdCommandCatalog.classifyCommandRisk("1003"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("04"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("1101"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("1002"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("2701"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("340044"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("3601AABB"))
    }

    @Test
    fun decodesObdAndUdsResponsesIntoHelpfulHints() {
        val rpm = ObdCommandCatalog.decodeResponseAssistant("010C", "41 0C 1A F8")
        assertTrue(rpm.contains("1726"))

        val volt = ObdCommandCatalog.decodeResponseAssistant("ATRV", "13.8V")
        assertTrue(volt.contains("13.8 V"))
        assertTrue(volt.contains("Ideal"))

        val lowVolt = ObdCommandCatalog.decodeResponseAssistant("ATRV", "11.6V")
        assertTrue(lowVolt.contains("LOW VOLTAGE"))

        val nrc = ObdCommandCatalog.decodeResponseAssistant("2702", "7F 27 35")
        assertTrue(nrc.contains("0x35"))
        assertTrue(nrc.contains("Invalid Security Key"))

        val nrcCond = ObdCommandCatalog.decodeResponseAssistant("1002", "7F 10 22")
        assertTrue(nrcCond.contains("Conditions Not Correct"))

        val noData = ObdCommandCatalog.decodeResponseAssistant("22F188", "NO DATA")
        assertTrue(noData.contains("NO DATA"))

        val prog = ObdCommandCatalog.decodeResponseAssistant("1002", "50 02 00 32 01 F4")
        assertTrue(prog.contains("Programming"))
    }

    @Test
    fun inspectsFirmwareChecksumsAndDetectsFormats() {
        val raw = "37805-RBB-B010\u0000TEST".toByteArray(Charsets.US_ASCII)
        val binInfo = FirmwareInspector.inspect("tune_v2.bin", raw)
        assertEquals(FirmwareFormat.RAW_BIN, binInfo.format)
        assertEquals(raw.size.toLong(), binInfo.sizeBytes)
        assertEquals(64, binInfo.sha256Hex.length)
        assertEquals(8, binInfo.crc32Hex.length)
        assertEquals("37805-RBB-B010", binInfo.detectedCalHint)
        assertNotNull(binInfo.previewHex)

        val ihex = ":100000000102030405060708090A0B0C0D0E0F1068\n:00000001FF".toByteArray(Charsets.US_ASCII)
        assertEquals(FirmwareFormat.INTEL_HEX, FirmwareInspector.inspect("ecu.hex", ihex).format)

        val srec = "S00600004844521B\nS1130000".toByteArray(Charsets.US_ASCII)
        assertEquals(FirmwareFormat.MOTOROLA_SREC, FirmwareInspector.inspect("cal.s19", srec).format)
    }
}
