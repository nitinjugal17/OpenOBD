package com.example.openobd.data.fogvision

import android.content.Context
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import com.example.openobd.domain.fogvision.WifiCameraProfile
import com.example.openobd.domain.fogvision.WifiCameraUrlParser

/**
 * Low-latency RTSP (H.264 / H.265) Wi-Fi dashcam / IP camera player backed by
 * `androidx.media3:media3-exoplayer-rtsp`. Outputs hardware-decoded frames zero-copy straight
 * into Fog Vision's `Surface(surfaceTexture)` (`GL_TEXTURE_EXTERNAL_OES`).
 */
class WifiRtspPlayerSession(
    private val context: Context,
    private val onVideoSize: (width: Int, height: Int, unappliedRotationDegrees: Int) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var player: ExoPlayer? = null

    @OptIn(UnstableApi::class)
    fun start(profile: WifiCameraProfile, surface: Surface) {
        stop()
        val parsed = WifiCameraUrlParser.parse(profile.url).getOrElse { err ->
            onError(err.message ?: "Invalid RTSP URL.")
            return
        }
        val finalUrl = WifiCameraUrlParser.buildRtspUrlWithCredentials(
            url = parsed.normalizedUrl,
            username = profile.username,
            password = profile.password,
        )
        onStatus("Connecting RTSP (${if (profile.rtspUseTcp) "TCP" else "UDP"}) → ${parsed.host}:${parsed.port}…")

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 250,
                /* maxBufferMs = */ 1500,
                /* bufferForPlaybackMs = */ 150,
                /* bufferForPlaybackAfterRebufferMs = */ 250,
            )
            .build()

        val exo = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()

        exo.volume = 0f // Silent visual dehaze feed — never hijack car audio
        exo.addListener(
            object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        onVideoSize(
                            videoSize.width,
                            videoSize.height,
                            videoSize.unappliedRotationDegrees,
                        )
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_BUFFERING -> onStatus("Buffering RTSP · ${parsed.host}:${parsed.port}…")
                        Player.STATE_READY -> onStatus("LIVE RTSP · ${parsed.host}:${parsed.port}")
                        Player.STATE_ENDED -> onStatus("RTSP stream ended.")
                        Player.STATE_IDLE -> Unit
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val hint = if (profile.rtspUseTcp) {
                        "Try toggling RTSP TCP/UDP or verify URL/credentials."
                    } else {
                        "UDP may be blocked by Wi-Fi AP — try TCP mode."
                    }
                    onError("RTSP error (${error.errorCodeName}): ${error.message ?: "connection failed"}. $hint")
                }
            },
        )

        val rtspSource = RtspMediaSource.Factory()
            .setForceUseRtpTcp(profile.rtspUseTcp)
            .setTimeoutMs(6_000L)
            .createMediaSource(MediaItem.fromUri(finalUrl))

        exo.setVideoSurface(surface)
        exo.setMediaSource(rtspSource)
        exo.prepare()
        exo.playWhenReady = true
        player = exo
    }

    fun stop() {
        val old = player ?: return
        player = null
        runCatching {
            old.clearVideoSurface()
            old.stop()
            old.release()
        }
    }
}
