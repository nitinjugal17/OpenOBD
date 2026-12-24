package com.example.openobd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.egt.EgtAlertZone
import com.example.openobd.domain.egt.EgtAndTurbineCalculator
import com.example.openobd.domain.egt.EgtDataSource
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.domain.egt.EgtObdSensorBundle
import com.example.openobd.domain.egt.TurbineCalculatorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EgtAndTurbineCalculatorTest {

    @Test
    fun directMode0178SensorTakesPrecedenceOverModel() {
        val calc = EgtAndTurbineCalculator()
        val sample = calc.calculate(
            snapshot = VehicleHealthSnapshot(
                rpm = 3200.0,
                engineLoadPercent = 65.0,
                mafGramsPerSec = 78.0,
                mapKpa = 170.0,
                intakeAirTempC = 32.0,
            ),
            bundle = EgtObdSensorBundle(
                egtBank1C = 685.0,
                commandedLambda = 1.0,
                baroKpa = 101.3,
            ),
            fuelType = EgtFuelType.DIESEL,
            config = TurbineCalculatorConfig(),
        )
        assertEquals(EgtDataSource.OBD_DIRECT_0178, sample.source)
        assertEquals(685.0, sample.egtC, 0.5)
        assertFalse(sample.isAirflowEstimated)
        assertFalse(sample.isLambdaEstimated)
        assertEquals(14.5, sample.afr, 0.05)
        assertNotNull(sample.turbineEfficiencyPct)
        assertTrue(sample.compressorWorkKw > 2.0)
        assertTrue(sample.compressorOutletTempC > 32.0)
    }

    @Test
    fun leanMixtureProducesHigherEstimatedEgtThanRichMixture() {
        val leanCalc = EgtAndTurbineCalculator()
        val richCalc = EgtAndTurbineCalculator()
        val baseSnap = VehicleHealthSnapshot(
            rpm = 5200.0,
            engineLoadPercent = 90.0,
            mafGramsPerSec = 135.0,
            mapKpa = 195.0,
            intakeAirTempC = 35.0,
        )
        val lean = leanCalc.calculate(
            snapshot = baseSnap,
            bundle = EgtObdSensorBundle(commandedLambda = 1.08, timingAdvanceDeg = 10.0),
            fuelType = EgtFuelType.GASOLINE,
            config = TurbineCalculatorConfig(),
        )
        val rich = richCalc.calculate(
            snapshot = baseSnap,
            bundle = EgtObdSensorBundle(commandedLambda = 0.84, timingAdvanceDeg = 10.0),
            fuelType = EgtFuelType.GASOLINE,
            config = TurbineCalculatorConfig(),
        )
        assertEquals(EgtDataSource.AIRFLOW_AFR_MODEL, lean.source)
        assertTrue("Expected lean EGT (${lean.egtC}) > rich EGT (${rich.egtC})", lean.egtC > rich.egtC + 60.0)
    }

    @Test
    fun speedDensityFallbackComputesAirflowAndOffBoostReturnsNullTurbineEff() {
        val calc = EgtAndTurbineCalculator()
        val sample = calc.calculate(
            snapshot = VehicleHealthSnapshot(
                rpm = 1200.0,
                engineLoadPercent = 24.0,
                mafGramsPerSec = null, // missing MAF sensor
                mapKpa = 45.0, // vacuum (off boost)
                intakeAirTempC = 28.0,
            ),
            bundle = EgtObdSensorBundle(),
            fuelType = EgtFuelType.GASOLINE,
            config = TurbineCalculatorConfig(displacementL = 2.0, volumetricEfficiencyPct = 85.0),
        )
        assertTrue(sample.isAirflowEstimated)
        assertTrue(sample.isLambdaEstimated)
        assertTrue(sample.airflowGps in 3.0..25.0)
        assertNull(sample.turbineEfficiencyPct)
        assertEquals(0.0, sample.compressorWorkKw, 0.001)
    }

    @Test
    fun alertZonesMatchFuelThermalLimits() {
        assertEquals(EgtAlertZone.COOL, EgtAndTurbineCalculator.classifyZone(250.0, EgtFuelType.GASOLINE))
        assertEquals(EgtAlertZone.OPTIMAL, EgtAndTurbineCalculator.classifyZone(650.0, EgtFuelType.GASOLINE))
        assertEquals(EgtAlertZone.WARM, EgtAndTurbineCalculator.classifyZone(900.0, EgtFuelType.GASOLINE))
        assertEquals(EgtAlertZone.CRITICAL, EgtAndTurbineCalculator.classifyZone(975.0, EgtFuelType.GASOLINE))
        assertEquals(EgtAlertZone.CRITICAL, EgtAndTurbineCalculator.classifyZone(860.0, EgtFuelType.DIESEL))
    }
}
