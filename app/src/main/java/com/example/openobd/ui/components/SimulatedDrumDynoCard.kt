package com.example.openobd.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dyno.DrumDynoCurvePoint
import com.example.openobd.domain.dyno.DrumDynoCurveSummary
import com.example.openobd.domain.dyno.DrumDynoInputMode
import com.example.openobd.domain.dyno.DrumDynoSweepPreset
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.domain.dyno.SimulatedDrumDynoEngine
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive simulated chassis/drum dynamometer module graphing real-time & swept
 * horsepower, torque, and engine load curves driven by live OBD-II RPM & Load (PID 0104)
 * or simulated sweep presets / manual bench sliders.
 */
@Composable
fun SimulatedDrumDynoCard(
    dynoConfig: DynoVehicleConfig,
    fuelProfile: PowerFuelProfile,
    unitSystem: UnitSystem,
    livePowerSamples: List<LivePowerSample>,
    latestSnapshot: VehicleHealthSnapshot?,
    isObdConnected: Boolean,
    isSimulatedConnection: Boolean,
    onSelectFuelProfile: (PowerFuelProfile) -> Unit,
    onUpdateDisplacementL: (Double) -> Unit,
    onExportCsv: (DrumDynoCurveSummary, DrumDynoCurveSummary?, String) -> Unit = { _, _, _ -> },
    onExportPdf: (DrumDynoCurveSummary, DrumDynoCurveSummary?, String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val torqueUnit = if (unitSystem == UnitSystem.METRIC) "Nm" else "lb-ft"
    val torqueOf: (DrumDynoCurvePoint) -> Double = {
        if (unitSystem == UnitSystem.METRIC) it.wheelTorqueNm else it.wheelTorqueFtLb
    }

    var inputMode by remember {
        mutableStateOf(
            if (isObdConnected && latestSnapshot?.rpm != null) {
                DrumDynoInputMode.LIVE_OBD
            } else {
                DrumDynoInputMode.SIM_SWEEP
            }
        )
    }
    var selectedPreset by remember { mutableStateOf(DrumDynoSweepPreset.WOT_PULL) }
    var isSweeping by remember { mutableStateOf(false) }
    var sweepProgress by remember { mutableFloatStateOf(1f) }
    var benchRpm by remember { mutableFloatStateOf(4200f) }
    var benchLoadPct by remember { mutableFloatStateOf(90f) }
    var showCrankOverlay by remember { mutableStateOf(true) }
    var showLoadOverlay by remember { mutableStateOf(true) }
    var scrubRpm by remember { mutableStateOf<Double?>(null) }
    var baselineSummary by remember { mutableStateOf<DrumDynoCurveSummary?>(null) }
    var drumPhase by remember { mutableFloatStateOf(0f) }

    // Animated simulated dyno pull runner
    LaunchedEffect(isSweeping, selectedPreset) {
        if (isSweeping) {
            sweepProgress = 0.08f
            while (sweepProgress < 1f) {
                delay(45L)
                sweepProgress = (sweepProgress + 0.032f).coerceAtMost(1f)
            }
            isSweeping = false
        }
    }

    val curveSummary = remember(
        inputMode,
        selectedPreset,
        sweepProgress,
        benchLoadPct,
        livePowerSamples,
        dynoConfig,
        fuelProfile,
    ) {
        when (inputMode) {
            DrumDynoInputMode.LIVE_OBD ->
                SimulatedDrumDynoEngine.buildCurveFromLiveSamples(livePowerSamples, dynoConfig, fuelProfile)
            DrumDynoInputMode.SIM_SWEEP ->
                SimulatedDrumDynoEngine.buildSweepCurve(selectedPreset, dynoConfig, fuelProfile, sweepProgress)
            DrumDynoInputMode.BENCH_SLIDERS ->
                SimulatedDrumDynoEngine.buildBenchCurve(benchLoadPct.toDouble(), dynoConfig, fuelProfile)
        }
    }

    val activeLivePoint = remember(
        inputMode,
        latestSnapshot,
        curveSummary,
        benchRpm,
        benchLoadPct,
        dynoConfig,
        fuelProfile,
    ) {
        when (inputMode) {
            DrumDynoInputMode.LIVE_OBD -> {
                val r = latestSnapshot?.rpm ?: curveSummary.points.lastOrNull()?.rpm
                val l = latestSnapshot?.engineLoadPercent
                    ?: latestSnapshot?.throttlePercent
                    ?: curveSummary.points.lastOrNull()?.loadPct
                if (r != null && l != null) {
                    SimulatedDrumDynoEngine.buildPointAt(r, l, dynoConfig, fuelProfile)
                } else {
                    curveSummary.points.lastOrNull()
                }
            }
            DrumDynoInputMode.SIM_SWEEP -> curveSummary.points.lastOrNull()
            DrumDynoInputMode.BENCH_SLIDERS ->
                SimulatedDrumDynoEngine.buildPointAt(benchRpm.toDouble(), benchLoadPct.toDouble(), dynoConfig, fuelProfile)
        }
    }

    val inspectedPoint = remember(scrubRpm, curveSummary, activeLivePoint) {
        val target = scrubRpm ?: return@remember activeLivePoint
        curveSummary.points.minByOrNull { abs(it.rpm - target) } ?: activeLivePoint
    }

    // Continuous roller rotation synced to live RPM
    val visualRpm = inspectedPoint?.rpm ?: 0.0
    LaunchedEffect(visualRpm, isSweeping, inputMode) {
        while (true) {
            val speedFactor = when {
                isSweeping -> (visualRpm / 1400.0).coerceIn(1.0, 5.5)
                inputMode == DrumDynoInputMode.BENCH_SLIDERS -> (visualRpm / 2200.0).coerceIn(0.4, 3.6)
                visualRpm >= 400.0 -> (visualRpm / 2400.0).coerceIn(0.35, 3.2)
                else -> 0.0
            }.toFloat()
            if (speedFactor > 0f) {
                drumPhase = (drumPhase + speedFactor * 0.11f) % (2f * PI.toFloat())
            }
            delay(32L)
        }
    }

    val isSimActive = inputMode != DrumDynoInputMode.LIVE_OBD || isSimulatedConnection
    val peakTq = if (unitSystem == UnitSystem.METRIC) curveSummary.peakWheelTorqueNm else curveSummary.peakWheelTorqueFtLb
    val basePeakTq = baselineSummary?.let {
        if (unitSystem == UnitSystem.METRIC) it.peakWheelTorqueNm else it.peakWheelTorqueFtLb
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isSweeping) CrimsonRedline.copy(alpha = 0.8f) else OfficialCyan.copy(alpha = 0.45f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("simulated_drum_dyno_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "VIRTUAL DRUM DYNO",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        StatusPill(
                            label = if (isSweeping) "SWEEP" else if (isSimActive) "SIM" else "LIVE",
                            color = if (isSweeping) CrimsonRedline else if (isSimActive) AmberWarning else TelemetryEmerald,
                            dot = isSweeping || !isSimActive,
                        )
                    }
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1fL %s · BMEP Torque & HP Curve (RPM + Load)",
                            dynoConfig.engineDisplacementL,
                            fuelProfile.shortLabel,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }

                // Engine displacement quick stepper
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onUpdateDisplacementL(((dynoConfig.engineDisplacementL - 0.2) * 10).roundToInt() / 10.0)
                        },
                        modifier = Modifier.testTag("drum_dyno_disp_minus"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = "Decrease engine displacement",
                            tint = GunmetalMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.1fL", dynoConfig.engineDisplacementL),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = OfficialCyan,
                    )
                    IconButton(
                        onClick = {
                            onUpdateDisplacementL(((dynoConfig.engineDisplacementL + 0.2) * 10).roundToInt() / 10.0)
                        },
                        modifier = Modifier.testTag("drum_dyno_disp_plus"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Increase engine displacement",
                            tint = GunmetalMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Input Mode Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DrumDynoInputMode.entries.forEach { mode ->
                    val selected = inputMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = {
                            inputMode = mode
                            scrubRpm = null
                            if (mode != DrumDynoInputMode.SIM_SWEEP) isSweeping = false
                        },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (mode == DrumDynoInputMode.LIVE_OBD) TelemetryEmerald.copy(alpha = 0.22f) else OfficialCyan.copy(alpha = 0.22f),
                            selectedLabelColor = if (mode == DrumDynoInputMode.LIVE_OBD) TelemetryEmerald else OfficialCyan,
                            containerColor = ObsidianBlack,
                            labelColor = GunmetalMuted,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("drum_dyno_mode_${mode.name.lowercase(Locale.US)}"),
                    )
                }
            }

            // Animated Virtual Dyno Roller Gauge + Live Hero Readouts
            Surface(
                color = ObsidianBlack,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DynoRollerDrumGauge(
                        rpm = visualRpm,
                        loadPct = inspectedPoint?.loadPct ?: 0.0,
                        phase = drumPhase,
                        redlineRpm = if (fuelProfile == PowerFuelProfile.DIESEL) 4800.0 else 7200.0,
                        modifier = Modifier.size(96.dp),
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            DrumMetricCell(
                                label = if (scrubRpm != null) "SCRUB WHP" else "WHEEL HP",
                                value = inspectedPoint?.let { String.format(Locale.US, "%.0f", it.wheelHp) } ?: "--",
                                sub = if (curveSummary.peakWheelHp > 0.5) {
                                    "Peak ${curveSummary.peakWheelHp.roundToInt()} @${curveSummary.peakWheelHpRpm.roundToInt()}"
                                } else "whp",
                                accent = CrimsonRedline,
                            )
                            DrumMetricCell(
                                label = "TORQUE ($torqueUnit)",
                                value = inspectedPoint?.let { String.format(Locale.US, "%.0f", torqueOf(it)) } ?: "--",
                                sub = if (peakTq > 0.5) {
                                    "Peak ${peakTq.roundToInt()} @${curveSummary.peakWheelTorqueRpm.roundToInt()}"
                                } else torqueUnit,
                                accent = OfficialCyan,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            DrumSmallStat("RPM", inspectedPoint?.rpm?.roundToInt()?.toString() ?: "--", PureWhite)
                            DrumSmallStat("LOAD", inspectedPoint?.let { "${it.loadPct.roundToInt()}%" } ?: "--", AmberWarning)
                            DrumSmallStat("VE", inspectedPoint?.let { "${it.vePct.roundToInt()}%" } ?: "--", TelemetryEmerald)
                            DrumSmallStat("BHP", inspectedPoint?.crankHp?.roundToInt()?.toString() ?: "--", GunmetalMuted)
                        }
                    }
                }
            }

            // Mode-Specific Controls
            AnimatedVisibility(visible = inputMode == DrumDynoInputMode.SIM_SWEEP) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DrumDynoSweepPreset.entries.forEach { preset ->
                            val selected = selectedPreset == preset
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedPreset = preset
                                    sweepProgress = 1f
                                    scrubRpm = null
                                },
                                label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline.copy(alpha = 0.24f),
                                    selectedLabelColor = CrimsonRedline,
                                    containerColor = ElevatedPanel,
                                    labelColor = GunmetalMuted,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("drum_dyno_preset_${preset.name.lowercase(Locale.US)}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                scrubRpm = null
                                isSweeping = !isSweeping
                                if (!isSweeping) sweepProgress = 1f
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSweeping) ElevatedPanel else CrimsonRedline,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("drum_dyno_run_sweep_button"),
                        ) {
                            Icon(
                                imageVector = if (isSweeping) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSweeping) "Stop Sweep" else "Run Virtual Pull", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (baselineSummary == null && curveSummary.points.size >= 2) {
                                    baselineSummary = curveSummary
                                } else {
                                    baselineSummary = null
                                }
                            },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("drum_dyno_baseline_button"),
                        ) {
                            Icon(
                                imageVector = if (baselineSummary == null) Icons.Filled.CompareArrows else Icons.Filled.Clear,
                                contentDescription = null,
                                tint = OfficialCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (baselineSummary == null) "Pin Base" else "Clear",
                                color = OfficialCyan,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }

                    if (isSweeping) {
                        LinearProgressIndicator(
                            progress = { sweepProgress },
                            color = CrimsonRedline,
                            trackColor = ElevatedPanel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = inputMode == DrumDynoInputMode.BENCH_SLIDERS) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ElevatedPanel, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Bench RPM", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        Text(
                            "${benchRpm.roundToInt()} RPM",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                    }
                    Slider(
                        value = benchRpm,
                        onValueChange = {
                            benchRpm = it
                            scrubRpm = it.toDouble()
                        },
                        valueRange = 800f..7200f,
                        colors = SliderDefaults.colors(
                            thumbColor = CrimsonRedline,
                            activeTrackColor = CrimsonRedline,
                            inactiveTrackColor = HairlineDivider,
                        ),
                        modifier = Modifier.testTag("drum_dyno_rpm_slider"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Engine Load (PID 0104)", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        Text(
                            "${benchLoadPct.roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = AmberWarning,
                        )
                    }
                    Slider(
                        value = benchLoadPct,
                        onValueChange = { benchLoadPct = it },
                        valueRange = 10f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = AmberWarning,
                            activeTrackColor = AmberWarning,
                            inactiveTrackColor = HairlineDivider,
                        ),
                        modifier = Modifier.testTag("drum_dyno_load_slider"),
                    )
                }
            }

            // Fuel profile + Overlay Toggles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PowerFuelProfile.entries.forEach { profile ->
                    val selected = fuelProfile == profile
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFuelProfile(profile) },
                        label = { Text(profile.shortLabel, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                            selectedLabelColor = OfficialCyan,
                            containerColor = ObsidianBlack,
                            labelColor = GunmetalMuted,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("drum_dyno_fuel_${profile.name.lowercase(Locale.US)}"),
                    )
                }
                FilterChip(
                    selected = showCrankOverlay,
                    onClick = { showCrankOverlay = !showCrankOverlay },
                    label = { Text("Crank BHP", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberWarning.copy(alpha = 0.22f),
                        selectedLabelColor = AmberWarning,
                        containerColor = ObsidianBlack,
                        labelColor = GunmetalMuted,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = showLoadOverlay,
                    onClick = { showLoadOverlay = !showLoadOverlay },
                    label = { Text("Load %", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                        selectedLabelColor = TelemetryEmerald,
                        containerColor = ObsidianBlack,
                        labelColor = GunmetalMuted,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }

            // Baseline Delta Banner
            AnimatedVisibility(visible = baselineSummary != null && curveSummary.points.size >= 2) {
                val base = baselineSummary
                if (base != null) {
                    val dHp = curveSummary.peakWheelHp - base.peakWheelHp
                    val dTq = peakTq - (basePeakTq ?: peakTq)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ElevatedPanel, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "VS BASELINE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GunmetalMuted,
                        )
                        Text(
                            text = String.format(Locale.US, "%+.0f WHP", dHp),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (dHp >= 0) TelemetryEmerald else CrimsonRedline,
                        )
                        Text(
                            text = String.format(Locale.US, "%+.0f %s", dTq, torqueUnit),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (dTq >= 0) TelemetryEmerald else CrimsonRedline,
                        )
                    }
                }
            }

            // HP / Torque / Load Curve Graph
            if (curveSummary.points.size < 2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianBlack)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = OfficialCyan,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = "Waiting for Live RPM & Load Samples",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "Connect an ELM327 adapter and rev/drive to map your live RPM + Load curve, or switch to Sim Sweep.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            } else {
                val points = curveSummary.points
                val minRpm = points.minOf { it.rpm }
                val maxRpm = (points.maxOf { it.rpm }).coerceAtLeast(minRpm + 500.0)
                val basePoints = baselineSummary?.points.orEmpty()
                val shareScale = unitSystem == UnitSystem.IMPERIAL

                val maxHpRaw = maxOf(
                    points.maxOf { if (showCrankOverlay) it.crankHp else it.wheelHp },
                    basePoints.maxOfOrNull { it.wheelHp } ?: 0.0,
                ).coerceAtLeast(30.0)
                val maxTqRaw = maxOf(
                    points.maxOf(torqueOf),
                    basePoints.maxOfOrNull(torqueOf) ?: 0.0,
                ).coerceAtLeast(40.0)

                val maxHpAxis = if (shareScale) {
                    niceAxisCeil(maxOf(maxHpRaw, maxTqRaw) * 1.15)
                } else {
                    niceAxisCeil(maxHpRaw * 1.16)
                }
                val maxTqAxis = if (shareScale) maxHpAxis else niceAxisCeil(maxTqRaw * 1.16)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${maxHpAxis.toInt()} HP",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CrimsonRedline,
                    )
                    if (shareScale && curveSummary.crossoverRpm != null) {
                        Text(
                            text = "5252 RPM crossover",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    } else {
                        Text(
                            text = "Tap/drag curve to inspect",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalDim,
                        )
                    }
                    Text(
                        text = "${maxTqAxis.toInt()} $torqueUnit",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = OfficialCyan,
                    )
                }

                Surface(
                    color = ObsidianBlack,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(198.dp)
                            .padding(10.dp)
                            .testTag("drum_dyno_curve_canvas")
                            .pointerInput(points, minRpm, maxRpm) {
                                detectTapGestures(
                                    onTap = { off ->
                                        val frac = (off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        scrubRpm = minRpm + frac * (maxRpm - minRpm)
                                    },
                                    onDoubleTap = { scrubRpm = null },
                                )
                            }
                            .pointerInput(points, minRpm, maxRpm) {
                                detectHorizontalDragGestures(
                                    onDragStart = { off ->
                                        val frac = (off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        scrubRpm = minRpm + frac * (maxRpm - minRpm)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        scrubRpm = minRpm + frac * (maxRpm - minRpm)
                                    },
                                )
                            },
                    ) {
                        val w = size.width
                        val h = size.height
                        val dash = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
                        val fineDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)

                        // Grid lines
                        for (i in 0..4) {
                            val gy = h * (i / 4f)
                            drawLine(
                                color = HairlineDivider.copy(alpha = 0.55f),
                                start = Offset(0f, gy),
                                end = Offset(w, gy),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                        for (q in 1..3) {
                            val gx = w * (q / 4f)
                            drawLine(
                                color = HairlineDivider.copy(alpha = 0.35f),
                                start = Offset(gx, 0f),
                                end = Offset(gx, h),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        fun xOf(rpm: Double): Float =
                            (((rpm - minRpm) / (maxRpm - minRpm)).coerceIn(0.0, 1.0) * w).toFloat()

                        fun yHp(hp: Double): Float =
                            (h * (1.0 - (hp / maxHpAxis).coerceIn(0.0, 1.0))).toFloat()

                        fun yTq(tq: Double): Float =
                            (h * (1.0 - (tq / maxTqAxis).coerceIn(0.0, 1.0))).toFloat()

                        fun yLoad(load: Double): Float =
                            (h * (1.0 - (load / 100.0).coerceIn(0.0, 1.0))).toFloat()

                        // 5252 RPM crossover guide
                        if (shareScale && 5252.0 in minRpm..maxRpm) {
                            val x5252 = xOf(5252.0)
                            drawLine(
                                color = PureWhite.copy(alpha = 0.32f),
                                start = Offset(x5252, 0f),
                                end = Offset(x5252, h),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash,
                            )
                        }

                        // Optional Baseline ghost curves
                        if (basePoints.size >= 2) {
                            val baseHpPath = smoothPath(basePoints.map { Offset(xOf(it.rpm), yHp(it.wheelHp)) })
                            val baseTqPath = smoothPath(basePoints.map { Offset(xOf(it.rpm), yTq(torqueOf(it))) })
                            drawPath(
                                path = baseHpPath,
                                color = CrimsonRedline.copy(alpha = 0.34f),
                                style = Stroke(width = 1.6.dp.toPx(), pathEffect = fineDash, cap = StrokeCap.Round),
                            )
                            drawPath(
                                path = baseTqPath,
                                color = OfficialCyan.copy(alpha = 0.34f),
                                style = Stroke(width = 1.6.dp.toPx(), pathEffect = fineDash, cap = StrokeCap.Round),
                            )
                        }

                        // Optional Engine Load % curve
                        if (showLoadOverlay) {
                            val loadPath = smoothPath(points.map { Offset(xOf(it.rpm), yLoad(it.loadPct)) })
                            drawPath(
                                path = loadPath,
                                color = TelemetryEmerald.copy(alpha = 0.58f),
                                style = Stroke(width = 1.4.dp.toPx(), pathEffect = fineDash, cap = StrokeCap.Round),
                            )
                        }

                        // Optional Crank BHP curve
                        if (showCrankOverlay) {
                            val crankPath = smoothPath(points.map { Offset(xOf(it.rpm), yHp(it.crankHp)) })
                            drawPath(
                                path = crankPath,
                                color = AmberWarning.copy(alpha = 0.72f),
                                style = Stroke(width = 1.8.dp.toPx(), pathEffect = dash, cap = StrokeCap.Round),
                            )
                        }

                        // Wheel HP gradient fill + main curve
                        val hpCoords = points.map { Offset(xOf(it.rpm), yHp(it.wheelHp)) }
                        val hpPath = smoothPath(hpCoords)
                        val hpFill = Path().apply {
                            addPath(hpPath)
                            lineTo(hpCoords.last().x, h)
                            lineTo(hpCoords.first().x, h)
                            close()
                        }
                        drawPath(
                            path = hpFill,
                            brush = Brush.verticalGradient(
                                colors = listOf(CrimsonRedline.copy(alpha = 0.28f), Color.Transparent),
                            ),
                        )
                        drawPath(
                            path = hpPath,
                            color = CrimsonRedline,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        // Wheel Torque main curve
                        val tqCoords = points.map { Offset(xOf(it.rpm), yTq(torqueOf(it))) }
                        val tqPath = smoothPath(tqCoords)
                        drawPath(
                            path = tqPath,
                            color = OfficialCyan,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )

                        // Peak markers
                        val pkHpPt = points.maxBy { it.wheelHp }
                        val pkTqPt = points.maxBy { it.wheelTorqueNm }
                        drawCircle(
                            color = CrimsonRedline,
                            radius = 4.2.dp.toPx(),
                            center = Offset(xOf(pkHpPt.rpm), yHp(pkHpPt.wheelHp)),
                        )
                        drawCircle(
                            color = OfficialCyan,
                            radius = 4.2.dp.toPx(),
                            center = Offset(xOf(pkTqPt.rpm), yTq(torqueOf(pkTqPt))),
                        )

                        // Crosshair scrubber marker
                        inspectedPoint?.let { pt ->
                            val cx = xOf(pt.rpm)
                            if (scrubRpm != null || inputMode == DrumDynoInputMode.BENCH_SLIDERS) {
                                drawLine(
                                    color = PureWhite.copy(alpha = 0.45f),
                                    start = Offset(cx, 0f),
                                    end = Offset(cx, h),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                            drawCircle(
                                color = PureWhite,
                                radius = 4.5.dp.toPx(),
                                center = Offset(cx, yHp(pt.wheelHp)),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                            drawCircle(
                                color = PureWhite,
                                radius = 4.5.dp.toPx(),
                                center = Offset(cx, yTq(torqueOf(pt))),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                }

                // X-axis RPM labels
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${minRpm.roundToInt()} RPM", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                    Text("${((minRpm + maxRpm) * 0.5).roundToInt()} RPM", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                    Text("${maxRpm.roundToInt()} RPM", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                }

                // Legend row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DrumLegendDot("WHP", CrimsonRedline)
                    DrumLegendDot(torqueUnit, OfficialCyan)
                    if (showCrankOverlay) DrumLegendDot("BHP", AmberWarning)
                    if (showLoadOverlay) DrumLegendDot("Load%", TelemetryEmerald)
                }

                // Export CSV / PDF session report buttons
                val exportModeLabel = when (inputMode) {
                    DrumDynoInputMode.LIVE_OBD -> "Live RPM+Load"
                    DrumDynoInputMode.SIM_SWEEP -> "Sim Sweep (${selectedPreset.label})"
                    DrumDynoInputMode.BENCH_SLIDERS -> "Manual Bench (${benchLoadPct.roundToInt()}% Load)"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onExportCsv(curveSummary, baselineSummary, exportModeLabel) },
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("drum_dyno_export_csv_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileDownload,
                            contentDescription = "Export dyno session as CSV",
                            tint = OfficialCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Export CSV",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = OfficialCyan,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = { onExportPdf(curveSummary, baselineSummary, exportModeLabel) },
                        border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("drum_dyno_export_pdf_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = "Export dyno report as PDF",
                            tint = CrimsonRedline,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Export PDF",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynoRollerDrumGauge(
    rpm: Double,
    loadPct: Double,
    phase: Float,
    redlineRpm: Double,
    modifier: Modifier = Modifier,
) {
    val rpmFrac = (rpm / redlineRpm).coerceIn(0.0, 1.0).toFloat()
    val loadFrac = (loadPct / 100.0).coerceIn(0.0, 1.0).toFloat()
    val arcColor = when {
        rpmFrac >= 0.85f -> CrimsonRedline
        rpmFrac >= 0.62f -> AmberWarning
        else -> OfficialCyan
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke * 0.6f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.36f

            // Track ring
            drawArc(
                color = HairlineDivider.copy(alpha = 0.7f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // Active RPM arc
            drawArc(
                color = arcColor,
                startAngle = 135f,
                sweepAngle = 270f * rpmFrac,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // Inner Load % arc
            val loadInset = inset + stroke + 3.dp.toPx()
            drawArc(
                color = TelemetryEmerald.copy(alpha = 0.75f),
                startAngle = 135f,
                sweepAngle = 270f * loadFrac,
                useCenter = false,
                topLeft = Offset(loadInset, loadInset),
                size = Size(size.width - loadInset * 2, size.height - loadInset * 2),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
            // Spinning knurled dyno drum spokes
            val spokeCount = 6
            val drumR = outerR * 0.68f
            drawCircle(color = ElevatedPanel, radius = drumR, center = center)
            drawCircle(color = HairlineDivider, radius = drumR, center = center, style = Stroke(width = 1.5.dp.toPx()))
            for (i in 0 until spokeCount) {
                val angle = phase + (i * 2f * PI.toFloat() / spokeCount)
                val end = Offset(
                    center.x + cos(angle) * (drumR - 2.dp.toPx()),
                    center.y + sin(angle) * (drumR - 2.dp.toPx()),
                )
                drawLine(
                    color = arcColor.copy(alpha = 0.65f),
                    start = center,
                    end = end,
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(color = PureWhite, radius = 3.dp.toPx(), center = center)
        }
        Text(
            text = "${(rpm / 1000.0).let { String.format(Locale.US, "%.1f", it) }}k",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
            ),
            color = PureWhite,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp),
        )
    }
}

@Composable
private fun DrumMetricCell(
    label: String,
    value: String,
    sub: String,
    accent: Color,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = accent,
        )
        Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalDim)
    }
}

@Composable
private fun DrumSmallStat(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = color,
        )
    }
}

@Composable
private fun DrumLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
    }
}

private fun smoothPath(points: List<Offset>): Path {
    val path = Path()
    if (points.isEmpty()) return path
    path.moveTo(points[0].x, points[0].y)
    if (points.size == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = (prev.x + curr.x) / 2f
        val midY = (prev.y + curr.y) / 2f
        path.quadraticTo(prev.x, prev.y, midX, midY)
    }
    path.lineTo(points.last().x, points.last().y)
    return path
}

private fun niceAxisCeil(value: Double): Double {
    val step = when {
        value <= 120 -> 20.0
        value <= 300 -> 50.0
        value <= 800 -> 100.0
        else -> 200.0
    }
    return ceil(value / step) * step
}
