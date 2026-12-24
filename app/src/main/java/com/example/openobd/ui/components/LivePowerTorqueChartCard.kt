package com.example.openobd.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerAxisMode
import com.example.openobd.domain.dyno.LivePowerEstimator
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.dyno.PowerEstimationMode
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class PowerTimeWindow(val seconds: Int, val label: String) {
    S15(15, "15s"),
    S30(30, "30s"),
    S60(60, "60s"),
}

private const val KG_TO_LB = 2.20462262

/**
 * Real-time Horsepower & Torque estimation chart powered by live RPM, Mass Air Flow (PID 0110),
 * and editable vehicle weight inputs (curb + occupants/cargo synced with Virtual Dyno config).
 */
@Composable
fun LivePowerTorqueChartCard(
    samples: List<LivePowerSample>,
    peakSummary: LivePowerPeakSummary,
    latestSnapshot: VehicleHealthSnapshot?,
    dynoConfig: DynoVehicleConfig,
    fuelProfile: PowerFuelProfile,
    estimationMode: PowerEstimationMode,
    unitSystem: UnitSystem,
    isSimulated: Boolean = false,
    onSelectFuelProfile: (PowerFuelProfile) -> Unit,
    onSelectEstimationMode: (PowerEstimationMode) -> Unit,
    onUpdateTotalWeightKg: (Double) -> Unit,
    onResetChart: () -> Unit,
    onOpenVirtualDyno: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    var selectedWindow by remember { mutableStateOf(PowerTimeWindow.S60) }
    var axisMode by remember { mutableStateOf(LivePowerAxisMode.TIME) }
    var showCrankHp by remember { mutableStateOf(true) }
    var isPaused by remember { mutableStateOf(false) }
    var frozenSamples by remember { mutableStateOf<List<LivePowerSample>>(emptyList()) }
    var scrubAnchor by remember { mutableStateOf<Double?>(null) } // timestampMs or rpm depending on axis
    var showWeightDialog by remember { mutableStateOf(false) }

    val activeSource = if (isPaused) frozenSamples else samples
    val latestTs = activeSource.lastOrNull()?.timestampMs ?: 0L
    val windowSamples = remember(activeSource, selectedWindow, latestTs) {
        if (activeSource.isEmpty()) emptyList()
        else {
            val cutoff = latestTs - (selectedWindow.seconds * 1_000L)
            activeSource.filter { it.timestampMs >= cutoff }
        }
    }
    val plottedSamples = remember(windowSamples, axisMode) {
        if (axisMode == LivePowerAxisMode.RPM) {
            LivePowerEstimator.buildRpmCurve(windowSamples)
        } else {
            windowSamples
        }
    }

    val safeScrubIdx = remember(plottedSamples, scrubAnchor, axisMode) {
        val anchor = scrubAnchor ?: return@remember null
        if (axisMode == LivePowerAxisMode.RPM) {
            LivePowerEstimator.nearestIndexForRpm(plottedSamples, anchor)
        } else {
            LivePowerEstimator.nearestIndexForTimestamp(plottedSamples, anchor.roundToLong())
        }
    }
    val focusedSample = safeScrubIdx?.let { plottedSamples.getOrNull(it) } ?: windowSamples.lastOrNull()
    val isInspecting = safeScrubIdx != null || isPaused

    val torqueUnit = if (unitSystem == UnitSystem.METRIC) "Nm" else "lb-ft"
    val weightUnit = if (unitSystem == UnitSystem.METRIC) "kg" else "lb"
    val displayWeight = if (unitSystem == UnitSystem.METRIC) dynoConfig.totalWeightKg else dynoConfig.totalWeightLb
    val weightStepKg = if (unitSystem == UnitSystem.METRIC) 50.0 else 50.0 / KG_TO_LB

    val torqueOf: (LivePowerSample) -> Double = {
        if (unitSystem == UnitSystem.METRIC) it.wheelTorqueNm else it.wheelTorqueFtLb
    }
    val peakTq = if (unitSystem == UnitSystem.METRIC) peakSummary.peakWheelTorqueNm else peakSummary.peakWheelTorqueFtLb

    val liveRpm = focusedSample?.rpm ?: latestSnapshot?.rpm
    val liveMaf = focusedSample?.mafGramsPerSec ?: latestSnapshot?.mafGramsPerSec
    val mafMissingWarning = estimationMode == PowerEstimationMode.MAF_RPM &&
        (latestSnapshot?.rpm ?: 0.0) >= 500.0 &&
        (latestSnapshot?.mafGramsPerSec == null || latestSnapshot.mafGramsPerSec < 0.1)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_power_torque_chart_card"),
        color = skin.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isInspecting) OfficialCyan.copy(alpha = 0.72f) else CrimsonRedline.copy(alpha = 0.42f),
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawSkinBackdrop(skin = skin)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "LIVE HP & TORQUE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skin.textPrimary,
                            )
                            StatusPill(
                                label = when {
                                    isPaused -> "PAUSED"
                                    isSimulated && samples.isNotEmpty() -> "SIM"
                                    samples.isNotEmpty() -> "LIVE"
                                    else -> "WAIT"
                                },
                                color = when {
                                    isPaused -> OfficialCyan
                                    isSimulated && samples.isNotEmpty() -> AmberWarning
                                    samples.isNotEmpty() -> TelemetryEmerald
                                    else -> skin.textMuted
                                },
                                dot = !isPaused && samples.isNotEmpty(),
                            )
                        }
                        Text(
                            text = "Real-time WHP · Weight · RPM · OBD Accel / MAF",
                            style = MaterialTheme.typography.bodySmall,
                            color = skin.textMuted,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (isPaused) {
                                    isPaused = false
                                    scrubAnchor = null
                                } else {
                                    frozenSamples = samples
                                    isPaused = true
                                }
                            },
                            enabled = samples.isNotEmpty() || isPaused,
                            modifier = Modifier.testTag("live_power_pause_button"),
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = if (isPaused) "Resume live power chart" else "Pause live power chart",
                                tint = if (isPaused) OfficialCyan else skin.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                isPaused = false
                                frozenSamples = emptyList()
                                scrubAnchor = null
                                onResetChart()
                            },
                            enabled = samples.isNotEmpty() || frozenSamples.isNotEmpty(),
                            modifier = Modifier.testTag("live_power_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "Reset live power chart and peaks",
                                tint = if (samples.isNotEmpty()) skin.textMuted else skin.textDim,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Live Hero Metrics Strip (WHP / Torque / Crank BHP / Power-to-Weight)
                Surface(
                    color = skin.recessedSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, skin.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        PowerReadoutCell(
                            label = "WHEEL HP",
                            value = focusedSample?.let { String.format(Locale.US, "%.0f", it.wheelHp) } ?: "--",
                            sub = if (peakSummary.peakWheelHp > 0.5) {
                                "Pk ${peakSummary.peakWheelHp.roundToInt()}" +
                                    (peakSummary.peakWheelHpRpm?.let { " @${it.roundToInt()}" }.orEmpty())
                            } else "whp",
                            accent = CrimsonRedline,
                            modifier = Modifier.weight(1.1f),
                        )
                        PowerReadoutCell(
                            label = "TORQUE ($torqueUnit)",
                            value = focusedSample?.let { String.format(Locale.US, "%.0f", torqueOf(it)) } ?: "--",
                            sub = if (peakTq > 0.5) {
                                "Pk ${peakTq.roundToInt()}" +
                                    (peakSummary.peakWheelTorqueRpm?.let { " @${it.roundToInt()}" }.orEmpty())
                            } else torqueUnit,
                            accent = OfficialCyan,
                            modifier = Modifier.weight(1.1f),
                        )
                        PowerReadoutCell(
                            label = "CRANK BHP",
                            value = focusedSample?.let { String.format(Locale.US, "%.0f", it.crankHp) } ?: "--",
                            sub = "${dynoConfig.drivetrain.label} -${dynoConfig.effectiveLossPct.toInt()}%",
                            accent = AmberWarning,
                            modifier = Modifier.weight(0.95f),
                        )
                        val pwText = when {
                            focusedSample == null -> "--"
                            unitSystem == UnitSystem.METRIC ->
                                String.format(Locale.US, "%.0f", focusedSample.powerToWeightWhpPerTon)
                            else -> focusedSample.powerToWeightLbPerWhp?.let {
                                String.format(Locale.US, "%.1f", it)
                            } ?: "--"
                        }
                        PowerReadoutCell(
                            label = if (unitSystem == UnitSystem.METRIC) "WHP / T" else "LB / WHP",
                            value = pwText,
                            sub = if (unitSystem == UnitSystem.METRIC) "tonne" else "per whp",
                            accent = TelemetryEmerald,
                            modifier = Modifier.weight(0.95f),
                        )
                    }
                }

                // Live Inputs Bar: RPM + MAF + Editable Vehicle Weight
                Surface(
                    color = skin.screenBg.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, skin.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(0.9f)) {
                            Text("LIVE RPM", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = skin.textMuted)
                            Text(
                                text = liveRpm?.let { "${it.roundToInt()}" } ?: "--",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = skin.seriesRpm,
                            )
                        }
                        Column(modifier = Modifier.weight(0.95f)) {
                            Text("MAF AIR FLOW", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = skin.textMuted)
                            Text(
                                text = liveMaf?.let { String.format(Locale.US, "%.1f g/s", it) } ?: "--",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (mafMissingWarning) AmberWarning else skin.textPrimary,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            IconButton(
                                onClick = {
                                    onUpdateTotalWeightKg((dynoConfig.totalWeightKg - weightStepKg).coerceAtLeast(450.0))
                                },
                                modifier = Modifier.testTag("live_power_weight_minus"),
                            ) {
                                Icon(
                                    Icons.Filled.Remove,
                                    contentDescription = "Decrease vehicle weight",
                                    tint = skin.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showWeightDialog = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("live_power_weight_button"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Scale,
                                        contentDescription = null,
                                        tint = OfficialCyan,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text("WEIGHT", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = OfficialCyan)
                                }
                                Text(
                                    text = "${displayWeight.roundToInt()} $weightUnit",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PureWhite,
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateTotalWeightKg((dynoConfig.totalWeightKg + weightStepKg).coerceAtMost(4500.0))
                                },
                                modifier = Modifier.testTag("live_power_weight_plus"),
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = "Increase vehicle weight",
                                    tint = skin.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // Controls Row: Time Window, Axis Mode, Crank Toggle, Fuel Profile, Weight Blend Mode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LivePowerAxisMode.entries.forEach { mode ->
                        val selected = axisMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = {
                                axisMode = mode
                                scrubAnchor = null
                            },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonRedline,
                                selectedLabelColor = PureWhite,
                                containerColor = skin.screenBg,
                                labelColor = skin.textMuted,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_power_axis_${mode.name.lowercase(Locale.US)}"),
                        )
                    }

                    if (axisMode == LivePowerAxisMode.TIME) {
                        PowerTimeWindow.entries.forEach { w ->
                            val selected = selectedWindow == w
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedWindow = w
                                    scrubAnchor = null
                                },
                                label = { Text(w.label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = skin.recessedSurface,
                                    selectedLabelColor = PureWhite,
                                    containerColor = skin.screenBg,
                                    labelColor = skin.textMuted,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("live_power_window_${w.seconds}s"),
                            )
                        }
                    }

                    FilterChip(
                        selected = showCrankHp,
                        onClick = { showCrankHp = !showCrankHp },
                        label = { Text("Crank BHP", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberWarning.copy(alpha = 0.24f),
                            selectedLabelColor = AmberWarning,
                            containerColor = skin.screenBg,
                            labelColor = skin.textMuted,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("live_power_crank_toggle"),
                    )

                    PowerEstimationMode.entries.forEach { m ->
                        val selected = estimationMode == m
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectEstimationMode(m) },
                            label = { Text(m.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                selectedLabelColor = TelemetryEmerald,
                                containerColor = skin.screenBg,
                                labelColor = skin.textMuted,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_power_mode_${m.name.lowercase(Locale.US)}"),
                        )
                    }

                    PowerFuelProfile.entries.forEach { profile ->
                        val selected = fuelProfile == profile
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFuelProfile(profile) },
                            label = { Text(profile.shortLabel, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                selectedLabelColor = OfficialCyan,
                                containerColor = skin.screenBg,
                                labelColor = skin.textMuted,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_power_fuel_${profile.name.lowercase(Locale.US)}"),
                        )
                    }
                }

                // Missing MAF actionable banner (offers instant switch to pure OBD Accel + Weight mode)
                AnimatedVisibility(visible = mafMissingWarning) {
                    Surface(
                        color = AmberWarning.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "MAF (0110) unavailable — use OBD Accel mode for live WHP from speed Δv/dt & weight.",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning,
                                modifier = Modifier.weight(1f),
                            )
                            FilterChip(
                                selected = false,
                                onClick = { onSelectEstimationMode(PowerEstimationMode.ACCEL_WEIGHT) },
                                label = { Text("OBD Accel", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("live_power_switch_accel_chip"),
                            )
                        }
                    }
                }

                // Live OBD Acceleration / Drag Loss telemetry pill row
                focusedSample?.let { pt ->
                    if (pt.accelG != null || pt.aeroLossHp > 0.0 || pt.rollingLossHp > 0.0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(skin.recessedSurface, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "SRC: ${pt.estimationSource}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TelemetryEmerald,
                            )
                            pt.accelG?.let { g ->
                                Text(
                                    text = String.format(Locale.US, "ACCEL: %+.2f G", g),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OfficialCyan,
                                )
                            }
                            Text(
                                text = String.format(Locale.US, "DRAG: %.1f hp", pt.aeroLossHp + pt.rollingLossHp),
                                style = MaterialTheme.typography.labelSmall,
                                color = skin.textMuted,
                            )
                        }
                    }
                }

                // Floating Scrub Inspector Strip
                AnimatedVisibility(visible = isInspecting && focusedSample != null) {
                    focusedSample?.let { pt ->
                        val ageSec = if (latestTs > 0L) ((latestTs - pt.timestampMs) / 1000.0).coerceAtLeast(0.0) else 0.0
                        Surface(
                            color = skin.recessedSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_power_inspector_strip"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (axisMode == LivePowerAxisMode.RPM) {
                                        "${pt.rpm.roundToInt()} RPM"
                                    } else {
                                        String.format(Locale.US, "T-%.1fs", ageSec)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OfficialCyan,
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f whp", pt.wheelHp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = CrimsonRedline,
                                )
                                Text(
                                    text = String.format(Locale.US, "%.0f %s", torqueOf(pt), torqueUnit),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = OfficialCyan,
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f g/s", pt.mafGramsPerSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = skin.textPrimary,
                                )
                            }
                        }
                    }
                }

                // Plot Area
                if (plottedSamples.size < 2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(178.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(skin.screenBg.copy(alpha = 0.65f))
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = CrimsonRedline.copy(alpha = 0.8f),
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = if (plottedSamples.isEmpty()) "Waiting for Live RPM & MAF" else "Collecting Next Sample…",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = skin.textPrimary,
                        )
                        Text(
                            text = "Connect an ELM327 adapter or launch the simulator to plot real-time wheel horsepower and torque curves using your vehicle weight.",
                            style = MaterialTheme.typography.bodySmall,
                            color = skin.textMuted,
                        )
                    }
                } else {
                    val windowMs = (selectedWindow.seconds * 1_000L).toDouble()
                    val startTs = latestTs - windowMs
                    val minRpm = (plottedSamples.minOf { it.rpm } - 150.0).coerceAtLeast(400.0)
                    val maxRpm = (plottedSamples.maxOf { it.rpm } + 150.0).coerceAtLeast(minRpm + 500.0)

                    val maxHpRaw = maxOf(
                        plottedSamples.maxOf { it.wheelHp },
                        if (showCrankHp) plottedSamples.maxOf { it.crankHp } else 0.0,
                        plottedSamples.mapNotNull { it.accelCrossCheckWhp }.maxOrNull() ?: 0.0,
                    ).coerceAtLeast(30.0)
                    val maxTqRaw = plottedSamples.maxOf(torqueOf).coerceAtLeast(40.0)

                    // Share Y scale in Imperial HP/lb-ft RPM mode so 5252 RPM crossover holds visually!
                    val shareScale = unitSystem == UnitSystem.IMPERIAL && axisMode == LivePowerAxisMode.RPM
                    val maxHpAxis = if (shareScale) {
                        roundUpNicePower(maxOf(maxHpRaw, maxTqRaw) * 1.15)
                    } else {
                        roundUpNicePower(maxHpRaw * 1.18)
                    }
                    val maxTqAxis = if (shareScale) maxHpAxis else roundUpNicePower(maxTqRaw * 1.18)

                    val textMeasurer = rememberTextMeasurer()
                    val axisStyle = TextStyle(color = skin.textDim, fontSize = 9.sp, fontWeight = FontWeight.Medium)

                    fun updateScrub(xPx: Float, widthPx: Float) {
                        val frac = (xPx / widthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        scrubAnchor = if (axisMode == LivePowerAxisMode.RPM) {
                            minRpm + frac * (maxRpm - minRpm)
                        } else {
                            startTs + frac * windowMs
                        }
                    }

                    // Y-axis max labels row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${maxHpAxis.toInt()} HP",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = CrimsonRedline,
                        )
                        if (axisMode == LivePowerAxisMode.RPM && shareScale) {
                            Text(
                                text = "5252 RPM crossover",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = skin.textMuted,
                            )
                        }
                        Text(
                            text = "${maxTqAxis.toInt()} $torqueUnit",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = OfficialCyan,
                        )
                    }

                    Surface(
                        color = skin.screenBg.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, skin.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(194.dp)
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .pointerInput(plottedSamples, axisMode, selectedWindow) {
                                    detectTapGestures(
                                        onTap = { updateScrub(it.x, size.width.toFloat()) },
                                        onDoubleTap = {
                                            scrubAnchor = null
                                            isPaused = false
                                        },
                                    )
                                }
                                .pointerInput(plottedSamples, axisMode, selectedWindow) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { updateScrub(it.x, size.width.toFloat()) },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            updateScrub(change.position.x, size.width.toFloat())
                                        },
                                    )
                                },
                        ) {
                            val w = size.width
                            val h = size.height
                            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

                            // Gridlines
                            for (i in 0..4) {
                                val gy = h * (i / 4f)
                                drawLine(
                                    color = skin.border.copy(alpha = 0.50f),
                                    start = Offset(0f, gy),
                                    end = Offset(w, gy),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                            for (q in 1..3) {
                                val gx = w * (q / 4f)
                                drawLine(
                                    color = skin.border.copy(alpha = 0.30f),
                                    start = Offset(gx, 0f),
                                    end = Offset(gx, h),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }

                            fun toX(pt: LivePowerSample): Float {
                                val frac = if (axisMode == LivePowerAxisMode.RPM) {
                                    (pt.rpm - minRpm) / (maxRpm - minRpm)
                                } else {
                                    (pt.timestampMs - startTs) / windowMs
                                }
                                return (frac.coerceIn(0.0, 1.0) * w).toFloat()
                            }

                            fun toHpY(hp: Double): Float =
                                (h * (1.0 - (hp / maxHpAxis).coerceIn(0.0, 1.0))).toFloat()

                            fun toTqY(tq: Double): Float =
                                (h * (1.0 - (tq / maxTqAxis).coerceIn(0.0, 1.0))).toFloat()

                            // 5252 RPM guide when in Imperial RPM mode
                            if (shareScale && 5252.0 in minRpm..maxRpm) {
                                val x5252 = (((5252.0 - minRpm) / (maxRpm - minRpm)) * w).toFloat()
                                drawLine(
                                    color = PureWhite.copy(alpha = 0.28f),
                                    start = Offset(x5252, 0f),
                                    end = Offset(x5252, h),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = dash,
                                )
                            }

                            val hpCoords = plottedSamples.map { Offset(toX(it), toHpY(it.wheelHp)) }
                            val tqCoords = plottedSamples.map { Offset(toX(it), toTqY(torqueOf(it))) }
                            val crankCoords = plottedSamples.map { Offset(toX(it), toHpY(it.crankHp)) }

                            // Mid-axis subtle 50% label
                            val midLabel = textMeasurer.measure("${(maxHpAxis / 2).toInt()}", style = axisStyle)
                            drawText(midLabel, topLeft = Offset(2f, (h - midLabel.size.height) / 2f))

                            // Optional Crank BHP dashed line
                            if (showCrankHp && crankCoords.size >= 2) {
                                val crankPath = buildSmoothCurve(crankCoords)
                                drawPath(
                                    path = crankPath,
                                    color = AmberWarning.copy(alpha = 0.72f),
                                    style = Stroke(width = 1.8.dp.toPx(), pathEffect = dash, cap = StrokeCap.Round),
                                )
                            }

                            // Wheel HP gradient fill + curve
                            val hpPath = buildSmoothCurve(hpCoords)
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

                            // Wheel Torque curve
                            val tqPath = buildSmoothCurve(tqCoords)
                            drawPath(
                                path = tqPath,
                                color = OfficialCyan,
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )

                            // Subtle road-load accel cross-check dots when moving
                            plottedSamples.forEach { pt ->
                                pt.accelCrossCheckWhp?.let { aWhp ->
                                    drawCircle(
                                        color = TelemetryEmerald.copy(alpha = 0.75f),
                                        radius = 2.8.dp.toPx(),
                                        center = Offset(toX(pt), toHpY(aWhp)),
                                    )
                                }
                            }

                            // Live tip markers
                            val tipHp = hpCoords.last()
                            val tipTq = tqCoords.last()
                            drawCircle(color = CrimsonRedline.copy(alpha = 0.35f), radius = 6.dp.toPx(), center = tipHp)
                            drawCircle(color = PureWhite, radius = 3.dp.toPx(), center = tipHp)
                            drawCircle(color = OfficialCyan.copy(alpha = 0.35f), radius = 5.5.dp.toPx(), center = tipTq)
                            drawCircle(color = PureWhite, radius = 2.8.dp.toPx(), center = tipTq)

                            // Scrub crosshair
                            if (safeScrubIdx != null && safeScrubIdx in plottedSamples.indices) {
                                val cx = hpCoords[safeScrubIdx].x
                                drawLine(
                                    color = PureWhite.copy(alpha = 0.65f),
                                    start = Offset(cx, 0f),
                                    end = Offset(cx, h),
                                    strokeWidth = 1.2.dp.toPx(),
                                )
                                drawCircle(color = CrimsonRedline, radius = 5.dp.toPx(), center = hpCoords[safeScrubIdx])
                                drawCircle(color = OfficialCyan, radius = 5.dp.toPx(), center = tqCoords[safeScrubIdx])
                            }
                        }
                    }

                    // X-axis footer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (axisMode == LivePowerAxisMode.RPM) {
                            Text("${minRpm.roundToInt()} RPM", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = skin.textDim)
                            Text("${((minRpm + maxRpm) / 2.0).roundToInt()} RPM", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = skin.textMuted)
                            Text("${maxRpm.roundToInt()} RPM", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = skin.textDim)
                        } else {
                            Text("-${selectedWindow.seconds}s", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = skin.textDim)
                            Text("-${selectedWindow.seconds / 2}s", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = skin.textMuted)
                            if (isInspecting) {
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = OfficialCyan,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(OfficialCyan.copy(alpha = 0.16f))
                                        .clickable {
                                            scrubAnchor = null
                                            isPaused = false
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("live_power_resume_live_button"),
                                )
                            } else {
                                Text("NOW", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = CrimsonRedline)
                            }
                        }
                    }
                }

                // Legend & footer link
                HorizontalDivider(color = skin.border)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LegendSwatch("WHP", CrimsonRedline)
                        LegendSwatch(torqueUnit, OfficialCyan)
                        if (showCrankHp) LegendSwatch("BHP", AmberWarning)
                        LegendSwatch("Accel", TelemetryEmerald)
                    }
                    if (onOpenVirtualDyno != null) {
                        TextButton(
                            onClick = onOpenVirtualDyno,
                            modifier = Modifier.testTag("live_power_open_dyno_button"),
                        ) {
                            Text("Full Dyno", color = OfficialCyan, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }

                focusedSample?.let { pt ->
                    val accelNote = pt.accelCrossCheckWhp?.let {
                        String.format(Locale.US, " · Accel x-check %.0f whp", it)
                    }.orEmpty()
                    Text(
                        text = String.format(
                            Locale.US,
                            "%s · AFR %.1f · SAE %.2f · %s%s",
                            fuelProfile.label,
                            pt.effectiveAfr,
                            pt.saeFactor,
                            if (pt.isBlendedWithAccel) "Blended MAF + Weight Accel" else "MAF + RPM",
                            accelNote,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = skin.textDim,
                    )
                }
            }
        }
    }

    if (showWeightDialog) {
        VehicleWeightInputDialog(
            currentTotalWeightKg = dynoConfig.totalWeightKg,
            unitSystem = unitSystem,
            onDismiss = { showWeightDialog = false },
            onSaveKg = { newKg ->
                onUpdateTotalWeightKg(newKg)
                showWeightDialog = false
            },
        )
    }
}

@Composable
private fun PowerReadoutCell(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.4.sp),
            color = skin.textMuted,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
            color = accent,
            maxLines = 1,
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = skin.textDim,
            maxLines = 1,
        )
    }
}

@Composable
private fun LegendSwatch(label: String, color: Color) {
    val skin = LocalGaugeSkin.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = skin.textMuted,
        )
    }
}

@Composable
private fun VehicleWeightInputDialog(
    currentTotalWeightKg: Double,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
    onSaveKg: (Double) -> Unit,
) {
    val isMetric = unitSystem == UnitSystem.METRIC
    val initialDisplay = if (isMetric) currentTotalWeightKg.roundToInt() else (currentTotalWeightKg * KG_TO_LB).roundToInt()
    var weightText by remember { mutableStateOf(initialDisplay.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vehicle Total Weight") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter curb weight plus driver & cargo (${if (isMetric) "kg" else "lb"}). Syncs with Virtual Dyno.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter(Char::isDigit) },
                    label = { Text(if (isMetric) "Weight (kg)" else "Weight (lb)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OfficialCyan,
                        focusedLabelColor = OfficialCyan,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_power_weight_dialog_input"),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val raw = weightText.toDoubleOrNull()
                    if (raw != null && raw > 0.0) {
                        val kg = if (isMetric) raw else raw / KG_TO_LB
                        onSaveKg(kg.coerceIn(450.0, 4500.0))
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("live_power_weight_dialog_save"),
            ) {
                Text("Apply", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun buildSmoothCurve(points: List<Offset>): Path {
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
    val last = points.last()
    path.lineTo(last.x, last.y)
    return path
}

private fun roundUpNicePower(value: Double): Double {
    val step = when {
        value <= 120 -> 20.0
        value <= 300 -> 50.0
        value <= 800 -> 100.0
        else -> 200.0
    }
    return ceil(value / step) * step
}
