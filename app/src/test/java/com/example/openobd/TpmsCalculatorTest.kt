package com.example.openobd

import com.example.openobd.domain.tpms.DrivetrainLayout
import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.TireLoadConfig
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TirePressureCalculator
import com.example.openobd.domain.tpms.TpmsDiscrepancyCategory
import com.example.openobd.domain.tpms.TpmsFuelType
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.WheelActionSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TpmsCalculatorTest {

    @Test
    fun calculatesHigherPressureUnderPassengersCargoAndFullFuel() {
        val baseCfg = TireLoadConfig(
            curbWeightKg = 1500.0,
            drivetrain = DrivetrainLayout.FWD,
            placardFrontPsi = 33.0,
            placardRearPsi = 32.0,
            fuelType = TpmsFuelType.GASOLINE,
            fuelTankLiters = 60.0,
            fuelFillPct = 90,
            passengerCount = 1,
            avgPassengerKg = 75.0,
            cargoKg = 0.0,
            roofLoadKg = 0.0,
            ambientTempC = 20.0,
            tiresAreWarm = false,
        )
        val baseline = TirePressureCalculator.calculate(baseCfg)
        // With 1 driver + 90% fuel (reference state), target matches placard closely
        assertEquals(33.0, baseline.recommendedFrontPsi, 0.5)
        assertEquals(32.0, baseline.recommendedRearPsi, 0.5)

        val heavyCfg = baseCfg.copy(
            passengerCount = 5,
            cargoKg = 140.0,
            roofLoadKg = 45.0,
            fuelFillPct = 100,
        )
        val heavy = TirePressureCalculator.calculate(heavyCfg)
        assertTrue("Rear pressure must rise significantly under passengers+cargo", heavy.recommendedRearPsi > baseline.recommendedRearPsi + 5.0)
        assertTrue("Front pressure must rise under full load", heavy.recommendedFrontPsi > baseline.recommendedFrontPsi + 2.0)
        assertTrue(heavy.calculationSteps.any { it.contains("TRA power law") })
    }

    @Test
    fun appliesWarmTireOffsetLoadIndexClampAndPerWheelActions() {
        val warmCfg = TireLoadConfig(
            placardFrontPsi = 34.0,
            placardRearPsi = 34.0,
            passengerCount = 1,
            tiresAreWarm = true,
            maxSidewallColdPsi = 51.0,
            tireLoadIndex = 82, // 475 kg max per tire
            cargoKg = 420.0,
        )
        val calc = TirePressureCalculator.calculate(warmCfg)
        assertEquals(3.5, calc.warmTireOffsetPsi, 0.01)
        assertTrue("Rear tire should flag overload at Load Index 82 with heavy cargo", calc.isRearOverloaded)

        val readings = mapOf(
            TirePosition.FL to TpmsSensorReading(TirePosition.FL, "A1", calc.recommendedFrontPsi, 28.0, 90),
            TirePosition.FR to TpmsSensorReading(TirePosition.FR, "A2", calc.recommendedFrontPsi - 3.0, 29.0, 85),
            TirePosition.RL to TpmsSensorReading(TirePosition.RL, "B1", calc.recommendedRearPsi, 30.0, 15, isLeaking = true),
            TirePosition.RR to TpmsSensorReading(TirePosition.RR, "B2", calc.recommendedRearPsi + 2.5, 76.0, 80),
        )
        val recs = TirePressureCalculator.evaluateWheels(readings, calc).associateBy { it.position }
        assertEquals(WheelActionSeverity.OK, recs[TirePosition.FL]!!.severity)
        assertTrue(recs[TirePosition.FR]!!.actionLabel.startsWith("ADD +"))
        assertEquals(WheelActionSeverity.CRITICAL, recs[TirePosition.RL]!!.severity)
        assertTrue(recs[TirePosition.RL]!!.lowBatteryWarning)
        assertTrue(recs[TirePosition.RR]!!.tempWarning)
    }

    @Test
    fun parsesTpmsOpenHardwareJsonKvCsvAndBleAdvertisements() {
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("TPMS-FL-01"))
        assertFalse(TpmsProtocolParser.isLikelyTpmsDevice("Kitchen Timer"))

        val json = TpmsProtocolParser.parseOpenHardwareLine("""{"pos":"FL","psi":33.8,"t":27.5,"bat":91,"id":"C01"}""")
        assertNotNull(json)
        assertEquals(TirePosition.FL, json!!.position)
        assertEquals(33.8, json.pressurePsi, 0.01)
        assertEquals(91, json.batteryPct)

        val kv = TpmsProtocolParser.parseOpenHardwareLine("POS=RR;KPA=228;T=25;BAT=84;LEAK=1")
        assertNotNull(kv)
        assertEquals(TirePosition.RR, kv!!.position)
        assertEquals(33.07, kv.pressurePsi, 0.2)
        assertTrue(kv.isLeaking)

        val csv = TpmsProtocolParser.parseOpenHardwareLine("FR,230,24,78")
        assertNotNull(csv)
        assertEquals(TirePosition.FR, csv!!.position)
        assertTrue(csv.pressurePsi in 32.5..34.0)

        // 18-byte BR/Jansite advertisement: index=0x82 (RL), id=AA BB CC, p=220000 Pa (220 kPa), t=2600 (26.0°C), batt=88
        val adv = byteArrayOf(
            0x82.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(),
            0x00, 0x00, 0x00, 0x00,
            0x60.toByte(), 0x5B.toByte(), 0x03, 0x00, // 220000 LE
            0x28, 0x0A, 0x00, 0x00,                   // 2600 LE
            88, 0x01,                                 // 88% batt, slow leak flag
        )
        val decoded = TpmsProtocolParser.parseManufacturerAdvertisement(adv, "11:22:33:44:55:66")
        assertNotNull(decoded)
        assertEquals(TirePosition.RL, decoded!!.position)
        assertEquals(31.9, decoded.pressurePsi, 0.2)
        assertEquals(26.0, decoded.temperatureC, 0.1)
        assertTrue(decoded.isLeaking)
    }

    @Test
    fun detectsDiscrepanciesForAxleSpareStaleAndDuplicates() {
        val now = 1_000_000L
        val calc = TirePressureCalculator.calculate(
            TireLoadConfig(
                placardFrontPsi = 33.0,
                placardRearPsi = 32.0,
                tireLoadIndex = 82,
                cargoKg = 450.0,
            )
        )
        val monCfg = TpmsMonitoringConfig(
            spareEnabled = true,
            spareTargetPsi = 36.0,
            isSpaceSaverSpare = false,
            maxPressureDeltaPsi = 3.0,
            maxTempDeltaC = 10.0,
            staleTimeoutSec = 60,
            lowBatteryThresholdPct = 20,
        )
        val readings = mapOf(
            TirePosition.FL to TpmsSensorReading(TirePosition.FL, "S1", 33.0, 28.0, 90, timestampMs = now - 5_000L),
            TirePosition.FR to TpmsSensorReading(TirePosition.FR, "S2", 29.0, 41.0, 15, timestampMs = now - 5_000L), // ΔP=4, ΔT=13, low batt
            TirePosition.RL to TpmsSensorReading(TirePosition.RL, "S3", 32.0, 27.0, 88, timestampMs = now - 120_000L), // stale
            TirePosition.RR to TpmsSensorReading(TirePosition.RR, "S4", 32.0, 27.0, 88, timestampMs = now - 5_000L),
            TirePosition.SPARE to TpmsSensorReading(TirePosition.SPARE, "S5", 24.0, 24.0, 80, timestampMs = now - 5_000L), // critically low + below road avg
        )
        val saved = listOf(
            SavedTpmsSensor("AA:00:00:00:00:01", "RL Main", "S3", TirePosition.RL),
            SavedTpmsSensor("AA:00:00:00:00:02", "RL Dup", "S3", TirePosition.RL),
        )
        val recs = TirePressureCalculator.evaluateWheels(readings, calc, monCfg, now)
        assertTrue(recs.first { it.position == TirePosition.RL }.isStale)
        val discs = TirePressureCalculator.detectDiscrepancies(readings, saved, recs, calc, monCfg, now)
        val cats = discs.map { it.category }.toSet()
        assertTrue(TpmsDiscrepancyCategory.AXLE_IMBALANCE in cats)
        assertTrue(TpmsDiscrepancyCategory.TEMP_IMBALANCE in cats)
        assertTrue(TpmsDiscrepancyCategory.LOW_BATTERY in cats)
        assertTrue(TpmsDiscrepancyCategory.STALE_SENSOR in cats)
        assertTrue(TpmsDiscrepancyCategory.SPARE_ALERT in cats)
        assertTrue(TpmsDiscrepancyCategory.DUPLICATE_SENSOR in cats)
        assertTrue(TpmsDiscrepancyCategory.OVERLOAD in cats)
    }
}
