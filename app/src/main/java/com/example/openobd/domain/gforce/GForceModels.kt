package com.example.openobd.domain.gforce

/**
 * Selectable full-scale range for the G-G friction circle gauge.
 */
enum class GForceRange(val maxG: Float, val label: String) {
    STREET(1.0f, "1.0 G"),
    SPORT(1.5f, "1.5 G"),
    TRACK(2.0f, "2.0 G"),
    EXTREME(3.0f, "3.0 G"),
}

/**
 * Phone mounting orientation for intuitive longitudinal / lateral axis mapping.
 * - [FLAT]: device lies screen-up on console/seat (device Y -> longitudinal accel/brake, X -> lateral).
 * - [DASH_UPRIGHT]: device sits upright in a dash/windshield mount facing the driver
 *   (device Z -> longitudinal accel/brake, X -> lateral).
 */
enum class GForceMountMode(val label: String) {
    FLAT("Flat Mount"),
    DASH_UPRIGHT("Dash Mount"),
}

/**
 * Low-pass smoothing aggressiveness for the live puck and waveform.
 */
enum class GForceFilterMode(val label: String, val alpha: Float) {
    RAW("Fast", 0.55f),
    BALANCED("Smooth", 0.25f),
    STEADY("Steady", 0.12f),
}

/**
 * Interpreted dynamic driving maneuver based on lateral & longitudinal G vectors.
 */
enum class DrivingManeuver(val label: String) {
    CRUISE("STEADY"),
    HARD_BRAKE("HARD BRAKE"),
    BRAKING("BRAKING"),
    LAUNCH_ACCEL("HARD ACCEL"),
    ACCELERATING("ACCEL"),
    CORNER_LEFT("LEFT G"),
    CORNER_RIGHT("RIGHT G"),
    TRAIL_BRAKE_LEFT("TRAIL BRK L"),
    TRAIL_BRAKE_RIGHT("TRAIL BRK R"),
    POWER_EXIT_LEFT("EXIT L"),
    POWER_EXIT_RIGHT("EXIT R"),
}

/**
 * Single processed G-force reading in vehicle coordinates:
 * - [lateralG]: +right turn force felt by occupant/chassis vector (rightward > 0, leftward < 0)
 * - [longitudinalG]: +acceleration (forward thrust > 0), -braking (deceleration < 0)
 */
data class GForceSample(
    val timestampMs: Long,
    val lateralG: Float,
    val longitudinalG: Float,
    val combinedG: Float,
)

/**
 * Four-quadrant peak acceleration envelope tracked during the session.
 */
data class GForcePeakEnvelope(
    val maxLeftG: Float = 0f,
    val maxRightG: Float = 0f,
    val maxBrakeG: Float = 0f,
    val maxAccelG: Float = 0f,
    val maxCombinedG: Float = 0f,
    val peakLatAtMaxCombined: Float = 0f,
    val peakLongAtMaxCombined: Float = 0f,
)

/**
 * Stored resting zero-offset in remapped vehicle G coordinates.
 */
data class GForceCalibration(
    val biasLateralG: Float = 0f,
    val biasLongitudinalG: Float = 0f,
    val isCalibrated: Boolean = false,
)

/**
 * Raw hardware sensor sample emitted by [com.example.openobd.data.sensor.AndroidGForceSensorTracker].
 */
data class GForceSensorReading(
    val axMps2: Float,
    val ayMps2: Float,
    val azMps2: Float,
    val displayRotation: Int,
    val sensorName: String,
    val usesLinearAccel: Boolean,
    val sampleRateHz: Float,
    val timestampMs: Long,
)

/**
 * Immutable UI state exposed to the G-Force Accelerometer Gauge screen.
 */
data class GForceUiState(
    val hasSensor: Boolean = true,
    val sensorName: String = "Accelerometer",
    val usesLinearAccel: Boolean = false,
    val isLive: Boolean = false,
    val isSimulating: Boolean = false,
    val sampleRateHz: Float = 0f,
    val statusMessage: String = "Ready — mount phone securely before recording peaks.",
    val range: GForceRange = GForceRange.SPORT,
    val mountMode: GForceMountMode = GForceMountMode.FLAT,
    val filterMode: GForceFilterMode = GForceFilterMode.BALANCED,
    val calibration: GForceCalibration = GForceCalibration(),
    val currentLateralG: Float = 0f,
    val currentLongitudinalG: Float = 0f,
    val currentCombinedG: Float = 0f,
    val maneuver: DrivingManeuver = DrivingManeuver.CRUISE,
    val peaks: GForcePeakEnvelope = GForcePeakEnvelope(),
    val trail: List<GForceSample> = emptyList(),
    val waveform: List<GForceSample> = emptyList(),
    val showPeakPolygon: Boolean = true,
    val invertLateralAxis: Boolean = false,
)
