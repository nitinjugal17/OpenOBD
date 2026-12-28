package com.example.openobd.data.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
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
import com.example.openobd.domain.battery.BatteryConfig
import com.example.openobd.domain.battery.BatteryConnectionStatus
import com.example.openobd.domain.battery.BatteryProtocolKind
import com.example.openobd.domain.battery.BatteryProtocolParser
import com.example.openobd.domain.battery.DiscoveredBatteryDevice
import com.example.openobd.domain.battery.LiveBatteryReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Real Android BLE GATT client for KONNWEI (BK100/BK200/KW208/KW650/KW710),
 * BM2/BM6/Ancel battery monitors, Open-Hardware ESP32/INA226 testers (Nordic UART / HM-10),
 * and standard BLE Battery Service (0x180F / 0x2A19).
 */
class AndroidBatteryHardwareClient(private val context: Context) {

    companion object {
        val SERVICE_KONNWEI_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
        val SERVICE_HM10_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        val SERVICE_NORDIC_UART: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val SERVICE_BATTERY_BAS: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val CHAR_BATTERY_LEVEL: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private val SERVICE_PRIORITY = listOf(
            SERVICE_KONNWEI_FFF0,
            SERVICE_HM10_FFE0,
            SERVICE_NORDIC_UART,
            SERVICE_BATTERY_BAS,
        )
    }

    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val _connectionStatus = MutableStateFlow(BatteryConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<BatteryConnectionStatus> = _connectionStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredBatteryDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredBatteryDevice>> = _discoveredDevices.asStateFlow()

    private val _readings = MutableSharedFlow<LiveBatteryReading>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val readings: SharedFlow<LiveBatteryReading> = _readings.asSharedFlow()

    private val _rawLogs = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val rawLogs: SharedFlow<String> = _rawLogs.asSharedFlow()

    @Volatile
    private var configProvider: () -> BatteryConfig = { BatteryConfig() }
    @Volatile
    private var activeProtocolHint: BatteryProtocolKind = BatteryProtocolKind.KONNWEI_BLE
    @Volatile
    private var notifyIsStandardBas = false

    private val clientScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var connectTimeoutJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var activeGatt: BluetoothGatt? = null
    @Volatile
    private var writeChar: BluetoothGattCharacteristic? = null
    @Volatile
    private var notifyChar: BluetoothGattCharacteristic? = null

    fun setConfigProvider(provider: () -> BatteryConfig) {
        configProvider = provider
    }

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private val leCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val bt = result.device ?: return
            val name = result.scanRecord?.deviceName ?: runCatching { bt.name }.getOrNull() ?: "BLE Battery Device"
            val (hint, isMatch) = BatteryProtocolParser.classifyDeviceName(name)
            val advertisedUuids = result.scanRecord?.serviceUuids.orEmpty().map { it.uuid }
            val resolvedHint = when {
                SERVICE_KONNWEI_FFF0 in advertisedUuids && !isMatch -> BatteryProtocolKind.KONNWEI_BLE
                SERVICE_NORDIC_UART in advertisedUuids && !isMatch -> BatteryProtocolKind.OPEN_HW_JSON_CSV
                SERVICE_BATTERY_BAS in advertisedUuids && !isMatch -> BatteryProtocolKind.STANDARD_BLE_BAS
                else -> hint
            }
            val matched = isMatch || advertisedUuids.any { it in SERVICE_PRIORITY }
            val item = DiscoveredBatteryDevice(
                id = bt.address,
                name = name,
                address = bt.address,
                rssi = result.rssi,
                protocolHint = resolvedHint,
                isSignatureMatch = matched,
            )
            _discoveredDevices.update { list ->
                val filtered = list.filterNot { it.address == item.address }
                (filtered + item).sortedWith(
                    compareByDescending<DiscoveredBatteryDevice> { it.isSignatureMatch }
                        .thenByDescending { it.rssi ?: -120 }
                )
            }
        }

        override fun onScanFailed(errorCode: Int) {
            if (errorCode == ScanCallback.SCAN_FAILED_ALREADY_STARTED) {
                _isScanning.value = true
                return
            }
            _isScanning.value = false
            _statusMessage.value = "BLE scan error ($errorCode). Check Bluetooth is enabled."
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (activeGatt !== gatt) return
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        connectTimeoutJob?.cancel()
                        connectTimeoutJob = null
                        _connectionStatus.value = BatteryConnectionStatus.ERROR
                        _statusMessage.value = "GATT connection failed (status=$status)."
                        activeGatt = null
                        runCatching { gatt.disconnect() }
                        runCatching { gatt.close() }
                        return
                    }
                    _rawLogs.tryEmit("SYS: GATT connected (status=$status), discovering services…")
                    if (!gatt.discoverServices()) {
                        connectTimeoutJob?.cancel()
                        connectTimeoutJob = null
                        _connectionStatus.value = BatteryConnectionStatus.ERROR
                        _statusMessage.value = "Failed to start GATT service discovery."
                        activeGatt = null
                        runCatching { gatt.disconnect() }
                        runCatching { gatt.close() }
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectTimeoutJob?.cancel()
                    connectTimeoutJob = null
                    _rawLogs.tryEmit("SYS: GATT disconnected (status=$status)")
                    _connectionStatus.value = BatteryConnectionStatus.DISCONNECTED
                    _statusMessage.value = "Hardware disconnected."
                    writeChar = null
                    notifyChar = null
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (activeGatt !== gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                connectTimeoutJob?.cancel()
                connectTimeoutJob = null
                _connectionStatus.value = BatteryConnectionStatus.ERROR
                _statusMessage.value = "Service discovery failed (status=$status)."
                activeGatt = null
                runCatching { gatt.disconnect() }
                runCatching { gatt.close() }
                return
            }
            val resolved = resolveCharacteristics(gatt)
            if (resolved == null) {
                connectTimeoutJob?.cancel()
                connectTimeoutJob = null
                _connectionStatus.value = BatteryConnectionStatus.ERROR
                _statusMessage.value = "No compatible battery GATT service found (expected FFF0, FFE0, Nordic UART, or 180F)."
                _rawLogs.tryEmit("ERR: Services found = ${gatt.services.orEmpty().joinToString { it.uuid.toString().take(8) }}")
                activeGatt = null
                runCatching { gatt.disconnect() }
                runCatching { gatt.close() }
                return
            }
            writeChar = resolved.write
            notifyChar = resolved.notify
            notifyIsStandardBas = resolved.isStandardBas
            _rawLogs.tryEmit("SYS: Bound service ${resolved.serviceUuid.toString().take(8)} (notify=${resolved.notify?.uuid?.toString()?.take(8)})")

            val nChar = resolved.notify
            var waitingForDescriptor = false
            if (nChar != null) {
                gatt.setCharacteristicNotification(nChar, true)
                val cccd = nChar.getDescriptor(CCCD_UUID)
                if (cccd != null) {
                    val enableVal = if ((nChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    } else {
                        BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    }
                    val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, enableVal) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = enableVal
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                    waitingForDescriptor = ok
                    if (!ok) {
                        _rawLogs.tryEmit("WARN: CCCD write returned false; awaiting direct notifications.")
                    }
                }
                if (resolved.isStandardBas && !waitingForDescriptor) {
                    gatt.readCharacteristic(nChar)
                }
            }
            connectTimeoutJob?.cancel()
            connectTimeoutJob = null
            _connectionStatus.value = BatteryConnectionStatus.CONNECTED
            _statusMessage.value = "Connected — streaming live hardware frames."
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (activeGatt !== gatt) return
            val nChar = notifyChar
            if (status == BluetoothGatt.GATT_SUCCESS && notifyIsStandardBas && nChar != null) {
                // Issue initial BAS read only after CCCD write completes (Android allows one GATT op at a time).
                gatt.readCharacteristic(nChar)
            } else if (status != BluetoothGatt.GATT_SUCCESS) {
                _rawLogs.tryEmit("WARN: CCCD write failed (status=$status)")
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (activeGatt !== gatt) return
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            handleIncomingBytes(bytes)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (activeGatt !== gatt) return
            handleIncomingBytes(value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (activeGatt !== gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                @Suppress("DEPRECATION")
                characteristic.value?.let { handleIncomingBytes(it) }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (activeGatt !== gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) {
                handleIncomingBytes(value)
            }
        }
    }

    private fun handleIncomingBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val hex = bytes.joinToString(" ") { "%02X".format(java.util.Locale.US, it) }
        val ascii = bytes.toString(Charsets.UTF_8).replace("\r", "").replace("\n", " ").trim()
        _rawLogs.tryEmit("RX: $ascii [$hex]")
        val parsed = BatteryProtocolParser.parseFrame(
            bytes = bytes,
            protocolHint = activeProtocolHint,
            isStandardBatteryLevelChar = notifyIsStandardBas,
            config = configProvider(),
        )
        if (parsed != null) {
            _readings.tryEmit(parsed)
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _statusMessage.value = "Bluetooth radio unavailable on this device. Use OBD Feed or Bench Simulation."
            return
        }
        if (!adapter.isEnabled) {
            _statusMessage.value = "Turn on Bluetooth to scan for KONNWEI or open-hardware battery testers."
            return
        }
        if (!hasBlePermissions()) {
            _statusMessage.value = "Grant Bluetooth permission to scan nearby battery testers."
            return
        }
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            _statusMessage.value = "BLE scanner unavailable."
            return
        }

        _discoveredDevices.value = emptyList()
        _statusMessage.value = "Scanning for KONNWEI BK/KW, BM2/BM6 & Open-HW BLE testers…"
        _isScanning.value = true

        runCatching {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .build()
            scanner.startScan(null, settings, leCallback)
        }.onFailure { err ->
            _isScanning.value = false
            _statusMessage.value = "Scan failed: ${err.localizedMessage ?: "BLE error"}"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return
        _isScanning.value = false
        runCatching {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(leCallback)
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(device: DiscoveredBatteryDevice) {
        stopScan()
        disconnect()
        val adapter = bluetoothAdapter
        if (adapter == null || !hasBlePermissions()) {
            _connectionStatus.value = BatteryConnectionStatus.ERROR
            _statusMessage.value = "Bluetooth unavailable or permission missing."
            return
        }
        activeProtocolHint = device.protocolHint
        _connectionStatus.value = BatteryConnectionStatus.CONNECTING
        _statusMessage.value = "Connecting to ${device.name}…"
        _rawLogs.tryEmit("SYS: Connecting GATT to ${device.name} (${device.address})")
        runCatching {
            val remote = adapter.getRemoteDevice(device.address)
            val gatt = remote.connectGatt(context, false, gattCallback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
                ?: throw IllegalStateException("Android Bluetooth stack returned null GATT handle")
            activeGatt = gatt
            connectTimeoutJob?.cancel()
            connectTimeoutJob = clientScope.launch {
                delay(12_000L)
                if (activeGatt === gatt && _connectionStatus.value == BatteryConnectionStatus.CONNECTING) {
                    activeGatt = null
                    _rawLogs.tryEmit("ERR: GATT connect timed out after 12s for ${device.name}")
                    runCatching { gatt.disconnect() }
                    delay(100L)
                    runCatching { gatt.close() }
                    _connectionStatus.value = BatteryConnectionStatus.ERROR
                    _statusMessage.value = "Timed out connecting to ${device.name}. Check power, range & retry."
                }
            }
        }.onFailure { err ->
            connectTimeoutJob?.cancel()
            connectTimeoutJob = null
            _connectionStatus.value = BatteryConnectionStatus.ERROR
            _statusMessage.value = "Connect failed: ${err.localizedMessage ?: "GATT error"}"
        }
    }

    @SuppressLint("MissingPermission")
    fun sendRawCommand(command: String): Boolean {
        val gatt = activeGatt ?: return false
        val wChar = writeChar ?: return false
        val clean = command.trim()
        if (clean.isEmpty()) return false

        val payload = if (clean.startsWith("0x", ignoreCase = true) || clean.matches(Regex("^([0-9A-Fa-f]{2}\\s+)+[0-9A-Fa-f]{2}$"))) {
            clean.removePrefix("0x").removePrefix("0X")
                .split(Regex("\\s+"))
                .filter { it.length == 2 }
                .mapNotNull { it.toIntOrNull(16)?.toByte() }
                .toByteArray()
        } else {
            (clean + "\r\n").toByteArray(Charsets.US_ASCII)
        }
        if (payload.isEmpty()) return false
        _rawLogs.tryEmit("TX: $clean")

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(wChar, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                wChar.value = payload
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(wChar)
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        stopScan()
        val oldGatt = activeGatt
        activeGatt = null
        writeChar = null
        notifyChar = null
        if (oldGatt != null) {
            runCatching { oldGatt.disconnect() }
            clientScope.launch {
                delay(120L)
                runCatching { oldGatt.close() }
            }
        }
        if (_connectionStatus.value == BatteryConnectionStatus.CONNECTED ||
            _connectionStatus.value == BatteryConnectionStatus.CONNECTING
        ) {
            _connectionStatus.value = BatteryConnectionStatus.DISCONNECTED
        }
    }

    fun release() {
        disconnect()
        clientScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    private data class ResolvedGatt(
        val serviceUuid: UUID,
        val write: BluetoothGattCharacteristic?,
        val notify: BluetoothGattCharacteristic?,
        val isStandardBas: Boolean,
    )

    private fun resolveCharacteristics(gatt: BluetoothGatt): ResolvedGatt? {
        for (uuid in SERVICE_PRIORITY) {
            val svc = gatt.getService(uuid) ?: continue
            if (uuid == SERVICE_BATTERY_BAS) {
                val lvl = svc.getCharacteristic(CHAR_BATTERY_LEVEL)
                if (lvl != null) {
                    return ResolvedGatt(uuid, write = null, notify = lvl, isStandardBas = true)
                }
            }
            val w = svc.characteristics.firstOrNull {
                (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
            }
            val n = svc.characteristics.firstOrNull {
                (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
            }
            if (n != null || w != null) {
                return ResolvedGatt(uuid, write = w, notify = n, isStandardBas = false)
            }
        }
        // Fallback: any custom service exposing a NOTIFY/INDICATE characteristic
        for (svc in gatt.services) {
            val n = svc.characteristics.firstOrNull {
                (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
            } ?: continue
            val w = svc.characteristics.firstOrNull {
                (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                    (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
            }
            return ResolvedGatt(svc.uuid, write = w, notify = n, isStandardBas = false)
        }
        return null
    }
}
