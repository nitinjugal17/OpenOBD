package com.example.openobd

import com.example.openobd.domain.ai.PartAnalysisParser
import com.example.openobd.domain.ai.PartCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartIdentificationTest {

    @Test
    fun parsesFullGeminiMultimodalJsonWithReplacementPartNumbers() {
        val raw = """
            ```json
            {
              "partName": "Ignition Coil Pack",
              "subsystem": "Ignition",
              "partNumberMarking": "30520-R70-A01",
              "visibleDamage": "Carbon tracking and hairline crack along the epoxy neck causing misfire.",
              "damageDetails": [
                "White/grey carbon arc trail near boot collar",
                "Split silicone spark plug boot"
              ],
              "likelyCauses": "Worn spark plug gap increasing secondary voltage demand.",
              "condition": "CRITICAL_REPLACE",
              "confidence": "High",
              "estimatedPartCostUsd": "$35–$85",
              "suggestedReplacements": [
                {
                  "brand": "Honda Genuine",
                  "partNumber": "30520-R70-A01",
                  "type": "Stamped",
                  "notes": "Matches housing marking"
                },
                {
                  "brand": "Denso",
                  "partNumber": "673-2311",
                  "type": "Aftermarket",
                  "notes": "OEM supplier equivalent"
                }
              ],
              "fitmentNote": "Verify exact coil revision against VIN before ordering.",
              "manualSearchKeywords": ["ignition coil", "misfire", "torque", "boot"]
            }
            ```
        """.trimIndent()

        val result = PartAnalysisParser.parsePass1Json(raw)
        assertNotNull(result)
        assertEquals("Ignition Coil Pack", result!!.partName)
        assertEquals("Ignition", result.subsystem)
        assertEquals("30520-R70-A01", result.partNumberMarking)
        assertEquals(PartCondition.CRITICAL_REPLACE, result.condition)
        assertEquals("High", result.confidence)
        assertEquals("$35–$85", result.estimatedPartCostUsd)
        assertEquals(2, result.damageDetails.size)
        assertEquals(2, result.suggestedReplacements.size)
        assertEquals("Denso", result.suggestedReplacements[1].brand)
        assertEquals("673-2311", result.suggestedReplacements[1].partNumber)

        val share = result.buildShareReportText("2012 Honda Accord V6")
        assertTrue(share.contains("30520-R70-A01"))
        assertTrue(share.contains("Denso 673-2311"))
        assertTrue(share.contains("$35–$85"))
    }

    @Test
    fun parsesLegacyJsonWithoutReplacementFields() {
        val legacy = """
            {
              "partName": "PCV Breather Hose",
              "subsystem": "Fuel/Air",
              "partNumberMarking": "",
              "visibleDamage": "Collapsed and cracked elbow",
              "condition": "WORN_SERVICE",
              "confidence": "Medium",
              "manualSearchKeywords": ["pcv", "hose"]
            }
        """.trimIndent()

        val result = PartAnalysisParser.parsePass1Json(legacy)
        assertNotNull(result)
        assertEquals("PCV Breather Hose", result!!.partName)
        assertEquals(PartCondition.WORN_SERVICE, result.condition)
        assertTrue(result.suggestedReplacements.isEmpty())
        assertTrue(result.fitmentNote.contains("VIN"))
    }
}
