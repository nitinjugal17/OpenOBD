package com.example.openobd.domain.transport

import java.util.Locale

enum class BleAdapterType(val shortLabel: String, val badge: String) {
    KONNWEI_BLE("Konnwei KW90x / KDIAG", "KONNWEI"),
    VGATE_VLINKER("Vgate iCar Pro / vLinker", "VGATE"),
    VEEPEAK_BLE("Veepeak OBDCheck BLE", "VEEPEAK"),
    OBDLINK_STN("OBDLink / STN11xx-22xx", "OBDLINK"),
    CARISTA_BLE("Carista OBD2 BLE", "CARISTA"),
    GENERIC_HM10_ELM("Generic ELM327 / HM-10 BLE", "ELM BLE"),
    USB_SERIAL_OTG("USB OTG Serial Cable", "USB OTG"),
    WIFI_TCP_ELM("Wi-Fi TCP Adapter", "WI-FI"),
    SLCAN_TKD01_CAN("TKD01 / SLCAN Passive CAN", "SLCAN"),
    SIMULATOR_DEMO("Virtual ELM327 Demo", "DEMO"),
}

data class AdapterSetupStep(
    val stepNumber: Int,
    val title: String,
    val detail: String,
    val commandHint: String? = null,
)

data class AdapterLibraryRef(
    val name: String,
    val role: String,
    val status: String, // "Bundled Offline" | "Optional External"
)

data class BleAdapterGuideProfile(
    val type: BleAdapterType,
    val displayName: String,
    val chipFamily: String,
    val serviceUuidHint: String,
    val writeCharHint: String,
    val notifyCharHint: String,
    val mtuGuidance: String,
    val osPairingRule: String,
    val supportsAtmaMonitor: Boolean,
    val recommendedInitCommands: List<String>,
    val sampleInitExpectation: String,
    val setupSteps: List<AdapterSetupStep>,
    val hardwareNeeded: List<String>,
    val librariesUsed: List<AdapterLibraryRef>,
    val quirksAndFixes: List<String>,
)

/**
 * Live runtime diagnostics exposed by [com.example.openobd.data.transport.BleObdTransport].
 */
data class BleLinkDiagnostics(
    val deviceName: String = "",
    val address: String = "",
    val serviceUuid: String = "—",
    val writeCharUuid: String = "—",
    val notifyCharUuid: String = "—",
    val writeMode: String = "—",
    val notifyMode: String = "—",
    val negotiatedMtuPayload: Int = 20,
    val mtuSkippedForStability: Boolean = false,
    val cccdEnabled: Boolean = false,
    val txBytes: Long = 0L,
    val rxBytes: Long = 0L,
    val lastError: String? = null,
)

/**
 * Model-aware BLE / USB / Wi-Fi / CAN setup guide catalog containing exact GATT profiles,
 * pairing rules, hardware requirements, bundled offline libraries, and troubleshooting fixes.
 */
object BleAdapterProfileCatalog {

    val COMMON_LIBRARIES: List<AdapterLibraryRef> = listOf(
        AdapterLibraryRef("BleObdTransport (Native Android GATT)", "FFF0 / FFE0 / Nordic UART, Mutex-serialized TX, status-133 cache refresh, clone write fallback", "Bundled Offline"),
        AdapterLibraryRef("UsbSerialDriver & UsbObdTransport", "Zero-dep UsbManager drivers for FTDI, CP210x, CH340/CH341, CH9102/CH343 CDC, PL2303/G, Auto-Baud", "Bundled Offline"),
        AdapterLibraryRef("Elm327ProtocolEngine & ObdPidRegistry", "ATZ/ATE0/ATL0/ATS0/ATSP0 handshake, ATDPN decoder, multi-ECU bitmasks, strict 0x41/0x7F validation", "Bundled Offline"),
        AdapterLibraryRef("ComprehensiveSensorCatalog", "SAE J1979 Mode 01 / 09 + ISO 14229 UDS 0x22 decoding with UNDECODED raw capture retention", "Bundled Offline"),
        AdapterLibraryRef("OBDb (940-Repo v3 Signalsets)", "Community vehicle-specific Mode 01/21/22 extended PID definitions with GitHub sync", "Bundled Offline"),
        AdapterLibraryRef("commaai/opendbc (92 DBC Files)", "Passive zero-TX CAN frame decoding (steering, wheel speed, radar, body, powertrain)", "Bundled Offline"),
        AdapterLibraryRef("Caruspex & HondaDiagnosticSuite", "Brand UDS ECU maps, recalls, service resets, 36K Honda/Acura codes & 29-bit VCAN rules", "Bundled Offline"),
        AdapterLibraryRef("CaringCaribou / python-can / SocketCAN", "Optional Kali/Linux laptop passive candump -L logging & slcan capture imported into OpenOBD AI", "Optional External"),
    )

    private val CORE_INIT = listOf("ATZ", "ATI", "ATE0", "ATL0", "ATS0", "ATSP0", "ATDPN", "ATDP", "ATRV", "0100")

    fun allProfiles(): List<BleAdapterGuideProfile> = BleAdapterType.entries.map { profileFor(it) }

    fun resolve(
        device: ObdDevice? = null,
        serviceUuid: String? = null,
        adapterVersion: String? = null,
    ): BleAdapterGuideProfile {
        if (device == null) return profileFor(BleAdapterType.KONNWEI_BLE)
        if (device.transportType == TransportType.SIMULATOR) return profileFor(BleAdapterType.SIMULATOR_DEMO)
        if (device.transportType == TransportType.USB) return profileFor(BleAdapterType.USB_SERIAL_OTG)
        if (device.transportType == TransportType.WIFI) return profileFor(BleAdapterType.WIFI_TCP_ELM)

        val hay = listOfNotNull(device.name, device.matchedSignature, adapterVersion)
            .joinToString(" ")
            .uppercase(Locale.US)
        val uuid = serviceUuid.orEmpty().lowercase(Locale.US)

        val type = when {
            listOf("KONNWEI", "KONWEI", "KW90", "KDIAG", "SRS201", "SK201").any { it in hay } ->
                BleAdapterType.KONNWEI_BLE
            listOf("OBDLINK", "STN11", "STN21", "STN22", "SCANT", "LX", "MX+").any { it in hay } ->
                BleAdapterType.OBDLINK_STN
            listOf("VGATE", "VLINKER", "V-LINK", "VLINK", "ICAR").any { it in hay } ->
                BleAdapterType.VGATE_VLINKER
            listOf("VEEPEAK", "OBDCHECK").any { it in hay } ->
                BleAdapterType.VEEPEAK_BLE
            "CARISTA" in hay ->
                BleAdapterType.CARISTA_BLE
            listOf("SLCAN", "TKD01", "CANABLE", "CANTACT").any { it in hay } ->
                BleAdapterType.SLCAN_TKD01_CAN
            "6e400001" in uuid ->
                BleAdapterType.OBDLINK_STN
            "fff0" in uuid ->
                BleAdapterType.KONNWEI_BLE
            else -> BleAdapterType.GENERIC_HM10_ELM
        }
        return profileFor(type)
    }

    fun profileFor(type: BleAdapterType): BleAdapterGuideProfile = when (type) {
        BleAdapterType.KONNWEI_BLE -> BleAdapterGuideProfile(
            type = type,
            displayName = "Konnwei KW901–KW906 / KDIAG / SK201",
            chipFamily = "Dual-mode BT / BLE UART bridge (ELM327 v1.5 / clone)",
            serviceUuidHint = "0000FFF0-0000-1000-8000-00805F9B34FB (fallback FFE0)",
            writeCharHint = "FFF2 / FFF1 (WRITE_TYPE_DEFAULT preferred to avoid UART overrun)",
            notifyCharHint = "FFF1 / FFF4 (CCCD 0x2902 NOTIFY)",
            mtuGuidance = "Keep default 20-byte ATT payload (OpenOBD skips requestMtu to prevent link drops)",
            osPairingRule = "BLE variant: DO NOT pair in Android Settings — scan & tap inside OpenOBD AI. Classic SPP variant (KW902/KW903 BT): pair with PIN 1234 or 0000.",
            supportsAtmaMonitor = false,
            recommendedInitCommands = CORE_INIT,
            sampleInitExpectation = "ATZ → ELM327 v1.5 | ATDPN → A6 (CAN 11/500) | 0100 → 4100BE1FA813 | ATRV → 12.6V / 14.1V",
            setupSteps = listOf(
                AdapterSetupStep(1, "Plug dongle firmly into J1962 OBD-II port", "Seat squarely under the dash. Red power LED should turn ON immediately (Pin 16 = 12V battery). Turn ignition to ON (KOEO) or start engine so ECU wakes up."),
                AdapterSetupStep(2, "Check Bluetooth & Location permissions", "Turn Android Bluetooth ON. On Android 12+, allow Nearby Devices (BLUETOOTH_SCAN & BLUETOOTH_CONNECT). On Android 11 or older, enable GPS/Location for BLE scan."),
                AdapterSetupStep(3, "Follow the correct pairing rule", "If labeled BLE / KW903-BLE / KDIAG: skip Android Settings pairing and scan right inside OpenOBD AI. If Classic BT only fails to appear, pair in Settings using PIN 1234 (or 0000)."),
                AdapterSetupStep(4, "Scan & tap adapter in Scanner tab", "Tap Scan, wait up to 10s for 'KONNWEI' / 'KW90x' / 'BLE-FFF0', and tap it. OpenOBD skips MTU negotiation and uses ATT ACK writes automatically."),
                AdapterSetupStep(5, "Run Live Protocol & Sensor Capture", "Open the Live Capture tab here and tap 'Run Live Capture'. Verify ATDPN, ATRV battery voltage, supported PIDs (0100/0120/0140), and raw hex → decoded values.", "ATZ → ATDPN → ATRV → 0100 → 010C"),
                AdapterSetupStep(6, "Verify sensor plausibility at idle", "Engine warm idle check: RPM ~650–950, Voltage 13.5–14.6V, Coolant 82–98°C, Speed 0 km/h, STFT/LTFT within ±10%."),
            ),
            hardwareNeeded = listOf(
                "Konnwei KW903 / KW905 / KW906 / KDIAG / SK201 OBD-II adapter (prefer PIC18F25K80 v1.5 hardware)",
                "Vehicle J1962 16-pin DLC port (12V Pin 16, Chassis GND Pin 4, Signal GND Pin 5)",
                "Android 7.0+ phone or tablet with Bluetooth 4.2/5.x",
                "Optional: Right-angle OBD-II extension splitter (prevents knee strikes on low dashes)",
                "Optional: Battery maintainer if scanning KOEO (ignition ON, engine OFF) > 15 min",
            ),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "Status 133 on reconnect: OpenOBD refreshes Android's hidden GATT cache & waits 350 ms before service discovery. If it persists, unplug dongle for 10 s and toggle Android BT OFF/ON.",
                "Dropped characters / desynced frames: Never send rapid overlapping commands; OpenOBD serializes every TX via Mutex with 60 ms spacing (280 ms after timeouts).",
                "ATMA Warning: Many Konnwei clones return BUFFER FULL or hang on ATMA. Use Live Protocol & Sensor Capture (safe Mode 01/09/UDS polling) instead of raw bus flood.",
                "Fake ELM327 v2.1 clones: Some omit ATS0/ATL0/ATDPN or pre-2008 ISO 9141-2/KWP2000 init. Check Live Capture report for NO DATA or '?' replies.",
            ),
        )

        BleAdapterType.VGATE_VLINKER -> BleAdapterGuideProfile(
            type = type,
            displayName = "Vgate iCar Pro BLE / vLinker MC+ / BM+ / FS",
            chipFamily = "Vgate / STN-class BLE 4.0+ (auto-sleep & extended AT)",
            serviceUuidHint = "000018F0-0000-1000-8000-00805F9B34FB or FFF0",
            writeCharHint = "2AF1 / FFF2 (WRITE / WRITE_NO_RESPONSE)",
            notifyCharHint = "2AF0 / FFF1 (CCCD 0x2902 NOTIFY)",
            mtuGuidance = "iCar Pro: safe 20B default; vLinker MC+/FS handles larger MTU cleanly (up to 185B)",
            osPairingRule = "iCar Pro BLE 4.0: DO NOT pair in Android Settings — connect in-app. vLinker MC+ BT3.0/Android: press the physical connect button briefly to pair if using SPP.",
            supportsAtmaMonitor = true,
            recommendedInitCommands = CORE_INIT + listOf("ATH1"),
            sampleInitExpectation = "ATI → ELM327 v2.2 / vLinker v2.3 | ATDPN → A6 | 0100 → 4100BE1FA813",
            setupSteps = listOf(
                AdapterSetupStep(1, "Insert Vgate adapter & wake it", "Plug into OBD-II port with ignition ON. Some iCar Pro models sleep after 30 min — unplug/replug or press the wake button if LEDs stay dark."),
                AdapterSetupStep(2, "Connect directly in OpenOBD AI", "Enable Bluetooth, keep Android Settings unpaired for BLE 4.0 models, then tap Scan in OpenOBD AI and pick IOS-Vlink / V-LINK / vLinker."),
                AdapterSetupStep(3, "Confirm GATT UUID & MTU", "In Live Capture, verify the discovered Service UUID (`18F0` or `FFF0`), CCCD Enabled = YES, and healthy TX/RX counters."),
                AdapterSetupStep(4, "Run Live Protocol & Sensor Capture", "Tap 'Run Live Capture' to audit ATDPN/ATDP, supported PID bitmasks, and raw-to-decoded accuracy across all Mode 01 sensors.", "ATZ → ATDPN → 0100 → 0120"),
                AdapterSetupStep(5, "Optional: Raw CAN Monitor (`ATH1` + `ATMA`)", "vLinker adapters handle real CAN sniffing far better than cheap clones. Still run Pro → Networks → Capture only while parked safely."),
            ),
            hardwareNeeded = listOf(
                "Vgate iCar Pro BLE 4.0 or vLinker MC+ / BM+ (BLE) / vLinker FS (USB recommended for high-speed UDS)",
                "Vehicle J1962 16-pin DLC port",
                "Android 7.0+ phone or tablet",
            ),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "Two advertised names: 'IOS-Vlink' (BLE) and 'Android-Vlink' (Classic BT). Pick 'IOS-Vlink' for BLE direct mode or pair 'Android-Vlink' (PIN 1234) for Classic SPP.",
                "Auto-sleep after 30 min idle: Re-seat the dongle or cycle ignition if discovery misses it.",
                "29-bit Honda/heavy-duty CAN: vLinker handles ATSP7 / ATCP / ATCRA extended headers reliably.",
            ),
        )

        BleAdapterType.VEEPEAK_BLE -> BleAdapterGuideProfile(
            type = type,
            displayName = "Veepeak OBDCheck BLE / BLE+",
            chipFamily = "Standard BLE UART (FFF0/FFE0 ELM327 v1.4/v2.1 compatible)",
            serviceUuidHint = "0000FFF0-0000-1000-8000-00805F9B34FB",
            writeCharHint = "FFF2 (WRITE)",
            notifyCharHint = "FFF1 (NOTIFY)",
            mtuGuidance = "Keep default 20-byte ATT payload (MTU request skipped automatically for stability)",
            osPairingRule = "DO NOT pair Veepeak OBDCheck BLE in Android Settings! OpenOBD connects directly over BLE GATT.",
            supportsAtmaMonitor = false,
            recommendedInitCommands = CORE_INIT,
            sampleInitExpectation = "ATZ → ELM327 v1.4/v2.1 | ATDPN → A6 | ATRV → 12.6V",
            setupSteps = listOf(
                AdapterSetupStep(1, "Unpair from Android Settings if previously paired", "If Android Settings shows 'VEEPEAK' as Paired, tap Forget first so Android doesn't steal the GATT link."),
                AdapterSetupStep(2, "Plug into DLC & turn ignition ON", "Wait for the blue LED on the Veepeak dongle to start blinking."),
                AdapterSetupStep(3, "Scan inside OpenOBD AI", "Tap Scan on the Scanner tab and select 'VEEPEAK'."),
                AdapterSetupStep(4, "Run Live Protocol & Sensor Capture", "Verify ATDPN protocol, ATRV voltage, supported PID bitmasks, and side-by-side raw hex decoding.", "ATZ → ATDPN → 0100"),
            ),
            hardwareNeeded = listOf(
                "Veepeak OBDCheck BLE or BLE+ dongle",
                "Vehicle J1962 16-pin DLC port",
                "Android 7.0+ phone or tablet",
            ),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "BLE+ vs BLE: Neither needs OS Bluetooth pairing. Always connect from inside OpenOBD AI.",
                "Multi-frame VIN/Mode 09 replies: Veepeak handles ISO-TP multi-frame cleanly, though ATZ takes ~1.2 s — OpenOBD already waits up to 3 s.",
            ),
        )

        BleAdapterType.OBDLINK_STN -> BleAdapterGuideProfile(
            type = type,
            displayName = "OBDLink CX / MX+ / LX / EX (STN11xx/STN22xx)",
            chipFamily = "OBD Solutions STN-class processor (Nordic UART / SPP / USB)",
            serviceUuidHint = "6E400001-B5A3-F393-E0A9-E50E24DCCA9E (CX BLE) or SPP (MX+/LX)",
            writeCharHint = "6E400002 (Nordic UART RX)",
            notifyCharHint = "6E400003 (Nordic UART TX NOTIFY)",
            mtuGuidance = "Supports high MTU negotiation (up to 185B) for fast multi-ECU & UDS polling",
            osPairingRule = "OBDLink CX (BLE): connect directly in OpenOBD AI. MX+/LX (Classic BT): press Pair button on dongle, then pair in Android Settings.",
            supportsAtmaMonitor = true,
            recommendedInitCommands = CORE_INIT + listOf("STI", "STDI"),
            sampleInitExpectation = "ATZ → ELM327 v1.4b | STI → STN2255 / STN1170 | ATDPN → A6",
            setupSteps = listOf(
                AdapterSetupStep(1, "Plug in & verify green/blue LED", "For MX+/LX press the recessed connect button to enter pairing mode. CX broadcasts BLE automatically."),
                AdapterSetupStep(2, "Connect via Scanner tab", "Select OBDLink CX directly over BLE (Nordic UART) or MX+/LX after OS pairing. EX/SX use the USB OTG card."),
                AdapterSetupStep(3, "Check negotiated MTU & firmware", "Live Capture shows exact Nordic UART UUIDs, negotiated MTU, and optional `STI` STN firmware ID.", "STI → ATDPN → 0100"),
                AdapterSetupStep(4, "Run Live Capture & full UDS/OBDb checks", "STN chips handle MS-CAN/SW-CAN switching, long ISO-TP UDS frames, and fast 10–30 Hz polling without clone hangs."),
            ),
            hardwareNeeded = listOf(
                "OBDLink CX (BLE), MX+ / LX (BT), or SX / EX (USB OTG)",
                "Vehicle J1962 16-pin DLC port",
                "Android 7.0+ phone/tablet (+ USB-C OTG adapter for EX/SX)",
            ),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "Fastest & cleanest ATMA / STMA monitor support of all wireless ELM-compatible adapters.",
                "BatterySaver sleep works automatically — if asleep, cycle ignition or press the dongle button.",
            ),
        )

        BleAdapterType.CARISTA_BLE -> BleAdapterGuideProfile(
            type = type,
            displayName = "Carista OBD2 BLE",
            chipFamily = "BLE GATT serial (ELM327 compatible)",
            serviceUuidHint = "0000FFF0 / E7810A71 (auto-resolved by BleObdTransport)",
            writeCharHint = "Auto-matched WRITE / WRITE_NO_RESPONSE",
            notifyCharHint = "Auto-matched NOTIFY (CCCD 0x2902)",
            mtuGuidance = "Default 20-byte ATT payload recommended unless firmware negotiates higher cleanly",
            osPairingRule = "DO NOT pair in Android Settings — scan & connect directly inside OpenOBD AI.",
            supportsAtmaMonitor = false,
            recommendedInitCommands = CORE_INIT,
            sampleInitExpectation = "ATZ → ELM327 v1.5 | ATDPN → A6 | ATRV → 12.6V",
            setupSteps = listOf(
                AdapterSetupStep(1, "Plug in Carista with ignition ON", "Confirm Carista LED lights up and close the official Carista app so it doesn't hold the GATT lock."),
                AdapterSetupStep(2, "Scan inside OpenOBD AI", "Tap Scan and choose 'CARISTA' from the BLE discovery list."),
                AdapterSetupStep(3, "Run Live Protocol & Sensor Capture", "Verify protocol auto-detection, live voltage, and raw hex sensor decoding.", "ATZ → ATDPN → 0100"),
            ),
            hardwareNeeded = listOf("Carista OBD2 Bluetooth LE adapter", "Vehicle J1962 16-pin DLC port", "Android 7.0+ phone or tablet"),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf("Force-stop the Carista app before connecting here; Android allows only 1 BLE GATT client at a time."),
        )

        BleAdapterType.GENERIC_HM10_ELM -> BleAdapterGuideProfile(
            type = type,
            displayName = "Generic ELM327 v1.5 / v2.1 BLE (HM-10 / FFE0)",
            chipFamily = "CC2541 / HM-10 / HMSoft / generic FFE0 or FFF0 clone",
            serviceUuidHint = "0000FFE0-0000-1000-8000-00805F9B34FB (or FFF0 / custom)",
            writeCharHint = "FFE1 (shared WRITE + NOTIFY characteristic) or FFF2",
            notifyCharHint = "FFE1 (CCCD 0x2902 NOTIFY)",
            mtuGuidance = "Strict 20-byte ATT payload (MTU request skipped automatically for clone stability)",
            osPairingRule = "DO NOT pair HM-10/BLE clones in Android Settings. For blue mini Classic BT ELM327 dongles, pair using PIN 1234 or 0000.",
            supportsAtmaMonitor = false,
            recommendedInitCommands = CORE_INIT,
            sampleInitExpectation = "ATZ → ELM327 v1.5 (beware fake v2.1 missing KWP/J1850 support)",
            setupSteps = listOf(
                AdapterSetupStep(1, "Identify your dongle chip type", "Plug in with ignition ON. OpenOBD matches `FFE0`, `FFF0`, `6E400001`, `18F0`, or `E7810A71` automatically even if the advertised name is blank."),
                AdapterSetupStep(2, "Connect & inspect GATT Diagnostics", "Tap Scan → select the adapter → check Live Capture's GATT card to confirm Service UUID, Write/Notify UUID, and CCCD = YES."),
                AdapterSetupStep(3, "Run Live Protocol & Sensor Capture", "Check which AT/Mode 01 commands actually return `41xx` vs `NO DATA` or `?` so you spot fake v2.1 clone gaps immediately.", "ATZ → ATI → ATDPN → 0100"),
                AdapterSetupStep(4, "If 0100 returns UNABLE TO CONNECT", "Verify ignition is ON (not ACC), check J1962 Fuse (often shared with cigarette lighter), or force protocol (`ATSP6` CAN 11/500, `ATSP3` ISO 9141-2, `ATSP5` KWP fast)."),
            ),
            hardwareNeeded = listOf(
                "Generic ELM327 BLE (prefer PIC18F25K80 v1.5; avoid unbranded v2.1 for older ISO 9141-2/KWP cars)",
                "Vehicle J1962 16-pin DLC port",
                "Android 7.0+ device with Bluetooth LE",
            ),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "HM-10 single-characteristic FFE1: BleObdTransport supports shared TX/RX UUIDs when distinct pairs aren't present.",
                "Some clones reject CCCD 0x2902 writes yet still stream notifications; OpenOBD proceeds to ATZ probing automatically.",
                "Avoid raw ATMA flooding on clones — use Live Capture's polled Mode 01/09 audit.",
            ),
        )

        BleAdapterType.USB_SERIAL_OTG -> BleAdapterGuideProfile(
            type = type,
            displayName = "USB OTG Serial ELM327 Cable",
            chipFamily = "FTDI FT232/FT231 · CP210x · CH340/CH341 · CH9102/CH343 CDC · PL2303/G · STM32 VCP",
            serviceUuidHint = "Android UsbManager Bulk IN/OUT (no BT pairing needed)",
            writeCharHint = "USB Bulk-OUT endpoint",
            notifyCharHint = "USB Bulk-IN endpoint (FTDI 2-byte status headers stripped automatically)",
            mtuGuidance = "64B full-speed / 512B high-speed USB packets · Auto-Baud 38400→500000",
            osPairingRule = "No Bluetooth pairing! Plug OTG cable in, tap Allow on the Android USB permission dialog (explicit FLAG_MUTABLE PendingIntent).",
            supportsAtmaMonitor = true,
            recommendedInitCommands = CORE_INIT,
            sampleInitExpectation = "ATZ → ELM327 / STN1110 | Negotiated baud shown in toast (typically 38400 or 115200)",
            setupSteps = listOf(
                AdapterSetupStep(1, "Connect USB-C / Micro-USB OTG adapter", "Use a true **data-capable** OTG cable (charge-only cables never enumerate USB serial chips)."),
                AdapterSetupStep(2, "Check Scanner → USB Cable (OTG)", "OpenOBD auto-detects FTDI, CP210x, CH340/CH341, CH9102/CH343, PL2303/G, and CDC-ACM even if Bluetooth is OFF."),
                AdapterSetupStep(3, "Leave Baud on Auto & approve USB prompt", "Auto probes 38400 → 115200 → 9600 → 57600 → 230400 → 500000 via ATI (+ ATZ fallback). Pin baud manually only if needed."),
                AdapterSetupStep(4, "Run Live Protocol & Sensor Capture", "Verify ATDPN, ATRV, supported PIDs, and zero dropped bytes at full wired speed.", "ATZ → ATDPN → 0100 → 010C"),
            ),
            hardwareNeeded = listOf(
                "USB ELM327 / OBDLink SX or EX / vLinker FS USB / KKL cable",
                "Data-capable USB-C (or Micro-USB) OTG adapter with good strain relief",
                "Android device with android.hardware.usb.host (confirmed supported on Lenovo TB351FU / HA1Z4ZWP)",
            ),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "Zero external Maven deps — OpenOBD drives FTDI/CP210x/CH34x/PL2303/CDC directly via Android UsbManager.",
                "If device never appears in Scanner: verify OTG adapter supports data (test with a flash drive) and that USB host is awake.",
                "If chip opens but ELM327 doesn't reply: check ignition ON, Pin-16 12V fuse, or pin baud to 38400 / 115200 / 9600.",
            ),
        )

        BleAdapterType.WIFI_TCP_ELM -> BleAdapterGuideProfile(
            type = type,
            displayName = "Wi-Fi TCP ELM327 Adapter",
            chipFamily = "ESP8266 / Wi-Fi UART-to-TCP bridge (default 192.168.0.10:35000)",
            serviceUuidHint = "TCP Socket (no BLE GATT)",
            writeCharHint = "TCP OutputStream (tcpNoDelay = true)",
            notifyCharHint = "TCP InputStream",
            mtuGuidance = "Standard TCP stream (1460B MSS)",
            osPairingRule = "Join the adapter's own Wi-Fi hotspot (e.g. WiFi_OBDII) in Android Wi-Fi settings, then tap Connect in Scanner → Wi-Fi Adapter.",
            supportsAtmaMonitor = false,
            recommendedInitCommands = CORE_INIT,
            sampleInitExpectation = "ATZ → ELM327 v1.5 | TCP 192.168.0.10:35000 (alternate clones use 192.168.1.123:23)",
            setupSteps = listOf(
                AdapterSetupStep(1, "Connect to adapter Wi-Fi hotspot", "Keep 'Stay connected' if Android warns 'No internet access' (mobile data stays available on some phones)."),
                AdapterSetupStep(2, "Enter IP & Port", "Default is 192.168.0.10:35000. Check dongle sticker if ECONNREFUSED or EHOSTUNREACH appears."),
                AdapterSetupStep(3, "Tap Connect & run Live Capture", "Verify ATDPN, ATRV, and Mode 01 sensor decoding."),
            ),
            hardwareNeeded = listOf("Wi-Fi ELM327 OBD-II dongle", "Vehicle J1962 16-pin DLC port", "Android device with Wi-Fi"),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "EHOSTUNREACH / ENETUNREACH means your phone/tablet is still on home/cellular Wi-Fi, not the adapter's hotspot.",
                "Some Wi-Fi adapters drop if Android auto-switches to a known internet Wi-Fi; disable auto-switch while diagnosing.",
            ),
        )

        BleAdapterType.SLCAN_TKD01_CAN -> BleAdapterGuideProfile(
            type = type,
            displayName = "Reflashed TKD01 / CANable / SLCAN (Zero-TX Passive CAN)",
            chipFamily = "STM32 / CDC-ACM / USB-CAN running slcan or SocketCAN firmware",
            serviceUuidHint = "USB CDC-ACM (0483:5740 / 16D0:117E / AD50:60C4) or Kali candump",
            writeCharHint = "SLCAN setup only (O1 = listen-only, ZERO bus TX!)",
            notifyCharHint = "t/T passive CAN frame stream (parsed by SlcanAndCandumpParser)",
            mtuGuidance = "500 kbps CAN stream — best captured via USB/PC SocketCAN and decoded offline with opendbc",
            osPairingRule = "Passive listen-only hardware! Use `S6` (500 kbps) + `O1` (listen-only, never ACK/TX on vehicle CAN!).",
            supportsAtmaMonitor = true,
            recommendedInitCommands = listOf("C", "S6", "O1", "L"),
            sampleInitExpectation = "candump -L can0 → (1700000000.123) can0 17C#0003200000000000 → decoded via opendbc",
            setupSteps = listOf(
                AdapterSetupStep(1, "Flash/confirm listen-only SLCAN firmware", "For TKD01 / CANable / CANtact, verify `S6` (500 kbps) and `O1` (open listen-only) so zero frames are injected onto critical steering/ABS/radar CAN buses."),
                AdapterSetupStep(2, "Wire CAN-H (Pin 6) & CAN-L (Pin 14) + GND (Pin 5)", "Verify 60Ω bus resistance with ignition OFF before connecting. Never connect 12V to CAN pins."),
                AdapterSetupStep(3, "Capture with Kali/Linux candump OR USB CDC", "Run `candump -L can0 > drive.log` (or copy SLCAN output). Import into OpenOBD AI via Pro → Networks → Import candump/SLCAN.", "S6 → O1 / candump -L can0"),
                AdapterSetupStep(4, "Attach matching opendbc DBC", "Select Honda/Hyundai/Toyota/etc. DBC (92 bundled offline) to decode steering angle, wheel speed, radar, and body bus traffic without diagnostic TX."),
            ),
            hardwareNeeded = listOf(
                "Reflashed TKD01 / CANable 2.0 / CANtact / USBtin / SocketCAN interface",
                "J1962 breakout cable (Pin 6 CAN-H, Pin 14 CAN-L, Pin 5 GND)",
                "Optional: Kali Linux / Raspberry Pi for `candump` + `caringcaribou` read-only UDS scans",
            ),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf(
                "Never use active write mode (`O`) on a live moving car's ADAS/chassis bus — always use `O1` listen-only.",
                "Maruti Suzuki / Mahindra / Tata: OpenDBC ships limited/no stock DBCs for several India-only trims; import a custom `.dbc` via opendbc browser or scan standard UDS (`0x7E0`, `0x760`, `0x720`, `0x7A0`).",
            ),
        )

        BleAdapterType.SIMULATOR_DEMO -> BleAdapterGuideProfile(
            type = type,
            displayName = "Virtual ELM327 Simulator (Offline Demo)",
            chipFamily = "In-app SimulatedElm327Transport (8 fault scenarios)",
            serviceUuidHint = "Local memory Flow (zero RF/USB traffic)",
            writeCharHint = "Simulated AT/Mode 01/03/04/07/09/0A/UDS handler",
            notifyCharHint = "Simulated ELM327 v1.5 > responses",
            mtuGuidance = "Unlimited (in-memory)",
            osPairingRule = "No pairing or hardware needed. Automatically turned OFF when any real BLE, SPP, Wi-Fi, or USB adapter connects.",
            supportsAtmaMonitor = true,
            recommendedInitCommands = CORE_INIT,
            sampleInitExpectation = "ATZ → ELM327 v1.5 | ATDPN → A6 (ISO 15765-4 CAN 11/500) | 0100 → 4100BE1FA813",
            setupSteps = listOf(
                AdapterSetupStep(1, "Start Demo Mode from Scanner", "Expand 'No adapter? Try Demo Mode', choose any scenario (e.g. Healthy Idle, Lean/Vacuum Leak, Weak Alternator, Diesel DPF Soot), and tap Start Demo."),
                AdapterSetupStep(2, "Run Live Protocol & Sensor Capture", "Test the full protocol analyzer, raw-hex-to-value table, and cross-decoder verification before plugging into a real vehicle."),
                AdapterSetupStep(3, "Switch to your real adapter anytime", "Connecting any real BLE/SPP/USB/Wi-Fi adapter automatically turns Demo Mode off and clears simulated telemetry."),
            ),
            hardwareNeeded = listOf("None required — runs 100% offline on any Android 7.0+ phone or tablet"),
            librariesUsed = COMMON_LIBRARIES,
            quirksAndFixes = listOf("Demo data is clearly tagged SIMULATOR MODE across every screen and report so it is never confused with a live car."),
        )
    }
}
