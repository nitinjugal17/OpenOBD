package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.obd.CaringCaribouScriptBuilder
import com.example.openobd.domain.obd.EcuScanProfile
import com.example.openobd.domain.opendbc.OpendbcParser
import com.example.openobd.domain.pro.CanSignalDomain
import com.example.openobd.domain.pro.CanSignalDomainClassifier
import com.example.openobd.domain.pro.OpendbcPlatformGuide
import com.example.openobd.domain.pro.SlcanAndCandumpParser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PassiveCanAndBrandUdsTest {

    @Test
    fun slcanAndCandumpParser_parsesTkd01Slcan_socketCan_andElmLines() {
        val raw = """
            # TKD01 / Kali Linux mixed capture
            t17C80102030405060708
            T18DAF11081122334455667788
            (1735120000.125000) can0 14A#AABBCCDDEEFF0011
            can0  158   [8]  01 02 03 04 05 06 07 08
            7E804410C1AF8000000
            invalid garbage line
        """.trimIndent()

        val summary = SlcanAndCandumpParser.importLogText(raw)
        assertEquals(5, summary.frames.size)
        assertEquals(2, summary.slcanCount)
        assertEquals(2, summary.candumpCount)
        assertEquals(1, summary.elmCount)
        assertTrue(summary.frames[0].arbId == "17C" && !summary.frames[0].isExtended)
        assertTrue(summary.frames[1].arbId == "18DAF110" && summary.frames[1].isExtended)
        assertEquals("14A", summary.frames[2].arbId)
        assertEquals("158", summary.frames[3].arbId)
        assertEquals("7E8", summary.frames[4].arbId)
    }

    @Test
    fun opendbcPassiveSample_decodesSteeringWheelSpeedRadarAndBodySignals() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = OpendbcRepository(ctx)
        val dbc = repo.loadDbc("honda_civic_touring_2016_can_generated")
        assertNotNull("Expected bundled Honda Civic DBC", dbc)
        val loaded = dbc ?: return@runTest

        val sampleLog = SlcanAndCandumpParser.buildSampleCandumpForDbc(loaded, maxMessages = 10)
        val summary = SlcanAndCandumpParser.importLogText(sampleLog, loaded)
        assertTrue("Expected decoded passive frames", summary.decodedCount >= 4)
        assertTrue("Expected domain classification across signals", summary.domainCounts.size >= 3)

        // Verify direct decoding works without any diagnostic TX requests
        val first = summary.frames.first()
        assertNotNull(OpendbcParser.decodeFrame(loaded, first.arbId, first.dataHex))
        assertEquals(CanSignalDomain.STEERING, CanSignalDomainClassifier.classifyMessage("STEERING_SENSORS", listOf("STEER_ANGLE")))
        assertEquals(CanSignalDomain.WHEEL_SPEED, CanSignalDomainClassifier.classifyMessage("WHEEL_SPEEDS", listOf("WHEEL_SPEED_FL")))
        assertEquals(CanSignalDomain.RADAR_ADAS, CanSignalDomainClassifier.classifyMessage("RADAR_TARGET", listOf("LONG_DIST")))
        assertEquals(CanSignalDomain.BODY_DOORS, CanSignalDomainClassifier.classifyMessage("SCM_BUTTONS", listOf("DOOR_OPEN")))
    }

    @Test
    fun brandUdsProfiles_includeExactMarutiSuzukiAndHyundaiAddresses() {
        val suzuki = EcuScanProfile.suggestForVehicle("Maruti Suzuki Swift")
        assertEquals(EcuScanProfile.MARUTI_SUZUKI_INDIA, suzuki)
        val suzukiHeaders = suzuki.modules.map { it.txHeader }.toSet()
        assertTrue(suzukiHeaders.containsAll(setOf("7E0", "760", "720", "7A0")))

        val hyundai = EcuScanProfile.suggestForVehicle("Hyundai Creta")
        assertEquals(EcuScanProfile.HYUNDAI_KIA_UDS, hyundai)
        val hyundaiHeaders = hyundai.modules.map { it.txHeader }.toSet()
        assertTrue(hyundaiHeaders.containsAll(setOf("7E0", "760", "720", "7A0", "7D1", "7D4")))

        val mahindra = EcuScanProfile.suggestForVehicle("Mahindra XUV700")
        assertEquals(EcuScanProfile.MAHINDRA_TATA_INDIA, mahindra)
        assertTrue(mahindra.modules.map { it.txHeader }.containsAll(setOf("7E0", "760", "720", "7A0")))
    }

    @Test
    fun caringCaribouScript_isStrictlyReadOnlyAndCoversStandardUdsModules() {
        val script = CaringCaribouScriptBuilder.buildReadOnlyScript(EcuScanProfile.MARUTI_SUZUKI_INDIA)
        assertTrue(script.contains("slcand"))
        assertTrue(script.contains("candump -L"))
        assertTrue(script.contains("uds discovery"))
        assertTrue(script.contains("0x7E0 0x7E8"))
        assertTrue(script.contains("0x760 0x768"))
        assertTrue(script.contains("0x720 0x728"))
        assertTrue(script.contains("0x7A0 0x7A8"))
        // Safety invariants: zero write / unlock / fuzz commands!
        assertFalse(script.contains("security_access"))
        assertFalse(script.contains("fuzzer"))
        assertFalse(script.contains("write_data"))
        assertFalse(script.contains("0x2E"))
        assertFalse(script.contains("0x34"))
    }

    @Test
    fun tkd01Guide_usesListenOnlyAndReportsHonestOpendbcCoverage() {
        assertTrue(OpendbcPlatformGuide.TKD01_SLCAN_LISTEN_ONLY_COMMANDS.contains("L\r"))
        assertTrue(OpendbcPlatformGuide.ELM327_SILENT_MONITOR_CMDS.contains("ATCSM0"))
        assertTrue(OpendbcPlatformGuide.COVERAGE.any { it.platform.contains("Honda") && it.bundledCount == 15 })
        assertTrue(OpendbcPlatformGuide.COVERAGE.any { it.platform.contains("Suzuki") && it.bundledCount == 0 })
        assertTrue(OpendbcPlatformGuide.COVERAGE.any { it.platform.contains("Mahindra") && it.bundledCount == 0 })
    }

    @Test
    fun caruspex_resolvesMarutiSuzukiToSuzukiGenerationsAndEcus() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = CaruspexRepository.create(ctx)
        val gens = repo.searchGenerations("Maruti Suzuki Swift", limit = 5)
        assertTrue("Expected Maruti Suzuki to resolve to Suzuki generations, got empty", gens.isNotEmpty())
        val ecus = repo.loadEcusForBrand("Maruti Suzuki")
        assertTrue("Expected Maruti Suzuki to resolve to Suzuki ECUs", ecus.isNotEmpty())
        val recalls = repo.loadRecallsForBrand("Maruti Suzuki", limit = 5)
        assertTrue("Expected Maruti Suzuki recalls to resolve cleanly via Suzuki alias", recalls.isNotEmpty())
    }

    @Test
    fun canParser_rejectsOutOfRangeIdsAndArbitraryEnglishProse() {
        assertEquals(0, SlcanAndCandumpParser.importLogText("TFFFFFFFF80102030405060708").frames.size)
        assertEquals(0, SlcanAndCandumpParser.importLogText("can0 999#AABBCCDD").frames.size)
        assertEquals(0, SlcanAndCandumpParser.importLogText("bad header data received").frames.size)
        assertEquals(0, SlcanAndCandumpParser.importLogText("invalid garbage line").frames.size)
        assertEquals(1, SlcanAndCandumpParser.importLogText("t7FF0").frames.size) // Valid DLC=0 max std ID
    }
}
