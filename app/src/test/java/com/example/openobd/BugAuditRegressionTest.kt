package com.example.openobd

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.openobd.data.caruspex.CaruspexRepository
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.intelligence.DiagStageId
import com.example.openobd.domain.intelligence.OneClickDiagnosisEngine
import com.example.openobd.domain.intelligence.OneClickDiagnosisInput
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcDecoder
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcSeverityClassifier
import com.example.openobd.domain.pro.AutomationEngine
import com.example.openobd.domain.pro.CustomEcuParameter
import com.example.openobd.domain.pro.DiagnosticPlugin
import com.example.openobd.domain.pro.ObdScriptBridge
import com.example.openobd.domain.pro.PluginStep
import com.example.openobd.domain.pro.CanSignalDomain
import com.example.openobd.domain.pro.CanSignalDomainClassifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class BugAuditRegressionTest {

    @Test
    fun canSignalDomainClassifier_noFalseRadarHitsOnPowertrainWords() {
        assertEquals(
            CanSignalDomain.POWERTRAIN,
            CanSignalDomainClassifier.classifyMessage("POWERTRAIN_DATA", listOf("CAMSHAFT_POS", "ACCEL_PEDAL_PCT", "ENGINE_RPM")),
        )
        assertEquals(
            CanSignalDomain.POWERTRAIN,
            CanSignalDomainClassifier.classifyMessage("ENGINE_DATA", listOf("PEDAL_GAS", "THROTTLE_POS", "TORQUE_REQ")),
        )
        assertEquals(
            CanSignalDomain.RADAR_ADAS,
            CanSignalDomainClassifier.classifyMessage("RADAR_TARGET_1", listOf("REL_DIST", "REL_VEL")),
        )
        assertEquals(
            CanSignalDomain.RADAR_ADAS,
            CanSignalDomainClassifier.classifyMessage("ACC_CONTROL", listOf("LANE_DEPARTURE", "AEB_ACTIVE")),
        )
        assertEquals(
            CanSignalDomain.STEERING,
            CanSignalDomainClassifier.classifyMessage("STEERING_SENSORS", listOf("STEER_ANGLE", "STEER_TORQUE")),
        )
        assertEquals(
            CanSignalDomain.WHEEL_SPEED,
            CanSignalDomainClassifier.classifyMessage("WHEEL_SPEEDS", listOf("WHEEL_SPEED_FL", "WHEEL_SPEED_FR")),
        )
        assertEquals(
            CanSignalDomain.BODY_DOORS,
            CanSignalDomainClassifier.classifyMessage("DOOR_STATUS", listOf("DRIVER_DOOR_OPEN", "SEAT_BELT_LOCK")),
        )
    }

    @Test
    fun caruspexMultiWordSearch_matchesBrandAndModelAndNormalizesMaruti() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = CaruspexRepository.create(ctx)

        val accordGens = repo.searchGenerations("2003 Honda Accord", limit = 5)
        assertTrue("Expected Honda Accord generations for multi-word query", accordGens.isNotEmpty())
        assertTrue(accordGens.all { it.brand.equals("Honda", ignoreCase = true) })
        assertTrue("Must never leak literal 'null' string from JSON", accordGens.none { it.note == "null" || it.aliases == "null" })

        val swiftGens = repo.searchGenerations("Maruti Suzuki Swift", limit = 5)
        assertTrue("Expected Suzuki Swift generations for Maruti Suzuki Swift query", swiftGens.isNotEmpty())
        assertTrue(swiftGens.all { it.brand.equals("Suzuki", ignoreCase = true) })

        val accordGuides = repo.searchServiceGuides("Honda Accord")
        assertTrue("No literal 'null' in service guide fields", accordGuides.none { it.resets == "null" || it.market == "null" })
    }

    @Test
    fun oneClickDiagnosis_cleansEngineFromLabelAndReportsMatchedCaruspexGeneration() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val report = OneClickDiagnosisEngine.runFullDiagnosis(
            input = OneClickDiagnosisInput(
                vehicleProfile = VehicleProfile(
                    year = "2003",
                    make = "Honda",
                    model = "",
                    engine = "Gasoline",
                    vin = "1HGCM82633A004352",
                ),
            ),
            caruspexRepository = CaruspexRepository.create(ctx),
            obdbRepository = ObdbRepository(ctx),
            opendbcRepository = OpendbcRepository(ctx),
        )
        assertFalse("Should not wedge 'Gasoline' between make and model: ${report.vehicleLabel}", report.vehicleLabel.contains("Gasoline"))
        assertTrue("Expected Accord in label: ${report.vehicleLabel}", report.vehicleLabel.contains("Accord", ignoreCase = true))
        val cpxStage = report.stages.first { it.id == DiagStageId.CARUSPEX_INTEL }
        assertFalse("Caruspex stage must report >=1 matched generation, got: ${cpxStage.headline}", cpxStage.headline.startsWith("0 gen"))
    }

    @Test
    fun turkishLocale_doesNotCorruptProtocolHexOrDtcDecoding() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val dtcs = DtcDecoder.decodeResponse(DtcMode.STORED_03, "43 01 71 01 74 00 00")
            assertEquals(listOf("P0171", "P0174"), dtcs.map { it.code })

            val uds = DtcSeverityClassifier.decodeUds1902Response("59 02 FF C1 00 00 08")
            assertEquals(listOf("U0100"), uds.map { it.code })

            val param = CustomEcuParameter(
                id = "test_did",
                name = "Test",
                unit = "V",
                requestHex = "22f190",
                factor = 1.0,
                offset = 0.0,
                byteLength = 1,
            )
            assertEquals("2EF1900F", param.buildWritePreviewHex(15.0))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun automationEngine_rethrowsCancellationExceptionInsteadOfSwallowing() = runTest {
        val calls = mutableListOf<String>()
        val bridge = object : ObdScriptBridge {
            override suspend fun sendCommand(hexOrAt: String): String {
                calls.add(hexOrAt)
                if (hexOrAt == "STEP1") throw CancellationException("cancelled by user")
                return "OK"
            }

            override suspend fun readDtcsSummary(): String = ""
            override suspend fun clearDtcsGuarded(): String = ""
            override suspend fun readEcuInfoSummary(): String = ""
        }
        val plugin = DiagnosticPlugin(
            id = "cancel_test",
            name = "Cancel Test",
            vehicleScope = "ALL",
            description = "Verify cancellation stops execution",
            steps = listOf(
                PluginStep("Step 1", "STEP1"),
                PluginStep("Step 2", "STEP2"),
            ),
        )
        var cancelled = false
        try {
            AutomationEngine.runPlugin(plugin, bridge)
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue("CancellationException must propagate", cancelled)
        assertEquals("Must not execute STEP2 after cancellation", listOf("STEP1"), calls)
    }
}
