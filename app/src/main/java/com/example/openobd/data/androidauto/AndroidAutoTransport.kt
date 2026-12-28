package com.example.openobd.data.androidauto

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.openobd.domain.androidauto.AaTransportMode
import com.example.openobd.domain.androidauto.AapConstants
import com.example.openobd.domain.androidauto.AapFrameCodec
import com.example.openobd.domain.androidauto.AapFrameHeader
import com.example.openobd.domain.androidauto.AapRawFrame
import com.example.openobd.domain.androidauto.AoapProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * Common bidirectional framed byte transport for AAP (USB AOAP or Wireless TCP `:5277`).
 */
interface AapByteTransport : Closeable {
    val mode: AaTransportMode
    val description: String

    @Throws(IOException::class)
    fun readFrame(): AapRawFrame?

    @Throws(IOException::class)
    fun writeFrame(frame: AapRawFrame)
}

/** Shared stream framing helpers for TCP sockets. */
object AapStreamFraming {
    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var offset = 0
        while (offset < buf.size) {
            val n = input.read(buf, offset, buf.size - offset)
            if (n < 0) return if (offset == 0) false else throw EOFException("Unexpected EOF in AAP stream")
            offset += n
        }
        return true
    }

    fun readFrame(input: InputStream): AapRawFrame? {
        val hdr = ByteArray(4)
        if (!readFully(input, hdr)) return null
        val header = AapFrameHeader.decode(hdr[0], hdr[1])
        val payloadLen = ((hdr[2].toInt() and 0xFF) shl 8) or (hdr[3].toInt() and 0xFF)
        var totalLen: Int? = null
        if (header.frameType == AapConstants.FRAME_FIRST) {
            val totBuf = ByteArray(4)
            if (!readFully(input, totBuf)) throw EOFException("Missing total size on FIRST frame")
            totalLen = ByteBuffer.wrap(totBuf).order(ByteOrder.BIG_ENDIAN).int
        }
        if (payloadLen < 0 || payloadLen > AapConstants.MAX_MESSAGE_BYTES) {
            throw IOException("Invalid AAP frame payload length: $payloadLen")
        }
        val payload = ByteArray(payloadLen)
        if (payloadLen > 0 && !readFully(input, payload)) {
            throw EOFException("Truncated AAP frame payload ($payloadLen bytes)")
        }
        return AapRawFrame(header = header, payload = payload, totalLength = totalLen)
    }

    fun writeFrame(output: OutputStream, frame: AapRawFrame) {
        val wire = frame.toWireBytes()
        output.write(wire)
        output.flush()
    }
}

/**
 * TCP transport for Android Auto Wireless / Developer Head Unit Server (`:5277`).
 */
class TcpAapTransport(
    private val socket: Socket,
    override val mode: AaTransportMode,
    override val description: String,
) : AapByteTransport {
    private val input = socket.getInputStream()
    private val output = socket.getOutputStream()
    private val writeLock = Any()

    init {
        runCatching { socket.tcpNoDelay = true }
    }

    override fun readFrame(): AapRawFrame? = AapStreamFraming.readFrame(input)

    override fun writeFrame(frame: AapRawFrame) {
        synchronized(writeLock) {
            AapStreamFraming.writeFrame(output, frame)
        }
    }

    override fun close() {
        runCatching { socket.close() }
    }

    companion object {
        fun connectClient(host: String, port: Int, timeoutMs: Int = 8_000): TcpAapTransport {
            val sock = Socket()
            sock.connect(InetSocketAddress(host, port), timeoutMs)
            sock.soTimeout = 0
            return TcpAapTransport(
                socket = sock,
                mode = AaTransportMode.WIRELESS_CLIENT,
                description = "TCP $host:$port",
            )
        }
    }
}

/**
 * TCP server listening on `:5277` for Wireless Android Auto phone connections.
 */
class TcpAapServer(private val port: Int) : Closeable {
    private var serverSocket: ServerSocket? = null

    fun start(): Int {
        val ss = ServerSocket()
        ss.reuseAddress = true
        ss.bind(InetSocketAddress(port))
        serverSocket = ss
        return ss.localPort
    }

    fun acceptNext(): TcpAapTransport? {
        val ss = serverSocket ?: return null
        val sock = ss.accept()
        val remote = sock.remoteSocketAddress?.toString() ?: "phone"
        return TcpAapTransport(
            socket = sock,
            mode = AaTransportMode.WIRELESS_SERVER,
            description = "Wireless client $remote",
        )
    }

    override fun close() {
        runCatching { serverSocket?.close() }
        serverSocket = null
    }
}

/**
 * Wired USB Host AOAP transport implementing Android Open Accessory negotiation
 * (requests 51/52/53) and bulk IN/OUT framing.
 */
class UsbAoapTransport private constructor(
    private val connection: UsbDeviceConnection,
    private val usbInterface: UsbInterface,
    private val inEndpoint: UsbEndpoint,
    private val outEndpoint: UsbEndpoint,
    override val description: String,
) : AapByteTransport {
    override val mode: AaTransportMode = AaTransportMode.USB_AOAP
    @Volatile private var closed = false
    private val writeLock = Any()
    private val readBuffer = ByteArray(16_384)
    private var bufferedBytes = ByteArray(0)

    override fun readFrame(): AapRawFrame? {
        val hdr = readExact(4) ?: return null
        val header = AapFrameHeader.decode(hdr[0], hdr[1])
        val payloadLen = ((hdr[2].toInt() and 0xFF) shl 8) or (hdr[3].toInt() and 0xFF)
        val totalLen = if (header.frameType == AapConstants.FRAME_FIRST) {
            val tot = readExact(4) ?: return null
            ByteBuffer.wrap(tot).order(ByteOrder.BIG_ENDIAN).int
        } else {
            null
        }
        val payload = if (payloadLen > 0) (readExact(payloadLen) ?: return null) else ByteArray(0)
        return AapRawFrame(header, payload, totalLen)
    }

    private fun readExact(count: Int): ByteArray? {
        val out = ByteArray(count)
        var filled = 0
        var fastErrors = 0
        while (filled < count) {
            if (closed) return null
            if (bufferedBytes.isEmpty()) {
                val startMs = android.os.SystemClock.elapsedRealtime()
                val n = connection.bulkTransfer(inEndpoint, readBuffer, readBuffer.size, 250)
                if (n < 0) {
                    val elapsedMs = android.os.SystemClock.elapsedRealtime() - startMs
                    if (elapsedMs < 20L) {
                        fastErrors++
                        if (fastErrors >= 25) return null
                        runCatching { Thread.sleep(5L) }
                    } else {
                        fastErrors = 0
                    }
                    continue
                }
                fastErrors = 0
                if (n == 0) continue
                bufferedBytes = readBuffer.copyOf(n)
            }
            val take = (count - filled).coerceAtMost(bufferedBytes.size)
            System.arraycopy(bufferedBytes, 0, out, filled, take)
            filled += take
            bufferedBytes = if (take == bufferedBytes.size) {
                ByteArray(0)
            } else {
                bufferedBytes.copyOfRange(take, bufferedBytes.size)
            }
        }
        return out
    }

    override fun writeFrame(frame: AapRawFrame) {
        val wire = frame.toWireBytes()
        synchronized(writeLock) {
            var offset = 0
            while (offset < wire.size) {
                val chunkLen = (wire.size - offset).coerceAtMost(16_384)
                val slice = wire.copyOfRange(offset, offset + chunkLen)
                val sent = connection.bulkTransfer(outEndpoint, slice, slice.size, 1500)
                if (sent < 0) {
                    throw IOException("USB AOAP bulkTransfer OUT failed (sent=$sent)")
                }
                offset += if (sent > 0) sent else chunkLen
            }
        }
    }

    override fun close() {
        closed = true
        runCatching { connection.releaseInterface(usbInterface) }
        runCatching { connection.close() }
    }

    companion object {
        fun listPhoneCandidates(usbManager: UsbManager): List<UsbDevice> =
            usbManager.deviceList.values.filter { dev ->
                AoapProtocol.isPhoneCandidate(
                    vendorId = dev.vendorId,
                    productId = dev.productId,
                    deviceClass = dev.deviceClass,
                    interfaceClasses = (0 until dev.interfaceCount).map { dev.getInterface(it).interfaceClass },
                )
            }

        /**
         * Attempts to negotiate AOAP accessory mode on `device` (if not already `0x18D1:0x2D00..0x2D05`)
         * and open bulk IN/OUT endpoints once re-enumerated.
         */
        suspend fun openOrSwitchToAoap(
            usbManager: UsbManager,
            device: UsbDevice,
            onStatus: (String) -> Unit,
        ): Result<UsbAoapTransport> = withContext(Dispatchers.IO) {
            if (!usbManager.hasPermission(device)) {
                return@withContext Result.failure(
                    SecurityException("USB permission not granted for ${device.deviceName}. Re-plug or tap Allow."),
                )
            }
            var target = device
            if (!AoapProtocol.isAoapDevice(target.vendorId, target.productId)) {
                onStatus("Sending AOAP Android Auto handshake to ${target.productName ?: target.deviceName}…")
                val conn = usbManager.openDevice(target)
                    ?: return@withContext Result.failure(IOException("Failed to open USB device ${target.deviceName}"))
                try {
                    val protoBuf = ByteArray(2)
                    val got = conn.controlTransfer(
                        AoapProtocol.CONTROL_TYPE_VENDOR_IN,
                        AoapProtocol.REQ_GET_PROTOCOL,
                        0,
                        0,
                        protoBuf,
                        protoBuf.size,
                        2000,
                    )
                    val protoVer = if (got >= 2) AoapProtocol.parseProtocolVersion(protoBuf) else 0
                    if (protoVer < 1) {
                        return@withContext Result.failure(
                            IOException("Device does not advertise AOAP support (version=$protoVer)"),
                        )
                    }
                    for ((idx, value) in AoapProtocol.ANDROID_AUTO_STRINGS) {
                        val bytes = AoapProtocol.encodeDescriptorString(value)
                        conn.controlTransfer(
                            AoapProtocol.CONTROL_TYPE_VENDOR_OUT,
                            AoapProtocol.REQ_SEND_STRING,
                            0,
                            idx,
                            bytes,
                            bytes.size,
                            2000,
                        )
                    }
                    conn.controlTransfer(
                        AoapProtocol.CONTROL_TYPE_VENDOR_OUT,
                        AoapProtocol.REQ_START,
                        0,
                        0,
                        null,
                        0,
                        2000,
                    )
                } finally {
                    runCatching { conn.close() }
                }
                onStatus("Waiting for phone to re-enumerate in Android Auto AOAP mode…")
                var reenumerated: UsbDevice? = null
                repeat(16) {
                    delay(350)
                    reenumerated = usbManager.deviceList.values.firstOrNull {
                        AoapProtocol.isAoapDevice(it.vendorId, it.productId)
                    }
                    if (reenumerated != null) return@repeat
                }
                target = reenumerated ?: return@withContext Result.failure(
                    IOException("Phone did not re-enumerate in AOAP mode within 5.6s. Ensure Android Auto is installed & USB is unlocked."),
                )
                if (!usbManager.hasPermission(target)) {
                    return@withContext Result.failure(
                        SecurityException("AOAP device re-enumerated (${target.deviceName}) — grant USB permission and tap Start USB AOAP again."),
                    )
                }
            }
            openBulkEndpoints(usbManager, target)
        }

        private fun openBulkEndpoints(usbManager: UsbManager, dev: UsbDevice): Result<UsbAoapTransport> {
            val conn = usbManager.openDevice(dev)
                ?: return Result.failure(IOException("Unable to open AOAP device ${dev.deviceName}"))
            if (dev.interfaceCount == 0) {
                conn.close()
                return Result.failure(IOException("AOAP device exposes no USB interfaces"))
            }
            val iface = dev.getInterface(0)
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null
            for (i in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(i)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN && inEp == null) inEp = ep
                    if (ep.direction == UsbConstants.USB_DIR_OUT && outEp == null) outEp = ep
                }
            }
            if (inEp == null || outEp == null) {
                conn.close()
                return Result.failure(IOException("AOAP interface 0 missing bulk IN/OUT endpoints"))
            }
            if (!conn.claimInterface(iface, true)) {
                conn.close()
                return Result.failure(IOException("Failed to claim AOAP interface 0"))
            }
            val name = runCatching { dev.productName }.getOrNull().orEmpty()
                .ifBlank { String.format(java.util.Locale.US, "%04X:%04X", dev.vendorId, dev.productId) }
            return Result.success(
                UsbAoapTransport(
                    connection = conn,
                    usbInterface = iface,
                    inEndpoint = inEp,
                    outEndpoint = outEp,
                    description = "USB AOAP $name",
                ),
            )
        }
    }
}

/**
 * Bluetooth RFCOMM bootstrap server for Wireless Android Auto (`4de17a00-52cb-11e6-bdf4-0800200c9a66`).
 * Sends `WifiStartRequest` pointing the phone at our `:5277` TCP server (and optional AP credentials).
 */
class BluetoothAaRfcommServer(private val context: Context) : Closeable {
    private var serverSocket: BluetoothServerSocket? = null
    private var activeClient: BluetoothSocket? = null

    fun hasConnectPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    @SuppressLint("MissingPermission")
    fun startAndServeOne(
        advertisedIp: String,
        tcpPort: Int,
        hotspotSsid: String,
        hotspotPassword: String,
        onStatus: (String) -> Unit,
    ) {
        if (!hasConnectPermission()) {
            onStatus("BLUETOOTH_CONNECT permission required for Wireless AA RFCOMM")
            return
        }
        val adapter: BluetoothAdapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: run {
                onStatus("Bluetooth adapter unavailable on this device")
                return
            }
        if (!adapter.isEnabled) {
            onStatus("Turn on Bluetooth to listen for Wireless AA handoff")
            return
        }
        val ss = adapter.listenUsingRfcommWithServiceRecord(
            "OpenOBD Android Auto",
            UUID.fromString(AapConstants.AAW_RFCOMM_UUID),
        )
        serverSocket = ss
        onStatus("RFCOMM listening (UUID 4de17a00…) — pair phone & start Wireless AA")
        val client = ss.accept()
        activeClient = client
        val peerName = runCatching { client.remoteDevice?.name }.getOrNull() ?: "Android phone"
        onStatus("RFCOMM paired with $peerName — sending WifiStartRequest $advertisedIp:$tcpPort")
        val out = client.outputStream
        val input = client.inputStream
        out.write(AapFrameCodec.encodeWifiStartRequest(advertisedIp, tcpPort))
        out.flush()

        val hdr = ByteArray(4)
        while (readFully(input, hdr)) {
            val len = ((hdr[0].toInt() and 0xFF) shl 8) or (hdr[1].toInt() and 0xFF)
            val msgId = ((hdr[2].toInt() and 0xFF) shl 8) or (hdr[3].toInt() and 0xFF)
            val body = ByteArray(len.coerceIn(0, 65_535))
            if (body.isNotEmpty() && !readFully(input, body)) break
            if (msgId == AapConstants.AAW_WIFI_INFO_REQUEST && hotspotSsid.isNotBlank()) {
                out.write(
                    AapFrameCodec.encodeWifiInfoResponse(
                        ssid = hotspotSsid,
                        password = hotspotPassword,
                    ),
                )
                out.flush()
                onStatus("Sent Wi-Fi hotspot credentials ($hotspotSsid) to $peerName")
            } else if (msgId == AapConstants.AAW_WIFI_CONNECT_STATUS) {
                onStatus("Wireless AA connect status received from $peerName")
            }
        }
    }

    private fun readFully(input: InputStream, buf: ByteArray): Boolean {
        var offset = 0
        while (offset < buf.size) {
            val n = runCatching { input.read(buf, offset, buf.size - offset) }.getOrDefault(-1)
            if (n <= 0) return false
            offset += n
        }
        return true
    }

    override fun close() {
        runCatching { activeClient?.close() }
        runCatching { serverSocket?.close() }
        activeClient = null
        serverSocket = null
    }
}
