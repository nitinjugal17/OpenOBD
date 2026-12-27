package com.example.openobd

import com.example.openobd.domain.tpms.GattCharSnapshot
import com.example.openobd.domain.tpms.GattServiceSnapshot
import com.example.openobd.domain.tpms.TpmsDebugPacket
import com.example.openobd.domain.tpms.TpmsDeltaDiffEngine
import com.example.openobd.domain.transport.UsbBluetoothAdapterCatalog
import com.example.openobd.domain.transport.UsbBluetoothHciCodec
import com.example.openobd.domain.transport.UsbBtDriverMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbBtAndTpmsCaptureTest {

    @Test
    fun catalog_identifiesTpLinkAndOpenUsbBtAdaptersAndRejectsNonBt() {
        val ub500 = UsbBluetoothAdapterCatalog.identify(0x2357, 0x0604)
        assertNotNull(ub500)
        assertEquals(UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED, ub500?.driverMode)
        assertTrue(ub500?.requiredFirmwareFile?.contains("rtl8761bu_fw.bin") == true)

        val ub400 = UsbBluetoothAdapterCatalog.identify(0x0A12, 0x0001)
        assertNotNull(ub400)
        assertEquals(UsbBtDriverMode.ROM_READY_USER_SPACE_HCI, ub400?.driverMode)
        assertTrue(ub400?.displayName?.contains("UB400") == true)

        val barrot = UsbBluetoothAdapterCatalog.identify(0x33FA, 0x0001)
        assertEquals(UsbBtDriverMode.ROM_READY_USER_SPACE_HCI, barrot?.driverMode)

        val ats = UsbBluetoothAdapterCatalog.identify(0x10D7, 0xB012)
        assertEquals(UsbBtDriverMode.ROM_READY_USER_SPACE_HCI, ats?.driverMode)

        val generic = UsbBluetoothAdapterCatalog.identify(
            vendorId = 0x1234,
            productId = 0x9999,
            interfaceTriples = listOf(Triple(0xE0, 0x01, 0x01)),
            productName = "OpenBT Dongle",
        )
        assertEquals(UsbBtDriverMode.GENERIC_HCI_PROBE, generic?.driverMode)

        // Flash drive (class 8) must NOT match
        assertNull(
            UsbBluetoothAdapterCatalog.identify(
                vendorId = 0x0781,
                productId = 0x5583,
                interfaceTriples = listOf(Triple(0x08, 0x06, 0x50)),
            )
        )
    }

    @Test
    fun hciCodec_buildsCommandsAndParsesVersionAndBdAddr() {
        assertArrayEquals(byteArrayOf(0x03, 0x0C, 0x00), UsbBluetoothHciCodec.resetCommand())
        assertArrayEquals(byteArrayOf(0x01, 0x10, 0x00), UsbBluetoothHciCodec.readLocalVersionCommand())
        assertArrayEquals(byteArrayOf(0x09, 0x10, 0x00), UsbBluetoothHciCodec.readBdAddrCommand())
        assertArrayEquals(byteArrayOf(0x0C, 0x20, 0x02, 0x01, 0x00), UsbBluetoothHciCodec.leSetScanEnableCommand(true, false))

        // Command Complete for Read Local Version (opcode 0x1001, Realtek 0x005D, BT 5.1 code 10)
        val verEvt = byteArrayOf(
            0x0E, 0x0C, 0x01, 0x01, 0x10, 0x00,
            10, 0x00, 0x00, 10, 0x5D, 0x00, 0x6B, 0x87.toByte(),
        )
        val cc = UsbBluetoothHciCodec.parseCommandComplete(verEvt)
        assertNotNull(cc)
        assertEquals(0x1001, cc?.opcode)
        assertEquals(0, cc?.status)
        val ver = UsbBluetoothHciCodec.parseLocalVersion(checkNotNull(cc).returnParams)
        assertEquals("BT 5.1", ver?.hciVersionLabel)
        assertEquals("Realtek", ver?.manufacturerName)

        // BD_ADDR little-endian bytes -> reversed colon MAC
        assertEquals(
            "AA:BB:CC:DD:EE:FF",
            UsbBluetoothHciCodec.parseBdAddr(byteArrayOf(0xFF.toByte(), 0xEE.toByte(), 0xDD.toByte(), 0xCC.toByte(), 0xBB.toByte(), 0xAA.toByte())),
        )
    }

    @Test
    fun hciCodec_parsesColumnMajorMultiReportLeAdvertisingEvents() {
        val ad1 = byteArrayOf(
            0x05, 0x09, 'T'.code.toByte(), 'P'.code.toByte(), 'M'.code.toByte(), 'S'.code.toByte(), // Name "TPMS"
            0x03, 0x03, 0xB0.toByte(), 0xFB.toByte(), // 16-bit UUID 0xFBB0
        )
        val ad2 = byteArrayOf(
            0x05, 0xFF.toByte(), 0x00, 0x01, 0xAA.toByte(), 0xBB.toByte(), // Mfg 0x0100 -> AA BB
        )
        // Column-major packing for Num_Reports = 2
        val header = byteArrayOf(0x3E, 0x00, 0x02, 0x02) // subevent 0x02, numReports = 2
        val evtTypes = byteArrayOf(0x00, 0x03)
        val addrTypes = byteArrayOf(0x00, 0x01)
        val addrs = byteArrayOf(
            0x01, 0x02, 0x03, 0xCA.toByte(), 0xEA.toByte(), 0x80.toByte(), // 80:EA:CA:03:02:01
            0x11, 0x22, 0x33, 0x44, 0x55, 0x66,                           // 66:55:44:33:22:11
        )
        val lens = byteArrayOf(ad1.size.toByte(), ad2.size.toByte())
        val rssis = byteArrayOf((-62).toByte(), (-78).toByte())
        val body = header + evtTypes + addrTypes + addrs + lens + ad1 + ad2 + rssis
        body[1] = (body.size - 2).toByte()

        val reports = UsbBluetoothHciCodec.parseLeAdvertisingReports(body)
        assertEquals(2, reports.size)
        assertEquals("80:EA:CA:03:02:01", reports[0].address)
        assertEquals("TPMS", reports[0].localName)
        assertEquals(-62, reports[0].rssi)
        assertTrue(reports[0].serviceUuids16.any { it.contains("fbb0") })

        assertEquals("66:55:44:33:22:11", reports[1].address)
        assertEquals(-78, reports[1].rssi)
        assertArrayEquals(byteArrayOf(0xAA.toByte(), 0xBB.toByte()), reports[1].manufacturerData[0x0100])
    }

    @Test
    fun tpmsDeltaDiffEngine_detectsChangedBytesAfterWheelDeflateAndBuildsReport() {
        val base = listOf(
            TpmsDebugPacket(
                id = 1L, timestampMs = 100L, sourceType = "ADV", deviceName = "FL_SENS",
                deviceAddress = "80:EA:CA:00:00:01", rssi = -60, companyId = 0x0100,
                serviceUuids = emptyList(), payloadHex = "01 02 03 64 20 80",
                rawPsi = 32.0, rawTempC = 25.0, decodedOk = true, decoderUsed = "JK",
            ),
            TpmsDebugPacket(
                id = 2L, timestampMs = 110L, sourceType = "ADV", deviceName = "FR_SENS",
                deviceAddress = "80:EA:CA:00:00:02", rssi = -65, companyId = 0x0100,
                serviceUuids = emptyList(), payloadHex = "01 02 03 66 20 80",
                rawPsi = 32.5, rawTempC = 25.0, decodedOk = true, decoderUsed = "JK",
            ),
        )
        val snap = TpmsDeltaDiffEngine.captureBaseline(base)

        // Only FL dropped pressure (byte index 3 changed: 64 -> 5A)
        val after = listOf(
            base[0].copy(id = 3L, payloadHex = "01 02 03 5A 20 80", rawPsi = 29.0),
            base[1].copy(id = 4L),
        )
        val deltas = TpmsDeltaDiffEngine.computeDeltas(snap, after)
        assertEquals(1, deltas.size)
        assertEquals("80:EA:CA:00:00:01", deltas[0].deviceAddress)
        assertEquals(listOf(3), deltas[0].changedByteIndices)
        assertEquals(29.0, deltas[0].currentPsi ?: 0.0, 0.01)

        val report = TpmsDeltaDiffEngine.buildGuidedCaptureReport(
            usbBtSummary = "TP-Link UB500 (2357:0604) · NEEDS FW PATCH",
            gattServices = listOf(GattServiceSnapshot("FBB0", listOf(GattCharSnapshot("FBB1", "NTF", true, 0, 4, "01 02")))),
            deltas = deltas,
            packets = after,
        )
        assertTrue(report.contains("TP-Link UB500"))
        assertTrue(report.contains("SVC FBB0"))
        assertTrue(report.contains("changed bytes [3]"))
    }

    @Test
    fun jkTyreTreel_handlesReversedMacEncryptedFfe0AndUpperFlagBits() {
        // 1. Reversed-MAC 0xFFE0 encrypted JK Tyre frame (Android split companyId + 20B payload)
        val mac = "AA:BB:CC:DD:EE:FF"
        val revMac = byteArrayOf(0xFF.toByte(), 0xEE.toByte(), 0xDD.toByte(), 0xCC.toByte(), 0xBB.toByte(), 0xAA.toByte())
        val cidRev = (revMac[0].toInt() and 0xFF) or ((revMac[1].toInt() and 0xFF) shl 8)
        val cipher = ByteArray(16) { (it + 1).toByte() }
        val splitPayload = revMac.copyOfRange(2, 6) + cipher
        val enc = com.example.openobd.domain.tpms.TpmsProtocolParser.detectEncryptedFfe0MacFrame(
            bytes = splitPayload,
            companyId = cidRev,
            deviceAddress = mac,
            serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
        )
        assertNotNull("Reversed-MAC JK Tyre 0xFFE0 frame must be detected", enc)
        assertArrayEquals(cipher, enc?.cipherBlockBytes)

        // 2. Unencrypted 0xEA 0xCA Treel 16B frame with upper motion/alert flag bit 0x20 set in AUTO mode
        val pPa = 227_500 // ~33.0 PSI
        val tC100 = 2850  // 28.5 C
        val treel16 = byteArrayOf(
            0x80.toByte(), 0xEA.toByte(), 0xCA.toByte(), 0x01, 0x02, 0x03,
            (pPa and 0xFF).toByte(), ((pPa ushr 8) and 0xFF).toByte(), ((pPa ushr 16) and 0xFF).toByte(), ((pPa ushr 24) and 0xFF).toByte(),
            (tC100 and 0xFF).toByte(), ((tC100 ushr 8) and 0xFF).toByte(), ((tC100 ushr 16) and 0xFF).toByte(), ((tC100 ushr 24) and 0xFF).toByte(),
            95, 0x20,
        )
        val reading = com.example.openobd.domain.tpms.TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = treel16,
            deviceAddress = "80:EA:CA:01:02:03",
            companyId = 0x0100,
        )
        assertNotNull("EA:CA JK Tyre frame with upper flag bit 0x20 must decode in AUTO mode", reading)
        assertEquals(33.0, reading?.pressurePsi ?: 0.0, 0.2)
        assertEquals(28.5, reading?.temperatureC ?: 0.0, 0.1)

        // 3. 17-byte shifted EA:CA signature check
        val shifted17 = byteArrayOf(0x00) + treel16
        assertTrue(com.example.openobd.domain.tpms.TpmsProtocolParser.hasKnownTpmsManufacturerSignature(0x0100, shifted17))
    }

    @Test
    fun liveTabletCapture_detectsAllFiveJkTyreSensorsAndRejectsAmazfitAndFef3() {
        fun hex(s: String): ByteArray = s.trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()

        // Exact 5 encrypted JK Tyre 0xFFE0 MAC+16B frames captured live on HA1Z4ZWP (2026-12-26)
        val liveSensors = listOf(
            Triple("CA:1F:9A:72:16:BD", 0x1FCA, "9A 72 16 BD F3 0C 93 52 1F D7 B8 8E 95 32 0F 7F 61 34 15 F0"),
            Triple("F4:FB:B2:22:C2:73", 0xFBF4, "B2 22 C2 73 AF EC EA B2 E2 02 FC A3 C9 46 21 E3 A2 43 4B B5"),
            Triple("C0:F2:06:F3:2D:7B", 0xF2C0, "06 F3 2D 7B 34 0D EA ED 13 1C B5 FF E2 B6 A1 63 67 64 29 2A"),
            Triple("EB:16:94:17:5F:CA", 0x16EB, "94 17 5F CA 3A 6B 50 5D 55 C7 B9 19 70 7E 7A CE B9 AA A3 DB"),
            Triple("C9:E8:0F:E4:BC:BA", 0xE8C9, "0F E4 BC BA 8C 1E DA 5D 6F 9C 53 E5 4C E1 34 5A D5 E9 F3 07"),
        )
        for ((mac, cid, payloadHex) in liveSensors) {
            val payload = hex(payloadHex)
            val enc = com.example.openobd.domain.tpms.TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                bytes = payload,
                companyId = cid,
                deviceAddress = mac,
                serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
            )
            assertNotNull("Live JK Tyre sensor $mac must be detected as encrypted 0xFFE0", enc)
            assertEquals(16, enc?.cipherBlockBytes?.size)
            assertNull(
                "Ciphertext for $mac must never be misread as Treel PSI/temp",
                com.example.openobd.domain.tpms.TpmsProtocolParser.inspectTreelAlignment(
                    bytes = payload,
                    companyId = cid,
                    deviceAddress = mac,
                    serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
                ),
            )
        }

        // Amazfit GTR 2e smartwatch (CID 0x0157, UUID FEE0) must NOT be flagged as TPMS
        val amazfitPayload = hex("02 FF FF FF FF FF FF FF FF FF FF FF FF FF FF FF FF 02 CC E2 BD 70 1D 45")
        assertFalse(com.example.openobd.domain.tpms.TpmsProtocolParser.hasKnownTpmsManufacturerSignature(0x0157, amazfitPayload))
        assertFalse(
            com.example.openobd.domain.tpms.TpmsProtocolParser.isLikelyTpmsDevice(
                "Amazfit GTR 2e",
                listOf("0000fee0-0000-1000-8000-00805f9b34fb"),
            ),
        )
        assertNull(
            com.example.openobd.domain.tpms.TpmsProtocolParser.parseManufacturerAdvertisement(
                bytes = amazfitPayload,
                deviceAddress = "CC:E2:BD:70:1D:45",
                companyId = 0x0157,
                deviceName = "Amazfit GTR 2e",
                serviceUuids = listOf("0000fee0-0000-1000-8000-00805f9b34fb"),
            ),
        )

        // 27B 0xFEF3 non-TPMS service data must NOT trigger TREEL-16B? alignment inspector
        val fef3Payload = hex("4A 17 23 32 43 53 39 11 32 66 BF 1E 30 F4 BC A5 98 FD 55 C4 37 FA 87 02 DF C2 12")
        assertNull(
            com.example.openobd.domain.tpms.TpmsProtocolParser.inspectTreelAlignment(
                bytes = fef3Payload,
                companyId = null,
                deviceAddress = "18:AC:00:D9:2F:F6",
                serviceUuids = listOf("0000fef3-0000-1000-8000-00805f9b34fb"),
            ),
        )
    }

    @Test
    fun liveTestAnalyzer_computesCadenceChangedBytesAndReport() {
        val pkts = listOf(
            TpmsDebugPacket(
                id = 1L, timestampMs = 1_000L, sourceType = "MFG", deviceName = "BLE Sensor",
                deviceAddress = "CA:1F:9A:72:16:BD", rssi = -78, companyId = 0x1FCA,
                serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
                payloadHex = "9A 72 16 BD F3 0C 93 52 1F D7 B8 8E 95 32 0F 7F 61 34 15 F0",
                note = "Encrypted 0xFFE0 MAC+16B AES-128 block",
            ),
            TpmsDebugPacket(
                id = 2L, timestampMs = 31_000L, sourceType = "MFG", deviceName = "BLE Sensor",
                deviceAddress = "CA:1F:9A:72:16:BD", rssi = -76, companyId = 0x1FCA,
                serviceUuids = listOf("0000ffe0-0000-1000-8000-00805f9b34fb"),
                payloadHex = "9A 72 16 BD AA BB CC DD 1F D7 B8 8E 95 32 0F 7F 61 34 15 F0",
                note = "Encrypted 0xFFE0 MAC+16B AES-128 block",
            ),
            // Noisy non-TPMS watch packet must be filtered when tpmsOnly=true
            TpmsDebugPacket(
                id = 3L, timestampMs = 15_000L, sourceType = "MFG", deviceName = "Amazfit GTR 2e",
                deviceAddress = "CC:E2:BD:70:1D:45", rssi = -64, companyId = 0x0157,
                serviceUuids = listOf("0000fee0-0000-1000-8000-00805f9b34fb"),
                payloadHex = "02 FF FF FF",
                note = "Unmatched (4B)",
            ),
        )
        val stats = com.example.openobd.domain.tpms.TpmsLiveTestAnalyzer.computeStats(pkts, windowStartMs = 0L, tpmsOnly = true)
        assertEquals(1, stats.size)
        val jk = stats.first()
        assertEquals("CA:1F:9A:72:16:BD", jk.deviceAddress)
        assertEquals("JK Tyre / 0xFFE0", jk.deviceName)
        assertEquals("ENC 0xFFE0", jk.statusLabel)
        assertEquals(2, jk.packetCount)
        assertEquals(30.0, jk.avgIntervalSec ?: 0.0, 0.01)
        assertTrue(jk.payloadChanged)

        val report = com.example.openobd.domain.tpms.TpmsLiveTestAnalyzer.buildLiveTestReport(
            radioLabel = "Built-in BLE",
            durationSec = 60,
            refreshIntervalSec = 30,
            elapsedSec = 60,
            usbBtSummary = "TP-Link UB500 (2357:0604) · NEEDS FW PATCH",
            stats = stats,
            gattServices = emptyList(),
        )
        assertTrue(report.contains("Built-in BLE"))
        assertTrue(report.contains("CA:1F:9A:72:16:BD"))
        assertTrue(report.contains("avg=30.0s"))
        assertTrue(report.contains("CHANGED"))
    }
}
