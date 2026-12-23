package com.example.openobd

import com.example.openobd.domain.obd.DpfAshStatus
import com.example.openobd.domain.obd.DpfDecoder
import com.example.openobd.domain.obd.DpfHealthLevel
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.DtcSeverity
import com.example.openobd.domain.obd.DtcSeverityClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DpfDiagnosticsTest {

    @Test
    fun decodeDiffPressureKpa_standardPid7A_decodesAccurately() {
        // 18.4 kPa -> ((18.4 + 327.68) * 100) = 34608 = 0x8730
        val dp = DpfDecoder.decodeDiffPressureKpa("41 7A 01 87 30 00 00")
        assertNotNull(dp)
        assertEquals(18.4, dp!!, 0.05)
    }

    @Test
    fun decodeDiffPressureKpa_invalidOrNoData_returnsNull() {
        assertNull(DpfDecoder.decodeDiffPressureKpa("NO DATA"))
        assertNull(DpfDecoder.decodeDiffPressureKpa("7F 01 12"))
    }

    @Test
    fun decodeDpfTempsC_parsesInletAndOutletSensors() {
        // inlet 285.0°C -> (285 + 40) * 10 = 3250 = 0x0CB2
        // outlet 262.0°C -> (262 + 40) * 10 = 3020 = 0x0BCC
        val (inlet, outlet) = DpfDecoder.decodeDpfTempsC("41 7C 03 0C B2 0B CC")
        assertNotNull(inlet)
        assertNotNull(outlet)
        assertEquals(285.0, inlet!!, 0.1)
        assertEquals(262.0, outlet!!, 0.1)
    }

    @Test
    fun decodeEgtTempC_parsesBank1Sensor1() {
        // 610.0°C -> (610 + 40) * 10 = 6500 = 0x1964
        val egt = DpfDecoder.decodeEgtTempC("41 78 01 19 64")
        assertNotNull(egt)
        assertEquals(610.0, egt!!, 0.1)
    }

    @Test
    fun decodePercentDid_parsesSootLoadPercentage() {
        // 199 / 255 * 100 ≈ 78.04%
        val pct = DpfDecoder.decodePercentDid("62 20 14 C7", listOf("622014"))
        assertNotNull(pct)
        assertEquals(78.04, pct!!, 0.1)
    }

    @Test
    fun decodeAshAndDistance_parsesGramsAndKilometers() {
        // ash 34.2g -> 342 = 0x0156, dist 612 km -> 0x0264
        val (ash, dist) = DpfDecoder.decodeAshAndDistance("62 20 15 01 56 02 64")
        assertNotNull(ash)
        assertNotNull(dist)
        assertEquals(34.2, ash!!, 0.05)
        assertEquals(612.0, dist!!, 0.5)
    }

    @Test
    fun dpfHealthLevel_classifiesAcrossThresholds() {
        assertEquals(DpfHealthLevel.UNSUPPORTED, DpfSnapshot(supported = false, isDieselEngine = false).healthLevel)
        assertEquals(DpfHealthLevel.OPTIMAL, DpfSnapshot(supported = true, sootLoadPct = 14.0, diffPressureKpa = 3.2).healthLevel)
        assertEquals(DpfHealthLevel.MODERATE, DpfSnapshot(supported = true, sootLoadPct = 48.0, diffPressureKpa = 8.0).healthLevel)
        assertEquals(DpfHealthLevel.HIGH_SOOT, DpfSnapshot(supported = true, sootLoadPct = 78.0, diffPressureKpa = 18.4).healthLevel)
        assertEquals(DpfHealthLevel.CRITICAL_BLOCKED, DpfSnapshot(supported = true, sootLoadPct = 91.0, diffPressureKpa = 28.0).healthLevel)
        assertEquals(DpfHealthLevel.CRITICAL_BLOCKED, DpfSnapshot(supported = true, sootLoadPct = 50.0, diffPressureKpa = 26.0).healthLevel)
    }

    @Test
    fun evaluatePreconditions_passesWhenStationaryWarmAndClean() {
        val checks = DpfDecoder.evaluatePreconditions(
            coolantTempC = 88.0,
            speedKmh = 0.0,
            batteryVoltageV = 13.8,
            activeDtcs = listOf(
                DtcRecord("P2002", DtcMode.STORED_03, "DPF Efficiency Below Threshold", "Exhaust")
            ),
            sootLoadPct = 78.0,
        )
        assertTrue(checks.filter { it.isBlocker }.all { it.passed })
    }

    @Test
    fun evaluatePreconditions_blocksWhenMovingColdLowVoltOrCriticalDtc() {
        val checks = DpfDecoder.evaluatePreconditions(
            coolantTempC = 45.0,
            speedKmh = 25.0,
            batteryVoltageV = 11.7,
            activeDtcs = listOf(
                DtcRecord("P0217", DtcMode.STORED_03, "Engine Overtemperature", "Cooling")
            ),
            sootLoadPct = 78.0,
        )
        assertFalse(checks.first { it.id == "speed" }.passed)
        assertFalse(checks.first { it.id == "coolant" }.passed)
        assertFalse(checks.first { it.id == "voltage" }.passed)
        assertFalse(checks.first { it.id == "dtcs" }.passed)
    }

    @Test
    fun dtcSeverityClassifier_prioritizesDpfFaultsCorrectly() {
        val p2463 = DtcSeverityClassifier.classify(DtcRecord("P2463", DtcMode.STORED_03, "DPF Soot", "Exhaust"))
        val p242f = DtcSeverityClassifier.classify(DtcRecord("P242F", DtcMode.STORED_03, "DPF Ash", "Exhaust"))
        val p2002 = DtcSeverityClassifier.classify(DtcRecord("P2002", DtcMode.STORED_03, "DPF Efficiency", "Exhaust"))

        assertEquals(DtcSeverity.HIGH, p2463.first)
        assertEquals(DtcSeverity.HIGH, p242f.first)
        assertEquals(DtcSeverity.MODERATE, p2002.first)
        assertTrue(p2463.second.contains("DPF", ignoreCase = true) || p2463.second.contains("regen", ignoreCase = true))
    }

    @Test
    fun ashStatus_andRemainingGrams_classifyAcrossThresholds() {
        assertEquals(DpfAshStatus.UNKNOWN, DpfSnapshot(supported = true, ashMassGrams = null).ashStatus)
        val low = DpfSnapshot(supported = true, ashMassGrams = 14.0)
        assertEquals(DpfAshStatus.LOW, low.ashStatus)
        assertEquals(56.0, low.remainingAshGrams!!, 0.05)

        val mod = DpfSnapshot(supported = true, ashMassGrams = 34.2)
        assertEquals(DpfAshStatus.MODERATE, mod.ashStatus)
        assertEquals(35.8, mod.remainingAshGrams!!, 0.05)

        val soon = DpfSnapshot(supported = true, ashMassGrams = 50.0)
        assertEquals(DpfAshStatus.SERVICE_SOON, soon.ashStatus)
        assertEquals(20.0, soon.remainingAshGrams!!, 0.05)

        val full = DpfSnapshot(supported = true, ashMassGrams = 72.0)
        assertEquals(DpfAshStatus.FULL_REPLACE, full.ashStatus)
        assertEquals(0.0, full.remainingAshGrams!!, 0.01)
    }
}
