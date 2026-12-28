package com.example.openobd.data.androidauto

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaRecorder
import android.view.Surface
import androidx.core.content.ContextCompat
import com.example.openobd.domain.androidauto.AapConstants
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hardware H.264 video decoder (`MediaCodec` -> `Surface`), multi-channel PCM `AudioTrack`
 * sinks (Media 48kHz stereo, Guidance/System 16kHz mono), and optional `AudioRecord` mic source.
 */
class AndroidAutoMediaPipeline(
    private val context: Context,
    private val onVideoFrameDecoded: () -> Unit,
    private val onAudioChunkPlayed: () -> Unit,
    private val onMicPcmChunk: (ByteArray) -> Unit,
) {
    private val videoLock = Any()
    private var videoCodec: MediaCodec? = null
    private var videoSurface: Surface? = null
    private var lastCsd: ByteArray? = null
    private var configuredWidth: Int = 1280
    private var configuredHeight: Int = 720
    private val bufferInfo = MediaCodec.BufferInfo()

    private val audioLock = Any()
    private val audioTracks = ConcurrentHashMap<Int, AudioTrack>()
    private val micRunning = AtomicBoolean(false)
    private var micThread: Thread? = null
    private var audioRecord: AudioRecord? = null

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        synchronized(videoLock) {
            videoSurface = surface
            configuredWidth = width.coerceAtLeast(320)
            configuredHeight = height.coerceAtLeast(240)
            startVideoCodecLocked(lastCsd)
        }
    }

    fun detachSurface() {
        synchronized(videoLock) {
            stopVideoCodecLocked()
            videoSurface = null
        }
    }

    fun onVideoCodecConfig(csd: ByteArray) {
        synchronized(videoLock) {
            lastCsd = csd
            if (videoSurface != null && videoCodec == null) {
                startVideoCodecLocked(csd)
            } else {
                queueVideoInputLocked(csd, 0L, MediaCodec.BUFFER_FLAG_CODEC_CONFIG)
            }
        }
    }

    fun onVideoFrame(timestampUs: Long, accessUnit: ByteArray) {
        if (accessUnit.isEmpty()) return
        synchronized(videoLock) {
            if (videoCodec == null && videoSurface != null) {
                startVideoCodecLocked(lastCsd)
            }
            if (queueVideoInputLocked(accessUnit, timestampUs, 0)) {
                drainVideoOutputLocked()
            }
        }
    }

    fun stopVideo() {
        synchronized(videoLock) {
            stopVideoCodecLocked()
        }
    }

    private fun startVideoCodecLocked(csd: ByteArray?) {
        val surface = videoSurface ?: return
        stopVideoCodecLocked()
        runCatching {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC,
                configuredWidth,
                configuredHeight,
            )
            if (csd != null && csd.isNotEmpty()) {
                format.setByteBuffer("csd-0", java.nio.ByteBuffer.wrap(csd))
            }
            val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, surface, null, 0)
            codec.start()
            videoCodec = codec
        }
    }

    private fun queueVideoInputLocked(data: ByteArray, timestampUs: Long, flags: Int): Boolean {
        val codec = videoCodec ?: return false
        return runCatching {
            val idx = codec.dequeueInputBuffer(10_000L)
            if (idx >= 0) {
                val inputBuf = codec.getInputBuffer(idx) ?: return false
                inputBuf.clear()
                if (data.size > inputBuf.capacity()) {
                    codec.queueInputBuffer(idx, 0, 0, timestampUs, 0)
                    return false
                }
                inputBuf.put(data)
                codec.queueInputBuffer(idx, 0, data.size, timestampUs, flags)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private fun drainVideoOutputLocked() {
        val codec = videoCodec ?: return
        var guard = 0
        while (guard++ < 16) {
            val outIdx = runCatching { codec.dequeueOutputBuffer(bufferInfo, 0L) }.getOrDefault(-1)
            when {
                outIdx >= 0 -> {
                    runCatching { codec.releaseOutputBuffer(outIdx, true) }
                    onVideoFrameDecoded()
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> continue
                else -> break
            }
        }
    }

    private fun stopVideoCodecLocked() {
        val codec = videoCodec ?: return
        videoCodec = null
        runCatching { codec.stop() }
        runCatching { codec.release() }
    }

    fun playAudioPcm(channelId: Int, pcmData: ByteArray) {
        if (pcmData.isEmpty()) return
        synchronized(audioLock) {
            val track = audioTracks[channelId]
                ?: createAudioTrack(channelId)?.also { audioTracks[channelId] = it }
                ?: return
            runCatching {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                val written = track.write(pcmData, 0, pcmData.size, AudioTrack.WRITE_NON_BLOCKING)
                if (written > 0) onAudioChunkPlayed()
            }
        }
    }

    private fun createAudioTrack(channelId: Int): AudioTrack? {
        val isMedia = channelId == AapConstants.CH_MEDIA_AUDIO
        val sampleRate = if (isMedia) 48_000 else 16_000
        val channelMask = if (isMedia) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val usage = when (channelId) {
            AapConstants.CH_GUIDANCE_AUDIO -> AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
            AapConstants.CH_SYSTEM_AUDIO -> AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
            else -> AudioAttributes.USAGE_MEDIA
        }
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(
                            if (isMedia) AudioAttributes.CONTENT_TYPE_MUSIC else AudioAttributes.CONTENT_TYPE_SPEECH,
                        )
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    fun setMicrophoneActive(active: Boolean) {
        if (!active) {
            stopMicrophone()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        if (!micRunning.compareAndSet(false, true)) return

        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2048)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            micRunning.set(false)
            return
        }
        audioRecord = recorder
        val released = AtomicBoolean(false)
        micThread = Thread({
            try {
                val buf = ByteArray(1024)
                runCatching { recorder.startRecording() }
                while (micRunning.get()) {
                    val read = runCatching { recorder.read(buf, 0, buf.size) }.getOrDefault(-1)
                    if (read > 0) {
                        onMicPcmChunk(buf.copyOf(read))
                    } else if (read < 0) {
                        break
                    }
                }
            } finally {
                if (released.compareAndSet(false, true)) {
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }
                if (audioRecord === recorder) audioRecord = null
            }
        }, "OpenOBD-AA-Mic").apply {
            isDaemon = true
            start()
        }
    }

    private fun stopMicrophone() {
        micRunning.set(false)
        val t = micThread
        micThread = null
        t?.interrupt()
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(200L) }
        }
        val rec = audioRecord
        if (t == null || t.isAlive) {
            audioRecord = null
            runCatching { rec?.stop() }
            runCatching { rec?.release() }
        }
    }

    fun release() {
        stopMicrophone()
        synchronized(videoLock) {
            stopVideoCodecLocked()
            videoSurface = null
        }
        synchronized(audioLock) {
            audioTracks.values.forEach { track ->
                runCatching { track.stop() }
                runCatching { track.release() }
            }
            audioTracks.clear()
        }
    }
}
