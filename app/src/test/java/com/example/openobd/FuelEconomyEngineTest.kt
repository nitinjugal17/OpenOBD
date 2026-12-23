package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardPreset
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.fuel.EfficiencyGrade
import com.example.openobd.domain.fuel.FuelEconomyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelEconomyEngineTest {

    @Test
    fun calculatesAccurateFuelFlowMpgAndL100kmFromMaf() {
        val engine = FuelEconomyEngine()
        // At 100 km/h and 14.7 g/s MAF:
        // Fuel rate = 1.0 g/s = 3600 g/h / 745 g/L ≈ 4.832 L/h
        // At 100 km/h => ~4.832 L/100km => ~48.68 US MPG
        val snap = engine.ingest(
            VehicleHealthSnapshot(
                timestampMs = 1_000L,
                rpm = 2200.0,
                speedKmh = 100.0,
                mafGramsPerSec = 14.7,
                throttlePercent = 18.0,
            )
        )
        assertTrue(snap.hasValidSample)
        assertFalse(snap.isEstimatedFromMap)
        assertFalse(snap.isStationary)
        assertEquals(4.832, snap.fuelFlowLph!!, 0.02)
        assertEquals(4.832, snap.instantLPer100km!!, 0.05)
        assertEquals(48.68, snap.instantMpgUs!!, 0.3)

        assertEquals("4.8", snap.formatInstant(UnitSystem.METRIC).first)
        assertEquals("L/100km", snap.formatInstant(UnitSystem.METRIC).second)
        assertEquals("48.7", snap.formatInstant(UnitSystem.IMPERIAL).first)
        assertEquals("MPG", snap.formatInstant(UnitSystem.IMPERIAL).second)
    }

    @Test
    fun reportsStationaryIdleBurnRateInsteadOfDivideByZero() {
        val engine = FuelEconomyEngine()
        val snap = engine.ingest(
            VehicleHealthSnapshot(
                timestampMs = 0L,
                rpm = 800.0,
                speedKmh = 0.0,
                mafGramsPerSec = 3.0,
                throttlePercent = 12.0,
            )
        )
        assertTrue(snap.isStationary)
        assertNull(snap.instantLPer100km)
        assertNull(snap.instantMpgUs)
        assertNotNull(snap.fuelFlowLph)
        assertEquals("L/h", snap.formatInstant(UnitSystem.METRIC).second)
        assertEquals("gal/h", snap.formatInstant(UnitSystem.IMPERIAL).second)
    }

    @Test
    fun integratesTripDistanceFuelUsedAndDistinguishesEfficientVsAggressiveDriving() {
        val ecoEngine = FuelEconomyEngine()
        for (i in 0..20) {
            ecoEngine.ingest(
                VehicleHealthSnapshot(
                    timestampMs = i * 1_000L,
                    rpm = 2000.0,
                    speedKmh = 90.0,
                    mafGramsPerSec = 14.0,
                    throttlePercent = 16.0,
                )
            )
        }
        val eco = ecoEngine.current()
        // 20 seconds at 90 km/h = 0.5 km
        assertEquals(0.5, eco.tripDistanceKm, 0.01)
        assertTrue(eco.tripFuelLiters > 0.0)
        assertNotNull(eco.tripAvgMpgUs)
        assertTrue(eco.efficiencyScore >= 85)
        assertTrue(eco.grade == EfficiencyGrade.S || eco.grade == EfficiencyGrade.A)

        val aggressiveEngine = FuelEconomyEngine()
        for (i in 0..20) {
            val throttle = if (i % 2 == 0) 15.0 else 92.0
            aggressiveEngine.ingest(
                VehicleHealthSnapshot(
                    timestampMs = i * 1_000L,
                    rpm = 5600.0,
                    speedKmh = 60.0,
                    mafGramsPerSec = 32.0,
                    throttlePercent = throttle,
                )
            )
        }
        val aggressive = aggressiveEngine.current()
        assertTrue(aggressive.efficiencyScore < eco.efficiencyScore - 30)
        assertTrue(aggressive.grade == EfficiencyGrade.D || aggressive.grade == EfficiencyGrade.C)
    }

    @Test
    fun fallsBackToMapSpeedDensityWhenMafMissing() {
        val engine = FuelEconomyEngine()
        val snap = engine.ingest(
            VehicleHealthSnapshot(
                timestampMs = 5_000L,
                rpm = 2500.0,
                speedKmh = 80.0,
                mafGramsPerSec = null,
                mapKpa = 55.0,
                intakeAirTempC = 28.0,
                throttlePercent = 22.0,
            )
        )
        assertTrue(snap.hasValidSample)
        assertTrue(snap.isEstimatedFromMap)
        assertNotNull(snap.instantLPer100km)
        assertNotNull(snap.instantMpgUs)
    }

    @Test
    fun ecoTripPresetAndComputedMetricsFormatCorrectly() {
        val engine = FuelEconomyEngine()
        val economy = engine.ingest(
            VehicleHealthSnapshot(
                timestampMs = 1_000L,
                rpm = 2100.0,
                speedKmh = 100.0,
                mafGramsPerSec = 14.7,
                throttlePercent = 18.0,
            )
        )
        val econFormatted = TelemetryMetric.FUEL_ECONOMY.formatMetric(null, UnitSystem.IMPERIAL, fuelEconomy = economy)
        assertEquals("MPG", econFormatted.unitText)
        assertEquals("48.7", econFormatted.valueText)

        val scoreFormatted = TelemetryMetric.EFFICIENCY_SCORE.formatMetric(null, UnitSystem.METRIC, fuelEconomy = economy)
        assertEquals(economy.efficiencyScore.toString(), scoreFormatted.valueText)
        assertEquals(DashboardPreset.ECO_TRIP.config.heroMetric, TelemetryMetric.EFFICIENCY_SCORE)
    }
}
