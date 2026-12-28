package com.example.openobd.data.transport

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import com.example.openobd.domain.transport.UsbAdapterProfile
import com.example.openobd.domain.transport.UsbProtocolMath
import com.example.openobd.domain.transport.UsbSerialFamily
import java.io.Closeable
import java.io.IOException

/**
 * Dependency-free Android UsbManager serial driver supporting FTDI, CP210x,
 * CH340/CH341/CH9102/CH343, Prolific PL2303/PL2303G, and USB CDC-ACM adapters.
 */
class UsbSerialDriver private constructor(
    val usbDevice: UsbDevice,
    val profile: UsbAdapterProfile,
    private val connection: UsbDeviceConnection,
    private val claimedInterfaces: List<UsbInterface>,
    private val controlInterfaceIndex: Int,
    private val readEndpoint: UsbEndpoint,
    private val writeEndpoint: UsbEndpoint,
) : Closeable {

    private val isFtdi: Boolean get() = profile.family == UsbSerialFamily.FTDI
    private val isPl2303G: Boolean
        get() = profile.family == UsbSerialFamily.PL2303 && profile.productId != 0x2303
    private val readMaxPacket: Int = readEndpoint.maxPacketSize.coerceAtLeast(64)
    private val rawScratch = ByteArray(maxOf(readMaxPacket * 4, 512))

    @Volatile private var closed = false
    @Volatile var currentBaudRate: Int = 38400
        private set

    companion object {
        private const val CTRL_TIMEOUT_MS = 1_000
        private const val REQ_TYPE_HOST_TO_DEV_CLASS_IF =
            UsbConstants.USB_TYPE_CLASS or UsbConstants.USB_DIR_OUT or 0x01
        private const val REQ_TYPE_HOST_TO_DEV_VENDOR =
            UsbConstants.USB_TYPE_VENDOR or UsbConstants.USB_DIR_OUT
        private const val REQ_TYPE_DEV_TO_HOST_VENDOR =
            UsbConstants.USB_TYPE_VENDOR or UsbConstants.USB_DIR_IN

        // FTDI requests (wIndex = 1-based interface index for multi-port FTDI chips)
        private const val FTDI_REQ_RESET = 0x00
        private const val FTDI_REQ_MODEM_CTRL = 0x01
        private const val FTDI_REQ_SET_FLOW_CTRL = 0x02
        private const val FTDI_REQ_SET_BAUD_RATE = 0x03
        private const val FTDI_REQ_SET_DATA = 0x04
        private const val FTDI_REQ_SET_LATENCY_TIMER = 0x09

        // Silicon Labs CP210x requests
        private const val CP210X_IFC_ENABLE = 0x00
        private const val CP210X_SET_LINE_CTL = 0x03
        private const val CP210X_SET_MHS = 0x07
        private const val CP210X_PURGE = 0x12
        private const val CP210X_SET_BAUDRATE = 0x1E

        // WCH CH340/CH341 requests
        private const val CH34X_REQ_READ_VERSION = 0x5F
        private const val CH34X_REQ_SERIAL_INIT = 0xA1
        private const val CH34X_REQ_WRITE_REG = 0x9A
        private const val CH34X_REQ_MODEM_CTRL = 0xA4

        // CDC-ACM / PL2303 requests
        private const val CDC_SET_LINE_CODING = 0x20
        private const val CDC_SET_CONTROL_LINE_STATE = 0x22

        fun open(
            usbManager: UsbManager,
            device: UsbDevice,
            profile: UsbAdapterProfile,
            initialBaudRate: Int = 38400,
        ): UsbSerialDriver {
            val conn = usbManager.openDevice(device)
                ?: throw IOException("USB permission denied or failed to open ${device.deviceName}")

            val claimed = mutableListOf<UsbInterface>()
            try {
                var controlIf: UsbInterface? = null
                var dataIf: UsbInterface? = null
                var epIn: UsbEndpoint? = null
                var epOut: UsbEndpoint? = null

                for (i in 0 until device.interfaceCount) {
                    val intf = device.getInterface(i)
                    if (controlIf == null && intf.interfaceClass == UsbConstants.USB_CLASS_COMM) {
                        controlIf = intf
                    }
                    var foundIn: UsbEndpoint? = null
                    var foundOut: UsbEndpoint? = null
                    for (e in 0 until intf.endpointCount) {
                        val ep = intf.getEndpoint(e)
                        if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                            if (ep.direction == UsbConstants.USB_DIR_IN && foundIn == null) {
                                foundIn = ep
                            } else if (ep.direction == UsbConstants.USB_DIR_OUT && foundOut == null) {
                                foundOut = ep
                            }
                        }
                    }
                    if (foundIn != null && foundOut != null && dataIf == null) {
                        dataIf = intf
                        epIn = foundIn
                        epOut = foundOut
                    }
                }

                if (dataIf == null || epIn == null || epOut == null) {
                    throw IOException("No usable bulk serial USB endpoint found on ${profile.chipName}")
                }

                if (controlIf != null && controlIf.id != dataIf.id) {
                    if (conn.claimInterface(controlIf, true)) {
                        claimed.add(controlIf)
                    }
                }
                if (!conn.claimInterface(dataIf, true)) {
                    throw IOException("Could not claim interface ${dataIf.id} on ${profile.chipName}")
                }
                claimed.add(dataIf)

                val ctrlIndex = controlIf?.id ?: dataIf.id
                val driver = UsbSerialDriver(
                    usbDevice = device,
                    profile = profile,
                    connection = conn,
                    claimedInterfaces = claimed,
                    controlInterfaceIndex = ctrlIndex,
                    readEndpoint = epIn,
                    writeEndpoint = epOut,
                )
                driver.initializeChip(initialBaudRate)
                return driver
            } catch (t: Throwable) {
                claimed.forEach { runCatching { conn.releaseInterface(it) } }
                runCatching { conn.close() }
                throw t
            }
        }
    }

    private fun initializeChip(baudRate: Int) {
        when (profile.family) {
            UsbSerialFamily.FTDI -> {
                val portIdx = controlInterfaceIndex + 1 // FTDI uses 1-based port index
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, FTDI_REQ_RESET, 0x0000, portIdx)
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, FTDI_REQ_SET_DATA, 0x0008, portIdx) // 8N1
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, FTDI_REQ_SET_FLOW_CTRL, 0x0000, portIdx)
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, FTDI_REQ_SET_LATENCY_TIMER, 12, portIdx)
                setBaudRate(baudRate)
                setDtrRts(dtr = true, rts = true)
                purge()
            }

            UsbSerialFamily.CP210X -> {
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, CP210X_IFC_ENABLE, 0x0001, controlInterfaceIndex)
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, CP210X_SET_LINE_CTL, 0x0800, controlInterfaceIndex) // 8N1
                setBaudRate(baudRate)
                setDtrRts(dtr = true, rts = true)
                purge()
            }

            UsbSerialFamily.CH34X -> {
                val scratch = ByteArray(2)
                controlIn(CH34X_REQ_READ_VERSION, 0, 0, scratch)
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, CH34X_REQ_SERIAL_INIT, 0, 0)
                // Enable RX/TX and 8N1 framing (LCR 0x2518 = 0x00C3)
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, CH34X_REQ_WRITE_REG, 0x2518, 0x00C3)
                setBaudRate(baudRate)
                setDtrRts(dtr = true, rts = true)
                purge()
            }

            UsbSerialFamily.PL2303 -> {
                if (!isPl2303G) {
                    val buf = ByteArray(1)
                    controlIn(0x01, 0x8484, 0, buf)
                    controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, 0x01, 0x0404, 0)
                    controlIn(0x01, 0x8484, 0, buf)
                    controlIn(0x01, 0x8383, 0, buf)
                    controlIn(0x01, 0x8484, 0, buf)
                    controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, 0x01, 0x0404, 1)
                    controlIn(0x01, 0x8484, 0, buf)
                    controlIn(0x01, 0x8383, 0, buf)
                    controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, 0x01, 0x0000, 1)
                    controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, 0x01, 0x0001, 0)
                    controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, 0x01, 0x0002, 0x0044)
                } else {
                    // PL2303G series uses vendor request 0x80/0x81 reset sequence
                    controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, 0x80, 0x0007, 0x0000)
                }
                setBaudRate(baudRate)
                setDtrRts(dtr = true, rts = true)
                purge()
            }

            UsbSerialFamily.CDC_ACM -> {
                setBaudRate(baudRate)
                setDtrRts(dtr = true, rts = true)
                purge()
            }
        }
    }

    fun setBaudRate(baudRate: Int) {
        if (closed) return
        when (profile.family) {
            UsbSerialFamily.FTDI -> {
                val div = UsbProtocolMath.computeFtdiDivisor(baudRate)
                val portIdx = ((div.index shl 8) or (controlInterfaceIndex + 1))
                val res = connection.controlTransfer(
                    REQ_TYPE_HOST_TO_DEV_VENDOR,
                    FTDI_REQ_SET_BAUD_RATE,
                    div.value,
                    portIdx,
                    null,
                    0,
                    CTRL_TIMEOUT_MS,
                )
                if (res < 0) throw IOException("FTDI setBaudRate($baudRate) failed ($res)")
            }

            UsbSerialFamily.CP210X -> {
                val payload = UsbProtocolMath.encodeUint32Le(baudRate)
                val res = connection.controlTransfer(
                    REQ_TYPE_HOST_TO_DEV_VENDOR,
                    CP210X_SET_BAUDRATE,
                    0,
                    controlInterfaceIndex,
                    payload,
                    payload.size,
                    CTRL_TIMEOUT_MS,
                )
                if (res < 0) throw IOException("CP210x setBaudRate($baudRate) failed ($res)")
            }

            UsbSerialFamily.CH34X -> {
                val div = UsbProtocolMath.computeCh34xDivisor(baudRate)
                // Set bit 7 (0x80) on divisor for immediate CH340/CH341 clock latch compatibility.
                val res1 = connection.controlTransfer(
                    REQ_TYPE_HOST_TO_DEV_VENDOR,
                    CH34X_REQ_WRITE_REG,
                    0x1312,
                    div.reg1312 or 0x80,
                    null,
                    0,
                    CTRL_TIMEOUT_MS,
                )
                val res2 = connection.controlTransfer(
                    REQ_TYPE_HOST_TO_DEV_VENDOR,
                    CH34X_REQ_WRITE_REG,
                    0x0F2C,
                    div.reg0F2C,
                    null,
                    0,
                    CTRL_TIMEOUT_MS,
                )
                if (res1 < 0 || res2 < 0) throw IOException("CH34x setBaudRate($baudRate) failed ($res1/$res2)")
            }

            UsbSerialFamily.PL2303,
            UsbSerialFamily.CDC_ACM,
            -> {
                val coding = UsbProtocolMath.encodeLineCoding8N1(baudRate)
                val res = connection.controlTransfer(
                    REQ_TYPE_HOST_TO_DEV_CLASS_IF,
                    CDC_SET_LINE_CODING,
                    0,
                    controlInterfaceIndex,
                    coding,
                    coding.size,
                    CTRL_TIMEOUT_MS,
                )
                if (res < 0) throw IOException("${profile.family.shortBadge} setBaudRate($baudRate) failed ($res)")
            }
        }
        currentBaudRate = baudRate
    }

    fun setDtrRts(dtr: Boolean, rts: Boolean) {
        if (closed) return
        when (profile.family) {
            UsbSerialFamily.FTDI -> {
                val portIdx = controlInterfaceIndex + 1
                val dtrVal = (if (dtr) 0x0001 else 0x0000) or 0x0100
                val rtsVal = (if (rts) 0x0002 else 0x0000) or 0x0200
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, FTDI_REQ_MODEM_CTRL, dtrVal or rtsVal, portIdx)
            }

            UsbSerialFamily.CP210X -> {
                val valBits = 0x0300 or (if (dtr) 0x0001 else 0) or (if (rts) 0x0002 else 0)
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, CP210X_SET_MHS, valBits, controlInterfaceIndex)
            }

            UsbSerialFamily.CH34X -> {
                // CH340/CH341 modem lines are active-low: bit 5 = DTR, bit 6 = RTS
                var mask = 0
                if (dtr) mask = mask or 0x20
                if (rts) mask = mask or 0x40
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, CH34X_REQ_MODEM_CTRL, mask.inv() and 0xFF, 0)
            }

            UsbSerialFamily.PL2303,
            UsbSerialFamily.CDC_ACM,
            -> {
                val value = (if (dtr) 0x01 else 0) or (if (rts) 0x02 else 0)
                controlOut(REQ_TYPE_HOST_TO_DEV_CLASS_IF, CDC_SET_CONTROL_LINE_STATE, value, controlInterfaceIndex)
            }
        }
    }

    /** Drains stale RX/TX bytes before issuing fresh AT/ELM probes. */
    fun purge() {
        if (closed) return
        when (profile.family) {
            UsbSerialFamily.FTDI -> {
                val portIdx = controlInterfaceIndex + 1
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, FTDI_REQ_RESET, 0x0001, portIdx) // RX
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, FTDI_REQ_RESET, 0x0002, portIdx) // TX
            }
            UsbSerialFamily.CP210X -> {
                controlOut(REQ_TYPE_HOST_TO_DEV_VENDOR, CP210X_PURGE, 0x000F, controlInterfaceIndex)
            }
            else -> Unit
        }
        // Drain any residual bulk-IN packets quickly
        val drain = ByteArray(readMaxPacket)
        for (i in 0 until 6) {
            val n = connection.bulkTransfer(readEndpoint, drain, drain.size, 15)
            if (n <= 0 || (isFtdi && n <= 2)) break
        }
    }

    fun write(data: ByteArray, timeoutMs: Int = 1_500): Int {
        if (closed) throw IOException("USB serial port closed")
        var offset = 0
        var zeroRetries = 0
        while (offset < data.size) {
            val chunkLen = minOf(data.size - offset, writeEndpoint.maxPacketSize.coerceAtLeast(64))
            val slice = if (offset == 0 && chunkLen == data.size) data else data.copyOfRange(offset, offset + chunkLen)
            val sent = connection.bulkTransfer(writeEndpoint, slice, slice.size, timeoutMs)
            if (sent < 0) {
                throw IOException("USB bulkTransfer write failed ($sent) on ${profile.chipName}")
            }
            if (sent == 0) {
                zeroRetries++
                if (zeroRetries > 3) {
                    throw IOException("USB bulkTransfer write timed out (0 bytes sent) on ${profile.chipName}")
                }
                Thread.sleep(10L)
                continue
            }
            zeroRetries = 0
            offset += sent
        }
        return offset
    }

    /**
     * Reads up to [dest].size bytes from bulk-IN, stripping FTDI 2-byte modem/line
     * status headers per USB packet boundary. Returns:
     * - `> 0`: payload byte count written into [dest]
     * - `0`: timeout or FTDI status-only keepalive
     * - `< 0`: USB link error (unplugged / stalled)
     */
    fun read(dest: ByteArray, timeoutMs: Int = 200): Int {
        if (closed) return -1
        if (!isFtdi) {
            val n = connection.bulkTransfer(readEndpoint, dest, dest.size, timeoutMs)
            return n
        }
        val maxRead = minOf(rawScratch.size, dest.size)
        val n = connection.bulkTransfer(readEndpoint, rawScratch, maxRead, timeoutMs)
        if (n < 0) return n
        if (n <= 2) return 0
        val payload = UsbProtocolMath.stripFtdiPacketHeaders(rawScratch, n, readMaxPacket)
        if (payload.isEmpty()) return 0
        val copyLen = minOf(payload.size, dest.size)
        System.arraycopy(payload, 0, dest, 0, copyLen)
        return copyLen
    }

    private fun controlOut(requestType: Int, request: Int, value: Int, index: Int) {
        connection.controlTransfer(requestType, request, value, index, null, 0, CTRL_TIMEOUT_MS)
    }

    private fun controlIn(request: Int, value: Int, index: Int, buf: ByteArray) {
        connection.controlTransfer(REQ_TYPE_DEV_TO_HOST_VENDOR, request, value, index, buf, buf.size, CTRL_TIMEOUT_MS)
    }

    override fun close() {
        if (closed) return
        closed = true
        claimedInterfaces.forEach { intf -> runCatching { connection.releaseInterface(intf) } }
        runCatching { connection.close() }
    }
}
