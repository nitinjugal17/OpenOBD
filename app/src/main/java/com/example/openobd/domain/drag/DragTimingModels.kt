package com.example.openobd.domain.drag

import com.example.openobd.domain.anomaly.UnitSystem
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Serializable
enum class SpeedSourceMode(val label: String) {
    FUSED("GPS + OBD"),
    GPS_ONLY("GPS Only"),
    OBD_ONLY("OBD Speed"),
}

enum class DragRunState(val label: String) {
    IDLE("IDLE"),
    ARMED("ARMED"),
    STAGING("READY"),
    RUNNING("RUNNING"),
    FINISHED("COMPLETE"),
}

@Serializable
data class TelemetryLogSample(
    val timeSec: Double,
    val speedKmh: Double,
    val distanceM: Double,
    val accelG: Double,
    val rpm: Double? = null,
    val throttlePct: Double? = null,
    val coolantC: Double? = null,
    val iatC: Double? = null,
    val mapKpa: Double? = null,
    val mafGps: Double? = null,
    val stftPct: Double? = null,
    val source: String = "OBD",
)

data class GpsSpeedFix(
    val speedKmh: Double,
    val accuracyM: Float,
    val altitudeM: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timestampMs: Long,
)

data class DragSplitTimes(
    val zeroTo60KmhSec: Double? = null,
    val zeroTo100KmhSec: Double? = null,
    val zeroTo60MphSec: Double? = null,
    val sixtyFtSec: Double? = null,
    val eighthMileSec: Double? = null,
    val eighthMileTrapKmh: Double? = null,
    val quarterMileSec: Double? = null,
    val quarterMileTrapKmh: Double? = null,
    val hundredTo200KmhSec: Double? = null,
    val sixtyTo130MphSec: Double? = null,
)

data class DragRunSnapshot(
    val state: DragRunState = DragRunState.IDLE,
    val sourceMode: SpeedSourceMode = SpeedSourceMode.FUSED,
    val activeSourceLabel: String = "OBD",
    val useRollout: Boolean = false,
    val isSimulated: Boolean = false,
    val elapsedSec: Double = 0.0,
    val currentSpeedKmh: Double = 0.0,
    val distanceM: Double = 0.0,
    val currentAccelG: Double = 0.0,
    val peakSpeedKmh: Double = 0.0,
    val peakAccelG: Double = 0.0,
    val maxRpm: Double? = null,
    val maxThrottlePct: Double? = null,
    val slopePercent: Double? = null,
    val splits: DragSplitTimes = DragSplitTimes(),
    val samples: List<TelemetryLogSample> = emptyList(),
    val rolloutCrossed: Boolean = false,
    val statusHint: String = "Arm run when ready, then stop completely to stage.",
)

data class SavedDragRun(
    val id: Long,
    val timestampMs: Long,
    val vehicleLabel: String,
    val sourceMode: SpeedSourceMode,
    val usedRollout: Boolean,
    val isSimulated: Boolean,
    val zeroTo60KmhSec: Double?,
    val zeroTo100KmhSec: Double?,
    val zeroTo60MphSec: Double?,
    val sixtyFtSec: Double?,
    val eighthMileSec: Double?,
    val eighthMileTrapKmh: Double?,
    val quarterMileSec: Double?,
    val quarterMileTrapKmh: Double?,
    val peakSpeedKmh: Double,
    val peakAccelG: Double,
    val maxRpm: Double?,
    val slopePercent: Double?,
    val sampleCount: Int,
    val samples: List<TelemetryLogSample>,
) {
    fun buildTimeSlipText(unitSystem: UnitSystem): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timestampMs))
        val trapEighth = eighthMileTrapKmh?.let { formatSpeedVal(it, unitSystem) } ?: "--"
        val trapQuarter = quarterMileTrapKmh?.let { formatSpeedVal(it, unitSystem) } ?: "--"
        val peakStr = formatSpeedVal(peakSpeedKmh, unitSystem)
        val simNote = if (isSimulated) " [SAFETY SIMULATION]" else ""
        val rolloutNote = if (usedRollout) "1ft Rollout ON" else "No Rollout"
        return buildString {
            appendLine("=== OPENOBD AI DRAG TIME SLIP$simNote ===")
            appendLine("Vehicle: $vehicleLabel")
            appendLine("Date: $dateStr")
            appendLine("Source: ${sourceMode.label} | $rolloutNote")
            slopePercent?.let {
                val tag = if (abs(it) <= 1.0) "VALID" else "SLOPED"
                appendLine("Grade: ${String.format(Locale.US, "%+.2f%%", it)} ($tag)")
            }
            appendLine("---------------------------------------")
            appendLine("0-60 km/h : ${fmtSec(zeroTo60KmhSec)}")
            appendLine("0-60 mph  : ${fmtSec(zeroTo60MphSec)}")
            appendLine("0-100 km/h: ${fmtSec(zeroTo100KmhSec)}")
            appendLine("60 ft     : ${fmtSec(sixtyFtSec)}")
            appendLine("1/8 mile  : ${fmtSec(eighthMileSec)} @ $trapEighth")
            appendLine("1/4 mile  : ${fmtSec(quarterMileSec)} @ $trapQuarter")
            computeRollingSplitSec(100.0, 200.0)?.let { appendLine("100-200kph: ${fmtSec(it)}") }
            computeRollingSplitSec(96.56064, 209.21472)?.let { appendLine("60-130 mph: ${fmtSec(it)}") }
            appendLine("---------------------------------------")
            appendLine("Peak Speed: $peakStr")
            appendLine("Peak Accel: ${String.format(Locale.US, "%.2f G", peakAccelG)}")
            maxRpm?.let { appendLine("Max RPM   : ${it.toInt()} rpm") }
            appendLine("Samples   : $sampleCount")
        }.trimEnd()
    }

    fun computeRollingSplitSec(fromKmh: Double, toKmh: Double): Double? {
        if (samples.size < 2 || toKmh <= fromKmh) return null
        var tStart: Double? = null
        for (i in 1 until samples.size) {
            val s0 = samples[i - 1]
            val s1 = samples[i]
            if (tStart == null && s0.speedKmh < fromKmh && s1.speedKmh >= fromKmh && s1.speedKmh > s0.speedKmh) {
                val frac = ((fromKmh - s0.speedKmh) / (s1.speedKmh - s0.speedKmh)).coerceIn(0.0, 1.0)
                tStart = s0.timeSec + (s1.timeSec - s0.timeSec) * frac
            }
            if (tStart != null && s0.speedKmh < toKmh && s1.speedKmh >= toKmh && s1.speedKmh > s0.speedKmh) {
                val frac = ((toKmh - s0.speedKmh) / (s1.speedKmh - s0.speedKmh)).coerceIn(0.0, 1.0)
                val tEnd = s0.timeSec + (s1.timeSec - s0.timeSec) * frac
                return (tEnd - tStart).takeIf { it > 0.05 }
            }
        }
        return null
    }

    fun buildCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("time_s,speed_kmh,speed_mph,distance_m,accel_g,rpm,throttle_pct,coolant_c,iat_c,map_kpa,maf_gps,stft_pct,source")
        for (s in samples) {
            sb.append(String.format(Locale.US, "%.3f,", s.timeSec))
            sb.append(String.format(Locale.US, "%.2f,", s.speedKmh))
            sb.append(String.format(Locale.US, "%.2f,", s.speedKmh * 0.621371))
            sb.append(String.format(Locale.US, "%.2f,", s.distanceM))
            sb.append(String.format(Locale.US, "%.3f,", s.accelG))
            sb.append(s.rpm?.let { String.format(Locale.US, "%.0f", it) }.orEmpty()).append(',')
            sb.append(s.throttlePct?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()).append(',')
            sb.append(s.coolantC?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()).append(',')
            sb.append(s.iatC?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()).append(',')
            sb.append(s.mapKpa?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()).append(',')
            sb.append(s.mafGps?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()).append(',')
            sb.append(s.stftPct?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()).append(',')
            sb.appendLine(s.source)
        }
        return sb.toString()
    }

    companion object {
        fun fmtSec(sec: Double?): String = sec?.let { String.format(Locale.US, "%.2f s", it) } ?: "--"

        private fun formatSpeedVal(kmh: Double, unitSystem: UnitSystem): String =
            if (unitSystem == UnitSystem.METRIC) {
                String.format(Locale.US, "%.1f km/h", kmh)
            } else {
                String.format(Locale.US, "%.1f mph", kmh * 0.621371)
            }
    }
}
