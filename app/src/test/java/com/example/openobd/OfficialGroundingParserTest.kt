package com.example.openobd

import com.example.openobd.domain.ai.GeminiGroundingParser
import com.example.openobd.domain.ai.GroundingVerificationMode
import com.example.openobd.domain.ai.OfficialPortalClassifier
import com.example.openobd.domain.ai.VerificationVerdict
import com.example.openobd.domain.manual.OfficialWebCitation
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialGroundingParserTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun classifiesOfficialOemGovAndStandardsPortals() {
        val nhtsa = OfficialPortalClassifier.classify("https://www.nhtsa.gov/recalls?vin=123", "NHTSA Recalls")
        assertTrue(nhtsa.isOfficialPortal)
        assertEquals("GOV / SAFETY", nhtsa.portalType)
        assertEquals("nhtsa.gov", nhtsa.domain)

        val toyota = OfficialPortalClassifier.classify(
            "https://vertexaisearch.cloud.google.com/grounding-api-redirect/abc123",
            "techinfo.toyota.com",
        )
        assertTrue(toyota.isOfficialPortal)
        assertEquals("OFFICIAL OEM", toyota.portalType)
        assertEquals("techinfo.toyota.com", toyota.domain)

        val ford = OfficialPortalClassifier.classify("https://www.motorcraftservice.com/home", "Motorcraft Service")
        assertTrue(ford.isOfficialPortal)
        assertEquals("OFFICIAL OEM", ford.portalType)

        val sae = OfficialPortalClassifier.classify("https://www.sae.org/standards/content/j2012_201612/", "SAE J2012")
        assertTrue(sae.isOfficialPortal)
        assertEquals("STANDARDS / TSB", sae.portalType)

        val blog = OfficialPortalClassifier.classify("https://example-auto-blog.com/p0171-fix", "Auto Blog")
        assertFalse(blog.isOfficialPortal)
        assertEquals("WEB", blog.portalType)
    }

    @Test
    fun parsesGroundingMetadataSortsOfficialFirstAndAttachesSnippets() {
        val candidateJson = """
            {
              "groundingMetadata": {
                "webSearchQueries": ["2020 Toyota Corolla P0171 TSB", "NHTSA P0171 Corolla"],
                "groundingChunks": [
                  {
                    "web": {
                      "uri": "https://generic-forum.example.org/thread-42",
                      "title": "Car Forum Thread"
                    }
                  },
                  {
                    "web": {
                      "uri": "https://vertexaisearch.cloud.google.com/grounding-api-redirect/xyz",
                      "title": "techinfo.toyota.com"
                    }
                  },
                  {
                    "web": {
                      "uri": "javascript:alert(1)",
                      "title": "Blocked URL"
                    }
                  },
                  {
                    "web": {
                      "uri": "https://www.nhtsa.gov/vehicle/2020/TOYOTA/COROLLA",
                      "title": "NHTSA 2020 Toyota Corolla"
                    }
                  }
                ],
                "groundingSupports": [
                  {
                    "segment": { "text": "Toyota TSB T-SB-0045-21 addresses lean bank 1 intake boot cracks." },
                    "groundingChunkIndices": [1]
                  }
                ]
              }
            }
        """.trimIndent()

        val candidate = json.parseToJsonElement(candidateJson).jsonObject
        val citations = GeminiGroundingParser.parseCitations(candidate)
        val queries = GeminiGroundingParser.parseWebSearchQueries(candidate)

        // javascript: URL must be dropped
        assertEquals(3, citations.size)
        // Official portals sorted before generic forum
        assertTrue(citations[0].isOfficialPortal)
        assertTrue(citations[1].isOfficialPortal)
        assertFalse(citations[2].isOfficialPortal)
        val toyotaCite = citations.first { it.domain == "techinfo.toyota.com" }
        assertTrue(toyotaCite.snippet.contains("T-SB-0045-21"))
        assertEquals(2, queries.size)
        assertEquals("2020 Toyota Corolla P0171 TSB", queries[0])
    }

    @Test
    fun parsesStructuredVerificationReportAndFormatsShareText() {
        val raw = """
            VERDICT: OFFICIAL
            SUMMARY: Toyota confirms P0171 indicates System Too Lean (Bank 1). Inspect intake hose sealing before replacing the MAF sensor.
            SPECS:
            - Wheel lug nut torque: 103 N·m (76 ft·lbf)
            - Long-term fuel trim threshold: +25% or higher
            TSBS:
            - T-SB-0045-21: ECM calibration update for cold-start lean condition
        """.trimIndent()

        val citations = listOf(
            OfficialWebCitation(
                title = "techinfo.toyota.com",
                url = "https://techinfo.toyota.com/spec/p0171",
                domain = "techinfo.toyota.com",
                isOfficialPortal = true,
                portalType = "OFFICIAL OEM",
            )
        )

        val report = GeminiGroundingParser.parseReport(
            responseText = raw,
            query = "P0171 Toyota Corolla",
            mode = GroundingVerificationMode.DTC,
            citations = citations,
            searchQueriesUsed = listOf("Toyota P0171 official TSB"),
        )

        assertEquals(VerificationVerdict.VERIFIED_OFFICIAL, report.verdict)
        assertEquals(1, report.officialPortalCount)
        assertEquals(2, report.verifiedSpecs.size)
        assertEquals("Wheel lug nut torque", report.verifiedSpecs[0].label)
        assertEquals("103 N·m (76 ft·lbf)", report.verifiedSpecs[0].value)
        assertEquals(1, report.tsbsAndRecalls.size)

        val shared = report.formatShareText()
        assertTrue(shared.contains("[OFFICIAL OEM] techinfo.toyota.com"))
        assertTrue(shared.contains("https://techinfo.toyota.com/spec/p0171"))
    }

    @Test
    fun deserializesLegacyOfficialWebCitationJson() {
        val legacyJson = """{"title":"NHTSA Recalls","url":"https://www.nhtsa.gov/recalls"}"""
        val decoded = json.decodeFromString<OfficialWebCitation>(legacyJson)
        assertEquals("NHTSA Recalls", decoded.title)
        assertEquals("https://www.nhtsa.gov/recalls", decoded.url)
        assertEquals("", decoded.domain)
        assertFalse(decoded.isOfficialPortal)
        assertEquals("", decoded.snippet)
    }
}
