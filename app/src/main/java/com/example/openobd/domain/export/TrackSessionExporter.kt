package com.example.openobd.domain.export

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.drag.TelemetryLogSample
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.dyno.PowerEstimationMode
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.domain.egt.EgtFuelType
import com.example.openobd.domain.egt.EgtPeakSummary
import com.example.openobd.domain.egt.EgtTelemetrySample
import com.example.openobd.domain.egt.TurbineCalculatorConfig
import com.example.openobd.domain.gforce.GForceCalibration
import com.example.openobd.domain.gforce.GForceFilterMode
import com.example.openobd.domain.gforce.GForceMountMode
import com.example.openobd.domain.gforce.GForcePeakEnvelope
import com.example.openobd.domain.gforce.GForceProcessor
import com.example.openobd.domain.gforce.GForceSample
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

enum class TrackExportDataset(val slug: String, val label: String) {
    LIVE_DYNO("dyno", "Live Dyno"),
    DRAG_RUNS("runs", "Telemetry Runs"),
    G_FORCE_SESSION("gforce", "G-Force Session"),
    EGT_SESSION("egt", "EGT & Turbine"),
    TRACK_BUNDLE("track_bundle", "Combined Track Bundle"),
}

/**
 * Bounded session log buffer for G-force samples so an entire track session
 * (up to 2,000 points) can be exported even though the live chart shows a shorter window.
 */
class GForceLogBuffer(private val maxSamples: Int = 2_000) {
    private val lock = Any()
    private val samples = ArrayDeque<GForceSample>()

    fun reset() = synchronized(lock) { samples.clear() }

    fun ingest(sample: GForceSample): Int = synchronized(lock) {
        samples.addLast(sample)
        while (samples.size > maxSamples) samples.removeFirst()
        samples.size
    }

    fun snapshot(): List<GForceSample> = synchronized(lock) { samples.toList() }

    fun size(): Int = synchronized(lock) { samples.size }
}

// --- Serializable JSON Schemas for Desktop Track Analysis ---

@Serializable
data class JsonLiveDynoExport(
    val schemaVersion: Int = 1,
    val dataset: String = "live_dyno",
    val exportedAtIso: String,
    val vehicle: String,
    val unitSystem: String,
    val fuelProfile: String,
    val estimationMode: String,
    val config: JsonDynoConfig,
    val peaks: JsonDynoPeaks,
    val samples: List<JsonLiveDynoSample>,
)

@Serializable
data class JsonDynoConfig(
    val curbWeightKg: Double,
    val occupantCargoKg: Double,
    val totalWeightKg: Double,
    val drivetrain: String,
    val drivetrainLossPct: Double,
    val dragCoefficientCd: Double,
    val frontalAreaM2: Double,
    val rollingResistanceCrr: Double,
    val ambientTempC: Double,
    val elevationM: Double,
)

@Serializable
data class JsonDynoPeaks(
    val peakWheelHp: Double,
    val peakWheelHpRpm: Double? = null,
    val peakCrankHp: Double,
    val peakWheelTorqueNm: Double,
    val peakWheelTorqueFtLb: Double,
    val peakWheelTorqueRpm: Double? = null,
    val peakMafGps: Double,
    val peakWhpPerTon: Double,
)

@Serializable
data class JsonLiveDynoSample(
    val timestampMs: Long,
    val timestampIso: String,
    val elapsedSec: Double,
    val rpm: Double,
    val speedKmh: Double? = null,
    val mafGps: Double,
    val throttlePct: Double? = null,
    val engineLoadPct: Double? = null,
    val wheelHp: Double,
    val wheelKw: Double,
    val crankHp: Double,
    val wheelTorqueNm: Double,
    val wheelTorqueFtLb: Double,
    val crankTorqueNm: Double,
    val accelG: Double? = null,
    val aeroLossHp: Double,
    val rollingLossHp: Double,
    val effectiveAfr: Double,
    val saeFactor: Double,
    val source: String,
)

@Serializable
data class JsonDragRunsExport(
    val schemaVersion: Int = 1,
    val dataset: String = "drag_telemetry_runs",
    val exportedAtIso: String,
    val vehicle: String,
    val unitSystem: String,
    val runCount: Int,
    val runs: List<JsonDragRunEntry>,
)

@Serializable
data class JsonDragRunEntry(
    val id: Long,
    val timestampMs: Long,
    val timestampIso: String,
    val vehicleLabel: String,
    val sourceMode: String,
    val usedRollout: Boolean,
    val isSimulated: Boolean,
    val zeroTo60KmhSec: Double? = null,
    val zeroTo60MphSec: Double? = null,
    val zeroTo100KmhSec: Double? = null,
    val hundredTo200KmhSec: Double? = null,
    val sixtyTo130MphSec: Double? = null,
    val sixtyFtSec: Double? = null,
    val eighthMileSec: Double? = null,
    val eighthMileTrapKmh: Double? = null,
    val quarterMileSec: Double? = null,
    val quarterMileTrapKmh: Double? = null,
    val peakSpeedKmh: Double,
    val peakAccelG: Double,
    val maxRpm: Double? = null,
    val slopePercent: Double? = null,
    val samples: List<TelemetryLogSample>,
)

@Serializable
data class JsonGForceExport(
    val schemaVersion: Int = 1,
    val dataset: String = "gforce_telemetry",
    val exportedAtIso: String,
    val vehicle: String,
    val mountMode: String,
    val filterMode: String,
    val isCalibrated: Boolean,
    val isSimulated: Boolean,
    val peaks: JsonGForcePeaks,
    val samples: List<JsonGForceSample>,
)

@Serializable
data class JsonGForcePeaks(
    val maxLeftG: Double,
    val maxRightG: Double,
    val maxBrakeG: Double,
    val maxAccelG: Double,
    val maxCombinedG: Double,
)

@Serializable
data class JsonGForceSample(
    val timestampMs: Long,
    val timestampIso: String,
    val elapsedSec: Double,
    val lateralG: Double,
    val longitudinalG: Double,
    val combinedG: Double,
    val maneuver: String,
)

@Serializable
data class JsonEgtExport(
    val schemaVersion: Int = 1,
    val dataset: String = "egt_turbine_telemetry",
    val exportedAtIso: String,
    val vehicle: String,
    val fuelType: String,
    val isSimulated: Boolean,
    val displacementL: Double,
    val volumetricEffPct: Double,
    val compressorEffPct: Double,
    val peaks: JsonEgtPeaks,
    val samples: List<JsonEgtSample>,
)

@Serializable
data class JsonEgtPeaks(
    val maxEgtC: Double,
    val maxExhaustFlowGps: Double,
    val maxBoostPsi: Double,
    val maxCompressorWorkKw: Double,
    val avgTurbineEffPct: Double? = null,
)

@Serializable
data class JsonEgtSample(
    val timestampMs: Long,
    val timestampIso: String,
    val elapsedSec: Double,
    val egtC: Double,
    val egtF: Double,
    val source: String,
    val airflowGps: Double,
    val isAirflowEstimated: Boolean,
    val fuelFlowGps: Double,
    val exhaustMassFlowGps: Double,
    val afr: Double,
    val lambda: Double,
    val boostPsi: Double,
    val pressureRatio: Double,
    val compressorOutletTempC: Double,
    val compressorWorkKw: Double,
    val turbineIdealPowerKw: Double,
    val turbineEfficiencyPct: Double? = null,
    val turbineDeltaTC: Double,
    val alertZone: String,
)

@Serializable
data class JsonCombinedTrackBundle(
    val schemaVersion: Int = 1,
    val bundleType: String = "openobd_track_analysis_bundle",
    val exportedAtIso: String,
    val vehicle: String,
    val unitSystem: String,
    val dyno: JsonLiveDynoExport? = null,
    val dragRuns: JsonDragRunsExport? = null,
    val gForce: JsonGForceExport? = null,
    val egt: JsonEgtExport? = null,
)

/**
 * Formatter producing desktop-analysis-ready CSV tables (Excel / Sheets / pandas / RaceRender)
 * and structured JSON logs for Live Dyno, Drag/Telemetry Runs, G-Force Sessions, and EGT/Turbine data.
 */
object TrackSessionExporter {

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun buildFileName(
        dataset: TrackExportDataset,
        format: SessionExportFormat,
        vehicleTitle: String,
        timestampMs: Long,
    ): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        val slug = vehicleTitle
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(20)
            .ifBlank { "vehicle" }
        return "openobd_${dataset.slug}_${slug}_$stamp.${format.extension}"
    }

    // --- Live Dyno ---

    fun buildLiveDynoModel(
        samples: List<LivePowerSample>,
        peaks: LivePowerPeakSummary,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        mode: PowerEstimationMode,
        vehicleTitle: String,
        unitSystem: UnitSystem,
        exportedAtMs: Long,
    ): JsonLiveDynoExport {
        val baseTs = samples.firstOrNull()?.timestampMs
        return JsonLiveDynoExport(
            exportedAtIso = formatIso(exportedAtMs),
            vehicle = vehicleTitle,
            unitSystem = unitSystem.name,
            fuelProfile = fuelProfile.name,
            estimationMode = mode.name,
            config = JsonDynoConfig(
                curbWeightKg = round2(config.curbWeightKg),
                occupantCargoKg = round2(config.occupantCargoKg),
                totalWeightKg = round2(config.totalWeightKg),
                drivetrain = config.drivetrain.name,
                drivetrainLossPct = round2(config.effectiveLossPct),
                dragCoefficientCd = round3(config.dragCoefficientCd),
                frontalAreaM2 = round2(config.frontalAreaM2),
                rollingResistanceCrr = round3(config.rollingResistanceCrr),
                ambientTempC = round2(config.ambientTempC),
                elevationM = round2(config.elevationM),
            ),
            peaks = JsonDynoPeaks(
                peakWheelHp = round2(peaks.peakWheelHp),
                peakWheelHpRpm = peaks.peakWheelHpRpm?.let(::round2),
                peakCrankHp = round2(peaks.peakCrankHp),
                peakWheelTorqueNm = round2(peaks.peakWheelTorqueNm),
                peakWheelTorqueFtLb = round2(peaks.peakWheelTorqueFtLb),
                peakWheelTorqueRpm = peaks.peakWheelTorqueRpm?.let(::round2),
                peakMafGps = round2(peaks.peakMafGramsPerSec),
                peakWhpPerTon = round2(peaks.peakWhpPerTon),
            ),
            samples = samples.map { s ->
                JsonLiveDynoSample(
                    timestampMs = s.timestampMs,
                    timestampIso = formatIso(s.timestampMs),
                    elapsedSec = baseTs?.let { round3(((s.timestampMs - it) / 1000.0).coerceAtLeast(0.0)) } ?: 0.0,
                    rpm = round2(s.rpm),
                    speedKmh = s.speedKmh?.let(::round2),
                    mafGps = round2(s.mafGramsPerSec),
                    throttlePct = s.throttlePercent?.let(::round2),
                    engineLoadPct = s.engineLoadPercent?.let(::round2),
                    wheelHp = round2(s.wheelHp),
                    wheelKw = round2(s.wheelKw),
                    crankHp = round2(s.crankHp),
                    wheelTorqueNm = round2(s.wheelTorqueNm),
                    wheelTorqueFtLb = round2(s.wheelTorqueFtLb),
                    crankTorqueNm = round2(s.crankTorqueNm),
                    accelG = s.accelG?.let(::round3),
                    aeroLossHp = round2(s.aeroLossHp),
                    rollingLossHp = round2(s.rollingLossHp),
                    effectiveAfr = round2(s.effectiveAfr),
                    saeFactor = round3(s.saeFactor),
                    source = s.estimationSource,
                )
            },
        )
    }

    fun formatLiveDyno(
        samples: List<LivePowerSample>,
        peaks: LivePowerPeakSummary,
        config: DynoVehicleConfig,
        fuelProfile: PowerFuelProfile,
        mode: PowerEstimationMode,
        vehicleTitle: String,
        unitSystem: UnitSystem,
        format: SessionExportFormat,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val model = buildLiveDynoModel(samples, peaks, config, fuelProfile, mode, vehicleTitle, unitSystem, exportedAtMs)
        if (format == SessionExportFormat.JSON) return prettyJson.encodeToString(model)

        val sb = StringBuilder()
        sb.appendLine(
            "timestamp_iso,elapsed_s,rpm,speed_kmh,maf_gps,throttle_pct,engine_load_pct," +
                "wheel_hp,wheel_kw,crank_hp,wheel_torque_nm,wheel_torque_ftlb,crank_torque_nm," +
                "accel_g,aero_loss_hp,rolling_loss_hp,effective_afr,sae_factor,source"
        )
        for (s in model.samples) {
            sb.append(csvEscape(s.timestampIso)).append(',')
            sb.append(fmt(s.elapsedSec, 3)).append(',')
            sb.append(fmt(s.rpm, 0)).append(',')
            sb.append(fmtOpt(s.speedKmh, 2)).append(',')
            sb.append(fmt(s.mafGps, 2)).append(',')
            sb.append(fmtOpt(s.throttlePct, 1)).append(',')
            sb.append(fmtOpt(s.engineLoadPct, 1)).append(',')
            sb.append(fmt(s.wheelHp, 2)).append(',')
            sb.append(fmt(s.wheelKw, 2)).append(',')
            sb.append(fmt(s.crankHp, 2)).append(',')
            sb.append(fmt(s.wheelTorqueNm, 2)).append(',')
            sb.append(fmt(s.wheelTorqueFtLb, 2)).append(',')
            sb.append(fmt(s.crankTorqueNm, 2)).append(',')
            sb.append(fmtOpt(s.accelG, 3)).append(',')
            sb.append(fmt(s.aeroLossHp, 2)).append(',')
            sb.append(fmt(s.rollingLossHp, 2)).append(',')
            sb.append(fmt(s.effectiveAfr, 2)).append(',')
            sb.append(fmt(s.saeFactor, 3)).append(',')
            sb.appendLine(csvEscape(s.source))
        }
        return sb.toString()
    }

    // --- Drag / Telemetry Runs ---

    fun buildDragRunsModel(
        runs: List<SavedDragRun>,
        vehicleTitle: String,
        unitSystem: UnitSystem,
        exportedAtMs: Long,
    ): JsonDragRunsExport = JsonDragRunsExport(
        exportedAtIso = formatIso(exportedAtMs),
        vehicle = vehicleTitle,
        unitSystem = unitSystem.name,
        runCount = runs.size,
        runs = runs.map { r ->
            JsonDragRunEntry(
                id = r.id,
                timestampMs = r.timestampMs,
                timestampIso = formatIso(r.timestampMs),
                vehicleLabel = r.vehicleLabel,
                sourceMode = r.sourceMode.name,
                usedRollout = r.usedRollout,
                isSimulated = r.isSimulated,
                zeroTo60KmhSec = r.zeroTo60KmhSec?.let(::round3),
                zeroTo60MphSec = r.zeroTo60MphSec?.let(::round3),
                zeroTo100KmhSec = r.zeroTo100KmhSec?.let(::round3),
                hundredTo200KmhSec = r.computeRollingSplitSec(100.0, 200.0)?.let(::round3),
                sixtyTo130MphSec = r.computeRollingSplitSec(96.56064, 209.21472)?.let(::round3),
                sixtyFtSec = r.sixtyFtSec?.let(::round3),
                eighthMileSec = r.eighthMileSec?.let(::round3),
                eighthMileTrapKmh = r.eighthMileTrapKmh?.let(::round2),
                quarterMileSec = r.quarterMileSec?.let(::round3),
                quarterMileTrapKmh = r.quarterMileTrapKmh?.let(::round2),
                peakSpeedKmh = round2(r.peakSpeedKmh),
                peakAccelG = round3(r.peakAccelG),
                maxRpm = r.maxRpm?.let(::round2),
                slopePercent = r.slopePercent?.let(::round2),
                samples = r.samples,
            )
        },
    )

    fun formatDragRuns(
        runs: List<SavedDragRun>,
        vehicleTitle: String,
        unitSystem: UnitSystem,
        format: SessionExportFormat,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val model = buildDragRunsModel(runs, vehicleTitle, unitSystem, exportedAtMs)
        if (format == SessionExportFormat.JSON) return prettyJson.encodeToString(model)

        val sb = StringBuilder()
        sb.appendLine(
            "run_id,vehicle,run_iso,source,simulated,time_s,speed_kmh,speed_mph,distance_m,accel_g,rpm,throttle_pct," +
                "coolant_c,iat_c,map_kpa,maf_gps,stft_pct"
        )
        for (r in model.runs) {
            for (s in r.samples) {
                sb.append(r.id).append(',')
                sb.append(csvEscape(r.vehicleLabel)).append(',')
                sb.append(csvEscape(r.timestampIso)).append(',')
                sb.append(csvEscape(r.sourceMode)).append(',')
                sb.append(r.isSimulated).append(',')
                sb.append(fmt(s.timeSec, 3)).append(',')
                sb.append(fmt(s.speedKmh, 2)).append(',')
                sb.append(fmt(s.speedKmh * 0.621371, 2)).append(',')
                sb.append(fmt(s.distanceM, 2)).append(',')
                sb.append(fmt(s.accelG, 3)).append(',')
                sb.append(fmtOpt(s.rpm, 0)).append(',')
                sb.append(fmtOpt(s.throttlePct, 1)).append(',')
                sb.append(fmtOpt(s.coolantC, 1)).append(',')
                sb.append(fmtOpt(s.iatC, 1)).append(',')
                sb.append(fmtOpt(s.mapKpa, 1)).append(',')
                sb.append(fmtOpt(s.mafGps, 2)).append(',')
                sb.appendLine(fmtOpt(s.stftPct, 1))
            }
        }
        return sb.toString()
    }

    // --- G-Force Telemetry ---

    fun buildGForceModel(
        samples: List<GForceSample>,
        peaks: GForcePeakEnvelope,
        mountMode: GForceMountMode,
        filterMode: GForceFilterMode,
        calibration: GForceCalibration,
        isSimulated: Boolean,
        vehicleTitle: String,
        exportedAtMs: Long,
    ): JsonGForceExport {
        val baseTs = samples.firstOrNull()?.timestampMs
        return JsonGForceExport(
            exportedAtIso = formatIso(exportedAtMs),
            vehicle = vehicleTitle,
            mountMode = mountMode.name,
            filterMode = filterMode.name,
            isCalibrated = calibration.isCalibrated,
            isSimulated = isSimulated,
            peaks = JsonGForcePeaks(
                maxLeftG = round3(peaks.maxLeftG.toDouble()),
                maxRightG = round3(peaks.maxRightG.toDouble()),
                maxBrakeG = round3(peaks.maxBrakeG.toDouble()),
                maxAccelG = round3(peaks.maxAccelG.toDouble()),
                maxCombinedG = round3(peaks.maxCombinedG.toDouble()),
            ),
            samples = samples.map { s ->
                JsonGForceSample(
                    timestampMs = s.timestampMs,
                    timestampIso = formatIso(s.timestampMs),
                    elapsedSec = baseTs?.let { round3(((s.timestampMs - it) / 1000.0).coerceAtLeast(0.0)) } ?: 0.0,
                    lateralG = round3(s.lateralG.toDouble()),
                    longitudinalG = round3(s.longitudinalG.toDouble()),
                    combinedG = round3(s.combinedG.toDouble()),
                    maneuver = GForceProcessor.classifyManeuver(s.lateralG, s.longitudinalG).name,
                )
            },
        )
    }

    fun formatGForce(
        samples: List<GForceSample>,
        peaks: GForcePeakEnvelope,
        mountMode: GForceMountMode,
        filterMode: GForceFilterMode,
        calibration: GForceCalibration,
        isSimulated: Boolean,
        vehicleTitle: String,
        format: SessionExportFormat,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val model = buildGForceModel(samples, peaks, mountMode, filterMode, calibration, isSimulated, vehicleTitle, exportedAtMs)
        if (format == SessionExportFormat.JSON) return prettyJson.encodeToString(model)

        val sb = StringBuilder()
        sb.appendLine("timestamp_iso,elapsed_s,lateral_g,longitudinal_g,combined_g,maneuver")
        for (s in model.samples) {
            sb.append(csvEscape(s.timestampIso)).append(',')
            sb.append(fmt(s.elapsedSec, 3)).append(',')
            sb.append(fmt(s.lateralG, 3)).append(',')
            sb.append(fmt(s.longitudinalG, 3)).append(',')
            sb.append(fmt(s.combinedG, 3)).append(',')
            sb.appendLine(csvEscape(s.maneuver))
        }
        return sb.toString()
    }

    // --- EGT & Turbine Efficiency ---

    fun buildEgtModel(
        samples: List<EgtTelemetrySample>,
        peaks: EgtPeakSummary,
        fuelType: EgtFuelType,
        config: TurbineCalculatorConfig,
        isSimulated: Boolean,
        vehicleTitle: String,
        exportedAtMs: Long,
    ): JsonEgtExport {
        val baseTs = samples.firstOrNull()?.timestampMs
        return JsonEgtExport(
            exportedAtIso = formatIso(exportedAtMs),
            vehicle = vehicleTitle,
            fuelType = fuelType.name,
            isSimulated = isSimulated,
            displacementL = round2(config.displacementL),
            volumetricEffPct = round2(config.volumetricEfficiencyPct),
            compressorEffPct = round2(config.compressorEfficiencyPct),
            peaks = JsonEgtPeaks(
                maxEgtC = round2(peaks.maxEgtC),
                maxExhaustFlowGps = round2(peaks.maxExhaustFlowGps),
                maxBoostPsi = round2(peaks.maxBoostPsi),
                maxCompressorWorkKw = round2(peaks.maxCompressorWorkKw),
                avgTurbineEffPct = peaks.avgTurbineEffPct?.let(::round2),
            ),
            samples = samples.map { s ->
                JsonEgtSample(
                    timestampMs = s.timestampMs,
                    timestampIso = formatIso(s.timestampMs),
                    elapsedSec = baseTs?.let { round3(((s.timestampMs - it) / 1000.0).coerceAtLeast(0.0)) } ?: 0.0,
                    egtC = round2(s.egtC),
                    egtF = round2(s.egtC * 9.0 / 5.0 + 32.0),
                    source = s.source.name,
                    airflowGps = round2(s.airflowGps),
                    isAirflowEstimated = s.isAirflowEstimated,
                    fuelFlowGps = round3(s.fuelFlowGps),
                    exhaustMassFlowGps = round2(s.exhaustMassFlowGps),
                    afr = round2(s.afr),
                    lambda = round3(s.lambda),
                    boostPsi = round2(s.boostPsi),
                    pressureRatio = round3(s.pressureRatio),
                    compressorOutletTempC = round2(s.compressorOutletTempC),
                    compressorWorkKw = round2(s.compressorWorkKw),
                    turbineIdealPowerKw = round2(s.turbineIdealPowerKw),
                    turbineEfficiencyPct = s.turbineEfficiencyPct?.let(::round2),
                    turbineDeltaTC = round2(s.turbineDeltaTC),
                    alertZone = s.alertZone.name,
                )
            },
        )
    }

    fun formatEgt(
        samples: List<EgtTelemetrySample>,
        peaks: EgtPeakSummary,
        fuelType: EgtFuelType,
        config: TurbineCalculatorConfig,
        isSimulated: Boolean,
        vehicleTitle: String,
        format: SessionExportFormat,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val model = buildEgtModel(samples, peaks, fuelType, config, isSimulated, vehicleTitle, exportedAtMs)
        if (format == SessionExportFormat.JSON) return prettyJson.encodeToString(model)

        val sb = StringBuilder()
        sb.appendLine(
            "timestamp_iso,elapsed_s,egt_c,egt_f,source,airflow_gps,airflow_est,fuel_flow_gps,exhaust_flow_gps," +
                "afr,lambda,boost_psi,pressure_ratio,comp_outlet_c,comp_work_kw,turbine_ideal_kw,turbine_eff_pct," +
                "turbine_delta_t_c,zone"
        )
        for (s in model.samples) {
            sb.append(csvEscape(s.timestampIso)).append(',')
            sb.append(fmt(s.elapsedSec, 3)).append(',')
            sb.append(fmt(s.egtC, 1)).append(',')
            sb.append(fmt(s.egtF, 1)).append(',')
            sb.append(csvEscape(s.source)).append(',')
            sb.append(fmt(s.airflowGps, 2)).append(',')
            sb.append(s.isAirflowEstimated).append(',')
            sb.append(fmt(s.fuelFlowGps, 3)).append(',')
            sb.append(fmt(s.exhaustMassFlowGps, 2)).append(',')
            sb.append(fmt(s.afr, 2)).append(',')
            sb.append(fmt(s.lambda, 3)).append(',')
            sb.append(fmt(s.boostPsi, 2)).append(',')
            sb.append(fmt(s.pressureRatio, 3)).append(',')
            sb.append(fmt(s.compressorOutletTempC, 1)).append(',')
            sb.append(fmt(s.compressorWorkKw, 2)).append(',')
            sb.append(fmt(s.turbineIdealPowerKw, 2)).append(',')
            sb.append(fmtOpt(s.turbineEfficiencyPct, 1)).append(',')
            sb.append(fmt(s.turbineDeltaTC, 1)).append(',')
            sb.appendLine(csvEscape(s.alertZone))
        }
        return sb.toString()
    }

    // --- Combined Track Analysis Bundle (JSON) ---

    fun formatCombinedBundleJson(
        vehicleTitle: String,
        unitSystem: UnitSystem,
        dyno: JsonLiveDynoExport?,
        dragRuns: JsonDragRunsExport?,
        gForce: JsonGForceExport?,
        egt: JsonEgtExport?,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String {
        val bundle = JsonCombinedTrackBundle(
            exportedAtIso = formatIso(exportedAtMs),
            vehicle = vehicleTitle,
            unitSystem = unitSystem.name,
            dyno = dyno,
            dragRuns = dragRuns,
            gForce = gForce,
            egt = egt,
        )
        return prettyJson.encodeToString(bundle)
    }

    private fun formatIso(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
    private fun round3(v: Double): Double = round(v * 1000.0) / 1000.0
    private fun fmt(v: Double, decimals: Int): String = String.format(Locale.US, "%.${decimals}f", v)
    private fun fmtOpt(v: Double?, decimals: Int): String = v?.let { fmt(it, decimals) }.orEmpty()
    private fun csvEscape(raw: String): String {
        val quote = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (!quote) raw else "\"${raw.replace("\"", "\"\"")}\""
    }
}
