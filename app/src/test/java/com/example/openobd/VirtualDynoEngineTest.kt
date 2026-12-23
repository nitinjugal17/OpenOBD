package com.example.openobd

import com.example.openobd.domain.drag.TelemetryLogSample
import com.example.openobd.domain.dyno.DynoConfigCodec
import com.example.openobd.domain.dyno.DynoDrivetrain
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.VirtualDynoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualDynoEngineTest {

    private fun buildSimulatedPullSamples(): List<TelemetryLogSample> {
        val list = mutableListOf<TelemetryLogSample>()
        var vMs = 0.0
        for (i in 0..100) {
            val t = i * 0.1
            val a = (5.8 - vMs * 0.09).coerceAtLeast(1.6)
            if (i > 0) vMs += a * 0.1
            val kmh = vMs * 3.6
            val rpm = (2200.0 + i * 48.0).coerceAtMost(6800.0)
            list.add(
                TelemetryLogSample(
                    timeSec = t,
                    speedKmh = kmh,
                    distanceM = 0.0,
                    accelG = a / 9.80665,
                    rpm = rpm,
                    throttlePct = 100.0,
                )
            )
        }
        return list
    }

    @Test
    fun analyzeSamples_producesRealisticPeakHpAndTorque() {
        val config = DynoVehicleConfig(
            curbWeightKg = 1450.0,
            occupantCargoKg = 85.0,
            drivetrain = DynoDrivetrain.FWD,
            useSaeCorrection = false,
        )
        val result = VirtualDynoEngine.analyzeSamples(
            samples = buildSimulatedPullSamples(),
            config = config,
            label = "Test Pull",
        )
        assertTrue("Expected positive WHP, got ${result.peakWheelHp}", result.peakWheelHp in 150.0..450.0)
        assertTrue("Crank HP must exceed WHP", result.peakCrankHp > result.peakWheelHp)
        assertNotNull("Expected torque peak with RPM data", result.peakWheelTorqueNm)
        assertNotNull("Expected torque ft-lb with RPM data", result.peakWheelTorqueFtLb)
        assertTrue("Expected RPM-binned dyno points", result.hasRpmData)
    }

    @Test
    fun torqueFormula_hpEqualsTorqueAt5252Rpm() {
        val samples = List(20) { i ->
            val t = i * 0.1
            val kmh = 60.0 + i * 2.5
            TelemetryLogSample(timeSec = t, speedKmh = kmh, distanceM = 0.0, accelG = 0.4, rpm = 5252.0)
        }
        val config = DynoVehicleConfig(smoothingWindow = 1, useSaeCorrection = false)
        val res = VirtualDynoEngine.analyzeSamples(samples, config)
        val pt = res.curvePoints.firstOrNull { it.rpm == 5252.0 }
        assertNotNull(pt)
        assertEquals(pt!!.wheelHp, pt.wheelTorqueFtLb!!, 0.5)
    }

    @Test
    fun dragEstimate_quarterMileTrapAndEtMatchExpectedRange() {
        val config = DynoVehicleConfig(curbWeightKg = 1500.0, occupantCargoKg = 80.0, drivetrain = DynoDrivetrain.RWD, useSaeCorrection = false)
        // ~1580 kg = 3483 lb, 100 mph trap (160.93 km/h) -> 3483 * (100/234)^3 ≈ 272 WHP
        val est = VirtualDynoEngine.estimateFromDragMetrics(
            config = config,
            quarterMileSec = 13.5,
            quarterMileTrapKmh = 160.934,
            zeroTo100KmhSec = 5.4,
        )
        assertNotNull(est.quarterMileTrapWhp)
        assertEquals(272.0, est.quarterMileTrapWhp!!, 12.0)
        assertNotNull(est.quarterMileEtWhp)
        assertTrue("ET WHP should be reasonable", est.quarterMileEtWhp!! in 220.0..330.0)
        assertNotNull(est.zeroTo100PeakEstWhp)
    }

    @Test
    fun saeCorrection_increasesAtHigherElevationAndTemp() {
        val pSea = VirtualDynoEngine.estimateBarometricKpa(0.0)
        val pHigh = VirtualDynoEngine.estimateBarometricKpa(1600.0)
        assertTrue(pHigh < pSea)
        val cfSea = VirtualDynoEngine.computeSaeCorrectionFactor(20.0, pSea, enabled = true)
        val cfHotHigh = VirtualDynoEngine.computeSaeCorrectionFactor(35.0, pHigh, enabled = true)
        assertTrue("Hot/high altitude should yield higher SAE CF", cfHotHigh > cfSea)
        assertEquals(1.0, VirtualDynoEngine.computeSaeCorrectionFactor(35.0, pHigh, enabled = false), 0.001)
    }

    @Test
    fun gradeCompensation_uphillIncreasesEstimatedWhp() {
        val samples = buildSimulatedPullSamples()
        val config = DynoVehicleConfig(useSaeCorrection = false)
        val flat = VirtualDynoEngine.analyzeSamples(samples, config, slopePercent = 0.0)
        val uphill = VirtualDynoEngine.analyzeSamples(samples, config, slopePercent = 3.0)
        assertTrue("Uphill run should require more wheel power than flat", uphill.peakWheelHp > flat.peakWheelHp)
    }

    @Test
    fun configCodec_roundTripsAndClampsValues() {
        val raw = DynoVehicleConfig(
            curbWeightKg = 1720.0,
            occupantCargoKg = 90.0,
            drivetrain = DynoDrivetrain.AWD,
            dragCoefficientCd = 0.28,
            frontalAreaM2 = 2.35,
            elevationM = 600.0,
        )
        val encoded = DynoConfigCodec.encode(raw)
        val decoded = DynoConfigCodec.decode(encoded)
        assertEquals(raw.curbWeightKg, decoded.curbWeightKg, 0.01)
        assertEquals(DynoDrivetrain.AWD, decoded.drivetrain)
        assertEquals(600.0, decoded.elevationM, 0.01)
    }
}
