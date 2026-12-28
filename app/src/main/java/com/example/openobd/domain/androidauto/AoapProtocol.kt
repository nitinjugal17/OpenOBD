package com.example.openobd.domain.androidauto

/**
 * Android Open Accessory Protocol (AOAP) constants and identification descriptors
 * used to switch an attached Android phone into Android Auto accessory mode over USB Host.
 *
 * Protocol constants follow the public Android Open Accessory specification and
 * `opencardev/aasdk` AOAPDevice reference.
 */
object AoapProtocol {
    const val GOOGLE_VENDOR_ID = 0x18D1
    const val PID_ACCESSORY = 0x2D00
    const val PID_ACCESSORY_ADB = 0x2D01
    const val PID_ACCESSORY_AUDIO = 0x2D04
    const val PID_ACCESSORY_AUDIO_ADB = 0x2D05

    val AOAP_ACCESSORY_PIDS: Set<Int> = setOf(
        PID_ACCESSORY,
        PID_ACCESSORY_ADB,
        PID_ACCESSORY_AUDIO,
        PID_ACCESSORY_AUDIO_ADB,
    )

    // USB control transfer request codes & types (AOAP 1.0 / 2.0)
    const val REQ_GET_PROTOCOL = 51
    const val REQ_SEND_STRING = 52
    const val REQ_START = 53
    const val CONTROL_TYPE_VENDOR_IN = 0xC0
    const val CONTROL_TYPE_VENDOR_OUT = 0x40

    // SEND_STRING descriptor indices (0..5)
    const val STR_MANUFACTURER = 0
    const val STR_MODEL = 1
    const val STR_DESCRIPTION = 2
    const val STR_VERSION = 3
    const val STR_URI = 4
    const val STR_SERIAL = 5

    // Identification strings that trigger Android Auto (Gearhead) on the phone
    const val AA_MANUFACTURER = "Android"
    const val AA_MODEL = "Android Auto"
    const val AA_DESCRIPTION = "Android Auto"
    const val AA_VERSION = "2.0.1"
    const val AA_URI = "https://www.android.com/auto"
    const val AA_SERIAL = "OPENOBD-HU-0001"

    val ANDROID_AUTO_STRINGS: List<Pair<Int, String>> = listOf(
        STR_MANUFACTURER to AA_MANUFACTURER,
        STR_MODEL to AA_MODEL,
        STR_DESCRIPTION to AA_DESCRIPTION,
        STR_VERSION to AA_VERSION,
        STR_URI to AA_URI,
        STR_SERIAL to AA_SERIAL,
    )

    // Common USB Vendor IDs for Android phones (used as a non-exclusive discovery hint)
    val KNOWN_PHONE_VENDOR_IDS: Set<Int> = setOf(
        GOOGLE_VENDOR_ID, // Google / Pixel / AOAP
        0x04E8, // Samsung
        0x22B8, // Motorola
        0x2A70, // OnePlus
        0x2717, // Xiaomi
        0x22D9, // OPPO / Realme
        0x2D95, // vivo
        0x19D2, // ZTE
        0x0FCE, // Sony
        0x12D1, // Huawei
        0x0B05, // ASUS
        0x17EF, // Lenovo
        0x2E04, // Nothing
    )

    /** USB classes that belong to OBD adapters, BT dongles, cameras, hubs or storage (not phones). */
    private val EXCLUDED_DEVICE_CLASSES = setOf(0x02, 0x03, 0x08, 0x09, 0x0E, 0xE0)

    fun isAoapDevice(vendorId: Int, productId: Int): Boolean =
        vendorId == GOOGLE_VENDOR_ID && productId in AOAP_ACCESSORY_PIDS

    fun isPhoneCandidate(
        vendorId: Int,
        productId: Int,
        deviceClass: Int,
        interfaceClasses: List<Int>,
    ): Boolean {
        if (isAoapDevice(vendorId, productId)) return true
        // Exclude hubs, pure HID, mass storage, pure CDC serial, pure UVC cameras, pure BT HCI
        if (deviceClass in EXCLUDED_DEVICE_CLASSES && vendorId !in KNOWN_PHONE_VENDOR_IDS) return false
        if (interfaceClasses.isNotEmpty() && interfaceClasses.all { it == 0x0E || it == 0xE0 || it == 0x08 || it == 0x09 }) {
            return false
        }
        // Known phone vendor or MTP/PTP/ADB vendor-specific composite phone interface
        return vendorId in KNOWN_PHONE_VENDOR_IDS ||
            interfaceClasses.any { it == 0xFF || it == 0x06 }
    }

    /** Parses the 2-byte little-endian AOAP protocol version returned by `REQ_GET_PROTOCOL`. */
    fun parseProtocolVersion(response: ByteArray): Int {
        if (response.size < 2) return 0
        return (response[0].toInt() and 0xFF) or ((response[1].toInt() and 0xFF) shl 8)
    }

    /** Encodes a null-terminated UTF-8 string payload for `REQ_SEND_STRING`. */
    fun encodeDescriptorString(value: String): ByteArray {
        val utf8 = value.toByteArray(Charsets.UTF_8)
        return utf8 + byteArrayOf(0)
    }
}
