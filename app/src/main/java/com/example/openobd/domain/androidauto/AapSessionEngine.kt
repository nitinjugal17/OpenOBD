package com.example.openobd.domain.androidauto

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.roundToInt

/**
 * Callback interface decoupling the pure-Kotlin AAP session state machine from Android
 * sockets, TLS `SSLEngine`, `MediaCodec`, `AudioTrack`, and `AudioRecord`.
 */
interface AapSessionCallbacks {
    /** Sends a logical AAP message (`[msgId:2 BE][body]`), encrypting if `encrypted == true`. */
    fun sendMessage(channelId: Int, isControlMessage: Boolean, encrypted: Boolean, messageId: Int, body: ByteArray)

    /** Handles an inbound TLS handshake chunk received inside `MESSAGE_ENCAPSULATED_SSL`. */
    fun onTlsHandshakeChunk(data: ByteArray)

    /** Called once `VERSION_RESPONSE` succeeds so the transport starts TLS handshake. */
    fun onStartTlsHandshake()

    /** Called with raw H.264 CSD (`SPS`/`PPS`) codec config bytes on channel 3. */
    fun onVideoCodecConfig(data: ByteArray)

    /** Called with an H.264 video access unit (after optional 8-byte BE timestamp header). */
    fun onVideoFrame(timestampUs: Long, data: ByteArray)

    /** Called with raw PCM audio chunk on channel 4/5/6. */
    fun onAudioPcm(channelId: Int, timestampUs: Long, data: ByteArray)

    /** Called when video stream starts or stops. */
    fun onVideoStreamActive(active: Boolean)

    /** Called when the phone opens or closes microphone capture. */
    fun onMicrophoneActive(active: Boolean)

    /** Called on phase/status transitions. */
    fun onPhaseChanged(phase: AaSessionPhase, statusText: String)

    /** Called when metadata/counters update. */
    fun onSessionMetadata(
        protocolMajor: Int? = null,
        protocolMinor: Int? = null,
        phoneName: String? = null,
        phoneInfo: String? = null,
        audioFocus: String? = null,
        navFocus: Boolean? = null,
        voiceActive: Boolean? = null,
        activeChannels: List<Int>? = null,
        lastError: String? = null,
        pingLatencyMs: Long? = null,
    )

    /** Called for each TX/RX frame log entry. */
    fun onLogFrame(entry: AaFrameLogEntry)
}

/**
 * Pure-Kotlin Android Auto Protocol (AAP/GAL) Head Unit session engine.
 * Handles control handshake, dynamic channel opening, media sink ACK pacing,
 * sensor subscription + live OBD `SensorBatch` emission, and touch/key input forwarding.
 */
class AapSessionEngine(
    private val configProvider: () -> AndroidAutoConfig,
    private val callbacks: AapSessionCallbacks,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    @Volatile var phase: AaSessionPhase = AaSessionPhase.DISCONNECTED
        private set

    @Volatile var tlsActive: Boolean = false
        private set

    private val openChannels = CopyOnWriteArraySet<Int>()
    private val requestedSensors = CopyOnWriteArraySet<Int>()
    private val videoSessionId = java.util.concurrent.atomic.AtomicInteger(0)
    private val audioSessionIds = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    @Volatile private var lastPingSentMs: Long = 0L

    fun beginSession() {
        tlsActive = false
        openChannels.clear()
        requestedSensors.clear()
        videoSessionId.set(0)
        audioSessionIds.clear()
        transition(AaSessionPhase.VERSION_NEGOTIATION, "Sending AAP VersionRequest v1.7…")
        send(
            channelId = AapConstants.CH_CONTROL,
            isControlMessage = false,
            encrypted = false,
            messageId = AapConstants.CTRL_VERSION_REQUEST,
            body = AapFrameCodec.encodeVersionRequest(AapConstants.PROTOCOL_MAJOR, AapConstants.PROTOCOL_MINOR),
            summary = "VersionRequest ${AapConstants.PROTOCOL_MAJOR}.${AapConstants.PROTOCOL_MINOR}",
        )
    }

    fun markTlsReady() {
        tlsActive = true
        transition(AaSessionPhase.SERVICE_DISCOVERY, "TLS ready — sending AuthComplete")
        send(
            channelId = AapConstants.CH_CONTROL,
            isControlMessage = false,
            encrypted = false,
            messageId = AapConstants.CTRL_AUTH_COMPLETE,
            body = AapFrameCodec.encodeAuthComplete(AapConstants.STATUS_SUCCESS),
            summary = "AuthComplete(STATUS_SUCCESS)",
        )
    }

    fun sendPing() {
        val now = clockMs()
        lastPingSentMs = now
        send(
            channelId = AapConstants.CH_CONTROL,
            isControlMessage = false,
            encrypted = false,
            messageId = AapConstants.CTRL_PING_REQUEST,
            body = AapFrameCodec.encodePingRequest(now),
            summary = "PingRequest ts=$now",
        )
    }

    fun sendVideoFocus(projected: Boolean) {
        if (AapConstants.CH_VIDEO !in openChannels && phase != AaSessionPhase.PROJECTION_ACTIVE) return
        send(
            channelId = AapConstants.CH_VIDEO,
            isControlMessage = false,
            encrypted = tlsActive,
            messageId = AapConstants.MEDIA_VIDEO_FOCUS_NOTIFICATION,
            body = AapFrameCodec.encodeVideoFocusNotification(
                focusMode = if (projected) AapConstants.VIDEO_FOCUS_PROJECTED else AapConstants.VIDEO_FOCUS_NATIVE,
                unsolicited = true,
            ),
            summary = if (projected) "VideoFocus(PROJECTED)" else "VideoFocus(NATIVE)",
        )
    }

    fun sendSensorBatch(snapshot: AaSensorSnapshot) {
        if (AapConstants.CH_SENSOR !in openChannels) return
        val body = AapFrameCodec.encodeSensorBatch(snapshot, requestedSensors)
        if (body.isEmpty()) return
        send(
            channelId = AapConstants.CH_SENSOR,
            isControlMessage = false,
            encrypted = tlsActive,
            messageId = AapConstants.SENSOR_BATCH,
            body = body,
            summary = "SensorBatch spd=${snapshot.speedLabel()} rpm=${snapshot.rpmLabel()} night=${snapshot.nightMode}",
        )
    }

    fun sendTouchEvent(
        pointers: List<AapFrameCodec.TouchPointer>,
        actionIndex: Int,
        action: Int,
    ) {
        if (AapConstants.CH_INPUT !in openChannels) return
        val body = AapFrameCodec.encodeTouchInputReport(
            timestampMicros = clockMs() * 1000L,
            pointers = pointers,
            actionIndex = actionIndex,
            action = action,
        )
        send(
            channelId = AapConstants.CH_INPUT,
            isControlMessage = false,
            encrypted = tlsActive,
            messageId = AapConstants.INPUT_REPORT,
            body = body,
            summary = "TouchEvent action=$action ptrs=${pointers.size}",
        )
    }

    fun sendKeyEvent(keyCode: Int, down: Boolean, longPress: Boolean = false) {
        if (AapConstants.CH_INPUT !in openChannels) return
        val body = AapFrameCodec.encodeKeyInputReport(
            timestampMicros = clockMs() * 1000L,
            keyCode = keyCode,
            down = down,
            longPress = longPress,
        )
        send(
            channelId = AapConstants.CH_INPUT,
            isControlMessage = false,
            encrypted = tlsActive,
            messageId = AapConstants.INPUT_REPORT,
            body = body,
            summary = "KeyEvent code=$keyCode down=$down",
        )
    }

    fun sendMicrophoneData(pcmBytes: ByteArray) {
        if (AapConstants.CH_MICROPHONE !in openChannels || pcmBytes.isEmpty()) return
        val tsUs = clockMs() * 1000L
        val payload = ByteBuffer.allocate(8 + pcmBytes.size).order(ByteOrder.BIG_ENDIAN).apply {
            putLong(tsUs)
            put(pcmBytes)
        }.array()
        send(
            channelId = AapConstants.CH_MICROPHONE,
            isControlMessage = false,
            encrypted = tlsActive,
            messageId = AapConstants.MEDIA_DATA,
            body = payload,
            summary = "MicPCM ${pcmBytes.size}B",
        )
    }

    fun sendByeBye() {
        transition(AaSessionPhase.STOPPING, "Sending ByeBye…")
        runCatching {
            send(
                channelId = AapConstants.CH_CONTROL,
                isControlMessage = false,
                encrypted = tlsActive,
                messageId = AapConstants.CTRL_BYEBYE_REQUEST,
                body = AapFrameCodec.encodeByeByeRequest(1),
                summary = "ByeByeRequest",
            )
        }
    }

    /** Handles a fully reassembled & decrypted AAP message. */
    fun handleIncomingMessage(message: AapMessage) {
        logRx(message, summarizeIncoming(message))
        when {
            message.channelId == AapConstants.CH_CONTROL -> handleControlMessage(message)
            message.isControlMessage -> handleChannelControlMessage(message)
            message.channelId == AapConstants.CH_SENSOR -> handleSensorMessage(message)
            message.channelId == AapConstants.CH_VIDEO -> handleVideoMessage(message)
            message.channelId in AUDIO_CHANNELS -> handleAudioMessage(message)
            message.channelId == AapConstants.CH_INPUT -> handleInputMessage(message)
            message.channelId == AapConstants.CH_MICROPHONE -> handleMicMessage(message)
            else -> Unit
        }
    }

    private fun handleControlMessage(msg: AapMessage) {
        when (msg.messageId) {
            AapConstants.CTRL_VERSION_RESPONSE -> {
                val ver = AapFrameCodec.parseVersionResponse(msg.body)
                callbacks.onSessionMetadata(protocolMajor = ver.major, protocolMinor = ver.minor)
                if (ver.status != AapConstants.STATUS_SUCCESS) {
                    fail("Incompatible AAP version ${ver.major}.${ver.minor} (status=${ver.status})")
                    return
                }
                transition(
                    AaSessionPhase.TLS_HANDSHAKE,
                    "Negotiated AAP ${ver.major}.${ver.minor} — starting TLS handshake…",
                )
                callbacks.onStartTlsHandshake()
            }
            AapConstants.CTRL_ENCAPSULATED_SSL -> {
                callbacks.onTlsHandshakeChunk(msg.body)
            }
            AapConstants.CTRL_SERVICE_DISCOVERY_REQUEST -> {
                val req = AapFrameCodec.parseServiceDiscoveryRequest(msg.body)
                callbacks.onSessionMetadata(
                    phoneName = req.deviceName.ifBlank { req.labelText }.ifBlank { "Android Phone" },
                    phoneInfo = req.labelText,
                )
                val cfg = configProvider()
                val resp = AapFrameCodec.encodeServiceDiscoveryResponse(cfg)
                send(
                    channelId = AapConstants.CH_CONTROL,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.CTRL_SERVICE_DISCOVERY_RESPONSE,
                    body = resp,
                    summary = "ServiceDiscoveryResponse (${cfg.resolution.label} ${cfg.frameRate.label} ${cfg.driverPosition.shortLabel})",
                )
                transition(AaSessionPhase.PROJECTION_ACTIVE, "Services advertised — opening channels…")
            }
            AapConstants.CTRL_PING_REQUEST -> {
                val ts = AapFrameCodec.parsePingTimestamp(msg.body)
                send(
                    channelId = AapConstants.CH_CONTROL,
                    isControlMessage = false,
                    encrypted = false,
                    messageId = AapConstants.CTRL_PING_RESPONSE,
                    body = AapFrameCodec.encodePingResponse(ts),
                    summary = "PingResponse ts=$ts",
                )
            }
            AapConstants.CTRL_PING_RESPONSE -> {
                val ts = AapFrameCodec.parsePingTimestamp(msg.body)
                val rtt = (clockMs() - (if (ts > 0L) ts else lastPingSentMs)).coerceAtLeast(0L)
                callbacks.onSessionMetadata(pingLatencyMs = rtt)
            }
            AapConstants.CTRL_AUDIO_FOCUS_REQUEST -> {
                val reqType = AapFrameCodec.parseAudioFocusRequest(msg.body)
                val replyState = when (reqType) {
                    AapConstants.AUDIO_FOCUS_REQ_GAIN -> AapConstants.AUDIO_FOCUS_STATE_GAIN
                    AapConstants.AUDIO_FOCUS_REQ_GAIN_TRANSIENT -> AapConstants.AUDIO_FOCUS_STATE_GAIN_TRANSIENT
                    AapConstants.AUDIO_FOCUS_REQ_GAIN_TRANSIENT_MAY_DUCK -> AapConstants.AUDIO_FOCUS_STATE_GAIN_TRANSIENT_GUIDANCE_ONLY
                    else -> AapConstants.AUDIO_FOCUS_STATE_LOSS
                }
                val label = when (replyState) {
                    AapConstants.AUDIO_FOCUS_STATE_GAIN -> "GAIN"
                    AapConstants.AUDIO_FOCUS_STATE_GAIN_TRANSIENT -> "TRANSIENT"
                    AapConstants.AUDIO_FOCUS_STATE_GAIN_TRANSIENT_GUIDANCE_ONLY -> "DUCK/NAV"
                    else -> "RELEASED"
                }
                callbacks.onSessionMetadata(audioFocus = label)
                send(
                    channelId = AapConstants.CH_CONTROL,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.CTRL_AUDIO_FOCUS_NOTIFICATION,
                    body = AapFrameCodec.encodeAudioFocusNotification(replyState, unsolicited = false),
                    summary = "AudioFocus($label)",
                )
            }
            AapConstants.CTRL_NAV_FOCUS_REQUEST -> {
                val nav = AapFrameCodec.parseNavFocusRequest(msg.body)
                callbacks.onSessionMetadata(navFocus = nav == AapConstants.NAV_FOCUS_PROJECTED)
                send(
                    channelId = AapConstants.CH_CONTROL,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.CTRL_NAV_FOCUS_NOTIFICATION,
                    body = AapFrameCodec.encodeNavFocusNotification(nav),
                    summary = "NavFocus($nav)",
                )
            }
            AapConstants.CTRL_VOICE_SESSION_NOTIFICATION -> {
                val st = AapFrameCodec.parseVoiceSessionStatus(msg.body)
                callbacks.onSessionMetadata(voiceActive = st == AapConstants.VOICE_SESSION_START)
            }
            AapConstants.CTRL_BYEBYE_REQUEST -> {
                send(
                    channelId = AapConstants.CH_CONTROL,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.CTRL_BYEBYE_RESPONSE,
                    body = AapFrameCodec.encodeByeByeResponse(),
                    summary = "ByeByeResponse",
                )
                transition(AaSessionPhase.DISCONNECTED, "Phone ended projection session")
            }
            AapConstants.CTRL_BYEBYE_RESPONSE -> {
                transition(AaSessionPhase.DISCONNECTED, "Session closed cleanly")
            }
            else -> Unit
        }
    }

    private fun handleChannelControlMessage(msg: AapMessage) {
        when (msg.messageId) {
            AapConstants.CTRL_CHANNEL_OPEN_REQUEST -> {
                openChannels.add(msg.channelId)
                callbacks.onSessionMetadata(activeChannels = openChannels.sorted())
                send(
                    channelId = msg.channelId,
                    isControlMessage = true,
                    encrypted = tlsActive,
                    messageId = AapConstants.CTRL_CHANNEL_OPEN_RESPONSE,
                    body = AapFrameCodec.encodeChannelOpenResponse(AapConstants.STATUS_SUCCESS),
                    summary = "ChannelOpenResponse(${AapConstants.channelName(msg.channelId)})",
                )
            }
            AapConstants.CTRL_CHANNEL_CLOSE_NOTIFICATION -> {
                openChannels.remove(msg.channelId)
                callbacks.onSessionMetadata(activeChannels = openChannels.sorted())
                if (msg.channelId == AapConstants.CH_VIDEO) callbacks.onVideoStreamActive(false)
                if (msg.channelId == AapConstants.CH_MICROPHONE) callbacks.onMicrophoneActive(false)
            }
        }
    }

    private fun handleSensorMessage(msg: AapMessage) {
        if (msg.messageId == AapConstants.SENSOR_REQUEST) {
            val (sensorType, _) = AapFrameCodec.parseSensorRequest(msg.body)
            if (sensorType > 0) requestedSensors.add(sensorType)
            send(
                channelId = AapConstants.CH_SENSOR,
                isControlMessage = false,
                encrypted = tlsActive,
                messageId = AapConstants.SENSOR_RESPONSE,
                body = AapFrameCodec.encodeSensorResponse(AapConstants.STATUS_SUCCESS),
                summary = "SensorResponse(type=$sensorType)",
            )
        }
    }

    private fun handleVideoMessage(msg: AapMessage) {
        when (msg.messageId) {
            AapConstants.MEDIA_SETUP -> {
                send(
                    channelId = AapConstants.CH_VIDEO,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_CONFIG,
                    body = AapFrameCodec.encodeMediaConfig(maxUnacked = 1),
                    summary = "VideoConfig(READY)",
                )
                sendVideoFocus(projected = true)
            }
            AapConstants.MEDIA_START -> {
                val start = AapFrameCodec.parseMediaStart(msg.body)
                videoSessionId.set(start.sessionId)
                callbacks.onVideoStreamActive(true)
            }
            AapConstants.MEDIA_STOP -> {
                callbacks.onVideoStreamActive(false)
            }
            AapConstants.MEDIA_VIDEO_FOCUS_REQUEST -> {
                sendVideoFocus(projected = true)
            }
            AapConstants.MEDIA_CODEC_CONFIG -> {
                callbacks.onVideoCodecConfig(msg.body)
                send(
                    channelId = AapConstants.CH_VIDEO,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_ACK,
                    body = AapFrameCodec.encodeMediaAck(videoSessionId.get(), 1),
                    summary = "VideoAck(CSD)",
                )
            }
            AapConstants.MEDIA_DATA -> {
                val (tsUs, unit) = unwrapTimestampedMedia(msg.body)
                callbacks.onVideoFrame(tsUs, unit)
                send(
                    channelId = AapConstants.CH_VIDEO,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_ACK,
                    body = AapFrameCodec.encodeMediaAck(videoSessionId.get(), 1),
                    summary = "VideoAck(${unit.size}B)",
                )
            }
        }
    }

    private fun handleAudioMessage(msg: AapMessage) {
        when (msg.messageId) {
            AapConstants.MEDIA_SETUP -> {
                send(
                    channelId = msg.channelId,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_CONFIG,
                    body = AapFrameCodec.encodeMediaConfig(maxUnacked = 1),
                    summary = "AudioConfig(READY)",
                )
            }
            AapConstants.MEDIA_START -> {
                val start = AapFrameCodec.parseMediaStart(msg.body)
                audioSessionIds[msg.channelId] = start.sessionId
            }
            AapConstants.MEDIA_CODEC_CONFIG -> {
                send(
                    channelId = msg.channelId,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_ACK,
                    body = AapFrameCodec.encodeMediaAck(audioSessionIds[msg.channelId] ?: 0, 1),
                    summary = "AudioAck(CSD)",
                )
            }
            AapConstants.MEDIA_DATA -> {
                val (tsUs, pcm) = unwrapTimestampedMedia(msg.body)
                callbacks.onAudioPcm(msg.channelId, tsUs, pcm)
                send(
                    channelId = msg.channelId,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_ACK,
                    body = AapFrameCodec.encodeMediaAck(audioSessionIds[msg.channelId] ?: 0, 1),
                    summary = "AudioAck(${pcm.size}B)",
                )
            }
        }
    }

    private fun handleInputMessage(msg: AapMessage) {
        if (msg.messageId == AapConstants.INPUT_KEY_BINDING_REQUEST) {
            send(
                channelId = AapConstants.CH_INPUT,
                isControlMessage = false,
                encrypted = tlsActive,
                messageId = AapConstants.INPUT_KEY_BINDING_RESPONSE,
                body = AapFrameCodec.encodeSensorResponse(AapConstants.STATUS_SUCCESS),
                summary = "KeyBindingResponse(OK)",
            )
        }
    }

    private fun handleMicMessage(msg: AapMessage) {
        when (msg.messageId) {
            AapConstants.MEDIA_SETUP -> {
                send(
                    channelId = AapConstants.CH_MICROPHONE,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_CONFIG,
                    body = AapFrameCodec.encodeMediaConfig(maxUnacked = 1),
                    summary = "MicConfig(READY)",
                )
            }
            AapConstants.MEDIA_MIC_REQUEST -> {
                val open = runCatching {
                    val r = ProtoReader(msg.body)
                    var flag = false
                    while (r.hasMore()) {
                        val t = r.readTag() ?: break
                        if (t.first == 1) flag = r.readBool() else r.skipField(t.second)
                    }
                    flag
                }.getOrDefault(false)
                callbacks.onMicrophoneActive(open)
                send(
                    channelId = AapConstants.CH_MICROPHONE,
                    isControlMessage = false,
                    encrypted = tlsActive,
                    messageId = AapConstants.MEDIA_MIC_RESPONSE,
                    body = AapFrameCodec.encodeMicResponse(AapConstants.STATUS_SUCCESS, 0),
                    summary = "MicResponse(open=$open)",
                )
            }
        }
    }

    private fun fail(reason: String) {
        callbacks.onSessionMetadata(lastError = reason)
        transition(AaSessionPhase.ERROR, reason)
    }

    private fun transition(newPhase: AaSessionPhase, status: String) {
        phase = newPhase
        callbacks.onPhaseChanged(newPhase, status)
    }

    private fun send(
        channelId: Int,
        isControlMessage: Boolean,
        encrypted: Boolean,
        messageId: Int,
        body: ByteArray,
        summary: String,
    ) {
        callbacks.onLogFrame(
            AaFrameLogEntry(
                timestampMs = clockMs(),
                direction = "TX",
                channelId = channelId,
                channelName = AapConstants.channelName(channelId),
                encrypted = encrypted,
                frameType = if (body.size + 2 > AapConstants.MAX_FRAME_PAYLOAD_BYTES) "SPLIT" else "BULK",
                messageId = messageId,
                summary = summary,
                byteCount = body.size + 2,
            ),
        )
        callbacks.sendMessage(channelId, isControlMessage, encrypted, messageId, body)
    }

    private fun logRx(msg: AapMessage, summary: String) {
        callbacks.onLogFrame(
            AaFrameLogEntry(
                timestampMs = clockMs(),
                direction = "RX",
                channelId = msg.channelId,
                channelName = AapConstants.channelName(msg.channelId),
                encrypted = msg.encrypted,
                frameType = if (msg.isControlMessage) "CTRL" else "SPEC",
                messageId = msg.messageId,
                summary = summary,
                byteCount = msg.body.size + 2,
            ),
        )
    }

    private fun summarizeIncoming(msg: AapMessage): String = when {
        msg.channelId == AapConstants.CH_CONTROL -> when (msg.messageId) {
            AapConstants.CTRL_VERSION_RESPONSE -> "VersionResponse"
            AapConstants.CTRL_ENCAPSULATED_SSL -> "TLS Chunk (${msg.body.size}B)"
            AapConstants.CTRL_SERVICE_DISCOVERY_REQUEST -> "ServiceDiscoveryRequest"
            AapConstants.CTRL_PING_REQUEST -> "PingRequest"
            AapConstants.CTRL_PING_RESPONSE -> "PingResponse"
            AapConstants.CTRL_AUDIO_FOCUS_REQUEST -> "AudioFocusRequest"
            AapConstants.CTRL_NAV_FOCUS_REQUEST -> "NavFocusRequest"
            AapConstants.CTRL_VOICE_SESSION_NOTIFICATION -> "VoiceSessionNotification"
            AapConstants.CTRL_BYEBYE_REQUEST -> "ByeByeRequest"
            AapConstants.CTRL_BYEBYE_RESPONSE -> "ByeByeResponse"
            else -> "CtrlMsg#${msg.messageId}"
        }
        msg.isControlMessage && msg.messageId == AapConstants.CTRL_CHANNEL_OPEN_REQUEST ->
            "ChannelOpenRequest(${AapConstants.channelName(msg.channelId)})"
        msg.channelId == AapConstants.CH_SENSOR && msg.messageId == AapConstants.SENSOR_REQUEST ->
            "SensorRequest"
        msg.messageId == AapConstants.MEDIA_SETUP -> "MediaSetup"
        msg.messageId == AapConstants.MEDIA_START -> "MediaStart"
        msg.messageId == AapConstants.MEDIA_STOP -> "MediaStop"
        msg.messageId == AapConstants.MEDIA_CODEC_CONFIG -> "CodecConfig (${msg.body.size}B)"
        msg.messageId == AapConstants.MEDIA_DATA -> "MediaData (${msg.body.size}B)"
        msg.messageId == AapConstants.MEDIA_MIC_REQUEST -> "MicRequest"
        msg.messageId == AapConstants.INPUT_KEY_BINDING_REQUEST -> "KeyBindingRequest"
        else -> "Msg#${msg.messageId} (${msg.body.size}B)"
    }

    companion object {
        val AUDIO_CHANNELS: Set<Int> = setOf(
            AapConstants.CH_MEDIA_AUDIO,
            AapConstants.CH_GUIDANCE_AUDIO,
            AapConstants.CH_SYSTEM_AUDIO,
            AapConstants.CH_TELEPHONY_AUDIO,
        )

        fun unwrapTimestampedMedia(body: ByteArray): Pair<Long, ByteArray> {
            if (body.size <= 8) return 0L to body
            val ts = ByteBuffer.wrap(body, 0, 8).order(ByteOrder.BIG_ENDIAN).long
            return ts to body.copyOfRange(8, body.size)
        }

        /** Evaluates Crankshaft-style Day/Night state from config, time, light sensor, and headlights. */
        fun evaluateNightMode(
            mode: AaDayNightMode,
            hourOfDay: Int,
            minuteOfHour: Int,
            ambientLux: Float? = null,
            headlightsOn: Boolean? = null,
        ): Boolean = when (mode) {
            AaDayNightMode.DAY -> false
            AaDayNightMode.NIGHT -> true
            AaDayNightMode.AUTO_TIME -> {
                val mins = (hourOfDay.coerceIn(0, 23) * 60) + minuteOfHour.coerceIn(0, 59)
                mins >= 18 * 60 + 30 || mins < 6 * 60
            }
            AaDayNightMode.AUTO_LIGHT -> {
                if (headlightsOn == true) true
                else if (ambientLux != null) ambientLux < 40f
                else {
                    val mins = (hourOfDay.coerceIn(0, 23) * 60) + minuteOfHour.coerceIn(0, 59)
                    mins >= 18 * 60 + 30 || mins < 6 * 60
                }
            }
        }

        /** Scales surface touch coordinates into negotiated Android Auto video coordinates. */
        fun scaleTouchToVideo(
            viewX: Float,
            viewY: Float,
            viewWidth: Int,
            viewHeight: Int,
            videoWidth: Int,
            videoHeight: Int,
        ): Pair<Int, Int> {
            if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) {
                return 0 to 0
            }
            val nx = (viewX / viewWidth.toFloat()).coerceIn(0f, 1f)
            val ny = (viewY / viewHeight.toFloat()).coerceIn(0f, 1f)
            return (nx * (videoWidth - 1)).roundToInt() to (ny * (videoHeight - 1)).roundToInt()
        }
    }
}
