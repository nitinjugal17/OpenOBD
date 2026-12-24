package com.example.openobd

import com.example.openobd.domain.battery.BatteryChemistry
import com.example.openobd.domain.battery.BatteryConfig
import com.example.openobd.domain.battery.BatteryOverallVerdict
import com.example.openobd.domain.battery.BatteryProtocolKind
import com.example.openobd.domain.battery.BatteryProtocolParser
import com.example.openobd.domain.battery.BatteryRatingStandard
import com.example.openobd.domain.battery.BatteryTestAnalyzer
import com.example.openobd.domain.battery.BatteryWaveformSample
import com.example.openobd.domain.battery.SavedBatteryTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryTesterTest {

    @Test
    fun classifiesKonnweiBm2AndOpenHardwareNames() {
        val (kKind, kMatch) = BatteryProtocolParser.classifyDeviceName("KONNWEI BK200")
        assertEquals(BatteryProtocolKind.KONNWEI_BLE, kKind)
        assertTrue(kMatch)

        val (bKind, bMatch) = BatteryProtocolParser.classifyDeviceName("BM6-BatteryMonitor")
        assertEquals(BatteryProtocolKind.BM2_BM6_BLE, bKind)
        assertTrue(bMatch)

        val (oKind, oMatch) = BatteryProtocolParser.classifyDeviceName("ESP32-BATT-INA226")
        assertEquals(BatteryProtocolKind.OPEN_HW_JSON_CSV, oKind)
        assertTrue(oMatch)

        val (_, genericMatch) = BatteryProtocolParser.classifyDeviceName("Kitchen Scale")
        assertFalse(genericMatch)
    }

    @Test
    fun parsesJsonKvPlainVoltageBinaryKonnweiAndStandardBasFrames() {
        val jsonFrame = BatteryProtocolParser.parseFrame(
            """{"v":12.64,"i":-0.18,"t":24.5,"r":4.1,"cca":635}""".toByteArray(),
            BatteryProtocolKind.OPEN_HW_JSON_CSV,
        )
        assertNotNull(jsonFrame)
        assertEquals(12.64, jsonFrame!!.voltageV, 0.001)
        assertEquals(-0.18, jsonFrame.currentA!!, 0.001)
        assertEquals(4.1, jsonFrame.resistanceMohm!!, 0.001)
        assertEquals(635, jsonFrame.reportedCca)

        val kvFrame = BatteryProtocolParser.parseTextPayload("V=12.52,I=0.4,R=4.8,T=21,SOC=86")
        assertNotNull(kvFrame)
        assertEquals(12.52, kvFrame!!.voltageV, 0.001)
        assertEquals(86.0, kvFrame.reportedSocPct!!, 0.001)

        val plainFrame = BatteryProtocolParser.parseTextPayload("12.78V")
        assertNotNull(plainFrame)
        assertEquals(12.78, plainFrame!!.voltageV, 0.001)

        // Binary Konnwei-style frame: AA 01 31 60 (0x3160 = 12640 mV), temp 25°C, R=0x019A (4.10 mΩ), CCA=0x0280 (640)
        val binary = byteArrayOf(0xAA.toByte(), 0x01, 0x31, 0x60, 25, 0x01, 0x9A.toByte(), 0x02, 0x80.toByte())
        val binParsed = BatteryProtocolParser.parseFrame(binary, BatteryProtocolKind.KONNWEI_BLE)
        assertNotNull(binParsed)
        assertEquals(12.64, binParsed!!.voltageV, 0.01)
        assertEquals(25.0, binParsed.temperatureC!!, 0.01)
        assertEquals(4.10, binParsed.resistanceMohm!!, 0.01)
        assertEquals(640, binParsed.reportedCca)

        // Standard BLE Battery Service 0x2A19 = 80%
        val basParsed = BatteryProtocolParser.parseFrame(
            byteArrayOf(80.toByte()),
            BatteryProtocolKind.STANDARD_BLE_BAS,
            isStandardBatteryLevelChar = true,
            config = BatteryConfig(chemistry = BatteryChemistry.AGM_FLAT),
        )
        assertNotNull(basParsed)
        assertEquals(80.0, basParsed!!.reportedSocPct!!, 0.01)
        assertEquals(BatteryProtocolKind.STANDARD_BLE_BAS, basParsed.protocolKind)
    }

    @Test
    fun evaluatesSocSohCrankingChargingAndBadCellVerdicts() {
        val agmCfg = BatteryConfig(
            chemistry = BatteryChemistry.AGM_FLAT,
            standard = BatteryRatingStandard.CCA,
            ratedValue = 680,
            ambientTempC = 25.0,
        )
        assertTrue(BatteryTestAnalyzer.estimateSocPercent(12.82, BatteryChemistry.AGM_FLAT, 25.0) >= 99.0)
        assertTrue(BatteryTestAnalyzer.estimateSocPercent(11.92, BatteryChemistry.AGM_FLAT, 25.0) <= 1.0)

        val healthy = BatteryTestAnalyzer.evaluateBatteryHealth(
            samples = listOf(BatteryWaveformSample(0, 12.74), BatteryWaveformSample(200, 12.73)),
            config = agmCfg,
            reportedResistanceMohm = 3.6,
        )
        assertEquals(BatteryOverallVerdict.GOOD, healthy.verdict)
        assertTrue(healthy.sohPct >= 85.0)

        val badCell = BatteryTestAnalyzer.evaluateBatteryHealth(
            samples = listOf(BatteryWaveformSample(0, 10.35)),
            config = agmCfg,
        )
        assertEquals(BatteryOverallVerdict.BAD_CELL, badCell.verdict)

        val crank = BatteryTestAnalyzer.evaluateCrankingTest(
            listOf(
                BatteryWaveformSample(0, 12.60),
                BatteryWaveformSample(300, 10.45),
                BatteryWaveformSample(800, 10.90),
                BatteryWaveformSample(1500, 13.85),
            )
        )
        assertTrue(crank.isHealthy)
        assertEquals(10.45, crank.minVoltageV, 0.01)

        val highRipple = BatteryTestAnalyzer.evaluateChargingTest(
            idleSamples = listOf(BatteryWaveformSample(0, 14.0)),
            loadedSamples = listOf(
                BatteryWaveformSample(100, 13.8),
                BatteryWaveformSample(200, 14.45),
                BatteryWaveformSample(300, 13.75),
            ),
            config = agmCfg,
        )
        assertFalse(highRipple.isHealthy)
        assertTrue(highRipple.verdictLabel.contains("RIPPLE"))
    }

    @Test
    fun formatsCsvAndShareableCertificateReport() {
        val saved = SavedBatteryTest(
            id = 7L,
            vehicleLabel = "2021 Mazda CX-5",
            hardwareName = "KONNWEI BK200",
            protocolKind = BatteryProtocolKind.KONNWEI_BLE,
            restingVoltageV = 12.66,
            socPct = 92.0,
            sohPct = 95.0,
            measuredCca = 646,
            internalResistanceMohm = 3.8,
            crankingMinV = 10.38,
            crankingDurationMs = 950L,
            crankingVerdict = "CRANKING NORMAL",
            overallVerdict = BatteryOverallVerdict.GOOD,
        )
        val csv = saved.toCsvRow()
        assertTrue(csv.contains("KONNWEI_BLE"))
        assertTrue(csv.contains("GOOD"))
        val cert = saved.formatShareReportText()
        assertTrue(cert.contains("2021 Mazda CX-5"))
        assertTrue(cert.contains("646 CCA"))
        assertTrue(cert.contains("CRANKING NORMAL"))
    }

    @Test
    fun evaluatesParasiticDrawCableDropConverterColdDeratingAndDelta() {
        val normalDraw = BatteryTestAnalyzer.evaluateParasiticDraw(32.0, 70.0)
        assertTrue(normalDraw.isHealthy)
        assertTrue(normalDraw.estDaysToFiftyPct > 40.0)

        val highDraw = BatteryTestAnalyzer.evaluateParasiticDraw(180.0, 70.0)
        assertFalse(highDraw.isHealthy)
        assertTrue(highDraw.verdictLabel.contains("EXCESSIVE"))

        val cleanCable = BatteryTestAnalyzer.evaluateCableVoltageDrop(0.11, 150.0)
        assertTrue(cleanCable.isHealthy)
        val badCable = BatteryTestAnalyzer.evaluateCableVoltageDrop(0.45, 150.0)
        assertFalse(badCable.isHealthy)

        val dinFromCca = BatteryTestAnalyzer.convertRatingStandard(660, BatteryRatingStandard.CCA, BatteryRatingStandard.DIN)
        assertEquals(400, dinFromCca)
        assertTrue(BatteryTestAnalyzer.availableCapacityPercentAtTemp(-18.0, BatteryChemistry.FLOODED) <= 45.0)
        assertTrue(BatteryTestAnalyzer.availableCapacityPercentAtTemp(27.0, BatteryChemistry.FLOODED) >= 99.0)

        val cfg = BatteryConfig(chemistry = BatteryChemistry.AGM_FLAT, ratedValue = 680)
        assertTrue(BatteryTestAnalyzer.estimateReserveCapacityMinutes(cfg) in 100..160)

        val curr = BatteryTestAnalyzer.evaluateBatteryHealth(listOf(BatteryWaveformSample(0, 12.68)), cfg, reportedResistanceMohm = 3.9, reportedSohPct = 90.0)
        val prev = SavedBatteryTest(timestampMs = 1000L, restingVoltageV = 12.74, sohPct = 94.0, internalResistanceMohm = 3.6)
        val delta = BatteryTestAnalyzer.compareWithPrevious(curr, prev)
        assertNotNull(delta)
        assertEquals(-4.0, delta!!.deltaSohPct, 0.01)
        assertEquals(0.3, delta.deltaResistanceMohm, 0.01)
    }

    @Test
    fun parsesObdAtrvPid42RpmAmbientAndBmsUdsResponses() {
        assertEquals(12.62, com.example.openobd.domain.battery.ObdBatteryParser.parseAtrvVoltage("12.62V\r>")!!, 0.001)
        assertEquals(null, com.example.openobd.domain.battery.ObdBatteryParser.parseAtrvVoltage("NO DATA"))

        // 0x31A0 = 12704 mV = 12.704 V
        assertEquals(12.704, com.example.openobd.domain.battery.ObdBatteryParser.parsePid42Voltage("41 42 31 A0")!!, 0.001)
        assertEquals(12.704, com.example.openobd.domain.battery.ObdBatteryParser.parsePid42Voltage("414231A0")!!, 0.001)

        // 0x0C80 = 3200 / 4 = 800 RPM
        assertEquals(800, com.example.openobd.domain.battery.ObdBatteryParser.parsePid0CRpm("41 0C 0C 80"))

        // 0x3E = 62 -> 62 - 40 = 22°C
        assertEquals(22.0, com.example.openobd.domain.battery.ObdBatteryParser.parsePid46AmbientTempC("41 46 3E")!!, 0.01)

        val drop = com.example.openobd.domain.battery.ObdBatteryParser.computeHarnessDropV(12.65, 12.40)
        assertEquals(0.25, drop!!, 0.001)
        assertEquals("CRANKING STARTER", com.example.openobd.domain.battery.ObdBatteryParser.classifyEnginePhase(220, 9.8))
        assertEquals("ELEVATED RPM (LOADED)", com.example.openobd.domain.battery.ObdBatteryParser.classifyEnginePhase(2300, 14.3))

        val bmsPayload = com.example.openobd.domain.battery.ObdBatteryParser.parseUdsDidPayload("62 40 29 C8", "40", "29")
        assertNotNull(bmsPayload)
        assertEquals(0xC8, bmsPayload!!.first())
    }
}
