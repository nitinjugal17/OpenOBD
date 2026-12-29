package com.example.openobd.data.androidauto

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.view.Surface
import com.example.openobd.domain.androidauto.AaDayNightMode
import com.example.openobd.domain.androidauto.AaFrameLogEntry
import com.example.openobd.domain.androidauto.AaHeadUnitState
import com.example.openobd.domain.androidauto.AaSensorSnapshot
import com.example.openobd.domain.androidauto.AaSessionPhase
import com.example.openobd.domain.androidauto.AaSessionStats
import com.example.openobd.domain.androidauto.AaTransportMode
import com.example.openobd.domain.androidauto.AapConstants
import com.example.openobd.domain.androidauto.AapFrameCodec
import com.example.openobd.domain.androidauto.AapFrameDefragmenter
import com.example.openobd.domain.androidauto.AapMessage
import com.example.openobd.domain.androidauto.AapSessionCallbacks
import com.example.openobd.domain.androidauto.AapSessionEngine
import com.example.openobd.domain.androidauto.AndroidAutoConfig
import com.example.openobd.domain.androidauto.AoapProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Calendar
import java.util.Locale

/**
 * Orchestrates Crankshaft-inspired Android Auto Head Unit functionality:
 * - Wired USB Host AOAP (`0x18D1:0x2D00..0x2D05`)
 * - Wireless TCP `:5277` (Client & Server modes)
 * - Bluetooth RFCOMM bootstrap listener (`4de17a00-52cb-11e6-bdf4-0800200c9a66`)
 * - TLSv1.2 `SSLEngine` (self-signed RSA-2048 or user-imported PKCS#12)
 * - Hardware H.264 `MediaCodec` video + PCM `AudioTrack` + optional `AudioRecord` mic
 * - Live OpenOBD -> AAP `SensorBatch` bridge + Day/Night auto-switch
 * - Honest on-device TCP+TLS+AAP Loopback Self-Test
 */
class AndroidAutoController(
    context: Context,
    private val configProvider: () -> AndroidAutoConfig,
) : SensorEventListener {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val usbManager = appContext.getSystemService(UsbManager::class.java)
    private val sensorManager = appContext.getSystemService(SensorManager::class.java)
    private val lightSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val _state = MutableStateFlow(AaHeadUnitState())
    val state: StateFlow<AaHeadUnitState> = _state.asStateFlow()

    @Volatile private var tlsMaterial: AaTlsMaterial? = null
    @Volatile private var activeTransport: AapByteTransport? = null
    @Volatile private var activeSsl: AapSslEngineWrapper? = null
    @Volatile private var activeEngine: AapSessionEngine? = null
    private var readerJob: Job? = null
    private var tickerJob: Job? = null
    private var tcpServerJob: Job? = null
    private var tcpServer: TcpAapServer? = null
    private var btRfcommJob: Job? = null
    private var btRfcommServer: BluetoothAaRfcommServer? = null
    @Volatile private var nightOverride: Boolean? = null
    @Volatile private var latestAmbientLux: Float? = null
    @Volatile private var latestSensorSnapshot: AaSensorSnapshot = AaSensorSnapshot()
    private val customCertFile = File(appContext.filesDir, "android_auto/custom_hu.p12")

    private val mediaPipeline = AndroidAutoMediaPipeline(
        context = appContext,
        onVideoFrameDecoded = {
            _state.update { s ->
                s.copy(stats = s.stats.copy(videoFramesDecoded = s.stats.videoFramesDecoded + 1L))
            }
        },
        onAudioChunkPlayed = {
            _state.update { s ->
                s.copy(stats = s.stats.copy(audioChunksPlayed = s.stats.audioChunksPlayed + 1L))
            }
        },
        onMicPcmChunk = { pcm ->
            activeEngine?.sendMicrophoneData(pcm)
        },
    )

    private val usbPermReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_USB_PERMISSION) return
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            if (granted) {
                refreshUsbPhones()
                startUsbAoap()
            } else {
                _state.update { it.copy(statusText = "USB permission denied — tap Allow when connecting phone") }
            }
        }
    }

    init {
        registerReceiverSafe()
        registerLightSensor()
        refreshUsbPhones()
        updateDayNightState()
        scope.launch {
            initTlsMaterial()
        }
    }

    private fun registerReceiverSafe() {
        runCatching {
            val filter = IntentFilter(ACTION_USB_PERMISSION)
            androidx.core.content.ContextCompat.registerReceiver(
                appContext,
                usbPermReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    private fun registerLightSensor() {
        lightSensor?.let { sensor ->
            runCatching { sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL) }
        }
    }

    private fun initTlsMaterial() {
        val loaded = if (customCertFile.exists()) {
            runCatching { AndroidAutoTlsContext.loadCustomPkcs12(customCertFile, "") }.getOrNull()
        } else {
            null
        }
        val mat = loaded ?: runCatching { AndroidAutoTlsContext.createSelfSignedMaterial() }.getOrNull()
        tlsMaterial = mat
        _state.update {
            it.copy(
                certSummary = mat?.summary ?: "TLS init failed — self-test will retry",
                certIsCustom = mat?.isCustom == true,
            )
        }
    }

    fun attachVideoSurface(surface: Surface, width: Int, height: Int) {
        val cfg = configProvider()
        mediaPipeline.attachSurface(surface, cfg.resolution.width, cfg.resolution.height)
    }

    fun detachVideoSurface() {
        mediaPipeline.detachSurface()
    }

    fun refreshUsbPhones(): List<String> {
        val mgr = usbManager ?: return emptyList()
        val names = UsbAoapTransport.listPhoneCandidates(mgr).map { dev ->
            val label = runCatching { dev.productName }.getOrNull().orEmpty()
                .ifBlank { runCatching { dev.manufacturerName }.getOrNull().orEmpty() }
                .ifBlank { "USB Phone" }
            val modeTag = if (AoapProtocol.isAoapDevice(dev.vendorId, dev.productId)) " [AOAP]" else ""
            String.format(Locale.US, "%s (%04X:%04X)%s", label, dev.vendorId, dev.productId, modeTag)
        }
        _state.update { it.copy(attachedUsbPhones = names) }
        return names
    }

    fun onUsbDeviceAttached(deviceName: String?) {
        refreshUsbPhones()
        val cfg = configProvider()
        if (cfg.autoLaunchOnUsb) {
            _state.update { it.copy(statusText = "Phone attached (${deviceName ?: "USB"}) — starting AOAP…") }
            startUsbAoap()
        }
    }

    fun startUsbAoap() {
        val mgr = usbManager ?: run {
            _state.update { it.copy(phase = AaSessionPhase.ERROR, statusText = "USB Host manager unavailable on this device") }
            return
        }
        val candidates = UsbAoapTransport.listPhoneCandidates(mgr)
        val target = candidates.firstOrNull { AoapProtocol.isAoapDevice(it.vendorId, it.productId) }
            ?: candidates.firstOrNull()
        if (target == null) {
            refreshUsbPhones()
            _state.update {
                it.copy(
                    phase = AaSessionPhase.DISCONNECTED,
                    transportMode = AaTransportMode.IDLE,
                    statusText = "No Android phone detected over USB OTG. Plug in phone with data cable.",
                )
            }
            return
        }
        if (!mgr.hasPermission(target)) {
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val permIntent = Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName)
            val pi = PendingIntent.getBroadcast(appContext, target.deviceId, permIntent, piFlags)
            mgr.requestPermission(target, pi)
            _state.update { it.copy(statusText = "Requesting USB permission for ${target.productName ?: target.deviceName}…") }
            return
        }

        disconnect()
        _state.update {
            it.copy(
                phase = AaSessionPhase.CONNECTING,
                transportMode = AaTransportMode.USB_AOAP,
                statusText = "Negotiating AOAP USB Host handshake…",
                stats = AaSessionStats(),
            )
        }
        readerJob = scope.launch {
            val res = UsbAoapTransport.openOrSwitchToAoap(mgr, target) { msg ->
                _state.update { it.copy(statusText = msg) }
            }
            res.fold(
                onSuccess = { transport -> runSession(transport) },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            phase = AaSessionPhase.ERROR,
                            statusText = err.message ?: "USB AOAP failed",
                            stats = it.stats.copy(lastError = err.message),
                        )
                    }
                },
            )
        }
    }

    fun connectWirelessClient(host: String, port: Int) {
        val cleanHost = host.trim().ifBlank { "127.0.0.1" }
        val cleanPort = port.takeIf { it in 1..65535 } ?: AndroidAutoConfig.DEFAULT_AAP_PORT
        disconnect()
        _state.update {
            it.copy(
                phase = AaSessionPhase.CONNECTING,
                transportMode = AaTransportMode.WIRELESS_CLIENT,
                statusText = "Connecting to $cleanHost:$cleanPort (phone AA Head Unit Server)…",
                stats = AaSessionStats(),
            )
        }
        readerJob = scope.launch {
            try {
                val transport = TcpAapTransport.connectClient(cleanHost, cleanPort, 8_000)
                runSession(transport)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        phase = AaSessionPhase.ERROR,
                        statusText = "TCP connect failed: ${t.message ?: t::class.java.simpleName}",
                        stats = it.stats.copy(lastError = t.message),
                    )
                }
            }
        }
    }

    fun toggleWirelessServer(port: Int = configProvider().wirelessPort) {
        if (tcpServerJob?.isActive == true) {
            stopWirelessServer()
            return
        }
        tcpServerJob = scope.launch {
            try {
                val server = TcpAapServer(port)
                tcpServer = server
                val bound = server.start()
                val ip = localIpv4Address() ?: "0.0.0.0"
                _state.update {
                    it.copy(
                        tcpServerListening = true,
                        phase = AaSessionPhase.WAITING,
                        transportMode = AaTransportMode.WIRELESS_SERVER,
                        statusText = "Listening on $ip:$bound for Wireless Android Auto",
                    )
                }
                while (isActive) {
                    val client = server.acceptNext() ?: break
                    runSession(client)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        tcpServerListening = false,
                        statusText = "TCP server stopped: ${t.message ?: "closed"}",
                    )
                }
            } finally {
                stopWirelessServer()
            }
        }
    }

    private fun stopWirelessServer() {
        runCatching { tcpServer?.close() }
        tcpServer = null
        tcpServerJob?.cancel()
        tcpServerJob = null
        _state.update { it.copy(tcpServerListening = false) }
    }

    fun toggleBtRfcommServer() {
        if (btRfcommJob?.isActive == true) {
            stopBtRfcommServer()
            return
        }
        val cfg = configProvider()
        val ip = localIpv4Address() ?: cfg.wirelessHost
        val server = BluetoothAaRfcommServer(appContext)
        btRfcommServer = server
        btRfcommJob = scope.launch {
            _state.update { it.copy(btRfcommListening = true, btRfcommStatus = "Starting BT RFCOMM…") }
            try {
                server.startAndServeOne(
                    advertisedIp = ip,
                    tcpPort = cfg.wirelessPort,
                    hotspotSsid = cfg.wifiHotspotSsid,
                    hotspotPassword = cfg.wifiHotspotPassword,
                    onStatus = { msg -> _state.update { it.copy(btRfcommStatus = msg) } },
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _state.update { it.copy(btRfcommStatus = "RFCOMM ended: ${t.message ?: t::class.java.simpleName}") }
            } finally {
                runCatching { server.close() }
                btRfcommServer = null
                _state.update { it.copy(btRfcommListening = false) }
            }
        }
    }

    private fun stopBtRfcommServer() {
        runCatching { btRfcommServer?.close() }
        btRfcommServer = null
        btRfcommJob?.cancel()
        btRfcommJob = null
        _state.update { it.copy(btRfcommListening = false, btRfcommStatus = "Stopped") }
    }

    fun runLoopbackSelfTest() {
        if (_state.value.loopbackRunning) return
        _state.update {
            it.copy(
                loopbackRunning = true,
                statusText = "Running TEST loopback (TCP + TLSv1.2 + AAP v1.7)…",
            )
        }
        scope.launch {
            val report = try {
                AndroidAutoLoopbackTestRunner.run(
                    config = configProvider(),
                    snapshot = latestSensorSnapshot.copy(nightMode = _state.value.isNightActive),
                    onLogEntry = ::appendFrameLog,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                com.example.openobd.domain.androidauto.AaLoopbackReport(
                    passed = false,
                    elapsedMs = 0L,
                    steps = emptyList(),
                    summary = "TEST FAIL: ${t.message ?: t::class.java.simpleName}",
                )
            }
            _state.update {
                it.copy(
                    loopbackRunning = false,
                    loopbackReport = report,
                    statusText = report.summary,
                    stats = it.stats.copy(isTestMode = true),
                )
            }
        }
    }

    private suspend fun runSession(transport: AapByteTransport) = withContext(Dispatchers.IO) {
        val mat = tlsMaterial ?: AndroidAutoTlsContext.createSelfSignedMaterial().also { tlsMaterial = it }
        val ssl = AapSslEngineWrapper(mat.sslContext.createSSLEngine(), useClientMode = true)
        val defrag = AapFrameDefragmenter()
        activeTransport = transport
        activeSsl = ssl

        lateinit var engine: AapSessionEngine
        val callbacks = object : AapSessionCallbacks {
            override fun sendMessage(channelId: Int, isControlMessage: Boolean, encrypted: Boolean, messageId: Int, body: ByteArray) {
                val plain = AapFrameCodec.prependMessageId(messageId, body)
                val outBytes = if (encrypted) ssl.encrypt(plain) else plain
                val frames = AapFrameCodec.buildRawFrames(channelId, isControlMessage, encrypted, outBytes)
                var txBytes = 0L
                for (f in frames) {
                    transport.writeFrame(f)
                    txBytes += f.payload.size + 4L
                }
                _state.update { s ->
                    s.copy(
                        stats = s.stats.copy(
                            framesTx = s.stats.framesTx + frames.size,
                            bytesTx = s.stats.bytesTx + txBytes,
                        ),
                    )
                }
            }

            override fun onStartTlsHandshake() {
                ssl.startHandshake().forEach { chunk ->
                    sendMessage(AapConstants.CH_CONTROL, false, false, AapConstants.CTRL_ENCAPSULATED_SSL, chunk)
                }
            }

            override fun onTlsHandshakeChunk(data: ByteArray) {
                val (outbound, finished) = ssl.advanceHandshake(data)
                outbound.forEach { chunk ->
                    sendMessage(AapConstants.CH_CONTROL, false, false, AapConstants.CTRL_ENCAPSULATED_SSL, chunk)
                }
                if (finished) {
                    engine.markTlsReady()
                }
            }

            override fun onVideoCodecConfig(data: ByteArray) {
                _state.update { it.copy(videoStreamConfigured = true) }
                mediaPipeline.onVideoCodecConfig(data)
            }

            override fun onVideoFrame(timestampUs: Long, data: ByteArray) {
                mediaPipeline.onVideoFrame(timestampUs, data)
            }

            override fun onAudioPcm(channelId: Int, timestampUs: Long, data: ByteArray) {
                mediaPipeline.playAudioPcm(channelId, data)
            }

            override fun onVideoStreamActive(active: Boolean) {
                _state.update { it.copy(videoStreamConfigured = active) }
                if (!active) mediaPipeline.stopVideo()
            }

            override fun onMicrophoneActive(active: Boolean) {
                mediaPipeline.setMicrophoneActive(active && configProvider().micEnabled)
            }

            override fun onPhaseChanged(phase: AaSessionPhase, statusText: String) {
                val cfg = configProvider()
                _state.update {
                    it.copy(
                        phase = phase,
                        statusText = statusText,
                        negotiatedWidth = cfg.resolution.width,
                        negotiatedHeight = cfg.resolution.height,
                    )
                }
            }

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
                _state.update { s ->
                    s.copy(
                        stats = s.stats.copy(
                            protocolMajor = protocolMajor ?: s.stats.protocolMajor,
                            protocolMinor = protocolMinor ?: s.stats.protocolMinor,
                            phoneName = phoneName ?: s.stats.phoneName,
                            phoneInfo = phoneInfo ?: s.stats.phoneInfo,
                            activeChannels = activeChannels ?: s.stats.activeChannels,
                            lastError = lastError ?: s.stats.lastError,
                            pingLatencyMs = pingLatencyMs ?: s.stats.pingLatencyMs,
                            isTestMode = false,
                        ),
                        audioFocusState = audioFocus ?: s.audioFocusState,
                        navFocusActive = navFocus ?: s.navFocusActive,
                        voiceSessionActive = voiceActive ?: s.voiceSessionActive,
                    )
                }
            }

            override fun onLogFrame(entry: AaFrameLogEntry) = appendFrameLog(entry)
        }

        engine = AapSessionEngine(configProvider = configProvider, callbacks = callbacks)
        activeEngine = engine

        _state.update {
            it.copy(
                transportMode = transport.mode,
                statusText = "Connected via ${transport.description}",
            )
        }

        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(2_000L)
                if (engine.phase == AaSessionPhase.PROJECTION_ACTIVE) {
                    runCatching { engine.sendPing() }
                    runCatching {
                        engine.sendSensorBatch(latestSensorSnapshot.copy(nightMode = _state.value.isNightActive))
                    }
                }
            }
        }

        try {
            engine.beginSession()
            while (isActive) {
                val raw = transport.readFrame() ?: break
                val dec = if (raw.header.encrypted) ssl.decrypt(raw.payload) else raw.payload
                _state.update { s ->
                    s.copy(
                        stats = s.stats.copy(
                            framesRx = s.stats.framesRx + 1L,
                            bytesRx = s.stats.bytesRx + raw.payload.size + 4L,
                        ),
                    )
                }
                val assembled = defrag.feed(raw.header, dec, raw.totalLength) ?: continue
                if (assembled.size >= 2) {
                    val (msgId, body) = AapFrameCodec.extractMessageId(assembled)
                    engine.handleIncomingMessage(
                        AapMessage(raw.header.channelId, raw.header.isControlMessage, raw.header.encrypted, msgId, body),
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    phase = AaSessionPhase.ERROR,
                    statusText = "Session interrupted: ${t.message ?: t::class.java.simpleName}",
                    stats = it.stats.copy(lastError = t.message),
                )
            }
        } finally {
            tickerJob?.cancel()
            mediaPipeline.setMicrophoneActive(false)
            mediaPipeline.stopVideo()
            ssl.close()
            transport.close()
            if (activeTransport === transport) activeTransport = null
            if (activeSsl === ssl) activeSsl = null
            if (activeEngine === engine) activeEngine = null
            _state.update { s ->
                if (s.phase == AaSessionPhase.ERROR) s
                else s.copy(phase = AaSessionPhase.DISCONNECTED, statusText = "Disconnected", videoStreamConfigured = false)
            }
        }
    }

    fun disconnect() {
        tickerJob?.cancel()
        tickerJob = null
        activeEngine?.let { runCatching { it.sendByeBye() } }
        runCatching { activeTransport?.close() }
        activeTransport = null
        runCatching { activeSsl?.close() }
        activeSsl = null
        activeEngine = null
        readerJob?.cancel()
        readerJob = null
        mediaPipeline.setMicrophoneActive(false)
        mediaPipeline.stopVideo()
        _state.update {
            it.copy(
                phase = AaSessionPhase.DISCONNECTED,
                transportMode = AaTransportMode.IDLE,
                videoStreamConfigured = false,
                statusText = "Ready — connect phone via USB AOAP or Wireless :5277",
            )
        }
    }

    fun sendSurfaceTouch(
        action: Int,
        actionIndex: Int,
        pointers: List<Triple<Float, Float, Int>>,
        viewWidth: Int,
        viewHeight: Int,
    ) {
        val engine = activeEngine ?: return
        val cfg = configProvider()
        val scaled = pointers.map { (x, y, id) ->
            val (vx, vy) = AapSessionEngine.scaleTouchToVideo(
                viewX = x,
                viewY = y,
                viewWidth = viewWidth,
                viewHeight = viewHeight,
                videoWidth = cfg.resolution.width,
                videoHeight = cfg.resolution.height,
            )
            AapFrameCodec.TouchPointer(vx, vy, id)
        }
        scope.launch {
            runCatching { engine.sendTouchEvent(scaled, actionIndex, action) }
        }
    }

    fun sendKey(keyCode: Int) {
        val engine = activeEngine ?: return
        scope.launch {
            runCatching {
                engine.sendKeyEvent(keyCode, down = true)
                delay(40)
                engine.sendKeyEvent(keyCode, down = false)
            }
        }
    }

    fun updateSensorSnapshot(snapshot: AaSensorSnapshot) {
        latestSensorSnapshot = snapshot
        updateDayNightState()
        _state.update { it.copy(sensorSnapshot = snapshot.copy(nightMode = it.isNightActive)) }
    }

    fun toggleDayNightOverride() {
        nightOverride = !(_state.value.isNightActive)
        updateDayNightState()
        activeEngine?.let { eng ->
            scope.launch {
                runCatching { eng.sendSensorBatch(latestSensorSnapshot.copy(nightMode = _state.value.isNightActive)) }
            }
        }
    }

    fun clearDayNightOverride() {
        nightOverride = null
        updateDayNightState()
    }

    fun updateDayNightState() {
        val override = nightOverride
        val isNight = if (override != null) {
            override
        } else {
            val cal = Calendar.getInstance()
            AapSessionEngine.evaluateNightMode(
                mode = configProvider().dayNightMode,
                hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                minuteOfHour = cal.get(Calendar.MINUTE),
                ambientLux = latestAmbientLux,
                headlightsOn = latestSensorSnapshot.headlightsOn,
            )
        }
        _state.update { it.copy(isNightActive = isNight) }
    }

    fun toggleReverseCam() {
        setReverseCamVisible(!_state.value.isReverseCamVisible)
    }

    fun setReverseCamVisible(visible: Boolean) {
        _state.update { it.copy(isReverseCamVisible = visible, isVideoFocused = !visible) }
        activeEngine?.let { eng ->
            scope.launch { runCatching { eng.sendVideoFocus(projected = !visible) } }
        }
    }

    fun importCustomCert(uri: Uri, password: String, onDone: (Result<String>) -> Unit) {
        scope.launch {
            val result = runCatching {
                customCertFile.parentFile?.mkdirs()
                val tmp = File(customCertFile.parentFile, "custom_hu.p12.tmp")
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalArgumentException("Could not open selected certificate file")
                val mat = AndroidAutoTlsContext.loadCustomPkcs12(tmp, password)
                if (!tmp.renameTo(customCertFile)) {
                    tmp.copyTo(customCertFile, overwrite = true)
                    tmp.delete()
                }
                tlsMaterial = mat
                _state.update { it.copy(certSummary = mat.summary, certIsCustom = true) }
                mat.summary
            }
            withContext(Dispatchers.Main) { onDone(result) }
        }
    }

    fun clearCustomCert() {
        runCatching { customCertFile.delete() }
        scope.launch { initTlsMaterial() }
    }

    fun clearFrameLog() {
        _state.update { it.copy(frameLog = emptyList()) }
    }

    private fun appendFrameLog(entry: AaFrameLogEntry) {
        _state.update { s ->
            val next = (s.frameLog + entry).takeLast(MAX_LOG_ENTRIES)
            s.copy(frameLog = next)
        }
    }

    private fun localIpv4Address(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.filter { it.isUp && !it.isLoopback }
            ?.flatMap { it.inetAddresses.toList() }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    }.getOrNull()

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_LIGHT && event.values.isNotEmpty()) {
            latestAmbientLux = event.values[0]
            _state.update { it.copy(ambientLux = latestAmbientLux) }
            if (configProvider().dayNightMode == AaDayNightMode.AUTO_LIGHT && nightOverride == null) {
                updateDayNightState()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun release() {
        disconnect()
        stopWirelessServer()
        stopBtRfcommServer()
        runCatching { sensorManager?.unregisterListener(this) }
        runCatching { appContext.unregisterReceiver(usbPermReceiver) }
        mediaPipeline.release()
        scope.cancel()
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.openobd.ai.USB_AOAP_PERMISSION"
        private const val MAX_LOG_ENTRIES = 120
    }
}
