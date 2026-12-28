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
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.openobd.domain.tpms.DiscoveredTpmsDevice
import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.TpmsConnectionStatus
import com.example.openobd.domain.tpms.TpmsDebugPacket
import com.example.openobd.domain.tpms.TpmsDecoderProfile
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.tpms.TpmsSensorReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import java.util.Locale
import java.util.UUID

/**
 * Hardened Android BLE TPMS client supporting:
 * 1. Passive BLE advertisement decoding (both manufacturer-specific data AND service data)
 *    for aftermarket valve-cap / internal TPMS sensors.
 * 2. Optional "show all nearby BLE" discovery so unnamed/custom sensors can always be added.
 * 3. Active GATT connection to open-hardware ESP32-TPMS / Nordic UART / HM-10 receivers with
 *    CCCD write verification, CONNECTION_PRIORITY_HIGH, GATT cache refresh on status 133,
 *    100ms disconnect-before-close pause, and bounded auto-relinking for saved receivers/sensors.
 */
class AndroidTpmsClient(private val context: Context) {

    companion object {
        val SERVICE_TPMS_FBB0: UUID = UUID.fromString("0000fbb0-0000-1000-8000-00805f9b34fb")
        val SERVICE_HM10_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        val SERVICE_OBD_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
        val SERVICE_NORDIC_UART: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val LOG_TAG = "OpenOBD-TPMS"
        private const val MAX_DISCOVERED_DEVICES = 120
        // Restart BLE scan well before Android's 30-minute long-scan throttle silently drops results.
        private const val SCAN_REFRESH_INTERVAL_MS = 15L * 60L * 1000L
        private const val GATT_CONNECT_TIMEOUT_MS = 12_000L
        private const val GATT_OP_TIMEOUT_MS = 2_500L
        private const val MAX_NOTIFY_CHARS = 12
        private const val MAX_READ_CHARS = 16
        private val SERVICE_GAP_1800: UUID = UUID.fromString("00001800-0000-1000-8000-00805f9b34fb")
        private val SERVICE_GATT_1801: UUID = UUID.fromString("00001801-0000-1000-8000-00805f9b34fb")
        private val SERVICE_BATTERY_180F: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        private val CHAR_BATTERY_LEVEL_2A19: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionStatus = MutableStateFlow(TpmsConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<TpmsConnectionStatus> = _connectionStatus.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredTpmsDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredTpmsDevice>> = _discoveredDevices.asStateFlow()

    private val _linkedReceiverAddress = MutableStateFlow<String?>(null)
    val linkedReceiverAddress: StateFlow<String?> = _linkedReceiverAddress.asStateFlow()

    private val _readings = MutableSharedFlow<TpmsSensorReading>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val readings: SharedFlow<TpmsSensorReading> = _readings.asSharedFlow()

    private val _rawLogs = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val rawLogs: SharedFlow<String> = _rawLogs.asSharedFlow()

    private val _debugPackets = MutableSharedFlow<TpmsDebugPacket>(
        replay = 0,
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val debugPackets: SharedFlow<TpmsDebugPacket> = _debugPackets.asSharedFlow()

    private val _gattServices = MutableStateFlow<List<com.example.openobd.domain.tpms.GattServiceSnapshot>>(emptyList())
    val gattServices: StateFlow<List<com.example.openobd.domain.tpms.GattServiceSnapshot>> = _gattServices.asStateFlow()

    private val nextDebugPacketId = java.util.concurrent.atomic.AtomicLong(1L)
    private val autoRelinkInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    private val lastUnmappedDebugEmitMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private sealed interface GattOp {
        data class EnableNotify(val characteristic: BluetoothGattCharacteristic) : GattOp
        data class ReadChar(val characteristic: BluetoothGattCharacteristic) : GattOp
    }

    @Volatile private var activeGatt: BluetoothGatt? = null
    @Volatile private var showAllNearbyBle: Boolean = true
    @Volatile private var continuousMonitorEnabled: Boolean = true
    @Volatile private var savedSensors: List<SavedTpmsSensor> = emptyList()
    @Volatile private var lastReceiverDevice: DiscoveredTpmsDevice? = null
    @Volatile private var userRequestedDisconnect: Boolean = false
    @Volatile private var awaitingCccdWrite: Boolean = false
    @Volatile private var gattOpInFlight: Boolean = false
    @Volatile private var subscribedNotifyCount: Int = 0
    @Volatile private var completedNotifyCount: Int = 0
    @Volatile private var markedConnectedForCurrentGatt: Boolean = false
    @Volatile private var isGattProbeOnly: Boolean = false
    private val _gattProbeStatus = MutableStateFlow<String?>(null)
    val gattProbeStatus: StateFlow<String?> = _gattProbeStatus.asStateFlow()
    private val gattOpQueue = ArrayDeque<GattOp>()
    private val gattOpSeq = java.util.concurrent.atomic.AtomicLong(0L)
    private var gattOpWatchdogJob: Job? = null
    private var reconnectJob: Job? = null
    private var connectTimeoutJob: Job? = null
    private var closeJob: Job? = null
    private var scanRefreshJob: Job? = null
    private val lastUndecodedLogMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val asciiBuffer = StringBuilder()

    private fun emitLog(line: String) {
        _rawLogs.tryEmit(line)
        if (line.startsWith("SYS:") || line.startsWith("ERR:") || line.startsWith("WARN:") ||
            line.startsWith("TX:") || line.startsWith("RX:")
        ) {
            runCatching { Log.i(LOG_TAG, line) }
        }
    }

    private fun shortUuid(uuid: UUID): String {
        val full = uuid.toString().lowercase(Locale.US)
        return if (full.startsWith("0000") && full.endsWith("-0000-1000-8000-00805f9b34fb")) {
            full.substring(4, 8).uppercase(Locale.US)
        } else {
            full.take(8).uppercase(Locale.US)
        }
    }

    private fun formatProps(props: Int): String = buildString {
        if ((props and BluetoothGattCharacteristic.PROPERTY_READ) != 0) append('R')
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) append('W')
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) append('w')
        if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) append('N')
        if ((props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) append('I')
        if (isEmpty()) append('-')
    }

    private fun formatHexAndAscii(bytes: ByteArray): String {
        val hex = bytes.take(64).joinToString(" ") { "%02X".format(Locale.US, it) }
        val suffix = if (bytes.size > 64) " …(+${bytes.size - 64}B)" else ""
        val printableCount = bytes.count { (it.toInt() and 0xFF) in 0x20..0x7E }
        val asciiPart = if (bytes.isNotEmpty() && printableCount * 10 >= bytes.size * 7) {
            val clean = bytes.take(64).map { b ->
                val v = b.toInt() and 0xFF
                if (v in 0x20..0x7E) v.toChar() else '.'
            }.joinToString("")
            " | \"$clean\""
        } else {
            ""
        }
        return "$hex$suffix$asciiPart"
    }

    private fun clearGattQueue() {
        gattOpSeq.incrementAndGet()
        gattOpWatchdogJob?.cancel()
        gattOpWatchdogJob = null
        synchronized(gattOpQueue) { gattOpQueue.clear() }
        gattOpInFlight = false
        awaitingCccdWrite = false
        subscribedNotifyCount = 0
        completedNotifyCount = 0
        markedConnectedForCurrentGatt = false
    }

    private fun markGattConnectedReady(gatt: BluetoothGatt, message: String) {
        if (markedConnectedForCurrentGatt) return
        markedConnectedForCurrentGatt = true
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        _connectionStatus.value = TpmsConnectionStatus.CONNECTED_BLE
        _linkedReceiverAddress.value = gatt.device?.address
        _statusMessage.value = message
    }

    private fun formatCharLabel(ch: BluetoothGattCharacteristic?): String {
        if (ch == null) return "?"
        val svcPart = ch.service?.uuid?.let(::shortUuid) ?: "?"
        val chrPart = ch.uuid?.let(::shortUuid) ?: "?"
        return "$svcPart/$chrPart"
    }

    @SuppressLint("MissingPermission")
    private fun drainGattQueue(gatt: BluetoothGatt) {
        while (true) {
            if (activeGatt !== gatt) return
            val nextOp = synchronized(gattOpQueue) {
                if (gattOpInFlight) return
                val op = gattOpQueue.removeFirstOrNull() ?: run {
                    if (subscribedNotifyCount > 0 && !markedConnectedForCurrentGatt) {
                        markGattConnectedReady(gatt, "Connected to TPMS GATT (${subscribedNotifyCount} streams) — awaiting packets.")
                    }
                    return
                }
                gattOpInFlight = true
                op
            }

            when (nextOp) {
                is GattOp.EnableNotify -> {
                    val ch = nextOp.characteristic
                    val chrLabel = formatCharLabel(ch)
                    val notifySetOk = runCatching { gatt.setCharacteristicNotification(ch, true) }.getOrDefault(false)
                    if (!notifySetOk) {
                        emitLog("SYS: setCharacteristicNotification failed for $chrLabel")
                        synchronized(gattOpQueue) { gattOpInFlight = false }
                        continue
                    }
                    val cccd = runCatching { ch.getDescriptor(CCCD_UUID) }.getOrNull()
                    if (cccd == null) {
                        emitLog("SYS: Notify enabled (no CCCD) for $chrLabel")
                        completedNotifyCount++
                        markGattConnectedReady(gatt, "Connected to TPMS GATT — awaiting packets.")
                        synchronized(gattOpQueue) { gattOpInFlight = false }
                        continue
                    }
                    val enableVal = if ((ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    } else {
                        BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    }
                    val opToken = gattOpSeq.incrementAndGet()
                    awaitingCccdWrite = true
                    gattOpWatchdogJob?.cancel()
                    gattOpWatchdogJob = scope.launch {
                        delay(GATT_OP_TIMEOUT_MS)
                        if (activeGatt === gatt && gattOpInFlight && gattOpSeq.get() == opToken) {
                            emitLog("SYS: GATT op timed out for $chrLabel, advancing queue.")
                            awaitingCccdWrite = false
                            finishCurrentGattOpAndContinue(gatt)
                        }
                    }
                    val started = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(cccd, enableVal) == BluetoothStatusCodes.SUCCESS
                        } else {
                            @Suppress("DEPRECATION")
                            cccd.value = enableVal
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(cccd)
                        }
                    }.getOrDefault(false)
                    if (!started) {
                        gattOpSeq.incrementAndGet()
                        gattOpWatchdogJob?.cancel()
                        gattOpWatchdogJob = null
                        emitLog("SYS: CCCD write could not start for $chrLabel")
                        awaitingCccdWrite = false
                        completedNotifyCount++
                        synchronized(gattOpQueue) { gattOpInFlight = false }
                        continue
                    }
                    return
                }
                is GattOp.ReadChar -> {
                    val ch = nextOp.characteristic
                    val chrLabel = formatCharLabel(ch)
                    val opToken = gattOpSeq.incrementAndGet()
                    gattOpWatchdogJob?.cancel()
                    gattOpWatchdogJob = scope.launch {
                        delay(GATT_OP_TIMEOUT_MS)
                        if (activeGatt === gatt && gattOpInFlight && gattOpSeq.get() == opToken) {
                            emitLog("SYS: GATT read timed out for $chrLabel, advancing queue.")
                            finishCurrentGattOpAndContinue(gatt)
                        }
                    }
                    val started = runCatching { gatt.readCharacteristic(ch) }.getOrDefault(false)
                    if (!started) {
                        gattOpSeq.incrementAndGet()
                        gattOpWatchdogJob?.cancel()
                        gattOpWatchdogJob = null
                        emitLog("SYS: GATT read could not start for $chrLabel")
                        synchronized(gattOpQueue) { gattOpInFlight = false }
                        continue
                    }
                    return
                }
            }
        }
    }

    private fun finishCurrentGattOpAndContinue(gatt: BluetoothGatt) {
        gattOpSeq.incrementAndGet()
        gattOpWatchdogJob?.cancel()
        gattOpWatchdogJob = null
        synchronized(gattOpQueue) { gattOpInFlight = false }
        drainGattQueue(gatt)
    }

    fun setShowAllNearbyBle(enabled: Boolean) {
        showAllNearbyBle = enabled
    }

    fun setContinuousMonitorEnabled(enabled: Boolean) {
        continuousMonitorEnabled = enabled
        if (!enabled) {
            scanRefreshJob?.cancel()
            scanRefreshJob = null
        } else if (_isScanning.value && scanRefreshJob?.isActive != true) {
            startScanRefreshWatchdog()
        }
    }

    fun updateSavedSensors(sensors: List<SavedTpmsSensor>) {
        savedSensors = sensors
        redecodeDiscoveredWithSavedSensors(sensors)
    }

    /**
     * Immediately re-decodes every discovered device's cached raw bytes against the updated
     * saved sensor profiles so Discovered, Saved Sensors, and Wheel Cards never drift out of sync.
     */
    private fun redecodeDiscoveredWithSavedSensors(sensors: List<SavedTpmsSensor>) {
        _discoveredDevices.update { list ->
            if (list.isEmpty()) return@update list
            list.map { dev ->
                val saved = TpmsProtocolParser.resolveSavedSensor(sensors, dev.address, dev.previewSensorId)
                    ?: return@map dev
                if (dev.rawPreviewHex.isBlank()) return@map dev
                val bytes = dev.rawPreviewHex
                    .split(Regex("\\s+"))
                    .mapNotNull { it.toIntOrNull(16)?.toByte() }
                    .toByteArray()
                val cids: List<Int?> = buildList {
                    dev.previewCompanyId?.let(::add)
                    dev.mfgCompanyIds.filter { it != dev.previewCompanyId }.forEach(::add)
                    if (isEmpty()) add(null)
                }
                val parsed = cids.firstNotNullOfOrNull { cid ->
                    TpmsProtocolParser.parseManufacturerAdvertisement(
                        bytes = bytes,
                        deviceAddress = dev.address,
                        forcedProfile = saved.decoderProfile,
                        companyId = cid,
                        deviceName = dev.name,
                        serviceUuids = dev.serviceUuids,
                        aesKeyHex = saved.aesKeyHex,
                        rawAdHex = dev.rawAdHex,
                    )
                }
                if (parsed != null) {
                    dev.copy(
                        isAdvertisementSensor = true,
                        previewPsi = parsed.pressurePsi,
                        previewTempC = parsed.temperatureC,
                        previewBatteryPct = parsed.batteryPct,
                        previewSensorId = parsed.sensorId.ifBlank { dev.previewSensorId },
                        previewDecoder = parsed.decoderUsed,
                    )
                } else {
                    dev.copy(
                        isAdvertisementSensor = false,
                        previewPsi = null,
                        previewTempC = null,
                        previewBatteryPct = null,
                        previewDecoder = "",
                    )
                }
            }.sortedWith(
                compareByDescending<DiscoveredTpmsDevice> {
                    TpmsProtocolParser.resolveSavedSensor(sensors, it.address, it.previewSensorId) != null
                }
                    .thenByDescending { it.isAdvertisementSensor }
                    .thenByDescending { it.isLikelyTpms }
                    .thenByDescending { it.rssi ?: -120 }
            )
        }
    }

    fun clearDiscovered() {
        _discoveredDevices.value = emptyList()
    }

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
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

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            for (r in results) {
                handleScanResult(r)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            if (errorCode == ScanCallback.SCAN_FAILED_ALREADY_STARTED) {
                _isScanning.value = true
                return
            }
            _isScanning.value = false
            _connectionStatus.value = TpmsConnectionStatus.ERROR
            _statusMessage.value = "BLE TPMS scan failed (code $errorCode). Verify Bluetooth is enabled."
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val device = result.device ?: return
        val address = device.address ?: return
        val record = result.scanRecord
        val rawName = record?.deviceName?.takeIf { it.isNotBlank() }
            ?: runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
        val name = rawName ?: "BLE Sensor"
        val uuids = record?.serviceUuids.orEmpty().map { it.uuid.toString() }
        val isTpms = TpmsProtocolParser.isLikelyTpmsDevice(name, uuids)
        val savedByMac = TpmsProtocolParser.resolveSavedSensor(savedSensors, address)
        val forcedProfile = savedByMac?.decoderProfile ?: TpmsDecoderProfile.AUTO
        val hasDedicatedBridgeUuid = uuids.any {
            it.equals(SERVICE_TPMS_FBB0.toString(), true) ||
                it.equals(SERVICE_NORDIC_UART.toString(), true)
        }

        val now = System.currentTimeMillis()
        val mfgIds = mutableListOf<Int>()
        var previewHex = ""
        var previewLen = 0
        var previewCompanyId: Int? = null
        var decodedAdv = false
        var hasKnownMfgSignature = false
        var previewReading: TpmsSensorReading? = null
        val rawAdHex = record?.bytes?.takeIf { it.isNotEmpty() }
            ?.take(62)
            ?.joinToString(" ") { "%02X".format(Locale.US, it) }
            .orEmpty()

        // 1. Manufacturer-specific advertisement data — attempt decode across ALL company IDs
        val mfgData = record?.manufacturerSpecificData
        if (mfgData != null && mfgData.size() > 0) {
            for (i in 0 until mfgData.size()) {
                val companyId = mfgData.keyAt(i)
                val data = mfgData.valueAt(i) ?: continue
                mfgIds.add(companyId)
                if (TpmsProtocolParser.hasKnownTpmsManufacturerSignature(companyId, data)) {
                    hasKnownMfgSignature = true
                }
                if (data.isNotEmpty() && data.size > previewLen) {
                    previewHex = data.take(31).joinToString(" ") { "%02X".format(Locale.US, it) }
                    previewLen = data.size
                    previewCompanyId = companyId
                }
                val parsed = TpmsProtocolParser.parseManufacturerAdvertisement(
                    bytes = data,
                    deviceAddress = address,
                    forcedProfile = forcedProfile,
                    companyId = companyId,
                    deviceName = name,
                    serviceUuids = uuids,
                    aesKeyHex = savedByMac?.aesKeyHex.orEmpty(),
                    rawAdHex = rawAdHex,
                )
                if (parsed != null) {
                    val effectiveSaved = TpmsProtocolParser.resolveSavedSensor(savedSensors, address, parsed.sensorId) ?: savedByMac
                    val withMeta = parsed.copy(
                        deviceAddress = address,
                        rssi = result.rssi,
                        timestampMs = now,
                    )
                    decodedAdv = true
                    previewHex = data.take(31).joinToString(" ") { "%02X".format(Locale.US, it) }
                    previewLen = data.size
                    previewCompanyId = companyId
                    // Keep preview reading uncalibrated/raw so mapping dialog & ViewModel apply trim offsets exactly once.
                    previewReading = withMeta
                    val calibrated = if (effectiveSaved != null && effectiveSaved.enabled) {
                        TpmsProtocolParser.applySensorCalibration(withMeta, effectiveSaved, address)
                    } else {
                        null
                    }
                    val hasTrim = effectiveSaved != null &&
                        (effectiveSaved.pressureOffsetPsi != 0.0 || effectiveSaved.tempOffsetC != 0.0)
                    _debugPackets.tryEmit(
                        TpmsDebugPacket(
                            id = nextDebugPacketId.getAndIncrement(),
                            timestampMs = now,
                            sourceType = "MFG",
                            deviceName = effectiveSaved?.name?.takeIf { rawName == null } ?: name,
                            deviceAddress = address,
                            rssi = result.rssi,
                            companyId = companyId,
                            serviceUuids = uuids,
                            payloadHex = previewHex,
                            rawAdHex = rawAdHex,
                            byteCount = data.size,
                            mappedPosition = effectiveSaved?.position,
                            mappedName = effectiveSaved?.name,
                            profileUsed = effectiveSaved?.decoderProfile ?: forcedProfile,
                            decodedOk = true,
                            decoderUsed = withMeta.decoderUsed,
                            rawPsi = withMeta.pressurePsi,
                            rawTempC = withMeta.temperatureC,
                            calibratedPsi = calibrated?.pressurePsi,
                            calibratedTempC = calibrated?.temperatureC,
                            batteryPct = withMeta.batteryPct,
                            sensorId = withMeta.sensorId,
                            isLeaking = withMeta.isLeaking,
                            note = when {
                                effectiveSaved == null -> "Unmapped"
                                !effectiveSaved.enabled -> "Paused"
                                hasTrim -> "Trimmed"
                                else -> "Live OK"
                            },
                        )
                    )
                    if (calibrated != null) {
                        _readings.tryEmit(calibrated)
                        emitLog(
                            "ADV ${effectiveSaved?.name ?: "TPMS"} [${calibrated.decoderUsed}]: ${calibrated.position.shortLabel} ${"%.1f".format(Locale.US, calibrated.pressurePsi)} PSI · ${calibrated.temperatureC.toInt()}°C"
                        )
                        if (_connectionStatus.value == TpmsConnectionStatus.SCANNING) {
                            _connectionStatus.value = TpmsConnectionStatus.CONNECTED_BLE
                            _statusMessage.value = "Receiving live data from mapped TPMS sensor(s)."
                        }
                    }
                    break
                } else if (data.isNotEmpty()) {
                    val encFfe0 = TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                        bytes = data,
                        companyId = companyId,
                        deviceAddress = address,
                        serviceUuids = uuids,
                        rawAdHex = rawAdHex,
                    )
                    if (encFfe0 != null) hasKnownMfgSignature = true
                    val isInteresting = savedByMac != null || isTpms || hasKnownMfgSignature
                    val throttleKey = "MFG|$address|$companyId"
                    val prevAt = lastUnmappedDebugEmitMs[throttleKey] ?: 0L
                    if (isInteresting || now - prevAt >= 2_000L) {
                        lastUnmappedDebugEmitMs[throttleKey] = now
                        val hexStr = data.take(31).joinToString(" ") { "%02X".format(Locale.US, it) }
                        val hasFfe0 = uuids.any { it.contains("ffe0", ignoreCase = true) }
                        val encNote = encFfe0?.let { enc ->
                            val userKey = savedByMac?.aesKeyHex.orEmpty()
                            if (TpmsProtocolParser.normalizeAes128KeyHex(userKey).length == 32) {
                                val plainHex = TpmsProtocolParser.tryDecryptFfe0Aes128Block(enc.cipherBlockBytes, userKey, address)?.second
                                if (plainHex != null) "AES plaintext (16B): $plainHex" else "Encrypted 0xFFE0 MAC+16B · AES key invalid"
                            } else {
                                "Encrypted 0xFFE0 MAC+16B AES-128 block · cipher=${enc.cipherBlockHex}"
                            }
                        }
                        _debugPackets.tryEmit(
                            TpmsDebugPacket(
                                id = nextDebugPacketId.getAndIncrement(),
                                timestampMs = now,
                                sourceType = "MFG",
                                deviceName = savedByMac?.name?.takeIf { rawName == null } ?: name,
                                deviceAddress = address,
                                rssi = result.rssi,
                                companyId = companyId,
                                serviceUuids = uuids,
                                payloadHex = hexStr,
                                rawAdHex = rawAdHex,
                                byteCount = data.size,
                                mappedPosition = savedByMac?.position,
                                mappedName = savedByMac?.name,
                                profileUsed = savedByMac?.decoderProfile ?: forcedProfile,
                                decodedOk = false,
                                note = when {
                                    encNote != null -> encNote
                                    hasFfe0 && savedByMac != null -> "No open match · 0xFFE0 (${data.size}B)"
                                    savedByMac != null -> "No match (${data.size}B) for ${savedByMac.decoderProfile.label}"
                                    hasKnownMfgSignature -> "Known TPMS sig · undecoded (${data.size}B)"
                                    else -> "Unmatched (${data.size}B)"
                                },
                            )
                        )
                    }
                }
            }
        }

        // 2. Service-data advertisements — attempt decode across ALL service UUIDs
        val serviceDataMap = record?.serviceData
        if (!decodedAdv && !serviceDataMap.isNullOrEmpty()) {
            for ((parcelUuid, bytes) in serviceDataMap) {
                if (bytes == null || bytes.isEmpty()) continue
                if (bytes.size > previewLen) {
                    previewHex = bytes.take(31).joinToString(" ") { "%02X".format(Locale.US, it) }
                    previewLen = bytes.size
                    previewCompanyId = null
                }
                val svcUuidStr = parcelUuid?.uuid?.toString().orEmpty()
                val parsed = TpmsProtocolParser.parseServiceDataAdvertisement(
                    bytes = bytes,
                    deviceAddress = address,
                    forcedProfile = forcedProfile,
                    deviceName = name,
                    serviceUuid = svcUuidStr,
                )
                if (parsed != null) {
                    val effectiveSaved = TpmsProtocolParser.resolveSavedSensor(savedSensors, address, parsed.sensorId) ?: savedByMac
                    val withMeta = parsed.copy(
                        deviceAddress = address,
                        rssi = result.rssi,
                        timestampMs = now,
                    )
                    decodedAdv = true
                    previewHex = bytes.take(31).joinToString(" ") { "%02X".format(Locale.US, it) }
                    previewLen = bytes.size
                    previewCompanyId = null
                    previewReading = withMeta
                    val calibrated = if (effectiveSaved != null && effectiveSaved.enabled) {
                        TpmsProtocolParser.applySensorCalibration(withMeta, effectiveSaved, address)
                    } else {
                        null
                    }
                    val hasTrim = effectiveSaved != null &&
                        (effectiveSaved.pressureOffsetPsi != 0.0 || effectiveSaved.tempOffsetC != 0.0)
                    _debugPackets.tryEmit(
                        TpmsDebugPacket(
                            id = nextDebugPacketId.getAndIncrement(),
                            timestampMs = now,
                            sourceType = "SVC",
                            deviceName = effectiveSaved?.name?.takeIf { rawName == null } ?: name,
                            deviceAddress = address,
                            rssi = result.rssi,
                            companyId = null,
                            serviceUuids = (listOfNotNull(svcUuidStr.takeIf { it.isNotBlank() }) + uuids).distinct(),
                            payloadHex = previewHex,
                            rawAdHex = rawAdHex,
                            byteCount = bytes.size,
                            mappedPosition = effectiveSaved?.position,
                            mappedName = effectiveSaved?.name,
                            profileUsed = effectiveSaved?.decoderProfile ?: forcedProfile,
                            decodedOk = true,
                            decoderUsed = withMeta.decoderUsed,
                            rawPsi = withMeta.pressurePsi,
                            rawTempC = withMeta.temperatureC,
                            calibratedPsi = calibrated?.pressurePsi,
                            calibratedTempC = calibrated?.temperatureC,
                            batteryPct = withMeta.batteryPct,
                            sensorId = withMeta.sensorId,
                            isLeaking = withMeta.isLeaking,
                            note = when {
                                effectiveSaved == null -> "Unmapped"
                                !effectiveSaved.enabled -> "Paused"
                                hasTrim -> "Trimmed"
                                else -> "Live OK"
                            },
                        )
                    )
                    if (calibrated != null) {
                        _readings.tryEmit(calibrated)
                        emitLog(
                            "SVC ${effectiveSaved?.name ?: "TPMS"} [${calibrated.decoderUsed}]: ${calibrated.position.shortLabel} ${"%.1f".format(Locale.US, calibrated.pressurePsi)} PSI · ${calibrated.temperatureC.toInt()}°C"
                        )
                        if (_connectionStatus.value == TpmsConnectionStatus.SCANNING) {
                            _connectionStatus.value = TpmsConnectionStatus.CONNECTED_BLE
                            _statusMessage.value = "Receiving live data from mapped TPMS sensor(s)."
                        }
                    }
                    break
                } else {
                    val isInteresting = savedByMac != null || isTpms || hasKnownMfgSignature
                    val throttleKey = "SVC|$address|$svcUuidStr"
                    val prevAt = lastUnmappedDebugEmitMs[throttleKey] ?: 0L
                    if (isInteresting || now - prevAt >= 2_000L) {
                        lastUnmappedDebugEmitMs[throttleKey] = now
                        val hexStr = bytes.take(31).joinToString(" ") { "%02X".format(Locale.US, it) }
                        _debugPackets.tryEmit(
                            TpmsDebugPacket(
                                id = nextDebugPacketId.getAndIncrement(),
                                timestampMs = now,
                                sourceType = "SVC",
                                deviceName = savedByMac?.name?.takeIf { rawName == null } ?: name,
                                deviceAddress = address,
                                rssi = result.rssi,
                                companyId = null,
                                serviceUuids = (listOfNotNull(svcUuidStr.takeIf { it.isNotBlank() }) + uuids).distinct(),
                                payloadHex = hexStr,
                                rawAdHex = rawAdHex,
                                byteCount = bytes.size,
                                mappedPosition = savedByMac?.position,
                                mappedName = savedByMac?.name,
                                profileUsed = savedByMac?.decoderProfile ?: forcedProfile,
                                decodedOk = false,
                                note = if (savedByMac != null) {
                                    "No match (${bytes.size}B) for ${savedByMac.decoderProfile.label}"
                                } else {
                                    "Unmatched (${bytes.size}B)"
                                },
                            )
                        )
                    }
                }
            }
        }

        val savedMatch = previewReading?.let {
            TpmsProtocolParser.resolveSavedSensor(savedSensors, address, it.sensorId)
        } ?: savedByMac
        if (!decodedAdv && savedMatch != null && savedMatch.enabled && !savedMatch.isReceiverGatt && (previewHex.isNotEmpty() || rawAdHex.isNotEmpty())) {
            val prevLog = lastUndecodedLogMs[address] ?: 0L
            if (now - prevLog >= 5_000L) {
                lastUndecodedLogMs[address] = now
                val cidHint = (previewCompanyId ?: mfgIds.firstOrNull())?.let { "cid=0x%04X".format(Locale.US, it) } ?: "svc"
                val uuidHint = uuids.take(3).joinToString(",") { it.substringAfter("0000").take(4).uppercase(Locale.US) }
                    .takeIf { it.isNotEmpty() }?.let { " uuid=$it" }.orEmpty()
                val previewBytes = previewHex.split(Regex("\\s+")).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
                val encFrame = TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                    bytes = previewBytes,
                    companyId = previewCompanyId ?: mfgIds.firstOrNull(),
                    deviceAddress = address,
                    serviceUuids = uuids,
                    rawAdHex = rawAdHex,
                )
                val encHint = when {
                    encFrame != null -> " [ENCRYPTED 0xFFE0 MAC+16B cipher=${encFrame.cipherBlockHex}]"
                    uuids.any { it.contains("ffe0", ignoreCase = true) } -> " [0xFFE0 undecoded]"
                    else -> ""
                }
                val shownHex = previewHex.ifEmpty { rawAdHex }
                emitLog("RAW-UNDECODED ${savedMatch.name} (${savedMatch.position.shortLabel}, mac=$address, $cidHint$uuidHint, profile=${savedMatch.decoderProfile.name})$encHint: $shownHex")
            }
        }
        // Generic FFE0/FFF0 UUIDs are common on passive sensors and unrelated BLE devices.
        // Only treat a device as a GATT receiver bridge automatically if it exposes a dedicated
        // bridge UUID without passive TPMS advertisement data, or was explicitly saved as one.
        val isReceiverGatt = (!decodedAdv && hasDedicatedBridgeUuid) || (savedMatch?.isReceiverGatt == true)

        val likelyTpmsNow = isTpms || decodedAdv || hasKnownMfgSignature
        val shouldInclude = likelyTpmsNow || savedMatch != null || showAllNearbyBle
        if (shouldInclude) {
            val item = DiscoveredTpmsDevice(
                id = address,
                name = savedMatch?.name?.takeIf { rawName == null } ?: name,
                address = address,
                rssi = result.rssi,
                isAdvertisementSensor = decodedAdv,
                isReceiverGatt = isReceiverGatt,
                serviceUuids = uuids,
                mfgCompanyIds = mfgIds,
                rawPreviewHex = previewHex,
                isLikelyTpms = likelyTpmsNow,
                lastSeenMs = now,
                previewPsi = previewReading?.pressurePsi,
                previewTempC = previewReading?.temperatureC,
                previewBatteryPct = previewReading?.batteryPct,
                previewSensorId = previewReading?.sensorId.orEmpty(),
                previewDecoder = previewReading?.decoderUsed.orEmpty(),
                packetCount = 1,
                previewCompanyId = previewCompanyId,
                rawAdHex = rawAdHex,
            )
            _discoveredDevices.update { prev ->
                val existing = prev.firstOrNull { it.address.equals(address, ignoreCase = true) }
                val merged = if (existing != null) {
                    val keepNewHex = item.isAdvertisementSensor ||
                        existing.rawPreviewHex.isEmpty() ||
                        (item.rawPreviewHex.isNotEmpty() && !existing.isAdvertisementSensor && item.rawPreviewHex.length >= existing.rawPreviewHex.length)
                    val keepNewAd = existing.rawAdHex.isEmpty() || item.rawAdHex.length >= existing.rawAdHex.length
                    // Only clear a valid decoded preview when a payload of the SAME frame length and company ID
                    // changes and stops decoding — never let alternating SCAN_RSP/status frames trigger FORMAT?.
                    val sameFrameSlot = item.rawPreviewHex.length == existing.rawPreviewHex.length &&
                        (item.previewCompanyId == existing.previewCompanyId || existing.previewCompanyId == null)
                    val clearStalePreview = savedMatch != null &&
                        !item.isAdvertisementSensor &&
                        keepNewHex &&
                        item.rawPreviewHex.isNotEmpty() &&
                        item.rawPreviewHex != existing.rawPreviewHex &&
                        (!existing.isAdvertisementSensor || sameFrameSlot)
                    item.copy(
                        isAdvertisementSensor = item.isAdvertisementSensor || (!clearStalePreview && existing.isAdvertisementSensor),
                        isReceiverGatt = item.isReceiverGatt || existing.isReceiverGatt,
                        isLikelyTpms = item.isLikelyTpms || existing.isLikelyTpms,
                        rawPreviewHex = if (keepNewHex) item.rawPreviewHex else existing.rawPreviewHex,
                        previewCompanyId = if (keepNewHex) item.previewCompanyId ?: existing.previewCompanyId else existing.previewCompanyId,
                        rawAdHex = if (keepNewAd) item.rawAdHex else existing.rawAdHex,
                        serviceUuids = (existing.serviceUuids + item.serviceUuids).distinct(),
                        mfgCompanyIds = (existing.mfgCompanyIds + item.mfgCompanyIds).distinct(),
                        previewPsi = if (clearStalePreview) null else item.previewPsi ?: existing.previewPsi,
                        previewTempC = if (clearStalePreview) null else item.previewTempC ?: existing.previewTempC,
                        previewBatteryPct = if (clearStalePreview) null else item.previewBatteryPct ?: existing.previewBatteryPct,
                        previewSensorId = if (clearStalePreview) "" else item.previewSensorId.ifEmpty { existing.previewSensorId },
                        previewDecoder = if (clearStalePreview) "" else item.previewDecoder.ifEmpty { existing.previewDecoder },
                        packetCount = existing.packetCount + 1,
                    )
                } else {
                    item
                }
                (prev.filterNot { it.address.equals(address, ignoreCase = true) } + merged)
                    .sortedWith(
                        compareByDescending<DiscoveredTpmsDevice> {
                            TpmsProtocolParser.resolveSavedSensor(savedSensors, it.address, it.previewSensorId) != null
                        }
                            .thenByDescending { it.isAdvertisementSensor }
                            .thenByDescending { it.isLikelyTpms }
                            .thenByDescending { it.rssi ?: -120 }
                    )
                    .take(MAX_DISCOVERED_DEVICES)
            }

            // Auto-relink enabled saved dedicated GATT receiver seen during passive scan
            if (savedMatch != null &&
                savedMatch.enabled &&
                savedMatch.isReceiverGatt &&
                !decodedAdv &&
                !userRequestedDisconnect &&
                activeGatt == null &&
                _connectionStatus.value == TpmsConnectionStatus.SCANNING &&
                autoRelinkInFlight.compareAndSet(false, true)
            ) {
                _connectionStatus.value = TpmsConnectionStatus.CONNECTING
                _statusMessage.value = "Found saved TPMS receiver ${savedMatch.name} — auto-linking…"
                scope.launch {
                    try {
                        connectReceiver(item, isAutoRelink = true)
                    } finally {
                        autoRelinkInFlight.set(false)
                    }
                }
            }
        }
    }

    /**
     * Resolves saved wheel mapping & applies user calibration offsets once inside the client
     * so downstream consumers receive calibrated readings (returns null when sensor is disabled).
     */
    private fun applySavedMappingAndCalibration(
        raw: TpmsSensorReading,
        deviceAddress: String,
        requireExplicitMapping: Boolean = false,
    ): TpmsSensorReading? {
        val saved = TpmsProtocolParser.resolveSavedSensor(savedSensors, deviceAddress, raw.sensorId)
            ?: return if (requireExplicitMapping) null else raw.copy(deviceAddress = deviceAddress)
        if (!saved.enabled) return null
        return TpmsProtocolParser.applySensorCalibration(raw, saved, deviceAddress)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            runCatching {
                if (activeGatt !== gatt) return
                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        if (status != BluetoothGatt.GATT_SUCCESS) {
                            _connectionStatus.value = TpmsConnectionStatus.ERROR
                            _statusMessage.value = "TPMS GATT connection failed (${formatDisconnectStatus(status)})."
                            handleUnexpectedDisconnect(gatt, status)
                            return
                        }
                        runCatching { gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
                        emitLog("SYS: TPMS GATT connected (${gatt.device?.address ?: "?"}), discovering services…")
                        val started = runCatching { gatt.discoverServices() }.getOrDefault(false)
                        if (!started) {
                            _connectionStatus.value = TpmsConnectionStatus.ERROR
                            _statusMessage.value = "TPMS service discovery could not start."
                            handleUnexpectedDisconnect(gatt, status)
                        }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        connectTimeoutJob?.cancel()
                        connectTimeoutJob = null
                        clearGattQueue()
                        val reason = formatDisconnectStatus(status)
                        emitLog("SYS: TPMS GATT disconnected ($reason)")
                        if (activeGatt === gatt) {
                            closeGattSafely(gatt, refresh = status == 133)
                            activeGatt = null
                        }
                        _linkedReceiverAddress.value = null
                        val wasProbe = isGattProbeOnly
                        isGattProbeOnly = false
                        val relinkTarget = lastReceiverDevice
                        if (wasProbe) {
                            val svcCount = _gattServices.value.size
                            _gattProbeStatus.value = if (svcCount > 0) {
                                "GATT probe finished ($svcCount service(s) read) · $reason. Resumed passive BLE scan."
                            } else {
                                "GATT probe ended: $reason. Sensor may be passive-only or sleeping — resumed BLE scan."
                            }
                            if (_connectionStatus.value == TpmsConnectionStatus.CONNECTED_BLE ||
                                _connectionStatus.value == TpmsConnectionStatus.CONNECTING
                            ) {
                                _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                            }
                            startScan(clearPrevious = false)
                        } else if (!userRequestedDisconnect && relinkTarget != null) {
                            _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                            _statusMessage.value = "$reason — will auto-relink."
                            scheduleAutoRelink(relinkTarget, reason)
                        } else {
                            if (_connectionStatus.value == TpmsConnectionStatus.CONNECTED_BLE ||
                                _connectionStatus.value == TpmsConnectionStatus.CONNECTING
                            ) {
                                _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                            }
                            _statusMessage.value = "TPMS receiver disconnected."
                        }
                    }
                }
            }.onFailure { err ->
                emitLog("SYS: GATT callback error (conn): ${err.message ?: err.javaClass.simpleName}")
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            runCatching {
                if (activeGatt !== gatt) return
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    connectTimeoutJob?.cancel()
                    connectTimeoutJob = null
                    _connectionStatus.value = TpmsConnectionStatus.ERROR
                    _statusMessage.value = "TPMS service discovery failed ($status)."
                    emitLog("SYS: TPMS service discovery failed (status=$status)")
                    runCatching { refreshGattCache(gatt) }
                    handleUnexpectedDisconnect(gatt, status)
                    return
                }

                clearGattQueue()
                val addr = gatt.device?.address ?: "GATT"
                val preferredOrder = listOf(SERVICE_TPMS_FBB0, SERVICE_HM10_FFE0, SERVICE_OBD_FFF0, SERVICE_NORDIC_UART, SERVICE_BATTERY_180F)
                val allServices = gatt.services.orEmpty()
                emitLog("GATT-TABLE $addr (${allServices.size} services):")
                val serviceSnapshots = mutableListOf<com.example.openobd.domain.tpms.GattServiceSnapshot>()
                for (svc in allServices) {
                    val svcTag = svc.uuid?.let(::shortUuid) ?: "?"
                    val charSnaps = svc.characteristics.orEmpty().map { ch ->
                        com.example.openobd.domain.tpms.GattCharSnapshot(
                            uuid = ch.uuid?.let(::shortUuid) ?: "?",
                            propsLabel = formatProps(ch.properties),
                        )
                    }
                    serviceSnapshots.add(
                        com.example.openobd.domain.tpms.GattServiceSnapshot(
                            serviceUuid = svcTag,
                            characteristics = charSnaps,
                        )
                    )
                    val charsSummary = charSnaps.joinToString(", ") { "${it.uuid}[${it.propsLabel}]" }.ifEmpty { "none" }
                    emitLog("GATT-SVC $svcTag: $charsSummary")
                }
                _gattServices.value = serviceSnapshots

                val prioritizedServices = allServices.sortedBy { svc ->
                    val idx = preferredOrder.indexOf(svc.uuid)
                    if (idx >= 0) idx else preferredOrder.size
                }
                val customServices = prioritizedServices.filter {
                    it.uuid != SERVICE_GAP_1800 && it.uuid != SERVICE_GATT_1801
                }

                val notifyChars = customServices
                    .flatMap { it.characteristics.orEmpty() }
                    .filter {
                        (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                            (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                    }
                    .take(MAX_NOTIFY_CHARS)

                val readChars = customServices
                    .flatMap { it.characteristics.orEmpty() }
                    .filter { (it.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0 }
                    .take(MAX_READ_CHARS)

                if (notifyChars.isEmpty() && readChars.isEmpty()) {
                    connectTimeoutJob?.cancel()
                    connectTimeoutJob = null
                    val wasProbe = isGattProbeOnly
                    isGattProbeOnly = false
                    _connectionStatus.value = TpmsConnectionStatus.ERROR
                    _statusMessage.value = "No readable/notify GATT service on TPMS device — use passive BLE scan (Map)."
                    emitLog("SYS: No notify/read characteristics found on $addr")
                    closeActiveGattOnly()
                    if (wasProbe) {
                        _gattProbeStatus.value = "No notify/read GATT services on $addr — use passive BLE scan."
                        startScan(clearPrevious = false)
                    }
                    return
                }

                synchronized(gattOpQueue) {
                    subscribedNotifyCount = notifyChars.size
                    notifyChars.forEach { gattOpQueue.addLast(GattOp.EnableNotify(it)) }
                    readChars.forEach { gattOpQueue.addLast(GattOp.ReadChar(it)) }
                }
                emitLog("SYS: Queued ${notifyChars.size} notify/indicate + ${readChars.size} read GATT ops on $addr")
                if (notifyChars.isEmpty()) {
                    markGattConnectedReady(gatt, "Connected to TPMS GATT — reading ${readChars.size} characteristics…")
                }
                drainGattQueue(gatt)
            }.onFailure { err ->
                emitLog("SYS: GATT callback error (services): ${err.message ?: err.javaClass.simpleName}")
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (activeGatt !== gatt) return
            runCatching {
                awaitingCccdWrite = false
                val label = formatCharLabel(descriptor.characteristic)
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    completedNotifyCount++
                    emitLog("SYS: CCCD OK for $label ($completedNotifyCount/$subscribedNotifyCount)")
                    markGattConnectedReady(
                        gatt,
                        "Connected to TPMS GATT ($completedNotifyCount/$subscribedNotifyCount streams) — awaiting packets.",
                    )
                } else {
                    emitLog("SYS: CCCD error status=$status for $label")
                }
            }.onFailure { err ->
                emitLog("SYS: GATT callback error (cccd): ${err.message ?: err.javaClass.simpleName}")
            }
            runCatching { finishCurrentGattOpAndContinue(gatt) }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (activeGatt !== gatt) return
            runCatching {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    @Suppress("DEPRECATION")
                    characteristic.value?.let {
                        handleBytes(it, gatt.device?.address ?: "GATT", characteristic, isRead = true)
                    }
                } else {
                    emitLog("SYS: GATT-RD ${formatCharLabel(characteristic)} status=$status")
                }
            }.onFailure { err ->
                emitLog("SYS: GATT callback error (read-legacy): ${err.message ?: err.javaClass.simpleName}")
            }
            runCatching { finishCurrentGattOpAndContinue(gatt) }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (activeGatt !== gatt) return
            runCatching {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    handleBytes(value, gatt.device?.address ?: "GATT", characteristic, isRead = true)
                } else {
                    emitLog("SYS: GATT-RD ${formatCharLabel(characteristic)} status=$status")
                }
            }.onFailure { err ->
                emitLog("SYS: GATT callback error (read): ${err.message ?: err.javaClass.simpleName}")
            }
            runCatching { finishCurrentGattOpAndContinue(gatt) }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (activeGatt !== gatt) return
            runCatching {
                @Suppress("DEPRECATION")
                characteristic.value?.let {
                    handleBytes(it, gatt.device?.address ?: "GATT", characteristic, isRead = false)
                }
            }.onFailure { err ->
                emitLog("SYS: GATT callback error (notify-legacy): ${err.message ?: err.javaClass.simpleName}")
            }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            if (activeGatt !== gatt) return
            runCatching {
                handleBytes(value, gatt.device?.address ?: "GATT", characteristic, isRead = false)
            }.onFailure { err ->
                emitLog("SYS: GATT callback error (notify): ${err.message ?: err.javaClass.simpleName}")
            }
        }
    }

    private fun handleBytes(
        bytes: ByteArray,
        sourceAddress: String,
        characteristic: BluetoothGattCharacteristic? = null,
        isRead: Boolean = false,
    ) {
        if (bytes.isEmpty()) return
        val chrUuid = characteristic?.uuid
        val svcUuid = characteristic?.service?.uuid
        val chrTag = if (svcUuid != null && chrUuid != null) "${shortUuid(svcUuid)}/${shortUuid(chrUuid)}" else "GATT"
        val prefix = if (isRead) "GATT-RD" else "GATT-NTF"
        if (svcUuid != null && chrUuid != null) {
            val sTag = shortUuid(svcUuid)
            val cTag = shortUuid(chrUuid)
            val preview = bytes.take(12).joinToString(" ") { "%02X".format(Locale.US, it) }
            _gattServices.value = _gattServices.value.map { svc ->
                if (svc.serviceUuid != sTag) svc else svc.copy(
                    characteristics = svc.characteristics.map { ch ->
                        if (ch.uuid != cTag) ch else ch.copy(
                            cccdEnabled = ch.cccdEnabled || !isRead,
                            readCount = if (isRead) ch.readCount + 1 else ch.readCount,
                            notifyCount = if (!isRead) ch.notifyCount + 1 else ch.notifyCount,
                            lastHex = preview,
                        )
                    }
                )
            }
        }

        // Explicit standard BLE Battery Level characteristic (0x2A19)
        if (chrUuid == CHAR_BATTERY_LEVEL_2A19 && bytes.size == 1) {
            val pct = bytes[0].toInt() and 0xFF
            emitLog("$prefix $chrTag (1B): battery=${pct}%")
            return
        }

        if (TpmsProtocolParser.isLikelyAsciiLine(bytes)) {
            val text = bytes.toString(Charsets.UTF_8)
            if (isRead) {
                emitLog("$prefix $chrTag (${bytes.size}B): ${formatHexAndAscii(bytes)}")
                TpmsProtocolParser.parseOpenHardwareLine(text.trim())
                    ?.let { applySavedMappingAndCalibration(it, sourceAddress) }
                    ?.let(_readings::tryEmit)
                return
            }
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
                emitLog("RX $chrTag: $line")
                TpmsProtocolParser.parseOpenHardwareLine(line)
                    ?.let { applySavedMappingAndCalibration(it, sourceAddress) }
                    ?.let(_readings::tryEmit)
            }
            return
        }

        val savedMatch = TpmsProtocolParser.resolveSavedSensor(savedSensors, sourceAddress)
        val parsed = TpmsProtocolParser.parseManufacturerAdvertisement(
            bytes = bytes,
            deviceAddress = sourceAddress,
            forcedProfile = savedMatch?.decoderProfile ?: TpmsDecoderProfile.AUTO,
            serviceUuids = listOfNotNull(svcUuid?.toString(), chrUuid?.toString()),
        ) ?: TpmsProtocolParser.parseServiceDataAdvertisement(
            bytes = bytes,
            deviceAddress = sourceAddress,
            forcedProfile = savedMatch?.decoderProfile ?: TpmsDecoderProfile.AUTO,
            serviceUuid = svcUuid?.toString().orEmpty(),
        )
        if (parsed != null) {
            val reading = applySavedMappingAndCalibration(
                raw = parsed,
                deviceAddress = sourceAddress,
                requireExplicitMapping = true,
            )
            _debugPackets.tryEmit(
                TpmsDebugPacket(
                    id = nextDebugPacketId.getAndIncrement(),
                    timestampMs = System.currentTimeMillis(),
                    sourceType = prefix,
                    deviceName = savedMatch?.name ?: chrTag,
                    deviceAddress = sourceAddress,
                    rssi = null,
                    companyId = null,
                    serviceUuids = listOfNotNull(svcUuid?.toString(), chrUuid?.toString()),
                    payloadHex = bytes.take(48).joinToString(" ") { "%02X".format(Locale.US, it) },
                    byteCount = bytes.size,
                    mappedPosition = savedMatch?.position,
                    mappedName = savedMatch?.name,
                    profileUsed = savedMatch?.decoderProfile ?: TpmsDecoderProfile.AUTO,
                    decodedOk = true,
                    decoderUsed = parsed.decoderUsed,
                    rawPsi = parsed.pressurePsi,
                    rawTempC = parsed.temperatureC,
                    calibratedPsi = reading?.pressurePsi,
                    calibratedTempC = reading?.temperatureC,
                    batteryPct = parsed.batteryPct,
                    sensorId = parsed.sensorId,
                    isLeaking = parsed.isLeaking,
                    note = if (reading != null) "GATT OK · $chrTag" else "Unmapped GATT · $chrTag",
                )
            )
            if (reading != null) {
                emitLog("RX-BIN $chrTag [${reading.decoderUsed}]: ${reading.position.shortLabel} ${"%.1f".format(Locale.US, reading.pressurePsi)} PSI · ${reading.temperatureC.toInt()}°C | ${formatHexAndAscii(bytes)}")
                _readings.tryEmit(reading)
            } else {
                emitLog("$prefix-UNMAPPED $chrTag (${bytes.size}B) [${parsed.decoderUsed}]: ${formatHexAndAscii(bytes)}")
            }
        } else {
            val now = System.currentTimeMillis()
            val throttleKey = "$sourceAddress|$chrTag"
            val prev = lastUndecodedLogMs[throttleKey] ?: 0L
            if (isRead || now - prev >= 2_000L) {
                lastUndecodedLogMs[throttleKey] = now
                emitLog("$prefix-RAW $chrTag (${bytes.size}B): ${formatHexAndAscii(bytes)}")
                _debugPackets.tryEmit(
                    TpmsDebugPacket(
                        id = nextDebugPacketId.getAndIncrement(),
                        timestampMs = now,
                        sourceType = prefix,
                        deviceName = savedMatch?.name ?: chrTag,
                        deviceAddress = sourceAddress,
                        rssi = null,
                        companyId = null,
                        serviceUuids = listOfNotNull(svcUuid?.toString(), chrUuid?.toString()),
                        payloadHex = bytes.take(48).joinToString(" ") { "%02X".format(Locale.US, it) },
                        byteCount = bytes.size,
                        mappedPosition = savedMatch?.position,
                        mappedName = savedMatch?.name,
                        profileUsed = savedMatch?.decoderProfile ?: TpmsDecoderProfile.AUTO,
                        decodedOk = false,
                        note = "Raw GATT · $chrTag",
                    )
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(clearPrevious: Boolean = false) {
        userRequestedDisconnect = false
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
        if (clearPrevious) {
            _discoveredDevices.value = emptyList()
        }
        // Avoid redundant startScan() calls that trigger SCAN_FAILED_ALREADY_STARTED or Android's 5-starts/30s throttle.
        if (_isScanning.value && !clearPrevious) {
            if (_connectionStatus.value == TpmsConnectionStatus.DISCONNECTED ||
                _connectionStatus.value == TpmsConnectionStatus.ERROR
            ) {
                _connectionStatus.value = TpmsConnectionStatus.SCANNING
            }
            return
        }
        if (_isScanning.value && clearPrevious) {
            runCatching { scanner.stopScan(scanCallback) }
            _isScanning.value = false
        }
        _isScanning.value = true
        if (_connectionStatus.value != TpmsConnectionStatus.CONNECTED_BLE) {
            _connectionStatus.value = TpmsConnectionStatus.SCANNING
        }
        val apiNote = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isLocationEnabled()) {
            " (Turn on Location Services for Android 11 and older!)"
        } else {
            ""
        }
        _statusMessage.value = if (showAllNearbyBle) {
            "Scanning all nearby BLE devices & TPMS sensors…$apiNote"
        } else {
            "Scanning BLE broadcasts for TPMS valve sensors & receivers…$apiNote"
        }
        runCatching {
            val builder = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .setReportDelay(0L)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            scanner.startScan(null, builder.build(), scanCallback)
            if (continuousMonitorEnabled) {
                startScanRefreshWatchdog()
            }
        }.onFailure { err ->
            _isScanning.value = false
            _connectionStatus.value = TpmsConnectionStatus.ERROR
            _statusMessage.value = "Scan error: ${err.localizedMessage ?: "BLE failure"}"
        }
    }

    @SuppressLint("MissingPermission")
    private fun startScanRefreshWatchdog() {
        scanRefreshJob?.cancel()
        scanRefreshJob = scope.launch {
            while (continuousMonitorEnabled && !userRequestedDisconnect) {
                delay(SCAN_REFRESH_INTERVAL_MS)
                if (!continuousMonitorEnabled || userRequestedDisconnect || !_isScanning.value) break
                val scanner = bluetoothAdapter?.bluetoothLeScanner ?: break
                runCatching { scanner.stopScan(scanCallback) }
                delay(250L)
                if (!continuousMonitorEnabled || userRequestedDisconnect) break
                runCatching {
                    val builder = ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                        .setReportDelay(0L)
                        .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                    scanner.startScan(null, builder.build(), scanCallback)
                    emitLog("SYS: Continuous TPMS scan refreshed.")
                }
            }
        }
    }

    /**
     * Performs a safe single stop+250ms+start refresh cycle for periodic built-in BLE polling
     * without hitting Android's 5-starts/30s scan throttle (callers enforce >= 15s cadence).
     */
    @SuppressLint("MissingPermission")
    fun refreshPassiveScanOnce() {
        val scanner = bluetoothAdapter?.bluetoothLeScanner ?: return
        if (!hasBlePermissions() || bluetoothAdapter?.isEnabled != true) return
        if (!continuousMonitorEnabled || userRequestedDisconnect || activeGatt != null) return
        scope.launch {
            runCatching { scanner.stopScan(scanCallback) }
            delay(250L)
            if (userRequestedDisconnect || !continuousMonitorEnabled || activeGatt != null) return@launch
            runCatching {
                val builder = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                    .setReportDelay(0L)
                    .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                scanner.startScan(null, builder.build(), scanCallback)
                _isScanning.value = true
                if (_connectionStatus.value != TpmsConnectionStatus.CONNECTED_BLE) {
                    _connectionStatus.value = TpmsConnectionStatus.SCANNING
                }
                emitLog("SYS: Periodic built-in BLE scan refreshed.")
            }
        }
    }

    /**
     * Performs a one-shot read-only GATT service/characteristic probe on any discovered BLE
     * sensor MAC using the built-in Android adapter. Populates [gattServices] and resumes
     * passive BLE scanning automatically without saving it as a receiver bridge.
     */
    @SuppressLint("MissingPermission")
    fun probeGattReadOnly(address: String, label: String = "BLE Sensor") {
        val normMac = TpmsProtocolParser.normalizeTpmsAddressOrId(address)
        if (normMac == null || !normMac.contains(":")) {
            _gattProbeStatus.value = "Invalid MAC address for GATT probe: $address"
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _gattProbeStatus.value = "Turn on Bluetooth to run GATT probe on $normMac."
            return
        }
        if (!hasBlePermissions()) {
            _gattProbeStatus.value = "Bluetooth permission is required to probe $normMac."
            return
        }
        reconnectJob?.cancel()
        reconnectJob = null
        userRequestedDisconnect = false
        lastReceiverDevice = null
        isGattProbeOnly = true
        stopScan()
        closeActiveGattOnly()
        _gattServices.value = emptyList()
        _gattProbeStatus.value = "Probing GATT on $normMac ($label) via built-in BLE…"
        _connectionStatus.value = TpmsConnectionStatus.CONNECTING
        _statusMessage.value = "Probing GATT on $normMac…"
        runCatching {
            val remote = adapter.getRemoteDevice(normMac)
            val gatt = remote.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
                ?: throw IllegalStateException("Android Bluetooth stack returned null GATT handle")
            activeGatt = gatt
            connectTimeoutJob?.cancel()
            connectTimeoutJob = scope.launch {
                delay(GATT_CONNECT_TIMEOUT_MS)
                if (activeGatt === gatt && isGattProbeOnly && _gattServices.value.isEmpty()) {
                    isGattProbeOnly = false
                    clearGattQueue()
                    closeGattSafely(gatt, refresh = false)
                    activeGatt = null
                    _gattProbeStatus.value = "GATT probe timed out on $normMac (sensor likely broadcast-only / sleeping). Resumed passive BLE scan."
                    emitLog("SYS: GATT probe timed out on $normMac")
                    _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                    startScan(clearPrevious = false)
                }
            }
        }.onFailure { err ->
            isGattProbeOnly = false
            _gattProbeStatus.value = "GATT probe failed on $normMac: ${err.localizedMessage ?: "error"}"
            _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
            startScan(clearPrevious = false)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanRefreshJob?.cancel()
        scanRefreshJob = null
        if (!_isScanning.value) return
        _isScanning.value = false
        runCatching { bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        if (_connectionStatus.value == TpmsConnectionStatus.SCANNING) {
            _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
        }
    }

    @SuppressLint("MissingPermission")
    fun connectReceiver(device: DiscoveredTpmsDevice, isAutoRelink: Boolean = false) {
        if (isAutoRelink && (userRequestedDisconnect || activeGatt != null)) return
        if (device.isAdvertisementSensor && !device.isReceiverGatt) {
            _statusMessage.value = "${device.name} is a passive BLE sensor — map it to a wheel to monitor live."
            if (!_isScanning.value) startScan(clearPrevious = false)
            return
        }
        stopScan()
        if (!isAutoRelink) {
            reconnectJob?.cancel()
            reconnectJob = null
            userRequestedDisconnect = false
        }
        lastReceiverDevice = device
        closeActiveGattOnly()
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled) {
            _connectionStatus.value = TpmsConnectionStatus.ERROR
            _statusMessage.value = "Bluetooth is off. Enable Bluetooth to link ${device.name}."
            return
        }
        if (!hasBlePermissions()) {
            _statusMessage.value = "Bluetooth permission is required to link ${device.name}."
            return
        }
        val normMac = TpmsProtocolParser.normalizeTpmsAddressOrId(device.address)
        if (normMac == null || !normMac.contains(":")) {
            _statusMessage.value = "Saved ID ${device.address} listens passively via scan (no direct GATT MAC address)."
            startScan()
            return
        }
        _connectionStatus.value = TpmsConnectionStatus.CONNECTING
        _statusMessage.value = if (isAutoRelink) {
            "Auto-relinking ${device.name}…"
        } else {
            "Connecting to ${device.name}…"
        }
        runCatching {
            val remote = adapter.getRemoteDevice(normMac)
            val gatt = remote.connectGatt(
                context,
                false,
                gattCallback,
                if (isAutoRelink) BluetoothDevice.TRANSPORT_AUTO else BluetoothDevice.TRANSPORT_LE,
            )
            if (gatt == null) {
                throw IllegalStateException("Android Bluetooth stack returned null GATT handle")
            }
            activeGatt = gatt
            startConnectTimeoutWatchdog(device, gatt, isAutoRelink)
        }.onFailure { err ->
            connectTimeoutJob?.cancel()
            connectTimeoutJob = null
            _connectionStatus.value = TpmsConnectionStatus.ERROR
            _statusMessage.value = "Connect failed: ${err.localizedMessage ?: "GATT error"}"
            if (!userRequestedDisconnect && !isAutoRelink) {
                scheduleAutoRelink(device, err.localizedMessage ?: "Connect error")
            }
        }
    }

    private fun startConnectTimeoutWatchdog(
        device: DiscoveredTpmsDevice,
        gatt: BluetoothGatt,
        isAutoRelink: Boolean,
    ) {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = scope.launch {
            delay(GATT_CONNECT_TIMEOUT_MS)
            if (activeGatt === gatt && _connectionStatus.value == TpmsConnectionStatus.CONNECTING) {
                emitLog("SYS: GATT link timed out for ${device.name} (${device.address})")
                clearGattQueue()
                closeGattSafely(gatt, refresh = false)
                activeGatt = null
                _linkedReceiverAddress.value = null
                if (!isAutoRelink && savedSensors.any { !it.isReceiverGatt && it.enabled }) {
                    _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                    _statusMessage.value = "Timed out linking ${device.name} — resuming passive BLE scan for mapped sensors."
                    startScan(clearPrevious = false)
                } else {
                    _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                    _statusMessage.value = "Timed out linking ${device.name}. Valve sensors work passively via Scan BLE without linking."
                }
            }
        }
    }

    fun cancelPendingLinkAndScan() {
        userRequestedDisconnect = false
        reconnectJob?.cancel()
        reconnectJob = null
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        lastReceiverDevice = null
        closeActiveGattOnly()
        if (_connectionStatus.value == TpmsConnectionStatus.CONNECTING ||
            _connectionStatus.value == TpmsConnectionStatus.ERROR
        ) {
            _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
        }
        startScan(clearPrevious = false)
    }

    private fun handleUnexpectedDisconnect(gatt: BluetoothGatt, status: Int) {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        if (activeGatt === gatt) {
            closeGattSafely(gatt, refresh = status == 133)
            activeGatt = null
        }
        _linkedReceiverAddress.value = null
        val target = lastReceiverDevice
        if (!userRequestedDisconnect && target != null) {
            scheduleAutoRelink(target, formatDisconnectStatus(status))
        }
    }

    private fun scheduleAutoRelink(device: DiscoveredTpmsDevice, reason: String) {
        if (reconnectJob?.isActive == true || userRequestedDisconnect) return
        reconnectJob = scope.launch {
            val backoffsMs = listOf(1_500L, 3_000L, 5_000L)
            for ((idx, waitMs) in backoffsMs.withIndex()) {
                if (userRequestedDisconnect) return@launch
                _statusMessage.value = "$reason — relinking ${device.name} (${idx + 1}/${backoffsMs.size})…"
                delay(waitMs)
                if (userRequestedDisconnect) return@launch
                if (_connectionStatus.value == TpmsConnectionStatus.CONNECTED_BLE) return@launch
                connectReceiver(device, isAutoRelink = true)
                val deadline = System.currentTimeMillis() + GATT_CONNECT_TIMEOUT_MS + 1_000L
                while (System.currentTimeMillis() < deadline) {
                    if (userRequestedDisconnect) return@launch
                    val st = _connectionStatus.value
                    if (st == TpmsConnectionStatus.CONNECTED_BLE) return@launch
                    if (st == TpmsConnectionStatus.ERROR || st == TpmsConnectionStatus.DISCONNECTED) break
                    delay(350L)
                }
            }
            if (!userRequestedDisconnect && _connectionStatus.value == TpmsConnectionStatus.CONNECTING) {
                connectTimeoutJob?.cancel()
                connectTimeoutJob = null
                lastReceiverDevice = null
                closeActiveGattOnly()
                _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
                if (savedSensors.any { !it.isReceiverGatt && it.enabled }) {
                    _statusMessage.value = "Could not link ${device.name} — resumed passive BLE scan for mapped sensors."
                    startScan(clearPrevious = false)
                } else {
                    _statusMessage.value = "Could not link ${device.name}. Check power/range or use Scan BLE for passive sensors."
                }
            } else if (!userRequestedDisconnect && _connectionStatus.value != TpmsConnectionStatus.CONNECTED_BLE) {
                lastReceiverDevice = null
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeActiveGattOnly(closeImmediately: Boolean = false) {
        connectTimeoutJob?.cancel()
        connectTimeoutJob = null
        val old = activeGatt
        activeGatt = null
        clearGattQueue()
        _linkedReceiverAddress.value = null
        _gattServices.value = emptyList()
        synchronized(asciiBuffer) { asciiBuffer.clear() }
        if (old != null) {
            closeGattSafely(old, refresh = false, closeImmediately = closeImmediately)
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattSafely(gatt: BluetoothGatt, refresh: Boolean, closeImmediately: Boolean = false) {
        runCatching { gatt.disconnect() }
        if (refresh) refreshGattCache(gatt)
        if (closeImmediately) {
            runCatching { gatt.close() }
        } else {
            // Launch per-handle cleanup without cancelling any prior handle's pending close()
            scope.launch {
                delay(100L)
                runCatching { gatt.close() }
            }
        }
    }

    private fun refreshGattCache(gatt: BluetoothGatt) {
        runCatching {
            val method = gatt.javaClass.getMethod("refresh")
            method.invoke(gatt)
        }
    }

    private fun formatDisconnectStatus(status: Int): String = when (status) {
        0 -> "TPMS link closed"
        8 -> "TPMS supervision timeout (status=8) — sensor out of range or sleeping"
        19 -> "TPMS device dropped link (status=19)"
        22 -> "Phone ended TPMS link (status=22)"
        133 -> "Android BLE GATT error (status=133)"
        else -> "TPMS disconnected (status=$status)"
    }

    @SuppressLint("MissingPermission")
    fun disconnect(closeImmediately: Boolean = false) {
        userRequestedDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        lastReceiverDevice = null
        stopScan()
        closeActiveGattOnly(closeImmediately = closeImmediately)
        if (_connectionStatus.value == TpmsConnectionStatus.CONNECTED_BLE ||
            _connectionStatus.value == TpmsConnectionStatus.CONNECTING
        ) {
            _connectionStatus.value = TpmsConnectionStatus.DISCONNECTED
        }
    }

    fun release() {
        disconnect(closeImmediately = true)
        scanRefreshJob?.cancel()
        connectTimeoutJob?.cancel()
        closeJob?.cancel()
        scope.cancel()
    }
}
