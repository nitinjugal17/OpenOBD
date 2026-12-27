package com.example.openobd.data.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.openobd.domain.acoustics.AcousticDsp
import com.example.openobd.domain.acoustics.AcousticFrame
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.AudioInputDeviceInfo
import com.example.openobd.domain.acoustics.DriveCondition
import com.example.openobd.domain.acoustics.MicSourceType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Enumerates all attached microphone hardware (built-in, Bluetooth wireless, USB external,
 * wired headset/lapel) and runs parallel AudioRecord streams using setPreferredDevice(info).
 *
 * Android OS versions & chipsets vary on how many concurrent AudioRecord streams may read
 * simultaneously; this manager transparently reports the real active parallel stream count
 * and any per-device failure note rather than simulating uncaptured inputs.
 */
class AndroidAcousticCaptureManager(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _devices = MutableStateFlow<List<AudioInputDeviceInfo>>(emptyList())
    val devices: StateFlow<List<AudioInputDeviceInfo>> = _devices.asStateFlow()

    private val _frames = MutableSharedFlow<AcousticFrame>(extraBufferCapacity = 32)
    val frames: SharedFlow<AcousticFrame> = _frames.asSharedFlow()

    private val _activeCount = MutableStateFlow(0)
    val activeCount: StateFlow<Int> = _activeCount.asStateFlow()

    private val _statusMessage = MutableStateFlow("Tap Scan Mics to detect built-in, wireless BT & USB microphones.")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    @Volatile
    private var captureJobs: Map<Int, Job> = emptyMap()
    private val activeAudioDevices = java.util.concurrent.ConcurrentHashMap<Int, AudioDeviceInfo>()
    private var scoActivated = false
    private var callbackRegistered = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshDevices()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshDevices()
        }
    }

    init {
        refreshDevices()
        registerDeviceCallback()
    }

    private fun registerDeviceCallback() {
        if (callbackRegistered) return
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
            callbackRegistered = true
        }
    }

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun refreshDevices() {
        val am = audioManager ?: return
        val inputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_INPUTS) }.getOrNull().orEmpty()
        val prevById = _devices.value.associateBy { it.id }

        val mapped = inputs
            .filter { isUsableMicrophone(it) }
            .distinctBy { it.id }
            .also { list ->
                activeAudioDevices.clear()
                list.forEach { activeAudioDevices[it.id] = it }
            }
            .mapIndexed { idx, info ->
                val type = mapMicType(info.type)
                val prev = prevById[info.id]
                val defaultZone = when (type) {
                    MicSourceType.BLUETOOTH_WIRELESS -> AcousticZone.ENGINE_BAY
                    MicSourceType.USB_EXTERNAL -> AcousticZone.EXHAUST_EXTERIOR
                    MicSourceType.WIRED_HEADSET -> AcousticZone.FRONT_LEFT_WHEEL
                    else -> AcousticZone.CABIN_FRONT
                }
                val friendlyName = buildFriendlyName(info, type)
                AudioInputDeviceInfo(
                    id = info.id,
                    name = friendlyName,
                    type = type,
                    address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.address.orEmpty() else "",
                    assignedZone = prev?.assignedZone ?: defaultZone,
                    isSelected = prev?.isSelected ?: (idx == 0 || type == MicSourceType.BLUETOOTH_WIRELESS || type == MicSourceType.USB_EXTERNAL),
                    isActive = captureJobs[info.id]?.isActive == true,
                    lastSplDb = prev?.lastSplDb,
                    statusNote = prev?.statusNote ?: type.label,
                )
            }

        _devices.value = mapped
    }

    fun toggleDeviceSelection(deviceId: Int) {
        _devices.value = _devices.value.map { d ->
            if (d.id == deviceId) d.copy(isSelected = !d.isSelected) else d
        }
    }

    fun assignDeviceZone(deviceId: Int, zone: AcousticZone) {
        _devices.value = _devices.value.map { d ->
            if (d.id == deviceId) d.copy(assignedZone = zone) else d
        }
    }

    @SuppressLint("MissingPermission")
    fun startParallelCapture(
        contextProvider: () -> Triple<DriveCondition, Double?, Double?>,
    ): Boolean {
        if (!hasRecordPermission()) {
            _statusMessage.value = "Grant Microphone permission to record live vehicle sound."
            return false
        }
        stopCapture()
        refreshDevices()

        val selected = _devices.value.filter { it.isSelected }
        if (selected.isEmpty()) {
            _statusMessage.value = "Select at least one microphone input to start capture."
            return false
        }

        // Route Bluetooth wireless mic if any selected input is BT SCO/BLE
        val wantsBt = selected.any { it.type == MicSourceType.BLUETOOTH_WIRELESS }
        if (wantsBt) {
            activateBluetoothMicRoute(selected.first { it.type == MicSourceType.BLUETOOTH_WIRELESS }.id)
        }

        val jobs = mutableMapOf<Int, Job>()
        var startedCount = 0

        selected.forEachIndexed { idx, mic ->
            val hwDevice = activeAudioDevices[mic.id]
            val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                // Slight stagger helps multi-HAL chipsets allocate secondary streams cleanly
                if (idx > 0) delay(120L * idx)
                runSingleMicLoop(mic, hwDevice, contextProvider)
            }
            jobs[mic.id] = job
            startedCount++
        }

        captureJobs = jobs
        jobs.values.forEach { it.start() }
        _activeCount.value = startedCount
        _statusMessage.value = if (startedCount > 1) {
            "Starting $startedCount microphones in parallel…"
        } else {
            "Capturing ${selected.first().name}…"
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private suspend fun runSingleMicLoop(
        mic: AudioInputDeviceInfo,
        hwDevice: AudioDeviceInfo?,
        contextProvider: () -> Triple<DriveCondition, Double?, Double?>,
    ) {
        val sampleRate = AcousticDsp.SAMPLE_RATE_HZ
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
            .coerceAtLeast(AcousticDsp.FFT_SIZE * 2)
        val bufferSize = maxOf(minBuf, AcousticDsp.FFT_SIZE * 4)

        val audioSource = when (mic.type) {
            MicSourceType.BLUETOOTH_WIRELESS -> MediaRecorder.AudioSource.VOICE_COMMUNICATION
            else -> MediaRecorder.AudioSource.UNPROCESSED
        }

        val record = buildAudioRecord(audioSource, sampleRate, channelConfig, encoding, bufferSize)
            ?: buildAudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, channelConfig, encoding, bufferSize)

        if (record == null) {
            updateMicStatus(mic.id, active = false, note = "Unavailable (OS stream limit)")
            recomputeActiveCount()
            return
        }

        if (hwDevice != null) {
            runCatching { record.setPreferredDevice(hwDevice) }
        }

        try {
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                updateMicStatus(mic.id, active = false, note = "Mic busy or blocked by OS")
                return
            }
            updateMicStatus(mic.id, active = true, note = "Recording live")
            recomputeActiveCount()

            val pcm = ShortArray(AcousticDsp.FFT_SIZE)
            while (currentCoroutineContext().isActive && captureJobs[mic.id]?.isActive == true) {
                val read = record.read(pcm, 0, pcm.size)
                if (read > 0) {
                    val currentZone = _devices.value.firstOrNull { it.id == mic.id }?.assignedZone ?: mic.assignedZone
                    val (cond, rpm, speed) = contextProvider()
                    val frame = AcousticDsp.analyzePcmFrame(
                        pcm = pcm,
                        sampleCount = read,
                        deviceId = mic.id,
                        deviceName = mic.name,
                        zone = currentZone,
                        driveCondition = cond,
                        rpm = rpm,
                        speedKmh = speed,
                        isSimulated = false,
                    )
                    if (currentCoroutineContext().isActive && captureJobs[mic.id]?.isActive == true) {
                        updateMicSpl(mic.id, frame.estimatedSplDb)
                        _frames.tryEmit(frame)
                    }
                } else if (read < 0) {
                    updateMicStatus(mic.id, active = false, note = "Read error ($read)")
                    break
                }
                delay(45L)
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            updateMicStatus(mic.id, active = false, note = "Capture interrupted")
        } finally {
            runCatching {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
                record.release()
            }
            updateMicStatus(mic.id, active = false, note = mic.type.label)
            recomputeActiveCount()
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildAudioRecord(
        source: Int,
        sampleRate: Int,
        channelConfig: Int,
        encoding: Int,
        bufferSize: Int,
    ): AudioRecord? = runCatching {
        val r = AudioRecord(source, sampleRate, channelConfig, encoding, bufferSize)
        if (r.state == AudioRecord.STATE_INITIALIZED) r else {
            r.release()
            null
        }
    }.getOrNull()

    private fun activateBluetoothMicRoute(deviceId: Int) {
        val am = audioManager ?: return
        val dev = activeAudioDevices[deviceId] ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.setCommunicationDevice(dev)
            } else {
                @Suppress("DEPRECATION")
                am.startBluetoothSco()
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = true
            }
            scoActivated = true
        }
    }

    private fun deactivateBluetoothMicRoute() {
        if (!scoActivated) return
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.stopBluetoothSco()
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = false
            }
        }
        scoActivated = false
    }

    fun stopCapture() {
        captureJobs.values.forEach { it.cancel() }
        captureJobs = emptyMap()
        deactivateBluetoothMicRoute()
        _activeCount.value = 0
        _devices.value = _devices.value.map { it.copy(isActive = false) }
    }

    fun release() {
        stopCapture()
        if (callbackRegistered) {
            runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
            callbackRegistered = false
        }
        scope.cancel()
    }

    private fun updateMicStatus(id: Int, active: Boolean, note: String) {
        _devices.value = _devices.value.map { d ->
            if (d.id == id) d.copy(isActive = active, statusNote = note) else d
        }
    }

    private fun updateMicSpl(id: Int, splDb: Double) {
        _devices.value = _devices.value.map { d ->
            if (d.id == id) d.copy(lastSplDb = splDb, isActive = true) else d
        }
    }

    private fun recomputeActiveCount() {
        val active = _devices.value.count { it.isActive }
        _activeCount.value = active
        _statusMessage.value = when {
            active > 1 -> "Recording $active microphones in parallel."
            active == 1 -> "Recording 1 microphone live."
            captureJobs.isNotEmpty() -> "Microphone stopped or unavailable — check permissions or Bluetooth route."
            else -> "Ready — assign microphones to vehicle zones."
        }
    }

    private fun isUsableMicrophone(info: AudioDeviceInfo): Boolean = when (info.type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        -> true
        else -> false
    }

    private fun mapMicType(type: Int): MicSourceType = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> MicSourceType.BUILTIN
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET -> MicSourceType.BLUETOOTH_WIRELESS
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET -> MicSourceType.USB_EXTERNAL
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_LINE_ANALOG -> MicSourceType.WIRED_HEADSET
        else -> MicSourceType.OTHER
    }

    private fun buildFriendlyName(info: AudioDeviceInfo, type: MicSourceType): String {
        val product = info.productName?.toString()?.trim().orEmpty()
        return if (product.isNotBlank() && !product.equals("Android", ignoreCase = true)) {
            "$product (${type.label})"
        } else {
            type.label
        }
    }
}
