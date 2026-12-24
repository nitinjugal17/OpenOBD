package com.example.openobd.domain.dyno

import com.example.openobd.domain.anomaly.UnitSystem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class DrumDynoReportMetadata(
    val vehicleTitle: String,
    val engineDisplacementL: Double,
    val fuelProfileLabel: String,
    val drivetrainLabel: String,
    val drivetrainLossPct: Double,
    val totalWeightKg: Double,
    val saeCorrectionEnabled: Boolean,
    val unitSystem: UnitSystem,
    val modeLabel: String,
    val isSimulated: Boolean,
    val exportedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Pure-Kotlin CSV formatter and safe filename builder for simulated/live drum dyno reports.
 * Zero Android dependencies so report formatting is fully JVM unit-testable.
 */
object SimulatedDynoReportExporter {

    fun buildSafeFileName(
        vehicleTitle: String,
        extension: String,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val safeVehicle = vehicleTitle
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "vehicle" }
        val safeExt = extension.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "").ifBlank { "csv" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(exportedAtMs))
        return "openobd_drum_dyno_${safeVehicle}_${stamp}.$safeExt"
    }

    fun formatCsv(
        summary: DrumDynoCurveSummary,
        metadata: DrumDynoReportMetadata,
        baseline: DrumDynoCurveSummary? = null,
    ): String {
        val sb = StringBuilder()
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(metadata.exportedAtMs))
        val simTag = if (metadata.isSimulated || summary.isSimulated) "true" else "false"

        sb.appendLine("# OpenOBD AI Virtual Drum Dyno Report")
        sb.appendLine("# Vehicle: ${csvCommentSafe(metadata.vehicleTitle)}")
        sb.appendLine("# Exported: $dateStr")
        sb.appendLine("# Mode: ${csvCommentSafe(metadata.modeLabel)} | Simulated: $simTag")
        sb.appendLine(
            String.format(
                Locale.US,
                "# Engine: %.1fL %s | Drivetrain: %s (%.1f%% loss) | Weight: %.0f kg | SAE: %s",
                metadata.engineDisplacementL,
                csvCommentSafe(metadata.fuelProfileLabel),
                csvCommentSafe(metadata.drivetrainLabel),
                metadata.drivetrainLossPct,
                metadata.totalWeightKg,
                if (metadata.saeCorrectionEnabled) "ON" else "OFF",
            )
        )
        sb.appendLine(
            String.format(
                Locale.US,
                "# Peaks: %.1f WHP @ %.0f RPM | %.1f Nm (%.1f lb-ft) @ %.0f RPM | %.1f Crank BHP",
                summary.peakWheelHp,
                summary.peakWheelHpRpm,
                summary.peakWheelTorqueNm,
                summary.peakWheelTorqueFtLb,
                summary.peakWheelTorqueRpm,
                summary.peakCrankHp,
            )
        )
        sb.appendLine("rpm,load_pct,ve_pct,wheel_hp,crank_hp,wheel_kw,wheel_torque_nm,crank_torque_nm,wheel_torque_ftlb,crank_torque_ftlb,baseline_wheel_hp,baseline_torque_nm,mode,is_simulated")

        val basePoints = baseline?.points.orEmpty()
        for (pt in summary.points) {
            val baseMatch = if (basePoints.isNotEmpty()) {
                basePoints.minByOrNull { abs(it.rpm - pt.rpm) }
                    ?.takeIf { abs(it.rpm - pt.rpm) <= 350.0 }
            } else null

            sb.append(String.format(Locale.US, "%.0f", pt.rpm)).append(',')
            sb.append(String.format(Locale.US, "%.1f", pt.loadPct)).append(',')
            sb.append(String.format(Locale.US, "%.1f", pt.vePct)).append(',')
            sb.append(String.format(Locale.US, "%.2f", pt.wheelHp)).append(',')
            sb.append(String.format(Locale.US, "%.2f", pt.crankHp)).append(',')
            sb.append(String.format(Locale.US, "%.2f", pt.wheelKw)).append(',')
            sb.append(String.format(Locale.US, "%.2f", pt.wheelTorqueNm)).append(',')
            sb.append(String.format(Locale.US, "%.2f", pt.crankTorqueNm)).append(',')
            sb.append(String.format(Locale.US, "%.2f", pt.wheelTorqueFtLb)).append(',')
            sb.append(String.format(Locale.US, "%.2f", pt.crankTorqueFtLb)).append(',')
            sb.append(baseMatch?.let { String.format(Locale.US, "%.2f", it.wheelHp) }.orEmpty()).append(',')
            sb.append(baseMatch?.let { String.format(Locale.US, "%.2f", it.wheelTorqueNm) }.orEmpty()).append(',')
            sb.append(escapeCsvField(metadata.modeLabel)).append(',')
            sb.appendLine(simTag)
        }
        return sb.toString()
    }

    private fun csvCommentSafe(raw: String): String =
        raw.replace('\n', ' ').replace('\r', ' ').trim()

    private fun escapeCsvField(raw: String): String {
        val clean = raw.replace('\n', ' ').replace('\r', ' ')
        return if (clean.contains(',') || clean.contains('"')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
