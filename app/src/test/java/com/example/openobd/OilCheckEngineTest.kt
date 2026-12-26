package com.example.openobd

import com.example.openobd.domain.oil.CarOilCapacityCatalog
import com.example.openobd.domain.oil.OilCheckVerdict
import com.example.openobd.domain.oil.OilDrivingCondition
import com.example.openobd.domain.oil.OilFactorStatus
import com.example.openobd.domain.oil.OilHealthEngine
import com.example.openobd.domain.oil.OilSensorParsers
import com.example.openobd.domain.oil.OilSensorProbeResult
import com.example.openobd.domain.oil.OilServiceProfile
import com.example.openobd.domain.oil.OilServiceProfileCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OilCheckEngineTest {

    @Test
    fun catalogCoversMajorMakesWithValidCapacitiesAndSearch() {
        assertTrue(CarOilCapacityCatalog.allModels.size >= 80)
        assertTrue(CarOilCapacityCatalog.makes.size >= 18)
        CarOilCapacityCatalog.allModels.forEach { spec ->
            assertTrue("${spec.id} with-filter capacity out of range", spec.capacityWithFilterL in 2.0..12.0)
            assertTrue("${spec.id} without-filter exceeds with-filter", spec.capacityWithoutFilterL <= spec.capacityWithFilterL)
            assertTrue("${spec.id} viscosity blank", spec.viscosity.isNotBlank())
            assertTrue("${spec.id} interval invalid", spec.normalIntervalKm in 5_000..25_000)
        }
        assertTrue(CarOilCapacityCatalog.search("Swift").any { it.make == "Maruti Suzuki" })
        assertTrue(CarOilCapacityCatalog.search("Creta", "Hyundai").isNotEmpty())
        assertTrue(CarOilCapacityCatalog.search("Innova").any { it.capacityWithFilterL >= 4.0 })
        assertTrue(CarOilCapacityCatalog.search("F-150").any { it.make == "Ford" })
        assertTrue(CarOilCapacityCatalog.search("B48").any { it.make == "BMW" })
    }

    @Test
    fun oilSensorParsersDecodeValidMode01FramesAndRejectErrors() {
        assertEquals(95.0, OilSensorParsers.parseOilTempC("415C87") ?: -1.0, 0.01)
        assertEquals(25.0, OilSensorParsers.parseAmbientTempC("41 46 41") ?: -1.0, 0.01)
        assertEquals(600L, OilSensorParsers.parseRunTimeSec("411F0258"))
        assertEquals(1_000.0, OilSensorParsers.parseDistanceSinceClearKm("413103E8") ?: -1.0, 0.01)
        assertEquals(250.0, OilSensorParsers.parseDistanceWithMilKm("412100FA") ?: -1.0, 0.01)
        assertEquals(100_000.0, OilSensorParsers.parseOdometerKm("41A6000F4240") ?: -1.0, 0.1)
        assertEquals(50.2, OilSensorParsers.parseFuelLevelPercent("412F80") ?: -1.0, 0.1)
        assertEquals(101.0, OilSensorParsers.parseBarometricKpa("413365") ?: -1.0, 0.01)

        assertNull(OilSensorParsers.parseOilTempC("NO DATA"))
        assertNull(OilSensorParsers.parseOilTempC("7F0112"))
        assertNull(OilSensorParsers.parseOdometerKm("41A6000F"))
        assertNull(OilSensorParsers.parseRunTimeSec("BUS ERROR"))
    }

    @Test
    fun healthyOilWithLowKmAndCoolTempsReturnsGood() {
        val now = 1_750_000_000_000L
        val profile = OilServiceProfile(
            selectedCarId = "ms-swift-12",
            lastChangeOdometerKm = 20_000,
            currentOdometerKm = 22_500,
            lastChangeDateMs = now - 60L * 86_400_000L,
            drivingCondition = OilDrivingCondition.NORMAL,
        )
        val probe = OilSensorProbeResult(
            oilTempC = 94.0,
            coolantTempC = 89.0,
            engineRunTimeSec = 1_200L,
            stftPercent = 1.5,
            ltftPercent = 0.8,
            ambientTempC = 28.0,
            sourceLabel = "Live ECU",
        )
        val assessment = OilHealthEngine.assess(profile, probe, nowMs = now)
        assertEquals(OilCheckVerdict.GOOD, assessment.verdict)
        assertTrue(assessment.remainingLifePercent >= 70)
        assertEquals(7_500, assessment.kmRemaining)
        assertEquals("HIGH", assessment.confidenceLabel)
        assertTrue(assessment.refillWithFilterText.contains("3.3 L"))
    }

    @Test
    fun overdueDistanceOrSevereDrivingTriggersChangeNeeded() {
        val now = 1_750_000_000_000L
        val profile = OilServiceProfile(
            selectedCarId = "hy-creta-15d",
            lastChangeOdometerKm = 30_000,
            currentOdometerKm = 37_200,
            lastChangeDateMs = now - 150L * 86_400_000L,
            drivingCondition = OilDrivingCondition.SEVERE_HOT_DUSTY, // 10,000 * 0.70 = 7,000 km
        )
        val assessment = OilHealthEngine.assess(profile, OilSensorProbeResult(), nowMs = now)
        assertEquals(7_000, assessment.effectiveIntervalKm)
        assertEquals(OilCheckVerdict.CHANGE_NEEDED, assessment.verdict)
        assertTrue(assessment.remainingLifePercent <= 10)
    }

    @Test
    fun criticalOilPressureDtcForcesCriticalStopAndSensorStressPenalizes() {
        val now = 1_750_000_000_000L
        val profile = OilServiceProfile(
            selectedCarId = "hn-city-15",
            lastChangeOdometerKm = 10_000,
            currentOdometerKm = 11_000,
            lastChangeDateMs = now - 30L * 86_400_000L,
        )
        val probe = OilSensorProbeResult(
            oilTempC = 129.0,
            coolantTempC = 96.0,
            ltftPercent = -16.5,
            activeOilDtcs = listOf("P0524"),
            criticalOilDtcs = listOf("P0524"),
        )
        val assessment = OilHealthEngine.assess(profile, probe, nowMs = now)
        assertEquals(OilCheckVerdict.CRITICAL_STOP, assessment.verdict)
        assertEquals(OilFactorStatus.FAIL, assessment.factors.first { it.id == "dtc" }.status)
        assertEquals(OilFactorStatus.FAIL, assessment.factors.first { it.id == "oil_temp" }.status)
        assertEquals(OilFactorStatus.FAIL, assessment.factors.first { it.id == "fuel_trim" }.status)
        assertEquals(OilFactorStatus.FAIL, assessment.factors.first { it.id == "thermal_delta" }.status)
        assertTrue(assessment.warnings.isNotEmpty())
    }

    @Test
    fun missingSensorsDegradeGracefullyAndCodecRoundTrips() {
        val profile = OilServiceProfile(
            useCustomCar = true,
            customMake = "Suzuki",
            customModel = "S-Cross",
            customEngine = "1.5L",
            customCapacityWithFilterL = 3.9,
            customCapacityWithoutFilterL = 3.6,
            customViscosity = "0W-20",
            lastChangeOdometerKm = 45_000,
            currentOdometerKm = 48_000,
            drivingCondition = OilDrivingCondition.CITY_TRAFFIC,
        )
        val assessment = OilHealthEngine.assess(profile, OilSensorProbeResult())
        assertEquals("Suzuki S-Cross (1.5L)", assessment.spec.displayTitle)
        assertNotNull(assessment.factors.firstOrNull { it.id == "oil_temp" && it.status == OilFactorStatus.UNAVAILABLE })

        val encoded = OilServiceProfileCodec.encode(profile)
        val decoded = OilServiceProfileCodec.decode(encoded)
        assertEquals(profile.customMake, decoded.customMake)
        assertEquals(profile.customCapacityWithFilterL, decoded.customCapacityWithFilterL, 0.001)
        assertEquals(profile.drivingCondition, decoded.drivingCondition)
        assertEquals(profile.lastChangeOdometerKm, decoded.lastChangeOdometerKm)
    }
}
