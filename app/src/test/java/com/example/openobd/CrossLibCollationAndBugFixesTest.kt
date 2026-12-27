package com.example.openobd

import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.OfficialPortalClassifier
import com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge
import com.example.openobd.domain.bridge.VehicleMakeNormalizer
import com.example.openobd.domain.caruspex.CaruspexGeneration
import com.example.openobd.domain.caruspex.CaruspexVinDecoder
import com.example.openobd.domain.dtc.FixLikelihood
import com.example.openobd.domain.dtc.MotorsportAiEnhancer
import com.example.openobd.domain.dtc.MotorsportDtcReport
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.honda.HondaConverter
import com.example.openobd.domain.honda.HondaUdsAllowlist
import com.example.openobd.domain.honda.HondaValueConverter
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcDatabase
import com.example.openobd.domain.obd.DtcDecoder
import com.example.openobd.domain.obd.DtcManufacturer
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.DtcSeverity
import com.example.openobd.domain.obd.DtcSeverityClassifier
import com.example.openobd.domain.obd.IndianAndGlobalVehicleDatabase
import com.example.openobd.domain.obdb.ObdbCommandDef
import com.example.openobd.domain.obdb.ObdbSignalDecoder
import com.example.openobd.domain.oil.CarOilCapacityCatalog
import com.example.openobd.domain.opendbc.DbcIndexEntry
import com.example.openobd.domain.opendbc.OpendbcParser
import com.example.openobd.domain.wiring.WiringDiagnosticsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossLibCollationAndBugFixesTest {

    @Test
    fun dtcDatabase_lookupBest_respectsManufacturerForSharedP1326() {
        val hyundai = DtcDatabase.lookupBest("P1326", DtcManufacturer.fromMakeHint("Hyundai"))
        assertNotNull(hyundai)
        assertEquals(DtcManufacturer.HYUNDAI_KIA, hyundai?.manufacturer)
        assertEquals(DtcSeverity.CRITICAL, hyundai?.severity)

        val vw = DtcDatabase.lookupBest("P1326", DtcManufacturer.fromMakeHint("Volkswagen"))
        assertNotNull(vw)
        assertEquals(DtcManufacturer.VOLKSWAGEN_AUDI, vw?.manufacturer)
    }

    @Test
    fun dtcDecoder_decodesPaddedIso9141AndSingleEcuMultiFrameAth1() {
        val padded = DtcDecoder.decodeResponse(DtcMode.STORED_03, "43 01 71 00 00 00 00")
        assertEquals(listOf("P0171"), padded.map { it.code })

        val padded2 = DtcDecoder.decodeResponse(DtcMode.STORED_03, "43 02 01 00 00 00 00")
        assertEquals(listOf("P0201"), padded2.map { it.code })

        // CAN 7-byte counted frame with 1-byte trailing 00 pad (slot 2 = 0300 != 0000) still strips count byte!
        val canCounted = DtcDecoder.decodeResponse(DtcMode.STORED_03, "43 02 01 71 03 00 00")
        assertEquals(listOf("P0171", "P0300"), canCounted.map { it.code })

        val multiFrame = """
            7E8 10 0C 43 04 01 71 03 00
            7E8 21 04 20 01 28 00 00 00
        """.trimIndent()
        val stitched = DtcDecoder.decodeResponse(DtcMode.STORED_03, multiFrame)
        assertTrue(stitched.map { it.code }.containsAll(listOf("P0171", "P0300", "P0420", "P0128")))
    }

    @Test
    fun uds1902Decoder_stripsIsoTpHeadersRejects7FAndPreservesActiveFaultMode() {
        assertTrue(DtcSeverityClassifier.decodeUds1902Response("7F 19 12").isEmpty())

        val multiFrame = """
            00E
            0: 59 02 FF 01 71 00 01
            1: 03 00 00 80 04 20 00 04
        """.trimIndent()
        val dtcs = DtcSeverityClassifier.decodeUds1902Response(multiFrame, makeHint = "Hyundai")
        assertEquals(3, dtcs.size)
        assertEquals(DtcMode.STORED_03, dtcs.first { it.code == "P0171" }.mode) // 0x01 testFailed must NOT downgrade
        assertEquals(DtcMode.STORED_03, dtcs.first { it.code == "P0300" }.mode) // 0x80 MIL must NOT become PERMANENT_0A
        assertEquals(DtcMode.PENDING_07, dtcs.first { it.code == "P0420" }.mode) // 0x04 pendingDTC
    }

    @Test
    fun obdb_is29BitDetects8CharHeaderAndExtractBitsReversesAllSpannedBytes() {
        val cmd = ObdbCommandDef(hdr = "18DA10F1", service = "22", pidHex = "F40C")
        assertTrue(cmd.is29Bit)

        val badCmd = ObdbCommandDef(hdr = "NOT_HEX", rax = "ZZZ", service = "01", pidHex = "0C")
        assertEquals("7DF" to null, ObdbSignalDecoder.resolveCanHeaders(badCmd))

        // Unaligned 16-bit signal starting at bit 4 (spans bytes 0, 1, 2): byte swap [0xAB, 0xCD, 0xEF] -> [0xEF, 0xCD, 0xAB]
        val reversed = ObdbSignalDecoder.extractBits(byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0xEF.toByte()), 4, 16, bytesLsb = true)
        assertEquals(0xFCDA, reversed.toInt())

        // Negative 7F response must be rejected even when headers present
        val resp = "7E8 03 7F 22 31"
        assertNull(ObdbSignalDecoder.extractObdbPayload(resp, ObdbCommandDef(hdr = "7E0", service = "22", pidHex = "1234")))
    }

    @Test
    fun opendbcParser_separatesStandardAndExtendedIdsAndRejectsShortFrames() {
        val dbc = OpendbcParser.parse(
            "test",
            """
                BO_ 256 STD_MSG: 8 ECU
                 SG_ SPEED : 0|16@1+ (1,0) [0|65535] "kph" Vector__XXX
                BO_ 2147483904 EXT_MSG: 8 ECU
                 SG_ VOLT : 0|16@1+ (0.1,0) [0|6553.5] "V" Vector__XXX
            """.trimIndent(),
        )
        val msg = checkNotNull(dbc.messagesByAddress[256L])
        assertEquals("STD_MSG", msg.name)
        val sig = msg.signals.first()
        assertNull(OpendbcParser.extractRawValueOrNull(sig, byteArrayOf(0x12))) // short frame rejected!
        assertTrue(OpendbcParser.decodeMessage(msg, byteArrayOf(0x12)).signals.isEmpty())
    }

    @Test
    fun hondaDecoder_skipsZeroPaddingDtcsAndGuardsPiecewiseDivideByZero() {
        val dtcs = HondaUdsAllowlist.parseDtcRecords(byteArrayOf(0, 0, 0, 0, 0x01, 0x71, 0x00, 0x08))
        assertEquals(listOf("P0171"), dtcs.map { it.code })

        val conv = HondaConverter(
            id = 1,
            equation = -1,
            name = "Test",
            unit = "kPa",
            coefficients = emptyList(),
            points = listOf(10.0 to 50.0, 10.0 to 90.0),
            states = emptyList(),
        )
        val convVal = HondaValueConverter.convert(conv, listOf(10.0)) ?: Double.NaN
        assertTrue(convVal.isFinite())
    }

    @Test
    fun caruspexVinDecoder_decodesModernNonNa2026YearProperly() {
        assertEquals(2026, CaruspexVinDecoder.decodeModelYear('T', '1'))
        assertEquals(2026, CaruspexVinDecoder.decodeModelYear('T', 'A'))
    }

    @Test
    fun vehicleMakeNormalizerAndBridge_stripYearsPreserveMultiWordMakesAndMatchYear() {
        assertEquals("Honda" to "Civic", VehicleMakeNormalizer.splitMakeAndModel("2019 Honda Civic"))
        assertEquals(2019, VehicleMakeNormalizer.extractYear("2019 Honda Civic"))
        assertEquals("Maruti Suzuki" to "Swift", VehicleMakeNormalizer.splitMakeAndModel("Maruti Suzuki Swift"))
        assertEquals("Suzuki", VehicleMakeNormalizer.canonicalRecallBrand("Maruti Suzuki"))

        val genOld = CaruspexGeneration("Honda", "Civic", "FB", 2012, 2015, 0, 0, 0, 0, 0, 0, "", 0, "", "", "", true)
        val genNew = CaruspexGeneration("Honda", "Civic", "FE", 2022, 2026, 0, 0, 0, 0, 0, 0, "", 0, "", "", "", true)
        val matches = UnifiedVehicleLibraryBridge.matchVehicle(
            vehicleLabel = "2013 Honda Civic",
            obdbCatalog = emptyList(),
            dbcEntries = listOf(DbcIndexEntry("generic_motors", "GM", "Motors", 10, 50, 0)),
            caruspexGenerations = listOf(genOld, genNew),
            modelYear = 2013,
        )
        assertEquals(genOld.key, matches.caruspexGenerations.first().key)
        assertTrue(UnifiedVehicleLibraryBridge.matchVehicle("RS", emptyList(), listOf(DbcIndexEntry("generic_motors", "GM", "Motors", 10, 50, 0))).dbcMatches.isEmpty())
    }

    @Test
    fun motorsportAiEnhancer_preservesHyphenatedTitlesAndCaseInsensitiveTags() {
        val base = MotorsportDtcReport(
            code = "P0171",
            vehicleLabel = "2020 Hyundai Creta",
            officialTitle = "System Too Lean",
            systemLabel = "Fuel",
            flag = PitWallFlag.BOX_NOW,
            severityScore = 3,
            isMilFlashing = false,
            hasRedWarningLight = false,
            plainMotorsportSummary = "Base",
            trackImpact = "",
            correlationNotes = emptyList(),
            telemetryEvidence = emptyList(),
            preciseFixes = emptyList(),
            pitWallChecklist = emptyList(),
            partsToInspect = emptyList(),
            estimatedCostLabel = "",
            socketLocationHint = "",
            hondaHdsSummary = "",
            hondaHdsHelpExcerpt = "",
            caruspexWarningNote = "",
            relatedRecallSummary = "",
            relatedObdbPids = emptyList(),
            relatedDbcMessages = emptyList(),
            manualQuotes = emptyList(),
            sourceBadges = emptyList(),
        )
        val aiText = """
            ## 1. Plain Track Talk
            Lean bank 1 means unmeasured air is slipping in.
            ## Ranked Fixes
            1. [Primary] Smoke-test intake boot — Check cracked bellows after MAF | Spec: 0.3 bar | Tools: Smoke machine
        """.trimIndent()
        val merged = MotorsportAiEnhancer.mergeAiResponse(base, aiText, ActiveAiBackend.CLOUD_GEMINI)
        assertEquals(1, merged.preciseFixes.size)
        assertEquals("Smoke-test intake boot", merged.preciseFixes.first().title)
        assertEquals(FixLikelihood.PRIMARY, merged.preciseFixes.first().likelihood)
    }

    @Test
    fun oilCatalog_wiringBuckets_portals_andIndiaRegionCompliance() {
        assertNull(CarOilCapacityCatalog.findMatchForVehicle("Rolls-Royce", "Phantom", "V12"))
        assertNotNull(CarOilCapacityCatalog.findMatchForVehicle("Maruti Suzuki", "Swift", "1.2"))

        val report = WiringDiagnosticsEngine.analyze(
            snapshot = null,
            isConnected = false,
            protocolName = "ISO 15765-4 CAN",
            dtcs = listOf(
                DtcRecord("P0171", DtcMode.STORED_03, "Lean", "Fuel"),
                DtcRecord("P0217", DtcMode.STORED_03, "Overheat", "Engine"),
            ),
            vehicleProfile = VehicleProfile(),
        )
        // P0171/P0217 must NOT trigger false sensor-circuit or injector harness faults
        assertTrue(report.circuitChecks.none { it.title.contains("Injector", ignoreCase = true) && it.status.name == "FAULT" })

        assertTrue(OfficialPortalClassifier.classify("https://www.marutisuzuki.com/service").isOfficialPortal)
        assertTrue(OfficialPortalClassifier.classify("https://www.tatamotors.com/recall").isOfficialPortal)
        assertTrue(IndianAndGlobalVehicleDatabase.inferComplianceLabel("", "Asia", "Suzuki").contains("BS6"))
    }
}
