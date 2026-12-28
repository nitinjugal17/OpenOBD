package com.example.openobd

import com.example.openobd.data.mechobdium.OpenMechanicObdiumRepository
import com.example.openobd.domain.mechobdium.MechObdiumDtcFilter
import com.example.openobd.domain.mechobdium.ObdiumOfflineExplainer
import com.example.openobd.domain.mechobdium.OpenMechanicObdiumSyncEngine
import com.example.openobd.domain.obd.CustomPidDefinition
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class OpenMechanicObdiumTest {

    private fun createAssetRepo(): OpenMechanicObdiumRepository {
        val candidates = listOf(
            File("src/main/assets"),
            File("app/src/main/assets"),
        )
        val root = candidates.first { it.exists() }
        return OpenMechanicObdiumRepository { path ->
            FileInputStream(File(root, path))
        }
    }

    @Test
    fun offlineBundles_loadExpectedCountsAndLookupBothSources() = runBlocking {
        val repo = createAssetRepo()
        repo.ensureLoaded()
        assertTrue(repo.isLoaded())
        val stats = repo.stats()
        assertEquals(522, stats.openMechanicDtcCount)
        assertEquals(4655, stats.obdiumDtcCount)
        assertEquals(4730, stats.unionUniqueDtcCount)
        assertEquals(127, stats.obdiumModelPidCount)
        assertEquals(165, stats.obdiumMode01PidInfoCount)
        assertEquals(1127, stats.obdiumReplayFrameCount)

        // Open-Mechanic critical fuel rail fault
        val p0087 = repo.lookupDtc("p0087")
        assertNotNull(p0087)
        assertEquals("critical", p0087?.openMechanic?.severity)
        assertEquals("fuel", p0087?.openMechanic?.category)
        assertTrue(p0087?.sources.orEmpty().contains("Open-Mechanic"))

        // OBDium-only manufacturer body code (B1200)
        val b1200 = repo.lookupDtc("B1200")
        assertNotNull(b1200)
        assertTrue(b1200?.obdiumDescription.orEmpty().isNotBlank())
        assertTrue(b1200?.sources.orEmpty().contains("OBDium"))

        // Filtered search works
        val critical = repo.searchDtcs("", MechObdiumDtcFilter.CRITICAL, limit = 100)
        assertTrue(critical.isNotEmpty())
        assertTrue(critical.all { it.severity == "critical" || it.severity == "do_not_drive" })

        val m01 = repo.lookupPidInfo("01", "0C")
        assertNotNull(m01)
        assertEquals("RPM", m01?.unit)

        // Replay fixture lookup normalizes spacing
        val replay = repo.findReplayResponse("01 4A")
        assertNotNull(replay)
        assertTrue(replay?.response.orEmpty().contains("41 4A"))
    }

    @Test
    fun offlineExplainer_decodesJ2012StructureStatusAndSeverityEscalation() {
        val p0300 = ObdiumOfflineExplainer.explainCodeStructure("P0300")
        assertNotNull(p0300)
        assertEquals("Powertrain", p0300?.system)
        assertTrue(p0300?.isGeneric == true)
        assertEquals("ignition system or misfire", p0300?.area)

        val p1326 = ObdiumOfflineExplainer.explainCodeStructure("P1326")
        assertEquals("Powertrain", p1326?.system)
        assertFalse(p1326?.isGeneric == true)

        val u0100 = ObdiumOfflineExplainer.explainCodeStructure("U0100")
        assertEquals("Network", u0100?.system)
        assertTrue(u0100?.isGeneric == true)

        assertTrue(ObdiumOfflineExplainer.statusMeaning("PERMANENT").contains("Cannot be erased"))
        assertTrue(ObdiumOfflineExplainer.statusMeaning("PENDING").contains("not confirmed"))
        assertEquals("do_not_drive", ObdiumOfflineExplainer.combineMaxSeverity(listOf("info", "warning", "do_not_drive")))
        assertEquals("critical", ObdiumOfflineExplainer.combineMaxSeverity(listOf("info", "critical", "warning")))
        assertEquals("soon", ObdiumOfflineExplainer.urgencyForSeverity("critical"))
    }

    @Test
    fun modelPids_evaluateWithTorqueEvaluatorAndMergeWithoutDuplicates() = runBlocking {
        val repo = createAssetRepo()
        repo.ensureLoaded()
        val coolant = repo.getAllModelPids().first { it.pid == "221101" }
        val tempC = repo.evaluateModelPidHex(coolant.equation, "82").getOrThrow() // 130 - 40 = 90
        assertEquals(90.0, tempC, 0.01)

        val maf = repo.getAllModelPids().first { it.pid == "221105" }
        val mafGs = repo.evaluateModelPidHex(maf.equation, "0B B8").getOrThrow() // 3000 / 100 = 30.0
        assertEquals(30.0, mafGs, 0.01)

        val existing = listOf(
            CustomPidDefinition(
                id = 1L,
                name = "Existing Coolant",
                commandHex = "221101",
                headerHex = "7E0",
                equation = "A-40",
                unit = "C",
            ),
        )
        val (merged, added) = OpenMechanicObdiumSyncEngine.mergeCustomPids(existing, repo.getAllModelPids())
        assertEquals(126, added)
        assertEquals(127, merged.size)
    }
}
