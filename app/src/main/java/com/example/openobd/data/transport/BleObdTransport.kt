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
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID

/**
 * BLE GATT transport supporting Konnwei (FFF0), HM-10 (FFE0), Nordic UART (6E400001),
 * and automatic fallback to any custom WRITE/WRITE_NO_RESPONSE + NOTIFY service.
 * Writes CCCD 0x2902 ENABLE_NOTIFICATION_VALUE before completing connect().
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
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val incomingData: Flow<String> = _incomingData.asSharedFlow()

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null

    private var connectDeferred: CompletableDeferred<Unit>? = null
    private var descriptorDeferred: CompletableDeferred<Unit>? = null
    private var writeDeferred: CompletableDeferred<Unit>? = null

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (this@BleObdTransport.gatt !== null && this@BleObdTransport.gatt !== gatt) return
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        connectDeferred?.completeExceptionally(
                            IOException("BLE connection failed (status=$status)")
                        )
                        return
                    }
                    val discovered = gatt.discoverServices()
                    if (!discovered) {
                        connectDeferred?.completeExceptionally(IOException("GATT service discovery failed"))
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    _connectionState.value = ConnectionState.DISCONNECTED
                    connectDeferred?.completeExceptionally(
                        IOException("BLE disconnected (status=$status)")
                    )
                    descriptorDeferred?.completeExceptionally(IOException("BLE disconnected"))
                    writeDeferred?.completeExceptionally(IOException("BLE disconnected"))
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (this@BleObdTransport.gatt !== null && this@BleObdTransport.gatt !== gatt) return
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

            writeChar = resolved.first
            notifyChar = resolved.second
            val nChar = notifyChar!!

            gatt.setCharacteristicNotification(nChar, true)
            val cccd = nChar.getDescriptor(CCCD_UUID)
            if (cccd != null) {
                val enableValue = if ((nChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                }
                val pending = CompletableDeferred<Unit>()
                descriptorDeferred = pending
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(
                        cccd,
                        enableValue,
                    ) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    cccd.value = enableValue
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(cccd)
                }
                if (!ok) {
                    descriptorDeferred = null
                    connectDeferred?.completeExceptionally(IOException("Failed to write CCCD 0x2902"))
                }
            } else {
                // Device lacks CCCD descriptor; proceed with direct notifications
                _connectionState.value = ConnectionState.CONNECTED
                connectDeferred?.complete(Unit)
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (this@BleObdTransport.gatt !== null && this@BleObdTransport.gatt !== gatt) return
            val pending = descriptorDeferred
            descriptorDeferred = null
            if (status == BluetoothGatt.GATT_SUCCESS) {
                pending?.complete(Unit)
                _connectionState.value = ConnectionState.CONNECTED
                connectDeferred?.complete(Unit)
            } else {
                val ex = IOException("CCCD write failed with status=$status")
                pending?.completeExceptionally(ex)
                connectDeferred?.completeExceptionally(ex)
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (this@BleObdTransport.gatt !== null && this@BleObdTransport.gatt !== gatt) return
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
            @Suppress("DEPRECATION")
            val bytes = characteristic.value ?: return
            if (bytes.isNotEmpty()) {
                _incomingData.tryEmit(bytes.toString(Charsets.US_ASCII))
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (value.isNotEmpty()) {
                _incomingData.tryEmit(value.toString(Charsets.US_ASCII))
            }
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        val adapter = bluetoothAdapter ?: throw IOException("Bluetooth adapter unavailable")
        val remote: BluetoothDevice = adapter.getRemoteDevice(device.address)

        _connectionState.value = ConnectionState.CONNECTING
        val deferred = CompletableDeferred<Unit>()
        connectDeferred = deferred

        gatt = remote.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)

        try {
            withTimeout(12_000L) {
                deferred.await()
            }
        } catch (t: Throwable) {
            disconnect()
            _connectionState.value = ConnectionState.ERROR
            throw t
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun sendCommand(rawCommand: String) = withContext(Dispatchers.IO) {
        val activeGatt = gatt ?: throw IOException("BLE GATT not connected")
        val target = writeChar ?: throw IOException("BLE write characteristic missing")

        val payload = (rawCommand.trim() + "\r").toByteArray(Charsets.US_ASCII)
        // Chunk writes at 20 bytes to stay safe across legacy BLE MTU=23 adapters
        val chunkSize = 20
        var offset = 0
        while (offset < payload.size) {
            val end = minOf(offset + chunkSize, payload.size)
            val chunk = payload.copyOfRange(offset, end)
            val writeType = if ((target.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0 &&
                (target.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) == 0
            ) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }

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

                withTimeout(2_500L) {
                    pending.await()
                }
            } finally {
                if (writeDeferred === pending) writeDeferred = null
            }
            offset = end
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        connectDeferred?.cancel()
        descriptorDeferred?.cancel()
        writeDeferred?.cancel()
        connectDeferred = null
        descriptorDeferred = null
        writeDeferred = null
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        writeChar = null
        notifyChar = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    private fun resolveSerialCharacteristics(
        gatt: BluetoothGatt,
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        val services = gatt.services ?: return null

        // 1. Check prioritized known OBD-II serial service UUIDs
        for (preferredUuid in KNOWN_SERVICE_PRIORITY) {
            val service = services.firstOrNull { it.uuid == preferredUuid } ?: continue
            val pair = findWriteNotifyPair(service.characteristics)
            if (pair != null) return pair
        }

        // 2. Fallback: any custom service containing WRITE/WRITE_NO_RESPONSE + NOTIFY
        for (service in services) {
            val pair = findWriteNotifyPair(service.characteristics)
            if (pair != null) return pair
        }

        return null
    }

    private fun findWriteNotifyPair(
        chars: List<BluetoothGattCharacteristic>,
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        val writable = chars.firstOrNull {
            (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        }
        val notifiable = chars.firstOrNull {
            (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
        }
        return if (writable != null && notifiable != null) writable to notifiable else null
    }
}
