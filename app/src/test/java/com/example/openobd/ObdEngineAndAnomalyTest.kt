package com.example.openobd

import com.example.openobd.domain.ai.PartAnalysisParser
import com.example.openobd.domain.ai.PartCondition
import com.example.openobd.domain.ai.RepairGuideParser
import com.example.openobd.domain.anomaly.AnomalySeverity
import com.example.openobd.domain.anomaly.LiveAnomalyDetector
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.manual.ManualRetriever
import com.example.openobd.domain.obd.DtcDecoder
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.ObdPidRegistry
import com.example.openobd.domain.obd.PidId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdEngineAndAnomalyTest {

    @Test
    fun pidRegistryParsesCoreFormulasAccurately() {
        assertEquals(800.0, ObdPidRegistry.parseDouble(PidId.RPM, "410C0C80")!!, 0.01)
        assertEquals(65.0, ObdPidRegistry.parseDouble(PidId.SPEED, "410D41")!!, 0.01)
        assertEquals(90.0, ObdPidRegistry.parseDouble(PidId.COOLANT_TEMP, "410582")!!, 0.01)
        assertEquals(30.0, ObdPidRegistry.parseDouble(PidId.IAT, "410F46")!!, 0.01)
        assertEquals(3.50, ObdPidRegistry.parseDouble(PidId.MAF, "4110015E")!!, 0.01)
        assertEquals(14.1, ObdPidRegistry.parseDouble(PidId.CONTROL_MODULE_VOLTAGE, "41423714")!!, 0.01)
        assertEquals(14.2, ObdPidRegistry.parseAtrvVoltage("14.2V")!!, 0.01)
        assertEquals(0.0, ObdPidRegistry.parseDouble(PidId.STFT_BANK1, "410680")!!, 0.01)
        assertEquals(25.0, ObdPidRegistry.parseDouble(PidId.LTFT_BANK1, "4107A0")!!, 0.01)
    }

    @Test
    fun supportedPidBitmaskDecodesSimulatorMask() {
        val set = ObdPidRegistry.parseSupportedPidsBitmask(0x00, "41001E3B8001")
        assertTrue(0x04 in set)
        assertTrue(0x05 in set)
        assertTrue(0x06 in set)
        assertTrue(0x07 in set)
        assertTrue(0x0B in set)
        assertTrue(0x0C in set)
        assertTrue(0x0D in set)
        assertTrue(0x0F in set)
        assertTrue(0x10 in set)
        assertTrue(0x11 in set)
        assertTrue(0x20 in set)
    }

    @Test
    fun dtcDecoderHandlesModes03And07() {
        val stored = DtcDecoder.decodeResponse(DtcMode.STORED_03, "43010171")
        assertEquals(1, stored.size)
        assertEquals("P0171", stored[0].code)

        val pending = DtcDecoder.decodeResponse(DtcMode.PENDING_07, "470203000302")
        assertEquals(listOf("P0300", "P0302"), pending.map { it.code })
    }

    @Test
    fun anomalyDetectorTriggersAllFiveRuleFamilies() {
        val detector = LiveAnomalyDetector()

        // 1. Overheating
        val overheat = detector.ingest(
            VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 900.0, coolantTempC = 109.0, voltageV = 14.0)
        )
        assertTrue(overheat.any { it.ruleId == "COOLANT_OVERHEAT" && it.severity == AnomalySeverity.CRITICAL })

        // 2. Thermostat stuck open (> 8 min runtime, < 65°C)
        detector.reset()
        detector.setSimulatedRuntimeOverride(9L * 60_000L)
        val stat = detector.ingest(
            VehicleHealthSnapshot(timestampMs = 2_000L, rpm = 1200.0, coolantTempC = 57.0, voltageV = 14.1)
        )
        assertTrue(stat.any { it.ruleId == "THERMOSTAT_STUCK_OPEN" })

        // 3. Sustained lean fuel trim > +15% for > 10s
        detector.reset()
        detector.ingest(VehicleHealthSnapshot(timestampMs = 0L, rpm = 800.0, stftPercent = 12.0, ltftPercent = 9.0, voltageV = 14.0))
        val lean = detector.ingest(VehicleHealthSnapshot(timestampMs = 12_000L, rpm = 800.0, stftPercent = 12.0, ltftPercent = 9.0, voltageV = 14.0))
        assertTrue(lean.any { it.ruleId == "FUEL_TRIM_LEAN" })

        // 4. Charging system undercharge
        detector.reset()
        val alt = detector.ingest(VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 1200.0, voltageV = 12.5))
        assertTrue(alt.any { it.ruleId == "CHARGING_UNDER" && it.severity == AnomalySeverity.CRITICAL })

        // 5. MAF plausibility
        detector.reset()
        val maf = detector.ingest(VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 2500.0, engineLoadPercent = 55.0, mafGramsPerSec = 1.9))
        assertTrue(maf.any { it.ruleId == "MAF_PLAUSIBILITY" })

        // 6. Idle instability
        detector.reset()
        detector.ingest(VehicleHealthSnapshot(timestampMs = 1_000L, speedKmh = 0.0, coolantTempC = 88.0, throttlePercent = 11.0, rpm = 520.0))
        detector.ingest(VehicleHealthSnapshot(timestampMs = 2_000L, speedKmh = 0.0, coolantTempC = 88.0, throttlePercent = 11.0, rpm = 910.0))
        val idle = detector.ingest(VehicleHealthSnapshot(timestampMs = 3_000L, speedKmh = 0.0, coolantTempC = 88.0, throttlePercent = 11.0, rpm = 600.0))
        assertTrue(idle.any { it.ruleId == "IDLE_INSTABILITY" })
    }

    @Test
    fun manualRetrieverPrioritizesExactDtcAndPageCitation() {
        val chunks = listOf(
            ManualChunkItem(1, 1, "Factory Service Manual", 14, "Radio fuse location and clock reset procedure."),
            ManualChunkItem(2, 1, "Factory Service Manual", 142, "DTC P0171 System Too Lean: inspect PCV hose crack and intake boot. Clamp torque 4.5 Nm."),
        )
        val hits = ManualRetriever.retrieve(
            query = "torque spec for lean fix",
            dtcCodes = listOf("P0171"),
            anomalyTitles = listOf("Sustained Lean Mixture"),
            chunks = chunks,
        )
        assertNotNull(hits.firstOrNull())
        assertEquals(142, hits.first().pageNumber)
    }

    @Test
    fun repairGuideParserExtractsInteractiveChecklistSteps() {
        val sample = """
            ## Part / Issue Summary
            Cracked PCV breather hose causing lean trim.
            ## DIY Verification & Fix Checklist
            - [ ] Disconnect negative battery terminal before removing intake boot.
            - [ ] Inspect PCV hose 12261-0V020 for splits or oil residue.
            - [ ] Torque intake band clamps to spec and re-scan DTCs.
        """.trimIndent()
        val steps = RepairGuideParser.extractChecklistSteps(sample)
        assertEquals(3, steps.size)
        assertTrue(steps[1].text.contains("12261-0V020"))
    }

    @Test
    fun partAnalysisParserExtractsMarkingAndMatchesRepairManual() {
        val raw = """
            ```json
            {
              "partName": "Ignition Coil Pack",
              "subsystem": "Ignition",
              "partNumberMarking": "90919-02258",
              "visibleDamage": "Hairline carbon tracking crack on boot",
              "condition": "CRITICAL_REPLACE",
              "confidence": "High",
              "manualSearchKeywords": ["coil", "spark plug", "torque", "cylinder"]
            }
            ```
        """.trimIndent()
        val parsed = PartAnalysisParser.parsePass1Json(raw)
        assertNotNull(parsed)
        assertEquals("Ignition Coil Pack", parsed!!.partName)
        assertEquals("90919-02258", parsed.partNumberMarking)
        assertEquals(PartCondition.CRITICAL_REPLACE, parsed.condition)

        val chunks = listOf(
            ManualChunkItem(1, 1, "OEM Workshop Manual", 12, "Brake caliper bolt torque specifications."),
            ManualChunkItem(2, 1, "OEM Workshop Manual", 218, "Ignition Coil 90919-02258 removal: torque mounting bolt to 9.0 Nm."),
        )
        val matched = ManualRetriever.retrieve(
            query = parsed.buildManualQuery(""),
            dtcCodes = emptyList(),
            anomalyTitles = emptyList(),
            chunks = chunks,
        )
        assertEquals(218, matched.first().pageNumber)
    }
}
