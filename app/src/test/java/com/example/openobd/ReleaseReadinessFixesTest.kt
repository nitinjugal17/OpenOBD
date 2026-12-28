package com.example.openobd

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.bridge.UnifiedVehicleLibraryBridge
import com.example.openobd.domain.caruspex.CaruspexGeneration
import com.example.openobd.domain.caruspex.CaruspexVinDecodeResult
import com.example.openobd.domain.fuel.FuelEconomyEngine
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.CommandRiskLevel
import com.example.openobd.domain.obd.DetectedFuelType
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.ObdCommandCatalog
import com.example.openobd.domain.obd.VehicleAutoClassifier
import com.example.openobd.domain.obd.VinAndEcuDecoder
import com.example.openobd.domain.opendbc.DbcIndexEntry
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class StubHwTransport(
    private val responder: (String) -> String = { "OK" },
) : ObdTransport {
    override val device = ObdDevice(
        id = "stub:AA:BB:CC:DD:EE:FF",
        name = "Stub Adapter",
        address = "AA:BB:CC:DD:EE:FF",
        transportType = TransportType.BLE,
    )
    private val _state = MutableStateFlow(ConnectionState.CONNECTED)
    override val connectionState: StateFlow<ConnectionState> = _state.asStateFlow()
    private val _incoming = MutableSharedFlow<String>(extraBufferCapacity = 32)
    override val incomingData: Flow<String> = _incoming.asSharedFlow()
    val sent = mutableListOf<String>()

    override suspend fun connect() {
        _state.value = ConnectionState.CONNECTED
    }

    override suspend fun sendCommand(rawCommand: String) {
        sent.add(rawCommand)
        _incoming.tryEmit("${responder(rawCommand.trim())}>")
    }

    override suspend fun disconnect() {
        _state.value = ConnectionState.DISCONNECTED
    }
}

class ReleaseReadinessFixesTest {

    @Test
    fun writeGateAndCatalog_blockAllWriteVariantsAndEmbeddedCrLf() = runBlocking {
        val transport = StubHwTransport()
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 400L, maxRetries = 0)
        engine.attachTransport(transport)

        val blockedInputs = listOf(
            "0400",
            "04 00",
            "8502",
            "8582",
            "1082",
            "3B0102",
            "300102",
            "3701",
            "ATI\r04",
            "ATZ\n04",
        )
        for (cmd in blockedInputs) {
            val res = engine.sendCommand(cmd, allowWrite = false)
            assertEquals("Expected $cmd to be blocked", "BLOCKED_BY_SAFETY_GATE", res)
        }
        engine.release()
        assertTrue("No blocked commands may reach hardware: ${transport.sent}", transport.sent.isEmpty())

        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("0400"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("3001"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("3B01"))
        assertEquals(CommandRiskLevel.WRITE_CAUTION, ObdCommandCatalog.classifyCommandRisk("8581"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("8582"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("1082"))
        assertEquals(CommandRiskLevel.FLASH_CRITICAL, ObdCommandCatalog.classifyCommandRisk("3701"))
    }

    @Test
    fun clearAndUdsNegativeChecks_handleNon7E8RespondersAndAscii7F() {
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 400L, maxRetries = 0)
        try {
            assertTrue(engine.isPositiveClearResponse("7680154", positiveServiceHex = "54"))
            assertTrue(engine.isPositiveClearResponse("7280154", positiveServiceHex = "54"))
            assertTrue(engine.isPositiveClearResponse("7A80154", positiveServiceHex = "54"))
            assertTrue(engine.isPositiveClearResponse("18DAF110 01 54", positiveServiceHex = "54"))
            assertFalse(engine.isPositiveClearResponse("768 03 7F 14 22", positiveServiceHex = "54"))
            assertFalse(engine.isPositiveClearResponse("7E8037F0422", positiveServiceHex = "44"))
            assertFalse(engine.isPositiveClearResponse("NO DATA", positiveServiceHex = "54"))

            // Payload containing "7F" (not a 7F 22 negative response) must NOT be rejected
            assertFalse(engine.isUdsNegativeResponse("62 F1 87 37 FF", serviceHex = "22"))
            assertFalse(engine.isUdsNegativeResponse("62F18733374646", serviceHex = "22"))
            assertTrue(engine.isUdsNegativeResponse("7E8 03 7F 22 31", serviceHex = "22"))
            assertTrue(engine.isUdsNegativeResponse("7F 22 11", serviceHex = "22"))
            assertTrue(engine.isUdsNegativeResponse("18DAF110037F2222", serviceHex = "22"))
        } finally {
            engine.release()
        }
    }

    @Test
    fun abortAndRestoreAfterMonitor_exitsMonitorAndRestoresHeaderState() = runBlocking {
        val transport = StubHwTransport()
        val engine = Elm327ProtocolEngine(defaultTimeoutMs = 400L, maxRetries = 0)
        engine.attachTransport(transport)
        engine.abortAndRestoreAfterMonitor()
        engine.release()

        assertTrue(transport.sent.any { it.trim() == "ATI" })
        assertTrue(transport.sent.any { it.trim() == "ATH0" })
        assertTrue(transport.sent.any { it.trim() == "ATSH7DF" })
    }

    @Test
    fun stripIsoTpAndCanFraming_preservesElmIndexSpaceByte_handlesAts0Ath1_andSkipsNegativeEcu() {
        // Line "2:" starts with data byte 0x20 (ASCII space) — must NOT be stripped as ISO-TP CF PCI
        val withElmIndexAndSpace = "014\n0: 62 F1 87 48 6F 6E\n1: 64 61 20 43 69 76 69\n2: 20 32 30 32 34 00 00"
        val stripped = VinAndEcuDecoder.stripIsoTpAndCanFraming(withElmIndexAndSpace)
        assertTrue("Expected data byte 0x20 preserved in $stripped", stripped.endsWith("20323032340000"))

        val vinHex = "1HGCM82633A004352".map { "%02X".format(it.code) }.joinToString("")
        // ATS0 + ATH1 (no spaces between CAN ID and ISO-TP PCI byte)
        val ats0Ath1 = buildString {
            appendLine("7E81014490201${vinHex.substring(0, 6)}")
            appendLine("7E821${vinHex.substring(6, 20)}")
            appendLine("7E822${vinHex.substring(20, 34)}")
        }
        assertEquals("1HGCM82633A004352", VinAndEcuDecoder.decodeVinResponse(ats0Ath1)?.vin)

        // Leading negative response from 7E9 must be ignored before picking firstEcuId = 7E8
        val negThenGood = buildString {
            appendLine("7E9 03 7F 09 11")
            appendLine("7E8 10 14 49 02 01 ${vinHex.substring(0, 6).chunked(2).joinToString(" ")}")
            appendLine("7E8 21 ${vinHex.substring(6, 20).chunked(2).joinToString(" ")}")
            appendLine("7E8 22 ${vinHex.substring(20, 34).chunked(2).joinToString(" ")}")
        }
        assertEquals("1HGCM82633A004352", VinAndEcuDecoder.decodeVinResponse(negThenGood)?.vin)
    }

    @Test
    fun parseDetectedCanModules_doesNotMislabel710Or718AsEcmOrTcm() {
        val raw = """
            710 06 41 00 00 00 00 00
            718 06 41 00 00 00 00 00
            18DAF110 06 41 00 00 00 00 00
            18DAF118 06 41 00 00 00 00 00
        """.trimIndent()
        val modules = VinAndEcuDecoder.parseDetectedCanModules(raw)
        assertTrue(modules.any { it.startsWith("18DAF110") && it.contains("ECM") })
        assertTrue(modules.any { it.startsWith("18DAF118") && it.contains("TCM") })
        assertFalse("710 must not be mislabeled: $modules", modules.any { it.startsWith("710") })
        assertFalse("718 must not be mislabeled: $modules", modules.any { it.startsWith("718") })
    }

    @Test
    fun vehicleClassifier_wordBoundariesMultiPowertrainAndCngMassBasis() {
        // "Chevrolet" contains substring "ev" — must NOT trigger EV detection or EV DBC bias
        val chevy = VehicleAutoClassifier.classify(
            ecuInfo = null,
            savedProfile = VehicleProfile(make = "Chevrolet", model = "Cruze"),
        )
        assertNotEquals(DetectedFuelType.EV, chevy.fuelType)
        assertFalse(DetectedFuelType.EV.hintTokens().contains("ev"))

        val bridge = UnifiedVehicleLibraryBridge.matchVehicle(
            vehicleLabel = "Chevrolet Cruze",
            obdbCatalog = emptyList(),
            dbcEntries = listOf(
                DbcIndexEntry(name = "chevrolet_cruze_2018", make = "Chevrolet", title = "Cruze", msgCount = 10, sigCount = 50, valCount = 0),
                DbcIndexEntry(name = "generic_ev_pack", make = "Generic", title = "EV", msgCount = 10, sigCount = 50, valCount = 0),
            ),
            caruspexGenerations = emptyList(),
            obdbAliases = emptyList(),
            fuelHintTokens = DetectedFuelType.EV.hintTokens(),
        )
        assertEquals("chevrolet_cruze_2018", bridge.dbcMatches.firstOrNull()?.name)

        // "Ioniq Hybrid" must classify as HYBRID_PETROL, not EV
        val ioniqHybrid = VehicleAutoClassifier.classify(
            ecuInfo = null,
            savedProfile = VehicleProfile(make = "Hyundai", model = "Ioniq Hybrid"),
        )
        assertEquals(DetectedFuelType.HYBRID_PETROL, ioniqHybrid.fuelType)

        // Short token "scr" inside unrelated word "screaming" must NOT trigger DIESEL
        val screaming = VehicleAutoClassifier.classify(
            ecuInfo = null,
            savedProfile = VehicleProfile(make = "Honda", model = "Civic", engine = "Screaming VTEC"),
        )
        assertNotEquals(DetectedFuelType.DIESEL, screaming.fuelType)

        // Multi-powertrain Caruspex generation (Petrol|EV = 17) with empty PIDs must NOT jump to EV
        val multiMask = CaruspexVinDecodeResult(
            input = "MAT12345678901234",
            isJdmFrame = false,
            isValidFormat = true,
            checkDigitValid = null,
            wmi = "MAT",
            manufacturer = "Tata Motors",
            brands = "Tata",
            country = "India",
            modelYear = 2024,
            modelCodeHint = "",
            matchedGeneration = CaruspexGeneration(
                brand = "Tata",
                model = "Nexon",
                generation = "Facelift",
                yearFrom = 2023,
                yearTo = 2026,
                bodyCode = 0,
                powertrainMask = 1 or 16,
                connectorCode = 1,
                lateConnectorCode = 0,
                connectorChangeYear = 0,
                busCode = 1,
                protocolOrder = "",
                locationCode = 0,
                note = "",
                vinModelCodes = "",
                aliases = "",
                usMarket = false,
            ),
            jdmMatches = emptyList(),
        )
        val multiRes = VehicleAutoClassifier.classify(
            ecuInfo = EcuDeepInfo(supportedMode01Pids = emptySet()),
            caruspexResult = multiMask,
        )
        assertNotEquals(DetectedFuelType.EV, multiRes.fuelType)

        // CNG mass-basis density (1000.0 g/kg) yields true kg/h: (17.2 / 17.2) * (3600 / 1000) = 3.6 kg/h
        assertEquals(1000.0, DetectedFuelType.CNG.densityGramsPerLiter, 0.001)
        assertEquals("kg/h", DetectedFuelType.CNG.flowUnitMetric)
        val cngEngine = FuelEconomyEngine().apply {
            configureForFuel(
                stoichAfr = DetectedFuelType.CNG.stoichAfr,
                fuelDensityGramsPerLiter = DetectedFuelType.CNG.densityGramsPerLiter,
            )
        }
        val cngSnap = cngEngine.ingest(VehicleHealthSnapshot(speedKmh = 60.0, rpm = 2200.0, mafGramsPerSec = 17.2))
        assertEquals(3.6, cngSnap.fuelFlowLph ?: -1.0, 0.01)
    }

    @Test
    fun bridge_preservesSingleCharModelTokens_forModel3ModelYAndMazda3() {
        val dbcs = listOf(
            DbcIndexEntry(name = "tesla_model3_party", make = "Tesla", title = "Model 3", msgCount = 20, sigCount = 120, valCount = 0),
            DbcIndexEntry(name = "tesla_modely_party", make = "Tesla", title = "Model Y", msgCount = 20, sigCount = 120, valCount = 0),
            DbcIndexEntry(name = "mazda_3_2022", make = "Mazda", title = "3", msgCount = 12, sigCount = 60, valCount = 0),
            DbcIndexEntry(name = "mazda_cx5_2022", make = "Mazda", title = "CX-5", msgCount = 12, sigCount = 60, valCount = 0),
        )
        val model3 = UnifiedVehicleLibraryBridge.matchVehicle("2023 Tesla Model 3", emptyList(), dbcs)
        assertEquals("tesla_model3_party", model3.dbcMatches.firstOrNull()?.name)

        val modelY = UnifiedVehicleLibraryBridge.matchVehicle("2024 Tesla Model Y", emptyList(), dbcs)
        assertEquals("tesla_modely_party", modelY.dbcMatches.firstOrNull()?.name)

        val mazda3 = UnifiedVehicleLibraryBridge.matchVehicle("2022 Mazda 3", emptyList(), dbcs)
        assertEquals("mazda_3_2022", mazda3.dbcMatches.firstOrNull()?.name)
    }

    @Test
    fun i18nCatalog_formatsNumbersWithLocaleUs() {
        val orig = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            val cat = com.example.openobd.domain.pro.LanguageCatalog(
                code = "en",
                nativeName = "English",
                englishName = "English",
                entries = mapOf("volts" to com.example.openobd.domain.pro.PoEntry("volts", "%.2f V")),
            )
            assertEquals("13.85 V", cat.tr("volts", 13.85))
        } finally {
            java.util.Locale.setDefault(orig)
        }
    }
}
