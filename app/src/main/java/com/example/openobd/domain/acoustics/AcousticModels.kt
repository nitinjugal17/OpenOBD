package com.example.openobd.domain.acoustics

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AcousticZone(
    val shortLabel: String,
    val displayName: String,
    val areaGroup: String,
    val mapX: Float, // normalized 0..1 on top-down vehicle silhouette
    val mapY: Float, // normalized 0..1 (0 = front bumper, 1 = rear bumper)
) {
    ENGINE_BAY("Engine", "Engine Bay", "Under Hood", 0.50f, 0.20f),
    FRONT_LEFT_WHEEL("FL Wheel", "Front-Left Wheel / Suspension", "Exterior", 0.14f, 0.27f),
    FRONT_RIGHT_WHEEL("FR Wheel", "Front-Right Wheel / Suspension", "Exterior", 0.86f, 0.27f),
    CABIN_FRONT("Cabin F", "Cabin Front (Dash / Firewall)", "Interior", 0.50f, 0.45f),
    CABIN_REAR("Cabin R", "Cabin Rear (Seats / Trunk)", "Interior", 0.50f, 0.68f),
    REAR_LEFT_WHEEL("RL Wheel", "Rear-Left Wheel / Brake", "Exterior", 0.14f, 0.74f),
    REAR_RIGHT_WHEEL("RR Wheel", "Rear-Right Wheel / Brake", "Exterior", 0.86f, 0.74f),
    EXHAUST_EXTERIOR("Exhaust", "Exhaust & Rear Exterior", "Exterior", 0.50f, 0.90f),
}

enum class DriveCondition(val label: String, val shortLabel: String) {
    IDLE_STATIONARY("Idle / Not Driving", "Idle"),
    CRUISING("Cruising", "Cruise"),
    ACCELERATING("Accelerating", "Accel"),
    BRAKING("Braking", "Brake"),
}

enum class MicSourceType(val label: String) {
    BUILTIN("Built-in Mic"),
    BLUETOOTH_WIRELESS("Wireless BT Mic"),
    USB_EXTERNAL("USB External Mic"),
    WIRED_HEADSET("Wired / Lapel Mic"),
    OTHER("External Mic"),
}

data class AudioInputDeviceInfo(
    val id: Int,
    val name: String,
    val type: MicSourceType,
    val address: String = "",
    val assignedZone: AcousticZone = AcousticZone.CABIN_FRONT,
    val isSelected: Boolean = false,
    val isActive: Boolean = false,
    val lastSplDb: Double? = null,
    val statusNote: String = "Ready",
)

enum class AcousticBand(
    val shortLabel: String,
    val title: String,
    val minHz: Double,
    val maxHz: Double,
) {
    SUB_EXHAUST("20-100", "Sub / Exhaust", 20.0, 100.0),
    ENGINE_KNOCK("100-300", "Engine / Knock", 100.0, 300.0),
    BEARING_DRIVE("300-700", "Bearing / Drive", 300.0, 700.0),
    VALVE_INJECTOR("0.7-1.5k", "Valve / Injector", 700.0, 1500.0),
    BELT_SQUEAL("1.5-3.2k", "Belt / Squeal", 1500.0, 3200.0),
    TURBO_WHINE("3.2-5.5k", "Turbo / Whine", 3200.0, 5500.0),
    AIR_HISS("5.5-8k", "Air / Hiss", 5500.0, 8000.0),
}

enum class ZoneSeverity(val label: String) {
    QUIET("QUIET"),
    NORMAL("NORMAL"),
    ELEVATED("ELEVATED"),
    ABNORMAL("ABNORMAL"),
}

enum class FindingSeverity(val label: String, val weight: Int) {
    INFO("INFO", 0),
    WATCH("WATCH", 1),
    WARNING("WARNING", 2),
    CRITICAL("CRITICAL", 3),
}

@Serializable
data class AcousticFrame(
    val timestampMs: Long,
    val deviceId: Int,
    val deviceName: String,
    val zone: String,
    val driveCondition: String,
    val rmsDbfs: Double,
    val peakDbfs: Double,
    val estimatedSplDb: Double,
    val crestFactorDb: Double,
    val dominantFreqHz: Double,
    val spectralCentroidHz: Double,
    val bandLevels: List<Double>, // 7 values normalized 0.0..1.0
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val isSimulated: Boolean = false,
)

@Serializable
data class ZoneNoiseSummary(
    val zoneName: String,
    val driveConditionName: String,
    val sampleCount: Int,
    val avgSplDb: Double,
    val peakSplDb: Double,
    val avgCrestDb: Double,
    val dominantFreqHz: Double,
    val avgBandLevels: List<Double>,
    val severityName: String,
    val avgRpm: Double? = null,
    val avgSpeedKmh: Double? = null,
) {
    val zone: AcousticZone get() = AcousticZone.entries.firstOrNull { it.name == zoneName } ?: AcousticZone.CABIN_FRONT
    val driveCondition: DriveCondition get() = DriveCondition.entries.firstOrNull { it.name == driveConditionName } ?: DriveCondition.IDLE_STATIONARY
    val severity: ZoneSeverity get() = ZoneSeverity.entries.firstOrNull { it.name == severityName } ?: ZoneSeverity.NORMAL
}

@Serializable
data class AcousticFaultFinding(
    val id: String,
    val title: String,
    val severityName: String,
    val zoneName: String,
    val driveConditionName: String,
    val likelyCause: String,
    val evidenceSummary: String,
    val inspectionSteps: List<String>,
    val recommendedFix: String,
    val confidencePct: Int,
) {
    val severity: FindingSeverity get() = FindingSeverity.entries.firstOrNull { it.name == severityName } ?: FindingSeverity.WATCH
    val zone: AcousticZone get() = AcousticZone.entries.firstOrNull { it.name == zoneName } ?: AcousticZone.ENGINE_BAY
    val driveCondition: DriveCondition get() = DriveCondition.entries.firstOrNull { it.name == driveConditionName } ?: DriveCondition.IDLE_STATIONARY
}

@Serializable
data class AcousticDiagnosticReport(
    val generatedAtMs: Long,
    val vehicleLabel: String,
    val overallScore: Int, // 0..100
    val totalSamples: Int,
    val zonesMapped: Int,
    val microphonesUsed: List<String>,
    val isSimulated: Boolean,
    val summaryHeadline: String,
    val zoneSummaries: List<ZoneNoiseSummary>,
    val findings: List<AcousticFaultFinding>,
) {
    fun buildShareText(): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(generatedAtMs))
        val simTag = if (isSimulated) " [SAFETY SIMULATION]" else ""
        return buildString {
            appendLine("=== OPENOBD AI ACOUSTIC NOISE REPORT$simTag ===")
            appendLine("Vehicle: $vehicleLabel")
            appendLine("Date: $dateStr")
            appendLine("NVH Health Score: $overallScore / 100")
            appendLine("Zones Mapped: $zonesMapped / ${AcousticZone.entries.size} | Samples: $totalSamples")
            appendLine("Microphones: ${microphonesUsed.joinToString(", ").ifBlank { "None" }}")
            appendLine("Summary: $summaryHeadline")
            appendLine("--------------------------------------------")
            if (findings.isEmpty()) {
                appendLine("No abnormal acoustic faults detected across mapped zones.")
            } else {
                appendLine("DETECTED ISSUES (${findings.size}):")
                findings.forEachIndexed { idx, f ->
                    appendLine("${idx + 1}. [${f.severity.label}] ${f.title} (${f.zone.displayName} · ${f.driveCondition.shortLabel})")
                    appendLine("   Cause: ${f.likelyCause}")
                    appendLine("   Evidence: ${f.evidenceSummary} (${f.confidencePct}% match)")
                    appendLine("   Fix: ${f.recommendedFix}")
                }
            }
            appendLine("--------------------------------------------")
            appendLine("ZONE MEASUREMENTS:")
            zoneSummaries.forEach { z ->
                appendLine(
                    String.format(
                        Locale.US,
                        "- %s [%s]: avg %.1f dB / peak %.1f dB · dom %.0f Hz · %s",
                        z.zone.displayName,
                        z.driveCondition.shortLabel,
                        z.avgSplDb,
                        z.peakSplDb,
                        z.dominantFreqHz,
                        z.severity.label,
                    )
                )
            }
        }.trimEnd()
    }

    fun buildCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("zone,drive_condition,samples,avg_spl_db,peak_spl_db,avg_crest_db,dominant_hz,severity,avg_rpm,avg_speed_kmh")
        for (z in zoneSummaries) {
            sb.append(z.zone.displayName).append(',')
            sb.append(z.driveCondition.shortLabel).append(',')
            sb.append(z.sampleCount).append(',')
            sb.append(String.format(Locale.US, "%.1f", z.avgSplDb)).append(',')
            sb.append(String.format(Locale.US, "%.1f", z.peakSplDb)).append(',')
            sb.append(String.format(Locale.US, "%.1f", z.avgCrestDb)).append(',')
            sb.append(String.format(Locale.US, "%.0f", z.dominantFreqHz)).append(',')
            sb.append(z.severity.label).append(',')
            sb.append(z.avgRpm?.let { String.format(Locale.US, "%.0f", it) }.orEmpty()).append(',')
            sb.appendLine(z.avgSpeedKmh?.let { String.format(Locale.US, "%.1f", it) }.orEmpty())
        }
        return sb.toString()
    }
}

data class AcousticAnalyzerUiState(
    val hasMicPermission: Boolean = false,
    val isCapturing: Boolean = false,
    val isSimulating: Boolean = false,
    val parallelActiveCount: Int = 0,
    val statusMessage: String = "Select microphone(s) and vehicle zone to begin acoustic mapping.",
    val availableMics: List<AudioInputDeviceInfo> = emptyList(),
    val selectedZone: AcousticZone = AcousticZone.ENGINE_BAY,
    val driveCondition: DriveCondition = DriveCondition.IDLE_STATIONARY,
    val autoDetectDriveCondition: Boolean = true,
    val liveFramesByDevice: Map<Int, AcousticFrame> = emptyMap(),
    val latestFrame: AcousticFrame? = null,
    val zoneSummaries: List<ZoneNoiseSummary> = emptyList(),
    val findings: List<AcousticFaultFinding> = emptyList(),
    val report: AcousticDiagnosticReport? = null,
    val totalSamplesLogged: Int = 0,
)
