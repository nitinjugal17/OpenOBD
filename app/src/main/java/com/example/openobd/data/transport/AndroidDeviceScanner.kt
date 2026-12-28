package com.example.openobd.data.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.openobd.domain.transport.DeviceScanner
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdSignatures
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.domain.transport.UsbElmCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Simultaneously discovers BLE peripherals, bonded + active Bluetooth Classic devices,
 * configurable Wi-Fi OBD endpoints, and the built-in virtual ELM327 simulator.
 */
class AndroidDeviceScanner(
    private val context: Context,
) : DeviceScanner {

    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
    val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    val usbManager: UsbManager? = context.getSystemService(UsbManager::class.java)
    val isUsbHostSupported: Boolean = context.packageManager?.hasSystemFeature(PackageManager.FEATURE_USB_HOST) == true

    private var onUsbDeviceDetachedListener: ((String) -> Unit)? = null
    private var usbReceiverRegistered = false

    fun setOnUsbDeviceDetachedListener(listener: ((String) -> Unit)?) {
        onUsbDeviceDetachedListener = listener
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    refreshUsbDevices()
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val detached: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    refreshUsbDevices()
                    if (detached != null) {
                        onUsbDeviceDetachedListener?.invoke(detached.deviceName)
                    }
                }
            }
        }
    }

    private fun registerUsbReceiver() {
        if (usbReceiverRegistered) return
        runCatching {
            val filter = IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(usbReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(usbReceiver, filter)
            }
            usbReceiverRegistered = true
        }
    }

    private val _devices = MutableStateFlow<List<ObdDevice>>(emptyList())
    override val devices: StateFlow<List<ObdDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    override val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _discoveryFailed = MutableStateFlow(false)
    override val discoveryFailed: StateFlow<Boolean> = _discoveryFailed.asStateFlow()

    init {
        registerUsbReceiver()
        refreshUsbDevices()
    }

    private var classicReceiverRegistered = false
    private var bleScanActive = false
    private var classicDiscoveryActive = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bleTimeoutRunnable = Runnable {
        if (bleScanActive) {
            val foundAny = _devices.value.any { it.transportType != TransportType.SIMULATOR }
            stopScan()
            if (!foundAny) {
                _discoveryFailed.value = true
                _statusMessage.value = "Discovery timed out — no OBD-II adapters found nearby. Confirm adapter is plugged into DLC (ignition ON), within range, or connect via Wi-Fi TCP."
            }
        }
    }

    private val leCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val btDevice = result.device ?: return
            val uuids = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid.toString() }
            val rawName = result.scanRecord?.deviceName
                ?.takeIf { it.isNotBlank() }
                ?: runCatching { btDevice.name }.getOrNull()?.takeIf { it.isNotBlank() }
            val matched = ObdSignatures.matchAdapter(rawName, uuids)
            val displayName = rawName
                ?: if (matched != null) "BLE OBD Adapter ($matched)" else "BLE Serial Device"
            val isBonded = runCatching { btDevice.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
            upsertDevice(
                ObdDevice(
                    id = "ble:${btDevice.address}",
                    name = displayName,
                    address = btDevice.address,
                    transportType = TransportType.BLE,
                    rssi = result.rssi,
                    matchedSignature = matched,
                    isBonded = isBonded,
                )
            )
        }

        override fun onScanFailed(errorCode: Int) {
            if (errorCode == ScanCallback.SCAN_FAILED_ALREADY_STARTED) {
                bleScanActive = true
                return
            }
            bleScanActive = false
            _isScanning.value = classicDiscoveryActive
            if (!classicDiscoveryActive) _discoveryFailed.value = true
            _statusMessage.value = com.example.openobd.domain.transport.VehicleLinkStatusResolver.describeBleScanError(errorCode)
        }
    }

    private val classicReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val btDevice: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    btDevice ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .takeIf { it != Short.MIN_VALUE }?.toInt()
                    val name = runCatching { btDevice.name }.getOrNull() ?: "Classic BT Serial"
                    upsertDevice(
                        ObdDevice(
                            id = "spp:${btDevice.address}",
                            name = name,
                            address = btDevice.address,
                            transportType = TransportType.SPP,
                            rssi = rssi,
                            matchedSignature = ObdSignatures.match(name),
                            isBonded = runCatching { btDevice.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false),
                        )
                    )
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    classicDiscoveryActive = false
                    if (!bleScanActive) {
                        _isScanning.value = false
                        if (_devices.value.none { it.transportType != TransportType.SIMULATOR } && _statusMessage.value == null) {
                            _discoveryFailed.value = true
                            _statusMessage.value = "No Bluetooth adapters found. Check adapter power/pairing, ignition ON, or connect via Wi-Fi TCP."
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun startScan() {
        _statusMessage.value = null
        _discoveryFailed.value = false
        val usbFound = refreshUsbDevices()
        val adapter = bluetoothAdapter
        if (adapter == null) {
            if (usbFound.isEmpty()) {
                _discoveryFailed.value = true
                _statusMessage.value = "Bluetooth radio unavailable. Plug in a USB OTG adapter or use Wi-Fi TCP."
            } else {
                _statusMessage.value = "Bluetooth unavailable — showing ${usbFound.size} USB adapter(s)."
            }
            _isScanning.value = false
            return
        }
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            if (usbFound.isEmpty()) {
                _discoveryFailed.value = true
                _statusMessage.value = "Bluetooth is off or permission denied. Enable Bluetooth & Nearby Devices permission, plug in a USB OTG adapter, or use Wi-Fi TCP."
            } else {
                _statusMessage.value = "Bluetooth unavailable — showing ${usbFound.size} USB adapter(s)."
            }
            _isScanning.value = false
            return
        }

        _isScanning.value = true

        // Warn on Android 11 and below when Location toggle is off (BLE scans return 0 results silently).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isLocationEnabled()) {
            _statusMessage.value = "Turn on Location Services (required by Android 11 and older for Bluetooth scanning)."
        }

        // 1. Query bonded Bluetooth Classic devices first
        runCatching {
            adapter.bondedDevices.orEmpty().forEach { btDevice ->
                val name = runCatching { btDevice.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Paired BT Device"
                val uuids = runCatching { btDevice.uuids?.map { it.uuid.toString() }.orEmpty() }.getOrDefault(emptyList())
                upsertDevice(
                    ObdDevice(
                        id = "spp:${btDevice.address}",
                        name = name,
                        address = btDevice.address,
                        transportType = TransportType.SPP,
                        matchedSignature = ObdSignatures.matchAdapter(name, uuids),
                        isBonded = true,
                    )
                )
            }
        }.onFailure {
            _discoveryFailed.value = true
            _statusMessage.value = "Bluetooth permission required to read paired adapters. Grant Nearby Devices / Location permission and retry."
        }

        // 2. Start Bluetooth Classic active discovery (cancel stale discovery before registering receiver)
        runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            if (!classicReceiverRegistered) {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_FOUND)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(classicReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    context.registerReceiver(classicReceiver, filter)
                }
                classicReceiverRegistered = true
            }
            classicDiscoveryActive = adapter.startDiscovery()
        }

        // 3. Start BLE scan (use BALANCED mode so dual-mode BT radios don't drop Classic discovery packets / GATT status=133).
        runCatching {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .build()
            val leScanner = adapter.bluetoothLeScanner
            if (leScanner != null) {
                leScanner.startScan(null, settings, leCallback)
                bleScanActive = true
                mainHandler.removeCallbacks(bleTimeoutRunnable)
                mainHandler.postDelayed(bleTimeoutRunnable, BLE_SCAN_TIMEOUT_MS)
            }
        }.onFailure {
            bleScanActive = false
            if (!classicDiscoveryActive) _discoveryFailed.value = true
            _statusMessage.value = "BLE scanner unavailable; scanning Classic BT / Wi-Fi only."
        }

        // 4. Never leave the scan spinner stuck when neither Classic BT nor BLE started.
        if (!classicDiscoveryActive && !bleScanActive) {
            _isScanning.value = false
            if (usbFound.isEmpty()) {
                _discoveryFailed.value = true
                if (_statusMessage.value == null) {
                    _statusMessage.value = "Could not start Bluetooth discovery. Check permissions, Bluetooth state, plug in a USB OTG adapter, or use Wi-Fi TCP."
                }
            } else {
                _statusMessage.value = "Showing ${usbFound.size} USB adapter(s)."
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun stopScan() {
        mainHandler.removeCallbacks(bleTimeoutRunnable)
        _isScanning.value = false
        bleScanActive = false
        classicDiscoveryActive = false
        if (classicReceiverRegistered) {
            runCatching { context.unregisterReceiver(classicReceiver) }
            classicReceiverRegistered = false
        }
        val adapter = bluetoothAdapter ?: return
        runCatching { adapter.bluetoothLeScanner?.stopScan(leCallback) }
        runCatching { if (adapter.isDiscovering) adapter.cancelDiscovery() }
    }

    private fun isLocationEnabled(): Boolean {
        val lm = context.getSystemService(LocationManager::class.java) ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { lm.isLocationEnabled }.getOrDefault(true)
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(true)
        }
    }

    companion object {
        private const val BLE_SCAN_TIMEOUT_MS = 15_000L
    }

    override fun addWifiEndpoint(host: String, port: Int): ObdDevice {
        val cleanHost = host.trim().ifEmpty { WifiObdTransport.DEFAULT_HOST }
        val cleanPort = port.takeIf { it in 1..65535 } ?: WifiObdTransport.DEFAULT_PORT
        val dev = ObdDevice(
            id = "wifi:$cleanHost:$cleanPort",
            name = "Wi-Fi OBD-II ($cleanHost)",
            address = "$cleanHost:$cleanPort",
            transportType = TransportType.WIFI,
            matchedSignature = "ELM327",
        )
        upsertDevice(dev)
        return dev
    }

    override fun refreshUsbDevices(): List<ObdDevice> {
        val manager = usbManager ?: return emptyList()
        val found = mutableListOf<ObdDevice>()
        val rawMap = runCatching { manager.deviceList }.getOrDefault(emptyMap())
        for (usbDev in rawMap.values) {
            val ifClasses = (0 until usbDev.interfaceCount).map { usbDev.getInterface(it).interfaceClass }
            val profile = UsbElmCatalog.identify(
                vendorId = usbDev.vendorId,
                productId = usbDev.productId,
                deviceClass = usbDev.deviceClass,
                interfaceClasses = ifClasses,
                productName = runCatching { usbDev.productName }.getOrNull(),
                manufacturerName = runCatching { usbDev.manufacturerName }.getOrNull(),
            ) ?: continue

            val obd = ObdDevice(
                id = "usb:${usbDev.deviceName}",
                name = UsbElmCatalog.formatDisplayName(
                    productName = runCatching { usbDev.productName }.getOrNull(),
                    manufacturerName = runCatching { usbDev.manufacturerName }.getOrNull(),
                    profile = profile,
                ),
                address = "USB ${profile.vidPidHex}",
                transportType = TransportType.USB,
                matchedSignature = profile.suggestedSignature,
                isBonded = runCatching { manager.hasPermission(usbDev) }.getOrDefault(false),
                usbChipset = profile.chipName,
                usbVendorId = usbDev.vendorId,
                usbProductId = usbDev.productId,
            )
            found.add(obd)
        }

        // Remove unplugged USB entries and upsert currently attached ones
        val activeIds = found.map { it.id }.toSet()
        _devices.update { current ->
            val kept = current.filterNot { it.transportType == TransportType.USB && it.id !in activeIds }
            val withoutUpdated = kept.filterNot { it.id in activeIds }
            (withoutUpdated + found).sortedWith(
                compareByDescending<ObdDevice> { it.transportType == TransportType.USB }
                    .thenByDescending { it.isKnownObdSignature }
                    .thenByDescending { it.isBonded }
                    .thenByDescending { it.rssi ?: -200 }
                    .thenBy { it.name.lowercase(java.util.Locale.US) }
            )
        }
        if (found.isNotEmpty()) {
            _discoveryFailed.value = false
        }
        return found
    }

    fun findUsbDevice(obdDevice: ObdDevice): UsbDevice? {
        val manager = usbManager ?: return null
        val path = obdDevice.id.removePrefix("usb:")
        return runCatching { manager.deviceList[path] }.getOrNull()
    }

    override fun release() {
        stopScan()
        if (usbReceiverRegistered) {
            runCatching { context.unregisterReceiver(usbReceiver) }
            usbReceiverRegistered = false
        }
    }

    override fun getSimulatorDevice(): ObdDevice = SimulatedElm327Transport.defaultDevice()

    override fun clear() {
        _devices.value = emptyList()
    }

    private fun upsertDevice(device: ObdDevice) {
        if (device.transportType != TransportType.SIMULATOR) {
            _discoveryFailed.value = false
        }
        _devices.update { current ->
            val filtered = current.filterNot { it.id == device.id }
            (filtered + device).sortedWith(
                compareByDescending<ObdDevice> { it.transportType == TransportType.USB }
                    .thenByDescending { it.isKnownObdSignature }
                    .thenByDescending { it.isBonded }
                    .thenByDescending { it.rssi ?: -200 }
                    .thenBy { it.name.lowercase(java.util.Locale.US) }
            )
        }
    }
}
