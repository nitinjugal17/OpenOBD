package com.example.openobd

import com.example.openobd.data.wiring.WiringDiagramRepository
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.wiring.WireCheckStatus
import com.example.openobd.domain.wiring.WiringDiagnosticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WiringDiagnosticsEngineTest {

    private val profile = VehicleProfile(year = "2018", make = "Honda", model = "Civic", engine = "1.5T")

    @Test
    fun healthyObdTelemetryProducesPassChecksAndHighScore() {
        val snap = VehicleHealthSnapshot(rpm = 820.0, voltageV = 14.2, coolantTempC = 88.0)
        val report = WiringDiagnosticsEngine.analyze(
            snapshot = snap,
            isConnected = true,
            protocolName = "ISO 15765-4 CAN (11 bit ID, 500 kbaud)",
            dtcs = emptyList(),
            vehicleProfile = profile,
            savedDmmValues = mapOf(
                "dlc_batt_v" to 12.6,
                "can_term_ohm" to 60.0,
                "cgnd_ohm" to 0.1,
                "sgnd_ohm" to 0.15,
            ),
        )

        val byId = report.circuitChecks.associateBy { it.id }
        assertEquals(16, report.pinStates.size)
        assertEquals(WireCheckStatus.PASS, byId["power_bplus"]?.status)
        assertEquals(WireCheckStatus.PASS, byId["charging_loop"]?.status)
        assertEquals(WireCheckStatus.PASS, byId["ground_bus"]?.status)
        assertEquals(WireCheckStatus.PASS, byId["can_hs_bus"]?.status)
        assertTrue(report.healthScore >= 85)
        assertTrue(report.openSourceLinks.size >= 5)
    }

    @Test
    fun lowVoltageAndNetworkAndRefDtcsFlagFaults() {
        val snap = VehicleHealthSnapshot(rpm = 1200.0, voltageV = 11.2)
        val dtcs = listOf(
            DtcRecord("U0100", DtcMode.STORED_03, "Lost Communication With ECM/PCM A", "Network"),
            DtcRecord("P0641", DtcMode.STORED_03, "Sensor Reference Voltage A Circuit Open", "Powertrain"),
        )
        val report = WiringDiagnosticsEngine.analyze(
            snapshot = snap,
            isConnected = true,
            protocolName = "ISO 15765-4 CAN",
            dtcs = dtcs,
            vehicleProfile = profile,
        )

        val byId = report.circuitChecks.associateBy { it.id }
        assertEquals(WireCheckStatus.FAULT, byId["power_bplus"]?.status)
        assertEquals(WireCheckStatus.FAULT, byId["charging_loop"]?.status)
        assertEquals(WireCheckStatus.FAULT, byId["can_hs_bus"]?.status)
        assertEquals(WireCheckStatus.FAULT, byId["sensor_ref_5v"]?.status)
        assertEquals(WireCheckStatus.FAULT, report.overallStatus)
        assertTrue(report.suggestedSearchQuery.contains("CAN", ignoreCase = true))
    }

    @Test
    fun dmmStepsEvaluatePassWarnAndFaultThresholds() {
        val steps = WiringDiagnosticsEngine.defaultDmmSteps(
            mapOf(
                "can_term_ohm" to 60.0,
                "cgnd_ohm" to 0.15,
                "sgnd_ohm" to 2.5,
            )
        ).associateBy { it.id }

        assertEquals(WireCheckStatus.PASS, steps["can_term_ohm"]?.evaluate())
        assertEquals(WireCheckStatus.PASS, steps["cgnd_ohm"]?.evaluate())
        assertEquals(WireCheckStatus.FAULT, steps["sgnd_ohm"]?.evaluate())

        val openCan = WiringDiagnosticsEngine.defaultDmmSteps(
            mapOf("can_term_ohm" to 120.0)
        ).associateBy { it.id }
        assertEquals(WireCheckStatus.FAULT, openCan["can_term_ohm"]?.evaluate())
    }

    @Test
    fun parseCommonsResponsePrefersPngThumbForSvgAndStripsHtml() {
        val sampleJson = """
            {
              "query": {
                "pages": {
                  "101": {
                    "title": "File:CAN_bus_topology_diagram.svg",
                    "imageinfo": [
                      {
                        "mime": "image/svg+xml",
                        "url": "https://upload.wikimedia.org/wikipedia/commons/a/ab/CAN_bus.svg",
                        "thumburl": "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/CAN_bus.svg/960px-CAN_bus.svg.png",
                        "descriptionurl": "https://commons.wikimedia.org/wiki/File:CAN_bus_topology_diagram.svg",
                        "extmetadata": {
                          "LicenseShortName": { "value": "CC BY-SA 4.0" },
                          "Artist": { "value": "<a href=\"https://example.org\">Jane &amp; Doe</a>" },
                          "ImageDescription": { "value": "<b>High-speed</b> CAN bus 120&#039; ohm termination." }
                        }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = WiringDiagramRepository.parseCommonsResponse(sampleJson)
        assertEquals(1, parsed.size)
        val item = parsed.first()
        assertEquals("CAN bus topology diagram", item.title)
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/CAN_bus.svg/960px-CAN_bus.svg.png",
            item.imageUrl,
        )
        assertEquals("CC BY-SA 4.0", item.license)
        assertEquals("Jane & Doe", item.author)
        assertEquals("High-speed CAN bus 120' ohm termination.", item.description)
    }
}
