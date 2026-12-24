package com.example.openobd.data.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.openobd.domain.tpms.DiscoveredTpmsDevice
import com.example.openobd.domain.tpms.TpmsConnectionStatus
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.tpms.TpmsSensorReading
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

/**
 * Real Android BLE TPMS client supporting:
 * 1. Passive BLE advertisement decoding for aftermarket valve-cap / internal TPMS sensors.
 * 2. Active GATT connection to open-hardware ESP32-TPMS / Nordic UART / HM-10 receivers.
 */
class AndroidTpmsClient(private val context: Context) {

    companion object {
        val SERVICE_TPMS_FBB0: UUID = UUID.fromString("0000fbb0-0000-1000-8000-00805f9b34fb")
        val SERVICE_HM10_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        val SERVICE_NORDIC_UART: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _connectionStatus = MutableStateFlow(TpmsConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<TpmsConnectionStatus> = _connectionStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredTpmsDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredTpmsDevice>> = _discoveredDevices.asStateFlow()

    private val _readings = MutableSharedFlow<TpmsSensorReading>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val readings: SharedFlow<TpmsSensorReading> = _readings.asSharedFlow()

    private val _rawLogs = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val rawLogs: SharedFlow<String> = _rawLogs.asSharedFlow()

    private var activeGatt: BluetoothGatt? = null
    private val asciiBuffer = StringBuilder()

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val record = result.scanRecord
            val name = record?.deviceName ?: runCatching { device.name }.getOrNull() ?: "BLE Sensor"
            val uuids = record?.serviceUuids.orEmpty().map { it.uuid.toString() }
            val isTpms = TpmsProtocolParser.isLikelyTpmsDevice(name, uuids)

            // Attempt direct advertisement decoding from manufacturer-specific data
            var decodedAdv = false
            val mfgData = record?.manufacturerSpecificData
            if (mfgData != null && mfgData.size() > 0) {
                for (i in 0 until mfgData.size()) {
                    val data = mfgData.valueAt(i) ?: continue
                    val reading = TpmsProtocolParser.parseManufacturerAdvertisement(data, device.address)
                    if (reading != null && (isTpms || mfgData.keyAt(i) == 0x00AC || mfgData.keyAt(i) == 0x0100)) {
                        decodedAdv = true
                        _readings.tryEmit(reading)
                        _rawLogs.tryEmit("ADV ${name}: ${reading.position.shortLabel} ${"%.1f".format(Locale.US, reading.pressurePsi)} PSI · ${reading.temperatureC.toInt()}°C")
                        if (_connectionStatus.value == TpmsConnectionStatus.SCANNING) {
                            _connectionStatus.value = TpmsConnectionStatus.CONNECTED_BLE
                            _statusMessage.value = "Receiving live BLE TPMS sensor broadcasts."
                        }
                    }
                }
            }

            if (isTpms || decodedAdv) {
                val item = DiscoveredTpmsDevice(
                    id = device.address,
                    name = name,
                    address = device.address,
                    rssi = result.rssi,
                    isAdvertisementSensor = decodedAdv,
                    isReceiverGatt = uuids.any {
                        it.equals(SERVICE_TPMS_FBB0.toString(), true) ||
                            it.equals(SERVICE_HM10_FFE0.toString(), true) ||
                            it.equals(SERVICE_NORDIC_UART.toString(), true)
                    },
                )
                _discoveredDevices.update { prev ->
                    (prev.filterNot { it.address == item.address } + item)
                        .sortedWith(compareByDescending<DiscoveredTpmsDevice> { it.isAdvertisementSensor }.thenByDescending { it.rssi ?: -120 })
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _connectionStatus.value = TpmsConnectionStatus.ERROR
            _statusMessage.value = "BLE TPMS scan failed (code $errorCode). Verify Bluetooth is enabled."
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (activeGatt !== null && activeGatt !== gatt) return
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        _connectionStatus.value = TpmsConnectionStatus.ERROR
                        _statusMessage.value = "TPMS GATT connection failed (status=$status)."
                        return
                    }
                    _rawLogs.tryEmit("SYS: TPMS GATT connected, discovering services…")
                    gatt.discoverServices()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    _rawLogs.tryEmit("SYS: TPMS GATT disconnected (status=$status)")
                    if (_connectionStatus.value == TpmsConnectionStatus.CONNECTED_BLE ||
                        _connectionStatus.value == TpmsConnectionStatus.CONNECTING
                    ) {
                        _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                    }
                    _statusMessage.value = "TPMS receiver disconnected."
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (activeGatt !== null && activeGatt !== gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _connectionStatus.value = TpmsConnectionStatus.ERROR
                _statusMessage.value = "TPMS service discovery failed ($status)."
                return
            }
            val notifyChar = listOf(SERVICE_TPMS_FBB0, SERVICE_HM10_FFE0, SERVICE_NORDIC_UART)
                .mapNotNull { gatt.getService(it) }
                .flatMap { it.characteristics }
                .firstOrNull {
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                        (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                } ?: gatt.services.flatMap { it.characteristics }.firstOrNull {
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                        (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                }

            if (notifyChar == null) {
                _connectionStatus.value = TpmsConnectionStatus.ERROR
                _statusMessage.value = "No notify characteristic found on TPMS receiver."
                return
            }
            gatt.setCharacteristicNotification(notifyChar, true)
            val enableVal = if ((notifyChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            }
            notifyChar.getDescriptor(CCCD_UUID)?.let { cccd ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(cccd, enableVal) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = enableVal
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
            }
            _connectionStatus.value = TpmsConnectionStatus.CONNECTED_BLE
            _statusMessage.value = "Connected to TPMS GATT receiver — awaiting packets."
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            characteristic.value?.let(::handleBytes)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            handleBytes(value)
        }
    }

    private fun handleBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val text = bytes.toString(Charsets.UTF_8)
        if (text.any { it == '{' || it == '=' || it == ',' }) {
            val completeLines = mutableListOf<String>()
            synchronized(asciiBuffer) {
                asciiBuffer.append(text)
                while (asciiBuffer.indexOf('\n') >= 0) {
                    val idx = asciiBuffer.indexOf('\n')
                    val line = asciiBuffer.substring(0, idx).trim()
                    asciiBuffer.delete(0, idx + 1)
                    if (line.isNotEmpty()) completeLines.add(line)
                }
                if (asciiBuffer.length > 256) {
                    val line = asciiBuffer.toString().trim()
                    asciiBuffer.clear()
                    if (line.isNotEmpty()) completeLines.add(line)
                }
            }
            for (line in completeLines) {
                _rawLogs.tryEmit("RX: $line")
                TpmsProtocolParser.parseOpenHardwareLine(line)?.let(_readings::tryEmit)
            }
            return
        }
        val reading = TpmsProtocolParser.parseManufacturerAdvertisement(bytes, "GATT")
        if (reading != null) {
            _rawLogs.tryEmit("RX-BIN: ${reading.position.shortLabel} ${"%.1f".format(Locale.US, reading.pressurePsi)} PSI")
            _readings.tryEmit(reading)
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _statusMessage.value = "Turn on Bluetooth to scan for BLE TPMS sensors or receivers."
            return
        }
        if (!hasBlePermissions()) {
            _statusMessage.value = "Bluetooth permission is required to scan TPMS sensors."
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            _statusMessage.value = "BLE scanner unavailable on this device."
            return
        }
        _discoveredDevices.value = emptyList()
        _isScanning.value = true
        _connectionStatus.value = TpmsConnectionStatus.SCANNING
        _statusMessage.value = "Scanning BLE broadcasts for TPMS valve sensors & receivers…"
        runCatching {
            val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            scanner.startScan(null, settings, scanCallback)
        }.onFailure { err ->
            _isScanning.value = false
            _connectionStatus.value = TpmsConnectionStatus.ERROR
            _statusMessage.value = "Scan error: ${err.localizedMessage ?: "BLE failure"}"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return
        _isScanning.value = false
        runCatching { bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        if (_connectionStatus.value == TpmsConnectionStatus.SCANNING) {
            _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
        }
    }

    @SuppressLint("MissingPermission")
    fun connectReceiver(device: DiscoveredTpmsDevice) {
        stopScan()
        disconnect()
        val adapter = bluetoothAdapter ?: return
        if (!hasBlePermissions()) return
        _connectionStatus.value = TpmsConnectionStatus.CONNECTING
        _statusMessage.value = "Connecting to ${device.name}…"
        runCatching {
            activeGatt = adapter.getRemoteDevice(device.address)
                .connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        }.onFailure { err ->
            _connectionStatus.value = TpmsConnectionStatus.ERROR
            _statusMessage.value = "Connect failed: ${err.localizedMessage ?: "GATT error"}"
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        stopScan()
        runCatching {
            activeGatt?.disconnect()
            activeGatt?.close()
        }
        activeGatt = null
        synchronized(asciiBuffer) { asciiBuffer.clear() }
        if (_connectionStatus.value == TpmsConnectionStatus.CONNECTED_BLE ||
            _connectionStatus.value == TpmsConnectionStatus.CONNECTING
        ) {
            _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
        }
    }
}
