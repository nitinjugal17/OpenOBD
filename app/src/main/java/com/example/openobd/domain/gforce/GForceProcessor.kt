package com.example.openobd.domain.gforce

import android.view.Surface
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure Kotlin processor converting raw Android acceleration vectors (m/s^2) into
 * display-rotation-aligned vehicle G-forces, smoothed traces, peak envelopes, and maneuver labels.
 */
class GForceProcessor(
    private val maxTrailPoints: Int = 90,
    private val maxWaveformPoints: Int = 180,
    private val deadzoneG: Float = 0.015f,
) {
    private var smoothedLatG: Float = 0f
    private var smoothedLongG: Float = 0f
    private var lastRawLatG: Float = 0f
    private var lastRawLongG: Float = 0f
    private var hasInitializedFilter: Boolean = false

    private var calibration = GForceCalibration()
    private var mountMode = GForceMountMode.FLAT
    private var filterMode = GForceFilterMode.BALANCED
    private var invertLateralAxis = false

    private var peaks = GForcePeakEnvelope()
    private val trail = ArrayDeque<GForceSample>(maxTrailPoints + 2)
    private val waveform = ArrayDeque<GForceSample>(maxWaveformPoints + 2)

    fun setMountMode(mode: GForceMountMode) {
        if (mountMode != mode) {
            mountMode = mode
            calibration = GForceCalibration()
            hasInitializedFilter = false
        }
    }

    fun setFilterMode(mode: GForceFilterMode) {
        filterMode = mode
    }

    fun setInvertLateral(invert: Boolean) {
        invertLateralAxis = invert
    }

    fun calibrateZero(): GForceCalibration {
        calibration = GForceCalibration(
            biasLateralG = lastRawLatG,
            biasLongitudinalG = lastRawLongG,
            isCalibrated = true,
        )
        smoothedLatG = 0f
        smoothedLongG = 0f
        return calibration
    }

    fun clearCalibration(): GForceCalibration {
        calibration = GForceCalibration()
        return calibration
    }

    fun resetPeaks() {
        peaks = GForcePeakEnvelope()
        trail.clear()
        waveform.clear()
    }

    fun getCalibration(): GForceCalibration = calibration

    fun getPeaks(): GForcePeakEnvelope = peaks

    /**
     * Processes a raw hardware reading into vehicle G coordinates and updates trails/peaks.
     */
    fun processHardwareReading(reading: GForceSensorReading): GForceSample {
        val (latRawG, longRawG) = mapToVehicleG(
            axMps2 = reading.axMps2,
            ayMps2 = reading.ayMps2,
            azMps2 = reading.azMps2,
            displayRotation = reading.displayRotation,
            mountMode = mountMode,
        )
        val signedLat = if (invertLateralAxis) -latRawG else latRawG
        lastRawLatG = signedLat
        lastRawLongG = longRawG

        val zeroedLat = signedLat - calibration.biasLateralG
        val zeroedLong = longRawG - calibration.biasLongitudinalG
        return ingestCalibratedG(zeroedLat, zeroedLong, reading.timestampMs)
    }

    /**
     * Ingests an already vehicle-aligned G vector (used by both hardware processing and safety simulation).
     */
    fun ingestCalibratedG(
        rawLateralG: Float,
        rawLongitudinalG: Float,
        timestampMs: Long,
    ): GForceSample {
        val clampedLat = rawLateralG.coerceIn(-4.5f, 4.5f)
        val clampedLong = rawLongitudinalG.coerceIn(-4.5f, 4.5f)

        val alpha = filterMode.alpha
        if (!hasInitializedFilter) {
            smoothedLatG = clampedLat
            smoothedLongG = clampedLong
            hasInitializedFilter = true
        } else {
            smoothedLatG += alpha * (clampedLat - smoothedLatG)
            smoothedLongG += alpha * (clampedLong - smoothedLongG)
        }

        val outLat = if (abs(smoothedLatG) < deadzoneG) 0f else smoothedLatG
        val outLong = if (abs(smoothedLongG) < deadzoneG) 0f else smoothedLongG
        val combined = hypot(outLat, outLong)

        val sample = GForceSample(
            timestampMs = timestampMs,
            lateralG = outLat,
            longitudinalG = outLong,
            combinedG = combined,
        )

        updatePeaks(sample)
        appendBounded(trail, sample, maxTrailPoints)
        appendBounded(waveform, sample, maxWaveformPoints)
        return sample
    }

    fun trailSnapshot(): List<GForceSample> = trail.toList()

    fun waveformSnapshot(): List<GForceSample> = waveform.toList()

    private fun updatePeaks(sample: GForceSample) {
        val left = if (sample.lateralG < 0f) maxOf(peaks.maxLeftG, abs(sample.lateralG)) else peaks.maxLeftG
        val right = if (sample.lateralG > 0f) maxOf(peaks.maxRightG, sample.lateralG) else peaks.maxRightG
        val brake = if (sample.longitudinalG < 0f) maxOf(peaks.maxBrakeG, abs(sample.longitudinalG)) else peaks.maxBrakeG
        val accel = if (sample.longitudinalG > 0f) maxOf(peaks.maxAccelG, sample.longitudinalG) else peaks.maxAccelG

        peaks = if (sample.combinedG > peaks.maxCombinedG) {
            GForcePeakEnvelope(
                maxLeftG = left,
                maxRightG = right,
                maxBrakeG = brake,
                maxAccelG = accel,
                maxCombinedG = sample.combinedG,
                peakLatAtMaxCombined = sample.lateralG,
                peakLongAtMaxCombined = sample.longitudinalG,
            )
        } else {
            peaks.copy(
                maxLeftG = left,
                maxRightG = right,
                maxBrakeG = brake,
                maxAccelG = accel,
            )
        }
    }

    private fun appendBounded(deque: ArrayDeque<GForceSample>, sample: GForceSample, max: Int) {
        deque.addLast(sample)
        while (deque.size > max) {
            deque.removeFirst()
        }
    }

    companion object {
        const val GRAVITY_MPS2 = 9.80665f

        /**
         * Remaps device sensor axes (in m/s^2) using DisplayManager rotation so portrait,
         * landscape-left, landscape-right, and upside-down all produce consistent vehicle axes.
         *
         * Returns Pair(lateralG, longitudinalG):
         * - +lateralG = rightward G vector
         * - +longitudinalG = forward acceleration G; -longitudinalG = braking G
         */
        fun mapToVehicleG(
            axMps2: Float,
            ayMps2: Float,
            azMps2: Float,
            displayRotation: Int,
            mountMode: GForceMountMode,
        ): Pair<Float, Float> {
            val (rx, ry) = when (displayRotation) {
                Surface.ROTATION_90 -> ayMps2 to -axMps2
                Surface.ROTATION_180 -> -axMps2 to -ayMps2
                Surface.ROTATION_270 -> -ayMps2 to axMps2
                else -> axMps2 to ayMps2
            }
            val lateralMps2 = rx
            val longitudinalMps2 = when (mountMode) {
                GForceMountMode.FLAT -> ry
                GForceMountMode.DASH_UPRIGHT -> -azMps2
            }
            return (lateralMps2 / GRAVITY_MPS2) to (longitudinalMps2 / GRAVITY_MPS2)
        }

        /**
         * Classifies the live driving maneuver for the telemetry pill badge.
         */
        fun classifyManeuver(lateralG: Float, longitudinalG: Float): DrivingManeuver {
            val absLat = abs(lateralG)
            val absLong = abs(longitudinalG)
            if (absLat < 0.12f && absLong < 0.12f) return DrivingManeuver.CRUISE

            // Trail braking: combined braking + cornering
            if (longitudinalG <= -0.18f && absLat >= 0.20f) {
                return if (lateralG < 0f) DrivingManeuver.TRAIL_BRAKE_LEFT else DrivingManeuver.TRAIL_BRAKE_RIGHT
            }
            // Power exit: combined acceleration + cornering
            if (longitudinalG >= 0.18f && absLat >= 0.20f) {
                return if (lateralG < 0f) DrivingManeuver.POWER_EXIT_LEFT else DrivingManeuver.POWER_EXIT_RIGHT
            }

            return if (absLong >= absLat) {
                when {
                    longitudinalG <= -0.45f -> DrivingManeuver.HARD_BRAKE
                    longitudinalG <= -0.12f -> DrivingManeuver.BRAKING
                    longitudinalG >= 0.40f -> DrivingManeuver.LAUNCH_ACCEL
                    else -> DrivingManeuver.ACCELERATING
                }
            } else {
                if (lateralG < 0f) DrivingManeuver.CORNER_LEFT else DrivingManeuver.CORNER_RIGHT
            }
        }
    }
}
