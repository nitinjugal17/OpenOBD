package com.example.openobd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.wiring.BranchIsolationStatus
import com.example.openobd.domain.wiring.ContinuityTestEngine
import com.example.openobd.domain.wiring.ContinuityTestScenario
import com.example.openobd.domain.wiring.WireCheckStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinuityTestEngineTest {

    @Test
    fun fiveVoltShortIsolatedWhenMapSensorUnplugRestoresRail() {
        val readings = mapOf(
            "ref_batt_base" to 12.6,
            "ref_ecu_out" to 1.8,
            "ref_sensor_end" to 1.75,
        )
        val branches = mapOf(
            "TPS (Throttle)" to 1.8,
            "MAP Sensor" to 5.01,
        )

        val evaluatedBranches = ContinuityTestEngine.evaluateBranchIsolation(1.8, branches)
            .associateBy { it.sensorName }
        assertEquals(BranchIsolationStatus.RAIL_STILL_LOW, evaluatedBranches["TPS (Throttle)"]?.status)
        assertEquals(BranchIsolationStatus.RAIL_RECOVERED_CULPRIT, evaluatedBranches["MAP Sensor"]?.status)

        val verdict = ContinuityTestEngine.diagnose(
            scenario = ContinuityTestScenario.SENSOR_REF_5V,
            stepReadings = readings,
            branchReadings = branches,
            snapshot = VehicleHealthSnapshot(rpm = 0.0, voltageV = 12.6, mapKpa = 10.0),
            isConnected = true,
            dtcs = listOf(DtcRecord("P0641", DtcMode.STORED_03, "Sensor Ref A Circuit", "Powertrain")),
        )
        assertEquals(WireCheckStatus.FAULT, verdict.severity)
        assertEquals("MAP Sensor", verdict.culpritSensor)
        assertTrue(verdict.headline.contains("MAP Sensor"))
        assertTrue(verdict.obdCorrelations.isNotEmpty())
    }

    @Test
    fun fiveVoltHarnessDropComputesExactLossAndFlagsFault() {
        val verdict = ContinuityTestEngine.diagnose(
            scenario = ContinuityTestScenario.SENSOR_REF_5V,
            stepReadings = mapOf(
                "ref_batt_base" to 12.6,
                "ref_ecu_out" to 5.00,
                "ref_sensor_end" to 4.10,
                "ref_wire_drop" to 0.90,
            ),
            branchReadings = emptyMap(),
            snapshot = null,
            isConnected = false,
            dtcs = emptyList(),
        )
        assertEquals(WireCheckStatus.FAULT, verdict.severity)
        assertEquals(0.90, verdict.computedDropV ?: 0.0, 0.01)
        assertTrue(verdict.headline.contains("voltage drop", ignoreCase = true))
    }

    @Test
    fun sensorGroundReturnDropFlagsHighResistanceFault() {
        val verdict = ContinuityTestEngine.diagnose(
            scenario = ContinuityTestScenario.SENSOR_GROUND_RETURN,
            stepReadings = mapOf("sg_return_drop" to 0.65),
            branchReadings = emptyMap(),
            snapshot = null,
            isConnected = false,
            dtcs = emptyList(),
        )
        assertEquals(WireCheckStatus.FAULT, verdict.severity)
        assertEquals(0.65, verdict.computedDropV ?: 0.0, 0.01)
    }

    @Test
    fun canContinuityPassWhenHealthyAndFaultWhenOpenBranch() {
        val passVerdict = ContinuityTestEngine.diagnose(
            scenario = ContinuityTestScenario.CAN_CONTINUITY,
            stepReadings = mapOf(
                "can_term_pair" to 60.0,
                "can_h_gnd_iso" to 5000.0,
                "can_h_bias" to 2.7,
                "can_l_bias" to 2.3,
            ),
            branchReadings = emptyMap(),
            snapshot = null,
            isConnected = true,
            dtcs = emptyList(),
        )
        assertEquals(WireCheckStatus.PASS, passVerdict.severity)

        val openVerdict = ContinuityTestEngine.diagnose(
            scenario = ContinuityTestScenario.CAN_CONTINUITY,
            stepReadings = mapOf("can_term_pair" to 120.0),
            branchReadings = emptyMap(),
            snapshot = null,
            isConnected = true,
            dtcs = emptyList(),
        )
        assertEquals(WireCheckStatus.FAULT, openVerdict.severity)
    }

    @Test
    fun liveObdCuesFlagLowMapAndRefDtcs() {
        val cues = ContinuityTestEngine.extractObdSensorCues(
            snapshot = VehicleHealthSnapshot(rpm = 0.0, voltageV = 12.4, mapKpa = 8.0, throttlePercent = 0.1, mafGramsPerSec = 0.0),
            isConnected = true,
            dtcs = listOf(DtcRecord("P0641", DtcMode.STORED_03, "Sensor Ref Voltage A", "Powertrain")),
        ).associateBy { it.id }

        assertEquals(WireCheckStatus.PASS, cues["obd_voltage"]?.status)
        assertEquals(WireCheckStatus.FAULT, cues["obd_map"]?.status)
        assertEquals(WireCheckStatus.WARN, cues["obd_tps"]?.status)
        assertEquals(WireCheckStatus.FAULT, cues["obd_ref_dtcs"]?.status)
    }

    @Test
    fun shareReportIncludesReadingsAndCulprit() {
        val readings = mapOf("ref_ecu_out" to 1.8, "ref_wire_drop" to 0.05)
        val branches = mapOf("MAP Sensor" to 5.0)
        val verdict = ContinuityTestEngine.diagnose(
            ContinuityTestScenario.SENSOR_REF_5V, readings, branches, null, false, emptyList()
        )
        val report = ContinuityTestEngine.buildShareReport(
            "2018 Honda Civic", ContinuityTestScenario.SENSOR_REF_5V, readings, branches, verdict
        )
        assertTrue(report.contains("2018 Honda Civic"))
        assertTrue(report.contains("MAP Sensor"))
        assertTrue(report.contains("1.80 V"))
    }
}
