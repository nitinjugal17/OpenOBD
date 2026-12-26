package com.example.openobd

import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.SavedTpmsSensorsCodec
import com.example.openobd.domain.tpms.TireLoadConfig
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TirePressureCalculator
import com.example.openobd.domain.tpms.TireSpeedRating
import com.example.openobd.domain.tpms.TpmsDiscrepancyCategory
import com.example.openobd.domain.tpms.TpmsFuelType
import com.example.openobd.domain.tpms.TpmsMassUnit
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.tpms.TpmsObdVehicleContext
import com.example.openobd.domain.tpms.TpmsPressureUnit
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.TpmsTempUnit
import com.example.openobd.domain.tpms.TpmsUnitConverter
import com.example.openobd.domain.tpms.TpmsVolumeUnit
import com.example.openobd.domain.tpms.WheelActionSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TpmsUnitsAndVehicleTest {

    @Test
    fun pressureRoundTripsAcrossAllWorldwideUnits() {
        val basePsi = 33.5
        for (unit in TpmsPressureUnit.entries) {
            val converted = TpmsUnitConverter.fromPsi(basePsi, unit)
            val back = TpmsUnitConverter.toPsi(converted, unit)
            assertEquals("Round-trip failed for $unit", basePsi, back, 1e-6)
        }
        assertEquals("2.31 bar", TpmsUnitConverter.formatPressure(33.5, TpmsPressureUnit.BAR))
        assertEquals("231 kPa", TpmsUnitConverter.formatPressure(33.5, TpmsPressureUnit.KPA))
        assertEquals("2.36 kg/cm²", TpmsUnitConverter.formatPressure(33.5, TpmsPressureUnit.KG_CM2))
        assertEquals("2.28 atm", TpmsUnitConverter.formatPressure(33.5, TpmsPressureUnit.ATM))
        assertEquals("33.5 PSI", TpmsUnitConverter.formatPressure(33.5, TpmsPressureUnit.PSI))
    }

    @Test
    fun tempMassAndVolumeRoundTrips() {
        assertEquals(32.0, TpmsUnitConverter.fromCelsius(0.0, TpmsTempUnit.FAHRENHEIT), 1e-6)
        assertEquals(212.0, TpmsUnitConverter.fromCelsius(100.0, TpmsTempUnit.FAHRENHEIT), 1e-6)
        assertEquals(25.0, TpmsUnitConverter.toCelsius(77.0, TpmsTempUnit.FAHRENHEIT), 1e-6)
        assertEquals(18.0, TpmsUnitConverter.fromCelsiusDelta(10.0, TpmsTempUnit.FAHRENHEIT), 1e-6)

        assertEquals(1500.0, TpmsUnitConverter.toKg(TpmsUnitConverter.fromKg(1500.0, TpmsMassUnit.LB), TpmsMassUnit.LB), 1e-6)
        assertEquals(55.0, TpmsUnitConverter.toLiters(TpmsUnitConverter.fromLiters(55.0, TpmsVolumeUnit.GALLONS), TpmsVolumeUnit.GALLONS), 1e-6)
    }

    @Test
    fun parsesIsoTireSizeSpecCorrectly() {
        val spec = TpmsUnitConverter.parseTireSizeSpec("205/55 R16")
        assertNotNull(spec)
        assertEquals("205/55 R16", spec!!.normalizedCode)
        assertEquals(205, spec.widthMm)
        assertEquals(55, spec.aspectRatioPct)
        assertEquals(16.0, spec.rimInches, 1e-6)
        assertEquals(112.75, spec.sidewallMm, 0.01)
        assertEquals(631.9, spec.overallDiameterMm, 0.2)
        assertTrue(spec.revsPerKm in 500.0..508.0)

        assertNotNull(TpmsUnitConverter.parseTireSizeSpec("P215/60R16 95H"))
        assertNull(TpmsUnitConverter.parseTireSizeSpec("invalid"))
    }

    @Test
    fun parsesObdFuelTypeAndPid2FFuelLevel() {
        assertEquals(TpmsFuelType.DIESEL, TpmsUnitConverter.mapFuelTypeFromObdLabel("Diesel"))
        assertEquals(TpmsFuelType.GASOLINE, TpmsUnitConverter.mapFuelTypeFromObdLabel("Gasoline / Petrol"))
        assertEquals(TpmsFuelType.E85, TpmsUnitConverter.mapFuelTypeFromObdLabel("Ethanol E85"))
        assertEquals(TpmsFuelType.HYBRID, TpmsUnitConverter.mapFuelTypeFromObdLabel("Hybrid Electric"))
        assertEquals(TpmsFuelType.EV, TpmsUnitConverter.mapFuelTypeFromObdLabel("Electric"))
        assertNull(TpmsUnitConverter.mapFuelTypeFromObdLabel(""))

        assertEquals(50, TpmsUnitConverter.parsePid2FFuelLevelPct("41 2F 80"))
        assertEquals(100, TpmsUnitConverter.parsePid2FFuelLevelPct("41 2F FF"))
        assertEquals(0, TpmsUnitConverter.parsePid2FFuelLevelPct("41 2F 00"))
        assertNull(TpmsUnitConverter.parsePid2FFuelLevelPct("NO DATA"))
    }

    @Test
    fun detectsThermalColdSpeedRatingAndTreadDiscrepanciesInConfiguredUnits() {
        val now = 1_000_000L
        val load = TireLoadConfig(
            placardFrontPsi = 33.0,
            placardRearPsi = 32.0,
            ambientTempC = -2.0,
            speedRating = TireSpeedRating.S, // 180 km/h
            nitrogenFilled = true,
            minTreadDepthMm = 3.0,
            measuredTreadDepthMm = 2.4,
        )
        val mon = TpmsMonitoringConfig(
            pressureUnit = TpmsPressureUnit.BAR,
            tempUnit = TpmsTempUnit.FAHRENHEIT,
            maxTireTempC = 65.0,
            checkSpeedRatingLimit = true,
            lowPressureWarnDeltaPsi = 4.0,
        )
        val obd = TpmsObdVehicleContext(
            isObdConnected = true,
            liveAmbientTempC = -2.0,
            liveSpeedKmh = 165.0, // >= 90% of 180 km/h -> WARNING
        )
        val readings = mapOf(
            TirePosition.FL to TpmsSensorReading(TirePosition.FL, "ID1", 28.0, 68.0, 90, sourceLabel = "SIM", timestampMs = now),
            TirePosition.FR to TpmsSensorReading(TirePosition.FR, "ID2", 33.0, 28.0, 90, sourceLabel = "SIM", timestampMs = now),
            TirePosition.RL to TpmsSensorReading(TirePosition.RL, "ID3", 32.0, 27.0, 90, sourceLabel = "SIM", timestampMs = now),
            TirePosition.RR to TpmsSensorReading(TirePosition.RR, "ID4", 32.0, 27.0, 90, sourceLabel = "SIM", timestampMs = now),
        )
        val breakdown = TirePressureCalculator.calculate(load)
        val recs = TirePressureCalculator.evaluateWheels(readings, breakdown, mon, now)
        val discs = TirePressureCalculator.detectDiscrepancies(
            readings = readings,
            savedSensors = emptyList(),
            wheelRecs = recs,
            breakdown = breakdown,
            monitoringConfig = mon,
            nowMs = now,
            loadConfig = load,
            obdVehicleContext = obd,
        )

        val thermal = discs.firstOrNull { it.category == TpmsDiscrepancyCategory.THERMAL_LIMIT }
        assertNotNull("Expected THERMAL_LIMIT discrepancy", thermal)
        assertTrue(thermal!!.title.contains("°F"))
        assertTrue(thermal.detail.contains("Nitrogen"))

        val cold = discs.firstOrNull { it.category == TpmsDiscrepancyCategory.COLD_WEATHER }
        assertNotNull("Expected COLD_WEATHER discrepancy", cold)
        assertTrue(cold!!.title.contains("°F"))
        assertTrue(cold.detail.contains("bar"))

        val speedWarn = discs.firstOrNull { it.category == TpmsDiscrepancyCategory.SPEED_RATING }
        assertNotNull("Expected SPEED_RATING warning", speedWarn)
        assertEquals(WheelActionSeverity.WARNING, speedWarn!!.severity)

        val treadWarn = discs.firstOrNull { it.category == TpmsDiscrepancyCategory.TREAD_DEPTH }
        assertNotNull("Expected TREAD_DEPTH warning", treadWarn)
        assertEquals(WheelActionSeverity.WARNING, treadWarn!!.severity)

        // Verify critical tread depth & critical speed rating
        val critDiscs = TirePressureCalculator.detectDiscrepancies(
            readings = readings,
            savedSensors = emptyList(),
            wheelRecs = recs,
            breakdown = breakdown,
            monitoringConfig = mon,
            nowMs = now,
            loadConfig = load.copy(measuredTreadDepthMm = 1.5),
            obdVehicleContext = obd.copy(liveSpeedKmh = 185.0),
        )
        assertEquals(
            WheelActionSeverity.CRITICAL,
            critDiscs.first { it.category == TpmsDiscrepancyCategory.SPEED_RATING }.severity,
        )
        assertEquals(
            WheelActionSeverity.CRITICAL,
            critDiscs.first { it.category == TpmsDiscrepancyCategory.TREAD_DEPTH }.severity,
        )
    }

    @Test
    fun backupBundleV2RoundTripsUnitsThresholdsAndLoadConfig() {
        val sensors = listOf(
            SavedTpmsSensor(address = "AA:BB:CC:DD:EE:05", name = "Stepney", position = TirePosition.SPARE),
        )
        val monCfg = TpmsMonitoringConfig(
            pressureUnit = TpmsPressureUnit.KG_CM2,
            tempUnit = TpmsTempUnit.FAHRENHEIT,
            massUnit = TpmsMassUnit.LB,
            volumeUnit = TpmsVolumeUnit.GALLONS,
            maxTireTempC = 68.0,
            lowPressureWarnDeltaPsi = 4.5,
            highPressureWarnDeltaPsi = 6.0,
            autoSyncObdVehicleDetails = false,
            checkSpeedRatingLimit = true,
        )
        val loadCfg = TireLoadConfig(
            curbWeightKg = 1620.0,
            tireSizeCode = "225/45 R17",
            speedRating = TireSpeedRating.V,
            nitrogenFilled = true,
            minTreadDepthMm = 3.5,
            measuredTreadDepthMm = 6.2,
        )

        val encoded = SavedTpmsSensorsCodec.encodeBackup(sensors, monCfg, loadCfg)
        val decoded = SavedTpmsSensorsCodec.decodeBackup(encoded)
        assertNotNull(decoded)
        assertEquals(2, decoded!!.version)
        assertEquals(TpmsPressureUnit.KG_CM2, decoded.monitoringConfig.pressureUnit)
        assertEquals(TpmsTempUnit.FAHRENHEIT, decoded.monitoringConfig.tempUnit)
        assertEquals(TpmsMassUnit.LB, decoded.monitoringConfig.massUnit)
        assertEquals(TpmsVolumeUnit.GALLONS, decoded.monitoringConfig.volumeUnit)
        assertEquals(68.0, decoded.monitoringConfig.maxTireTempC, 1e-6)
        assertEquals("225/45 R17", decoded.loadConfig?.tireSizeCode)
        assertEquals(TireSpeedRating.V, decoded.loadConfig?.speedRating)
        assertEquals(true, decoded.loadConfig?.nitrogenFilled)
        assertEquals(6.2, decoded.loadConfig?.measuredTreadDepthMm ?: 0.0, 1e-6)

        // Legacy v1 JSON without loadConfig or new fields should still decode cleanly
        val legacyJson = """{"version":1,"exportedAtMs":123,"sensors":[],"monitoringConfig":{"spareEnabled":true,"spareTargetPsi":38.0}}"""
        val legacy = SavedTpmsSensorsCodec.decodeBackup(legacyJson)
        assertNotNull(legacy)
        assertNull(legacy!!.loadConfig)
        assertEquals(TpmsPressureUnit.PSI, legacy.monitoringConfig.pressureUnit)
        assertEquals(38.0, legacy.monitoringConfig.spareTargetPsi, 1e-6)
    }
}
