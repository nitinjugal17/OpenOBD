package com.example.openobd.domain.anomaly

import java.util.ArrayDeque

/**
 * Single time-series sample for the 60-second rolling motorsport telemetry charts.
 * Boost/vacuum is derived from OBD-II Intake MAP (010B) relative to standard sea-level
 * atmospheric pressure (101.325 kPa): negative = vacuum, positive = boost.
 */
data class RollingTrendPoint(
    val timestampMs: Long,
    val rpm: Double? = null,
    val mapKpa: Double? = null,
    val coolantTempC: Double? = null,
) {
    val boostKpa: Double?
        get() = mapKpa?.let { it - ATMOSPHERIC_KPA }

    val boostBar: Double?
        get() = boostKpa?.let { it / 100.0 }

    val boostPsi: Double?
        get() = boostKpa?.let { it * KPA_TO_PSI }

    companion object {
        const val ATMOSPHERIC_KPA = 101.325
        const val KPA_TO_PSI = 0.145038
    }
}

data class SeriesStats(
    val min: Double,
    val avg: Double,
    val max: Double,
)

/**
 * Maintains an exact 60-second rolling window of real OBD-II samples for RPM, Boost/Vacuum,
 * and Coolant Temperature graphs.
 */
class RollingTrendBuffer(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxSamples: Int = MAX_SAMPLES,
) {
    private val buffer = ArrayDeque<RollingTrendPoint>()

    fun reset() {
        buffer.clear()
    }

    fun ingest(snapshot: VehicleHealthSnapshot): List<RollingTrendPoint> {
        val point = RollingTrendPoint(
            timestampMs = snapshot.timestampMs,
            rpm = snapshot.rpm,
            mapKpa = snapshot.mapKpa,
            coolantTempC = snapshot.coolantTempC,
        )
        // Only add when at least one plotted metric is present
        if (point.rpm != null || point.mapKpa != null || point.coolantTempC != null) {
            buffer.addLast(point)
        }
        val cutoff = snapshot.timestampMs - windowMs
        while (buffer.isNotEmpty() && buffer.first().timestampMs < cutoff) {
            buffer.removeFirst()
        }
        while (buffer.size > maxSamples) {
            buffer.removeFirst()
        }
        return buffer.toList()
    }

    fun snapshot(): List<RollingTrendPoint> = buffer.toList()

    companion object {
        const val DEFAULT_WINDOW_MS = 60_000L
        const val MAX_SAMPLES = 360

        fun computeStats(values: List<Double>): SeriesStats? {
            if (values.isEmpty()) return null
            var min = values[0]
            var max = values[0]
            var sum = 0.0
            for (v in values) {
                if (v < min) min = v
                if (v > max) max = v
                sum += v
            }
            return SeriesStats(min = min, avg = sum / values.size, max = max)
        }

        /**
         * Returns the index of the sample whose timestamp is closest to [targetTimestampMs],
         * or null when [points] is empty. Used to lock chart scrubbers to a specific moment
         * even while live samples continue to roll in.
         */
        fun nearestIndexForTimestamp(points: List<RollingTrendPoint>, targetTimestampMs: Long): Int? {
            if (points.isEmpty()) return null
            var bestIdx = 0
            var bestDiff = kotlin.math.abs(points[0].timestampMs - targetTimestampMs)
            for (i in 1 until points.size) {
                val diff = kotlin.math.abs(points[i].timestampMs - targetTimestampMs)
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestIdx = i
                }
            }
            return bestIdx
        }

        /**
         * Computes the difference between the latest value and the window mean, returning null
         * when fewer than two values exist.
         */
        fun deltaFromAverage(values: List<Double>): Double? {
            if (values.size < 2) return null
            val stats = computeStats(values) ?: return null
            return values.last() - stats.avg
        }
    }
}
