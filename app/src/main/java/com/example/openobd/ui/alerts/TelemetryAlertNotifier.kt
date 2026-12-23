package com.example.openobd.ui.alerts

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.openobd.domain.alerts.AlertToneStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays real Android audio warning tones (via ToneGenerator) and short tactile haptic pulses
 * (via Vibrator/VibratorManager) when custom telemetry alert thresholds are breached.
 */
class TelemetryAlertNotifier(private val context: Context) {

    fun notifyAlert(
        toneStyle: AlertToneStyle,
        audioEnabled: Boolean,
        hapticEnabled: Boolean,
        scope: CoroutineScope,
    ) {
        if (hapticEnabled) triggerHapticPulse(toneStyle == AlertToneStyle.SIREN)
        if (!audioEnabled || toneStyle == AlertToneStyle.NONE) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val generator = ToneGenerator(AudioManager.STREAM_ALARM, 90)
                try {
                    when (toneStyle) {
                        AlertToneStyle.SIREN -> {
                            generator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 180)
                            delay(220L)
                            generator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 220)
                            delay(250L)
                        }
                        AlertToneStyle.BEEP -> {
                            generator.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                            delay(210L)
                        }
                        AlertToneStyle.CHIME -> {
                            generator.startTone(ToneGenerator.TONE_PROP_ACK, 240)
                            delay(260L)
                        }
                        AlertToneStyle.NONE -> Unit
                    }
                } finally {
                    generator.release()
                }
            }
        }
    }

    private fun triggerHapticPulse(urgent: Boolean) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() != true) return@runCatching
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (urgent) {
                    VibrationEffect.createWaveform(longArrayOf(0, 140, 80, 180), -1)
                } else {
                    VibrationEffect.createOneShot(140, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (urgent) 260L else 140L)
            }
        }
    }
}
