package com.example.openobd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dyno.DynoDrivetrain
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerBuffer
import com.example.openobd.domain.dyno.LivePowerEstimator
import com.example.openobd.domain.dyno.PowerEstimationMode
import com.example.openobd.domain.dyno.PowerFuelProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePowerEstimatorTest {

    private val defaultConfig = DynoVehicleConfig(
        curbWeightKg = 1400.0,
        occupantCargoKg = 100.0, // total 1500 kg
        drivetrain = DynoDrivetrain.FWD, // 12% loss
        useSaeCorrection = false,
    )

    @Test
    fun computeSample_matches5252RpmCrossoverPhysics() {
        val snap = VehicleHealthSnapshot(
            timestampMs = 10_000L,
            rpm = 5252.0,
            mafGramsPerSec = 120.0,
            throttlePercent = 100.0,
            engineLoadPercent = 98.0,
        )
        val sample = LivePowerEstimator.computeSample(
            snapshot = snap,
            config = defaultConfig,
            fuelProfile = PowerFuelProfile.GASOLINE,
            mode = PowerEstimationMode.MAF_RPM,
        )
        assertNotNull(sample)
        sample!!
        assertTrue(sample.wheelHp > 100.0 && sample.wheelHp < 220.0)
        // At exactly 5252 RPM, HP and Torque (lb-ft) MUST be identical.
        assertEquals(sample.wheelHp, sample.wheelTorqueFtLb, 0.01)
        assertEquals(sample.crankHp, sample.crankTorqueFtLb, 0.01)
        // Power-to-weight uses 1.5 tonnes cleanly.
        assertEquals(sample.wheelHp / 1.5, sample.powerToWeightWhpPerTon, 0.05)
    }

    @Test
    fun computeSample_dieselVsGasolineReflectsLeanEfficiency() {
        val snap = VehicleHealthSnapshot(
            timestampMs = 20_000L,
            rpm = 3500.0,
            mafGramsPerSec = 110.0,
            throttlePercent = 95.0,
            engineLoadPercent = 95.0,
        )
        val petrol = LivePowerEstimator.computeSample(snap, defaultConfig, PowerFuelProfile.GASOLINE)!!
        val diesel = LivePowerEstimator.computeSample(snap, defaultConfig, PowerFuelProfile.DIESEL)!!
        // Same air mass flow yields leaner AFR and lower fuel burn in diesel CRDi mode.
        assertTrue(diesel.effectiveAfr > petrol.effectiveAfr)
        assertTrue(diesel.crankHp < petrol.crankHp)
    }

    @Test
    fun computeSample_returnsNullWithoutMafOrRpm() {
        val noMaf = VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 2500.0, mafGramsPerSec = null)
        val noRpm = VehicleHealthSnapshot(timestampMs = 1_000L, rpm = null, mafGramsPerSec = 25.0)
        assertNull(LivePowerEstimator.computeSample(noMaf, defaultConfig))
        assertNull(LivePowerEstimator.computeSample(noRpm, defaultConfig))
    }

    @Test
    fun accelCrossCheckAndBlendMode_usesVehicleWeight() {
        val light = defaultConfig.copy(curbWeightKg = 1000.0, occupantCargoKg = 0.0)
        val heavy = defaultConfig.copy(curbWeightKg = 2000.0, occupantCargoKg = 0.0)

        val whpLight = LivePowerEstimator.estimateAccelCrossCheckWhp(
            prevSpeedKmh = 40.0,
            prevTimestampMs = 1_000L,
            currSpeedKmh = 52.0,
            currTimestampMs = 2_000L,
            config = light,
        )
        val whpHeavy = LivePowerEstimator.estimateAccelCrossCheckWhp(
            prevSpeedKmh = 40.0,
            prevTimestampMs = 1_000L,
            currSpeedKmh = 52.0,
            currTimestampMs = 2_000L,
            config = heavy,
        )
        assertNotNull(whpLight)
        assertNotNull(whpHeavy)
        assertTrue(whpHeavy!! > whpLight!! * 1.5)

        val snap = VehicleHealthSnapshot(
            timestampMs = 2_000L,
            rpm = 4000.0,
            mafGramsPerSec = 80.0,
            speedKmh = 52.0,
            throttlePercent = 90.0,
            engineLoadPercent = 90.0,
        )
        val blended = LivePowerEstimator.computeSample(
            snapshot = snap,
            config = heavy,
            fuelProfile = PowerFuelProfile.GASOLINE,
            mode = PowerEstimationMode.BLENDED,
            prevSpeedKmh = 40.0,
            prevTimestampMs = 1_000L,
        )!!
        assertTrue(blended.isBlendedWithAccel)
        assertNotNull(blended.accelCrossCheckWhp)
    }

    @Test
    fun buffer_recalculatesWeightAndBuildsSortedRpmCurve() {
        val buffer = LivePowerBuffer()
        val s1 = VehicleHealthSnapshot(timestampMs = 1_000L, rpm = 3000.0, mafGramsPerSec = 55.0, speedKmh = 40.0)
        val s2 = VehicleHealthSnapshot(timestampMs = 2_000L, rpm = 2000.0, mafGramsPerSec = 30.0, speedKmh = 30.0)
        val s3 = VehicleHealthSnapshot(timestampMs = 3_000L, rpm = 4500.0, mafGramsPerSec = 95.0, speedKmh = 62.0)

        buffer.ingest(s1, defaultConfig, PowerFuelProfile.GASOLINE, PowerEstimationMode.MAF_RPM)
        buffer.ingest(s2, defaultConfig, PowerFuelProfile.GASOLINE, PowerEstimationMode.MAF_RPM)
        val listBefore = buffer.ingest(s3, defaultConfig, PowerFuelProfile.GASOLINE, PowerEstimationMode.MAF_RPM)
        assertEquals(3, listBefore.size)

        val heavierConfig = defaultConfig.copy(curbWeightKg = 2900.0, occupantCargoKg = 100.0) // 3000 kg (2x)
        val listAfter = buffer.recalculateAll(heavierConfig, PowerFuelProfile.GASOLINE, PowerEstimationMode.MAF_RPM)
        assertEquals(listBefore.last().powerToWeightWhpPerTon / 2.0, listAfter.last().powerToWeightWhpPerTon, 0.2)

        val rpmCurve = LivePowerEstimator.buildRpmCurve(listAfter)
        assertEquals(3, rpmCurve.size)
        assertTrue(rpmCurve[0].rpm < rpmCurve[1].rpm && rpmCurve[1].rpm < rpmCurve[2].rpm)

        val peaks = LivePowerEstimator.computePeaks(listAfter)
        assertEquals(4500.0, peaks.peakWheelHpRpm!!, 1.0)
        assertTrue(peaks.peakMafGramsPerSec >= 95.0)
    }

    @Test
    fun accelWeightMode_computesLiveWhpWithoutMaf() {
        val snapNoMaf = VehicleHealthSnapshot(
            timestampMs = 2_000L,
            rpm = 4200.0,
            mafGramsPerSec = null,
            speedKmh = 68.0,
        )
        val sample = LivePowerEstimator.computeSample(
            snapshot = snapNoMaf,
            config = defaultConfig,
            mode = PowerEstimationMode.ACCEL_WEIGHT,
            prevSpeedKmh = 52.0,
            prevTimestampMs = 1_000L,
        )
        assertNotNull(sample)
        sample!!
        assertEquals("OBD-ACCEL", sample.estimationSource)
        assertTrue(sample.wheelHp > 80.0 && sample.wheelHp < 300.0)
        assertNotNull(sample.accelG)
        assertTrue(sample.accelG!! > 0.35 && sample.accelG!! < 0.60)
        assertTrue(sample.aeroLossHp > 0.5)
        assertTrue(sample.rollingLossHp > 0.5)
        assertTrue(sample.wheelTorqueNm > 100.0)

        // Switching weight in recalculateSample preserves OBD-ACCEL and scales WHP linearly
        val heavier = defaultConfig.copy(curbWeightKg = 2900.0, occupantCargoKg = 100.0) // 2x weight
        val rescaled = LivePowerEstimator.recalculateSample(sample, heavier, PowerFuelProfile.GASOLINE, PowerEstimationMode.ACCEL_WEIGHT)
        assertEquals("OBD-ACCEL", rescaled.estimationSource)
        assertEquals(sample.wheelHp * 2.0, rescaled.wheelHp, 0.5)
    }
}
