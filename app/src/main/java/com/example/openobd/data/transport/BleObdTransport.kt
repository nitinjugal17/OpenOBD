package com.example.openobd.data.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.os.Build
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID

/**
 * Hardened BLE GATT transport supporting Konnwei (FFF0), HM-10 (FFE0), Nordic UART (6E400001),
 * and automatic fallback to any custom WRITE/WRITE_NO_RESPONSE + NOTIFY service.
 *
 * Stability hardening for Konnwei KW90x / KDIAG / SK201 clones:
 * - Serializes writes with a Mutex so overlapping calls never clobber writeDeferred.
 * - Requests high connection priority & larger MTU (with safe 20-byte fallback).
 * - Automatically retries an alternate supported write type (DEFAULT vs NO_RESPONSE)
 *   if a clone stalls or rejects one write mode.
 * - Waits briefly between chunks and before gatt.close() to avoid Android status 133 drops.
 */
class BleObdTransport(
    private val bluetoothAdapter: BluetoothAdapter?,
    override val device: ObdDevice,
    private val context: android.content.Context,
) : ObdTransport {

    companion object {
        val SERVICE_KONNWEI_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
        val SERVICE_HM10_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        val SERVICE_NORDIC_UART: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        val KNOWN_SERVICE_PRIORITY = listOf(
            SERVICE_KONNWEI_FFF0,
            SERVICE_HM10_FFE0,
            SERVICE_NORDIC_UART,
        )
    }

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingData = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val incomingData: Flow<String> = _incomingData.asSharedFlow()

    private val writeMutex = Mutex()
    private val bleScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    @Volatile private var discoveryDelayJob: kotlinx.coroutines.Job? = null
    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var writeChar: BluetoothGattCharacteristic? = null
    @Volatile private var notifyChar: BluetoothGattCharacteristic? = null
    @Volatile private var negotiatedMtuPayload: Int = 20
    @Volatile private var preferNoResponseWrite: Boolean? = null
    @Volatile private var cccdRetryUsed: Boolean = false

    @Volatile private var connectDeferred: CompletableDeferred<Unit>? = null
    @Volatile private var descriptorDeferred: CompletableDeferred<Unit>? = null
    @Volatile private var writeDeferred: CompletableDeferred<Unit>? = null
    @Volatile private var mtuDeferred: CompletableDeferred<Int>? = null

    @Volatile
    var lastDisconnectReason: String? = null
        private set

    private val _diagnostics = MutableStateFlow<com.example.openobd.domain.transport.BleLinkDiagnostics?>(null)
    val diagnostics: StateFlow<com.example.openobd.domain.transport.BleLinkDiagnostics?> = _diagnostics.asStateFlow()

    @Volatile private var activeServiceUuid: String = "—"
    @Volatile private var txByteCount: Long = 0L
    @Volatile private var rxByteCount: Long = 0L
    @Volatile private var activeWriteMode: String = "—"
    @Volatile private var activeNotifyMode: String = "—"
    @Volatile private var activeCccdEnabled: Boolean = false
    @Volatile private var mtuSkipped: Boolean = false

    private fun publishDiagnostics(lastError: String? = lastDisconnectReason) {
        _diagnostics.value = com.example.openobd.domain.transport.BleLinkDiagnostics(
            deviceName = device.name,
            address = device.address,
            serviceUuid = activeServiceUuid,
            writeCharUuid = writeChar?.uuid?.toString() ?: "—",
            notifyCharUuid = notifyChar?.uuid?.toString() ?: "—",
            writeMode = activeWriteMode,
            notifyMode = activeNotifyMode,
            negotiatedMtuPayload = negotiatedMtuPayload,
            mtuSkippedForStability = mtuSkipped,
            cccdEnabled = activeCccdEnabled,
            txBytes = txByteCount,
            rxBytes = rxByteCount,
            lastError = lastError,
        )
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (this@BleObdTransport.gatt !== gatt) return
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        connectDeferred?.completeExceptionally(
                            IOException("BLE connection failed (status=$status)")
                        )
                        return
                    }
                    lastDisconnectReason = null
                    cccdRetryUsed = false
                    // Delay discoverServices briefly so bonded/dual-mode Android stacks finish
                    // encryption & Service-Changed setup instead of returning status 133/129.
                    discoveryDelayJob?.cancel()
                    discoveryDelayJob = bleScope.launch {
                        delay(350L)
                        if (this@BleObdTransport.gatt !== gatt) return@launch
                        val discovered = runCatching { gatt.discoverServices() }.getOrDefault(false)
                        if (!discovered) {
                            connectDeferred?.completeExceptionally(
                                IOException("GATT service discovery failed to start")
                            )
                        }
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    discoveryDelayJob?.cancel()
                    lastDisconnectReason = formatDisconnectStatus(status)
                    _connectionState.value = ConnectionState.DISCONNECTED
                    val ex = IOException(lastDisconnectReason ?: "BLE disconnected (status=$status)")
                    connectDeferred?.completeExceptionally(ex)
                    descriptorDeferred?.completeExceptionally(ex)
                    writeDeferred?.completeExceptionally(ex)
                    mtuDeferred?.completeExceptionally(ex)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (this@BleObdTransport.gatt !== gatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                connectDeferred?.completeExceptionally(IOException("GATT discoverServices error: $status"))
                return
            }

            val resolved = resolveSerialCharacteristics(gatt)
            if (resolved == null) {
                connectDeferred?.completeExceptionally(
                    IOException("No compatible OBD-II serial GATT characteristics found")
                )
                return
            }

            val wChar = resolved.first
            val nChar = resolved.second
            writeChar = wChar
            notifyChar = nChar
            activeServiceUuid = wChar.service?.uuid?.toString() ?: "—"
            activeNotifyMode = if ((nChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) "NOTIFY" else "INDICATE"

            // Prefer WRITE_TYPE_DEFAULT (ATT ACK / flow control) whenever supported so tiny
            // clone UART buffers (Konnwei/KW/SK201/ELM) never silently overrun and drop bytes.
            val supportsWrite = (wChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
            val supportsNoResp = (wChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
            preferNoResponseWrite = supportsNoResp && !supportsWrite
            activeWriteMode = if (preferNoResponseWrite == true) "WRITE_NO_RESPONSE" else "WRITE_DEFAULT"
            activeCccdEnabled = false
            publishDiagnostics()

            runCatching { gatt.setCharacteristicNotification(nChar, true) }
            val cccd = nChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                val enableValue = if ((nChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                val ok = enqueueCccdWrite(gatt, cccd, enableValue)
                if (!ok) {
                    descriptorDeferred = null
                    // Some budget clones omit/reject CCCD writes yet still push notifications
                    // after setCharacteristicNotification(true). Let the ATZ probe verify live RX.
                    lastDisconnectReason = "CCCD 0x2902 enqueue rejected — probing RX"
                    _connectionState.value = ConnectionState.CONNECTED
                    connectDeferred?.complete(Unit)
                }
            } else {
                _connectionState.value = ConnectionState.CONNECTED
                connectDeferred?.complete(Unit)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (this@BleObdTransport.gatt !== gatt) return
            val pending = descriptorDeferred
            descriptorDeferred = null
            if (status == BluetoothGatt.GATT_SUCCESS) {
                activeCccdEnabled = true
                publishDiagnostics(null)
                pending?.complete(Unit)
                _connectionState.value = ConnectionState.CONNECTED
                connectDeferred?.complete(Unit)
            } else if (!cccdRetryUsed && descriptor.uuid == CCCD_UUID) {
                cccdRetryUsed = true
                val nChar = notifyChar
                val enableValue = if (nChar != null && (nChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                bleScope.launch {
                    delay(200L)
                    if (this@BleObdTransport.gatt !== gatt) return@launch
                    val retried = enqueueCccdWrite(gatt, descriptor, enableValue)
                    if (!retried) {
                        lastDisconnectReason = "CCCD write status=$status — probing RX"
                        _connectionState.value = ConnectionState.CONNECTED
                        connectDeferred?.complete(Unit)
                    }
                }
            } else {
                // On quirky clones that reject CCCD (e.g. status=133/15), proceed to ATZ probe so
                // either notifications work or Elm327ProtocolEngine cleanly fails adapterResponded.
                lastDisconnectReason = "CCCD write status=$status — probing RX"
                pending?.complete(Unit)
                _connectionState.value = ConnectionState.CONNECTED
                connectDeferred?.complete(Unit)
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (this@BleObdTransport.gatt !== gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS && mtu >= 23) {
                negotiatedMtuPayload = (mtu - 3).coerceIn(20, 180)
                publishDiagnostics()
            }
            mtuDeferred?.complete(negotiatedMtuPayload)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (this@BleObdTransport.gatt !== gatt) return
            val pending = writeDeferred
            if (status == BluetoothGatt.GATT_SUCCESS) {
                pending?.complete(Unit)
            } else {
                pending?.completeExceptionally(IOException("BLE write error status=$status"))
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (this@BleObdTransport.gatt !== gatt) return
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            if (bytes.isNotEmpty()) {
                rxByteCount += bytes.size
                publishDiagnostics()
                _incomingData.tryEmit(bytes.toString(Charsets.US_ASCII))
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (this@BleObdTransport.gatt !== gatt) return
            if (value.isNotEmpty()) {
                rxByteCount += value.size
                publishDiagnostics()
                _incomingData.tryEmit(value.toString(Charsets.US_ASCII))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun enqueueCccdWrite(
        targetGatt: BluetoothGatt,
        cccd: BluetoothGattDescriptor,
        enableValue: ByteArray,
    ): Boolean {
        val pending = CompletableDeferred<Unit>()
        descriptorDeferred = pending
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                targetGatt.writeDescriptor(cccd, enableValue) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = enableValue
                @Suppress("DEPRECATION")
                targetGatt.writeDescriptor(cccd)
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        val adapter = bluetoothAdapter ?: throw IOException("Bluetooth adapter unavailable")
        if (!runCatching { adapter.isEnabled }.getOrDefault(false)) {
            _connectionState.value = ConnectionState.ERROR
            throw IOException("Bluetooth is turned off. Enable Bluetooth and try again.")
        }
        val remote: BluetoothDevice = try {
            adapter.getRemoteDevice(device.address)
        } catch (se: SecurityException) {
            _connectionState.value = ConnectionState.ERROR
            throw IOException("Bluetooth Connect permission required", se)
        }

        val transports = listOf(BluetoothDevice.TRANSPORT_LE, BluetoothDevice.TRANSPORT_AUTO)
        var lastError: Throwable? = null

        for ((attemptIdx, transportMode) in transports.withIndex()) {
            negotiatedMtuPayload = 20
            lastDisconnectReason = null
            cccdRetryUsed = false
            txByteCount = 0L
            rxByteCount = 0L
            activeServiceUuid = "—"
            activeWriteMode = "—"
            activeNotifyMode = "—"
            activeCccdEnabled = false
            mtuSkipped = false
            publishDiagnostics(null)
            _connectionState.value = ConnectionState.CONNECTING
            val deferred = CompletableDeferred<Unit>()
            connectDeferred = deferred

            val active = try {
                remote.connectGatt(context, false, gattCallback, transportMode)
            } catch (t: Throwable) {
                lastError = t
                if (t is kotlinx.coroutines.CancellationException) throw t
                null
            }
            if (active == null) {
                if (attemptIdx == transports.lastIndex) {
                    _connectionState.value = ConnectionState.ERROR
                    throw lastError ?: IOException("BLE connectGatt returned null for ${device.name}")
                }
                delay(400L)
                continue
            }
            gatt = active

            try {
                withTimeout(12_000L) {
                    deferred.await()
                }
                // Request high connection priority AFTER discovery & CCCD succeed so it never
                // collides with Android's encryption/service-discovery state machine.
                runCatching { gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
                // ELM327 commands are 5–9 bytes (fit in default 20-byte ATT payload).
                // Skip requestMtu on Konnwei/ELM/HM-10 clones because many drop the link on MTU exchange.
                val skipMtuNegotiation = listOf(
                    "KON", "KW", "SK201", "KDIAG", "HM-10", "HMSOFT", "ELM", "VEEPEAK", "OBDII", "V-LINK", "VLINK"
                ).any { device.name.contains(it, ignoreCase = true) }
                mtuSkipped = skipMtuNegotiation
                publishDiagnostics()
                if (!skipMtuNegotiation) {
                    try {
                        val connectedGatt = gatt
                        if (connectedGatt != null) {
                            val mDef = CompletableDeferred<Int>()
                            mtuDeferred = mDef
                            if (connectedGatt.requestMtu(185)) {
                                withTimeout(1_500L) { mDef.await() }
                            }
                            mtuDeferred = null
                        }
                    } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                        mtuDeferred = null
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        mtuDeferred = null
                        throw ce
                    } catch (_: Throwable) {
                        mtuDeferred = null
                    }
                }
                // Give Konnwei UART-over-BLE bridge a moment to settle before first ATZ
                delay(180L)
                return@withContext
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) {
                    withContext(kotlinx.coroutines.NonCancellable) { disconnect() }
                    throw t
                }
                lastError = t
                // Refresh hidden Android GATT cache before closing on status 133 / service errors
                runCatching { refreshGattCache(active) }
                disconnect()
                if (attemptIdx < transports.lastIndex) {
                    delay(450L)
                }
            }
        }
        _connectionState.value = ConnectionState.ERROR
        throw lastError ?: IOException("BLE connection failed for ${device.name}")
    }

    private fun refreshGattCache(targetGatt: BluetoothGatt) {
        runCatching {
            val method = targetGatt.javaClass.getMethod("refresh")
            method.invoke(targetGatt)
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun sendCommand(rawCommand: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val activeGatt = gatt ?: throw IOException("BLE GATT not connected")
            val target = writeChar ?: throw IOException("BLE write characteristic missing")
            if (_connectionState.value != ConnectionState.CONNECTED) {
                throw IOException(lastDisconnectReason ?: "BLE not connected")
            }

            val payload = (rawCommand.trim() + "\r").toByteArray(Charsets.US_ASCII)
            val chunkSize = negotiatedMtuPayload.coerceIn(20, 180)
            val supportsWrite = (target.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
            val supportsNoResp = (target.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0

            val initialNoResp = preferNoResponseWrite ?: (supportsNoResp && !supportsWrite)
            val primaryType = if (initialNoResp && supportsNoResp) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }
            val fallbackType = if (primaryType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE && supportsWrite) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else if (primaryType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT && supportsNoResp) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                null
            }

            try {
                writePayloadChunks(activeGatt, target, payload, chunkSize, primaryType, rawCommand)
            } catch (firstError: Throwable) {
                // Only fall back to the alternate write type on an immediate enqueue / GATT write
                // rejection (IOException). NEVER retransmit after TimeoutCancellationException:
                // the packet may already have gone out on the air, and a duplicate command
                // permanently desyncs TX/RX framing on ELM327 clones.
                if (firstError is TimeoutCancellationException) {
                    throw IOException("BLE write timed out for $rawCommand", firstError)
                }
                if (fallbackType != null &&
                    firstError is IOException &&
                    _connectionState.value == ConnectionState.CONNECTED
                ) {
                    delay(40L)
                    try {
                        writePayloadChunks(activeGatt, target, payload, chunkSize, fallbackType, rawCommand)
                        preferNoResponseWrite = (fallbackType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE)
                    } catch (fallbackError: TimeoutCancellationException) {
                        throw IOException("BLE write timed out for $rawCommand", fallbackError)
                    }
                } else {
                    throw firstError
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun writePayloadChunks(
        activeGatt: BluetoothGatt,
        target: BluetoothGattCharacteristic,
        payload: ByteArray,
        chunkSize: Int,
        writeType: Int,
        rawCommand: String,
    ) {
        var offset = 0
        while (offset < payload.size) {
            val end = minOf(offset + chunkSize, payload.size)
            val chunk = payload.copyOfRange(offset, end)

            val pending = CompletableDeferred<Unit>()
            writeDeferred = pending

            try {
                val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activeGatt.writeCharacteristic(target, chunk, writeType) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    target.writeType = writeType
                    @Suppress("DEPRECATION")
                    target.value = chunk
                    @Suppress("DEPRECATION")
                    activeGatt.writeCharacteristic(target)
                }

                if (!started) {
                    throw IOException("Failed to enqueue BLE write for $rawCommand")
                }
                txByteCount += chunk.size
                activeWriteMode = if (writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) "WRITE_NO_RESPONSE" else "WRITE_DEFAULT"
                publishDiagnostics()

                val writeWaitMs = if (writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) {
                    1_200L
                } else {
                    2_500L
                }
                withTimeout(writeWaitMs) {
                    pending.await()
                }
            } finally {
                if (writeDeferred === pending) writeDeferred = null
            }
            offset = end
            if (offset < payload.size) {
                delay(35L)
            }
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        discoveryDelayJob?.cancel()
        discoveryDelayJob = null
        connectDeferred?.completeExceptionally(IOException("BLE disconnected"))
        descriptorDeferred?.completeExceptionally(IOException("BLE disconnected"))
        writeDeferred?.completeExceptionally(IOException("BLE disconnected"))
        mtuDeferred?.completeExceptionally(IOException("BLE disconnected"))
        connectDeferred = null
        descriptorDeferred = null
        writeDeferred = null
        mtuDeferred = null
        val oldGatt = gatt
        gatt = null
        writeChar = null
        notifyChar = null
        activeCccdEnabled = false
        publishDiagnostics()
        _connectionState.value = ConnectionState.DISCONNECTED
        if (oldGatt != null) {
            runCatching { oldGatt.disconnect() }
            // Pause briefly so Android releases the GATT handle before any quick reconnect
            delay(150L)
            runCatching { oldGatt.close() }
        }
    }

    private fun resolveSerialCharacteristics(
        gatt: BluetoothGatt,
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        val services = gatt.services ?: return null

        for (preferredUuid in KNOWN_SERVICE_PRIORITY) {
            val service = services.firstOrNull { it.uuid == preferredUuid } ?: continue
            val pair = findWriteNotifyPair(service.characteristics)
            if (pair != null) return pair
        }

        for (service in services) {
            if (isStandardMetadataService(service.uuid)) continue
            val pair = findWriteNotifyPair(service.characteristics)
            if (pair != null) return pair
        }

        return null
    }

    private fun isStandardMetadataService(uuid: UUID): Boolean {
        val lower = uuid.toString().lowercase(java.util.Locale.US)
        if (!lower.endsWith("-0000-1000-8000-00805f9b34fb")) return false
        return lower.startsWith("00001800-") || // Generic Access
            lower.startsWith("00001801-") || // Generic Attribute
            lower.startsWith("0000180a-") || // Device Information
            lower.startsWith("0000180f-")    // Battery Service
    }

    private fun findWriteNotifyPair(
        chars: List<BluetoothGattCharacteristic>,
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        val writables = chars.filter {
            (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 ||
                (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
        }
        val notifyOnly = chars.filter {
            (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
        }
        val indicateOnly = chars.filter {
            (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0 &&
                (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
        }
        val notifiables = notifyOnly + indicateOnly
        if (writables.isEmpty() || notifiables.isEmpty()) return null
        // Prefer distinct TX/RX characteristics (e.g. Nordic UART 6E400002 / 6E400003) and prefer NOTIFY over INDICATE
        val distinctNotifyPair = writables.firstNotNullOfOrNull { w ->
            notifyOnly.firstOrNull { n -> n.uuid != w.uuid }?.let { n -> w to n }
        }
        if (distinctNotifyPair != null) return distinctNotifyPair
        val distinctPair = writables.firstNotNullOfOrNull { w ->
            notifiables.firstOrNull { n -> n.uuid != w.uuid }?.let { n -> w to n }
        }
        return distinctPair ?: (writables.first() to notifiables.first())
    }

    private fun formatDisconnectStatus(status: Int): String = when (status) {
        0 -> "BLE link closed"
        8 -> "BLE supervision timeout (status=8) — adapter went out of range or slept"
        19 -> "Adapter dropped BLE link (status=19)"
        22 -> "Phone ended BLE link (status=22)"
        133 -> "Android BLE GATT error (status=133)"
        else -> "BLE disconnected (status=$status)"
    }
}
