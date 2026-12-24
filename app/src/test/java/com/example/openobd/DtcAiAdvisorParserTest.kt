package com.example.openobd

import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.DtcAiAdvisorParser
import com.example.openobd.domain.ai.DtcAiLookupContext
import com.example.openobd.domain.ai.DtcUrgencyLevel
import com.example.openobd.domain.obd.DtcDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DtcAiAdvisorParserTest {

    @Test
    fun parsesStrictGeminiJsonResponse() {
        val raw = """
            {
              "plainEnglishSummary": "Your engine is getting too much unmetered air compared to fuel, making it run lean.",
              "urgencyLevel": "MODERATE",
              "urgencyLabel": "Schedule soon",
              "repairSuggestions": [
                "Inspect rubber intake boot for cracks",
                "Clean the MAF sensor with MAF cleaner",
                "Smoke test vacuum hoses and PCV valve"
              ],
              "diyTip": "Start with the $12 MAF cleaner spray before replacing any sensors.",
              "diyLowUsd": 15,
              "diyHighUsd": 110,
              "shopLowUsd": 160,
              "shopHighUsd": 420,
              "partsBreakdown": "MAF cleaner, PCV valve, or intake boot",
              "laborHours": "0.5–1.5 hrs"
            }
        """.trimIndent()

        val advice = DtcAiAdvisorParser.parseAdviceResponse(raw, "p0171", ActiveAiBackend.CLOUD_GEMINI)
        assertNotNull(advice)
        assertEquals("P0171", advice!!.code)
        assertEquals(DtcUrgencyLevel.MODERATE, advice.urgencyLevel)
        assertEquals("Schedule soon", advice.urgencyLabel)
        assertEquals(3, advice.repairSuggestions.size)
        assertEquals("$15 – $110", advice.costEstimate.formatDiyRange())
        assertEquals("$160 – $420", advice.costEstimate.formatShopRange())
        assertTrue(advice.formatSummaryText().contains("DIY Parts Est.: $15 – $110"))
    }

    @Test
    fun parsesFencedJsonAndClampsInvertedCosts() {
        val raw = """
            ```json
            {
              "plainEnglishSummary": "Cylinder 3 is misfiring regularly.",
              "urgencyLevel": "CRITICAL",
              "urgencyLabel": "Stop driving",
              "repairSuggestions": ["Swap ignition coil #3", "Replace worn spark plug"],
              "diyTip": "Let the engine cool before pulling plugs.",
              "diyLowUsd": 80,
              "diyHighUsd": 20,
              "shopLowUsd": -50,
              "shopHighUsd": 300,
              "partsBreakdown": "Ignition coil & spark plug",
              "laborHours": "1.0 hr"
            }
            ```
        """.trimIndent()

        val advice = DtcAiAdvisorParser.parseAdviceResponse(raw, "P0303", ActiveAiBackend.CLOUD_GEMINI)
        assertNotNull(advice)
        assertEquals(DtcUrgencyLevel.URGENT, advice!!.urgencyLevel)
        assertEquals(80, advice.costEstimate.diyLowUsd)
        assertEquals(80, advice.costEstimate.diyHighUsd)
        assertEquals(0, advice.costEstimate.shopLowUsd)
        assertEquals(300, advice.costEstimate.shopHighUsd)
    }

    @Test
    fun fallsBackToPlainTextWhenLocalModelOmitsJson() {
        val raw = """
            The catalytic converter efficiency is low on Bank 1.
            - Check for exhaust leaks between the two oxygen sensors
            - Verify upstream and downstream O2 switching
        """.trimIndent()

        val advice = DtcAiAdvisorParser.parseAdviceResponse(raw, "P0420", ActiveAiBackend.LOCAL_MEDIAPIPE)
        assertNotNull(advice)
        assertEquals(ActiveAiBackend.LOCAL_MEDIAPIPE, advice!!.backend)
        assertTrue(advice.plainEnglishSummary.contains("catalytic converter"))
        assertEquals(2, advice.repairSuggestions.size)
    }

    @Test
    fun buildsVehicleTailoredPromptFromDatabaseEntry() {
        val entry = DtcDatabase.lookupBest("P0171")!!
        val ctx = DtcAiLookupContext.fromEntry(entry, "2018 Honda Civic 2.0L")
        val prompt = DtcAiAdvisorParser.buildPrompt(ctx)
        assertTrue(prompt.contains("P0171"))
        assertTrue(prompt.contains("2018 Honda Civic 2.0L"))
        assertTrue(prompt.contains("System Too Lean"))
    }
}
