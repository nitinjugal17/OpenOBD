package com.example.openobd

import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.AnomalySeverity
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.export.SessionExportFormat
import com.example.openobd.domain.export.SessionExportFormatter
import com.example.openobd.domain.export.SessionExportPayload
import com.example.openobd.domain.export.SessionLogBuffer
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTelemetryExporterTest {

    private fun samplePayload(): SessionExportPayload = SessionExportPayload(
        exportedAtMs = 1_700_000_010_000L,
        sessionStartedAtMs = 1_700_000_000_000L,
        unitSystem = UnitSystem.METRIC,
        vehicleTitle = "2022 Tata Nexon EV / Turbo",
        vin = "MAT627001N1234567",
        manufacturer = "Tata Motors",
        protocolName = "ISO 15765-4 CAN (11-bit)",
        adapterName = "OpenOBD BLE (BLE)",
        connectionLabel = "CONNECTED",
        samples = listOf(
            VehicleHealthSnapshot(
                timestampMs = 1_700_000_000_000L,
                rpm = 850.0,
                speedKmh = 0.0,
                coolantTempC = 88.0,
                mapKpa = 36.0,
                mafGramsPerSec = 3.2,
                throttlePercent = 12.0,
                stftPercent = 1.5,
                ltftPercent = -0.8,
                voltageV = 14.1,
            ),
            VehicleHealthSnapshot(
                timestampMs = 1_700_000_005_000L,
                rpm = 3200.0,
                speedKmh = 100.0,
                coolantTempC = 92.0,
                mapKpa = 165.0,
                mafGramsPerSec = 42.5,
                throttlePercent = 85.0,
                stftPercent = -2.3,
                ltftPercent = 0.4,
                voltageV = 14.0,
            ),
        ),
        dtcs = listOf(
            DtcRecord(
                code = "P0171",
                mode = DtcMode.STORED_03,
                description = "System Too Lean, \"Bank 1\"",
                system = "Fuel Trim",
            )
        ),
        anomalies = listOf(
            AnomalyAlert(
                ruleId = "lean_drift",
                severity = AnomalySeverity.WARNING,
                title = "Fuel Trim Drift",
                summary = "Sustained positive correction",
                evidenceReading = "+16.2%",
                triggeredAtMs = 1_700_000_003_000L,
            )
        ),
    )

    @Test
    fun buildJson_containsValidSchemaMetadataDtcsAndTelemetry() {
        val raw = SessionExportFormatter.buildJson(samplePayload())
        val root = Json.parseToJsonElement(raw).jsonObject
        val metadata = root["metadata"]!!.jsonObject
        val summary = root["summary"]!!.jsonObject
        val dtcs = root["dtcs"]!!.jsonArray
        val telemetry = root["telemetry"]!!.jsonArray

        assertEquals("MAT627001N1234567", metadata["vin"]!!.jsonPrimitive.content)
        assertEquals("METRIC", metadata["unitSystem"]!!.jsonPrimitive.content)
        assertEquals(2, summary["telemetrySampleCount"]!!.jsonPrimitive.content.toInt())
        assertEquals(1, summary["dtcCount"]!!.jsonPrimitive.content.toInt())
        assertEquals("P0171", dtcs[0].jsonObject["code"]!!.jsonPrimitive.content)
        assertEquals(2, telemetry.size)
        // Confirm metric/imperial conversions exist inside each telemetry record
        assertEquals("62.14", telemetry[1].jsonObject["speedMph"]!!.jsonPrimitive.content)
        assertEquals("197.6", telemetry[1].jsonObject["coolantTempF"]!!.jsonPrimitive.content)
    }

    @Test
    fun buildCsv_includesTelemetryHeaderEscapedDtcAppendixAndMetadata() {
        val csv = SessionExportFormatter.buildCsv(samplePayload())
        val lines = csv.lines()
        assertTrue(lines.first().startsWith("timestamp_iso,elapsed_s,rpm,speed_kmh,speed_mph"))
        assertTrue(csv.contains("DTC_CODE,DTC_MODE,DTC_SYSTEM,DTC_DESCRIPTION"))
        // RFC-4180 escaping for comma and embedded quotes in DTC description
        assertTrue(csv.contains("\"System Too Lean, \"\"Bank 1\"\"\""))
        assertTrue(csv.contains("ANOMALY_ID,SEVERITY,TITLE,EVIDENCE,SUMMARY"))
        assertTrue(csv.contains("vin,MAT627001N1234567"))
        assertTrue(csv.contains("sample_count,2"))
    }

    @Test
    fun buildCsv_emptyDtcsWritesClearNoneRow() {
        val empty = SessionExportPayload(dtcs = emptyList(), samples = emptyList())
        val csv = SessionExportFormatter.buildCsv(empty)
        assertTrue(csv.contains("NONE,ALL,Diagnostic,No active or pending DTCs recorded"))
        assertTrue(csv.contains("sample_count,0"))
    }

    @Test
    fun sessionLogBuffer_capsAndResetsProperly() {
        val buffer = SessionLogBuffer(maxSamples = 3)
        repeat(5) { idx ->
            buffer.ingest(VehicleHealthSnapshot(timestampMs = 1000L + idx * 1000L, rpm = 1000.0 + idx))
        }
        assertEquals(3, buffer.size())
        assertEquals(1000L, buffer.sessionStartedAtMs())
        assertEquals(1002.0, buffer.snapshot().first().rpm!!, 0.01)
        assertEquals(1004.0, buffer.snapshot().last().rpm!!, 0.01)

        buffer.reset()
        assertEquals(0, buffer.size())
        assertEquals(null, buffer.sessionStartedAtMs())
    }

    @Test
    fun buildFileName_createsSafeExtensionSpecificName() {
        val name = SessionExportFormatter.buildFileName(SessionExportFormat.JSON, "Honda Civic Type-R!", 1_700_000_000_000L)
        assertTrue(name.startsWith("openobd_honda_civic_type_r_"))
        assertTrue(name.endsWith(".json"))
    }
}
