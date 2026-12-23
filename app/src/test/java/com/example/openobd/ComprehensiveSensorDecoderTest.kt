package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.obd.AllUnitsSensorReport
import com.example.openobd.domain.obd.ComprehensiveSensorCatalog
import com.example.openobd.domain.obd.EcuModuleTarget
import com.example.openobd.domain.obd.ObdPidRegistry
import com.example.openobd.domain.obd.SensorDecodeStatus
import com.example.openobd.domain.obd.SensorSourceType
import com.example.openobd.domain.obd.UnitSensorScanSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ComprehensiveSensorDecoderTest {

    private val ecm = EcuModuleTarget(
        id = "ECM",
        name = "Engine Control Module",
        category = "Powertrain",
        txHeader = "7E0",
        rxHeader = "7E8",
        supportsObdModes = true,
    )

    private val bcm = EcuModuleTarget(
        id = "BCM",
        name = "Body Control Module",
        category = "Body",
        txHeader = "7C0",
        rxHeader = "7C8",
        supportsObdModes = false,
    )

    @Test
    fun decodesExtendedMode01MetricAndImperial() {
        val coolantMetric = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x05, "410582", UnitSystem.METRIC)
        assertNotNull(coolantMetric)
        assertEquals(SensorDecodeStatus.DECODED, coolantMetric!!.status)
        assertEquals("90", coolantMetric.decodedValue)
        assertEquals("°C", coolantMetric.unit)

        val coolantImperial = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x05, "410582", UnitSystem.IMPERIAL)
        assertNotNull(coolantImperial)
        assertEquals("194", coolantImperial!!.decodedValue)
        assertEquals("°F", coolantImperial.unit)

        val fuelPressMetric = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x0A, "410A78", UnitSystem.METRIC)
        assertNotNull(fuelPressMetric)
        assertEquals(SensorDecodeStatus.DECODED, fuelPressMetric!!.status)
        assertEquals("360", fuelPressMetric.decodedValue)
        assertEquals("kPa", fuelPressMetric.unit)

        val fuelPressImperial = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x0A, "410A78", UnitSystem.IMPERIAL)
        assertEquals("psi", fuelPressImperial!!.unit)

        val demandTorque = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x61, "41618F", UnitSystem.METRIC)
        assertNotNull(demandTorque)
        assertEquals(SensorDecodeStatus.DECODED, demandTorque!!.status)
        assertEquals("18", demandTorque.decodedValue)
        assertEquals("%", demandTorque.unit)

        val fuelRate = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x5E, "415E00A0", UnitSystem.METRIC)
        assertNotNull(fuelRate)
        assertEquals(SensorDecodeStatus.DECODED, fuelRate!!.status)
        assertEquals("8.00", fuelRate.decodedValue)
        assertEquals("L/h", fuelRate.unit)
    }

    @Test
    fun decodesUdsAsciiAndMirrorsF4xxToMode01() {
        val hwHex = "HW-REV-C3".toByteArray(Charsets.US_ASCII).joinToString("") { "%02X".format(it) }
        val hw = ComprehensiveSensorCatalog.decodeUdsDid(ecm, "F191", "62F191$hwHex", UnitSystem.METRIC)
        assertNotNull(hw)
        assertEquals(SensorDecodeStatus.DECODED, hw!!.status)
        assertEquals(SensorSourceType.UDS_22, hw.sourceType)
        assertEquals("HW-REV-C3", hw.decodedValue)

        // 22F405 mirrors Mode 01 PID 05 (coolant temp: 0x82 = 130 -> 90 °C)
        val mirrored = ComprehensiveSensorCatalog.decodeUdsDid(ecm, "F405", "62F40582", UnitSystem.METRIC)
        assertNotNull(mirrored)
        assertEquals(SensorDecodeStatus.DECODED, mirrored!!.status)
        assertEquals("90", mirrored.decodedValue)
        assertEquals("°C", mirrored.unit)
    }

    @Test
    fun flagsUnmappedMode01AndVendorUdsDidAsUndecodedWithCandidates() {
        val unmappedPid = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x5F, "415F01A4", UnitSystem.METRIC)
        assertNotNull(unmappedPid)
        assertEquals(SensorDecodeStatus.UNDECODED, unmappedPid!!.status)
        assertEquals("01 A4", unmappedPid.payloadHex)
        assertEquals(2, unmappedPid.byteCount)
        assertTrue(unmappedPid.undecodedReason!!.contains("015F"))
        assertTrue(unmappedPid.candidateInterpretations.any { it.contains("UInt16BE: 420") })
        assertTrue(unmappedPid.candidateInterpretations.any { it.contains("Bits:") })

        val asciiDid = ComprehensiveSensorCatalog.decodeUdsDid(ecm, "3456", "62345654455354", UnitSystem.METRIC)
        assertNotNull(asciiDid)
        assertEquals(SensorDecodeStatus.UNDECODED, asciiDid!!.status)
        assertTrue(asciiDid.candidateInterpretations.any { it.contains("ASCII: \"TEST\"") })

        val bcmVendorDid = ComprehensiveSensorCatalog.decodeUdsDid(bcm, "4010", "62401003C8", UnitSystem.METRIC)
        assertNotNull(bcmVendorDid)
        assertEquals(SensorDecodeStatus.UNDECODED, bcmVendorDid!!.status)
        assertTrue(bcmVendorDid.candidateInterpretations.any { it.contains("UInt16BE: 968") })
    }

    @Test
    fun flagsShortPayloadAsUndecoded() {
        // RPM (010C) requires at least 2 bytes; send only 1 byte
        val shortRpm = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x0C, "410C1A", UnitSystem.METRIC)
        assertNotNull(shortRpm)
        assertEquals(SensorDecodeStatus.UNDECODED, shortRpm!!.status)
        assertTrue(shortRpm.undecodedReason!!.contains("Short payload"))
        assertTrue(shortRpm.candidateInterpretations.isNotEmpty())
    }

    @Test
    fun simulatorBitmasksExposeExtendedAndUnmappedPids() {
        val m00 = ObdPidRegistry.parseSupportedPidsBitmask(0x00, "41009E7F8013")
        val m20 = ObdPidRegistry.parseSupportedPidsBitmask(0x20, "41208003A001")
        val m40 = ObdPidRegistry.parseSupportedPidsBitmask(0x40, "414044048017")
        val m60 = ObdPidRegistry.parseSupportedPidsBitmask(0x60, "4160C4000000")

        assertTrue(m00.contains(0x0A))
        assertTrue(m00.contains(0x0E))
        assertTrue(m00.contains(0x20))
        assertTrue(m20.contains(0x2F))
        assertTrue(m20.contains(0x33))
        assertTrue(m20.contains(0x40))
        assertTrue(m40.contains(0x5C))
        assertTrue(m40.contains(0x5E))
        assertTrue(m40.contains(0x5F)) // unmapped vendor PID
        assertTrue(m40.contains(0x60))
        assertTrue(m60.contains(0x61))
        assertTrue(m60.contains(0x62))
        assertTrue(m60.contains(0x66)) // unmapped multi-sensor PID
    }

    @Test
    fun buildsCoverageSummaryShareTextJsonAndCsv() {
        val decoded = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x05, "410582", UnitSystem.METRIC)!!
        val undecoded = ComprehensiveSensorCatalog.decodeMode01(ecm, 0x5F, "415F01A4", UnitSystem.METRIC)!!
        val report = AllUnitsSensorReport(
            vehicleLabel = "2020 Test Car",
            protocolName = "ISO 15765-4",
            units = listOf(
                UnitSensorScanSummary(
                    unitId = "ECM",
                    unitName = "Engine Control Module",
                    txHeader = "7E0",
                    rxHeader = "7E8",
                    responded = true,
                    supportedPidCount = 2,
                    decodedCount = 1,
                    undecodedCount = 1,
                    responseMs = 18L,
                    protocolNote = "Mode 01 + UDS 22",
                )
            ),
            sensors = listOf(decoded, undecoded),
        )

        assertEquals(50, report.decodeCoveragePct)
        assertEquals(1, report.decodedSensors.size)
        assertEquals(1, report.undecodedSensors.size)
        assertEquals(1, report.respondingUnits.size)

        val share = report.buildShareReportText()
        assertTrue(share.contains("UNDECODED SENSORS FOR FURTHER ANALYSIS"))
        assertTrue(share.contains("015F"))
        assertTrue(share.contains("01 A4"))

        val json = report.buildExportJson()
        assertTrue(json.contains("\"decodeCoveragePct\": 50"))
        assertTrue(json.contains("\"undecodedCount\": 1"))

        val csv = report.buildExportCsv()
        assertTrue(csv.lines().first().startsWith("unit_id,tx_header"))
        assertEquals(3, csv.lines().size) // header + 2 rows

        val aiPrompt = report.buildAiAnalysisPrompt(undecoded)
        assertTrue(aiPrompt.contains("015F"))
        assertTrue(aiPrompt.contains("01 A4"))
    }
}
