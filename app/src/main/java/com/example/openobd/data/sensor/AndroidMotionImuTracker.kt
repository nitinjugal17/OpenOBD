package com.example.openobd.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import com.example.openobd.domain.gforce.GForceProcessor
import kotlin.math.abs

data class ImuMotionSample(
    val timestampMs: Long,
    val lateralG: Float,
    val longitudinalG: Float,
    val verticalG: Float,
    val gyroXDegS: Float,
    val gyroYDegS: Float,
    val gyroZDegS: Float,
    val hasGyro: Boolean,
    val usesLinearAccel: Boolean,
    val sampleRateHz: Float,
)

/**
 * Hardware IMU (Linear Acceleration / Accelerometer + Gyroscope) tracker used by the
 * always-on Trip & Road Recorder to capture road bumps, potholes, harsh braking/accel,
 * cornering, and swerves in real time.
 */
class AndroidMotionImuTracker(
    context: Context,
    private val onSample: (ImuMotionSample) -> Unit,
) {
    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)

    private val linearSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val activeAccel: Sensor? = linearSensor ?: accelSensor
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val usesLinear: Boolean = linearSensor != null

    val hasAccel: Boolean get() = activeAccel != null
    val hasGyro: Boolean get() = gyroSensor != null

    private val gravity = FloatArray(3)
    private var gravityInit = false
    private var latestGyroXDegS = 0f
    private var latestGyroYDegS = 0f
    private var latestGyroZDegS = 0f
    private var lastAccelTsNs = 0L
    private var smoothedHz = 0f
    @Volatile private var cachedRotation: Int = Surface.ROTATION_0
    private var displayListenerRegistered = false
    @Volatile var isRunning: Boolean = false
        private set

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

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.size < 3) return
            when (event.sensor.type) {
                Sensor.TYPE_GYROSCOPE -> {
                    latestGyroXDegS = Math.toDegrees(event.values[0].toDouble()).toFloat()
                    latestGyroYDegS = Math.toDegrees(event.values[1].toDouble()).toFloat()
                    latestGyroZDegS = Math.toDegrees(event.values[2].toDouble()).toFloat()
                }
                Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_ACCELEROMETER -> {
                    val dtNs = event.timestamp - lastAccelTsNs
                    if (lastAccelTsNs > 0L && dtNs > 1_000_000L) {
                        val instHz = (1_000_000_000f / dtNs.toFloat()).coerceIn(1f, 200f)
                        smoothedHz = if (smoothedHz <= 0f) instHz else smoothedHz * 0.85f + instHz * 0.15f
                    }
                    lastAccelTsNs = event.timestamp

                    var ax = event.values[0]
                    var ay = event.values[1]
                    var az = event.values[2]
                    if (!usesLinear) {
                        val alpha = 0.88f
                        if (!gravityInit) {
                            gravity[0] = ax; gravity[1] = ay; gravity[2] = az
                            gravityInit = true
                        } else {
                            gravity[0] = alpha * gravity[0] + (1f - alpha) * ax
                            gravity[1] = alpha * gravity[1] + (1f - alpha) * ay
                            gravity[2] = alpha * gravity[2] + (1f - alpha) * az
                        }
                        ax -= gravity[0]; ay -= gravity[1]; az -= gravity[2]
                    }

                    val rot = cachedRotation
                    val (rx, ry) = when (rot) {
                        Surface.ROTATION_90 -> ay to -ax
                        Surface.ROTATION_180 -> -ax to -ay
                        Surface.ROTATION_270 -> -ay to ax
                        else -> ax to ay
                    }
                    val latG = rx / GForceProcessor.GRAVITY_MPS2
                    val longG = ry / GForceProcessor.GRAVITY_MPS2
                    val vertG = az / GForceProcessor.GRAVITY_MPS2

                    if (abs(latG) > 16f || abs(longG) > 16f || abs(vertG) > 16f) return
                    onSample(
                        ImuMotionSample(
                            timestampMs = System.currentTimeMillis(),
                            lateralG = latG,
                            longitudinalG = longG,
                            verticalG = vertG,
                            gyroXDegS = latestGyroXDegS,
                            gyroYDegS = latestGyroYDegS,
                            gyroZDegS = latestGyroZDegS,
                            hasGyro = gyroSensor != null,
                            usesLinearAccel = usesLinear,
                            sampleRateHz = smoothedHz,
                        ),
                    )
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start(): Boolean {
        val sm = sensorManager ?: return false
        val accel = activeAccel ?: return false
        stop()
        gravityInit = false
        lastAccelTsNs = 0L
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
        val okAccel = runCatching {
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        }.getOrDefault(false)
        gyroSensor?.let { g ->
            runCatching { sm.registerListener(listener, g, SensorManager.SENSOR_DELAY_UI) }
        }
        isRunning = okAccel
        return okAccel
    }

    fun stop() {
        runCatching { sensorManager?.unregisterListener(listener) }
        if (displayListenerRegistered) {
            runCatching { displayManager?.unregisterDisplayListener(displayListener) }
            displayListenerRegistered = false
        }
        isRunning = false
        lastAccelTsNs = 0L
        smoothedHz = 0f
    }
}
