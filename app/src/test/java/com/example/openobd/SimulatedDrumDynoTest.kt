package com.example.openobd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dyno.DrumDynoSweepPreset
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerEstimator
import com.example.openobd.domain.dyno.PowerEstimationMode
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.domain.dyno.SimulatedDrumDynoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedDrumDynoTest {

    @Test
    fun horsepowerAndTorqueCrossAt5252Rpm() {
        val pt = SimulatedDrumDynoEngine.buildPointAt(
            rpm = 5252.0,
            loadPct = 100.0,
            config = DynoVehicleConfig(engineDisplacementL = 2.0, useSaeCorrection = false),
            fuelProfile = PowerFuelProfile.GASOLINE,
        )
        assertEquals("At 5252 RPM wheel HP must equal wheel lb-ft", pt.wheelHp, pt.wheelTorqueFtLb, 0.25)
        assertEquals("At 5252 RPM crank HP must equal crank lb-ft", pt.crankHp, pt.crankTorqueFtLb, 0.25)
        assertTrue("Crank HP must exceed wheel HP", pt.crankHp > pt.wheelHp)
    }

    @Test
    fun torqueScalesWithDisplacementAndEngineLoad() {
        val small = SimulatedDrumDynoEngine.buildPointAt(
            rpm = 3800.0,
            loadPct = 80.0,
            config = DynoVehicleConfig(engineDisplacementL = 1.5, useSaeCorrection = false),
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
        )
        val large = SimulatedDrumDynoEngine.buildPointAt(
            rpm = 3800.0,
            loadPct = 80.0,
            config = DynoVehicleConfig(engineDisplacementL = 3.0, useSaeCorrection = false),
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
        )
        assertEquals("Doubling displacement should double torque", small.crankTorqueNm * 2.0, large.crankTorqueNm, 0.5)

        val halfLoad = SimulatedDrumDynoEngine.buildPointAt(
            rpm = 3800.0,
            loadPct = 40.0,
            config = DynoVehicleConfig(engineDisplacementL = 3.0, useSaeCorrection = false),
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
        )
        assertEquals("Halving load should halve torque", large.crankTorqueNm * 0.5, halfLoad.crankTorqueNm, 0.5)
    }

    @Test
    fun livePowerEstimatorSupportsRpmLoadModeAndFallbackWithoutMaf() {
        val snapNoMaf = VehicleHealthSnapshot(
            timestampMs = 5_000L,
            rpm = 4200.0,
            mafGramsPerSec = null,
            engineLoadPercent = 88.0,
            speedKmh = 0.0,
        )
        val sampleExplicit = LivePowerEstimator.computeSample(
            snapshot = snapNoMaf,
            config = DynoVehicleConfig(engineDisplacementL = 2.0),
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
            mode = PowerEstimationMode.RPM_LOAD,
        )
        assertNotNull(sampleExplicit)
        assertEquals("RPM+LOAD", sampleExplicit!!.estimationSource)
        assertTrue(sampleExplicit.wheelHp > 80.0)

        val sampleFallback = LivePowerEstimator.computeSample(
            snapshot = snapNoMaf,
            config = DynoVehicleConfig(engineDisplacementL = 2.0),
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
            mode = PowerEstimationMode.MAF_RPM,
        )
        assertNotNull("Should fall back to RPM+LOAD when MAF & accel absent", sampleFallback)
        assertEquals("RPM+LOAD", sampleFallback!!.estimationSource)
    }

    @Test
    fun progressiveSweepProducesOrderedCurveAndDetectsPeaks() {
        val half = SimulatedDrumDynoEngine.buildSweepCurve(
            preset = DrumDynoSweepPreset.WOT_PULL,
            config = DynoVehicleConfig(engineDisplacementL = 2.0),
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
            progress = 0.5f,
        )
        val full = SimulatedDrumDynoEngine.buildSweepCurve(
            preset = DrumDynoSweepPreset.WOT_PULL,
            config = DynoVehicleConfig(engineDisplacementL = 2.0),
            fuelProfile = PowerFuelProfile.TURBO_PETROL,
            progress = 1.0f,
        )
        assertTrue("Full sweep should contain more points than half sweep", full.points.size > half.points.size)
        assertTrue("Full WOT sweep should cross 5252 RPM", full.crossoverRpm == 5252.0)
        assertTrue("Peak WHP should exceed half-sweep peak", full.peakWheelHp > half.peakWheelHp)
        assertTrue("Sweep must be clearly flagged as simulated", full.isSimulated)
    }
}
