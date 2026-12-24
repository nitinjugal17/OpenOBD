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
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.openobd.domain.transport.DeviceScanner
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdSignatures
import com.example.openobd.domain.transport.TransportType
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

    private val _devices = MutableStateFlow<List<ObdDevice>>(emptyList())
    override val devices: StateFlow<List<ObdDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    override val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var classicReceiverRegistered = false
    private var bleScanActive = false
    private var classicDiscoveryActive = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val bleTimeoutRunnable = Runnable {
        if (bleScanActive) {
            stopScan()
        }
    }

    private val leCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val btDevice = result.device ?: return
            val name = result.scanRecord?.deviceName ?: btDevice.name ?: "BLE Serial Device"
            val matched = ObdSignatures.match(name)
            upsertDevice(
                ObdDevice(
                    id = "ble:${btDevice.address}",
                    name = name,
                    address = btDevice.address,
                    transportType = TransportType.BLE,
                    rssi = result.rssi,
                    matchedSignature = matched,
                    isBonded = btDevice.bondState == BluetoothDevice.BOND_BONDED,
                )
            )
        }

        override fun onScanFailed(errorCode: Int) {
            bleScanActive = false
            _isScanning.value = classicDiscoveryActive
            _statusMessage.value = "BLE scan error ($errorCode). You can still use Classic BT, Wi-Fi, or Simulator."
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
                            isBonded = btDevice.bondState == BluetoothDevice.BOND_BONDED,
                        )
                    )
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    classicDiscoveryActive = false
                    if (!bleScanActive) {
                        _isScanning.value = false
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun startScan() {
        _statusMessage.value = null
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _statusMessage.value = "Bluetooth radio unavailable on this device. Use Wi-Fi TCP or the ELM327 Simulator."
            _isScanning.value = false
            return
        }
        if (!adapter.isEnabled) {
            _statusMessage.value = "Bluetooth is turned off. Enable Bluetooth to discover Konnwei/ELM327 adapters."
            _isScanning.value = false
            return
        }

        _isScanning.value = true

        // 1. Query bonded Bluetooth Classic devices first
        runCatching {
            adapter.bondedDevices.orEmpty().forEach { btDevice ->
                val name = btDevice.name ?: "Paired BT Device"
                upsertDevice(
                    ObdDevice(
                        id = "spp:${btDevice.address}",
                        name = name,
                        address = btDevice.address,
                        transportType = TransportType.SPP,
                        matchedSignature = ObdSignatures.match(name),
                        isBonded = true,
                    )
                )
            }
        }.onFailure {
            _statusMessage.value = "Bluetooth permission required to read paired adapters."
        }

        // 2. Start Bluetooth Classic active discovery
        runCatching {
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
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            classicDiscoveryActive = adapter.startDiscovery()
        }

        // 3. Start BLE scan simultaneously (with 15s battery-safe timeout)
        runCatching {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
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
            _statusMessage.value = "BLE scanner unavailable; scanning Classic BT / Wi-Fi only."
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

    override fun getSimulatorDevice(): ObdDevice = SimulatedElm327Transport.defaultDevice()

    override fun clear() {
        _devices.value = emptyList()
    }

    private fun upsertDevice(device: ObdDevice) {
        _devices.update { current ->
            val filtered = current.filterNot { it.id == device.id }
            (filtered + device).sortedWith(
                compareByDescending<ObdDevice> { it.isKnownObdSignature }
                    .thenByDescending { it.isBonded }
                    .thenByDescending { it.rssi ?: -200 }
                    .thenBy { it.name.lowercase() }
            )
        }
    }
}
