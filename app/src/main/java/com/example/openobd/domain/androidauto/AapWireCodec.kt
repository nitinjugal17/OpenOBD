package com.example.openobd.domain.androidauto

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Authoritative Android Auto Protocol (AAP/GAL) constants aligned with
 * `opencardev/aasdk` (`newdev` branch).
 */
object AapConstants {
    const val PROTOCOL_MAJOR = 1
    const val PROTOCOL_MINOR = 7
    const val MAX_FRAME_PAYLOAD_BYTES = 16_384
    const val MAX_MESSAGE_BYTES = 4 * 1024 * 1024

    // Android Auto Wireless Bluetooth RFCOMM bootstrap service UUID
    const val AAW_RFCOMM_UUID = "4de17a00-52cb-11e6-bdf4-0800200c9a66"

    // Channel IDs (ChannelId.hpp)
    const val CH_CONTROL = 0
    const val CH_SENSOR = 1
    const val CH_MEDIA_SINK = 2
    const val CH_VIDEO = 3
    const val CH_MEDIA_AUDIO = 4
    const val CH_GUIDANCE_AUDIO = 5
    const val CH_SYSTEM_AUDIO = 6
    const val CH_TELEPHONY_AUDIO = 7
    const val CH_INPUT = 8
    const val CH_MICROPHONE = 9
    const val CH_BLUETOOTH = 10
    const val CH_WIFI_PROJECTION = 18

    // Frame header flags (FrameHeader.cpp)
    const val FRAME_MIDDLE = 0x00
    const val FRAME_FIRST = 0x01
    const val FRAME_LAST = 0x02
    const val FRAME_BULK = 0x03 // FIRST | LAST
    const val MSG_TYPE_SPECIFIC = 0x00
    const val MSG_TYPE_CONTROL = 0x04
    const val ENC_PLAIN = 0x00
    const val ENC_ENCRYPTED = 0x08

    // ControlMessageType.proto
    const val CTRL_VERSION_REQUEST = 1
    const val CTRL_VERSION_RESPONSE = 2
    const val CTRL_ENCAPSULATED_SSL = 3
    const val CTRL_AUTH_COMPLETE = 4
    const val CTRL_SERVICE_DISCOVERY_REQUEST = 5
    const val CTRL_SERVICE_DISCOVERY_RESPONSE = 6
    const val CTRL_CHANNEL_OPEN_REQUEST = 7
    const val CTRL_CHANNEL_OPEN_RESPONSE = 8
    const val CTRL_CHANNEL_CLOSE_NOTIFICATION = 9
    const val CTRL_PING_REQUEST = 11
    const val CTRL_PING_RESPONSE = 12
    const val CTRL_NAV_FOCUS_REQUEST = 13
    const val CTRL_NAV_FOCUS_NOTIFICATION = 14
    const val CTRL_BYEBYE_REQUEST = 15
    const val CTRL_BYEBYE_RESPONSE = 16
    const val CTRL_VOICE_SESSION_NOTIFICATION = 17
    const val CTRL_AUDIO_FOCUS_REQUEST = 18
    const val CTRL_AUDIO_FOCUS_NOTIFICATION = 19
    const val CTRL_BATTERY_STATUS_NOTIFICATION = 23

    // MediaMessageId.proto
    const val MEDIA_DATA = 0
    const val MEDIA_CODEC_CONFIG = 1
    const val MEDIA_SETUP = 32768
    const val MEDIA_START = 32769
    const val MEDIA_STOP = 32770
    const val MEDIA_CONFIG = 32771
    const val MEDIA_ACK = 32772
    const val MEDIA_MIC_REQUEST = 32773
    const val MEDIA_MIC_RESPONSE = 32774
    const val MEDIA_VIDEO_FOCUS_REQUEST = 32775
    const val MEDIA_VIDEO_FOCUS_NOTIFICATION = 32776

    // InputMessageId.proto
    const val INPUT_REPORT = 32769
    const val INPUT_KEY_BINDING_REQUEST = 32770
    const val INPUT_KEY_BINDING_RESPONSE = 32771
    const val INPUT_FEEDBACK = 32772

    // SensorMessageId.proto
    const val SENSOR_REQUEST = 32769
    const val SENSOR_RESPONSE = 32770
    const val SENSOR_BATCH = 32771
    const val SENSOR_ERROR = 32772

    // WifiProjectionMessageId.proto (channel 18)
    const val WIFI_CREDENTIALS_REQUEST = 32769
    const val WIFI_CREDENTIALS_RESPONSE = 32770

    // Wireless AA Bluetooth RFCOMM framing IDs (aap_protobuf.aaw.MessageId)
    const val AAW_WIFI_START_REQUEST = 1
    const val AAW_WIFI_INFO_REQUEST = 2
    const val AAW_WIFI_INFO_RESPONSE = 3
    const val AAW_WIFI_CONNECT_STATUS = 6
    const val AAW_WIFI_START_RESPONSE = 7

    // MessageStatus.proto
    const val STATUS_SUCCESS = 0
    const val STATUS_NO_COMPATIBLE_VERSION = -1
    const val STATUS_INVALID_SERVICE = -4
    const val STATUS_INTERNAL_ERROR = -7

    // MediaCodecType.proto
    const val CODEC_AUDIO_PCM = 1
    const val CODEC_VIDEO_H264_BP = 3

    // AudioStreamType.proto
    const val AUDIO_STREAM_GUIDANCE = 1
    const val AUDIO_STREAM_SYSTEM_AUDIO = 2
    const val AUDIO_STREAM_MEDIA = 3

    // VideoFocusMode.proto
    const val VIDEO_FOCUS_PROJECTED = 1
    const val VIDEO_FOCUS_NATIVE = 2
    const val VIDEO_FOCUS_NATIVE_TRANSIENT = 3

    // AudioFocusRequestType.proto
    const val AUDIO_FOCUS_REQ_GAIN = 1
    const val AUDIO_FOCUS_REQ_GAIN_TRANSIENT = 2
    const val AUDIO_FOCUS_REQ_GAIN_TRANSIENT_MAY_DUCK = 3
    const val AUDIO_FOCUS_REQ_RELEASE = 4

    // AudioFocusStateType.proto
    const val AUDIO_FOCUS_STATE_GAIN = 1
    const val AUDIO_FOCUS_STATE_GAIN_TRANSIENT = 2
    const val AUDIO_FOCUS_STATE_LOSS = 3
    const val AUDIO_FOCUS_STATE_LOSS_TRANSIENT_CAN_DUCK = 4
    const val AUDIO_FOCUS_STATE_GAIN_MEDIA_ONLY = 6
    const val AUDIO_FOCUS_STATE_GAIN_TRANSIENT_GUIDANCE_ONLY = 7

    // NavFocusType.proto
    const val NAV_FOCUS_NATIVE = 1
    const val NAV_FOCUS_PROJECTED = 2

    // VoiceSessionStatus.proto
    const val VOICE_SESSION_START = 1
    const val VOICE_SESSION_END = 2

    // SensorType.proto
    const val SENSOR_LOCATION = 1
    const val SENSOR_SPEED = 3
    const val SENSOR_RPM = 4
    const val SENSOR_FUEL = 6
    const val SENSOR_PARKING_BRAKE = 7
    const val SENSOR_GEAR = 8
    const val SENSOR_NIGHT_MODE = 10
    const val SENSOR_ENVIRONMENT_DATA = 11
    const val SENSOR_DRIVING_STATUS = 13

    // DrivingStatus.proto
    const val DRIVE_STATUS_UNRESTRICTED = 0
    const val DRIVE_STATUS_NO_VIDEO = 1

    // Gear.proto
    const val GEAR_NEUTRAL = 0
    const val GEAR_DRIVE = 100
    const val GEAR_PARK = 101
    const val GEAR_REVERSE = 102

    // TouchScreenType.proto
    const val TOUCHSCREEN_CAPACITIVE = 1

    // PointerAction.proto (matches Android MotionEvent constants)
    const val ACTION_DOWN = 0
    const val ACTION_UP = 1
    const val ACTION_MOVED = 2
    const val ACTION_POINTER_DOWN = 5
    const val ACTION_POINTER_UP = 6

    // Config.Status
    const val MEDIA_CONFIG_STATUS_WAIT = 1
    const val MEDIA_CONFIG_STATUS_READY = 2

    // WifiSecurityMode.proto / AccessPointType.proto
    const val WIFI_SEC_OPEN = 1
    const val WIFI_SEC_WPA2_PERSONAL = 5
    const val AP_TYPE_DYNAMIC = 1

    // Common Android KeyCodes advertised on InputSourceService
    val SUPPORTED_KEYCODES = intArrayOf(
        1, 2, 3, 4, 19, 20, 21, 22, 23, 66, 84, 85, 87, 88, 126, 127, 231, 65536, 65537, 65538,
    )

    fun channelName(channelId: Int): String = when (channelId) {
        CH_CONTROL -> "CTRL"
        CH_SENSOR -> "SENSOR"
        CH_MEDIA_SINK -> "MEDIA_SINK"
        CH_VIDEO -> "VIDEO"
        CH_MEDIA_AUDIO -> "AUDIO_MEDIA"
        CH_GUIDANCE_AUDIO -> "AUDIO_NAV"
        CH_SYSTEM_AUDIO -> "AUDIO_SYS"
        CH_TELEPHONY_AUDIO -> "AUDIO_TEL"
        CH_INPUT -> "INPUT"
        CH_MICROPHONE -> "MIC"
        CH_BLUETOOTH -> "BT"
        CH_WIFI_PROJECTION -> "WIFI"
        else -> "CH$channelId"
    }

    fun frameTypeName(frameType: Int): String = when (frameType and FRAME_BULK) {
        FRAME_BULK -> "BULK"
        FRAME_FIRST -> "FIRST"
        FRAME_LAST -> "LAST"
        else -> "MID"
    }
}

/**
 * Minimal zero-dependency protobuf wire writer (proto2/proto3 compatible).
 */
class ProtoWriter {
    private val out = ByteArrayOutputStream(64)

    fun writeVarint(value: Long) {
        var v = value
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7FL) or 0x80L).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7FL).toInt())
    }

    fun writeTag(fieldNumber: Int, wireType: Int) {
        writeVarint(((fieldNumber shl 3) or wireType).toLong())
    }

    fun writeInt32(fieldNumber: Int, value: Int) {
        writeTag(fieldNumber, 0)
        writeVarint(value.toLong())
    }

    fun writeUInt32(fieldNumber: Int, value: Int) {
        writeTag(fieldNumber, 0)
        writeVarint(value.toLong() and 0xFFFF_FFFFL)
    }

    fun writeSInt32(fieldNumber: Int, value: Int) {
        writeTag(fieldNumber, 0)
        val zigzag = ((value shl 1) xor (value shr 31)).toLong() and 0xFFFF_FFFFL
        writeVarint(zigzag)
    }

    fun writeInt64(fieldNumber: Int, value: Long) {
        writeTag(fieldNumber, 0)
        writeVarint(value)
    }

    fun writeBool(fieldNumber: Int, value: Boolean) {
        writeTag(fieldNumber, 0)
        out.write(if (value) 1 else 0)
    }

    fun writeBytes(fieldNumber: Int, value: ByteArray) {
        writeTag(fieldNumber, 2)
        writeVarint(value.size.toLong())
        out.write(value)
    }

    fun writeString(fieldNumber: Int, value: String) {
        writeBytes(fieldNumber, value.toByteArray(Charsets.UTF_8))
    }

    fun writeMessage(fieldNumber: Int, block: ProtoWriter.() -> Unit) {
        val nested = ProtoWriter()
        nested.block()
        writeBytes(fieldNumber, nested.toByteArray())
    }

    fun writePackedVarints(fieldNumber: Int, values: IntArray) {
        val nested = ProtoWriter()
        for (v in values) {
            nested.writeVarint(v.toLong() and 0xFFFF_FFFFL)
        }
        writeBytes(fieldNumber, nested.toByteArray())
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

/**
 * Minimal zero-dependency tolerant protobuf wire reader.
 */
class ProtoReader(private val data: ByteArray, start: Int = 0, private val end: Int = data.size) {
    private var pos = start

    fun hasMore(): Boolean = pos < end

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (pos < end && shift < 64) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw IllegalArgumentException("Truncated or malformed protobuf varint")
    }

    /** Returns `(fieldNumber to wireType)`, or `null` at EOF. */
    fun readTag(): Pair<Int, Int>? {
        if (pos >= end) return null
        val key = readVarint().toInt()
        val fieldNumber = key ushr 3
        val wireType = key and 0x07
        if (fieldNumber <= 0) return null
        return fieldNumber to wireType
    }

    fun readBytes(): ByteArray {
        val len = readVarint().toInt()
        if (len < 0 || pos + len > end) {
            throw IllegalArgumentException("Truncated protobuf length-delimited field: len=$len")
        }
        val slice = data.copyOfRange(pos, pos + len)
        pos += len
        return slice
    }

    fun readString(): String = readBytes().toString(Charsets.UTF_8)

    fun readBool(): Boolean = readVarint() != 0L

    fun readInt32(): Int = readVarint().toInt()

    fun readSInt32(): Int {
        val n = readVarint().toInt()
        return (n ushr 1) xor -(n and 1)
    }

    fun skipField(wireType: Int) {
        when (wireType) {
            0 -> readVarint()
            1 -> {
                if (pos + 8 > end) throw IllegalArgumentException("Truncated 64-bit field")
                pos += 8
            }
            2 -> {
                val len = readVarint().toInt()
                if (len < 0 || pos + len > end) throw IllegalArgumentException("Truncated length field")
                pos += len
            }
            5 -> {
                if (pos + 4 > end) throw IllegalArgumentException("Truncated 32-bit field")
                pos += 4
            }
            else -> throw IllegalArgumentException("Unsupported protobuf wireType=$wireType")
        }
    }
}

/**
 * Decoded 2-byte AAP frame header.
 */
data class AapFrameHeader(
    val channelId: Int,
    val frameType: Int,
    val encrypted: Boolean,
    val isControlMessage: Boolean,
) {
    fun encodeFlags(): Byte {
        val enc = if (encrypted) AapConstants.ENC_ENCRYPTED else AapConstants.ENC_PLAIN
        val type = if (isControlMessage) AapConstants.MSG_TYPE_CONTROL else AapConstants.MSG_TYPE_SPECIFIC
        return (enc or type or (frameType and AapConstants.FRAME_BULK)).toByte()
    }

    companion object {
        fun decode(channelByte: Byte, flagsByte: Byte): AapFrameHeader {
            val flags = flagsByte.toInt() and 0xFF
            return AapFrameHeader(
                channelId = channelByte.toInt() and 0xFF,
                frameType = flags and AapConstants.FRAME_BULK,
                encrypted = (flags and AapConstants.ENC_ENCRYPTED) != 0,
                isControlMessage = (flags and AapConstants.MSG_TYPE_CONTROL) != 0,
            )
        }
    }
}

/**
 * Wire-level AAP frame (`[ch:1][flags:1][len:2 BE][totalLen:4 BE if FIRST-only][payload:len]`).
 */
data class AapRawFrame(
    val header: AapFrameHeader,
    val payload: ByteArray,
    val totalLength: Int? = null,
) {
    fun toWireBytes(): ByteArray {
        val extra = if (totalLength != null && header.frameType == AapConstants.FRAME_FIRST) 4 else 0
        val buf = ByteBuffer.allocate(4 + extra + payload.size).order(ByteOrder.BIG_ENDIAN)
        buf.put(header.channelId.toByte())
        buf.put(header.encodeFlags())
        buf.putShort((payload.size and 0xFFFF).toShort())
        if (extra == 4 && totalLength != null) {
            buf.putInt(totalLength)
        }
        buf.put(payload)
        return buf.array()
    }
}

/**
 * Assembled logical AAP message after multi-frame defragmentation and decryption.
 */
data class AapMessage(
    val channelId: Int,
    val isControlMessage: Boolean,
    val encrypted: Boolean,
    val messageId: Int,
    val body: ByteArray,
)

/**
 * Stateful stream defragmenter for incoming AAP frames across all channels.
 */
class AapFrameDefragmenter {
    private class PendingBuffer(
        var isControl: Boolean,
        var encrypted: Boolean,
        val expectedTotal: Int,
        val stream: ByteArrayOutputStream,
    )

    private val pendingByChannel = mutableMapOf<Int, PendingBuffer>()

    /**
     * Feeds one raw frame payload (already decrypted if `header.encrypted`).
     * Returns a completed payload byte array (including leading 2-byte big-endian `messageId`)
     * when `BULK` or `LAST` arrives, otherwise `null`.
     */
    fun feed(header: AapFrameHeader, payload: ByteArray, totalSizeHint: Int? = null): ByteArray? {
        val channel = header.channelId
        return when (header.frameType and AapConstants.FRAME_BULK) {
            AapConstants.FRAME_BULK -> {
                pendingByChannel.remove(channel)
                payload
            }
            AapConstants.FRAME_FIRST -> {
                val expected = (totalSizeHint ?: payload.size).coerceAtLeast(payload.size)
                if (expected > AapConstants.MAX_MESSAGE_BYTES) {
                    throw IllegalArgumentException("AAP message exceeds max size: $expected")
                }
                val stream = ByteArrayOutputStream(expected.coerceAtMost(65_536))
                stream.write(payload)
                pendingByChannel[channel] = PendingBuffer(
                    isControl = header.isControlMessage,
                    encrypted = header.encrypted,
                    expectedTotal = expected,
                    stream = stream,
                )
                null
            }
            AapConstants.FRAME_MIDDLE -> {
                val buf = pendingByChannel[channel] ?: return null
                if (buf.stream.size() + payload.size > AapConstants.MAX_MESSAGE_BYTES) {
                    pendingByChannel.remove(channel)
                    throw IllegalArgumentException("AAP fragmented message overflow on ch=$channel")
                }
                buf.stream.write(payload)
                null
            }
            AapConstants.FRAME_LAST -> {
                val buf = pendingByChannel.remove(channel) ?: return payload
                if (buf.stream.size() + payload.size > AapConstants.MAX_MESSAGE_BYTES) {
                    throw IllegalArgumentException("AAP fragmented message overflow on ch=$channel")
                }
                buf.stream.write(payload)
                buf.stream.toByteArray()
            }
            else -> null
        }
    }

    fun clear() {
        pendingByChannel.clear()
    }
}

/**
 * Helper codec for framing AAP messages and building/parsing key protobuf payloads.
 */
object AapFrameCodec {

    /** Splits a logical message payload (`[msgId:2 BE][body]`) into wire-sized raw frames. */
    fun buildRawFrames(
        channelId: Int,
        isControlMessage: Boolean,
        encrypted: Boolean,
        messagePayload: ByteArray,
        maxChunkSize: Int = AapConstants.MAX_FRAME_PAYLOAD_BYTES,
    ): List<AapRawFrame> {
        val safeChunk = maxChunkSize.coerceIn(64, AapConstants.MAX_FRAME_PAYLOAD_BYTES)
        if (messagePayload.size <= safeChunk) {
            return listOf(
                AapRawFrame(
                    header = AapFrameHeader(channelId, AapConstants.FRAME_BULK, encrypted, isControlMessage),
                    payload = messagePayload,
                ),
            )
        }
        val frames = mutableListOf<AapRawFrame>()
        var offset = 0
        while (offset < messagePayload.size) {
            val end = (offset + safeChunk).coerceAtMost(messagePayload.size)
            val isFirst = offset == 0
            val isLast = end == messagePayload.size
            val frameType = when {
                isFirst -> AapConstants.FRAME_FIRST
                isLast -> AapConstants.FRAME_LAST
                else -> AapConstants.FRAME_MIDDLE
            }
            frames.add(
                AapRawFrame(
                    header = AapFrameHeader(channelId, frameType, encrypted, isControlMessage),
                    payload = messagePayload.copyOfRange(offset, end),
                    totalLength = if (isFirst) messagePayload.size else null,
                ),
            )
            offset = end
        }
        return frames
    }

    fun prependMessageId(messageId: Int, body: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(2 + body.size).order(ByteOrder.BIG_ENDIAN)
        buf.putShort((messageId and 0xFFFF).toShort())
        buf.put(body)
        return buf.array()
    }

    fun extractMessageId(fullPayload: ByteArray): Pair<Int, ByteArray> {
        if (fullPayload.size < 2) {
            throw IllegalArgumentException("AAP message too short for messageId: ${fullPayload.size}")
        }
        val id = ((fullPayload[0].toInt() and 0xFF) shl 8) or (fullPayload[1].toInt() and 0xFF)
        val body = if (fullPayload.size == 2) ByteArray(0) else fullPayload.copyOfRange(2, fullPayload.size)
        return id to body
    }

    // ---- Control Messages ----

    fun encodeVersionRequest(
        major: Int = AapConstants.PROTOCOL_MAJOR,
        minor: Int = AapConstants.PROTOCOL_MINOR,
    ): ByteArray {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
        buf.putShort(major.toShort())
        buf.putShort(minor.toShort())
        return buf.array()
    }

    fun encodeVersionResponse(major: Int, minor: Int, status: Int = AapConstants.STATUS_SUCCESS): ByteArray {
        val buf = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
        buf.putShort(major.toShort())
        buf.putShort(minor.toShort())
        buf.putShort(status.toShort())
        return buf.array()
    }

    data class VersionResponse(val major: Int, val minor: Int, val status: Int)

    fun parseVersionResponse(body: ByteArray): VersionResponse {
        if (body.size < 6) {
            val maj = if (body.size >= 2) ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF) else 0
            val min = if (body.size >= 4) ((body[2].toInt() and 0xFF) shl 8) or (body[3].toInt() and 0xFF) else 0
            return VersionResponse(maj, min, AapConstants.STATUS_NO_COMPATIBLE_VERSION)
        }
        val buf = ByteBuffer.wrap(body).order(ByteOrder.BIG_ENDIAN)
        return VersionResponse(
            major = buf.short.toInt() and 0xFFFF,
            minor = buf.short.toInt() and 0xFFFF,
            status = buf.short.toInt(),
        )
    }

    fun encodeAuthComplete(status: Int = AapConstants.STATUS_SUCCESS): ByteArray =
        ProtoWriter().apply { writeInt32(1, status) }.toByteArray()

    data class ServiceDiscoveryReq(val labelText: String = "", val deviceName: String = "")

    fun parseServiceDiscoveryRequest(body: ByteArray): ServiceDiscoveryReq {
        var label = ""
        var device = ""
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    4 -> label = r.readString()
                    5 -> device = r.readString()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return ServiceDiscoveryReq(label, device)
    }

    fun encodeServiceDiscoveryResponse(
        config: AndroidAutoConfig,
        vehicleMake: String = "OpenOBD",
        vehicleModel: String = "Crankshaft HU",
        vehicleYear: String = "2026",
        vehicleId: String = "OPENOBD-HU-0001",
    ): ByteArray = ProtoWriter().apply {
        // Channel 1: SensorSourceService
        writeMessage(1) {
            writeInt32(1, AapConstants.CH_SENSOR)
            writeMessage(2) {
                val sensorTypes = intArrayOf(
                    AapConstants.SENSOR_LOCATION,
                    AapConstants.SENSOR_SPEED,
                    AapConstants.SENSOR_RPM,
                    AapConstants.SENSOR_FUEL,
                    AapConstants.SENSOR_PARKING_BRAKE,
                    AapConstants.SENSOR_GEAR,
                    AapConstants.SENSOR_NIGHT_MODE,
                    AapConstants.SENSOR_ENVIRONMENT_DATA,
                    AapConstants.SENSOR_DRIVING_STATUS,
                )
                for (st in sensorTypes) {
                    writeMessage(1) { writeInt32(1, st) }
                }
            }
        }
        // Channel 3: Video MediaSinkService (H.264)
        writeMessage(1) {
            writeInt32(1, AapConstants.CH_VIDEO)
            writeMessage(3) {
                writeInt32(1, AapConstants.CODEC_VIDEO_H264_BP)
                writeMessage(4) {
                    writeInt32(1, config.resolution.wireCode)
                    writeInt32(2, config.frameRate.wireCode)
                    writeUInt32(3, 0) // width_margin
                    writeUInt32(4, 0) // height_margin
                    writeUInt32(5, config.dpi)
                    writeUInt32(6, 0) // decoder_additional_depth
                    writeUInt32(7, 500) // viewing_distance
                    writeUInt32(8, 10_000) // pixel_aspect_ratio_e4 (1.0)
                    writeUInt32(9, config.dpi)
                    writeInt32(10, AapConstants.CODEC_VIDEO_H264_BP)
                }
            }
        }
        // Channel 4: Media Audio (48kHz stereo 16-bit PCM)
        if (config.audioMediaEnabled) {
            writeMessage(1) {
                writeInt32(1, AapConstants.CH_MEDIA_AUDIO)
                writeMessage(3) {
                    writeInt32(1, AapConstants.CODEC_AUDIO_PCM)
                    writeInt32(2, AapConstants.AUDIO_STREAM_MEDIA)
                    writeMessage(3) {
                        writeUInt32(1, 48_000)
                        writeUInt32(2, 16)
                        writeUInt32(3, 2)
                    }
                }
            }
        }
        // Channel 5: Guidance Audio (16kHz mono 16-bit PCM)
        if (config.audioGuidanceEnabled) {
            writeMessage(1) {
                writeInt32(1, AapConstants.CH_GUIDANCE_AUDIO)
                writeMessage(3) {
                    writeInt32(1, AapConstants.CODEC_AUDIO_PCM)
                    writeInt32(2, AapConstants.AUDIO_STREAM_GUIDANCE)
                    writeMessage(3) {
                        writeUInt32(1, 16_000)
                        writeUInt32(2, 16)
                        writeUInt32(3, 1)
                    }
                }
            }
        }
        // Channel 6: System Audio (16kHz mono 16-bit PCM)
        if (config.audioSystemEnabled) {
            writeMessage(1) {
                writeInt32(1, AapConstants.CH_SYSTEM_AUDIO)
                writeMessage(3) {
                    writeInt32(1, AapConstants.CODEC_AUDIO_PCM)
                    writeInt32(2, AapConstants.AUDIO_STREAM_SYSTEM_AUDIO)
                    writeMessage(3) {
                        writeUInt32(1, 16_000)
                        writeUInt32(2, 16)
                        writeUInt32(3, 1)
                    }
                }
            }
        }
        // Channel 8: InputSourceService (Capacitive Touchscreen + KeyCodes)
        writeMessage(1) {
            writeInt32(1, AapConstants.CH_INPUT)
            writeMessage(4) {
                writePackedVarints(1, AapConstants.SUPPORTED_KEYCODES)
                writeMessage(2) {
                    writeInt32(1, config.resolution.width)
                    writeInt32(2, config.resolution.height)
                    writeInt32(3, AapConstants.TOUCHSCREEN_CAPACITIVE)
                }
            }
        }
        // Channel 9: Microphone MediaSourceService (16kHz mono 16-bit PCM)
        if (config.micEnabled) {
            writeMessage(1) {
                writeInt32(1, AapConstants.CH_MICROPHONE)
                writeMessage(5) {
                    writeInt32(1, AapConstants.CODEC_AUDIO_PCM)
                    writeMessage(2) {
                        writeUInt32(1, 16_000)
                        writeUInt32(2, 16)
                        writeUInt32(3, 1)
                    }
                }
            }
        }
        // Driver position (field 6)
        writeInt32(6, config.driverPosition.wireCode)
        // Deprecated legacy strings kept for older Android Auto versions
        writeString(2, vehicleMake)
        writeString(3, vehicleModel)
        writeString(4, vehicleYear)
        writeString(5, vehicleId)
        writeString(7, "OpenOBD")
        writeString(8, "Crankshaft Head Unit")
        writeString(9, "1.0.0")
        writeString(10, "1.0.0")
        writeBool(11, true)
        writeString(14, "OpenOBD Crankshaft HU")
        writeBool(15, false)
        // HeadUnitInfo (field 17)
        writeMessage(17) {
            writeString(1, vehicleMake)
            writeString(2, vehicleModel)
            writeString(3, vehicleYear)
            writeString(4, vehicleId)
            writeString(5, "OpenOBD")
            writeString(6, "Crankshaft Head Unit")
            writeString(7, "1.0.0")
            writeString(8, "1.0.0")
        }
    }.toByteArray()

    data class ChannelOpenReq(val priority: Int, val serviceId: Int)

    fun parseChannelOpenRequest(body: ByteArray): ChannelOpenReq {
        var priority = 0
        var serviceId = 0
        val r = ProtoReader(body)
        while (r.hasMore()) {
            val tag = r.readTag() ?: break
            when (tag.first) {
                1 -> priority = r.readSInt32()
                2 -> serviceId = r.readInt32()
                else -> r.skipField(tag.second)
            }
        }
        return ChannelOpenReq(priority, serviceId)
    }

    fun encodeChannelOpenResponse(status: Int = AapConstants.STATUS_SUCCESS): ByteArray =
        ProtoWriter().apply { writeInt32(1, status) }.toByteArray()

    fun encodePingRequest(timestampMs: Long, bugReport: Boolean = false): ByteArray =
        ProtoWriter().apply {
            writeInt64(1, timestampMs)
            writeBool(2, bugReport)
        }.toByteArray()

    fun parsePingTimestamp(body: ByteArray): Long {
        var ts = 0L
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    1 -> ts = r.readVarint()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return ts
    }

    fun encodePingResponse(timestampMs: Long): ByteArray =
        ProtoWriter().apply { writeInt64(1, timestampMs) }.toByteArray()

    fun parseAudioFocusRequest(body: ByteArray): Int {
        var req = AapConstants.AUDIO_FOCUS_REQ_GAIN
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    1 -> req = r.readInt32()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return req
    }

    fun encodeAudioFocusNotification(state: Int, unsolicited: Boolean = false): ByteArray =
        ProtoWriter().apply {
            writeInt32(1, state)
            writeBool(2, unsolicited)
        }.toByteArray()

    fun parseNavFocusRequest(body: ByteArray): Int {
        var focus = AapConstants.NAV_FOCUS_PROJECTED
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    1 -> focus = r.readInt32()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return focus
    }

    fun encodeNavFocusNotification(focusType: Int): ByteArray =
        ProtoWriter().apply { writeInt32(1, focusType) }.toByteArray()

    fun parseVoiceSessionStatus(body: ByteArray): Int {
        var status = 0
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    1 -> status = r.readInt32()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return status
    }

    fun encodeByeByeRequest(reason: Int = 1): ByteArray =
        ProtoWriter().apply { writeInt32(1, reason) }.toByteArray()

    fun encodeByeByeResponse(): ByteArray = ByteArray(0)

    // ---- Media Sink Messages ----

    fun encodeMediaConfig(
        status: Int = AapConstants.MEDIA_CONFIG_STATUS_READY,
        maxUnacked: Int = 1,
    ): ByteArray = ProtoWriter().apply {
        writeInt32(1, status)
        writeUInt32(2, maxUnacked)
        writeUInt32(3, 0) // configuration_indices[0]
    }.toByteArray()

    data class MediaStartIndication(val sessionId: Int, val configIndex: Int)

    fun parseMediaStart(body: ByteArray): MediaStartIndication {
        var session = 0
        var idx = 0
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    1 -> session = r.readInt32()
                    2 -> idx = r.readInt32()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return MediaStartIndication(session, idx)
    }

    fun encodeMediaAck(sessionId: Int, ackCount: Int = 1): ByteArray =
        ProtoWriter().apply {
            writeInt32(1, sessionId)
            writeUInt32(2, ackCount)
        }.toByteArray()

    fun encodeVideoFocusNotification(
        focusMode: Int = AapConstants.VIDEO_FOCUS_PROJECTED,
        unsolicited: Boolean = true,
    ): ByteArray = ProtoWriter().apply {
        writeInt32(1, focusMode)
        writeBool(2, unsolicited)
    }.toByteArray()

    fun encodeMicResponse(status: Int = AapConstants.STATUS_SUCCESS, sessionId: Int = 0): ByteArray =
        ProtoWriter().apply {
            writeInt32(1, status)
            writeInt32(2, sessionId)
        }.toByteArray()

    // ---- Input Messages ----

    data class TouchPointer(val x: Int, val y: Int, val pointerId: Int)

    fun encodeTouchInputReport(
        timestampMicros: Long,
        pointers: List<TouchPointer>,
        actionIndex: Int,
        action: Int,
    ): ByteArray = ProtoWriter().apply {
        writeInt64(1, timestampMicros)
        writeMessage(3) {
            for (p in pointers) {
                writeMessage(1) {
                    writeUInt32(1, p.x.coerceAtLeast(0))
                    writeUInt32(2, p.y.coerceAtLeast(0))
                    writeUInt32(3, p.pointerId.coerceAtLeast(0))
                }
            }
            writeUInt32(2, actionIndex.coerceAtLeast(0))
            writeInt32(3, action)
        }
    }.toByteArray()

    fun encodeKeyInputReport(
        timestampMicros: Long,
        keyCode: Int,
        down: Boolean,
        metaState: Int = 0,
        longPress: Boolean = false,
    ): ByteArray = ProtoWriter().apply {
        writeInt64(1, timestampMicros)
        writeMessage(4) {
            writeMessage(1) {
                writeUInt32(1, keyCode)
                writeBool(2, down)
                writeUInt32(3, metaState)
                if (longPress) writeBool(4, true)
            }
        }
    }.toByteArray()

    // ---- Sensor Messages ----

    fun parseSensorRequest(body: ByteArray): Pair<Int, Long> {
        var sensorType = 0
        var period = 0L
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    1 -> sensorType = r.readInt32()
                    2 -> period = r.readVarint()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return sensorType to period
    }

    fun encodeSensorResponse(status: Int = AapConstants.STATUS_SUCCESS): ByteArray =
        ProtoWriter().apply { writeInt32(1, status) }.toByteArray()

    fun encodeSensorBatch(
        snapshot: AaSensorSnapshot,
        requestedTypes: Set<Int>,
    ): ByteArray = ProtoWriter().apply {
        val includeAll = requestedTypes.isEmpty()
        // 1: LocationData
        if ((includeAll || AapConstants.SENSOR_LOCATION in requestedTypes) &&
            snapshot.latitude != null && snapshot.longitude != null
        ) {
            writeMessage(1) {
                writeInt32(2, (snapshot.latitude * 1e7).roundToInt())
                writeInt32(3, (snapshot.longitude * 1e7).roundToInt())
                snapshot.accuracyM?.let { writeUInt32(4, (it * 1000f).roundToInt().coerceAtLeast(0)) }
                snapshot.altitudeM?.let { writeInt32(5, (it * 100.0).roundToInt()) }
                snapshot.speedKmh?.let { writeInt32(6, ((it / 3.6) * 1000.0).roundToInt()) }
                snapshot.bearingDeg?.let { writeInt32(7, (it * 1e6f).roundToInt()) }
            }
        }
        // 3: SpeedData (m/s * 1000)
        if ((includeAll || AapConstants.SENSOR_SPEED in requestedTypes) && snapshot.speedKmh != null) {
            writeMessage(3) {
                writeInt32(1, ((snapshot.speedKmh / 3.6) * 1000.0).roundToInt())
            }
        }
        // 4: RpmData (rpm * 1000)
        if ((includeAll || AapConstants.SENSOR_RPM in requestedTypes) && snapshot.rpm != null) {
            writeMessage(4) {
                writeInt32(1, (snapshot.rpm * 1000.0).roundToInt())
            }
        }
        // 6: FuelData
        if ((includeAll || AapConstants.SENSOR_FUEL in requestedTypes) && snapshot.fuelLevelPct != null) {
            writeMessage(6) {
                writeInt32(1, snapshot.fuelLevelPct.roundToInt().coerceIn(0, 100))
                writeBool(3, snapshot.fuelLevelPct < 15.0)
            }
        }
        // 7: ParkingBrakeData
        if (includeAll || AapConstants.SENSOR_PARKING_BRAKE in requestedTypes) {
            writeMessage(7) {
                writeBool(1, snapshot.parkingBrake)
            }
        }
        // 8: GearData
        if (includeAll || AapConstants.SENSOR_GEAR in requestedTypes) {
            writeMessage(8) {
                writeInt32(1, snapshot.gearCode)
            }
        }
        // 10: NightModeData
        if (includeAll || AapConstants.SENSOR_NIGHT_MODE in requestedTypes) {
            writeMessage(10) {
                writeBool(1, snapshot.nightMode)
            }
        }
        // 11: EnvironmentData
        if ((includeAll || AapConstants.SENSOR_ENVIRONMENT_DATA in requestedTypes) && snapshot.ambientTempC != null) {
            writeMessage(11) {
                writeInt32(1, (snapshot.ambientTempC * 1000.0).roundToInt())
            }
        }
        // 13: DrivingStatusData
        if (includeAll || AapConstants.SENSOR_DRIVING_STATUS in requestedTypes) {
            writeMessage(13) {
                writeInt32(1, snapshot.drivingStatus)
            }
        }
    }.toByteArray()

    // ---- Wireless AA Bluetooth RFCOMM Bootstrap Framing ----

    fun encodeRfcommPacket(messageId: Int, body: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(4 + body.size).order(ByteOrder.BIG_ENDIAN)
        buf.putShort((body.size and 0xFFFF).toShort())
        buf.putShort((messageId and 0xFFFF).toShort())
        buf.put(body)
        return buf.array()
    }

    fun encodeWifiStartRequest(ipAddress: String, port: Int = AndroidAutoConfig.DEFAULT_AAP_PORT): ByteArray {
        val body = ProtoWriter().apply {
            writeString(1, ipAddress)
            writeUInt32(2, port)
        }.toByteArray()
        return encodeRfcommPacket(AapConstants.AAW_WIFI_START_REQUEST, body)
    }

    fun encodeWifiInfoResponse(
        ssid: String,
        password: String,
        bssid: String = "02:00:00:00:00:00",
        securityMode: Int = AapConstants.WIFI_SEC_WPA2_PERSONAL,
        accessPointType: Int = AapConstants.AP_TYPE_DYNAMIC,
    ): ByteArray {
        val body = ProtoWriter().apply {
            writeString(1, ssid)
            writeString(2, password)
            writeString(3, bssid)
            writeInt32(4, securityMode)
            writeInt32(5, accessPointType)
        }.toByteArray()
        return encodeRfcommPacket(AapConstants.AAW_WIFI_INFO_RESPONSE, body)
    }

    fun parseWifiStartRequest(body: ByteArray): Pair<String, Int> {
        var ip = ""
        var port = AndroidAutoConfig.DEFAULT_AAP_PORT
        runCatching {
            val r = ProtoReader(body)
            while (r.hasMore()) {
                val tag = r.readTag() ?: break
                when (tag.first) {
                    1 -> ip = r.readString()
                    2 -> port = r.readInt32()
                    else -> r.skipField(tag.second)
                }
            }
        }
        return ip to port
    }
}
