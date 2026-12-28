package com.example.openobd

import com.example.openobd.data.connectors.ConnectorLibsRepository
import com.example.openobd.domain.connectors.CollatedDtcSourceLine
import com.example.openobd.domain.connectors.CollatedTelemetryInput
import com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
import com.example.openobd.domain.connectors.DtcAgreementStatus
import com.example.openobd.domain.connectors.SpecComparisonStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class ConnectorLibsTest {

    private fun assetRepository(): ConnectorLibsRepository {
        val candidates = listOf(
            File("src/main/assets"),
            File("app/src/main/assets"),
        )
        val root = candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/assets from ${File(".").absolutePath}")
        return ConnectorLibsRepository { relPath -> FileInputStream(File(root, relPath)) }
    }

    @Test
    fun offlineBundles_loadExactCountsAndMatchIndianAndGlobalVehicles() = runBlocking {
        val repo = assetRepository()
        repo.ensureLoaded()
        val st = repo.stats()

        assertTrue(st.loaded)
        assertEquals(18_655, st.wal33dRowCount)
        assertEquals(12_122, st.wal33dUniqueCodes)
        assertEquals(33, st.wal33dManufacturers)
        assertEquals(31_520, st.gor3aEngineCount)
        assertEquals(161, st.gor3aMakeCount)
        assertEquals(24, st.meterAppSourceCount)
        assertEquals(1_649, st.meterAppMakeCount)
        assertEquals(40_452, st.meterAppModelNameCount)
        assertEquals(49_130, st.meterAppGroupedEntries)
        assertEquals(228_513, st.meterAppExpandedRowCount)

        // 1. Wal33D OEM collision detection on real code P1106 (Honda/Acura BARO vs GM/Chevy MAP)
        val p1106Honda = requireNotNull(repo.lookupWal33d("P1106", "Honda"))
        assertTrue(p1106Honda.hasManufacturerDivergence)
        assertEquals("HONDA", p1106Honda.oemExact?.manufacturer)
        assertTrue(p1106Honda.oemExact?.description?.contains("BARO", ignoreCase = true) == true)

        val p1106Gm = requireNotNull(repo.lookupWal33d("P1106", "Chevrolet"))
        assertEquals("CHEVY", p1106Gm.oemExact?.manufacturer)
        assertTrue(p1106Gm.oemExact?.description?.contains("MAP", ignoreCase = true) == true)

        // 2. Global vehicle match: 2003 Honda Accord
        val accordEngines = repo.findGor3aEngines("Honda", "Accord", 2003, fuelHint = "Gasoline", displacementCcHint = 2998, cylindersHint = 6)
        assertTrue(accordEngines.isNotEmpty())
        assertTrue(accordEngines.first().model.contains("Accord", ignoreCase = true))
        val accordMeter = repo.matchMeterApp("Honda", "Accord", 2003)
        assertTrue(accordMeter.isNotEmpty())
        assertEquals("Passenger Car", accordMeter.first().vehicleTypeName)

        // 3. Indian vehicle alias match: Maruti Suzuki Swift & Tata Nexon
        val swiftEngines = repo.findGor3aEngines("Maruti Suzuki", "Swift", 2018)
        assertTrue(swiftEngines.isNotEmpty())
        val nexonEngines = repo.findGor3aEngines("Tata", "Nexon", 2021)
        assertTrue(nexonEngines.isNotEmpty())
        val swiftMeter = repo.matchMeterApp("Maruti Suzuki", "Swift", 2018)
        assertTrue(swiftMeter.isNotEmpty())

        // 4. Collated DTC conflict + full report generation
        val collatedDtc = CollatedVehicleIntelligenceEngine.collateDtc(
            code = "P1106",
            sourceLines = listOf(
                CollatedDtcSourceLine("Caruspex", "Barometric Pressure Circuit Range/Performance"),
            ),
            wal33dResult = p1106Honda,
            severityLabel = "warning",
        )
        assertEquals(DtcAgreementStatus.CONFLICT_REVIEW, collatedDtc.agreementStatus)
        assertTrue(collatedDtc.hasOemCollision)
        assertTrue(collatedDtc.collisionNote.contains("Code varies by OEM"))

        val offlineReport = CollatedVehicleIntelligenceEngine.buildReport(
            vehicleLabel = "2016 Honda Cars India",
            vin = "MAKGH775DG4003825",
            telemetry = CollatedTelemetryInput(
                isConnected = false,
                detectedFuelLabel = "Unknown / Detecting",
            ),
            meterAppMatches = emptyList(),
            gor3aVariants = accordEngines.take(2),
            collatedDtcs = listOf(collatedDtc),
            stats = st,
        )
        assertEquals("OFFLINE", offlineReport.dataModeLabel)
        assertTrue(offlineReport.indiaCoverageNote.contains("Indian-market note"))
        assertTrue(offlineReport.markdownReport.contains("ODbL 1.0"))
        assertTrue(offlineReport.markdownReport.contains("Wal33D/dtc-database (MIT)"))
        assertTrue(offlineReport.markdownReport.contains("MeterApp/vehicle-db (ISC)"))
        assertTrue(offlineReport.telemetryComparisons.any { it.status == SpecComparisonStatus.UNAVAILABLE })
        assertTrue(
            offlineReport.telemetryComparisons.any {
                it.metric == "Fuel System" &&
                    it.status == SpecComparisonStatus.UNAVAILABLE &&
                    it.liveOrDetectedValue == "—"
            },
        )

        // 5. Live telemetry drift detection
        val liveReport = CollatedVehicleIntelligenceEngine.buildReport(
            vehicleLabel = "2003 Honda Accord",
            vin = "1HGCM82633A004352",
            telemetry = CollatedTelemetryInput(
                isConnected = true,
                detectedFuelLabel = "Diesel", // deliberate mismatch vs Gasoline!
                liveFuelLPer100km = 25.0,     // deliberate high fuel drift!
                dynoPeakWhp = 105.0,          // deliberate low WHP vs crank!
                bestZeroTo100Sec = 14.5,      // deliberate slow 0-100!
                vpicTitle = "2003 HONDA Accord EX-V6",
                caruspexGenTitle = "Honda Accord 7th gen",
            ),
            meterAppMatches = accordMeter.take(2),
            gor3aVariants = accordEngines.take(2),
            collatedDtcs = listOf(collatedDtc),
            stats = st,
        )
        assertEquals("LIVE", liveReport.dataModeLabel)
        assertEquals("HIGH", liveReport.consensusConfidence)
        assertTrue(liveReport.telemetryComparisons.any { it.metric == "Fuel System" && it.status == SpecComparisonStatus.DELTA })

        // 6. Regional subsidiary normalization + full module links + Caruspex/OBDb/opendbc report sections
        assertEquals("Honda" to "", CollatedVehicleIntelligenceEngine.normalizeQueryMakeAndModel("Honda Cars India", ""))
        assertEquals("Honda" to "", CollatedVehicleIntelligenceEngine.normalizeQueryMakeAndModel("Honda", "Cars India"))
        assertEquals("Maruti Suzuki" to "Swift", CollatedVehicleIntelligenceEngine.normalizeQueryMakeAndModel("Maruti Suzuki", "Swift"))
        val linkedReport = CollatedVehicleIntelligenceEngine.buildReport(
            vehicleLabel = "2016 Honda Cars India",
            vin = "MAKGH775DG4003825",
            telemetry = CollatedTelemetryInput(
                isConnected = true,
                caruspexVinSummary = "Honda Cars India · India · MY 2016",
                caruspexGenTitle = "Honda Jazz / Fit GK",
                caruspexSocketSpot = "Under dash left",
                caruspexEcuCount = 12,
                caruspexEcuSamples = listOf("ECM (0x7E0)", "ABS (0x760)"),
                caruspexRecallCount = 2,
                caruspexRecallSamples = listOf("IN-01: Airbag inflator check"),
                obdbMatchedRepos = listOf("Honda-Civic"),
                obdbRecommendedPids = listOf("Coolant [0105] °C"),
                opendbcMatchedDbcs = listOf("honda_civic_touring_2016_can_generated.dbc (56 msgs / 320 sigs)"),
                opendbcSampleMessages = listOf("0x158 ENGINE_DATA"),
                hondaMatchedSystemCount = 182,
                hondaCanRuleCount = 118,
                obdexTotalCodes = 9533,
                mechObdiumUnionDtcs = 4730,
                mechObdiumGmePids = 127,
                cachedDiyGuideCount = 1,
            ),
            meterAppMatches = accordMeter.take(1),
            gor3aVariants = accordEngines.take(1),
            collatedDtcs = listOf(collatedDtc),
            stats = st,
        )
        assertTrue(linkedReport.moduleLinks.size >= 12)
        assertTrue(linkedReport.moduleLinks.any { it.title == "Caruspex Hub" && it.active && it.argument == "Honda" })
        assertTrue(linkedReport.moduleLinks.any { it.title == "OBDb Signalsets" && it.active })
        assertTrue(linkedReport.moduleLinks.any { it.title == "commaai/opendbc" && it.active })
        assertTrue(linkedReport.markdownReport.contains("## Caruspex Offline Intelligence"))
        assertTrue(linkedReport.markdownReport.contains("## OBDb & opendbc Protocol Links"))
        assertTrue(linkedReport.markdownReport.contains("Honda HDS 36K: 182 systems"))
    }
}
