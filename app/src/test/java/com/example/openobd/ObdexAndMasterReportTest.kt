package com.example.openobd

import com.example.openobd.data.masterreport.RepairManualStore
import com.example.openobd.data.obdex.ObdexRepository
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.masterreport.MasterDtcInputs
import com.example.openobd.domain.masterreport.MasterRegressiveReportEngine
import com.example.openobd.domain.masterreport.MasterReportBundleInput
import com.example.openobd.domain.masterreport.MasterSourceRow
import com.example.openobd.domain.masterreport.MasterToolDigestItem
import com.example.openobd.domain.obdex.ObdexFilter
import com.example.openobd.domain.obdex.ObdexMapper
import com.example.openobd.domain.vitals.MultiTripDiscrepancyAnalyzer
import com.example.openobd.domain.vitals.VitalTripRecord
import com.example.openobd.domain.vpic.RepairGuideDetail
import com.example.openobd.domain.vpic.RepairGuideStep
import com.example.openobd.domain.vpic.RepairGuideSummary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import kotlin.io.path.createTempDirectory

class ObdexAndMasterReportTest {

    private fun obdexRepo(): ObdexRepository {
        val root = listOf(File("src/main/assets"), File("app/src/main/assets"))
            .firstOrNull { it.isDirectory }
            ?: error("Cannot locate app/src/main/assets from ${File(".").absolutePath}")
        return ObdexRepository { rel -> FileInputStream(File(root, rel)) }
    }

    @Test
    fun obdexShardedBundles_loadExactCountsAndMap3dPartsAndValidateLivePids() = runBlocking {
        val repo = obdexRepo()
        repo.ensureLoaded()
        val st = repo.stats()
        assertTrue(st.loaded)
        assertEquals(9_533, st.totalCodes)
        assertEquals(2_753, st.diyCodes)
        assertEquals(4_915, st.limpCodes)
        assertEquals(132, st.pidCount)
        assertEquals(0, st.loadedShards) // lazy shards not loaded yet!

        // Load rich detail for P0001 -> only P0 shard loads!
        val p0001 = requireNotNull(repo.lookupDetail("P0001"))
        assertEquals(1, repo.stats().loadedShards)
        assertTrue(p0001.index.diyPossible)
        assertTrue(p0001.index.limpModePossible)
        assertTrue(p0001.description.contains("fuel volume regulator", ignoreCase = true))
        assertTrue(p0001.causes.isNotEmpty())
        assertTrue(p0001.affectedCar3dParts.contains(Car3dPartId.FUEL_INJECTION))

        // Search filter
        val diyHits = repo.searchIndex("fuel", ObdexFilter.DIY, limit = 10)
        assertTrue(diyHits.isNotEmpty() && diyHits.all { it.diyPossible })

        // Live PID range validation (real good + real out-of-range coolant + NaN ignored)
        val snap = VehicleHealthSnapshot(
            timestampMs = 1L,
            rpm = 850.0,
            coolantTempC = 250.0, // deliberately > 215°C Mode-01 max!
            voltageV = 13.9,
            mapKpa = Double.NaN,
        )
        val findings = ObdexMapper.validateLiveSnapshot(snap, repo.pidSpecsMap())
        assertTrue(findings.any { it.modePid == "010C" && it.inRange })
        assertTrue(findings.any { it.modePid == "0105" && !it.inRange })
        assertFalse(findings.any { it.modePid == "010B" })

        // Multi-trip regression + Master Report + DIY Repair Manual generation + Offline Save
        val t1 = VitalTripRecord(
            id = 1L, tripKey = "t1", vehicleKey = "vin_test", vehicleLabel = "2003 Honda Accord",
            startedAtMs = 1_000L, endedAtMs = 61_000L, sampleCount = 10,
            avgVoltageV = 14.1, minVoltageV = 12.6, peakCoolantC = 90.0, avgLtftPct = 1.5,
        )
        val t2 = VitalTripRecord(
            id = 2L, tripKey = "t2", vehicleKey = "vin_test", vehicleLabel = "2003 Honda Accord",
            startedAtMs = 100_000L, endedAtMs = 160_000L, sampleCount = 10,
            avgVoltageV = 12.1, minVoltageV = 11.4, peakCoolantC = 108.0, avgLtftPct = 11.5,
            dtcCodesAtEnd = listOf("P0001"),
        )
        val reg = MultiTripDiscrepancyAnalyzer.compareAgainstVehicleHistory(t2, emptyList(), listOf(t1))

        val guide = RepairGuideDetail(
            summary = RepairGuideSummary(1L, "Test Fuel Regulator Guide", "", "Accord", "Moderate", "45 min", "", ""),
            introduction = "Intro", conclusion = "Done",
            tools = listOf("10mm socket"), parts = listOf("O-ring"),
            steps = listOf(RepairGuideStep(1, "Relieve pressure", listOf("Pull fuel pump fuse."))),
            fetchedAtMs = 1L, isFromCache = true,
        )

        val master = MasterRegressiveReportEngine.build(
            MasterReportBundleInput(
                vehicleLabel = "2003 Honda Accord",
                vin = "1HGCM82633A004352",
                makeHint = "Honda",
                isConnected = true,
                isSimulator = false,
                isMilFlashing = false,
                hasRedWarningLight = false,
                liveSnapshot = snap,
                obdexStats = repo.stats(),
                obdexPidSpecsByKey = repo.pidSpecsMap(),
                dtcInputs = listOf(MasterDtcInputs("P0001", p0001, null, "", "", null, null)),
                collatedConnectorReport = null,
                regressionReport = reg,
                tripCountForVehicle = 2,
                serviceGuides = emptyList(),
                cachedDiyGuides = listOf(guide),
                userManualExcerpts = listOf("[Accord FSM p.44] Check FVR harness."),
                toolDigest = listOf(MasterToolDigestItem("Battery", "13.9V", "OK", "Healthy")),
                sourceMatrix = listOf(MasterSourceRow("OBDex CC0", true, "9533 DTCs", "CC0 1.0")),
                dlcSocketHint = "Under driver dash",
                recallCount = 0,
                doNotDriveRecallCount = 0,
                externalAiHeadline = "Inspect SCV connector",
            )
        )
        assertTrue(master.overallHealthScore < 80)
        assertTrue(master.repairManual.markdownContent.contains("Unified DIY Repair Manual"))
        assertTrue(master.repairManual.markdownContent.contains("P0001"))
        assertTrue(master.repairManual.markdownContent.contains("Test Fuel Regulator Guide"))
        assertTrue(master.repairManual.markdownContent.contains("foerbsnavi/OBDex (CC0 1.0"))
        assertFalse(master.obdexLivePidFindings.first { it.modePid == "0105" }.inRange)

        // Atomic store save / list / read / delete + sibling-dir traversal rejection
        val parentTmp = createTempDirectory("openobd_manuals_parent").toFile()
        val tmpDir = File(parentTmp, "manuals").apply { mkdirs() }
        val siblingDir = File(parentTmp, "manuals_evil").apply { mkdirs() }
        val siblingSecret = File(siblingDir, "secret.md").apply { writeText("TOP SECRET") }
        try {
            val store = RepairManualStore { tmpDir }
            val saved = store.saveManual("2003 Honda Accord", master.repairManual.markdownContent).getOrThrow()
            assertTrue(saved.sizeBytes > 200)
            assertEquals(1, store.listManuals().size)
            assertTrue(store.readManual(saved.absolutePath).getOrThrow().contains("P0001"))
            assertTrue(store.readManual(siblingSecret.absolutePath).isFailure)
            assertFalse(store.deleteManual(siblingSecret.absolutePath))
            assertTrue(siblingSecret.exists())
            assertTrue(store.deleteManual(saved.absolutePath))
            assertTrue(store.listManuals().isEmpty())
            assertEquals(
                com.example.openobd.domain.vpic.RepairGuideParser.DEFAULT_IFIXIT_BASE_URL,
                com.example.openobd.domain.vpic.RepairGuideParser.sanitizeBaseUrl("https://"),
            )
            assertEquals(
                "https://guides.example.com/api",
                com.example.openobd.domain.vpic.RepairGuideParser.sanitizeBaseUrl("https://guides.example.com/api/"),
            )
        } finally {
            parentTmp.deleteRecursively()
        }
    }
}
