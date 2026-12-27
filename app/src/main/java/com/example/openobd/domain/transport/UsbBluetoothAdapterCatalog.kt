package com.example.openobd.domain.transport

import java.util.Locale

enum class UsbBtDriverMode(val badge: String) {
    ROM_READY_USER_SPACE_HCI("ROM READY"),
    FIRMWARE_PATCH_REQUIRED("NEEDS FW PATCH"),
    GENERIC_HCI_PROBE("GENERIC HCI"),
}

data class UsbBluetoothAdapterProfile(
    val vendorId: Int,
    val productId: Int,
    val displayName: String,
    val chipset: String,
    val btVersion: String,
    val driverMode: UsbBtDriverMode,
    val requiredFirmwareFile: String? = null,
    val setupNotes: String,
) {
    val vidPidHex: String
        get() = String.format(Locale.US, "%04X:%04X", vendorId and 0xFFFF, productId and 0xFFFF)
}

data class UsbBtAdapterState(
    val detected: Boolean = false,
    val deviceName: String = "",
    val vidPidHex: String = "",
    val chipset: String = "",
    val btVersion: String = "",
    val driverMode: UsbBtDriverMode = UsbBtDriverMode.GENERIC_HCI_PROBE,
    val requiredFirmwareFile: String? = null,
    val hciVersionLabel: String = "—",
    val manufacturerName: String = "—",
    val bdAddress: String = "—",
    val hciProbeOk: Boolean = false,
    val isScanningLe: Boolean = false,
    val advReportsCount: Int = 0,
    val statusMessage: String = "No USB OTG Bluetooth dongle attached. Built-in Android BLE works with zero extra driver.",
)

/**
 * Pure-Kotlin catalog of TP-Link, Realtek, CSR8510, Broadcom, Barrot, Actions, Intel,
 * MediaTek, and generic Bluetooth HCI (USB class 0xE0/0x01/0x01) OTG dongles.
 */
object UsbBluetoothAdapterCatalog {

    const val USB_CLASS_WIRELESS_CONTROLLER = 0xE0 // 224
    const val USB_SUBCLASS_RF = 0x01
    const val USB_PROTOCOL_BLUETOOTH = 0x01

    private val KNOWN_ADAPTERS = listOf(
        // TP-Link & Mercusys adapters
        UsbBluetoothAdapterProfile(
            vendorId = 0x2357,
            productId = 0x0604,
            displayName = "TP-Link UB500 / UB5A",
            chipset = "Realtek RTL8761BU",
            btVersion = "BT 5.0 / 5.3",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8761bu_fw.bin + rtl8761b_config.bin",
            setupNotes = "Unrooted Android cannot load kernel btusb/.ko modules. Use built-in Android BLE (zero driver!) for TPMS GATT capture, OR run OpenOBD's HCI probe to verify VID:PID/version, OR use Linux/Kali/RPi with linux-firmware rtl_bt.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x2357,
            productId = 0x0601,
            displayName = "TP-Link UB500 (Rev 2 / Plus)",
            chipset = "Realtek RTL8761B / RTL8761BUV",
            btVersion = "BT 5.3",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8761bu_fw.bin + rtl8761b_config.bin",
            setupNotes = "Requires Realtek firmware patch after cold USB reset on Linux/btusb. Built-in Android BLE captures TPMS directly without OTG firmware.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x2C4E,
            productId = 0x0115,
            displayName = "Mercusys MA530 (TP-Link)",
            chipset = "Realtek RTL8761BU",
            btVersion = "BT 5.3",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8761bu_fw.bin + rtl8761b_config.bin",
            setupNotes = "Same Realtek RTL8761BU silicon as TP-Link UB500.",
        ),

        // ROM-ready open Bluetooth HCI adapters (plug-and-play via user-space USB HCI!)
        UsbBluetoothAdapterProfile(
            vendorId = 0x0A12,
            productId = 0x0001,
            displayName = "TP-Link UB400 / CSR8510 A10",
            chipset = "CSR8510 A10 (Qualcomm)",
            btVersion = "BT 4.0",
            driverMode = UsbBtDriverMode.ROM_READY_USER_SPACE_HCI,
            setupNotes = "ROM firmware built in! OpenOBD AI can run direct user-space USB HCI Reset, Read BD_ADDR, and LE Advertising Scan over OTG without root or kernel modules.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x33FA,
            productId = 0x0001,
            displayName = "Barrot BR8551 USB BT",
            chipset = "Barrot BR8551 / BR8051",
            btVersion = "BT 5.0 / 5.3",
            driverMode = UsbBtDriverMode.ROM_READY_USER_SPACE_HCI,
            setupNotes = "Standard HCI ROM-ready dongle (common in modern budget BT 5.3 USB dongles). Supported by direct user-space USB HCI LE scan.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x10D7,
            productId = 0xB012,
            displayName = "Actions ATS2851 (UGREEN/Baseus BT 5.3)",
            chipset = "Actions ATS2851",
            btVersion = "BT 5.3",
            driverMode = UsbBtDriverMode.ROM_READY_USER_SPACE_HCI,
            setupNotes = "ROM-ready open BT 5.3 dongle. Works directly with user-space USB HCI Reset & LE scan.",
        ),

        // Realtek OEM BT 5.0–5.4
        UsbBluetoothAdapterProfile(
            vendorId = 0x0BDA,
            productId = 0x8771,
            displayName = "Realtek RTL8761B (OEM / UGREEN / Plugable)",
            chipset = "Realtek RTL8761B/BU",
            btVersion = "BT 5.0 / 5.1",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8761bu_fw.bin + rtl8761b_config.bin",
            setupNotes = "Standard Realtek BT 5.0 dongle. Requires rtl_bt firmware on cold boot.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x0BDA,
            productId = 0xA729,
            displayName = "Realtek RTL8761B (Alt PID)",
            chipset = "Realtek RTL8761B",
            btVersion = "BT 5.1",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8761bu_fw.bin + rtl8761b_config.bin",
            setupNotes = "Same Realtek RTL8761B firmware family.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x0BDA,
            productId = 0x877B,
            displayName = "Realtek RTL8761BU (BT 5.3)",
            chipset = "Realtek RTL8761BU",
            btVersion = "BT 5.3",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8761bu_fw.bin + rtl8761b_config.bin",
            setupNotes = "Requires rtl_bt firmware patch on cold boot.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x0BDA,
            productId = 0xB85B,
            displayName = "Realtek RTL8852BE Combo BT",
            chipset = "Realtek RTL8852BE",
            btVersion = "BT 5.2",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8852bu_fw.bin + rtl8852bu_config.bin",
            setupNotes = "Realtek 8852 series Bluetooth controller.",
        ),

        // ASUS / Broadcom / Intel / MediaTek / Qualcomm Atheros
        UsbBluetoothAdapterProfile(
            vendorId = 0x0B05,
            productId = 0x190E,
            displayName = "ASUS USB-BT500",
            chipset = "Realtek RTL8761B",
            btVersion = "BT 5.0",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "rtl8761bu_fw.bin + rtl8761b_config.bin",
            setupNotes = "ASUS-branded Realtek RTL8761B dongle.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x0B05,
            productId = 0x17CB,
            displayName = "ASUS USB-BT400",
            chipset = "Broadcom BCM20702A0",
            btVersion = "BT 4.0",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "BCM20702A1-*.hcd",
            setupNotes = "Broadcom BCM20702 dongle (basic ROM HCI replies work, full LE stability benefits from .hcd patch).",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x0A5C,
            productId = 0x21E8,
            displayName = "Broadcom BCM20702A0 (Plugable/Avantree)",
            chipset = "Broadcom BCM20702A0",
            btVersion = "BT 4.0",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "BCM20702A1-*.hcd",
            setupNotes = "Broadcom BCM20702 ROM responds to HCI Reset; .hcd RAM patch unlocks errata fixes.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x8087,
            productId = 0x0029,
            displayName = "Intel AX200 Bluetooth",
            chipset = "Intel Bluetooth 9260/AX200",
            btVersion = "BT 5.2",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "ibt-20-1-3.sfi + .ddc",
            setupNotes = "Intel USB Bluetooth requires ibt-*.sfi firmware download via Linux btintel.",
        ),
        UsbBluetoothAdapterProfile(
            vendorId = 0x0E8D,
            productId = 0x0608,
            displayName = "MediaTek MT7921 Bluetooth",
            chipset = "MediaTek MT7921",
            btVersion = "BT 5.2",
            driverMode = UsbBtDriverMode.FIRMWARE_PATCH_REQUIRED,
            requiredFirmwareFile = "BT_RAM_CODE_MT7961_1_2_hdr.bin",
            setupNotes = "MediaTek USB Bluetooth requires mt7961 RAM code upload via Linux btmtk.",
        ),
    )

    fun allProfiles(): List<UsbBluetoothAdapterProfile> = KNOWN_ADAPTERS

    fun identify(
        vendorId: Int,
        productId: Int,
        deviceClass: Int = 0,
        deviceSubclass: Int = 0,
        deviceProtocol: Int = 0,
        interfaceTriples: List<Triple<Int, Int, Int>> = emptyList(),
        productName: String? = null,
    ): UsbBluetoothAdapterProfile? {
        val exact = KNOWN_ADAPTERS.firstOrNull { it.vendorId == vendorId && it.productId == productId }
        if (exact != null) return exact

        val isBtClass = (deviceClass == USB_CLASS_WIRELESS_CONTROLLER &&
            deviceSubclass == USB_SUBCLASS_RF &&
            deviceProtocol == USB_PROTOCOL_BLUETOOTH) ||
            interfaceTriples.any { (c, s, p) ->
                c == USB_CLASS_WIRELESS_CONTROLLER && s == USB_SUBCLASS_RF && p == USB_PROTOCOL_BLUETOOTH
            }
        if (isBtClass) {
            return UsbBluetoothAdapterProfile(
                vendorId = vendorId,
                productId = productId,
                displayName = productName?.takeIf { it.isNotBlank() } ?: "Generic USB Bluetooth HCI",
                chipset = "USB HCI Class E0:01:01",
                btVersion = "BT 4.0+ / LE",
                driverMode = UsbBtDriverMode.GENERIC_HCI_PROBE,
                setupNotes = "Standard USB Bluetooth HCI descriptor detected. OpenOBD AI can probe HCI Reset / Version / BD_ADDR and attempt LE Advertising Scan.",
            )
        }
        return null
    }
}

data class HciCommandComplete(
    val opcode: Int,
    val status: Int,
    val returnParams: ByteArray,
)

data class HciLocalVersion(
    val hciVersionCode: Int,
    val hciVersionLabel: String,
    val manufacturerId: Int,
    val manufacturerName: String,
    val lmpSubversion: Int,
)

data class HciLeAdvReport(
    val eventType: Int,
    val addressType: Int,
    val address: String,
    val rssi: Int,
    val rawAdBytes: ByteArray,
    val localName: String? = null,
    val serviceUuids16: List<String> = emptyList(),
    val manufacturerData: Map<Int, ByteArray> = emptyMap(),
    val serviceData16: Map<String, ByteArray> = emptyMap(),
)

/**
 * Pure-Kotlin Bluetooth Core Specification HCI command builder & event/AD parser
 * for user-space USB Bluetooth OTG adapters (CSR8510/UB400, Realtek UB500, Barrot, ATS2851).
 */
object UsbBluetoothHciCodec {

    const val OPCODE_HCI_RESET = 0x0C03
    const val OPCODE_SET_EVENT_MASK = 0x0C01
    const val OPCODE_READ_LOCAL_VERSION = 0x1001
    const val OPCODE_READ_BD_ADDR = 0x1009
    const val OPCODE_LE_SET_EVENT_MASK = 0x2001
    const val OPCODE_LE_SET_SCAN_PARAMS = 0x200B
    const val OPCODE_LE_SET_SCAN_ENABLE = 0x200C

    const val EVENT_COMMAND_COMPLETE = 0x0E
    const val EVENT_LE_META = 0x3E
    const val LE_SUBEVENT_ADV_REPORT = 0x02

    fun buildCommand(opcode: Int, params: ByteArray = ByteArray(0)): ByteArray {
        val out = ByteArray(3 + params.size)
        out[0] = (opcode and 0xFF).toByte()
        out[1] = ((opcode ushr 8) and 0xFF).toByte()
        out[2] = (params.size and 0xFF).toByte()
        if (params.isNotEmpty()) {
            System.arraycopy(params, 0, out, 3, params.size)
        }
        return out
    }

    fun resetCommand(): ByteArray = buildCommand(OPCODE_HCI_RESET)
    fun readLocalVersionCommand(): ByteArray = buildCommand(OPCODE_READ_LOCAL_VERSION)
    fun readBdAddrCommand(): ByteArray = buildCommand(OPCODE_READ_BD_ADDR)

    /** Enables standard HCI events including LE Meta Event (bit 61). */
    fun setEventMaskCommand(): ByteArray = buildCommand(
        OPCODE_SET_EVENT_MASK,
        byteArrayOf(
            0xFF.toByte(), 0xFF.toByte(), 0xFB.toByte(), 0xFF.toByte(),
            0x07, 0xF8.toByte(), 0xBF.toByte(), 0x3D,
        ),
    )

    /** Enables LE Meta subevents (bit 0 = Connection Complete, bit 1 = Adv Report, bit 12 = Ext Adv). */
    fun leSetEventMaskCommand(): ByteArray = buildCommand(
        OPCODE_LE_SET_EVENT_MASK,
        byteArrayOf(0xFF.toByte(), 0x1F, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00),
    )

    /**
     * Passive/Active LE scan parameters (default interval/window = 0x0060 = 60 ms / 100% duty).
     */
    fun leSetScanParametersCommand(
        activeScan: Boolean = true,
        intervalUnits: Int = 0x0060,
        windowUnits: Int = 0x0060,
    ): ByteArray = buildCommand(
        OPCODE_LE_SET_SCAN_PARAMS,
        byteArrayOf(
            if (activeScan) 0x01 else 0x00,
            (intervalUnits and 0xFF).toByte(),
            ((intervalUnits ushr 8) and 0xFF).toByte(),
            (windowUnits and 0xFF).toByte(),
            ((windowUnits ushr 8) and 0xFF).toByte(),
            0x00, // own address type: public
            0x00, // accept all advertising packets
        ),
    )

    fun leSetScanEnableCommand(enabled: Boolean, filterDuplicates: Boolean = false): ByteArray =
        buildCommand(
            OPCODE_LE_SET_SCAN_ENABLE,
            byteArrayOf(
                if (enabled) 0x01 else 0x00,
                if (filterDuplicates) 0x01 else 0x00,
            ),
        )

    fun parseCommandComplete(event: ByteArray): HciCommandComplete? {
        if (event.size < 6 || (event[0].toInt() and 0xFF) != EVENT_COMMAND_COMPLETE) return null
        val paramLen = event[1].toInt() and 0xFF
        if (event.size < 2 + paramLen || paramLen < 4) return null
        val opcode = (event[3].toInt() and 0xFF) or ((event[4].toInt() and 0xFF) shl 8)
        val status = event[5].toInt() and 0xFF
        val retLen = paramLen - 4
        val ret = if (retLen > 0) event.copyOfRange(6, 6 + retLen) else ByteArray(0)
        return HciCommandComplete(opcode = opcode, status = status, returnParams = ret)
    }

    fun parseLocalVersion(returnParams: ByteArray): HciLocalVersion? {
        if (returnParams.size < 8) return null
        val hciVer = returnParams[0].toInt() and 0xFF
        val mfg = (returnParams[4].toInt() and 0xFF) or ((returnParams[5].toInt() and 0xFF) shl 8)
        val lmpSub = (returnParams[6].toInt() and 0xFF) or ((returnParams[7].toInt() and 0xFF) shl 8)
        return HciLocalVersion(
            hciVersionCode = hciVer,
            hciVersionLabel = hciVersionName(hciVer),
            manufacturerId = mfg,
            manufacturerName = bluetoothCompanyName(mfg),
            lmpSubversion = lmpSub,
        )
    }

    fun parseBdAddr(returnParams: ByteArray): String? {
        if (returnParams.size < 6) return null
        return (5 downTo 0).joinToString(":") { idx ->
            String.format(Locale.US, "%02X", returnParams[idx].toInt() and 0xFF)
        }
    }

    fun parseLeAdvertisingReports(event: ByteArray): List<HciLeAdvReport> {
        if (event.size < 4 || (event[0].toInt() and 0xFF) != EVENT_LE_META) return emptyList()
        if ((event[2].toInt() and 0xFF) != LE_SUBEVENT_ADV_REPORT) return emptyList()
        val numReports = event[3].toInt() and 0xFF
        if (numReports <= 0) return emptyList()

        // Bluetooth Core Spec Vol 4, Part E, 7.7.65.2: column-major arrays!
        // Event_Type[N], Address_Type[N], Address[N*6], Data_Length[N], Data[sum], RSSI[N]
        val evtTypesBase = 4
        val addrTypesBase = evtTypesBase + numReports
        val addrsBase = addrTypesBase + numReports
        val dataLensBase = addrsBase + numReports * 6
        val dataBase = dataLensBase + numReports
        if (dataBase > event.size) return emptyList()

        val dataLengths = IntArray(numReports) { i -> event[dataLensBase + i].toInt() and 0xFF }
        val totalDataLen = dataLengths.sum()
        val rssiBase = dataBase + totalDataLen
        if (rssiBase + numReports > event.size) return emptyList()

        val out = mutableListOf<HciLeAdvReport>()
        var dataOffset = dataBase
        for (i in 0 until numReports) {
            val evtType = event[evtTypesBase + i].toInt() and 0xFF
            val addrType = event[addrTypesBase + i].toInt() and 0xFF
            val addrOffset = addrsBase + i * 6
            val addr = (5 downTo 0).joinToString(":") { b ->
                String.format(Locale.US, "%02X", event[addrOffset + b].toInt() and 0xFF)
            }
            val dataLen = dataLengths[i]
            val adBytes = event.copyOfRange(dataOffset, dataOffset + dataLen)
            dataOffset += dataLen
            val rssi = event[rssiBase + i].toInt() // signed byte (-127..+20 dBm)

            var localName: String? = null
            val uuids16 = mutableListOf<String>()
            val mfgData = mutableMapOf<Int, ByteArray>()
            val svcData = mutableMapOf<String, ByteArray>()

            var p = 0
            while (p < adBytes.size) {
                val len = adBytes[p].toInt() and 0xFF
                if (len == 0 || p + len >= adBytes.size) break
                val adType = adBytes[p + 1].toInt() and 0xFF
                val vStart = p + 2
                val vEnd = p + 1 + len
                when (adType) {
                    0x02, 0x03 -> {
                        var u = vStart
                        while (u + 1 < vEnd) {
                            val id16 = (adBytes[u].toInt() and 0xFF) or ((adBytes[u + 1].toInt() and 0xFF) shl 8)
                            uuids16.add(String.format(Locale.US, "0000%04x-0000-1000-8000-00805f9b34fb", id16))
                            u += 2
                        }
                    }
                    0x08, 0x09 -> {
                        localName = adBytes.copyOfRange(vStart, vEnd).toString(Charsets.UTF_8).trim()
                    }
                    0x16 -> if (vEnd - vStart >= 2) {
                        val id16 = (adBytes[vStart].toInt() and 0xFF) or ((adBytes[vStart + 1].toInt() and 0xFF) shl 8)
                        val key = String.format(Locale.US, "0000%04x-0000-1000-8000-00805f9b34fb", id16)
                        svcData[key] = adBytes.copyOfRange(vStart + 2, vEnd)
                    }
                    0xFF -> if (vEnd - vStart >= 2) {
                        val cid = (adBytes[vStart].toInt() and 0xFF) or ((adBytes[vStart + 1].toInt() and 0xFF) shl 8)
                        mfgData[cid] = adBytes.copyOfRange(vStart + 2, vEnd)
                    }
                }
                p = vEnd
            }

            out.add(
                HciLeAdvReport(
                    eventType = evtType,
                    addressType = addrType,
                    address = addr,
                    rssi = rssi,
                    rawAdBytes = adBytes,
                    localName = localName,
                    serviceUuids16 = uuids16,
                    manufacturerData = mfgData,
                    serviceData16 = svcData,
                )
            )
        }
        return out
    }

    private fun hciVersionName(code: Int): String = when (code) {
        6 -> "BT 4.0"
        7 -> "BT 4.1"
        8 -> "BT 4.2"
        9 -> "BT 5.0"
        10 -> "BT 5.1"
        11 -> "BT 5.2"
        12 -> "BT 5.3"
        13 -> "BT 5.4"
        else -> "HCI v$code"
    }

    private fun bluetoothCompanyName(id: Int): String = when (id) {
        0x0002 -> "Intel"
        0x000A -> "CSR / Qualcomm"
        0x000F -> "Broadcom"
        0x001D -> "Qualcomm"
        0x0046 -> "MediaTek"
        0x005D -> "Realtek"
        0x03E0 -> "Actions Semi"
        0x08E7 -> "Barrot"
        else -> String.format(Locale.US, "SIG 0x%04X", id)
    }
}
