package com.example.openobd.domain.transport

import java.util.Locale

enum class UsbSerialFamily(val displayName: String, val shortBadge: String) {
    FTDI("FTDI FT232/FT231", "FTDI"),
    CP210X("Silicon Labs CP210x", "CP210x"),
    CH34X("WCH CH340/CH341/CH9102", "CH340"),
    PL2303("Prolific PL2303", "PL2303"),
    CDC_ACM("USB CDC-ACM", "CDC"),
}

data class UsbAdapterProfile(
    val vendorId: Int,
    val productId: Int,
    val family: UsbSerialFamily,
    val chipName: String,
    val isKnownObdCable: Boolean,
    val suggestedSignature: String,
) {
    val vidPidHex: String
        get() = String.format(Locale.US, "%04X:%04X", vendorId and 0xFFFF, productId and 0xFFFF)
}

/**
 * Pure-Kotlin catalog and helper math for USB-to-serial ELM327, STN1110/OBDLink,
 * Vgate vLinker FS USB, KKL, and CDC-ACM/slcan OBD-II adapters.
 */
object UsbElmCatalog {

    const val BAUD_AUTO = 0

    /** Common ELM327/STN USB baud rates in priority order for auto-probing. */
    val SUPPORTED_BAUD_RATES = listOf(38400, 115200, 9600, 57600, 230400, 500000)

    /** UI selector choices (0 = Auto). */
    val BAUD_OPTIONS = listOf(BAUD_AUTO) + SUPPORTED_BAUD_RATES

    fun formatBaudOption(baud: Int): String = if (baud == BAUD_AUTO) "Auto" else "$baud"

    fun resolveBaudProbeOrder(preferredBaud: Int?): List<Int> {
        val clean = preferredBaud ?: BAUD_AUTO
        return if (clean > 0 && clean in SUPPORTED_BAUD_RATES) {
            listOf(clean)
        } else if (clean > 0) {
            listOf(clean)
        } else {
            SUPPORTED_BAUD_RATES
        }
    }

    private data class KnownId(
        val vid: Int,
        val pid: Int,
        val family: UsbSerialFamily,
        val chipName: String,
        val knownObd: Boolean = true,
        val signature: String = "ELM327",
    )

    private val KNOWN_DEVICES = listOf(
        // FTDI (OBDLink SX/EX, Vgate vLinker, KKL, genuine & clone FT232R USB ELM327)
        KnownId(0x0403, 0x6001, UsbSerialFamily.FTDI, "FTDI FT232R", signature = "ELM327"),
        KnownId(0x0403, 0x6010, UsbSerialFamily.FTDI, "FTDI FT2232H", signature = "FTDI"),
        KnownId(0x0403, 0x6011, UsbSerialFamily.FTDI, "FTDI FT4232H", signature = "FTDI"),
        KnownId(0x0403, 0x6014, UsbSerialFamily.FTDI, "FTDI FT232H", signature = "FTDI"),
        KnownId(0x0403, 0x6015, UsbSerialFamily.FTDI, "FTDI FT231X", signature = "OBDLINK"),
        KnownId(0x0403, 0xEC60, UsbSerialFamily.FTDI, "FTDI FT232 (Clone)", signature = "ELM327"),
        KnownId(0x0403, 0xF448, UsbSerialFamily.FTDI, "FTDI USB Serial", signature = "ELM327"),
        KnownId(0x0403, 0xF449, UsbSerialFamily.FTDI, "FTDI USB Serial", signature = "ELM327"),
        KnownId(0x0403, 0xFA20, UsbSerialFamily.FTDI, "OBDLink USB", signature = "OBDLINK"),
        KnownId(0x0403, 0xFA24, UsbSerialFamily.FTDI, "ScanTool OBDLink", signature = "OBDLINK"),

        // Silicon Labs CP210x (very common on v1.5/v2.1 USB ELM327 cables)
        KnownId(0x10C4, 0xEA60, UsbSerialFamily.CP210X, "CP2102/CP2104", signature = "ELM327"),
        KnownId(0x10C4, 0xEA61, UsbSerialFamily.CP210X, "CP2102N", signature = "ELM327"),
        KnownId(0x10C4, 0xEA63, UsbSerialFamily.CP210X, "CP210x UART", signature = "CP210X"),
        KnownId(0x10C4, 0xEA70, UsbSerialFamily.CP210X, "CP2105 Dual UART", signature = "CP210X"),
        KnownId(0x10C4, 0xEA71, UsbSerialFamily.CP210X, "CP2108 Quad UART", signature = "CP210X"),
        KnownId(0x10C4, 0xEA80, UsbSerialFamily.CP210X, "CP2110/CP210x", signature = "CP210X"),

        // WCH CH340 / CH341 / CH330 (vendor-specific CH34x protocol — #1 budget ELM327 USB chip)
        KnownId(0x1A86, 0x7523, UsbSerialFamily.CH34X, "CH340/CH341", signature = "ELM327"),
        KnownId(0x1A86, 0x7522, UsbSerialFamily.CH34X, "CH340K", signature = "ELM327"),
        KnownId(0x1A86, 0x5523, UsbSerialFamily.CH34X, "CH341A", signature = "CH340"),
        KnownId(0x1A86, 0xE523, UsbSerialFamily.CH34X, "CH330", signature = "ELM327"),
        // WCH CH342 / CH343 / CH9102 / CH344 (native USB CDC-ACM chips used on modern USB-C cables)
        KnownId(0x1A86, 0x55D2, UsbSerialFamily.CDC_ACM, "CH342 CDC", signature = "CH342"),
        KnownId(0x1A86, 0x55D3, UsbSerialFamily.CDC_ACM, "CH343 CDC", signature = "CH343"),
        KnownId(0x1A86, 0x55D4, UsbSerialFamily.CDC_ACM, "CH9102 CDC", signature = "ELM327"),
        KnownId(0x1A86, 0x55D5, UsbSerialFamily.CDC_ACM, "CH344 CDC", signature = "CH344"),

        // Prolific PL2303 (legacy & modern PL2303G ELM327 USB cables)
        KnownId(0x067B, 0x2303, UsbSerialFamily.PL2303, "PL2303", signature = "ELM327"),
        KnownId(0x067B, 0x23A3, UsbSerialFamily.PL2303, "PL2303GC", signature = "ELM327"),
        KnownId(0x067B, 0x23B3, UsbSerialFamily.PL2303, "PL2303GB", signature = "ELM327"),
        KnownId(0x067B, 0x23C3, UsbSerialFamily.PL2303, "PL2303GT", signature = "ELM327"),
        KnownId(0x067B, 0x23D3, UsbSerialFamily.PL2303, "PL2303GL", signature = "ELM327"),
        KnownId(0x067B, 0x23E3, UsbSerialFamily.PL2303, "PL2303GE", signature = "ELM327"),
        KnownId(0x067B, 0x23F3, UsbSerialFamily.PL2303, "PL2303GS", signature = "ELM327"),

        // Popular native USB CDC-ACM adapters (STM32 VCP, CANable/slcan, ESP32-S3, Pico, Arduino)
        KnownId(0x0483, 0x5740, UsbSerialFamily.CDC_ACM, "STM32 VCP", knownObd = true, signature = "CDC-ACM"),
        KnownId(0x16D0, 0x117E, UsbSerialFamily.CDC_ACM, "CANable slcan", knownObd = true, signature = "SLCAN"),
        KnownId(0xAD50, 0x60C4, UsbSerialFamily.CDC_ACM, "CANtact/slcan", knownObd = true, signature = "SLCAN"),
        KnownId(0x303A, 0x1001, UsbSerialFamily.CDC_ACM, "ESP32-S3 CDC", knownObd = true, signature = "CDC-ACM"),
        KnownId(0x2E8A, 0x000A, UsbSerialFamily.CDC_ACM, "RP2040 CDC", knownObd = true, signature = "CDC-ACM"),
        KnownId(0x04D8, 0x000A, UsbSerialFamily.CDC_ACM, "Microchip CDC", knownObd = true, signature = "CDC-ACM"),
    )

    private const val USB_CLASS_COMM = 2 // CDC Communication Interface
    private const val USB_CLASS_CDC_DATA = 10

    fun identify(
        vendorId: Int,
        productId: Int,
        deviceClass: Int = 0,
        interfaceClasses: List<Int> = emptyList(),
        productName: String? = null,
        manufacturerName: String? = null,
    ): UsbAdapterProfile? {
        val exact = KNOWN_DEVICES.firstOrNull { it.vid == vendorId && it.pid == productId }
        val textSig = ObdSignatures.match(productName) ?: ObdSignatures.match(manufacturerName)
        if (exact != null) {
            return UsbAdapterProfile(
                vendorId = vendorId,
                productId = productId,
                family = exact.family,
                chipName = exact.chipName,
                isKnownObdCable = exact.knownObd || textSig != null,
                suggestedSignature = textSig ?: exact.signature,
            )
        }

        // Vendor-family fallbacks for Arduino / STN / unlisted FTDI/CP210x/CH34x PIDs
        val isCdc = deviceClass == USB_CLASS_COMM ||
            (USB_CLASS_COMM in interfaceClasses && USB_CLASS_CDC_DATA in interfaceClasses) ||
            vendorId == 0x2341 // Arduino LLC
        if (isCdc) {
            return UsbAdapterProfile(
                vendorId = vendorId,
                productId = productId,
                family = UsbSerialFamily.CDC_ACM,
                chipName = productName?.takeIf { it.isNotBlank() } ?: "USB CDC-ACM",
                isKnownObdCable = textSig != null,
                suggestedSignature = textSig ?: "CDC-ACM",
            )
        }

        return null
    }

    /** Returns true when a probe reply confirms an ELM327 / STN / OBDLink / Vgate UART adapter. */
    fun isElm327VersionReply(raw: String): Boolean {
        val u = raw.uppercase(Locale.US)
        if (u.isBlank()) return false
        return "ELM327" in u ||
            "ELM32" in u ||
            "STN11" in u ||
            "STN21" in u ||
            "STN22" in u ||
            "OBDLINK" in u ||
            "VLINKER" in u ||
            "VGATE" in u ||
            "KDIAG" in u ||
            ("OK" in u && ">" in u)
    }

    /** More lenient check for wake-up `"AT\r"` / `"ATI\r"` probe frames when echo might still be ON. */
    fun isProbablePromptReply(raw: String): Boolean {
        val u = raw.uppercase(Locale.US)
        if (isElm327VersionReply(u)) return true
        return u.contains(">") && (u.contains("?") || u.contains("OK") || u.contains("ELM"))
    }

    fun formatDisplayName(
        productName: String?,
        manufacturerName: String?,
        profile: UsbAdapterProfile,
    ): String {
        val cleanProd = productName?.trim().orEmpty()
        val cleanMfg = manufacturerName?.trim().orEmpty()
        return when {
            cleanProd.isNotEmpty() && !cleanProd.equals(profile.chipName, ignoreCase = true) ->
                "$cleanProd (${profile.family.shortBadge})"
            cleanMfg.isNotEmpty() && ObdSignatures.match(cleanMfg) != null ->
                "$cleanMfg ${profile.chipName}"
            else -> "USB ELM327 (${profile.chipName})"
        }
    }
}

/**
 * Pure-Kotlin datasheet baud-rate divisor & packet-framing math for USB serial chips.
 */
object UsbProtocolMath {

    data class FtdiDivisor(val value: Int, val index: Int, val actualBaud: Int)
    data class Ch34xDivisor(val reg1312: Int, val reg0F2C: Int)

    /**
     * FTDI FT232R/FT232BM/FT231X baud divisor (AN_120).
     * Base clock = 3,000,000 Hz, fractional sub-divisors in 1/8 steps.
     */
    fun computeFtdiDivisor(baudRate: Int): FtdiDivisor {
        require(baudRate > 0) { "Baud rate must be positive" }
        val baseClock = 3_000_000
        if (baudRate >= 3_000_000) return FtdiDivisor(0x0000, 0x0000, 3_000_000)
        if (baudRate == 2_000_000) return FtdiDivisor(0x0001, 0x0000, 2_000_000)

        // Round (baseClock * 8) / baudRate to nearest 1/8 step
        val encodedDivisor = ((baseClock * 8L + baudRate / 2L) / baudRate).toInt().coerceAtLeast(8)
        val intPart = encodedDivisor shr 3
        val fracIdx = encodedDivisor and 0x07
        // FTDI AN_120 fractional code mapping: 1/8->3, 2/8->2, 3/8->4, 4/8->1, 5/8->5, 6/8->6, 7/8->7
        val fracCode = intArrayOf(0, 3, 2, 4, 1, 5, 6, 7)[fracIdx]
        val value = (intPart and 0x3FFF) or ((fracCode and 0x03) shl 14)
        val index = (fracCode shr 2) and 0x01
        val actualBaud = ((baseClock * 8L) / encodedDivisor).toInt()
        return FtdiDivisor(value = value, index = index, actualBaud = actualBaud)
    }

    /**
     * WCH CH340/CH341/CH9102 baud register pair (mirrors Linux kernel drivers/usb/serial/ch341.c).
     * Control transfer 0x9A writes (wValue=0x1312, wIndex=reg1312) and (wValue=0x0F2C, wIndex=reg0F2C).
     */
    fun computeCh34xDivisor(baudRate: Int): Ch34xDivisor {
        require(baudRate > 0) { "Baud rate must be positive" }
        val base = 1_532_620_800L
        var factor = base / baudRate.toLong()
        var divisor = 3
        while (factor > 0xFFF0L && divisor > 0) {
            factor = factor shr 3
            divisor -= 1
        }
        val regVal = (0x10000L - factor).toInt().coerceIn(0, 0xFFFF)
        val reg1312 = (regVal and 0xFF00) or (divisor and 0xFF)
        val reg0F2C = regVal and 0xFF
        return Ch34xDivisor(reg1312 = reg1312, reg0F2C = reg0F2C)
    }

    /** Standard 7-byte USB CDC-ACM / PL2303 SET_LINE_CODING payload (8N1, little-endian baud). */
    fun encodeLineCoding8N1(baudRate: Int): ByteArray {
        require(baudRate > 0) { "Baud rate must be positive" }
        return byteArrayOf(
            (baudRate and 0xFF).toByte(),
            ((baudRate ushr 8) and 0xFF).toByte(),
            ((baudRate ushr 16) and 0xFF).toByte(),
            ((baudRate ushr 24) and 0xFF).toByte(),
            0x00, // 1 stop bit
            0x00, // no parity
            0x08, // 8 data bits
        )
    }

    /** Little-endian 4-byte uint32 baud payload used by Silicon Labs CP210x SET_BAUDRATE (0x1E). */
    fun encodeUint32Le(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte(),
    )

    /**
     * FTDI bulk-IN packets prepend 2 modem/line status bytes at the start of every
     * [maxPacketSize] USB packet boundary. Stripping them prevents garbage bytes from
     * breaking ELM327 `ATZ` / `0100` / `>` prompt framing.
     */
    fun stripFtdiPacketHeaders(raw: ByteArray, length: Int, maxPacketSize: Int): ByteArray {
        val safeLen = length.coerceIn(0, raw.size)
        val pktSize = if (maxPacketSize > 2) maxPacketSize else 64
        if (safeLen <= 2) return ByteArray(0)
        val out = ByteArray(safeLen)
        var dst = 0
        var offset = 0
        while (offset < safeLen) {
            val packetEnd = minOf(offset + pktSize, safeLen)
            val payloadStart = offset + 2
            if (payloadStart < packetEnd) {
                val payloadLen = packetEnd - payloadStart
                System.arraycopy(raw, payloadStart, out, dst, payloadLen)
                dst += payloadLen
            }
            offset = packetEnd
        }
        return out.copyOf(dst)
    }
}
