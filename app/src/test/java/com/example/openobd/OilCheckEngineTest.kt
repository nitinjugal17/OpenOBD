package com.example.openobd

import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.oil.CarOilCapacityCatalog
import com.example.openobd.domain.oil.OilCheckVerdict
import com.example.openobd.domain.oil.OilDrivingCondition
import com.example.openobd.domain.oil.OilFactorStatus
import com.example.openobd.domain.oil.OilFuelScienceCatalog
import com.example.openobd.domain.oil.OilFuelType
import com.example.openobd.domain.oil.OilHealthEngine
import com.example.openobd.domain.oil.OilSensorParsers
import com.example.openobd.domain.oil.OilSensorProbeResult
import com.example.openobd.domain.oil.OilServiceProfile
import com.example.openobd.domain.oil.OilServiceProfileCodec
import com.example.openobd.domain.oil.OilSpecMatchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OilCheckEngineTest {

    @Test
    fun catalogCoversAllFuelTypesAndMatchesYearAccurately() {
        assertTrue(CarOilCapacityCatalog.allModels.size >= 95)
        assertTrue(CarOilCapacityCatalog.makes.size >= 18)
        CarOilCapacityCatalog.allModels.forEach { spec ->
            if (spec.fuelType.hasEngineOil) {
                assertTrue("${spec.id} with-filter capacity out of range", spec.capacityWithFilterL in 2.0..12.0)
                assertTrue("${spec.id} without-filter exceeds with-filter", spec.capacityWithoutFilterL <= spec.capacityWithFilterL)
                assertTrue("${spec.id} interval invalid", spec.normalIntervalKm in 5_000..25_000)
            } else {
                assertEquals("${spec.id} EV must have 0 L engine oil", 0.0, spec.capacityWithFilterL, 0.001)
                assertTrue("${spec.id} EV fluid interval invalid", spec.normalIntervalKm in 40_000..150_000)
            }
            assertTrue("${spec.id} viscosity blank", spec.viscosity.isNotBlank())
        }
        assertTrue(CarOilCapacityCatalog.search("Swift").any { it.make == "Maruti Suzuki" })
        assertTrue(CarOilCapacityCatalog.search("Nexon EV", fuelFilter = OilFuelType.EV).isNotEmpty())
        assertTrue(CarOilCapacityCatalog.search("Creta", "Hyundai").isNotEmpty())

        // Exact 2003 Honda Accord V6 match (must NOT match 2018-2025 1.5T!)
        val accord03 = CarOilCapacityCatalog.findMatchForVehicle(
            make = "Honda", model = "Accord", engine = "3.0L V6", fuelTypeHint = OilFuelType.PETROL, year = "2003",
        )
        assertNotNull(accord03)
        assertEquals("hn-accord-v6-03", accord03?.id)
        assertEquals(4.3, accord03?.capacityWithFilterL ?: 0.0, 0.01)

        // Fallback estimated spec for unlisted model never pretends to be a Swift
        val est = CarOilCapacityCatalog.buildEstimatedSpec(
            make = "Volvo", model = "XC90", year = "2019", engineHint = "2.0L Diesel", fuelType = OilFuelType.DIESEL,
        )
        assertTrue(est.isEstimated)
        assertTrue(est.specStandard.contains("ACEA C2 / C3"))
        assertEquals(5.6, est.capacityWithFilterL, 0.01)
    }

    @Test
    fun oilSensorParsersDecodeMode01AndFordMode22FramesAndRejectErrors() {
        assertEquals(95.0, OilSensorParsers.parseOilTempC("415C87") ?: -1.0, 0.01)
        assertEquals(92.0, OilSensorParsers.parseFordMode22OilTempC("62F45C84") ?: -1.0, 0.01)
        assertEquals(25.0, OilSensorParsers.parseAmbientTempC("41 46 41") ?: -1.0, 0.01)
        assertEquals(600L, OilSensorParsers.parseRunTimeSec("411F0258"))
        assertEquals(120, OilSensorParsers.parseMinutesWithMil("414D0078"))
        assertEquals(240, OilSensorParsers.parseMinutesSinceClear("414E00F0"))
        assertEquals(1_000.0, OilSensorParsers.parseDistanceSinceClearKm("413103E8") ?: -1.0, 0.01)
        assertEquals(250.0, OilSensorParsers.parseDistanceWithMilKm("412100FA") ?: -1.0, 0.01)
        assertEquals(100_000.0, OilSensorParsers.parseOdometerKm("41A6000F4240") ?: -1.0, 0.1)
        assertEquals(50.2, OilSensorParsers.parseFuelLevelPercent("412F80") ?: -1.0, 0.1)
        assertEquals(68.2, OilSensorParsers.parseEthanolPercent("4152AE") ?: -1.0, 0.2)
        assertEquals(78.4, OilSensorParsers.parseHybridBatteryPercent("415BC8") ?: -1.0, 0.2)
        assertEquals(14.2, OilSensorParsers.parseControlModuleVoltageV("41423778") ?: -1.0, 0.05)
        assertEquals(350.0, OilSensorParsers.parseEgtTempC("4178010F3C") ?: -1.0, 0.5)
        assertEquals(101.0, OilSensorParsers.parseBarometricKpa("413365") ?: -1.0, 0.01)

        assertNull(OilSensorParsers.parseOilTempC("NO DATA"))
        assertNull(OilSensorParsers.parseOilTempC("7F0112"))
        assertNull(OilSensorParsers.parseFordMode22OilTempC("7F2231"))
        assertNull(OilSensorParsers.parseOdometerKm("41A6000F"))
        assertNull(OilSensorParsers.parseRunTimeSec("BUS ERROR"))
    }

    @Test
    fun healthyOilShowsExplicitReasonsNotToChange() {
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
        val assessment = OilHealthEngine.assess(profile, probe, nowMs = now, matchSource = OilSpecMatchSource.LIVE_VIN_CARUSPEX)
        assertEquals(OilCheckVerdict.GOOD, assessment.verdict)
        assertTrue(assessment.decisionHeadline.startsWith("NO"))
        assertTrue(assessment.reasonsToKeep.size >= 4)
        assertTrue(assessment.reasonsToChange.isEmpty())
        assertTrue(assessment.unknownChecks.isNotEmpty())
        assertEquals(7_500, assessment.kmRemaining)
        assertEquals("HIGH", assessment.confidenceLabel)
    }

    @Test
    fun dieselDpfSootAndSevereDutyTriggerReasonsToChange() {
        val now = 1_750_000_000_000L
        val profile = OilServiceProfile(
            selectedCarId = "hy-creta-15d",
            lastChangeOdometerKm = 30_000,
            currentOdometerKm = 37_200,
            lastChangeDateMs = now - 150L * 86_400_000L,
            drivingCondition = OilDrivingCondition.SEVERE_HOT_DUSTY,
        )
        val probe = OilSensorProbeResult(
            dpfSootLoadPct = 86.0,
            dpfAshLoadPct = 72.0,
            dpfRegenActive = true,
            sourceLabel = "Live ECU",
        )
        val assessment = OilHealthEngine.assess(profile, probe, nowMs = now)
        assertEquals(OilCheckVerdict.CHANGE_NEEDED, assessment.verdict)
        assertTrue(assessment.decisionHeadline.startsWith("YES"))
        assertTrue(assessment.reasonsToChange.any { it.title.contains("Mileage", ignoreCase = true) })
        assertTrue(assessment.reasonsToChange.any { it.title.contains("DPF soot", ignoreCase = true) })
        assertTrue(assessment.recommendations.any { it.contains("black", ignoreCase = true) })
    }

    @Test
    fun evMapsToNoEngineOil_andAllFuelTypesMapCleanly() {
        assertEquals(OilFuelType.EV, DetectedFuelType.EV.toOilFuelType())
        assertEquals(OilFuelType.PHEV, DetectedFuelType.PHEV.toOilFuelType())
        assertEquals(OilFuelType.HYBRID_DIESEL, DetectedFuelType.HYBRID_DIESEL.toOilFuelType())
        assertEquals(OilFuelType.E85, DetectedFuelType.E85.toOilFuelType())
        assertEquals(OilFuelType.LPG, DetectedFuelType.LPG.toOilFuelType())
        assertEquals(OilFuelType.CNG, DetectedFuelType.CNG.toOilFuelType())
        assertEquals(OilFuelType.TURBO_PETROL, DetectedFuelType.TURBO_PETROL.toOilFuelType())

        OilFuelType.entries.forEach { ft ->
            val sci = OilFuelScienceCatalog.forFuel(ft)
            assertTrue(sci.keyCareRules.isNotEmpty())
        }

        val evAssessment = OilHealthEngine.assess(
            profile = OilServiceProfile(selectedCarId = "tt-nexon-ev", currentOdometerKm = 18_000),
            probe = OilSensorProbeResult(hybridBatteryPercent = 82.0, coolantTempC = 32.0),
        )
        assertEquals(OilCheckVerdict.EV_NOT_APPLICABLE, evAssessment.verdict)
        assertTrue(evAssessment.isEvNoEngineOil)
        assertTrue(evAssessment.refillWithFilterText.contains("BEV"))
        assertTrue(evAssessment.reasonsToKeep.isNotEmpty())
        assertTrue(evAssessment.reasonsToChange.isEmpty())
    }

    @Test
    fun ethanolCngPhevAndMisfireThermostatRulesWorkAccurately() {
        val now = 1_750_000_000_000L
        // Live E85 (68% ethanol) shortens petrol interval by 30%
        val flexAssess = OilHealthEngine.assess(
            profile = OilServiceProfile(selectedCarId = "ms-swift-12", lastChangeOdometerKm = 10_000, currentOdometerKm = 17_200),
            probe = OilSensorProbeResult(ethanolPercent = 68.0),
            nowMs = now,
        )
        assertEquals(7_000, flexAssess.effectiveIntervalKm)
        assertTrue(flexAssess.reasonsToChange.any { it.title.contains("ethanol", ignoreCase = true) })

        // CNG keeps oil looking clear — must warn against skipping by color
        val cngAssess = OilHealthEngine.assess(
            profile = OilServiceProfile(selectedCarId = "ms-wagonr-10", lastChangeOdometerKm = 5_000, currentOdometerKm = 7_000),
            probe = OilSensorProbeResult(),
            nowMs = now,
        )
        assertTrue(cngAssess.reasonsToKeep.any { it.title.contains("CNG", ignoreCase = true) })

        // Misfire + Thermostat + Critical P0524
        val critAssess = OilHealthEngine.assess(
            profile = OilServiceProfile(selectedCarId = "hn-city-15", lastChangeOdometerKm = 10_000, currentOdometerKm = 11_000, lastChangeDateMs = now - 30L * 86_400_000L),
            probe = OilSensorProbeResult(oilTempC = 129.0, coolantTempC = 96.0, ltftPercent = -16.5, activeOilDtcs = listOf("P0524", "P0302", "P0128"), criticalOilDtcs = listOf("P0524")),
            nowMs = now,
        )
        assertEquals(OilCheckVerdict.CRITICAL_STOP, critAssess.verdict)
        assertEquals(OilFactorStatus.FAIL, critAssess.factors.first { it.id == "dtc" }.status)
        assertEquals(OilFactorStatus.FAIL, critAssess.factors.first { it.id == "oil_temp" }.status)
        assertEquals(OilFactorStatus.FAIL, critAssess.factors.first { it.id == "fuel_trim" }.status)

        // PHEV calendar cap triggers even at low mileage
        val phevAssess = OilHealthEngine.assess(
            profile = OilServiceProfile(
                selectedCarId = "ty-rav4-phev",
                lastChangeOdometerKm = 5_000,
                currentOdometerKm = 7_200,
                lastChangeDateMs = now - 370L * 86_400_000L,
            ),
            probe = OilSensorProbeResult(),
            nowMs = now,
        )
        assertEquals(OilCheckVerdict.CHANGE_NEEDED, phevAssess.verdict)
        assertTrue(phevAssess.reasonsToChange.any { it.title.contains("age", ignoreCase = true) })
        assertFalse(phevAssess.isEvNoEngineOil)
    }

    @Test
    fun codecPreservesCustomFuelTypeAndHandlesLegacyJson() {
        val profile = OilServiceProfile(
            useCustomCar = true,
            customMake = "Suzuki",
            customModel = "S-Cross",
            customEngine = "1.5L",
            customFuelType = OilFuelType.E20_FLEX,
            customCapacityWithFilterL = 3.9,
            customCapacityWithoutFilterL = 3.6,
            customViscosity = "0W-20",
            lastChangeOdometerKm = 45_000,
            currentOdometerKm = 48_000,
            drivingCondition = OilDrivingCondition.CITY_TRAFFIC,
        )
        val decoded = OilServiceProfileCodec.decode(OilServiceProfileCodec.encode(profile))
        assertEquals(OilFuelType.E20_FLEX, decoded.customFuelType)
        assertEquals(OilFuelType.E20_FLEX, decoded.resolveSpec().fuelType)

        // Legacy JSON without customFuelType defaults cleanly to PETROL
        val legacy = OilServiceProfileCodec.decode("""{"useCustomCar":true,"customMake":"Ford","customModel":"Figo","customCapacityWithFilterL":4.1}""")
        assertEquals(OilFuelType.PETROL, legacy.customFuelType)
        assertEquals("Ford", legacy.customMake)
    }
}
