package com.example.openobd

import com.example.openobd.domain.obd.DtcCategory
import com.example.openobd.domain.obd.DtcDatabase
import com.example.openobd.domain.obd.DtcDecoder
import com.example.openobd.domain.obd.DtcManufacturer
import com.example.openobd.domain.obd.DtcScope
import com.example.openobd.domain.obd.DtcSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DtcDatabaseTest {

    @Test
    fun catalogStatsCoverGenericAndManufacturerCodes() {
        val stats = DtcDatabase.stats
        assertTrue("Expected at least 100 total codes, got ${stats.totalEntries}", stats.totalEntries >= 100)
        assertTrue("Expected at least 70 generic codes, got ${stats.genericCount}", stats.genericCount >= 70)
        assertTrue("Expected at least 40 OEM codes, got ${stats.manufacturerCount}", stats.manufacturerCount >= 40)
        assertTrue("Expected at least 10 OEM makes, got ${stats.manufacturersCovered}", stats.manufacturersCovered >= 10)
    }

    @Test
    fun exactAndNormalizedSearchWorksForGenericAndOem() {
        val p0171 = DtcDatabase.lookupExact("p0171")
        assertEquals(1, p0171.size)
        assertEquals(DtcScope.GENERIC, p0171.first().scope)
        assertEquals("System Too Lean (Bank 1)", p0171.first().title)

        // Numeric-only search without leading 'P'
        val byDigits = DtcDatabase.search(query = "0420")
        assertTrue(byDigits.isNotEmpty())
        assertEquals("P0420", byDigits.first().code)

        // Same OEM code shared by multiple makes (P1326 exists for VW/Audi and Hyundai/Kia)
        val p1326All = DtcDatabase.lookupExact("P1326")
        assertTrue(p1326All.size >= 2)
        val p1326Hyundai = DtcDatabase.lookupExact("P1326", DtcManufacturer.HYUNDAI_KIA)
        assertEquals(1, p1326Hyundai.size)
        assertEquals(DtcManufacturer.HYUNDAI_KIA, p1326Hyundai.first().manufacturer)
        assertEquals(DtcSeverity.CRITICAL, p1326Hyundai.first().severity)
    }

    @Test
    fun keywordAndMultiTokenSearchAndFiltersWork() {
        val vtecHits = DtcDatabase.search(query = "VTEC")
        assertTrue(vtecHits.any { it.code == "P1259" && it.manufacturer == DtcManufacturer.HONDA_ACURA })

        val vanosHits = DtcDatabase.search(query = "VANOS")
        assertTrue(vanosHits.any { it.code == "P1519" && it.manufacturer == DtcManufacturer.BMW_MINI })

        val multiToken = DtcDatabase.search(query = "toyota cam")
        assertTrue(multiToken.any { it.manufacturer == DtcManufacturer.TOYOTA_LEXUS })

        val oemOnly = DtcDatabase.search(scopeFilter = DtcScope.MANUFACTURER)
        assertTrue(oemOnly.isNotEmpty())
        assertTrue(oemOnly.all { it.scope == DtcScope.MANUFACTURER })

        val powertrainOnly = DtcDatabase.search(categoryFilter = DtcCategory.POWERTRAIN)
        assertTrue(powertrainOnly.all { it.category == DtcCategory.POWERTRAIN })

        val savedFilter = DtcDatabase.search(onlyCodes = setOf("P0300", "P1259"))
        assertEquals(setOf("P0300", "P1259"), savedFilter.map { it.code }.toSet())
    }

    @Test
    fun structureDecoderBreaksDownUncataloguedSaeJ2012Codes() {
        val oem = DtcDatabase.decodeStructure("p14a3")
        assertNotNull(oem)
        assertEquals("P14A3", oem!!.normalizedCode)
        assertEquals(DtcScope.MANUFACTURER, oem.scope)
        assertEquals('P', oem.categoryChar)
        assertEquals('4', oem.subsystemChar)
        assertEquals("A3", oem.faultIndexHex)

        val generic = DtcDatabase.decodeStructure("P0789")
        assertNotNull(generic)
        assertEquals(DtcScope.GENERIC, generic!!.scope)
        assertTrue(generic.subsystemLabel.contains("Transmission"))

        val network = DtcDatabase.decodeStructure("U0401")
        assertNotNull(network)
        assertEquals('U', network!!.categoryChar)

        assertNull(DtcDatabase.decodeStructure("INVALID"))
        assertNull(DtcDatabase.decodeStructure("P9999"))
    }

    @Test
    fun dtcDecoderLookupUsesDatabaseAndStructureFallback() {
        val (sys, desc) = DtcDecoder.lookup("P1259")
        assertEquals("Variable Valve Timing", sys)
        assertTrue(desc.contains("VTEC"))
        assertTrue(desc.contains("Honda"))

        val (unkSys, unkDesc) = DtcDecoder.lookup("P17F2")
        assertTrue(unkSys.contains("Transmission"))
        assertTrue(unkDesc.contains("OEM-specific"))
    }

    @Test
    fun shareTextAndAiPromptIncludeKeyDetails() {
        val entry = DtcDatabase.lookupBest("P0171")!!
        val share = entry.buildShareText()
        assertTrue(share.contains("[P0171]"))
        assertTrue(share.contains("Common Causes:"))
        assertTrue(share.contains("Diagnostic Steps:"))

        val aiPrompt = entry.buildAiPrompt()
        assertTrue(aiPrompt.contains("P0171"))
        assertTrue(aiPrompt.contains("System Too Lean"))
    }
}
