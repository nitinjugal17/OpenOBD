package com.example.openobd.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import com.example.openobd.domain.gforce.GForceSensorReading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GForceSensorStatus(
    val hasSensor: Boolean = false,
    val isListening: Boolean = false,
    val sensorName: String = "Unavailable",
    val usesLinearAccel: Boolean = false,
    val sampleRateHz: Float = 0f,
    val message: String = "Accelerometer idle.",
)

/**
 * Hardware accelerometer & linear-acceleration sensor tracker.
 * Prefers [Sensor.TYPE_LINEAR_ACCELERATION] (sensor-fused gravity removal), falling back to
 * [Sensor.TYPE_ACCELEROMETER] with a high-pass gravity estimator when unavailable.
 */
class AndroidGForceSensorTracker(context: Context) {

    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)

    private val linearSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val activeSensor: Sensor? = linearSensor ?: accelSensor
    private val usesLinear: Boolean = linearSensor != null

    private val gravity = FloatArray(3)
    private var gravityInitialized = false
    private var lastEventTsNs: Long = 0L
    private var smoothedHz: Float = 0f
    @Volatile private var cachedRotation: Int = Surface.ROTATION_0
    private var displayListenerRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                cachedRotation = runCatching {
                    displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                }.getOrNull() ?: Surface.ROTATION_0
            }
        }
    }

    private val _status = MutableStateFlow(
        GForceSensorStatus(
            hasSensor = activeSensor != null,
            sensorName = activeSensor?.name ?: "No Accelerometer",
            usesLinearAccel = usesLinear,
            message = if (activeSensor != null) {
                if (usesLinear) "Linear accelerometer ready (gravity-compensated)"
                else "Hardware accelerometer ready (software gravity filter)"
            } else {
                "No hardware accelerometer detected — use Safety Simulation to preview."
            },
        )
    )
    val status: StateFlow<GForceSensorStatus> = _status.asStateFlow()

    private val _readings = MutableStateFlow<GForceSensorReading?>(null)
    val readings: StateFlow<GForceSensorReading?> = _readings.asStateFlow()

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 3) return
            val nowMs = System.currentTimeMillis()
            val dtNs = event.timestamp - lastEventTsNs
            if (lastEventTsNs > 0L && dtNs > 1_000_000L) {
                val instHz = (1_000_000_000f / dtNs.toFloat()).coerceIn(1f, 200f)
                smoothedHz = if (smoothedHz <= 0f) instHz else smoothedHz * 0.85f + instHz * 0.15f
            }
            lastEventTsNs = event.timestamp

            var ax = event.values[0]
            var ay = event.values[1]
            var az = event.values[2]

            if (!usesLinear) {
                // High-pass isolate dynamic acceleration by subtracting low-pass gravity estimate
                val alpha = 0.86f
                if (!gravityInitialized) {
                    gravity[0] = ax
                    gravity[1] = ay
                    gravity[2] = az
                    gravityInitialized = true
                } else {
                    gravity[0] = alpha * gravity[0] + (1f - alpha) * ax
                    gravity[1] = alpha * gravity[1] + (1f - alpha) * ay
                    gravity[2] = alpha * gravity[2] + (1f - alpha) * az
                }
                ax -= gravity[0]
                ay -= gravity[1]
                az -= gravity[2]
            }

            val rotation = cachedRotation
            _readings.value = GForceSensorReading(
                axMps2 = ax,
                ayMps2 = ay,
                azMps2 = az,
                displayRotation = rotation,
                sensorName = event.sensor.name ?: "Accelerometer",
                usesLinearAccel = usesLinear,
                sampleRateHz = smoothedHz,
                timestampMs = nowMs,
            )

            // Throttle status rate updates to keep StateFlow light
            if (kotlin.math.abs(_status.value.sampleRateHz - smoothedHz) >= 1.5f || !_status.value.isListening) {
                _status.value = _status.value.copy(
                    isListening = true,
                    sampleRateHz = smoothedHz,
                    message = if (usesLinear) "Live linear accel" else "Live accel (gravity filtered)",
                )
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start(): Boolean {
        val sm = sensorManager
        val sensor = activeSensor
        if (sm == null || sensor == null) {
            _status.value = _status.value.copy(
                hasSensor = false,
                isListening = false,
                message = "No hardware accelerometer detected — use Safety Simulation to preview.",
            )
            return false
        }
        stop()
        gravityInitialized = false
        lastEventTsNs = 0L
        smoothedHz = 0f
        cachedRotation = runCatching {
            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
        }.getOrNull() ?: Surface.ROTATION_0
        if (!displayListenerRegistered) {
            runCatching {
                displayManager?.registerDisplayListener(displayListener, null)
                displayListenerRegistered = true
            }
        }
        val ok = runCatching {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }.getOrDefault(false)
        _status.value = _status.value.copy(
            hasSensor = true,
            isListening = ok,
            message = if (ok) {
                if (usesLinear) "Live linear accel" else "Live accel (gravity filtered)"
            } else {
                "Unable to register accelerometer listener."
            },
        )
        return ok
    }

    fun stop() {
        runCatching { sensorManager?.unregisterListener(listener) }
        if (displayListenerRegistered) {
            runCatching { displayManager?.unregisterDisplayListener(displayListener) }
            displayListenerRegistered = false
        }
        lastEventTsNs = 0L
        smoothedHz = 0f
        _status.value = _status.value.copy(
            isListening = false,
            sampleRateHz = 0f,
        )
    }
}
