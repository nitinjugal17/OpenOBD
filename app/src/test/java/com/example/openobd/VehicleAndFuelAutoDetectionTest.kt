package com.example.openobd

import com.example.openobd.domain.anomaly.LiveAnomalyDetector
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.fuel.FuelEconomyEngine
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.EcuScanProfile
import com.example.openobd.domain.obd.IndianAndGlobalVehicleDatabase
import com.example.openobd.domain.obd.MilAndReadinessSnapshot
import com.example.openobd.domain.obd.VehicleAutoClassifier
import com.example.openobd.domain.obd.VinAndEcuDecoder
import com.example.openobd.domain.oil.CarOilCapacityCatalog
import com.example.openobd.domain.oil.OilFuelType
import com.example.openobd.domain.opendbc.DbcIndexEntry
import com.example.openobd.domain.opendbc.OpendbcFingerprinter
import com.example.openobd.domain.tpms.TpmsFuelType
import com.example.openobd.domain.tpms.TpmsUnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleAndFuelAutoDetectionTest {

    @Test
    fun indianWmis_andVx1Fix_decodeAccurately() {
        assertEquals("Ford India", VinAndEcuDecoder.decodeVinString("MAJXX12345A123456")?.manufacturer)
        assertEquals("Citroën India", VinAndEcuDecoder.decodeVinString("MZZXX12345A123456")?.manufacturer)
        assertEquals("Mahindra Reva EV", VinAndEcuDecoder.decodeVinString("MB7XX12345A123456")?.manufacturer)
        assertEquals("Mercedes-Benz India", VinAndEcuDecoder.decodeVinString("MBRXX12345A123456")?.manufacturer)
        assertEquals("Yugo / Zastava", IndianAndGlobalVehicleDatabase.indianAndExtraWmis["VX1"])
        assertNotNull(IndianAndGlobalVehicleDatabase.lookupIndianProfile("Skoda"))
        assertNotNull(IndianAndGlobalVehicleDatabase.lookupIndianProfile("Citroen"))
        // Maruti MBH & Nissan MDH use non-year character at pos 10 (yearRule == 2)
        assertNull(VinAndEcuDecoder.decodeVinString("MBHXX12345A123456")?.modelYear)
        assertNull(VinAndEcuDecoder.decodeVinString("MDHXX12345A123456")?.modelYear)
        // Strict rejection of corrupted I/O/Q or >17 char input
        assertNull(VinAndEcuDecoder.decodeVinString("1HGCM82633A004352X"))
        assertNull(VinAndEcuDecoder.decodeVinString("1HGCM8263IO004352"))
    }

    @Test
    fun vinAndUds22F190_multiFrameDecoding_handlesHeadersAndRawIsoTp() {
        // "1HGCM82633A004352" in hex
        val vinHex = "1HGCM82633A004352".map { "%02X".format(it.code) }.joinToString("")
        val withHeadersAndMultiEcu = buildString {
            appendLine("7E8 10 14 49 02 01 ${vinHex.substring(0, 6).chunked(2).joinToString(" ")}")
            appendLine("7E9 10 14 49 02 01 41 42 43") // second ECU must be ignored
            appendLine("7E8 21 ${vinHex.substring(6, 20).chunked(2).joinToString(" ")}")
            appendLine("7E8 22 ${vinHex.substring(20, 34).chunked(2).joinToString(" ")}")
        }
        val decoded0902 = VinAndEcuDecoder.decodeVinResponse(withHeadersAndMultiEcu)
        assertEquals("1HGCM82633A004352", decoded0902?.vin)
        assertEquals("0902", decoded0902?.sourceCommand)

        // Raw 4902 without 01 count byte must not drop first char '1'
        val noCountByte = "4902$vinHex"
        assertEquals("1HGCM82633A004352", VinAndEcuDecoder.decodeVinResponse(noCountByte)?.vin)

        // Negative 7F 09 response must return null
        assertNull(VinAndEcuDecoder.decodeVinResponse("7F 09 11"))

        // UDS 22F190 multi-frame fallback
        val udsVin = buildString {
            appendLine("014")
            appendLine("0: 62 F1 90 ${vinHex.substring(0, 6).chunked(2).joinToString(" ")}")
            appendLine("1: ${vinHex.substring(6, 20).chunked(2).joinToString(" ")}")
            appendLine("2: ${vinHex.substring(20, 34).chunked(2).joinToString(" ")}")
        }
        val decodedUds = VinAndEcuDecoder.decodeUdsVinResponse(udsVin)
        assertEquals("1HGCM82633A004352", decodedUds?.vin)
        assertEquals("22F190", decodedUds?.sourceCommand)
    }

    @Test
    fun mode0151_0152_015B_andFuelClassifier_detectAllPowertrains() {
        assertNull(VinAndEcuDecoder.decodeFuelType("41 51 00"))
        assertEquals("Hybrid (Regenerative)", VinAndEcuDecoder.decodeFuelType("41 51 16")) // 22 = 0x16
        assertEquals("Bifuel (Diesel)", VinAndEcuDecoder.decodeFuelType("41 51 17")) // 23 = 0x17
        assertEquals(50.19, VinAndEcuDecoder.decodeEthanolPercent("41 52 80") ?: 0.0, 0.2)
        assertEquals(80.0, VinAndEcuDecoder.decodeHybridBatteryPct("41 5B CC") ?: 0.0, 0.5)

        // Diesel detected from 0101 Compression Ignition even without 0151
        val dieselEcu = EcuDeepInfo(
            milReadiness = MilAndReadinessSnapshot(false, 0, compressionIgnition = true, emptyList()),
            supportedMode01Pids = setOf(0x01, 0x0C, 0x7A, 0x7C),
        )
        val dieselRes = VehicleAutoClassifier.classify(dieselEcu)
        assertEquals(DetectedFuelType.DIESEL, dieselRes.fuelType)
        assertTrue(dieselRes.fuelType.isDpfRelevant)
        assertTrue(dieselRes.fuelConfidencePct >= 80)

        // CNG detected from Mode 0151 Bifuel (CNG)
        val cngRes = VehicleAutoClassifier.classify(EcuDeepInfo(fuelTypeLabel = "Bifuel (CNG)"))
        assertEquals(DetectedFuelType.CNG, cngRes.fuelType)
        assertEquals("kg/h", cngRes.fuelType.flowUnitMetric)

        // EV detected from sparse PIDs + Mode 015B
        val evRes = VehicleAutoClassifier.classify(
            EcuDeepInfo(
                supportedMode01Pids = setOf(0x01, 0x5B),
                hybridBatteryPct = 82.0,
            )
        )
        assertEquals(DetectedFuelType.EV, evRes.fuelType)
        assertFalse(evRes.fuelType.isIceFuelFlowRelevant)

        // Manual override beats auto-detection
        val overrideRes = VehicleAutoClassifier.classify(
            ecuInfo = dieselEcu,
            manualFuelOverride = DetectedFuelType.CNG,
        )
        assertEquals(DetectedFuelType.CNG, overrideRes.fuelType)
        assertTrue(overrideRes.isManualOverride)
        assertEquals(100, overrideRes.fuelConfidencePct)

        // WMI-based scan profile suggestion
        assertEquals(EcuScanProfile.MAHINDRA_TATA_INDIA, EcuScanProfile.suggestForVehicle("", wmi = "MAT"))
        assertEquals(EcuScanProfile.MARUTI_SUZUKI_INDIA, EcuScanProfile.suggestForVehicle("", wmi = "MBH"))
        assertEquals(EcuScanProfile.HYUNDAI_KIA_UDS, EcuScanProfile.suggestForVehicle("", wmi = "MZB"))
        assertEquals(EcuScanProfile.TOYOTA_LEXUS_UDS, EcuScanProfile.suggestForVehicle("", wmi = "MBJ"))
    }

    @Test
    fun opendbcFingerprinter_identifiesVehicleByUniqueArbIdsAndIgnoresRadar() {
        val entries = listOf(
            DbcIndexEntry(name = "esr", make = "ADAS", title = "Radar", msgCount = 10, sigCount = 40, valCount = 0),
            DbcIndexEntry(name = "honda_civic_2022_can_generated", make = "Honda", title = "Honda Civic", msgCount = 50, sigCount = 300, valCount = 10),
            DbcIndexEntry(name = "toyota_corolla_2020_pt", make = "Toyota", title = "Toyota Corolla", msgCount = 40, sigCount = 250, valCount = 5),
        )
        val map = mapOf(
            "honda_civic_2022_can_generated" to setOf(0x17C, 0x158, 0x1A6, 0x305),
            "toyota_corolla_2020_pt" to setOf(0x2C1, 0x0B4, 0x224, 0x305),
        )
        val hits = OpendbcFingerprinter.match(
            observedIds = setOf(0x17C, 0x158, 0x305, 0x7E8),
            entries = entries,
            dbcArbIdMap = map,
        )
        assertTrue(hits.isNotEmpty())
        assertEquals("honda_civic_2022_can_generated", hits.first().entry.name)
        assertTrue(hits.first().uniqueHits >= 2)
    }

    @Test
    fun fuelEconomy_andAnomalyDetector_andOilAndTpms_adaptToFuelType() {
        // Fuel economy disables ICE burn math on EV
        val evEcon = FuelEconomyEngine().apply {
            configureForFuel(stoichAfr = 0.0, fuelDensityGramsPerLiter = 0.0, isElectric = true)
        }
        val evSnap = evEcon.ingest(VehicleHealthSnapshot(speedKmh = 40.0, rpm = 0.0, mafGramsPerSec = 5.0))
        assertFalse(evSnap.hasValidSample)
        assertTrue(evSnap.coachingTip.contains("Electric", ignoreCase = true))

        // Diesel computes lower L/h than petrol at same light-load MAF (lean excess air)
        val petrolEcon = FuelEconomyEngine()
        val dieselEcon = FuelEconomyEngine().apply {
            configureForFuel(stoichAfr = 14.5, fuelDensityGramsPerLiter = 835.0, isDiesel = true)
        }
        val idle = VehicleHealthSnapshot(speedKmh = 0.0, rpm = 800.0, mafGramsPerSec = 8.0, engineLoadPercent = 20.0)
        val pFlow = petrolEcon.ingest(idle).fuelFlowLph ?: 99.0
        val dFlow = dieselEcon.ingest(idle).fuelFlowLph ?: 99.0
        assertTrue("Expected diesel lean idle flow ($dFlow) < petrol ($pFlow)", dFlow < pFlow)

        // Anomaly detector skips ICE-only alerts on EV
        val evDet = LiveAnomalyDetector().apply { setFuelType(DetectedFuelType.EV) }
        val evAlerts = evDet.ingest(
            VehicleHealthSnapshot(
                timestampMs = 1_000L,
                coolantTempC = 40.0,
                stftPercent = 25.0,
                ltftPercent = 10.0,
                voltageV = 13.8,
                rpm = 0.0,
            )
        )
        assertTrue("EV must not trigger ICE trim/thermostat alerts: $evAlerts", evAlerts.isEmpty())

        // Oil catalog prefers matching fuelType
        val hyundaiDiesel = CarOilCapacityCatalog.findMatchForVehicle("Hyundai", "Creta", "", OilFuelType.DIESEL)
        val hyundaiPetrol = CarOilCapacityCatalog.findMatchForVehicle("Hyundai", "Creta", "", OilFuelType.PETROL)
        if (hyundaiDiesel != null && hyundaiPetrol != null) {
            assertEquals(OilFuelType.DIESEL, hyundaiDiesel.fuelType)
        }

        // TPMS distinguishes Hybrid Diesel & Propane
        assertEquals(TpmsFuelType.DIESEL, TpmsUnitConverter.mapFuelTypeFromObdLabel("Hybrid (Diesel)"))
        assertEquals(TpmsFuelType.GASOLINE, TpmsUnitConverter.mapFuelTypeFromObdLabel("Propane"))
    }
}
