package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dtc.FixLikelihood
import com.example.openobd.domain.dtc.MotorsportAiEnhancer
import com.example.openobd.domain.dtc.MotorsportDtcAnalyst
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MotorsportDtcAnalyzerTest {

    private fun assetSubdir(name: String): File {
        val local = File("src/main/assets/$name")
        return if (local.exists()) local else File("app/src/main/assets/$name")
    }

    @Test
    fun offlineAnalyst_unitesLocalLibsTelemetryAndCorrelations() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val caruspex = CaruspexRepository.create(ctx)
        val obdb = ObdbRepository(ctx)
        val opendbc = OpendbcRepository(ctx)
        val active = listOf(
            DtcRecord("P0171", DtcMode.STORED_03, "System Too Lean Bank 1", "Fuel"),
            DtcRecord("P0174", DtcMode.PENDING_07, "System Too Lean Bank 2", "Fuel"),
        )
        val snap = VehicleHealthSnapshot(
            rpm = 2400.0,
            coolantTempC = 92.0,
            ltftPercent = 18.5,
            stftPercent = 14.2,
            voltageV = 13.9,
        )
        val chunks = listOf(
            ManualChunkItem(
                documentId = 1L,
                documentTitle = "Honda Civic Service Manual",
                pageNumber = 142,
                text = "P0171 P0174 Fuel System Too Lean: Inspect intake boot clamps and fuel pressure regulator (target 350 kPa).",
            )
        )

        val report = MotorsportDtcAnalyst.analyzeOffline(
            rawCode = "P0171",
            vehicleLabel = "Honda Civic",
            activeDtcs = active,
            snapshot = snap,
            manualChunks = chunks,
            isMilFlashing = false,
            hasRedWarningLight = false,
            caruspexRepository = caruspex,
            obdbRepository = obdb,
            opendbcRepository = opendbc,
        )

        assertEquals("P0171", report.code)
        assertEquals(PitWallFlag.CAUTION_LIMP, report.flag)
        assertTrue(report.plainMotorsportSummary.contains("LEAN", ignoreCase = true))
        assertTrue("Expected shared-bank correlation note", report.correlationNotes.any { it.contains("SHARED", ignoreCase = true) })
        assertTrue("Expected LTFT telemetry confirmation", report.telemetryEvidence.any { it.contains("18.5") })
        assertTrue("Expected manual PDF quote", report.manualQuotes.isNotEmpty())
        assertTrue("Expected OBDb PIDs", report.relatedObdbPids.isNotEmpty())
        assertTrue("Expected opendbc CAN frames", report.relatedDbcMessages.isNotEmpty())
        assertTrue("Expected Caruspex recalls", report.relatedRecallSummary.isNotBlank())
        assertTrue("Expected ranked fixes", report.preciseFixes.size >= 4)
        assertTrue(report.buildShareReport().contains("RACE ENGINEER DTC REPORT"))
    }

    @Test
    fun flashingMilMisfire_triggersRedFlagBoxNow() = runTest {
        val report = MotorsportDtcAnalyst.analyzeOffline(
            rawCode = "P0300",
            vehicleLabel = "Honda Civic",
            isMilFlashing = true,
            hasRedWarningLight = false,
        )
        assertEquals(PitWallFlag.BOX_NOW, report.flag)
        assertEquals(4, report.severityScore)
        assertTrue(report.plainMotorsportSummary.contains("FLASHING", ignoreCase = true))
    }

    @Test
    fun aiEnhancer_mergesStructuredMarkdownCleanly() = runTest {
        val base = MotorsportDtcAnalyst.analyzeOffline("P0299", "Volkswagen Golf")
        val aiReply = """
            ## Headline
            Box — Charge Pipe Boost Leak Killing Straight Speed
            ## Plain Track Talk
            Your turbo is missing target boost by a wide margin. Likely a popped silicone coupler bleeding charge pressure under load, so the ECU pulls throttle and cuts pace.
            ## Ranked Fixes
            1. [PRIMARY] Clamp & smoke-test intercooler hoses — Re-seat T-bolt clamps and pressurize tract. | Spec: Holds 18 psi for 30 s | Tools: Boost leak tester, 7 mm socket
            2. [LIKELY] Inspect diverter valve diaphragm — Check rubber membrane for boost-tears. | Spec: Holds 15 inHg vacuum | Tools: Hand vacuum pump
            ## Pit-Wall Checks
            - [ ] Inspect lower intercooler silicone coupler for oil mist.
            - [ ] Log requested vs. actual boost across a 3rd-gear pull.
            ## Parts to Inspect
            Charge pipe coupler, T-bolt clamp, Diverter valve
        """.trimIndent()

        val enhanced = MotorsportAiEnhancer.mergeAiResponse(base, aiReply, ActiveAiBackend.CLOUD_GEMINI)
        assertTrue(enhanced.aiEnhanced)
        assertEquals("Box — Charge Pipe Boost Leak Killing Straight Speed", enhanced.aiHeadline)
        assertEquals(2, enhanced.preciseFixes.size)
        assertEquals(FixLikelihood.PRIMARY, enhanced.preciseFixes[0].likelihood)
        assertEquals("Holds 18 psi for 30 s", enhanced.preciseFixes[0].targetSpec)
        assertEquals(2, enhanced.pitWallChecklist.size)
        assertTrue(enhanced.partsToInspect.contains("Diverter valve"))
        assertTrue(enhanced.sourceBadges.any { it.label == "AI" })
    }
}
