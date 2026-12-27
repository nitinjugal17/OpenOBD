package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.obd.AuditVerdict
import com.example.openobd.domain.obd.CaptureFrameEntry
import com.example.openobd.domain.obd.ComprehensiveSensorCatalog
import com.example.openobd.domain.obd.EcuModuleTarget
import com.example.openobd.domain.obd.LiveCaptureProtocolAnalyzer
import com.example.openobd.domain.obd.LiveCaptureReport
import com.example.openobd.domain.obd.PidId
import com.example.openobd.domain.obd.SensorDecodeStatus
import com.example.openobd.domain.transport.BleAdapterProfileCatalog
import com.example.openobd.domain.transport.BleAdapterType
import com.example.openobd.domain.transport.BleLinkDiagnostics
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.TransportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCaptureAndBleGuideTest {

    @Test
    fun adapterCatalog_resolvesEveryMajorBleUsbWifiCanAndDemoType() {
        val kw = BleAdapterProfileCatalog.resolve(
            ObdDevice("ble:1", "KONNWEI KW903", "AA:BB", TransportType.BLE, matchedSignature = "KW903")
        )
        assertEquals(BleAdapterType.KONNWEI_BLE, kw.type)
        assertFalse(kw.supportsAtmaMonitor)
        assertTrue(kw.osPairingRule.contains("DO NOT pair", ignoreCase = true))

        val vgate = BleAdapterProfileCatalog.resolve(
            ObdDevice("ble:2", "IOS-Vlink", "AA:CC", TransportType.BLE, matchedSignature = "VLINK")
        )
        assertEquals(BleAdapterType.VGATE_VLINKER, vgate.type)
        assertTrue(vgate.supportsAtmaMonitor)

        val veepeak = BleAdapterProfileCatalog.resolve(
            ObdDevice("ble:3", "VEEPEAK", "AA:DD", TransportType.BLE)
        )
        assertEquals(BleAdapterType.VEEPEAK_BLE, veepeak.type)

        val obdlink = BleAdapterProfileCatalog.resolve(
            ObdDevice("ble:4", "OBDLink CX", "AA:EE", TransportType.BLE, matchedSignature = "OBDLINK")
        )
        assertEquals(BleAdapterType.OBDLINK_STN, obdlink.type)
        assertTrue(obdlink.serviceUuidHint.contains("6E400001"))

        val carista = BleAdapterProfileCatalog.resolve(
            ObdDevice("ble:5", "CARISTA", "AA:FF", TransportType.BLE)
        )
        assertEquals(BleAdapterType.CARISTA_BLE, carista.type)

        val genericByUuid = BleAdapterProfileCatalog.resolve(
            device = ObdDevice("ble:6", "BLE Serial Device", "11:22", TransportType.BLE),
            serviceUuid = "0000ffe0-0000-1000-8000-00805f9b34fb",
        )
        assertEquals(BleAdapterType.GENERIC_HM10_ELM, genericByUuid.type)

        val usb = BleAdapterProfileCatalog.resolve(
            ObdDevice("usb:/dev/bus/usb/001/002", "USB ELM327 (CH340)", "USB 1A86:7523", TransportType.USB)
        )
        assertEquals(BleAdapterType.USB_SERIAL_OTG, usb.type)

        val wifi = BleAdapterProfileCatalog.resolve(
            ObdDevice("wifi:192.168.0.10:35000", "Wi-Fi OBD-II", "192.168.0.10:35000", TransportType.WIFI)
        )
        assertEquals(BleAdapterType.WIFI_TCP_ELM, wifi.type)

        val sim = BleAdapterProfileCatalog.resolve(
            ObdDevice("sim://elm", "Virtual ELM327", "SIM", TransportType.SIMULATOR)
        )
        assertEquals(BleAdapterType.SIMULATOR_DEMO, sim.type)

        // Every profile must have complete setup steps, hardware checklist, and library references
        for (p in BleAdapterProfileCatalog.allProfiles()) {
            assertTrue("${p.type} needs setup steps", p.setupSteps.size >= 3)
            assertTrue("${p.type} needs hardware list", p.hardwareNeeded.isNotEmpty())
            assertTrue("${p.type} needs libraries list", p.librariesUsed.size >= 5)
        }
    }

    @Test
    fun protocolDecoder_handlesAllStandardAndAutoElmCodes() {
        val a6 = LiveCaptureProtocolAnalyzer.decodeProtocolCode("A6", "AUTO, ISO 15765-4 (CAN 11/500)")
        assertEquals("6", a6.code)
        assertTrue(a6.isAutoDetected)
        assertEquals("500 kbps", a6.bitrate)
        assertTrue(a6.name.contains("11-bit"))

        val p7 = LiveCaptureProtocolAnalyzer.decodeProtocolCode("7", "ISO 15765-4 (CAN 29/500)")
        assertEquals("7", p7.code)
        assertFalse(p7.isAutoDetected)
        assertTrue(p7.vehicleNotes.contains("Honda", ignoreCase = true))

        val p3 = LiveCaptureProtocolAnalyzer.decodeProtocolCode("3", "ISO 9141-2")
        assertEquals("K-Line", p3.busType)
        val p5 = LiveCaptureProtocolAnalyzer.decodeProtocolCode("5", "ISO 14230-4 (KWP FAST)")
        assertEquals("K-Line", p5.busType)
        val pA = LiveCaptureProtocolAnalyzer.decodeProtocolCode("A", "SAE J1939")
        assertEquals("J1939", pA.busType)
        val p0 = LiveCaptureProtocolAnalyzer.decodeProtocolCode("", "")
        assertEquals("0", p0.code)
    }

    @Test
    fun sensorAudit_crossChecksBothParsersAcrossAllCorePids() {
        val samples = mapOf(
            PidId.ENGINE_LOAD to "410440",          // 25.1%
            PidId.COOLANT_TEMP to "410580",         // 88 C
            PidId.STFT_BANK1 to "410680",           // +0.0%
            PidId.LTFT_BANK1 to "410784",           // +3.1%
            PidId.MAP to "410B22",                  // 34 kPa
            PidId.RPM to "410C0D20",                // 840 rpm
            PidId.SPEED to "410D00",                // 0 km/h
            PidId.IAT to "410F48",                  // 32 C
            PidId.MAF to "4110011D",                // 2.85 g/s
            PidId.THROTTLE to "411120",             // 12.5%
            PidId.CONTROL_MODULE_VOLTAGE to "414236B0", // 14.00 V
        )
        for ((pid, reply) in samples) {
            val check = LiveCaptureProtocolAnalyzer.auditSensorResponse(pid, reply, 42L, UnitSystem.METRIC)
            assertEquals("Expected PASS for ${pid.command} ($reply), got ${check.verdict}: ${check.note}", AuditVerdict.PASS, check.verdict)
        }

        val lowVolt = LiveCaptureProtocolAnalyzer.auditSensorResponse(PidId.CONTROL_MODULE_VOLTAGE, "41422904", 30L)
        assertEquals(AuditVerdict.WARN, lowVolt.verdict)
        assertTrue(lowVolt.note.contains("Low voltage", ignoreCase = true))

        val noData = LiveCaptureProtocolAnalyzer.auditSensorResponse(PidId.MAF, "NO DATA", 150L)
        assertEquals(AuditVerdict.NO_DATA, noData.verdict)

        val neg = LiveCaptureProtocolAnalyzer.auditSensorResponse(PidId.RPM, "7F0112", 40L)
        assertEquals(AuditVerdict.ERROR, neg.verdict)
        assertEquals("NEG_7F", LiveCaptureProtocolAnalyzer.classifyReplyStatus("7F 01 12"))
    }

    @Test
    fun comprehensiveCatalog_ignoresSecondaryEcuNoDataWhenPrimaryValid() {
        val mixed = "7E8 04 41 0C 0D 20\n7E9 NO DATA"
        assertFalse(
            "Valid 7E8 reply must NOT be dropped due to 7E9 NO DATA",
            ComprehensiveSensorCatalog.isNegativeOrEmpty(mixed),
        )
        val rec = ComprehensiveSensorCatalog.decodeMode01(
            unit = EcuModuleTarget("ECM", "Engine", "Powertrain", "7E0", "7E8", supportsObdModes = true),
            pidByte = 0x0C,
            rawResponse = mixed,
            unitSystem = UnitSystem.METRIC,
        )
        assertNotNull(rec)
        assertEquals(SensorDecodeStatus.DECODED, rec?.status)
        assertEquals("840", rec?.decodedValue)
    }

    @Test
    fun liveCaptureReport_formatsShareableSummaryWithGattDiagnostics() {
        val rep = LiveCaptureReport(
            adapterName = "KONNWEI KW903",
            transportLabel = "BLE",
            adapterVersion = "ELM327 v1.5",
            batteryVoltageV = 14.1,
            protocolSpec = LiveCaptureProtocolAnalyzer.decodeProtocolCode("A6", "AUTO, ISO 15765-4"),
            supportedPidCount = 34,
            bleDiagnostics = BleLinkDiagnostics(
                serviceUuid = "0000fff0-0000-1000-8000-00805f9b34fb",
                writeCharUuid = "0000fff2-0000-1000-8000-00805f9b34fb",
                notifyCharUuid = "0000fff1-0000-1000-8000-00805f9b34fb",
                writeMode = "WRITE_DEFAULT",
                notifyMode = "NOTIFY",
                negotiatedMtuPayload = 20,
                cccdEnabled = true,
                txBytes = 64,
                rxBytes = 128,
            ),
            frames = listOf(CaptureFrameEntry(1L, "010C", "410C0D20", 48L, "OK")),
            sensorChecks = listOf(LiveCaptureProtocolAnalyzer.auditSensorResponse(PidId.RPM, "410C0D20", 48L)),
        )
        val txt = rep.buildShareReportText()
        assertTrue(txt.contains("KONNWEI KW903"))
        assertTrue(txt.contains("0000fff0"))
        assertTrue(txt.contains("840 rpm"))
        assertTrue(txt.contains("PASS"))
    }
}
