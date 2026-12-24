package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge
import com.example.openobd.domain.opendbc.DbcIndexEntry
import com.example.openobd.domain.opendbc.OpendbcParser
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpendbcIntegrationTest {

    @Test
    fun dbcParser_handlesIntelMotorolaSignedMuxEnumsAnd29BitIds() {
        val sampleDbc = """
            BO_ 344 ENGINE_DATA: 8 PCM
             SG_ ENGINE_RPM : 7|16@0+ (1,0) [0|8000] "rpm" EON
             SG_ COOLANT_TEMP : 16|8@1- (1,-40) [-40|215] "C" EON
             SG_ GEAR_MODE : 24|4@1+ (1,0) [0|15] "" EON
            BO_ 2564485390 EXT_DIAG: 8 PCM
             SG_ MUX_ID M : 0|2@1+ (1,0) [0|3] "" EON
             SG_ SIG_M0 m0 : 8|8@1+ (0.5,0) [0|127.5] "kPa" EON
             SG_ SIG_M1 m1 : 8|8@1+ (2,0) [0|510] "km/h" EON
            VAL_ 344 GEAR_MODE 0 "PARK" 1 "DRIVE" 2 "REVERSE" ;
            CM_ BO_ 344 "Powertrain engine telemetry";
        """.trimIndent()

        val dbc = OpendbcParser.parse("test_vehicle", sampleDbc)
        assertEquals(2, dbc.messageCount)
        assertEquals(6, dbc.totalSignals)
        assertEquals(1, dbc.valCount)

        // Motorola big-endian RPM: byte0=0x07, byte1=0xD0 -> 0x07D0 = 2000 rpm
        // Signed Intel byte2 = 0x82 (-126) -> -126 + (-40) = -166 C
        // VAL_ enum byte3 low nibble = 1 -> "DRIVE"
        val decoded = OpendbcParser.decodeFrame(dbc, "158", "07 D0 82 01 00 00 00 00")
        assertNotNull(decoded)
        assertEquals("ENGINE_DATA", decoded!!.messageName)
        assertEquals(2000.0, decoded.signals.first { it.name == "ENGINE_RPM" }.physicalValue, 1e-6)
        assertEquals("2000 rpm", decoded.signals.first { it.name == "ENGINE_RPM" }.formattedValue)
        assertEquals(-166.0, decoded.signals.first { it.name == "COOLANT_TEMP" }.physicalValue, 1e-6)
        assertEquals("DRIVE", decoded.signals.first { it.name == "GEAR_MODE" }.formattedValue)
        assertTrue(decoded.compactSummary(2).contains("ENGINE_RPM=2000 rpm"))

        // 29-bit extended ID (2568889486 = 0x98DAF10E -> masked 0x18DAF10E) + multiplexing
        val extMsg = dbc.messagesByAddress[0x18DAF10EL]
        assertNotNull(extMsg)
        assertTrue(extMsg!!.isExtended)

        val m0 = OpendbcParser.decodeMessage(extMsg, byteArrayOf(0x00, 0x14))
        assertTrue(m0.signals.any { it.name == "SIG_M0" && it.formattedValue == "10 kPa" })
        assertTrue(m0.signals.none { it.name == "SIG_M1" })

        val m1 = OpendbcParser.decodeMessage(extMsg, byteArrayOf(0x01, 0x14))
        assertTrue(m1.signals.any { it.name == "SIG_M1" && it.formattedValue == "40 km/h" })
        assertTrue(m1.signals.none { it.name == "SIG_M0" })
    }

    @Test
    fun opendbcRepository_syncsWithEtagRejectsCorruptAndBlocksTraversal() = runBlocking {
        val tmpDir = Files.createTempDirectory("opendbc_sync_test").toFile()
        try {
            val mode = AtomicReference("ok")
            val lastHeader = AtomicReference("")
            val validDbc = "BO_ 344 ENGINE_DATA: 8 PCM\n SG_ ENGINE_RPM : 7|16@0+ (1,0) [0|8000] \"rpm\" EON\n"
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    lastHeader.set(req.header("If-None-Match").orEmpty())
                    val (code, body, etag) = when (mode.get()) {
                        "ok" -> Triple(200, validDbc, "\"dbc-v1\"")
                        "304" -> Triple(304, "", "\"dbc-v1\"")
                        "corrupt" -> Triple(200, "not a dbc file", "\"dbc-bad\"")
                        "offline" -> throw IOException("No network")
                        else -> Triple(500, "err", "")
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message(if (code == 304) "Not Modified" else "OK")
                        .apply { if (etag.isNotEmpty()) header("ETag", etag) }
                        .body(body.toResponseBody("text/plain".toMediaType()))
                        .build()
                }
                .build()

            val repo = OpendbcRepository.createForTesting(tmpDir, client, "https://raw.test")
            assertNull(OpendbcRepository.sanitizeName("../evil"))
            val entry = DbcIndexEntry("honda_test", "Honda", "Honda Test", 1, 1, 0, false, "opendbc/dbc/honda_test.dbc")

            assertEquals(1, repo.syncDbcFromGitHub(entry).updated)
            assertEquals(1, repo.loadDbc("honda_test")!!.messageCount)

            mode.set("304")
            assertEquals(1, repo.syncDbcFromGitHub(entry).notModified)
            assertEquals("\"dbc-v1\"", lastHeader.get())

            mode.set("corrupt")
            val bad = repo.syncDbcFromGitHub(entry)
            assertEquals(1, bad.failed)
            assertTrue(bad.offlineFallback)
            assertEquals(1, repo.loadDbc("honda_test")!!.messageCount)

            mode.set("offline")
            val off = repo.syncDbcFromGitHub(entry)
            assertTrue(off.offlineFallback)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun bundledOpendbcAndUnifiedBridge_integrateAllThreeOfflineLibraries() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbcRepo = OpendbcRepository(context)
        val obdbRepo = ObdbRepository(context)

        val index = dbcRepo.loadIndex()
        assertEquals(92, index.totalDbcs)
        assertEquals(5_612, index.totalMessages)
        assertEquals(43_414, index.totalSignals)

        val civicDbc = dbcRepo.loadDbc("honda_civic_touring_2016_can_generated")
        assertNotNull(civicDbc)
        assertTrue(civicDbc!!.messageCount >= 35)
        assertTrue(civicDbc.totalSignals >= 250)

        val obdbCat = obdbRepo.loadCatalog().vehicles
        val match = UnifiedVehicleLibraryBridge.matchVehicle("Honda Civic", obdbCat, index.entries)
        assertTrue(match.isHondaOrAcura)
        assertTrue(match.obdbMatches.any { it.repo == "Honda-Civic" })
        assertTrue(match.dbcMatches.any { it.name.contains("honda_civic") })
    }
}
