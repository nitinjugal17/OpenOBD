package com.example.openobd.domain.drag

import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Deterministic GPS & OBD-speed drag timing engine supporting:
 * - Auto staging when stationary, auto launch trigger, and auto finish at 1/4 mile (402.336 m)
 * - Linear split interpolation for 0-60 km/h, 0-100 km/h, 0-60 mph, 60 ft, 1/8 mi, and 1/4 mi
 * - Optional 1-foot rollout (0.3048 m) subtraction matching NHRA / Dragy standards
 * - GPS slope % calculation via start/finish altitude & motorsport telemetry sample logging
 */
class DragTimingEngine {

    private var state: DragRunState = DragRunState.IDLE
    private var sourceMode: SpeedSourceMode = SpeedSourceMode.FUSED
    private var useRollout: Boolean = false
    private var isSimulated: Boolean = false

    private var runStartMs: Long = 0L
    private var prevSampleMs: Long? = null
    private var prevSpeedKmh: Double = 0.0
    private var prevDistanceM: Double = 0.0
    private var prevElapsedSec: Double = 0.0
    private var totalDistanceM: Double = 0.0
    private var startAltitudeM: Double? = null
    private var latestAltitudeM: Double? = null
    private var prevGpsLat: Double? = null
    private var prevGpsLon: Double? = null

    private var smoothedAccelG: Double = 0.0
    private var peakSpeedKmh: Double = 0.0
    private var peakAccelG: Double = 0.0
    private var maxRpm: Double? = null
    private var maxThrottlePct: Double? = null
    private var rolloutCrossed: Boolean = false
    private var tAt130MphSec: Double? = null
    private var tAt200KmhSec: Double? = null
    private var splits: DragSplitTimes = DragSplitTimes()
    private val samples = ArrayList<TelemetryLogSample>(256)

    private var lastSnapshot: DragRunSnapshot = DragRunSnapshot()

    fun current(): DragRunSnapshot = lastSnapshot

    fun setSourceMode(mode: SpeedSourceMode) {
        sourceMode = mode
        emitSnapshot(
            activeSource = resolveSourceTag(false, false),
            speedKmh = prevSpeedKmh,
            elapsed = prevElapsedSec,
            hint = lastSnapshot.statusHint,
        )
    }

    fun setUseRollout(enabled: Boolean) {
        if (state != DragRunState.RUNNING) {
            useRollout = enabled
            emitSnapshot(
                activeSource = lastSnapshot.activeSourceLabel,
                speedKmh = prevSpeedKmh,
                elapsed = prevElapsedSec,
                hint = if (enabled) "1-ft rollout (0.30 m) enabled." else "Standing-start timing (no rollout).",
            )
        }
    }

    fun arm(simulated: Boolean = false, currentSpeedKmh: Double = prevSpeedKmh) {
        resetRunData()
        isSimulated = simulated
        if (currentSpeedKmh <= STOP_THRESHOLD_KMH) {
            state = DragRunState.STAGING
            emitSnapshot("IDLE", currentSpeedKmh, 0.0, "READY — Launch when safe to start timer automatically.")
        } else {
            state = DragRunState.ARMED
            emitSnapshot("IDLE", currentSpeedKmh, 0.0, "Slow to a full stop to stage at 0 km/h.")
        }
    }

    fun disarm() {
        resetRunData()
        state = DragRunState.IDLE
        isSimulated = false
        emitSnapshot("IDLE", 0.0, 0.0, "Arm run when ready, then stop completely to stage.")
    }

    fun finishEarly(): DragRunSnapshot {
        if (state == DragRunState.RUNNING) {
            state = DragRunState.FINISHED
            emitSnapshot(
                activeSource = lastSnapshot.activeSourceLabel,
                speedKmh = prevSpeedKmh,
                elapsed = prevElapsedSec,
                hint = if (splits.zeroTo100KmhSec != null) "Run stopped & logged." else "Partial run stopped.",
            )
        }
        return lastSnapshot
    }

    fun ingest(
        timestampMs: Long,
        obdSnapshot: VehicleHealthSnapshot?,
        gpsFix: GpsSpeedFix?,
    ): DragRunSnapshot {
        val gpsFresh = gpsFix != null &&
            abs(timestampMs - gpsFix.timestampMs) <= GPS_STALE_MS &&
            gpsFix.accuracyM <= MAX_GPS_ACCURACY_M
        val obdSpeed = obdSnapshot?.speedKmh?.takeIf { it >= 0.0 }

        val (speedKmh, activeTag, usingGps) = selectSpeed(gpsFresh, gpsFix, obdSpeed)
        if (speedKmh == null) {
            return lastSnapshot
        }

        val currentGpsDistDelta = if (usingGps && gpsFix?.latitude != null && gpsFix.longitude != null) {
            val latPrev = prevGpsLat
            val lonPrev = prevGpsLon
            val d = if (latPrev != null && lonPrev != null) {
                haversineMeters(latPrev, lonPrev, gpsFix.latitude, gpsFix.longitude)
            } else 0.0
            prevGpsLat = gpsFix.latitude
            prevGpsLon = gpsFix.longitude
            d
        } else {
            null
        }

        if (gpsFresh && gpsFix?.altitudeM != null) {
            latestAltitudeM = gpsFix.altitudeM
        }

        when (state) {
            DragRunState.IDLE, DragRunState.FINISHED -> {
                prevSampleMs = timestampMs
                prevSpeedKmh = speedKmh
                emitSnapshot(activeTag, speedKmh, lastSnapshot.elapsedSec, lastSnapshot.statusHint)
                return lastSnapshot
            }
            DragRunState.ARMED -> {
                prevSampleMs = timestampMs
                prevSpeedKmh = speedKmh
                if (speedKmh <= STOP_THRESHOLD_KMH) {
                    state = DragRunState.STAGING
                    startAltitudeM = latestAltitudeM
                    emitSnapshot(activeTag, speedKmh, 0.0, "READY — Launch when safe to start timer automatically.")
                } else {
                    emitSnapshot(activeTag, speedKmh, 0.0, "Slow to a full stop (< 1.5 km/h) to stage.")
                }
                return lastSnapshot
            }
            DragRunState.STAGING -> {
                if (speedKmh >= LAUNCH_THRESHOLD_KMH) {
                    state = DragRunState.RUNNING
                    runStartMs = timestampMs
                    prevSampleMs = timestampMs
                    prevSpeedKmh = 0.0
                    prevDistanceM = 0.0
                    prevElapsedSec = 0.0
                    totalDistanceM = 0.0
                    rolloutCrossed = !useRollout
                    startAltitudeM = latestAltitudeM
                    peakSpeedKmh = speedKmh
                    maxRpm = obdSnapshot?.rpm
                    maxThrottlePct = obdSnapshot?.throttlePercent
                    // Immediately log sample 0 at launch
                    samples.add(
                        TelemetryLogSample(
                            timeSec = 0.0,
                            speedKmh = 0.0,
                            distanceM = 0.0,
                            accelG = 0.0,
                            rpm = obdSnapshot?.rpm,
                            throttlePct = obdSnapshot?.throttlePercent,
                            coolantC = obdSnapshot?.coolantTempC,
                            iatC = obdSnapshot?.intakeAirTempC,
                            mapKpa = obdSnapshot?.mapKpa,
                            mafGps = obdSnapshot?.mafGramsPerSec,
                            stftPct = obdSnapshot?.stftPercent,
                            source = activeTag,
                        )
                    )
                    // Proceed directly to record the launching sample delta if non-zero speed
                    return processRunningSample(timestampMs, speedKmh, null, obdSnapshot, activeTag)
                } else {
                    prevSampleMs = timestampMs
                    prevSpeedKmh = speedKmh
                    emitSnapshot(activeTag, speedKmh, 0.0, "STAGED — Holding at 0 km/h. Launch to trigger timer.")
                    return lastSnapshot
                }
            }
            DragRunState.RUNNING -> {
                return processRunningSample(timestampMs, speedKmh, currentGpsDistDelta, obdSnapshot, activeTag)
            }
        }
    }

    private fun processRunningSample(
        timestampMs: Long,
        speedKmh: Double,
        gpsDistDeltaM: Double?,
        obdSnapshot: VehicleHealthSnapshot?,
        activeTag: String,
    ): DragRunSnapshot {
        val rawDt = ((timestampMs - (prevSampleMs ?: timestampMs)) / 1000.0).coerceAtLeast(0.0)
        val dtSec = rawDt.coerceAtMost(MAX_SAMPLE_DT_SEC)
        prevSampleMs = timestampMs

        val avgSpeedMs = ((prevSpeedKmh + speedKmh) / 2.0) / 3.6
        val integratedDist = avgSpeedMs * dtSec
        val distDelta = if (gpsDistDeltaM != null && gpsDistDeltaM in 0.0..(integratedDist * 2.5 + 15.0)) {
            // Blend GPS haversine delta with velocity integration to suppress GPS jitter
            gpsDistDeltaM * 0.6 + integratedDist * 0.4
        } else {
            integratedDist
        }

        val rawElapsed = ((timestampMs - runStartMs) / 1000.0).coerceAtLeast(0.0)
        val newTotalDist = totalDistanceM + distDelta

        // Optional 1-foot rollout (0.3048 m): reset timer origin when 1ft mark is crossed
        var justCrossedRollout = false
        if (!rolloutCrossed && newTotalDist >= ROLLOUT_DISTANCE_M) {
            val crossFrac = ((ROLLOUT_DISTANCE_M - totalDistanceM) / distDelta.coerceAtLeast(0.001)).coerceIn(0.0, 1.0)
            val crossMs = runStartMs + (rawElapsed * crossFrac * 1000.0).toLong()
            runStartMs = crossMs
            rolloutCrossed = true
            justCrossedRollout = true
            prevDistanceM = 0.0
            totalDistanceM = (newTotalDist - ROLLOUT_DISTANCE_M).coerceAtLeast(0.0)
            prevElapsedSec = 0.0
        } else if (!rolloutCrossed) {
            prevDistanceM = totalDistanceM
            totalDistanceM = newTotalDist
        }

        val elapsedSec = if (rolloutCrossed) {
            ((timestampMs - runStartMs) / 1000.0).coerceAtLeast(0.0)
        } else {
            rawElapsed
        }

        // Acceleration in G
        val instantG = if (dtSec > 0.02) {
            (((speedKmh - prevSpeedKmh) / 3.6) / dtSec) / GRAVITY_MS2
        } else {
            smoothedAccelG
        }.coerceIn(-2.0, 2.5)
        smoothedAccelG = smoothedAccelG * 0.45 + instantG * 0.55

        if (rolloutCrossed) {
            val effectiveDist = if (justCrossedRollout) {
                totalDistanceM
            } else {
                totalDistanceM = totalDistanceM + distDelta
                totalDistanceM
            }

            updateSplits(
                t0 = prevElapsedSec,
                t1 = elapsedSec,
                v0 = prevSpeedKmh,
                v1 = speedKmh,
                d0 = prevDistanceM,
                d1 = effectiveDist,
            )

            peakSpeedKmh = maxOf(peakSpeedKmh, speedKmh)
            peakAccelG = maxOf(peakAccelG, smoothedAccelG)
            obdSnapshot?.rpm?.let { r -> maxRpm = maxOf(maxRpm ?: r, r) }
            obdSnapshot?.throttlePercent?.let { th -> maxThrottlePct = maxOf(maxThrottlePct ?: th, th) }

            val shouldSkipInitialDup = samples.size == 1 && elapsedSec == 0.0 && effectiveDist == 0.0 && !justCrossedRollout
            if (!shouldSkipInitialDup && samples.size < MAX_LOG_SAMPLES) {
                samples.add(
                    TelemetryLogSample(
                        timeSec = elapsedSec,
                        speedKmh = speedKmh,
                        distanceM = effectiveDist,
                        accelG = smoothedAccelG,
                        rpm = obdSnapshot?.rpm,
                        throttlePct = obdSnapshot?.throttlePercent,
                        coolantC = obdSnapshot?.coolantTempC,
                        iatC = obdSnapshot?.intakeAirTempC,
                        mapKpa = obdSnapshot?.mapKpa,
                        mafGps = obdSnapshot?.mafGramsPerSec,
                        stftPct = obdSnapshot?.stftPercent,
                        source = activeTag,
                    )
                )
            }

            prevDistanceM = effectiveDist
            prevElapsedSec = elapsedSec

            // Auto finish on quarter-mile completion
            splits.quarterMileSec?.let { qmSec ->
                state = DragRunState.FINISHED
                emitSnapshot(activeTag, speedKmh, qmSec, "Quarter-mile complete! Time slip ready.")
                prevSpeedKmh = speedKmh
                return lastSnapshot
            }
            // Auto timeout after 45s safety ceiling
            if (elapsedSec > MAX_RUN_DURATION_SEC) {
                state = DragRunState.FINISHED
                emitSnapshot(activeTag, speedKmh, elapsedSec, "Run auto-stopped at 45s ceiling.")
                prevSpeedKmh = speedKmh
                return lastSnapshot
            }
        }

        prevSpeedKmh = speedKmh
        val hint = if (!rolloutCrossed) "Crossing 1-ft rollout…" else "LIVE RUN — Keep accelerating through 1/4 mile or tap Stop."
        emitSnapshot(activeTag, speedKmh, elapsedSec, hint)
        return lastSnapshot
    }

    private fun updateSplits(
        t0: Double,
        t1: Double,
        v0: Double,
        v1: Double,
        d0: Double,
        d1: Double,
    ) {
        val z100 = splits.zeroTo100KmhSec ?: interpolateCrossing(t0, t1, v0, v1, 100.0)
        val z60m = splits.zeroTo60MphSec ?: interpolateCrossing(t0, t1, v0, v1, SPEED_60_MPH_KMH)
        if (tAt200KmhSec == null) tAt200KmhSec = interpolateCrossing(t0, t1, v0, v1, 200.0)
        if (tAt130MphSec == null) tAt130MphSec = interpolateCrossing(t0, t1, v0, v1, SPEED_130_MPH_KMH)
        val t200 = tAt200KmhSec
        val t130 = tAt130MphSec
        val roll100to200 = splits.hundredTo200KmhSec
            ?: if (z100 != null && t200 != null && t200 > z100) t200 - z100 else null
        val roll60to130 = splits.sixtyTo130MphSec
            ?: if (z60m != null && t130 != null && t130 > z60m) t130 - z60m else null

        splits = splits.copy(
            zeroTo60KmhSec = splits.zeroTo60KmhSec ?: interpolateCrossing(t0, t1, v0, v1, 60.0),
            zeroTo60MphSec = z60m,
            zeroTo100KmhSec = z100,
            sixtyFtSec = splits.sixtyFtSec ?: interpolateCrossing(t0, t1, d0, d1, DIST_60_FT_M),
            eighthMileSec = splits.eighthMileSec ?: interpolateCrossing(t0, t1, d0, d1, DIST_EIGHTH_MILE_M),
            eighthMileTrapKmh = splits.eighthMileTrapKmh ?: interpolateTrapSpeed(d0, d1, v0, v1, DIST_EIGHTH_MILE_M),
            quarterMileSec = splits.quarterMileSec ?: interpolateCrossing(t0, t1, d0, d1, DIST_QUARTER_MILE_M),
            quarterMileTrapKmh = splits.quarterMileTrapKmh ?: interpolateTrapSpeed(d0, d1, v0, v1, DIST_QUARTER_MILE_M),
            hundredTo200KmhSec = roll100to200,
            sixtyTo130MphSec = roll60to130,
        )
    }

    private fun interpolateCrossing(t0: Double, t1: Double, x0: Double, x1: Double, target: Double): Double? {
        if (x0 < target && x1 >= target && x1 > x0) {
            val frac = ((target - x0) / (x1 - x0)).coerceIn(0.0, 1.0)
            return t0 + (t1 - t0) * frac
        }
        return null
    }

    private fun interpolateTrapSpeed(d0: Double, d1: Double, v0: Double, v1: Double, targetDist: Double): Double? {
        if (d0 < targetDist && d1 >= targetDist && d1 > d0) {
            val frac = ((targetDist - d0) / (d1 - d0)).coerceIn(0.0, 1.0)
            return v0 + (v1 - v0) * frac
        }
        return null
    }

    private fun selectSpeed(
        gpsFresh: Boolean,
        gpsFix: GpsSpeedFix?,
        obdSpeed: Double?,
    ): Triple<Double?, String, Boolean> {
        val gpsSpeed = if (gpsFresh) gpsFix?.speedKmh?.coerceAtLeast(0.0) else null
        return when (sourceMode) {
            SpeedSourceMode.GPS_ONLY -> Triple(gpsSpeed, "GPS", gpsSpeed != null)
            SpeedSourceMode.OBD_ONLY -> Triple(obdSpeed, "OBD", false)
            SpeedSourceMode.FUSED -> when {
                gpsSpeed != null && obdSpeed != null -> {
                    // Prefer GPS speed (unbiased by tire wear/ratio), lightly damped with OBD
                    Triple(gpsSpeed * 0.8 + obdSpeed * 0.2, "GPS+OBD", true)
                }
                gpsSpeed != null -> Triple(gpsSpeed, "GPS", true)
                obdSpeed != null -> Triple(obdSpeed, "OBD", false)
                else -> Triple(null, "NONE", false)
            }
        }
    }

    private fun resolveSourceTag(hasGps: Boolean, hasObd: Boolean): String = when (sourceMode) {
        SpeedSourceMode.GPS_ONLY -> "GPS"
        SpeedSourceMode.OBD_ONLY -> "OBD"
        SpeedSourceMode.FUSED -> if (hasGps && hasObd) "GPS+OBD" else if (hasGps) "GPS" else "OBD"
    }

    private fun computeSlopePercent(): Double? {
        val startAlt = startAltitudeM ?: return null
        val endAlt = latestAltitudeM ?: return null
        if (totalDistanceM < 20.0) return null
        return (((endAlt - startAlt) / totalDistanceM) * 100.0).coerceIn(-25.0, 25.0)
    }

    private fun resetRunData() {
        runStartMs = 0L
        prevSampleMs = null
        prevSpeedKmh = 0.0
        prevDistanceM = 0.0
        prevElapsedSec = 0.0
        totalDistanceM = 0.0
        startAltitudeM = null
        latestAltitudeM = null
        prevGpsLat = null
        prevGpsLon = null
        smoothedAccelG = 0.0
        peakSpeedKmh = 0.0
        peakAccelG = 0.0
        maxRpm = null
        maxThrottlePct = null
        rolloutCrossed = false
        tAt130MphSec = null
        tAt200KmhSec = null
        splits = DragSplitTimes()
        samples.clear()
    }

    private fun emitSnapshot(activeSource: String, speedKmh: Double, elapsed: Double, hint: String) {
        lastSnapshot = DragRunSnapshot(
            state = state,
            sourceMode = sourceMode,
            activeSourceLabel = activeSource,
            useRollout = useRollout,
            isSimulated = isSimulated,
            elapsedSec = elapsed,
            currentSpeedKmh = speedKmh,
            distanceM = totalDistanceM,
            currentAccelG = smoothedAccelG,
            peakSpeedKmh = peakSpeedKmh,
            peakAccelG = peakAccelG,
            maxRpm = maxRpm,
            maxThrottlePct = maxThrottlePct,
            slopePercent = computeSlopePercent(),
            splits = splits,
            samples = samples.toList(),
            rolloutCrossed = rolloutCrossed,
            statusHint = hint,
        )
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return r * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }

    companion object {
        const val STOP_THRESHOLD_KMH = 1.5
        const val LAUNCH_THRESHOLD_KMH = 2.0
        const val SPEED_60_MPH_KMH = 96.56064
        const val SPEED_130_MPH_KMH = 209.21472
        const val ROLLOUT_DISTANCE_M = 0.3048
        const val DIST_60_FT_M = 18.288
        const val DIST_EIGHTH_MILE_M = 201.168
        const val DIST_QUARTER_MILE_M = 402.336
        const val GRAVITY_MS2 = 9.80665
        const val GPS_STALE_MS = 2_500L
        const val MAX_GPS_ACCURACY_M = 18f
        const val MAX_SAMPLE_DT_SEC = 1.5
        const val MAX_RUN_DURATION_SEC = 45.0
        const val MAX_LOG_SAMPLES = 1_200
    }
}
