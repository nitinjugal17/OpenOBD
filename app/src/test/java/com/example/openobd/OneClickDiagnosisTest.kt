package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.honda.HondaDatabaseStore
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.acoustics.AcousticFaultFinding
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.DriveCondition
import com.example.openobd.domain.acoustics.FindingSeverity
import com.example.openobd.domain.ai.ExternalAiParsedResult
import com.example.openobd.domain.ai.ExternalAiSavedResult
import com.example.openobd.domain.ai.ExternalAiVerdict
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.battery.BatteryOverallVerdict
import com.example.openobd.domain.battery.SavedBatteryTest
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.intelligence.DiagStageId
import com.example.openobd.domain.intelligence.DiagStageStatus
import com.example.openobd.domain.intelligence.OneClickDiagnosisEngine
import com.example.openobd.domain.intelligence.OneClickDiagnosisInput
import com.example.openobd.domain.intelligence.Vehicle360ToolTarget
import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.EcuScanProfile
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.TpmsUiState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OneClickDiagnosisTest {

    @Test
    fun full14StageOfflineSweep_hondaWithFaultsWiringAndLowTpms_runsAllEngines() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val caruspex = CaruspexRepository.create(ctx)
        val obdb = ObdbRepository(ctx)
        val opendbc = OpendbcRepository(ctx)
        val hondaDb = runCatching { HondaDatabaseStore(ctx) }.getOrNull()

        val progressSnapshots = mutableListOf<Int>()
        val input = OneClickDiagnosisInput(
            vehicleProfile = VehicleProfile(
                year = "2003",
                make = "Honda",
                model = "",
                vin = "1HGCM82633A004352",
            ),
            isObdConnected = false,
            isSimulator = false,
            protocolName = "ISO 15765-4 CAN 11/500",
            currentSnapshot = VehicleHealthSnapshot(
                timestampMs = 1000L,
                rpm = 820.0,
                speedKmh = 0.0,
                coolantTempC = 92.0,
                voltageV = 11.4,
                stftPercent = 8.0,
                ltftPercent = 14.5,
                mafGramsPerSec = 3.1,
            ),
            currentDtcs = listOf(
                DtcRecord("U0100", DtcMode.STORED_03, "Lost Communication With ECM/PCM A", "Network"),
                DtcRecord("P0562", DtcMode.STORED_03, "System Voltage Low", "Electrical"),
            ),
            currentDpfSnapshot = DpfSnapshot(
                supported = true,
                isDieselEngine = true,
                sootLoadPct = 88.0,
                ashMassGrams = 34.0,
                diffPressureKpa = 26.0,
            ),
            latestBatteryTest = SavedBatteryTest(
                id = 1L,
                sohPct = 48.0,
                socPct = 55.0,
                measuredCca = 310,
                internalResistanceMohm = 14.2,
                overallVerdict = BatteryOverallVerdict.REPLACE,
            ),
            tpmsUiState = TpmsUiState(
                readings = mapOf(
                    TirePosition.FL to TpmsSensorReading(TirePosition.FL, "TPMS-FL", pressurePsi = 22.0, temperatureC = 32.0, batteryPct = 15, isFastLeak = true),
                    TirePosition.FR to TpmsSensorReading(TirePosition.FR, "TPMS-FR", pressurePsi = 33.0, temperatureC = 30.0, batteryPct = 90),
                    TirePosition.RL to TpmsSensorReading(TirePosition.RL, "TPMS-RL", pressurePsi = 33.0, temperatureC = 29.0, batteryPct = 90),
                    TirePosition.RR to TpmsSensorReading(TirePosition.RR, "TPMS-RR", pressurePsi = 33.0, temperatureC = 29.0, batteryPct = 90),
                ),
            ),
            acousticSplDb = 84.5,
            acousticDomFreqHz = 1240.0,
            acousticZoneCount = 2,
            acousticFindings = listOf(
                AcousticFaultFinding(
                    id = "belt",
                    title = "Serpentine Belt Squeal",
                    severityName = FindingSeverity.CRITICAL.name,
                    zoneName = AcousticZone.ENGINE_BAY.name,
                    driveConditionName = DriveCondition.IDLE_STATIONARY.name,
                    likelyCause = "Worn idler pulley or slipping belt",
                    evidenceSummary = "Peak 1240 Hz spike",
                    inspectionSteps = listOf("Check belt tension"),
                    recommendedFix = "Replace belt & tensioner",
                    confidencePct = 88,
                ),
            ),
            manualChunks = listOf(
                ManualChunkItem(
                    id = 1L,
                    documentId = 1L,
                    documentTitle = "Honda Accord FSM",
                    pageNumber = 142,
                    text = "For U0100 and P0562 check battery ground G101, DLC Pin 6 and 14 CAN resistance (~60 ohm) and fuse #7.",
                ),
            ),
            savedExternalAiResults = listOf(
                ExternalAiSavedResult(
                    id = 7L,
                    timestampMs = 2000L,
                    vehicleLabel = "2003 Honda Accord",
                    vinPrefix = "1HGCM82633AXXXXXX",
                    dtcCode = "U0100",
                    searchMode = "DIAGNOSE_DTC",
                    sourceApp = "ChatGPT",
                    userQuery = "U0100 + P0562",
                    rawResponse = "Check G101 ground strap",
                    parsed = ExternalAiParsedResult(
                        parseFormat = "JSON_V1",
                        verdict = ExternalAiVerdict.CAUTION,
                        headline = "Check G101 ground and weak 12V battery first",
                    ),
                    checkedSteps = emptySet(),
                    pinnedToVehicle = true,
                ),
            ),
        )

        val report = OneClickDiagnosisEngine.runFullDiagnosis(
            input = input,
            protocolEngine = null,
            caruspexRepository = caruspex,
            hondaDatabaseStore = hondaDb,
            obdbRepository = obdb,
            opendbcRepository = opendbc,
            onProgress = { progressSnapshots.add(it.completedCount) },
        )

        assertEquals(14, report.stages.size)
        assertTrue("Expected incremental progress callbacks", progressSnapshots.size >= 14)
        assertEquals(14, report.completedCount)
        assertEquals(PitWallFlag.BOX_NOW, report.pitWallFlag)
        assertTrue("Master score should reflect multiple faults: ${report.masterScore}", report.masterScore < 60)
        assertTrue("VIN enrichment should identify Accord: ${report.vehicleLabel}", report.vehicleLabel.contains("Accord", ignoreCase = true))

        val byId = report.stages.associateBy { it.id }
        assertTrue(byId[DiagStageId.WIRING_CONTINUITY]?.status == DiagStageStatus.FAIL)
        assertTrue(byId[DiagStageId.WIRING_CONTINUITY]?.detailLines?.any { it.contains("U0100") || it.contains("P0562") } == true)
        assertEquals(DiagStageStatus.FAIL, byId[DiagStageId.TPMS_PRESSURE]?.status)
        assertTrue(byId[DiagStageId.TPMS_PRESSURE]?.detailLines?.any { it.contains("FAST LEAK") } == true)
        assertEquals(DiagStageStatus.FAIL, byId[DiagStageId.BATTERY_ELECTRICAL]?.status)
        assertEquals(DiagStageStatus.FAIL, byId[DiagStageId.DPF_EMISSIONS]?.status)
        assertEquals(DiagStageStatus.FAIL, byId[DiagStageId.ACOUSTICS_NVH]?.status)
        assertTrue("opendbc should decode passive preview frames", report.canDecodedCount > 0)
        assertTrue("Manual RAG should cite Honda Accord FSM", report.manualQuotes.any { it.contains("Honda Accord FSM") })
        assertTrue("Prioritized actions should include Wiring & TPMS urgent items",
            report.topActions.any { it.jumpTarget == Vehicle360ToolTarget.WIRING && it.priority == "URGENT" } &&
                report.topActions.any { it.jumpTarget == Vehicle360ToolTarget.TPMS && it.priority == "URGENT" }
        )

        val share = report.buildShareReport()
        assertTrue(share.contains("ONE-CLICK 14-STAGE MASTER DIAGNOSIS"))
        assertTrue(share.contains("U0100"))
        assertTrue(share.contains("FAST LEAK"))
        assertTrue(share.contains("PRIORITIZED ACTION PLAN"))

        val aiCtx = report.buildExternalAiContextBlock()
        assertTrue(aiCtx.contains("[WIRE]"))
        assertTrue(aiCtx.contains("[TPMS]"))
        assertTrue(aiCtx.contains("[DBC]"))
        assertTrue(aiCtx.contains("[OBDb]"))
        assertTrue(aiCtx.contains("[UDS]"))
    }

    @Test
    fun marutiSuzukiOfflineSweep_reportsHonestOpendbcCoverageAndSuzukiUdsProfile() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val report = OneClickDiagnosisEngine.runFullDiagnosis(
            input = OneClickDiagnosisInput(
                vehicleProfile = VehicleProfile(year = "2023", make = "Maruti Suzuki", model = "Swift"),
            ),
            caruspexRepository = CaruspexRepository.create(ctx),
            obdbRepository = ObdbRepository(ctx),
            opendbcRepository = OpendbcRepository(ctx),
        )

        assertEquals(14, report.stages.size)
        assertEquals(EcuScanProfile.MARUTI_SUZUKI_INDIA, report.scanProfile)
        val dbcStage = report.stages.first { it.id == DiagStageId.OPENDBC_CAN }
        assertTrue("Should honestly report zero bundled Suzuki DBCs", dbcStage.detailLines.any { it.contains("Not in upstream opendbc", ignoreCase = true) || it.contains("custom .dbc", ignoreCase = true) })
        val udsStage = report.stages.first { it.id == DiagStageId.UDS_MULTI_ECU }
        assertTrue(udsStage.detailLines.any { it.contains("0x760") && it.contains("0x720") && it.contains("0x7A0") })
    }
}
