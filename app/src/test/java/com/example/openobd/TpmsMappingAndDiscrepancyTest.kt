package com.example.openobd

import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.TireLoadConfig
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TirePressureCalculator
import com.example.openobd.domain.tpms.TpmsDecoderProfile
import com.example.openobd.domain.tpms.TpmsDiscrepancyCategory
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.WheelActionSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests ensuring unmapped/non-TPMS BLE advertisements never pollute
 * wheel cards or generate misleading discrepancy alerts.
 */
class TpmsMappingAndDiscrepancyTest {

    @Test
    fun parser_rejectsBigTechCompanyIdsAndRandomCompactPacketsInAutoMode() {
        // Apple iBeacon-like payload with company ID 0x004C
        val applePayload = byteArrayOf(0x02, 0x09, 0x00, 0x42, 85, 0x00, 0x01, 0x02)
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = applePayload,
                deviceAddress = "AA:BB:CC:DD:EE:11",
                companyId = 0x004C,
            )
        )

        // Microsoft / Google / Samsung company IDs are ignored in AUTO mode
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = applePayload,
                deviceAddress = "AA:BB:CC:DD:EE:12",
                companyId = 0x0006,
            )
        )
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = applePayload,
                deviceAddress = "AA:BB:CC:DD:EE:13",
                companyId = 0x00E0,
            )
        )

        // Garbage compact 6-byte frame with invalid index byte (0x4A) and garbage flags (0xFF)
        val garbage = byteArrayOf(0x4A, 0x08, 0xFC.toByte(), 0x41, 90, 0xFF.toByte())
        assertNull(TpmsProtocolParser.parseManufacturerAdvertisement(garbage, "AA:BB:CC:DD:EE:14"))
    }

    @Test
    fun unmappedBleAdvReadings_neverAppearOrTriggerDiscrepancies() {
        val now = 2_000_000L
        val loadCfg = TireLoadConfig(placardFrontPsi = 33.0, placardRearPsi = 32.0, ambientTempC = -4.0)
        val monCfg = TpmsMonitoringConfig(spareEnabled = true, staleTimeoutSec = 60)
        val breakdown = TirePressureCalculator.calculate(loadCfg)

        // Pretend an unmapped BLE-ADV reading slipped into the map with critically low pressure & leak
        val unmappedReadings = mapOf(
            TirePosition.FL to TpmsSensorReading(
                position = TirePosition.FL,
                sensorId = "DEAD11",
                pressurePsi = 18.0,
                temperatureC = 82.0,
                batteryPct = 10,
                isLeaking = true,
                sourceLabel = "BLE-ADV",
                timestampMs = now,
            ),
        )
        val recs = TirePressureCalculator.evaluateWheels(
            readings = unmappedReadings,
            breakdown = breakdown,
            monitoringConfig = monCfg,
            nowMs = now,
            savedSensors = emptyList(),
        )
        val fl = recs.first { it.position == TirePosition.FL }
        assertFalse(fl.isMapped)
        assertNull(fl.actualPsi)
        assertEquals("UNMAPPED", fl.actionLabel)
        assertEquals(WheelActionSeverity.OK, fl.severity)

        val discs = TirePressureCalculator.detectDiscrepancies(
            readings = unmappedReadings,
            savedSensors = emptyList(),
            wheelRecs = recs,
            breakdown = breakdown,
            monitoringConfig = monCfg,
            nowMs = now,
            loadConfig = loadCfg,
        )
        assertTrue("Expected zero discrepancies when no BLE-ADV sensors are mapped, got $discs", discs.isEmpty())
    }

    @Test
    fun mappedAndPausedAndStaleAxleRules_behaveAccurately() {
        val now = 5_000_000L
        val loadCfg = TireLoadConfig(placardFrontPsi = 33.0, placardRearPsi = 32.0)
        val monCfg = TpmsMonitoringConfig(spareEnabled = true, staleTimeoutSec = 60, maxPressureDeltaPsi = 3.0)
        val breakdown = TirePressureCalculator.calculate(loadCfg)

        val saved = listOf(
            SavedTpmsSensor("AA:00:00:00:00:01", "FL", "S1", TirePosition.FL, enabled = true),
            SavedTpmsSensor("AA:00:00:00:00:02", "FR", "S2", TirePosition.FR, enabled = true),
            SavedTpmsSensor("AA:00:00:00:00:03", "RL", "S3", TirePosition.RL, enabled = false), // paused
            SavedTpmsSensor("AA:00:00:00:00:05", "SP", "S5", TirePosition.SPARE, enabled = true), // never seen yet
        )
        // FL is stale (>60s) and differs from fresh FR by 6 PSI — must report STALE, not misleading AXLE_IMBALANCE
        val readings = mapOf(
            TirePosition.FL to TpmsSensorReading(TirePosition.FL, "S1", 27.0, 28.0, 90, sourceLabel = "BLE-ADV", timestampMs = now - 120_000L),
            TirePosition.FR to TpmsSensorReading(TirePosition.FR, "S2", 33.0, 28.0, 90, sourceLabel = "BLE-ADV", timestampMs = now - 5_000L),
        )
        val recs = TirePressureCalculator.evaluateWheels(readings, breakdown, monCfg, now, saved)
        val byPos = recs.associateBy { it.position }
        assertTrue(byPos[TirePosition.FL]!!.isStale)
        assertTrue(byPos[TirePosition.RL]!!.isPaused)
        assertEquals("PAUSED", byPos[TirePosition.RL]!!.actionLabel)
        assertEquals(WheelActionSeverity.OK, byPos[TirePosition.RL]!!.severity)
        assertFalse(byPos[TirePosition.RR]!!.isMapped)
        assertEquals("UNMAPPED", byPos[TirePosition.RR]!!.actionLabel)
        assertTrue(byPos[TirePosition.SPARE]!!.isMapped)
        assertEquals("AWAITING", byPos[TirePosition.SPARE]!!.actionLabel)

        val discs = TirePressureCalculator.detectDiscrepancies(readings, saved, recs, breakdown, monCfg, now, loadCfg)
        val cats = discs.map { it.category }.toSet()
        assertTrue(TpmsDiscrepancyCategory.STALE_SENSOR in cats)
        assertFalse("Axle mismatch must not compare a stale wheel against a fresh wheel", TpmsDiscrepancyCategory.AXLE_IMBALANCE in cats)
    }

    @Test
    fun jkTreelSmartTyre_decodesFullStrippedPascalZeroPsiAndIbeaconSafely() {
        // 1. 18-byte full Treel frame: 00 01 80 EA CA 10 8A 78 E3 6D 00 00 E6 0A 00 00 5B 00
        val full18 = byteArrayOf(
            0x00, 0x01, 0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x10, 0x8A.toByte(), 0x78,
            0xE3.toByte(), 0x6D, 0x00, 0x00, 0xE6.toByte(), 0x0A, 0x00, 0x00, 0x5B, 0x00,
        )
        val dec18 = TpmsProtocolParser.parseManufacturerAdvertisement(full18, "80:EA:CA:10:8A:78")!!
        assertEquals(TirePosition.FL, dec18.position)
        assertEquals("108A78", dec18.sensorId)
        assertEquals(40.8, dec18.pressurePsi, 0.2)
        assertEquals(27.9, dec18.temperatureC, 0.1)
        assertEquals(91, dec18.batteryPct)
        assertEquals("TREEL-18B", dec18.decoderUsed)

        // 2. 16-byte stripped frame (Android strips 2-byte company ID 0x0001)
        val stripped16 = full18.copyOfRange(2, full18.size)
        assertTrue(TpmsProtocolParser.hasKnownTpmsManufacturerSignature(0x0001, stripped16))
        val dec16 = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = stripped16,
            deviceAddress = "80:EA:CA:10:8A:78",
            companyId = 0x0001,
        )!!
        assertEquals(TirePosition.FL, dec16.position)
        assertEquals("108A78", dec16.sensorId)
        assertEquals(40.8, dec16.pressurePsi, 0.2)
        assertEquals(27.9, dec16.temperatureC, 0.1)
        assertEquals(91, dec16.batteryPct)
        assertEquals("TREEL-16B", dec16.decoderUsed)

        // 3. 16-byte Pascal frame for Spare / Stepney (0x84): 228000 Pa = 33.1 PSI, 31.2 C
        val pBytes = 228_000
        val tBytes = 3_120
        val spare16 = byteArrayOf(
            0x84.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x22, 0x33, 0x44,
            (pBytes and 0xFF).toByte(), ((pBytes ushr 8) and 0xFF).toByte(),
            ((pBytes ushr 16) and 0xFF).toByte(), ((pBytes ushr 24) and 0xFF).toByte(),
            (tBytes and 0xFF).toByte(), ((tBytes ushr 8) and 0xFF).toByte(),
            ((tBytes ushr 16) and 0xFF).toByte(), ((tBytes ushr 24) and 0xFF).toByte(),
            88, 0x01,
        )
        val decSpare = TpmsProtocolParser.parseManufacturerAdvertisement(spare16, "80:EA:CA:22:33:44", companyId = 0x0100)!!
        assertEquals(TirePosition.SPARE, decSpare.position)
        assertEquals("223344", decSpare.sensorId)
        assertEquals(33.1, decSpare.pressurePsi, 0.2)
        assertEquals(31.2, decSpare.temperatureC, 0.1)
        assertTrue(decSpare.isLeaking)

        // 4. Unmounted 0 PSI desk test rejected in AUTO, decoded when JK_TREEL_SMART is selected
        val zeroPsi16 = byteArrayOf(
            0x81.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x10, 0x01, 0x13,
            0x00, 0x00, 0x00, 0x00,
            0xB0.toByte(), 0x0A, 0x00, 0x00, // 2736 = 27.36 C
            0x55, 0x00,
        )
        assertNull(TpmsProtocolParser.parseManufacturerAdvertisement(zeroPsi16, "80:EA:CA:10:01:13", companyId = 0x0001))
        val decZero = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = zeroPsi16,
            deviceAddress = "80:EA:CA:10:01:13",
            forcedProfile = TpmsDecoderProfile.JK_TREEL_SMART,
            companyId = 0x0001,
        )!!
        assertEquals(TirePosition.FR, decZero.position)
        assertEquals(0.0, decZero.pressurePsi, 0.01)
        assertEquals(27.36, decZero.temperatureC, 0.05)
        assertEquals(85, decZero.batteryPct)

        // 5. Gated iBeacon mode: ignored on generic Apple devices, decoded when JK_TREEL_SMART or Treel name
        val ibcn = byteArrayOf(
            0x02, 0x15,
            0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
            0x09, 0x0A, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10,
            0x08, 0xE8.toByte(), // major = 2280 -> 228.0 kPa = 33.1 PSI
            0x44,                // minorHi = 68 -> 68 - 40 = 28 C
            0x5A,                // minorLo = 90 -> 90% battery
            0xC5.toByte(),       // txPower
        )
        assertNull(TpmsProtocolParser.parseManufacturerAdvertisement(ibcn, "80:EA:CA:99:88:77", companyId = 0x004C, deviceName = "iPhone"))
        val decIbcn = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = ibcn,
            deviceAddress = "80:EA:CA:99:88:77",
            forcedProfile = TpmsDecoderProfile.AUTO,
            companyId = 0x004C,
            deviceName = "JK-TREEL-B1M4",
        )!!
        assertEquals("TREEL-IBCN", decIbcn.decoderUsed)
        assertEquals(33.1, decIbcn.pressurePsi, 0.2)
        assertEquals(28.0, decIbcn.temperatureC, 0.1)
        assertEquals(90, decIbcn.batteryPct)
    }

    @Test
    fun jkTreelSmartTyre_matchesModelHintsShortIdsAndReversedMac() {
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("JK Treel TPMS B1M4-4"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("TR414 Smart Tyre"))
        assertTrue(TpmsProtocolParser.isLikelyTpmsDevice("TreelCare Valve"))

        val savedByFullMac = listOf(
            SavedTpmsSensor("80:EA:CA:10:8A:78", "FL Treel", "", TirePosition.FL, decoderProfile = TpmsDecoderProfile.JK_TREEL_SMART),
        )
        // Reversed-endian MAC matches
        assertEquals(
            "FL Treel",
            TpmsProtocolParser.resolveSavedSensor(savedByFullMac, "78:8A:10:CA:EA:80")?.name,
        )
        // 6-char short ID from box/app matches MAC suffix
        assertEquals(
            "FL Treel",
            TpmsProtocolParser.resolveSavedSensor(savedByFullMac, "00:11:22:33:44:55", sensorId = "108A78")?.name,
        )
        // User saved only 6-char short ID as address -> matches incoming full BLE MAC
        val savedByShortId = listOf(
            SavedTpmsSensor("108A78", "TR414 RL", "", TirePosition.RL),
        )
        assertEquals(
            "TR414 RL",
            TpmsProtocolParser.resolveSavedSensor(savedByShortId, "80:EA:CA:10:8A:78")?.name,
        )
    }

    @Test
    fun jkTreelExtendedVariants_andDetectMatchingProfiles_workAccurately() {
        // 1. Offset-shifted Treel frame (1-byte prefix before pos byte)
        val shifted = byteArrayOf(
            0x01, 0x82.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(),
            0xE3.toByte(), 0x6D, 0x00, 0x00, 0xE6.toByte(), 0x0A, 0x00, 0x00, 0x50, 0x00,
        )
        val decShifted = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = shifted,
            deviceAddress = "80:EA:CA:AA:BB:CC",
            forcedProfile = TpmsDecoderProfile.AUTO,
        )!!
        assertEquals(TirePosition.RL, decShifted.position)
        assertEquals("AABBCC", decShifted.sensorId)
        assertEquals(40.8, decShifted.pressurePsi, 0.2)
        assertEquals(27.9, decShifted.temperatureC, 0.1)
        assertEquals(80, decShifted.batteryPct)

        // 2. Big-endian pressure/temp inside explicit JK_TREEL_SMART profile
        val pBe = 228_000
        val tBe = 2_950
        val beTreel = byteArrayOf(
            0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x11, 0x22, 0x33,
            ((pBe ushr 24) and 0xFF).toByte(), ((pBe ushr 16) and 0xFF).toByte(),
            ((pBe ushr 8) and 0xFF).toByte(), (pBe and 0xFF).toByte(),
            ((tBe ushr 24) and 0xFF).toByte(), ((tBe ushr 16) and 0xFF).toByte(),
            ((tBe ushr 8) and 0xFF).toByte(), (tBe and 0xFF).toByte(),
            75, 0x00,
        )
        val decBe = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = beTreel,
            deviceAddress = "80:EA:CA:11:22:33",
            forcedProfile = TpmsDecoderProfile.JK_TREEL_SMART,
        )!!
        assertEquals(33.1, decBe.pressurePsi, 0.2)
        assertEquals(29.5, decBe.temperatureC, 0.1)
        assertEquals(75, decBe.batteryPct)

        // 3. 7-byte 0x27A5 / SYTPMS / BR frame: status=0x00, batt=3.0V (0x1E), temp=27C (0x1B), psi*10=330 (0x014A)
        val sytpms7 = byteArrayOf(0x00, 0x1E, 0x1B, 0x01, 0x4A, 0xA4.toByte(), 0x92.toByte())
        val decSyt = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = sytpms7,
            deviceAddress = "AA:BB:CC:12:34:56",
            serviceUuids = listOf("000027a5-0000-1000-8000-00805f9b34fb"),
        )!!
        assertEquals("SYTPMS-7B", decSyt.decoderUsed)
        assertEquals(33.0, decSyt.pressurePsi, 0.1)
        assertEquals(27.0, decSyt.temperatureC, 0.1)
        assertEquals(100, decSyt.batteryPct)

        // 4. detectMatchingProfiles surfaces JK_TREEL_SMART for explicit-only unmounted 0 PSI frame
        val zeroPsi = byteArrayOf(
            0x81.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x10, 0x01, 0x13,
            0x00, 0x00, 0x00, 0x00, 0xB0.toByte(), 0x0A, 0x00, 0x00, 0x55, 0x00,
        )
        val matches = TpmsProtocolParser.detectMatchingProfiles(
            bytes = zeroPsi,
            deviceAddress = "80:EA:CA:10:01:13",
            companyIds = listOf(0x0001),
        )
        assertTrue(matches.any { it.first == TpmsDecoderProfile.JK_TREEL_SMART })
    }

    @Test
    fun strictDecoderGuards_rejectFallbackIdBytesMixedEndianDirtyFlagsAndBadBattery() {
        // 1. BR 18-byte frame with invalid LE pressure and temperature — must NOT fall back to ID bytes [4..5]/[6]
        val brBad = byteArrayOf(
            0x00, 0x01, 0x80.toByte(), 0x80.toByte(),
            0x00, 0xE6.toByte(), // bytes[4..5] would look like ~230 if wrongly parsed as pressure!
            0x44,                // bytes[6] would look like 28C if wrongly parsed as temp-40!
            0x78,
            0x01, 0x00, 0x00, 0x00, // invalid pLe = 1 Pa
            0xFF.toByte(), 0x7F, 0x00, 0x00, // invalid tLe = 32767
            85, 0x00,
        )
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = brBad,
                deviceAddress = "80:EA:CA:10:20:30",
                forcedProfile = TpmsDecoderProfile.BR_16_18B_LE,
            )
        )
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = brBad,
                deviceAddress = "80:EA:CA:10:20:30",
                forcedProfile = TpmsDecoderProfile.AUTO,
            )
        )

        // 2. Treel EA CA frame with mixed-endian (LE pressure + BE temp) must be rejected even with explicit profile
        val pLe = 228_000
        val tBe = 2_800
        val mixedEndian = byteArrayOf(
            0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x11, 0x22, 0x33,
            (pLe and 0xFF).toByte(), ((pLe ushr 8) and 0xFF).toByte(),
            ((pLe ushr 16) and 0xFF).toByte(), ((pLe ushr 24) and 0xFF).toByte(),
            ((tBe ushr 24) and 0xFF).toByte(), ((tBe ushr 16) and 0xFF).toByte(),
            ((tBe ushr 8) and 0xFF).toByte(), (tBe and 0xFF).toByte(),
            80, 0x00,
        )
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = mixedEndian,
                deviceAddress = "80:EA:CA:11:22:33",
                forcedProfile = TpmsDecoderProfile.JK_TREEL_SMART,
                companyId = 0x0001,
            )
        )

        // 3. Treel EA CA frame with invalid battery (>100) must be rejected
        val tLe = 2_800
        val badBatt = byteArrayOf(
            0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x11, 0x22, 0x33,
            (pLe and 0xFF).toByte(), ((pLe ushr 8) and 0xFF).toByte(),
            ((pLe ushr 16) and 0xFF).toByte(), ((pLe ushr 24) and 0xFF).toByte(),
            (tLe and 0xFF).toByte(), ((tLe ushr 8) and 0xFF).toByte(),
            ((tLe ushr 16) and 0xFF).toByte(), ((tLe ushr 24) and 0xFF).toByte(),
            180.toByte(), 0x00,
        )
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = badBatt,
                deviceAddress = "80:EA:CA:11:22:33",
                forcedProfile = TpmsDecoderProfile.JK_TREEL_SMART,
                companyId = 0x0001,
            )
        )

        // 4. Big-endian valve clone with dirty upper flag nibble (0xF0) must be rejected
        val dirtyBeClone = byteArrayOf(
            0x00, 0x08, 0xFC.toByte(), 0x41, 0x55, 0xF0.toByte(),
            0x11, 0x22, 0x33, 0x44,
        )
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = dirtyBeClone,
                deviceAddress = "AA:BB:CC:DD:EE:FF",
                forcedProfile = TpmsDecoderProfile.SYST_BE_KPA_X10,
            )
        )
    }

    @Test
    fun jkTreelAd20ByteWrapper_andAlignmentInspector_verifyExactOffsetsAndScaling() {
        // 20-byte full AD structure matching documented Treel packet:
        // 13 FF 00 01 80 EA CA 00 00 0A E8 03 00 00 5C 0B 00 00 64 00
        val ad20Bench = byteArrayOf(
            0x13, 0xFF.toByte(), 0x00, 0x01, 0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(),
            0x00, 0x00, 0x0A,
            0xE8.toByte(), 0x03, 0x00, 0x00, // 1000 Pa
            0x5C, 0x0B, 0x00, 0x00,          // 2908 = 29.08 C
            0x64, 0x00,                      // 100% batt, normal flags
        )
        val insp = TpmsProtocolParser.inspectTreelAlignment(ad20Bench, companyId = 0x0001)!!
        assertEquals("TREEL-20B-AD", insp.frameLayout)
        assertEquals(4, insp.baseOffset)
        assertTrue(insp.hasEaCaMarker)
        assertEquals(0x80, insp.idxByte)
        assertEquals("00000A", insp.sensorIdHex)
        assertEquals(1000L, insp.pLeU32)
        assertEquals(2908, insp.tLeI32)
        assertEquals(29.08, insp.leTempC, 0.01)
        assertEquals(100, insp.battRaw)
        assertEquals(0, insp.flagsRaw)
        assertEquals(0.145, insp.lePaPsi, 0.01)
        assertEquals(1.45, insp.le10PaPsi, 0.01)
        assertEquals(14.50, insp.le100PaPsi, 0.02)

        // 20-byte full AD structure with mounted tire pressure (228,000 Pa = 33.07 PSI, 29.08 C, 92% batt)
        val p = 228_000
        val ad20Mounted = byteArrayOf(
            0x13, 0xFF.toByte(), 0x00, 0x01, 0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(),
            0x10, 0x8A.toByte(), 0x78,
            (p and 0xFF).toByte(), ((p ushr 8) and 0xFF).toByte(),
            ((p ushr 16) and 0xFF).toByte(), ((p ushr 24) and 0xFF).toByte(),
            0x5C, 0x0B, 0x00, 0x00,
            92, 0x00,
        )
        val decoded = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = ad20Mounted,
            deviceAddress = "80:EA:CA:10:8A:78",
            forcedProfile = TpmsDecoderProfile.JK_TREEL_SMART,
        )!!
        assertEquals("TREEL-20B", decoded.decoderUsed)
        assertEquals(TirePosition.FL, decoded.position)
        assertEquals("108A78", decoded.sensorId)
        assertEquals(33.07, decoded.pressurePsi, 0.05)
        assertEquals(29.08, decoded.temperatureC, 0.01)
        assertEquals(92, decoded.batteryPct)
    }

    @Test
    fun encryptedFfe0Mac16bFrames_detectedAccuratelyWithoutFabricatingTelemetry() {
        val hexToBytes = { h: String ->
            Regex("[0-9a-fA-F]{2}").findAll(h).map { it.value.toInt(16).toByte() }.toList().toByteArray()
        }

        // Real capture #1: F4:FB:B2:22:C2:73, CID=0xFBF4, UUID=FFE0
        val p1Hex = "B2 22 C2 73 1C 46 A9 91 06 39 E4 86 C2 63 59 58 85 D4 85 0A"
        val p1Ad = "02 01 04 03 02 E0 FF 17 FF F4 FB B2 22 C2 73 1C 46 A9 91 06 39 E4 86 C2 63 59 58 85 D4 85 0A"
        val p1Bytes = hexToBytes(p1Hex)
        val enc1 = TpmsProtocolParser.detectEncryptedFfe0MacFrame(
            bytes = p1Bytes,
            companyId = 0xFBF4,
            deviceAddress = "F4:FB:B2:22:C2:73",
            serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            rawAdHex = p1Ad,
        )!!
        assertEquals("F4FBB222C273", enc1.macHex)
        assertTrue(enc1.hasFfe0Uuid)
        assertEquals("1C 46 A9 91 06 39 E4 86 C2 63 59 58 85 D4 85 0A", enc1.cipherBlockHex)
        assertNull(
            TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = p1Bytes,
                deviceAddress = "F4:FB:B2:22:C2:73",
                companyId = 0xFBF4,
                serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            )
        )
        assertNull(
            TpmsProtocolParser.inspectTreelAlignment(
                bytes = p1Bytes,
                companyId = 0xFBF4,
                deviceAddress = "F4:FB:B2:22:C2:73",
                serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
                rawAdHex = p1Ad,
            )
        )

        // Real capture #2: C9:E8:0F:E4:BC:BA, CID=0xE8C9, UUID=FFE0
        val p2Hex = "0F E4 BC BA 8C 06 71 B3 47 1F 69 BF 30 BB D3 5A 6C 9D B0 2B"
        val p2Ad = "02 01 04 03 02 E0 FF 17 FF C9 E8 0F E4 BC BA 8C 06 71 B3 47 1F 69 BF 30 BB D3 5A 6C 9D B0 2B"
        val p2Bytes = hexToBytes(p2Hex)
        val enc2 = TpmsProtocolParser.detectEncryptedFfe0MacFrame(
            bytes = p2Bytes,
            companyId = 0xE8C9,
            deviceAddress = "C9:E8:0F:E4:BC:BA",
            serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            rawAdHex = p2Ad,
        )!!
        assertEquals("C9E80FE4BCBA", enc2.macHex)
        assertTrue(enc2.hasFfe0Uuid)
        assertEquals("8C 06 71 B3 47 1F 69 BF 30 BB D3 5A 6C 9D B0 2B", enc2.cipherBlockHex)
        assertNull(
            TpmsProtocolParser.inspectTreelAlignment(
                bytes = p2Bytes,
                companyId = 0xE8C9,
                deviceAddress = "C9:E8:0F:E4:BC:BA",
                serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
                rawAdHex = p2Ad,
            )
        )
    }

    @Test
    fun aes128EcbFfe0Decryption_roundTripsValidPayloadAndRejectsWrongKey() {
        val keyBytes = ByteArray(16) { (it + 1).toByte() }
        val keyHex = keyBytes.joinToString("") { "%02X".format(java.util.Locale.US, it) }
        val wrongKeyHex = "FF".repeat(16)
        val p = 228_000
        val plain16 = byteArrayOf(
            0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x10, 0x20, 0x30,
            (p and 0xFF).toByte(), ((p ushr 8) and 0xFF).toByte(),
            ((p ushr 16) and 0xFF).toByte(), ((p ushr 24) and 0xFF).toByte(),
            0x5C, 0x0B, 0x00, 0x00, // 29.08 C
            90, 0x00,
        )
        val cipher = javax.crypto.Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(keyBytes, "AES"))
        val encrypted16 = cipher.doFinal(plain16)
        val split20 = byteArrayOf(0xB2.toByte(), 0x22, 0xC2.toByte(), 0x73) + encrypted16

        val ok = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = split20,
            deviceAddress = "F4:FB:B2:22:C2:73",
            companyId = 0xFBF4,
            serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            aesKeyHex = keyHex,
        )!!
        assertEquals(33.07, ok.pressurePsi, 0.05)
        assertEquals(29.08, ok.temperatureC, 0.01)
        assertEquals(90, ok.batteryPct)
        assertTrue(ok.decoderUsed.endsWith("-AES128"))

        val wrong = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = split20,
            deviceAddress = "F4:FB:B2:22:C2:73",
            companyId = 0xFBF4,
            serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            aesKeyHex = wrongKeyHex,
        )
        assertNull(wrong)
    }
}
