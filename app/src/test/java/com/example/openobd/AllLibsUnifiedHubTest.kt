package com.example.openobd

import com.example.openobd.domain.connectors.CollatedModuleTarget
import com.example.openobd.domain.unified.AllLibsHubEngine
import com.example.openobd.domain.unified.AllLibsUnifiedReport
import com.example.openobd.domain.unified.CleanupReadiness
import com.example.openobd.domain.unified.UnifiedCheckStatus
import com.example.openobd.domain.unified.UnifiedDtcConsensus
import com.example.openobd.domain.unified.UnifiedLibCheckResult
import com.example.openobd.domain.unified.UnifiedLibId
import com.example.openobd.domain.unified.UnifiedRunPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllLibsUnifiedHubTest {

    @Test
    fun presetsAndCheatSheet_coverAll18DedicatedLibs() {
        assertEquals(18, UnifiedLibId.entries.size)
        assertEquals(18, AllLibsHubEngine.presetSelection(UnifiedRunPreset.ALL).size)
        assertEquals(0, AllLibsHubEngine.presetSelection(UnifiedRunPreset.NONE).size)

        val offline = AllLibsHubEngine.presetSelection(UnifiedRunPreset.OFFLINE_LIBS)
        assertTrue(offline.none { it.requiresLiveBus })
        assertTrue(offline.contains(UnifiedLibId.CARUSPEX_INTEL))
        assertTrue(offline.contains(UnifiedLibId.OBDEX_CC0))

        val hondaSafety = AllLibsHubEngine.presetSelection(UnifiedRunPreset.SAFETY, isHonda = true)
        assertTrue(hondaSafety.contains(UnifiedLibId.HONDA_HDS))
        val nonHondaSafety = AllLibsHubEngine.presetSelection(UnifiedRunPreset.SAFETY, isHonda = false)
        assertFalse(nonHondaSafety.contains(UnifiedLibId.HONDA_HDS))

        val cheat = AllLibsHubEngine.libraryCheatSheet()
        assertEquals(UnifiedLibId.entries.toSet(), cheat.map { it.libId }.toSet())
    }

    @Test
    fun offlineBaseline_staysHonestWithNullScoreAndAppOnlyCleanup() {
        val report = AllLibsHubEngine.finalizeReport(
            partial = AllLibsUnifiedReport(
                vehicleLabel = "2016 Honda Cars India",
                normalizedMake = "Honda",
                isHondaPlatform = true,
                isConnected = false,
                isSimulator = false,
                dlcSocketHint = "Under dash left",
                results = listOf(
                    UnifiedLibCheckResult(UnifiedLibId.OBD_LIVE_DTC, UnifiedCheckStatus.OFFLINE, "Disconnected"),
                    UnifiedLibCheckResult(UnifiedLibId.CARUSPEX_INTEL, UnifiedCheckStatus.INFO, "9 recalls"),
                ),
            ),
            dtcClearLocked = true,
            faultedUdsModuleCount = 0,
            isMilFlashing = false,
            hasRedWarningLight = false,
            liveRpm = null,
            cachedDiyGuideCount = 0,
            vitalTripCount = 0,
        )
        assertNull(report.score)
        assertEquals("OFFLINE BASELINE", report.verdictLabel)
        assertEquals(CleanupReadiness.OFFLINE_APP_ONLY, report.cleanupSafety.readiness)
        assertFalse(report.cleanupSafety.canRunVehicleClear)
        assertTrue(report.cleanupSafety.canRunAppOnlyCleanup)
        assertTrue(report.helpActions.any { it.title.contains("Honda HDS") })
        assertTrue(report.helpActions.any { it.title.contains("Connect OBD-II") && it.whatToDo.contains("Under dash left") })
        assertTrue(report.markdownReport.contains("# OpenOBD AI — All-Libs Unified Report"))
    }

    @Test
    fun cleanupSafetyGate_blocksWhenLockedAndFlagsCautionsForRecallMilLimpAndOemDiff() {
        val dtcs = listOf(
            UnifiedDtcConsensus(
                code = "P1106",
                title = "BARO Circuit Range",
                severityBadge = "CRITICAL",
                diyBadge = "DIY",
                flagsSummary = "LIMP MODE · DRIVE CYCLE",
                hasOemDivergence = true,
                sources = listOf("OBDex", "Wal33D", "Honda HDS"),
            )
        )

        val locked = AllLibsHubEngine.evaluateCleanupSafety(
            isConnected = true,
            isSimulator = false,
            dtcClearLocked = true,
            activeDtcs = dtcs,
            faultedUdsModuleCount = 2,
            doNotDriveRecallCount = 1,
            isMilFlashing = true,
            hasRedWarningLight = true,
            liveRpm = 850.0,
        )
        assertEquals(CleanupReadiness.BLOCKED_LOCKED, locked.readiness)
        assertFalse(locked.canRunVehicleClear)
        assertTrue(locked.cautions.any { it.contains("running") })
        assertTrue(locked.cautions.any { it.contains("DO NOT DRIVE") })
        assertTrue(locked.cautions.any { it.contains("Flashing MIL") })
        assertTrue(locked.cautions.any { it.contains("LIMP MODE") })
        assertTrue(locked.cautions.any { it.contains("OEM-divergent") })
        assertTrue(locked.cautions.any { it.contains("drive cycle", ignoreCase = true) })

        val unlockedCaution = AllLibsHubEngine.evaluateCleanupSafety(
            isConnected = true,
            isSimulator = false,
            dtcClearLocked = false,
            activeDtcs = dtcs,
            faultedUdsModuleCount = 2,
            doNotDriveRecallCount = 0,
            isMilFlashing = false,
            hasRedWarningLight = false,
            liveRpm = 0.0,
        )
        assertEquals(CleanupReadiness.CAUTION, unlockedCaution.readiness)
        assertTrue(unlockedCaution.canRunVehicleClear)

        val ready = AllLibsHubEngine.evaluateCleanupSafety(
            isConnected = true,
            isSimulator = false,
            dtcClearLocked = false,
            activeDtcs = emptyList(),
            faultedUdsModuleCount = 0,
            doNotDriveRecallCount = 0,
            isMilFlashing = false,
            hasRedWarningLight = false,
            liveRpm = 0.0,
        )
        assertEquals(CleanupReadiness.READY, ready.readiness)
        assertTrue(ready.cautions.isEmpty())

        val liveReport = AllLibsHubEngine.finalizeReport(
            partial = AllLibsUnifiedReport(
                vehicleLabel = "2016 Honda Civic",
                normalizedMake = "Honda",
                isHondaPlatform = true,
                isConnected = true,
                dtcConsensus = dtcs,
                doNotDriveRecallCount = 1,
                results = listOf(
                    UnifiedLibCheckResult(UnifiedLibId.OBD_LIVE_DTC, UnifiedCheckStatus.FAIL, "1 critical DTC"),
                ),
            ),
            dtcClearLocked = true,
            faultedUdsModuleCount = 2,
            isMilFlashing = true,
            hasRedWarningLight = false,
            liveRpm = 0.0,
            cachedDiyGuideCount = 1,
            vitalTripCount = 2,
        )
        assertNotNull(liveReport.score)
        assertTrue((liveReport.score ?: 100) < 60)
        assertTrue(liveReport.helpActions.first().priority == "URGENT")
        assertTrue(liveReport.helpActions.any { it.goToCleanupTab })
        assertTrue(liveReport.helpActions.any { it.target == CollatedModuleTarget.CARUSPEX_RECALLS })
    }
}
