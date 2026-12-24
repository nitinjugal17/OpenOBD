package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.domain.obdb.ObdbCommandDef
import com.example.openobd.domain.obdb.ObdbEnumValue
import com.example.openobd.domain.obdb.ObdbSignalDecoder
import com.example.openobd.domain.obdb.ObdbSignalDef
import com.example.openobd.domain.obdb.ObdbSignalFormat
import com.example.openobd.domain.obdb.ObdbYearFilter
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ObdbIntegrationTest {

    @Test
    fun bitExtractorAndScaling_matchOfficialObdbPythonReference() {
        // Unsigned MSB-first + scaling + clamp
        val socSig = ObdbSignalDef(
            id = "SOC", name = "State of Charge",
            fmt = ObdbSignalFormat(bix = 8, len = 8, mul = 100.0, div = 255.0, min = 0.0, max = 100.0, unit = "percent"),
        )
        val soc = ObdbSignalDecoder.decodeSignal(socSig, byteArrayOf(0x00, 0x80.toByte()))
        assertEquals(50.196, soc.numericValue!!, 1e-2)
        assertTrue(soc.formattedValue.endsWith("%"))

        // Signed 16-bit two's complement with bytes LSB-first (blsb=true)
        // Raw bytes [0xF6, 0xFF] reversed -> [0xFF, 0xF6] = -10 -> div 10 = -1.0 A
        val currSig = ObdbSignalDef(
            id = "CURR", name = "Current",
            fmt = ObdbSignalFormat(bix = 0, len = 16, blsb = true, sign = true, div = 10.0, min = -200.0, max = 200.0, unit = "amps"),
        )
        val curr = ObdbSignalDecoder.decodeSignal(currSig, byteArrayOf(0xF6.toByte(), 0xFF.toByte()))
        assertEquals(-1.0, curr.numericValue!!, 1e-6)
        assertEquals("-1 A", curr.formattedValue)

        // nullmax sentinel returns null value with isNullBound=true
        val nullSig = ObdbSignalDef(
            id = "TEMP", name = "Temp",
            fmt = ObdbSignalFormat(bix = 0, len = 8, add = -40.0, min = -40.0, max = 215.0, nullmax = 215.0, unit = "celsius"),
        )
        val nullReading = ObdbSignalDecoder.decodeSignal(nullSig, byteArrayOf(0xFF.toByte()))
        assertNull(nullReading.numericValue)
        assertTrue(nullReading.isNullBound)
        assertEquals("N/A", nullReading.formattedValue)

        // Enum mapping
        val gearSig = ObdbSignalDef(
            id = "GEAR", name = "Gear",
            fmt = ObdbSignalFormat(
                bix = 0, len = 8,
                map = mapOf("0" to ObdbEnumValue("PARK", "Park"), "1" to ObdbEnumValue("D1", "Drive 1")),
            ),
        )
        val gear = ObdbSignalDecoder.decodeSignal(gearSig, byteArrayOf(0x01))
        assertEquals("D1", gear.formattedValue)
        assertEquals("Drive 1", gear.enumValue?.description)
    }

    @Test
    fun canHeaderResolutionAndYearSelection_matchSchemaSpec() {
        val cmd29 = ObdbCommandDef(hdr = "DA01", rax = "01", service = "22", pidHex = "2028")
        assertEquals("18DA01F1" to "18DAF101", ObdbSignalDecoder.resolveCanHeaders(cmd29))

        val cmd29FullRax = ObdbCommandDef(hdr = "DA10", rax = "18DAF110", service = "22", pidHex = "2610")
        assertEquals("18DA10F1" to "18DAF110", ObdbSignalDecoder.resolveCanHeaders(cmd29FullRax))

        val cmd11 = ObdbCommandDef(hdr = "7E0", rax = "7E8", service = "01", pidHex = "0C")
        assertEquals("7E0" to "7E8", ObdbSignalDecoder.resolveCanHeaders(cmd11))

        val variants = listOf("default.json", "2012-2020.json", "2018-2020.json")
        assertEquals("2018-2020.json", ObdbSignalDecoder.selectVariantFile(variants, 2019))
        assertEquals("2012-2020.json", ObdbSignalDecoder.selectVariantFile(variants, 2015))
        assertEquals("default.json", ObdbSignalDecoder.selectVariantFile(variants, 2024))

        val filter = ObdbYearFilter(from = 2023)
        assertFalse(filter.matches(2022))
        assertTrue(filter.matches(2025))
    }

    @Test
    fun dynamicSync_handles200_304_corruptJson_rateLimit_offline_andPathSafety() = runBlocking {
        val tmpDir = Files.createTempDirectory("obdb_sync_test").toFile()
        try {
            val mode = java.util.concurrent.atomic.AtomicReference("ok_v1")
            val lastIfNoneMatch = java.util.concurrent.atomic.AtomicReference("")
            val apiCalls = AtomicInteger(0)

            val validV1 = """{"notice":"test","commands":[{"hdr":"DA01","rax":"01","cmd":{"22":"202A"},"freq":1,"futureField":123,"signals":[{"id":"SOC","name":"State of charge","fmt":{"bix":0,"len":8,"max":100,"unit":"percent"}}]}]}"""
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val url = req.url.toString()
                    lastIfNoneMatch.set(req.header("If-None-Match").orEmpty())
                    val (code, body, etag) = when {
                        url.contains("/orgs/OBDb/repos") -> {
                            apiCalls.incrementAndGet()
                            when (mode.get()) {
                                "rate_limit" -> Triple(403, """{"message":"rate limit"}""", "")
                                "offline" -> throw IOException("No network")
                                else -> Triple(
                                    200,
                                    """[{"name":"Test-EV","default_branch":"main","updated_at":"2026-12-25T00:00:00Z","size":120,"archived":false,"license":{"key":"cc-by-sa-4.0"}}]""",
                                    "\"cat-etag-1\"",
                                )
                            }
                        }
                        url.contains("/signalsets/v3/default.json") -> when (mode.get()) {
                            "ok_v1" -> Triple(200, validV1, "\"sig-etag-1\"")
                            "not_modified" -> Triple(304, "", "\"sig-etag-1\"")
                            "corrupt" -> Triple(200, "{not valid json", "\"sig-etag-bad\"")
                            "offline" -> throw IOException("Offline")
                            else -> Triple(500, "err", "")
                        }
                        else -> Triple(404, "not found", "")
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 304) "Not Modified" else "OK")
                        .apply { if (etag.isNotEmpty()) header("ETag", etag) }
                        .header("X-RateLimit-Remaining", if (code == 403) "0" else "59")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()

            val repo = ObdbRepository.createForTesting(tmpDir, client, "https://api.test", "https://raw.test")

            // 1. Path traversal rejected
            assertNull(ObdbRepository.sanitizeSegment("../etc"))
            assertNull(ObdbRepository.sanitizeVariant("bad.txt"))
            assertTrue(repo.syncVehicleSignalSet("../evil").failed == 1)

            // 2. Catalog sync succeeds and records ETag
            val catRes = repo.syncCatalogFromGitHub(forceFull = false)
            assertEquals(1, catRes.updated)
            assertEquals(1, apiCalls.get())
            assertEquals("Test-EV", repo.loadCatalog().vehicles.single().repo)

            // 3. Vehicle signalset 200 OK validates + writes + caches (ignoring unknown futureField)
            val s1 = repo.syncVehicleSignalSet("Test-EV")
            assertEquals(1, s1.updated)
            val parsed = repo.loadSignalSet("Test-EV")
            assertNotNull(parsed)
            assertEquals(1, parsed!!.totalSignals)

            // 4. Subsequent sync sends If-None-Match and honors 304 Not Modified
            mode.set("not_modified")
            val s304 = repo.syncVehicleSignalSet("Test-EV")
            assertEquals("\"sig-etag-1\"", lastIfNoneMatch.get())
            assertEquals(1, s304.notModified)

            // 5. Corrupt upstream JSON is rejected WITHOUT overwriting working offline copy
            mode.set("corrupt")
            val sBad = repo.syncVehicleSignalSet("Test-EV")
            assertEquals(1, sBad.failed)
            assertTrue(sBad.offlineFallback)
            assertEquals(1, repo.loadSignalSet("Test-EV")!!.totalSignals)

            // 6. Rate-limit & offline gracefully fall back
            mode.set("rate_limit")
            val catRL = repo.syncCatalogFromGitHub(forceFull = true)
            assertTrue(catRL.offlineFallback)
            assertEquals(0, catRL.rateLimitRemaining)

            mode.set("offline")
            val sOff = repo.syncVehicleSignalSet("Test-EV")
            assertTrue(sOff.offlineFallback)
            assertEquals(1, repo.loadSignalSet("Test-EV")!!.totalSignals)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun bundledAssets_load940VehiclesAnd17StarterSignalSetsOffline() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ObdbRepository(context)
        val catalog = repo.loadCatalog()
        assertEquals(940, catalog.vehicles.size)
        assertTrue(catalog.vehicles.any { it.repo == "Honda-Civic" })
        assertTrue(catalog.vehicles.any { it.repo == "Toyota-Tacoma" })

        val meta = repo.loadMetadata()
        assertEquals(17, meta.records.size)

        val civic = repo.loadSignalSet("Honda-Civic")
        assertNotNull(civic)
        assertEquals(266, civic!!.commands.size)
        assertEquals(437, civic.totalSignals)
        assertTrue(civic.notice!!.contains("CC BY-SA 4.0"))

        val prius = repo.loadSignalSet("Toyota-Prius")
        assertNotNull(prius)
        assertEquals(286, prius!!.commands.size)

        assertTrue(ObdbSignalDecoder.isAllowedReadService("22"))
        assertFalse(ObdbSignalDecoder.isAllowedReadService("2E"))
        assertFalse(ObdbSignalDecoder.isAllowedReadService("31"))
    }
}
