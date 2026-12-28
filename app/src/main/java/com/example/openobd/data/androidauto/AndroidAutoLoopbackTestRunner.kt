package com.example.openobd.data.androidauto

import com.example.openobd.domain.androidauto.AaFrameLogEntry
import com.example.openobd.domain.androidauto.AaLoopbackReport
import com.example.openobd.domain.androidauto.AaLoopbackStep
import com.example.openobd.domain.androidauto.AaSensorSnapshot
import com.example.openobd.domain.androidauto.AaSessionPhase
import com.example.openobd.domain.androidauto.AapConstants
import com.example.openobd.domain.androidauto.AapFrameCodec
import com.example.openobd.domain.androidauto.AapFrameDefragmenter
import com.example.openobd.domain.androidauto.AapMessage
import com.example.openobd.domain.androidauto.AapSessionCallbacks
import com.example.openobd.domain.androidauto.AapSessionEngine
import com.example.openobd.domain.androidauto.AndroidAutoConfig
import com.example.openobd.domain.androidauto.ProtoWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Built-in local TCP (`127.0.0.1`) + TLSv1.2 + AAP protocol loopback self-test.
 * Honestly marked as `TEST` — exercises the real wire codec, `SSLEngine` wrapper,
 * `TcpAapTransport`, and `AapSessionEngine` without pretending to be a real phone.
 */
object AndroidAutoLoopbackTestRunner {

    suspend fun run(
        config: AndroidAutoConfig,
        snapshot: AaSensorSnapshot,
        onLogEntry: (AaFrameLogEntry) -> Unit = {},
    ): AaLoopbackReport = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        val steps = mutableListOf<AaLoopbackStep>()
        val clientMat = AndroidAutoTlsContext.createSelfSignedMaterial("OpenOBD-Loopback-HU")
        val serverMat = AndroidAutoTlsContext.createSelfSignedMaterial("OpenOBD-Loopback-Phone")
        val serverSsl = AapSslEngineWrapper(serverMat.sslContext.createSSLEngine(), useClientMode = false)
        val clientSsl = AapSslEngineWrapper(clientMat.sslContext.createSSLEngine(), useClientMode = true)

        val peerError = AtomicReference<String?>(null)
        val sdResponseOk = AtomicBoolean(false)
        val channelsOpened = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
        val sensorBatchReceived = AtomicBoolean(false)
        val touchReceived = AtomicBoolean(false)
        val byeReceived = AtomicBoolean(false)
        val pongLatch = CountDownLatch(1)
        val doneLatch = CountDownLatch(1)
        val serverReady = CountDownLatch(1)
        var boundPort = 0

        val ss = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        boundPort = ss.localPort

        val peerThread = Thread({
            try {
                serverReady.countDown()
                ss.soTimeout = 6000
                val sock = ss.accept()
                val peerTransport = TcpAapTransport(
                    sock,
                    com.example.openobd.domain.androidauto.AaTransportMode.LOOPBACK_TEST,
                    "TEST Peer",
                )
                val defrag = AapFrameDefragmenter()

                fun peerSend(ch: Int, ctrl: Boolean, enc: Boolean, msgId: Int, body: ByteArray) {
                    val plain = AapFrameCodec.prependMessageId(msgId, body)
                    val out = if (enc) serverSsl.encrypt(plain) else plain
                    AapFrameCodec.buildRawFrames(ch, ctrl, enc, out).forEach(peerTransport::writeFrame)
                }

                peerTransport.use {
                    while (!byeReceived.get()) {
                        val raw = peerTransport.readFrame() ?: break
                        val dec = if (raw.header.encrypted) serverSsl.decrypt(raw.payload) else raw.payload
                        val assembled = defrag.feed(raw.header, dec, raw.totalLength) ?: continue
                        val (msgId, body) = AapFrameCodec.extractMessageId(assembled)
                        when {
                            raw.header.channelId == AapConstants.CH_CONTROL && msgId == AapConstants.CTRL_VERSION_REQUEST -> {
                                peerSend(
                                    AapConstants.CH_CONTROL, false, false,
                                    AapConstants.CTRL_VERSION_RESPONSE,
                                    AapFrameCodec.encodeVersionResponse(1, 7, AapConstants.STATUS_SUCCESS),
                                )
                            }
                            raw.header.channelId == AapConstants.CH_CONTROL && msgId == AapConstants.CTRL_ENCAPSULATED_SSL -> {
                                val (chunks, _) = serverSsl.advanceHandshake(body)
                                chunks.forEach { c ->
                                    peerSend(AapConstants.CH_CONTROL, false, false, AapConstants.CTRL_ENCAPSULATED_SSL, c)
                                }
                            }
                            raw.header.channelId == AapConstants.CH_CONTROL && msgId == AapConstants.CTRL_AUTH_COMPLETE -> {
                                val req = ProtoWriter().apply {
                                    writeString(4, "OpenOBD Loopback TEST")
                                    writeString(5, "Mock Phone (TEST)")
                                }.toByteArray()
                                peerSend(AapConstants.CH_CONTROL, false, true, AapConstants.CTRL_SERVICE_DISCOVERY_REQUEST, req)
                            }
                            raw.header.channelId == AapConstants.CH_CONTROL && msgId == AapConstants.CTRL_SERVICE_DISCOVERY_RESPONSE -> {
                                sdResponseOk.set(body.size > 40)
                                val chans = listOf(AapConstants.CH_SENSOR, AapConstants.CH_VIDEO, AapConstants.CH_MEDIA_AUDIO, AapConstants.CH_INPUT)
                                chans.forEach { ch ->
                                    val openReq = ProtoWriter().apply {
                                        writeSInt32(1, 0)
                                        writeInt32(2, ch)
                                    }.toByteArray()
                                    peerSend(ch, true, true, AapConstants.CTRL_CHANNEL_OPEN_REQUEST, openReq)
                                }
                            }
                            raw.header.isControlMessage && msgId == AapConstants.CTRL_CHANNEL_OPEN_RESPONSE -> {
                                channelsOpened.add(raw.header.channelId)
                            }
                            raw.header.channelId == AapConstants.CH_CONTROL && msgId == AapConstants.CTRL_PING_REQUEST -> {
                                val ts = AapFrameCodec.parsePingTimestamp(body)
                                peerSend(AapConstants.CH_CONTROL, false, false, AapConstants.CTRL_PING_RESPONSE, AapFrameCodec.encodePingResponse(ts))
                            }
                            raw.header.channelId == AapConstants.CH_SENSOR && msgId == AapConstants.SENSOR_BATCH -> {
                                sensorBatchReceived.set(body.isNotEmpty())
                            }
                            raw.header.channelId == AapConstants.CH_INPUT && msgId == AapConstants.INPUT_REPORT -> {
                                touchReceived.set(body.isNotEmpty())
                            }
                            raw.header.channelId == AapConstants.CH_CONTROL && msgId == AapConstants.CTRL_BYEBYE_REQUEST -> {
                                byeReceived.set(true)
                                peerSend(AapConstants.CH_CONTROL, false, true, AapConstants.CTRL_BYEBYE_RESPONSE, AapFrameCodec.encodeByeByeResponse())
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                peerError.set(t.message ?: t::class.java.simpleName)
            } finally {
                serverSsl.close()
                runCatching { ss.close() }
                doneLatch.countDown()
            }
        }, "OpenOBD-AA-LoopbackPeer").apply { isDaemon = true; start() }

        serverReady.await(2, TimeUnit.SECONDS)
        val clientTransport = runCatching { TcpAapTransport.connectClient("127.0.0.1", boundPort, 3000) }
            .getOrElse { err ->
                clientSsl.close()
                return@withContext AaLoopbackReport(
                    passed = false,
                    elapsedMs = System.currentTimeMillis() - t0,
                    steps = listOf(AaLoopbackStep("TCP Loopback Connect", false, err.message ?: "connect failed")),
                    summary = "TEST FAILED: Could not open local TCP loopback",
                )
            }

        steps.add(AaLoopbackStep("1. Local TCP Connect", true, "127.0.0.1:$boundPort"))

        val versionOk = AtomicBoolean(false)
        val tlsOk = AtomicBoolean(false)
        val activeChannelsRef = AtomicReference<List<Int>>(emptyList())
        val rttRef = AtomicReference<Long?>(null)
        val defrag = AapFrameDefragmenter()

        lateinit var engine: AapSessionEngine
        val callbacks = object : AapSessionCallbacks {
            override fun sendMessage(channelId: Int, isControlMessage: Boolean, encrypted: Boolean, messageId: Int, body: ByteArray) {
                val plain = AapFrameCodec.prependMessageId(messageId, body)
                val out = if (encrypted) clientSsl.encrypt(plain) else plain
                AapFrameCodec.buildRawFrames(channelId, isControlMessage, encrypted, out).forEach(clientTransport::writeFrame)
            }

            override fun onStartTlsHandshake() {
                clientSsl.startHandshake().forEach { c ->
                    sendMessage(AapConstants.CH_CONTROL, false, false, AapConstants.CTRL_ENCAPSULATED_SSL, c)
                }
            }

            override fun onTlsHandshakeChunk(data: ByteArray) {
                val (outChunks, finished) = clientSsl.advanceHandshake(data)
                outChunks.forEach { c ->
                    sendMessage(AapConstants.CH_CONTROL, false, false, AapConstants.CTRL_ENCAPSULATED_SSL, c)
                }
                if (finished && tlsOk.compareAndSet(false, true)) {
                    engine.markTlsReady()
                }
            }

            override fun onVideoCodecConfig(data: ByteArray) = Unit
            override fun onVideoFrame(timestampUs: Long, data: ByteArray) = Unit
            override fun onAudioPcm(channelId: Int, timestampUs: Long, data: ByteArray) = Unit
            override fun onVideoStreamActive(active: Boolean) = Unit
            override fun onMicrophoneActive(active: Boolean) = Unit
            override fun onPhaseChanged(phase: AaSessionPhase, statusText: String) = Unit
            override fun onSessionMetadata(
                protocolMajor: Int?,
                protocolMinor: Int?,
                phoneName: String?,
                phoneInfo: String?,
                audioFocus: String?,
                navFocus: Boolean?,
                voiceActive: Boolean?,
                activeChannels: List<Int>?,
                lastError: String?,
                pingLatencyMs: Long?,
            ) {
                if (protocolMajor == 1 && protocolMinor == 7) versionOk.set(true)
                if (activeChannels != null) activeChannelsRef.set(activeChannels)
                if (pingLatencyMs != null) {
                    rttRef.set(pingLatencyMs)
                    pongLatch.countDown()
                }
            }

            override fun onLogFrame(entry: AaFrameLogEntry) = onLogEntry(entry)
        }
        engine = AapSessionEngine(configProvider = { config }, callbacks = callbacks)

        val readerThread = Thread({
            try {
                while (true) {
                    val raw = clientTransport.readFrame() ?: break
                    val dec = if (raw.header.encrypted) clientSsl.decrypt(raw.payload) else raw.payload
                    val assembled = defrag.feed(raw.header, dec, raw.totalLength) ?: continue
                    val (msgId, body) = AapFrameCodec.extractMessageId(assembled)
                    engine.handleIncomingMessage(
                        AapMessage(raw.header.channelId, raw.header.isControlMessage, raw.header.encrypted, msgId, body),
                    )
                }
            } catch (_: Throwable) {
            }
        }, "OpenOBD-AA-LoopbackClient").apply { isDaemon = true; start() }

        try {
            engine.beginSession()
            val waitStart = System.currentTimeMillis()
            while (activeChannelsRef.get().size < 4 && System.currentTimeMillis() - waitStart < 4500L) {
                Thread.sleep(25)
            }
            engine.sendPing()
            pongLatch.await(2, TimeUnit.SECONDS)
            val testSnap = snapshot.copy(
                speedKmh = snapshot.speedKmh ?: 62.0,
                rpm = snapshot.rpm ?: 2150.0,
                fuelLevelPct = snapshot.fuelLevelPct ?: 68.0,
            )
            engine.sendSensorBatch(testSnap)
            engine.sendTouchEvent(
                pointers = listOf(AapFrameCodec.TouchPointer(x = 640, y = 360, pointerId = 0)),
                actionIndex = 0,
                action = AapConstants.ACTION_DOWN,
            )
            Thread.sleep(100)
            engine.sendByeBye()
            doneLatch.await(2, TimeUnit.SECONDS)
        } finally {
            clientTransport.close()
            clientSsl.close()
            readerThread.join(500)
            peerThread.join(500)
        }

        steps.add(AaLoopbackStep("2. Version Negotiation v1.7", versionOk.get(), if (versionOk.get()) "AAP 1.7 STATUS_SUCCESS" else "No matching version response"))
        steps.add(AaLoopbackStep("3. TLSv1.2 Encapsulated Handshake", tlsOk.get(), if (tlsOk.get()) "SSLEngine encrypted channel active" else (peerError.get() ?: "cli=[${clientSsl.lastDiag}] srv=[${serverSsl.lastDiag}]")))
        steps.add(AaLoopbackStep("4. Encrypted ServiceDiscovery", sdResponseOk.get(), "${config.resolution.label}, ${config.frameRate.label}, ${config.driverPosition.shortLabel}"))
        steps.add(AaLoopbackStep("5. Channel Open (4/4)", channelsOpened.size >= 4, "Opened: ${channelsOpened.sorted().joinToString { AapConstants.channelName(it) }}"))
        steps.add(AaLoopbackStep("6. Ping / Pong Keepalive", rttRef.get() != null, rttRef.get()?.let { "RTT ${it} ms" } ?: "Timeout"))
        steps.add(AaLoopbackStep("7. SensorBatch + Touch + ByeBye", sensorBatchReceived.get() && touchReceived.get() && byeReceived.get(), "Sensor=${sensorBatchReceived.get()} Touch=${touchReceived.get()} Bye=${byeReceived.get()}"))

        val allPass = steps.all { it.passed } && peerError.get() == null
        val elapsed = System.currentTimeMillis() - t0
        AaLoopbackReport(
            passed = allPass,
            elapsedMs = elapsed,
            steps = steps,
            summary = if (allPass) {
                "TEST PASS (7/7 stages in ${elapsed} ms) — AAP wire + TLSv1.2 + Sensor/Touch verified locally"
            } else {
                "TEST FAIL (${steps.count { it.passed }}/7 stages) — ${peerError.get() ?: "see step details"}"
            },
        )
    }
}
