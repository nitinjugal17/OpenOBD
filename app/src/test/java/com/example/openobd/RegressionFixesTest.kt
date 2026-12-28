package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.settings.SettingsRepository
import com.example.openobd.domain.ai.CloudAiProvider
import com.example.openobd.domain.anomaly.MetricStats
import com.example.openobd.domain.obd.DtcDecoder
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.VinAndEcuDecoder
import com.example.openobd.domain.pro.AutomationEngine
import com.example.openobd.domain.pro.EcuDatabaseEngine
import com.example.openobd.domain.pro.ObdScriptBridge
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RegressionFixesTest {

    @Test
    fun dtcDecoder_handlesMultiFrameIsoTpAndRejectsNegativeResponses() {
        val multiFrame = "00A\r0: 43 03 01 71 03 00\r1: 03 02 00 00"
        val dtcs = DtcDecoder.decodeResponse(DtcMode.STORED_03, multiFrame)
        assertEquals(listOf("P0171", "P0300", "P0302"), dtcs.map { it.code })

        assertTrue(DtcDecoder.decodeResponse(DtcMode.STORED_03, "7F 03 22").isEmpty())
        assertTrue(DtcDecoder.decodeResponse(DtcMode.PENDING_07, "7F0747").isEmpty())
    }

    @Test
    fun vinAndEcuDecoder_decodesCompactAts0MultiFrameCvnAndRejectsNegativeResponse() {
        val ats0MultiFrame = "014\r0:490601A1B2\r1:C3D4"
        assertEquals("A1B2C3D4", VinAndEcuDecoder.decodeMode09Cvn(ats0MultiFrame))
        assertNull(VinAndEcuDecoder.decodeMode09Cvn("7F 09 11"))
        assertNull(VinAndEcuDecoder.decodeMode09Cvn("NO DATA"))
    }

    @Test
    fun clearDtcs_rejectsNegativeResponsesAndErrorsContaining44() = runBlocking {
        suspend fun runClear(reply: String): Boolean {
            val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
            engine.attachTransport(
                FakeObdTransport { cmd ->
                    when (cmd) {
                        "04" -> reply
                        "ATRV" -> "12.6V"
                        else -> "NO DATA"
                    }
                }
            )
            val (report, _, _) = engine.performFullDtcCleanupAndSync(clearLocked = false) {}
            engine.release()
            return report.outcome != com.example.openobd.domain.obd.DtcCleanupOutcome.CLEAR_FAILED
        }

        assertTrue(runClear("44"))
        assertTrue(runClear("7E8 01 44"))
        assertFalse(runClear("7F 04 22"))
        assertFalse(runClear("7F 04 44"))
        assertFalse(runClear("ERROR 44"))
        assertFalse(runClear("NO DATA"))
    }

    @Test
    fun dpfAdaptationReset_abortsWhenExtendedSessionIsRejected() = runBlocking {
        val sentCommands = mutableListOf<String>()
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 500L, maxRetries = 0)
        engine.attachTransport(
            FakeObdTransport { cmd ->
                sentCommands.add(cmd)
                when (cmd) {
                    "1003" -> "7F1012"
                    else -> "OK"
                }
            }
        )
        val (ok, msg) = engine.executeDpfAdaptationReset(settingsLocked = false)
        engine.release()
        assertFalse(ok)
        assertTrue(msg.contains("1003"))
        assertFalse(sentCommands.contains("31010F02"))
    }

    @Test
    fun automationEngine_handlesHugeRangeSafely() = runTest {
        val bridge = object : ObdScriptBridge {
            override suspend fun sendCommand(hexOrAt: String) = "OK"
            override suspend fun readDtcsSummary() = ""
            override suspend fun clearDtcsGuarded() = ""
            override suspend fun readEcuInfoSummary() = ""
        }
        val logs = AutomationEngine.executePyScript(
            """
            for i in range(9999999999999999):
                print("tick", i)
            """.trimIndent(),
            bridge,
        )
        assertTrue(logs.isEmpty())
    }

    @Test
    fun metricStatsFormat_usesUsDecimalSeparatorRegardlessOfDefaultLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val text = MetricStats(min = 1.25, max = 3.75, avg = 2.5).format(2)
            assertEquals("min 1.25 / avg 2.50 / max 3.75", text)
        } finally {
            Locale.setDefault(original)
        }
    }

    private class FakeObdTransport(
        private val responder: (String) -> String,
    ) : ObdTransport {
        override val device = ObdDevice("fake://1", "Fake", "00:00", TransportType.SIMULATOR)
        override val connectionState: StateFlow<ConnectionState> = MutableStateFlow(ConnectionState.CONNECTED)
        private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 16)
        override val incomingData: Flow<String> = _incoming

        override suspend fun connect() = Unit
        override suspend fun disconnect() = Unit
        override suspend fun sendCommand(rawCommand: String) {
            withTimeout(2_000L) {
                _incoming.subscriptionCount.first { it > 0 }
            }
            _incoming.emit("${responder(rawCommand.trim().uppercase())}\r>")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class RegressionFixesRobolectricTest {

    @Test
    fun settingsRepository_isolatesApiKeysPerProvider() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(ctx)
        repo.updateProvider(CloudAiProvider.GEMINI)
        repo.updateCloudCredentials("gemini-secret", CloudAiProvider.GEMINI.defaultBaseUrl, CloudAiProvider.GEMINI.defaultModel)

        repo.updateProvider(CloudAiProvider.OPENAI_COMPATIBLE)
        assertEquals("", repo.settings.value.cloudApiKey)

        repo.updateCloudCredentials("openai-secret", "https://api.openai.com/v1", "gpt-4o-mini")
        assertEquals("openai-secret", repo.settings.value.cloudApiKey)

        repo.updateProvider(CloudAiProvider.GEMINI)
        assertEquals("gemini-secret", repo.settings.value.cloudApiKey)

        // Cleanup
        repo.clearApiKey()
        repo.updateProvider(CloudAiProvider.OPENAI_COMPATIBLE)
        repo.clearApiKey()
    }

    @Test
    fun ecuDatabaseEngine_blocksPathTraversalEntries() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.xml"))
            zos.write("<Target Name=\"Evil\"/>".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("safe/legit.xml"))
            zos.write("<Target Name=\"SafeEcu\"><Requests/></Target>".toByteArray())
            zos.closeEntry()
        }
        val res = EcuDatabaseEngine.importArchiveOrXml(ctx, bos.toByteArray(), "mixed.zip")
        assertTrue(res.warnings.any { it.contains("Blocked unsafe archive entry") })
        assertTrue(res.documents.any { it.ecuName == "SafeEcu" })
        assertFalse(res.documents.any { it.ecuName == "Evil" })
    }
}
