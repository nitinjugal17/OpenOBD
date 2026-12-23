package com.example.openobd

import com.example.openobd.domain.obd.ActionPriority
import com.example.openobd.domain.obd.DecodedVinInfo
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.EcuHealthAnalyzer
import com.example.openobd.domain.obd.EcuTypeClassification
import com.example.openobd.domain.obd.IndianAndGlobalVehicleDatabase
import com.example.openobd.domain.obd.MilAndReadinessSnapshot
import com.example.openobd.domain.obd.ReadinessMonitorStatus
import com.example.openobd.domain.obd.VinAndEcuDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EcuHealthAndIndianBrandsTest {

    @Test
    fun recognizesMajorIndianVehicleBrandsFromVinWmi() {
        val cases = listOf(
            "MA3EJKD1S00123456" to "Maruti Suzuki",
            "MAT621000L0123456" to "Tata Motors",
            "MA1TA2XMKN0123456" to "Mahindra & Mahindra",
            "MALB251CLM0123456" to "Hyundai India",
            "MZBFE811LN0123456" to "Kia India",
            "MAKGM667KN0123456" to "Honda Cars India",
            "MBJB23BT800123456" to "Toyota Kirloskar India",
            "MEEHBC005N0123456" to "Renault India",
            "MDHFBAD17N0123456" to "Nissan India",
            "MEXC1660XN0123456" to "Volkswagen / Škoda India",
            "MZ7ED111KN0123456" to "MG Motor India",
            "MB1AA12E3N0123456" to "Ashok Leyland",
            "MC2123456N0123456" to "Eicher / VE Commercial",
        )
        for ((vin, expectedMake) in cases) {
            val decoded = VinAndEcuDecoder.decodeVinString(vin)
            assertNotNull("Expected decode for $vin", decoded)
            assertEquals("Mismatch for $vin", expectedMake, decoded!!.manufacturer)
        }
    }

    @Test
    fun classifiesEcuTypesAndInfersSuppliers() {
        assertEquals(
            EcuTypeClassification.CNG_LPG_BIFUEL_ECM,
            IndianAndGlobalVehicleDatabase.classifyEcuType("Bifuel (CNG)", false, null, emptyList(), "OBD-II"),
        )
        assertEquals(
            EcuTypeClassification.DIESEL_CRDI_ECM,
            IndianAndGlobalVehicleDatabase.classifyEcuType("Diesel", true, "EDC17", emptyList(), "IOBD-II (India)"),
        )
        assertEquals(
            EcuTypeClassification.EV_VCU_BMS,
            IndianAndGlobalVehicleDatabase.classifyEcuType("Electric (EV)", false, "BMS-Main", emptyList(), null),
        )
        assertEquals(
            EcuTypeClassification.HYBRID_POWERTRAIN_ECU,
            IndianAndGlobalVehicleDatabase.classifyEcuType("Hybrid (Gasoline)", false, "ECM", listOf("7EA · Hybrid / HV Controller"), "JOBD"),
        )

        val keihin = IndianAndGlobalVehicleDatabase.inferVendorFamily("37805-RBB-A560", "37820-RBB-A56", "ECM", "Honda")
        assertEquals("Keihin", keihin.vendorName)

        val bosch = IndianAndGlobalVehicleDatabase.inferVendorFamily("EDC17C69-1037", null, "ECM", "Tata Motors")
        assertEquals("Bosch", bosch.vendorName)

        val indianFallback = IndianAndGlobalVehicleDatabase.inferVendorFamily(null, null, null, "Maruti Suzuki")
        assertTrue(indianFallback.vendorName.contains("Bosch"))
    }

    @Test
    fun scoresHealthyEcuGradeAAndFlagsDegradedEcuWithConcreteActions() {
        val goodMonitors = listOf(
            ReadinessMonitorStatus("Misfire", true, true, true),
            ReadinessMonitorStatus("Catalyst", true, true, false),
            ReadinessMonitorStatus("O2 Sensor", true, true, false),
        )
        val healthyInfo = EcuDeepInfo(
            vinInfo = VinAndEcuDecoder.decodeVinString("1HGCM82633A004352"),
            calibrationId = "37805-RBB-A560",
            cvn = "A1B2C3D4",
            ecuName = "ECM-EngineCtrl",
            batteryVoltageV = 13.8,
            obdStandardLabel = "OBD-II (CARB)",
            fuelTypeLabel = "Gasoline",
            milReadiness = MilAndReadinessSnapshot(false, 0, false, goodMonitors),
            distanceSinceClearKm = 420.0,
            detectedModules = listOf("7E8 · Engine ECM", "7E9 · Transmission TCM"),
        )
        val healthyMetrics = EcuHealthAnalyzer.computeMetricsFromSamples(
            latenciesMs = listOf(42L, 48L, 45L, 51L),
            successCount = 4,
            totalCount = 4,
            voltageSamples = listOf(13.8, 13.7, 13.8),
        )
        val goodReport = EcuHealthAnalyzer.analyze(healthyInfo, healthyMetrics)
        assertEquals("A", goodReport.grade)
        assertTrue(goodReport.overallScore >= 90)
        assertEquals(EcuTypeClassification.GASOLINE_EFI_ECM, goodReport.ecuType)

        // Degraded Tata diesel with low voltage, flaky bus, MIL ON, incomplete readiness
        val badMonitors = listOf(
            ReadinessMonitorStatus("Misfire", true, true, true),
            ReadinessMonitorStatus("PM Filter", true, false, false),
            ReadinessMonitorStatus("NOx / SCR", true, false, false),
        )
        val badInfo = EcuDeepInfo(
            vinInfo = DecodedVinInfo("MAT621000L0123456", "MAT", "Tata Motors", "Asia", "2020", "L", "123456", false),
            calibrationId = "EDC17C69-998",
            batteryVoltageV = 11.7,
            obdStandardLabel = "IOBD-II (India)",
            fuelTypeLabel = "Diesel",
            milReadiness = MilAndReadinessSnapshot(true, 2, true, badMonitors),
            freezeFrameDtc = "P0217",
            distanceSinceClearKm = 4.0,
            detectedModules = listOf("7E8 · Engine ECM"),
        )
        val badMetrics = EcuHealthAnalyzer.computeMetricsFromSamples(
            latenciesMs = listOf(320L, 620L),
            successCount = 2,
            totalCount = 4,
            voltageSamples = listOf(11.7, 10.9, 11.8),
        )
        val badReport = EcuHealthAnalyzer.analyze(badInfo, badMetrics, storedDtcCount = 2, pendingDtcCount = 1, permanentDtcCount = 1)
        assertTrue("Expected degraded/poor score < 55, got ${badReport.overallScore}", badReport.overallScore < 55)
        assertEquals(EcuTypeClassification.DIESEL_CRDI_ECM, badReport.ecuType)
        assertTrue(badReport.complianceLabel.contains("BS6"))
        assertTrue(badReport.recommendedActions.any { it.priority == ActionPriority.HIGH && it.title.contains("Battery") })
        assertTrue(badReport.recommendedActions.any { it.title.contains("Diesel CRDi") })
        assertTrue(badReport.recommendedActions.any { it.title.contains("Tata Motors") })
    }
}
