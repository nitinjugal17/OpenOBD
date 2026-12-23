package com.example.openobd

import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.DtcSeverity
import com.example.openobd.domain.obd.DtcSeverityClassifier
import com.example.openobd.domain.obd.EcuModuleScanResult
import com.example.openobd.domain.obd.EcuModuleScanStatus
import com.example.openobd.domain.obd.FullVehicleScanReport
import com.example.openobd.domain.obd.ModuleDtcFinding
import com.example.openobd.domain.obd.MultiEcuScannerCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiEcuScanTest {

    private fun dtc(code: String, mode: DtcMode = DtcMode.STORED_03) =
        DtcRecord(code = code, mode = mode, description = "Test $code", system = "Test")

    @Test
    fun classify_assignsExpectedSeveritiesAndPendingDowngrade() {
        assertEquals(DtcSeverity.CRITICAL, DtcSeverityClassifier.classify(dtc("P0217"), "ECM").first)
        assertEquals(DtcSeverity.CRITICAL, DtcSeverityClassifier.classify(dtc("P0300", DtcMode.PENDING_07), "ECM").first)
        assertEquals(DtcSeverity.CRITICAL, DtcSeverityClassifier.classify(dtc("B0001"), "SRS").first)
        assertEquals(DtcSeverity.CRITICAL, DtcSeverityClassifier.classify(dtc("C0035"), "ABS").first)
        assertEquals(DtcSeverity.CRITICAL, DtcSeverityClassifier.classify(dtc("U0100"), "BCM").first)

        assertEquals(DtcSeverity.HIGH, DtcSeverityClassifier.classify(dtc("P0562", DtcMode.STORED_03), "ECM").first)
        assertEquals(DtcSeverity.MODERATE, DtcSeverityClassifier.classify(dtc("P0562", DtcMode.PENDING_07), "ECM").first)
        assertEquals(DtcSeverity.HIGH, DtcSeverityClassifier.classify(dtc("P0700"), "TCM").first)
        assertEquals(DtcSeverity.MODERATE, DtcSeverityClassifier.classify(dtc("P0420"), "ECM").first)
        assertEquals(DtcSeverity.INFO, DtcSeverityClassifier.classify(dtc("B1000"), "HVAC").first)
    }

    @Test
    fun decodeUds1902Response_decodesConfirmedAndPendingMultiDtcs() {
        // 59 02 FF + C003500 08 (confirmed) + P056200 04 (pending)
        val raw = "59 02 FF 40 35 00 08 05 62 00 04"
        val dtcs = DtcSeverityClassifier.decodeUds1902Response(raw)
        assertEquals(2, dtcs.size)
        assertEquals("C0035", dtcs[0].code)
        assertEquals(DtcMode.STORED_03, dtcs[0].mode)
        assertEquals("P0562", dtcs[1].code)
        assertEquals(DtcMode.PENDING_07, dtcs[1].mode)
    }

    @Test
    fun decodeUds1902Response_cleanResponseReturnsEmpty() {
        assertTrue(DtcSeverityClassifier.decodeUds1902Response("5902FF").isEmpty())
        assertTrue(DtcSeverityClassifier.decodeUds1902Response("NO DATA").isEmpty())
    }

    @Test
    fun report_computesHealthScoreAndCountsCorrectly() {
        val ecm = MultiEcuScannerCatalog.DEFAULT_MODULES.first { it.id == "ECM" }
        val abs = MultiEcuScannerCatalog.DEFAULT_MODULES.first { it.id == "ABS" }
        val tcm = MultiEcuScannerCatalog.DEFAULT_MODULES.first { it.id == "TCM" }
        val bms = MultiEcuScannerCatalog.DEFAULT_MODULES.first { it.id == "BMS" }

        val report = FullVehicleScanReport(
            vehicleLabel = "Test Car",
            protocolName = "ISO 15765-4 CAN",
            modules = listOf(
                EcuModuleScanResult(
                    module = ecm,
                    status = EcuModuleScanStatus.FAULTS_FOUND,
                    findings = listOf(ModuleDtcFinding("ECM", ecm.name, dtc("P0562"), DtcSeverity.HIGH, "Check charging")),
                    responseMs = 120,
                ),
                EcuModuleScanResult(
                    module = abs,
                    status = EcuModuleScanStatus.FAULTS_FOUND,
                    findings = listOf(ModuleDtcFinding("ABS", abs.name, dtc("C0035"), DtcSeverity.CRITICAL, "Check sensor")),
                    responseMs = 95,
                ),
                EcuModuleScanResult(module = tcm, status = EcuModuleScanStatus.CLEAN, responseMs = 80),
                EcuModuleScanResult(module = bms, status = EcuModuleScanStatus.NO_RESPONSE, responseMs = 1200),
            ),
        )

        assertEquals(3, report.respondingCount)
        assertEquals(1, report.cleanCount)
        assertEquals(2, report.faultModuleCount)
        assertEquals(1, report.criticalCount)
        assertEquals(1, report.highCount)
        assertEquals(100 - 28 - 14, report.healthScore)

        val text = report.buildShareReportText()
        assertTrue(text.contains("CRITICAL | C0035"))
        assertTrue(text.contains("HIGH | P0562"))
        assertTrue(text.contains("Check sensor"))
    }
}
