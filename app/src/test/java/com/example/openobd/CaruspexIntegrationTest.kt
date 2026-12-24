package com.example.openobd

import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge
import com.example.openobd.domain.caruspex.TorqueExpressionEvaluator
import com.example.openobd.domain.caruspex.TriageBucket
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obdb.ObdbCatalogEntry
import com.example.openobd.domain.opendbc.DbcIndexEntry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class CaruspexIntegrationTest {

    private fun assetDir(): File {
        val local = File("src/main/assets/caruspex")
        if (local.exists()) return local
        return File("app/src/main/assets/caruspex")
    }

    @Test
    fun torqueEvaluator_exactMathAndAll454BundledEquations() = runTest {
        val sample = ByteArray(64) { i -> ((i * 17 + 0x13) and 0xFF).toByte() }
        // Exact math checks
        val bytes = byteArrayOf(0x01, 0x90.toByte(), 0xFF.toByte(), 0xEC.toByte(), 0x00, 0x60)
        assertEquals(400.0, TorqueExpressionEvaluator.evaluate("INT16(A:B)", bytes).getOrThrow(), 1e-6)
        assertEquals(-20.0, TorqueExpressionEvaluator.evaluate("SIGNED16(INT16(C:D))", bytes).getOrThrow(), 1e-6)
        assertEquals(-1.0, TorqueExpressionEvaluator.evaluate("SIGNED(C)", bytes).getOrThrow(), 1e-6)
        assertEquals(1.0, TorqueExpressionEvaluator.evaluate("{F:5}", bytes).getOrThrow(), 1e-6)
        assertEquals(1.0, TorqueExpressionEvaluator.evaluate("MAX({F:5}:{F:6})", bytes).getOrThrow(), 1e-6)
        assertEquals(0.0, TorqueExpressionEvaluator.evaluate("MIN({F:5}:{F:7})", bytes).getOrThrow(), 1e-6)
        assertEquals(400.0, TorqueExpressionEvaluator.evaluate("((A<8)+B)", bytes).getOrThrow(), 1e-6)
        assertEquals(128.0, TorqueExpressionEvaluator.evaluate("ABS([0]-129)", bytes).getOrThrow(), 1e-6)
        assertEquals(1.0, TorqueExpressionEvaluator.evaluate("INT(1.99)", bytes).getOrThrow(), 1e-6)

        val repo = CaruspexRepository.createForTesting(assetDir())
        val packs = repo.loadPidPacks()
        assertEquals(35, packs.size)
        var evaluated = 0
        for (pack in packs) {
            for (pid in pack.pids) {
                val res = TorqueExpressionEvaluator.evaluate(pid.equation, sample)
                assertTrue("Failed equation in ${pack.id}/${pid.shortName}: ${pid.equation} -> ${res.exceptionOrNull()}", res.isSuccess)
                evaluated++
            }
        }
        assertEquals(454, evaluated)
    }

    @Test
    fun repository_loadsAllBundledOfflineDatasetsCleanly() = runTest {
        val repo = CaruspexRepository.createForTesting(assetDir())
        val stats = repo.loadStats()

        assertEquals(572, stats.brands)
        assertEquals(8751, stats.generations)
        assertEquals(1279, stats.wmis)
        assertEquals(253, stats.sockets)
        assertEquals(9364, stats.genericDtcs)
        assertEquals(6757, stats.brandDtcs)
        assertEquals(16121, stats.totalDtcs)
        assertEquals(36, stats.dtcFamilies)
        assertEquals(85, stats.recallBrands)
        assertEquals("2026-12-23", stats.recallsFetchedDate)
        assertEquals(35, stats.ecuBrands)
        assertEquals(625, stats.ecuAddresses)
        assertEquals(35, stats.pidPacks)
        assertEquals(454, stats.pidCount)
        assertEquals(5086, stats.vinModelRules)
        assertEquals(759, stats.jdmFrameRules)
        assertEquals(198, stats.serviceGuides)
        assertEquals(21, stats.workshopOnlyGuides)
        assertEquals(86, stats.obdbAliases)

        // Exact per-pack license preservation from ATTRIBUTION.md
        val packsById = repo.loadPidPacks().associateBy { it.id }
        assertEquals("Apache-2.0", packsById["honda-eny1"]?.license)
        assertEquals("Apache-2.0", packsById["mazda-6e"]?.license)
        assertEquals("CC BY-SA 4.0", packsById["hyundai-ioniq-28"]?.license)
        assertEquals("CC BY 4.0", packsById["stellantis-ecmp"]?.license)
        assertEquals("MIT", packsById["tesla-model3-y"]?.license)

        // Recalls block inflation for Honda Civic
        val civicRecalls = repo.loadRecallsForBrand("Honda", modelFilter = "Civic", limit = 20)
        assertTrue("Expected Honda Civic recalls", civicRecalls.isNotEmpty())
        assertTrue(civicRecalls.first().second.url.startsWith("https://"))

        // ECU address map for Honda 29-bit
        val hondaEcus = repo.loadEcusForBrand("Honda")
        assertTrue(hondaEcus.any { it.requestHex == "18DA10F1" && it.responseHex == "18DAF110" && it.bits == 29 })

        // Service reset guides translated cleanly into English
        val guides = repo.loadServiceGuides()
        assertTrue(guides.none { g -> g.steps.any { it.contains("Zündung") || it.contains("Loslassen") } })
    }

    @Test
    fun vinDecoder_triage_andFourWayLibraryBridge() = runTest {
        val repo = CaruspexRepository.createForTesting(assetDir())

        // Standard 17-char Honda VIN
        val vinRes = repo.decodeVin("1HGCM82633A004352")
        assertTrue(vinRes.isValidFormat)
        assertEquals(true, vinRes.checkDigitValid)
        assertEquals("USA", vinRes.country)
        assertEquals(2003, vinRes.modelYear)
        assertTrue(vinRes.brands.contains("Honda", ignoreCase = true) || vinRes.manufacturer.contains("Honda", ignoreCase = true))

        // JDM chassis frame lookup
        val gk5 = repo.decodeVin("GK5-1001234")
        assertTrue(gk5.isJdmFrame)
        assertTrue(gk5.jdmMatches.any { it.brand.equals("Honda", ignoreCase = true) })

        // Active DTC triage: flashing MIL promotes misfire P0300 to STOP_NOW
        val misfire = DtcRecord(code = "P0300", mode = DtcMode.STORED_03, description = "Random Misfire", system = "Powertrain")
        val steady = repo.buildTriage(listOf(misfire), makeHint = "Honda", isMilFlashing = false)
        assertEquals(TriageBucket.WORKSHOP_SOON, steady.first().bucket)
        val flashing = repo.buildTriage(listOf(misfire), makeHint = "Honda", isMilFlashing = true)
        assertEquals(TriageBucket.STOP_NOW, flashing.first().bucket)
        assertTrue(flashing.first().promotedByWarningLight)

        // 4-way UnifiedVehicleLibraryBridge with obdb_aliases.csv expansion
        val obdb = listOf(
            ObdbCatalogEntry(repo = "Audi-A3-e-tron", make = "Audi", model = "A3 e-tron", sizeKb = 100),
            ObdbCatalogEntry(repo = "Hyundai-IONIQ-5", make = "Hyundai", model = "IONIQ 5", sizeKb = 200),
        )
        val dbcs = listOf(
            DbcIndexEntry(name = "honda_civic_touring_2016_can_generated", make = "Honda", title = "Honda Civic", msgCount = 38, sigCount = 288, valCount = 22, generated = true),
        )
        val gens = repo.loadGenerations()
        val packs = repo.loadPidPacks()
        val aliases = repo.loadObdbAliases()

        val audiMatches = UnifiedVehicleLibraryBridge.matchVehicle("Audi A3", obdb, dbcs, gens, packs, aliases)
        assertTrue(audiMatches.obdbMatches.any { it.repo == "Audi-A3-e-tron" })
        assertTrue(audiMatches.caruspexGenerations.any { it.brand == "Audi" && it.model == "A3" })

        val ioniqMatches = UnifiedVehicleLibraryBridge.matchVehicle("Hyundai Ioniq 5", obdb, dbcs, gens, packs, aliases)
        assertTrue(ioniqMatches.caruspexPidPacks.any { it.id.contains("ioniq-5") || it.id.contains("egmp") })
        assertNotNull(repo.enrichDtc("P0171", "Honda"))
        assertFalse(ioniqMatches.isHondaOrAcura)
    }
}
