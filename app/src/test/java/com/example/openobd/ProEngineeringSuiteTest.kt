package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.domain.pro.AutomationEngine
import com.example.openobd.domain.pro.CanFrameParser
import com.example.openobd.domain.pro.CustomEcuParameter
import com.example.openobd.domain.pro.CustomScreenCodec
import com.example.openobd.domain.pro.DoipProtocolHelper
import com.example.openobd.domain.pro.EcuDatabaseEngine
import com.example.openobd.domain.pro.I18nCatalogEngine
import com.example.openobd.domain.pro.Kwp2000Helper
import com.example.openobd.domain.pro.ObdScriptBridge
import com.example.openobd.domain.pro.ScreenRecorderBuffer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProEngineeringSuiteTest {

    @Test
    fun customParameter_decodesScaledResponseAndBuildsWriteFrame() {
        val rpmParam = CustomEcuParameter(
            name = "RPM",
            requestHex = "010C",
            byteOffset = 0,
            byteLength = 2,
            factor = 0.25,
            unit = "RPM",
        )
        // 0x1AF8 = 6904 -> * 0.25 = 1726 RPM
        val rpm = rpmParam.decodeRawResponse("41 0C 1A F8")
        assertNotNull(rpm)
        assertEquals(1726.0, rpm!!, 0.01)

        val udsParam = CustomEcuParameter(
            name = "DPF Soot",
            requestHex = "222014",
            byteOffset = 0,
            byteLength = 1,
            factor = 1.0,
            unit = "%",
        )
        assertEquals("2E201432", udsParam.buildWritePreviewHex(50.0))

        val encoded = CustomScreenCodec.encodeScreens(CustomScreenCodec.defaultScreens())
        val decoded = CustomScreenCodec.decodeScreens(encoded)
        assertTrue(decoded.isNotEmpty())
    }

    @Test
    fun screenRecorder_exportsCsvAndJson() {
        val recorder = ScreenRecorderBuffer()
        recorder.start("Powertrain")
        recorder.recordFrame("s1", mapOf("RPM" to 1200.0, "ECT" to 88.0))
        recorder.recordFrame("s1", mapOf("RPM" to 2400.0, "ECT" to 90.0))
        val session = recorder.snapshot()
        assertEquals(2, session.frames.size)
        assertTrue(session.toCsv().contains("1200.00"))
        assertTrue(session.toJson().contains("\"Powertrain\""))
    }

    @Test
    fun canFrameParser_parsesStandardFrameAndDetectsByteDeltas() {
        // ID=7E8, payload = 04 41 0C 1A F8 00 00 00 (8 bytes)
        val f1 = CanFrameParser.parseMonitorLine("7E804410C1AF8000000", emptyMap())
        assertNotNull(f1)
        assertEquals("7E8", f1!!.arbId)
        assertEquals(8, f1.dlc)
        val f2 = CanFrameParser.parseMonitorLine("7E804410C1BF8000000", mapOf("7E8" to f1))
        assertNotNull(f2)
        assertTrue(f2!!.deltaBytes.contains(3))
        assertTrue(CanFrameParser.exportFramesCsv(listOf(f1, f2)).contains("7E8"))
    }

    @Test
    fun doipAndKwp2000Helpers_buildValidProtocolFrames() {
        val vid = DoipProtocolHelper.buildVehicleIdRequest()
        assertEquals(8, vid.size)
        assertEquals(0x02.toByte(), vid[0])
        assertEquals(0xFD.toByte(), vid[1])

        val ra = DoipProtocolHelper.buildRoutingActivationRequest(0x0E80)
        assertEquals(15, ra.size)
        assertEquals(0x0E.toByte(), ra[8])
        assertEquals(0x80.toByte(), ra[9])

        val kwp = Kwp2000Helper.buildSetupCommands(Kwp2000Helper.InitMode.FAST_INIT, "10")
        assertTrue(kwp.contains("ATSP5"))
        assertTrue(kwp.contains("81"))
    }

    @Test
    fun ecuDatabaseEngine_importsSampleZipConvertsJsonAndExtractsGraphics() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val zipBytes = EcuDatabaseEngine.buildSampleEcuZipBytes()
        val res = EcuDatabaseEngine.importArchiveOrXml(ctx, zipBytes, "ecu.zip")
        assertEquals(2, res.documents.size)
        assertEquals(2, res.jsonFilesSaved.size)
        assertEquals(1, res.graphicsExtracted.size)
        assertTrue(res.documents.any { it.ecuName.contains("EMS3125") })
    }

    @Test
    fun automationEngine_runsPluginsAndPyCliScript() = runTest {
        val bridge = object : ObdScriptBridge {
            override suspend fun sendCommand(hexOrAt: String): String = when (hexOrAt.uppercase()) {
                "010C" -> "41 0C 0D 20"
                "0151" -> "41 51 04"
                "017A" -> "41 7A 01 87 30 00 00"
                "017C" -> "41 7C 03 0C B2 0B CC"
                "222014" -> "62 20 14 C7"
                "222015" -> "62 20 15 01 56 02 64"
                else -> "OK"
            }
            override suspend fun readDtcsSummary(): String = "P2002"
            override suspend fun clearDtcsGuarded(): String = "Cleared"
            override suspend fun readEcuInfoSummary(): String = "BS6 Diesel"
        }
        val dpfPlugin = AutomationEngine.builtInPlugins.first { it.id == "bs6_dpf_audit" }
        val report = AutomationEngine.runPlugin(dpfPlugin, bridge)
        assertTrue(report.allPassed)

        val script = """
            rpm = obd.read_pid("0C")
            print("RPM=", rpm)
            for i in range(2):
                print("tick", i)
        """.trimIndent()
        val logs = AutomationEngine.executePyScript(script, bridge)
        assertTrue(logs.any { it.text.contains("41 0C 0D 20") })
        assertTrue(logs.any { it.text.contains("tick 1") })
    }

    @Test
    fun i18nEngine_has15LanguagesParsesPoAndSupportsRtl() {
        assertEquals(15, I18nCatalogEngine.builtInCatalogs.size)
        assertTrue(I18nCatalogEngine.byCode("ar").isRtl)

        val arPo = I18nCatalogEngine.exportPoCatalog(I18nCatalogEngine.byCode("es"))
        val parsed = I18nCatalogEngine.parsePoCatalog(arPo)
        assertEquals("SUITE DE INGENIERÍA PRO", parsed["suite_title"]?.msgStr)

        val spanned = I18nCatalogEngine.htmlToAnnotatedString("<b>Ready</b> <i>CAN</i>")
        assertEquals("Ready CAN", spanned.text)
        assertTrue(spanned.spanStyles.isNotEmpty())
    }
}
