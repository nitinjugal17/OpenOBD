package com.example.openobd.domain.dyno

import com.example.openobd.domain.anomaly.UnitSystem
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
enum class DynoDrivetrain(val label: String, val defaultLossPct: Double) {
    FWD("FWD", 12.0),
    RWD("RWD", 15.0),
    AWD("AWD", 22.0),
    EV("EV", 8.0),
    CUSTOM("Custom", 15.0),
}

enum class DynoAxisMode(val label: String) {
    RPM("vs RPM"),
    SPEED("vs Speed"),
}

@Serializable
data class DynoVehicleConfig(
    val curbWeightKg: Double = 1450.0,
    val occupantCargoKg: Double = 85.0,
    val drivetrain: DynoDrivetrain = DynoDrivetrain.FWD,
    val customLossPct: Double = 15.0,
    val dragCoefficientCd: Double = 0.30,
    val frontalAreaM2: Double = 2.25,
    val rollingResistanceCrr: Double = 0.015,
    val ambientTempC: Double = 20.0,
    val elevationM: Double = 0.0,
    val includeRotationalInertia: Boolean = true,
    val useSaeCorrection: Boolean = true,
    val smoothingWindow: Int = 3,
    val engineDisplacementL: Double = 2.0,
) {
    val totalWeightKg: Double get() = (curbWeightKg + occupantCargoKg).coerceAtLeast(350.0)
    val totalWeightLb: Double get() = totalWeightKg * 2.20462262
    val effectiveLossPct: Double
        get() = (if (drivetrain == DynoDrivetrain.CUSTOM) customLossPct else drivetrain.defaultLossPct)
            .coerceIn(0.0, 40.0)

    fun normalized(): DynoVehicleConfig = copy(
        curbWeightKg = curbWeightKg.coerceIn(450.0, 4000.0),
        occupantCargoKg = occupantCargoKg.coerceIn(0.0, 600.0),
        customLossPct = customLossPct.coerceIn(0.0, 40.0),
        dragCoefficientCd = dragCoefficientCd.coerceIn(0.15, 0.70),
        frontalAreaM2 = frontalAreaM2.coerceIn(1.0, 5.0),
        rollingResistanceCrr = rollingResistanceCrr.coerceIn(0.006, 0.035),
        ambientTempC = ambientTempC.coerceIn(-25.0, 55.0),
        elevationM = elevationM.coerceIn(-100.0, 4500.0),
        smoothingWindow = smoothingWindow.coerceIn(1, 7),
        engineDisplacementL = engineDisplacementL.coerceIn(0.6, 8.0),
    )

    companion object {
        val DEFAULT = DynoVehicleConfig()
    }
}

enum class DynoVehiclePreset(
    val title: String,
    val subtitle: String,
    val config: DynoVehicleConfig,
) {
    COMPACT_TURBO(
        title = "Hot Hatch",
        subtitle = "1320 kg · FWD · 1.6L",
        config = DynoVehicleConfig(
            curbWeightKg = 1320.0,
            occupantCargoKg = 80.0,
            drivetrain = DynoDrivetrain.FWD,
            dragCoefficientCd = 0.30,
            frontalAreaM2 = 2.15,
            rollingResistanceCrr = 0.014,
            engineDisplacementL = 1.6,
        ),
    ),
    INDIAN_HATCH(
        title = "Turbo Hatch (IN)",
        subtitle = "1080 kg · FWD · 1.2L",
        config = DynoVehicleConfig(
            curbWeightKg = 1080.0,
            occupantCargoKg = 75.0,
            drivetrain = DynoDrivetrain.FWD,
            dragCoefficientCd = 0.31,
            frontalAreaM2 = 2.08,
            rollingResistanceCrr = 0.015,
            engineDisplacementL = 1.2,
        ),
    ),
    SPORTS_COUPE(
        title = "Sports Coupe",
        subtitle = "1520 kg · RWD · 3.0L",
        config = DynoVehicleConfig(
            curbWeightKg = 1520.0,
            occupantCargoKg = 85.0,
            drivetrain = DynoDrivetrain.RWD,
            dragCoefficientCd = 0.28,
            frontalAreaM2 = 2.12,
            rollingResistanceCrr = 0.013,
            engineDisplacementL = 3.0,
        ),
    ),
    AWD_SEDAN(
        title = "AWD Sedan",
        subtitle = "1680 kg · AWD · 2.0L",
        config = DynoVehicleConfig(
            curbWeightKg = 1680.0,
            occupantCargoKg = 85.0,
            drivetrain = DynoDrivetrain.AWD,
            dragCoefficientCd = 0.27,
            frontalAreaM2 = 2.28,
            rollingResistanceCrr = 0.014,
            engineDisplacementL = 2.0,
        ),
    ),
    SUV_4X4(
        title = "SUV / 4x4",
        subtitle = "1980 kg · AWD · 2.5L",
        config = DynoVehicleConfig(
            curbWeightKg = 1980.0,
            occupantCargoKg = 95.0,
            drivetrain = DynoDrivetrain.AWD,
            dragCoefficientCd = 0.36,
            frontalAreaM2 = 2.85,
            rollingResistanceCrr = 0.018,
            engineDisplacementL = 2.5,
        ),
    ),
}

object DynoConfigCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(config: DynoVehicleConfig): String = json.encodeToString(config.normalized())

    fun decode(raw: String?): DynoVehicleConfig {
        if (raw.isNullOrBlank()) return DynoVehicleConfig.DEFAULT
        return runCatching { json.decodeFromString<DynoVehicleConfig>(raw).normalized() }
            .getOrDefault(DynoVehicleConfig.DEFAULT)
    }
}

data class DynoCurvePoint(
    val timeSec: Double,
    val speedKmh: Double,
    val rpm: Double?,
    val accelG: Double,
    val wheelHp: Double,
    val crankHp: Double,
    val wheelKw: Double,
    val crankKw: Double,
    val wheelTorqueFtLb: Double?,
    val crankTorqueFtLb: Double?,
    val wheelTorqueNm: Double?,
    val crankTorqueNm: Double?,
    val aeroLossHp: Double,
    val rollingLossHp: Double,
)

data class DynoDragEstimate(
    val quarterMileTrapWhp: Double?,
    val quarterMileTrapBhp: Double?,
    val quarterMileEtWhp: Double?,
    val quarterMileEtBhp: Double?,
    val zeroTo100AvgWhp: Double?,
    val zeroTo100PeakEstWhp: Double?,
)

data class DynoRunResult(
    val label: String,
    val vehicleLabel: String,
    val timestampMs: Long,
    val isSimulated: Boolean,
    val sourceLabel: String,
    val slopePercent: Double?,
    val config: DynoVehicleConfig,
    val airDensityKgM3: Double,
    val barometricKpa: Double,
    val saeCorrectionFactor: Double,
    val curvePoints: List<DynoCurvePoint>,
    val rpmPoints: List<DynoCurvePoint>,
    val peakWheelHp: Double,
    val peakWheelHpRpm: Double?,
    val peakWheelHpSpeedKmh: Double?,
    val peakCrankHp: Double,
    val peakWheelKw: Double,
    val peakWheelTorqueNm: Double?,
    val peakWheelTorqueFtLb: Double?,
    val peakWheelTorqueRpm: Double?,
    val peakWheelTorqueSpeedKmh: Double?,
    val peakCrankTorqueNm: Double?,
    val peakCrankTorqueFtLb: Double?,
    val powerToWeightHpPerTon: Double,
    val dragEstimate: DynoDragEstimate,
    val hasRpmData: Boolean,
    val dataQualityNote: String,
) {
    fun buildShareSheetText(unitSystem: UnitSystem): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timestampMs))
        val simTag = if (isSimulated) " [SAFETY SIMULATION]" else ""
        val weightStr = if (unitSystem == UnitSystem.METRIC) {
            "${config.totalWeightKg.toInt()} kg"
        } else {
            "${config.totalWeightLb.toInt()} lb"
        }
        val tqPeak = if (unitSystem == UnitSystem.METRIC) {
            peakWheelTorqueNm?.let { "${String.format(Locale.US, "%.0f", it)} Nm" } ?: "--"
        } else {
            peakWheelTorqueFtLb?.let { "${String.format(Locale.US, "%.0f", it)} lb-ft" } ?: "--"
        }
        val tqAt = peakWheelTorqueRpm?.let { " @ ${it.toInt()} RPM" }.orEmpty()
        val hpAt = peakWheelHpRpm?.let { " @ ${it.toInt()} RPM" }.orEmpty()
        return buildString {
            appendLine("=== OPENOBD AI VIRTUAL DYNO SHEET$simTag ===")
            appendLine("Run    : $label")
            appendLine("Vehicle: $vehicleLabel ($weightStr · ${config.drivetrain.label} ${config.effectiveLossPct.toInt()}% loss)")
            appendLine("Date   : $dateStr")
            appendLine("Source : $sourceLabel | SAE CF: ${String.format(Locale.US, "%.3f", saeCorrectionFactor)}")
            appendLine("--------------------------------------------")
            appendLine("Peak WHP   : ${String.format(Locale.US, "%.1f", peakWheelHp)} whp (${String.format(Locale.US, "%.1f", peakWheelKw)} kW)$hpAt")
            appendLine("Est. Crank : ${String.format(Locale.US, "%.1f", peakCrankHp)} bhp")
            appendLine("Peak Torque: $tqPeak$tqAt")
            appendLine("Power/Wt   : ${String.format(Locale.US, "%.1f", powerToWeightHpPerTon)} whp/tonne")
            dragEstimate.quarterMileTrapWhp?.let {
                appendLine("1/4 Trap Est: ${String.format(Locale.US, "%.1f", it)} whp")
            }
            dragEstimate.quarterMileEtWhp?.let {
                appendLine("1/4 ET Est  : ${String.format(Locale.US, "%.1f", it)} whp")
            }
            appendLine("Note: $dataQualityNote")
        }.trimEnd()
    }
}
