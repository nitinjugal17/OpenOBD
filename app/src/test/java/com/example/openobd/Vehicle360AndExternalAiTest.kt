package com.example.openobd

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.local.OpenObdDatabase
import com.example.openobd.data.local.OpenObdRepository
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.ai.ExternalAiParsedResult
import com.example.openobd.domain.ai.ExternalAiPromptBuilder
import com.example.openobd.domain.ai.ExternalAiResultParser
import com.example.openobd.domain.ai.ExternalAiSavedResult
import com.example.openobd.domain.ai.ExternalAiSearchMode
import com.example.openobd.domain.ai.ExternalAiTarget
import com.example.openobd.domain.ai.ExternalAiVerdict
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.intelligence.Vehicle360BundleInput
import com.example.openobd.domain.intelligence.Vehicle360Synthesizer
import com.example.openobd.domain.intelligence.Vehicle360ToolSnapshot
import com.example.openobd.domain.intelligence.Vehicle360ToolTarget
import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.URLEncoder

@RunWith(RobolectricTestRunner::class)
class Vehicle360AndExternalAiTest {

    @Test
    fun vinMasking_and_urlCap_behaveSafely() {
        assertEquals("1HGCM82633AXXXXXX", ExternalAiPromptBuilder.maskVin("1hgcm82633a004352", maskSerial = true))
        assertEquals("1HGCM82633A004352", ExternalAiPromptBuilder.maskVin("1hgcm82633a004352", maskSerial = false))
        assertEquals("GK5-100123", ExternalAiPromptBuilder.maskVin("GK5-100123", maskSerial = true))

        val hugePrompt = "Check P0171 lean bank 1 on Honda Civic. ".repeat(200)
        val concise = ExternalAiPromptBuilder.buildConciseSearchQuery(
            vehicleLabel = "2020 Honda Civic",
            dtcCode = "P0171",
            mode = ExternalAiSearchMode.DIAGNOSE_DTC,
            customQuestion = "",
        )
        val perpUrl = ExternalAiTarget.PERPLEXITY.buildLaunchUrl(hugePrompt, concise)
        val queryPart = perpUrl.substringAfter("?q=")
        assertTrue("Encoded query exceeded safety limit: ${queryPart.length}", queryPart.length <= 1805)
        assertTrue(ExternalAiTarget.GOOGLE_SEARCH.buildLaunchUrl(hugePrompt, concise).contains(URLEncoder.encode("P0171", "UTF-8")))
        assertEquals("", ExternalAiTarget.SHARE_SHEET.buildLaunchUrl(hugePrompt, concise))
    }

    @Test
    fun parser_handlesFencedJsonV1WithSmartQuotesAndTrailingCommas() {
        val raw = """
            Sure! Here is the diagnosis for your Honda Civic P0171.

            ```json
            {
              “schema”: “openobd_ext_ai_v1”,
              “verdict”: “CAUTION”,
              “headline”: “Intake boot leak pushing trims +19% lean”,
              “summary”: “Unmetered air after the MAF is leaning out Bank 1 at idle.”,
              “causes”: [
                {
                  “title”: “Cracked rubber intake boot”,
                  “likelihood”: “PRIMARY”,
                  “explanation”: “Common age split near accordion ribs.”,
                  “targetSpec”: “0 leaks at 2 psi smoke; LTFT inside ±8%”,
                  “tools”: “Smoke tester, 10mm socket”,
                },
              ],
              “checks”: [“Smoke-test intake”, “Compare idle vs 3000 rpm STFT”,],
              “parts”: [“Intake hose 17228-R1A-A01”,],
              “pidsToLog”: [“LTFT B1”, “MAF g/s”],
              “warnings”: [“Avoid WOT pulls until LTFT recovers.”],
              “sources”: [
                {“title”: “NHTSA TSB”, “url”: “https://www.nhtsa.gov/recalls”}
              ]
            }
            ```
        """.trimIndent()

        val parsed = ExternalAiResultParser.parse(raw, "P0171", "Honda Civic", "ChatGPT").getOrThrow()
        assertEquals("JSON_V1", parsed.parseFormat)
        assertEquals(ExternalAiVerdict.CAUTION, parsed.verdict)
        assertEquals("Intake boot leak pushing trims +19% lean", parsed.headline)
        assertEquals(1, parsed.causes.size)
        assertEquals("PRIMARY", parsed.causes.first().likelihood)
        assertEquals(2, parsed.checks.size)
        assertEquals(1, parsed.parts.size)
        assertEquals(1, parsed.warnings.size)
        assertTrue(parsed.mentionedDtcs.contains("P0171"))
        assertEquals("https://www.nhtsa.gov/recalls", parsed.sources.first().url)
    }

    @Test
    fun parser_handlesInlineJsonWithoutFences() {
        val raw = """Based on live logs: {"schema":"openobd_ext_ai_v1","verdict":"BOX_NOW","headline":"Flashing misfire P0302","summary":"Raw fuel dumping into cat."} Box immediately."""
        val parsed = ExternalAiResultParser.parse(raw, sourceAppHint = "Claude").getOrThrow()
        assertEquals("JSON_V1", parsed.parseFormat)
        assertEquals(ExternalAiVerdict.BOX_NOW, parsed.verdict)
        assertTrue(parsed.mentionedDtcs.contains("P0302"))
    }

    @Test
    fun parser_fallsBackCleanlyToMarkdownAndExtractsUrlsAndDtcs() {
        val raw = """
            # Critical Misfire Warning
            Stop driving immediately if the check-engine light is flashing (P0300, P0302).

            ## Causes
            1. Failed ignition coil pack — swap coil to Cylinder 1 to verify.
            2. Oil-fouled spark plug: inspect valve cover gasket.

            ## Checks
            - [ ] Pull coil #2 and inspect boot.
            - [ ] Check NHTSA bulletin at [NHTSA Recalls](https://www.nhtsa.gov/recalls).

            ## Parts
            Ignition coil, Spark plug set

            Ref: https://example.org/tsb-123.
        """.trimIndent()

        val parsed = ExternalAiResultParser.parse(raw, "misfire", "Honda Civic", "Perplexity").getOrThrow()
        assertEquals("MARKDOWN_FALLBACK", parsed.parseFormat)
        assertEquals(ExternalAiVerdict.BOX_NOW, parsed.verdict)
        assertEquals(2, parsed.causes.size)
        assertTrue(parsed.checks.isNotEmpty())
        assertTrue(parsed.parts.contains("Ignition coil"))
        assertTrue(parsed.mentionedDtcs.containsAll(listOf("P0300", "P0302")))
        assertTrue(parsed.sources.any { it.url == "https://www.nhtsa.gov/recalls" })
        assertTrue(parsed.sources.any { it.url == "https://example.org/tsb-123" })
    }

    @Test
    fun parser_rejectsEmptyOrTooShortInput() {
        assertTrue(ExternalAiResultParser.parse("ok").isFailure)
        assertTrue(ExternalAiResultParser.parse("   \n  ").isFailure)
    }

    @Test
    fun parser_stripsJsonLiteralNullsInsteadOfEmittingNullString() {
        val raw = """
            {
              "schema": "openobd_ext_ai_v1",
              "verdict": "INFO",
              "headline": "Minor code",
              "summary": "Monitor only.",
              "causes": [{"title": "Loose cap", "likelihood": null, "explanation": null, "targetSpec": null, "tools": null}],
              "checks": [null, "Retighten fuel cap"],
              "parts": [null, "Fuel cap"],
              "warnings": [null]
            }
        """.trimIndent()
        val parsed = ExternalAiResultParser.parse(raw).getOrThrow()
        assertEquals("JSON_V1", parsed.parseFormat)
        assertEquals("", parsed.causes.first().targetSpec)
        assertEquals("", parsed.causes.first().tools)
        assertEquals("", parsed.causes.first().explanation)
        assertEquals("LIKELY", parsed.causes.first().likelihood)
        assertEquals(listOf("Retighten fuel cap"), parsed.checks)
        assertEquals(listOf("Fuel cap"), parsed.parts)
        assertTrue(parsed.warnings.isEmpty())
    }

    @Test
    fun vehicle360Synthesizer_unitesAllOfflineLibsAndTelemetryInTandem() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val caruspex = CaruspexRepository.create(ctx)
        val obdb = ObdbRepository(ctx)
        val opendbc = OpendbcRepository(ctx)
        val dtcs = listOf(
            DtcRecord("P0171", DtcMode.STORED_03, "System Too Lean Bank 1", "Fuel"),
            DtcRecord("P0300", DtcMode.PENDING_07, "Random/Multiple Cylinder Misfire", "Ignition"),
        )
        val chunks = listOf(
            ManualChunkItem(
                documentId = 7L,
                documentTitle = "Honda Accord Shop Manual",
                pageNumber = 88,
                text = "P0171 Lean bank 1: inspect intake hose and MAF connector before replacing O2 sensor.",
            )
        )
        val savedExt = ExternalAiSavedResult(
            id = 42L,
            timestampMs = System.currentTimeMillis(),
            vehicleLabel = "Honda Accord",
            vinPrefix = "1HGCM82633AXXXXXX",
            dtcCode = "P0171",
            searchMode = "DIAGNOSE_DTC",
            sourceApp = "Perplexity",
            userQuery = "Why lean?",
            rawResponse = "Vacuum leak",
            parsed = ExternalAiParsedResult(
                parseFormat = "JSON_V1",
                verdict = ExternalAiVerdict.CAUTION,
                headline = "Suspect cracked intake boot",
                summary = "Inspect ribs behind throttle body.",
                sourceApp = "Perplexity",
            ),
            checkedSteps = emptySet(),
            pinnedToVehicle = true,
        )

        val dossier = Vehicle360Synthesizer.buildDossier(
            input = Vehicle360BundleInput(
                vehicleLabel = "Honda Accord",
                vin = "1HGCM82633A004352",
                activeDtcs = dtcs,
                manualChunks = chunks,
                liveToolSnapshot = Vehicle360ToolSnapshot(
                    isObdConnected = true,
                    isSimulator = true,
                    rpm = 850.0,
                    coolantTempC = 91.0,
                    voltageV = 13.9,
                    ltftPercent = 16.4,
                    anomalyCount = 1,
                    anomalySummary = "Sustained Lean Mixture",
                    dynoPeakWhp = 148.0,
                    egtPeakC = 430.0,
                ),
                savedExternalAi = listOf(savedExt),
            ),
            caruspexRepository = caruspex,
            obdbRepository = obdb,
            opendbcRepository = opendbc,
        )

        assertTrue("Expected Caruspex active", dossier.sourceCoverage.first { it.name == "Caruspex" }.active)
        assertTrue("Expected Core DB active", dossier.sourceCoverage.first { it.name == "Core DB" }.active)
        assertTrue("Expected OBDb active", dossier.sourceCoverage.first { it.name == "OBDb" }.active)
        assertTrue("Expected opendbc active", dossier.sourceCoverage.first { it.name == "opendbc" }.active)
        assertTrue("Expected Manual PDF active", dossier.sourceCoverage.first { it.name == "Manual PDF" }.active)
        assertTrue("Expected External AI active", dossier.sourceCoverage.first { it.name == "External AI" }.active)
        assertTrue("Expected Workshop active", dossier.sourceCoverage.first { it.name == "Workshop" }.active)
        assertTrue("Health score should drop under lean+misfire faults", dossier.overallHealthScore < 85)
        assertFalse(dossier.pitWallFlag == PitWallFlag.STAY_OUT)
        assertTrue(dossier.nextActions.any { it.target == Vehicle360ToolTarget.RACE_ENGINEER_DTC })
        assertTrue(dossier.nextActions.any { it.target == Vehicle360ToolTarget.EXTERNAL_AI })

        val prompt = ExternalAiPromptBuilder.buildGroundedPrompt(
            vehicleLabel = dossier.vehicleLabel,
            rawVin = dossier.vin,
            maskVinSerial = true,
            dtcCode = "P0171",
            mode = ExternalAiSearchMode.DIAGNOSE_DTC,
            customQuestion = "",
            dossierContextBlock = dossier.buildExternalAiContextBlock("P0171"),
        )
        assertTrue("Prompt must mask last 6 VIN digits", prompt.contains("1HGCM82633AXXXXXX"))
        assertFalse("Prompt must NOT leak raw VIN serial", prompt.contains("1HGCM82633A004352"))
        assertTrue(prompt.contains("openobd_ext_ai_v1"))
        assertTrue(prompt.contains("P0171"))
    }

    @Test
    fun vehicle360Synthesizer_enrichesYearMakeOnlyLabelWithVinDecodedModel() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val caruspex = CaruspexRepository.create(ctx)
        val obdb = ObdbRepository(ctx)
        val opendbc = OpendbcRepository(ctx)

        val dossier = Vehicle360Synthesizer.buildDossier(
            input = Vehicle360BundleInput(
                vehicleLabel = "2003 Honda", // Missing model — must enrich from VIN!
                vin = "1HGCM82633A004352",
            ),
            caruspexRepository = caruspex,
            obdbRepository = obdb,
            opendbcRepository = opendbc,
        )

        assertTrue("Expected VIN-enriched Accord in label, got: ${dossier.vehicleLabel}", dossier.vehicleLabel.contains("Accord", ignoreCase = true))
        assertEquals("Honda", dossier.makeHint)
        assertTrue("Expected OBDb to match Accord repo, got: ${dossier.obdbMatches.map { it.repo }}", dossier.obdbMatches.any { it.repo.contains("Accord", ignoreCase = true) })
    }

    @Test
    fun repository_persistsChecklistAndDeletesExternalAiResults() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, OpenObdDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = OpenObdRepository(db.dao())
            val parsed = ExternalAiResultParser.parse(
                """{"schema":"openobd_ext_ai_v1","verdict":"CAUTION","headline":"Check MAF & boot","summary":"Lean trim.","checks":["Smoke test","Clean MAF"]}""",
                sourceAppHint = "ChatGPT",
            ).getOrThrow()

            val id = repo.saveExternalAiResult(
                vehicleLabel = "Honda Civic",
                vinPrefix = "1HGCM82633AXXXXXX",
                dtcCode = "P0171",
                searchMode = "DIAGNOSE_DTC",
                sourceApp = "ChatGPT",
                userQuery = "Lean code",
                rawResponse = "...",
                parsed = parsed,
            )
            var list = repo.externalAiResults.first()
            assertEquals(1, list.size)
            assertEquals("Check MAF & boot", list.first().parsed.headline)

            repo.updateExternalAiChecklist(id, setOf(0, 1))
            list = repo.externalAiResults.first()
            assertEquals(setOf(0, 1), list.first().checkedSteps)

            repo.deleteExternalAiResult(id)
            assertTrue(repo.externalAiResults.first().isEmpty())
        } finally {
            db.close()
        }
    }
}
