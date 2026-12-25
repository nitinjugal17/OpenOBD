package com.example.openobd.ui.wiring

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.wiring.BranchIsolationStatus
import com.example.openobd.domain.wiring.ContinuityDiagnosticVerdict
import com.example.openobd.domain.wiring.ContinuityStepDefinition
import com.example.openobd.domain.wiring.ContinuityTestEngine
import com.example.openobd.domain.wiring.ContinuityTestScenario
import com.example.openobd.domain.wiring.LiveObdSensorCue
import com.example.openobd.domain.wiring.PersistedContinuityState
import com.example.openobd.domain.wiring.ProbeMeterMode
import com.example.openobd.domain.wiring.SensorBranchIsolationState
import com.example.openobd.domain.wiring.WireCheckStatus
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
import java.util.Locale
import kotlin.math.abs

@Composable
fun GuidedContinuityTab(
    continuityState: PersistedContinuityState,
    snapshot: VehicleHealthSnapshot?,
    isConnected: Boolean,
    dtcs: List<DtcRecord>,
    vehicleTitle: String,
    isWideTablet: Boolean,
    onSelectScenario: (ContinuityTestScenario) -> Unit,
    onSaveStepReading: (String, Double?) -> Unit,
    onSaveBranchReading: (String, Double?) -> Unit,
    onResetScenario: (ContinuityTestScenario) -> Unit,
    onShareReport: (String) -> Unit,
) {
    val activeScenario = ContinuityTestScenario.fromId(continuityState.activeScenarioId)
    val steps = remember(activeScenario) { ContinuityTestEngine.stepsFor(activeScenario) }
    var activeStepIdx by remember(activeScenario) { mutableIntStateOf(0) }
    val safeIdx = activeStepIdx.coerceIn(0, steps.lastIndex)
    val currentStep = steps[safeIdx]

    // Baseline snapshot for live OBD wiggle-test delta comparison
    var baselineObd by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }

    val obdCues = remember(snapshot, isConnected, dtcs) {
        ContinuityTestEngine.extractObdSensorCues(snapshot, isConnected, dtcs)
    }

    val verdict = remember(activeScenario, continuityState.stepReadings, continuityState.branchReadings, snapshot, isConnected, dtcs) {
        ContinuityTestEngine.diagnose(
            scenario = activeScenario,
            stepReadings = continuityState.stepReadings,
            branchReadings = continuityState.branchReadings,
            snapshot = snapshot,
            isConnected = isConnected,
            dtcs = dtcs,
        )
    }

    val baselineRefV = continuityState.stepReadings["ref_ecu_out"] ?: continuityState.stepReadings["ref_sensor_end"]
    val branchStates = remember(baselineRefV, continuityState.branchReadings) {
        ContinuityTestEngine.evaluateBranchIsolation(baselineRefV, continuityState.branchReadings)
    }

    val shareText: () -> Unit = {
        val text = ContinuityTestEngine.buildShareReport(
            vehicleTitle = vehicleTitle,
            scenario = activeScenario,
            stepReadings = continuityState.stepReadings,
            branchReadings = continuityState.branchReadings,
            verdict = verdict,
        )
        onShareReport(text)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("guided_continuity_tab"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Scenario selector chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "GUIDED CONTINUITY & VOLTAGE-DROP WIZARD",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = OfficialCyan,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ContinuityTestScenario.entries.forEach { scenario ->
                        val selected = scenario == activeScenario
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onSelectScenario(scenario)
                                activeStepIdx = 0
                            },
                            label = { Text(scenario.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                                selectedLabelColor = PureWhite,
                                containerColor = CarbonSurface,
                                labelColor = GunmetalMuted,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("continuity_scenario_${scenario.id}"),
                        )
                    }
                }
                Text(
                    text = activeScenario.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                )
            }
        }

        // Verdict + OBD live feedback (side-by-side on wide tablets)
        if (isWideTablet) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DiagnosticVerdictCard(
                        verdict = verdict,
                        onShare = shareText,
                        onReset = {
                            onResetScenario(activeScenario)
                            activeStepIdx = 0
                        },
                        modifier = Modifier.weight(1f),
                    )
                    LiveObdFeedbackCard(
                        cues = obdCues,
                        baselineMap = baselineObd,
                        onLockBaseline = {
                            baselineObd = obdCues
                                .mapNotNull { cue -> cue.rawValue?.let { cue.id to it } }
                                .toMap()
                        },
                        onClearBaseline = { baselineObd = emptyMap() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            item {
                DiagnosticVerdictCard(
                    verdict = verdict,
                    onShare = shareText,
                    onReset = {
                        onResetScenario(activeScenario)
                        activeStepIdx = 0
                    },
                )
            }
            item {
                LiveObdFeedbackCard(
                    cues = obdCues,
                    baselineMap = baselineObd,
                    onLockBaseline = {
                        baselineObd = obdCues
                            .mapNotNull { cue -> cue.rawValue?.let { cue.id to it } }
                            .toMap()
                    },
                    onClearBaseline = { baselineObd = emptyMap() },
                )
            }
        }

        // Stepper progress bar + jump pills
        item {
            StepProgressStrip(
                steps = steps,
                activeIdx = safeIdx,
                readings = continuityState.stepReadings,
                onSelectStep = { activeStepIdx = it },
            )
        }

        // Active Step interactive guide card + optional 5V Branch Isolator
        if (isWideTablet && activeScenario == ContinuityTestScenario.SENSOR_REF_5V) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    ActiveStepProbeCard(
                        step = currentStep,
                        totalSteps = steps.size,
                        savedValue = continuityState.stepReadings[currentStep.id],
                        canPrev = safeIdx > 0,
                        canNext = safeIdx < steps.lastIndex,
                        onPrev = { if (safeIdx > 0) activeStepIdx = safeIdx - 1 },
                        onNext = { if (safeIdx < steps.lastIndex) activeStepIdx = safeIdx + 1 },
                        onSaveAndAdvance = { value ->
                            onSaveStepReading(currentStep.id, value)
                            if (value != null && safeIdx < steps.lastIndex) {
                                activeStepIdx = safeIdx + 1
                            }
                        },
                        modifier = Modifier.weight(1.1f),
                    )
                    SensorBranchIsolatorCard(
                        baselineRefV = baselineRefV,
                        branches = branchStates,
                        onSaveBranch = onSaveBranchReading,
                        modifier = Modifier.weight(0.9f),
                    )
                }
            }
        } else {
            item {
                ActiveStepProbeCard(
                    step = currentStep,
                    totalSteps = steps.size,
                    savedValue = continuityState.stepReadings[currentStep.id],
                    canPrev = safeIdx > 0,
                    canNext = safeIdx < steps.lastIndex,
                    onPrev = { if (safeIdx > 0) activeStepIdx = safeIdx - 1 },
                    onNext = { if (safeIdx < steps.lastIndex) activeStepIdx = safeIdx + 1 },
                    onSaveAndAdvance = { value ->
                        onSaveStepReading(currentStep.id, value)
                        if (value != null && safeIdx < steps.lastIndex) {
                            activeStepIdx = safeIdx + 1
                        }
                    },
                )
            }
            if (activeScenario == ContinuityTestScenario.SENSOR_REF_5V) {
                item {
                    SensorBranchIsolatorCard(
                        baselineRefV = baselineRefV,
                        branches = branchStates,
                        onSaveBranch = onSaveBranchReading,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticVerdictCard(
    verdict: ContinuityDiagnosticVerdict,
    onShare: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = wireStatusColor(verdict.severity)
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("continuity_verdict_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (verdict.severity == WireCheckStatus.PASS) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = verdict.headline,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                        color = PureWhite,
                    )
                }
                verdict.computedDropV?.let { drop ->
                    Surface(
                        color = accent.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = String.format(Locale.US, "Δ %.2fV", drop),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Text(
                text = verdict.rootCause,
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.9f),
            )
            Text(
                text = "Next: ${verdict.recommendedAction}",
                style = MaterialTheme.typography.labelSmall,
                color = OfficialCyan,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("continuity_share_button"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share Report", fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("continuity_reset_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", fontSize = 11.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${verdict.completedCount}/${verdict.totalSteps}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = GunmetalMuted,
                )
            }
        }
    }
}

@Composable
private fun LiveObdFeedbackCard(
    cues: List<LiveObdSensorCue>,
    baselineMap: Map<String, Double>,
    onLockBaseline: () -> Unit,
    onClearBaseline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasBaseline = baselineMap.isNotEmpty()
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("continuity_obd_feedback"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "LIVE OBD SENSOR FEEDBACK",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = OfficialCyan,
                    )
                }
                OutlinedButton(
                    onClick = if (hasBaseline) onClearBaseline else onLockBaseline,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("continuity_wiggle_baseline_button"),
                ) {
                    Text(
                        text = if (hasBaseline) "Clear Δ" else "Lock Δ Base",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cues.forEach { cue ->
                    val c = wireStatusColor(cue.status)
                    val baseVal = baselineMap[cue.id]
                    val delta = if (hasBaseline && cue.rawValue != null && baseVal != null) {
                        cue.rawValue - baseVal
                    } else null
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, c.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(cue.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalMuted)
                            Text(
                                text = cue.valueText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = c,
                            )
                            if (delta != null && abs(delta) >= 0.05) {
                                Text(
                                    text = String.format(Locale.US, "Δ %+.2f", delta),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = if (abs(delta) >= 0.3) AmberWarning else TelemetryEmerald,
                                )
                            } else {
                                Text(
                                    text = cue.note,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = GunmetalDim,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepProgressStrip(
    steps: List<ContinuityStepDefinition>,
    activeIdx: Int,
    readings: Map<String, Double>,
    onSelectStep: (Int) -> Unit,
) {
    val doneCount = steps.count { readings.containsKey(it.id) }
    val progress = if (steps.isEmpty()) 0f else doneCount.toFloat() / steps.size.toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
            progress = { progress },
            color = OfficialCyan,
            trackColor = ElevatedPanel,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            steps.forEachIndexed { idx, step ->
                val status = ContinuityTestEngine.evaluateStep(step, readings[step.id])
                val isSelected = idx == activeIdx
                val color = if (isSelected) OfficialCyan else wireStatusColor(status)
                Surface(
                    onClick = { onSelectStep(idx) },
                    color = if (isSelected) OfficialCyan.copy(alpha = 0.2f) else CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, color.copy(alpha = if (isSelected) 0.9f else 0.45f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("continuity_step_pill_${step.order}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(wireStatusColor(status)),
                        )
                        Text(
                            text = "${step.order}. ${step.title}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isSelected) PureWhite else GunmetalMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveStepProbeCard(
    step: ContinuityStepDefinition,
    totalSteps: Int,
    savedValue: Double?,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSaveAndAdvance: (Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember(step.id, savedValue) {
        mutableStateOf(savedValue?.let { formatCleanNumber(it) }.orEmpty())
    }
    val status = ContinuityTestEngine.evaluateStep(step, savedValue)
    val accent = wireStatusColor(status)
    val isOhmSafety = step.meterMode == ProbeMeterMode.OHMS || step.meterMode == ProbeMeterMode.CONTINUITY

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("continuity_active_step_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "STEP ${step.order} OF $totalSteps · ${step.meterMode.dialLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = OfficialCyan,
                    )
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = PureWhite,
                    )
                }
                Surface(
                    color = accent.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = wireStatusLabel(status),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Safety Key Position pill
            Surface(
                color = if (isOhmSafety) AmberWarning.copy(alpha = 0.16f) else OfficialCyan.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (isOhmSafety) AmberWarning.copy(alpha = 0.6f) else OfficialCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "${step.keyPosition} — ${step.meterMode.safetyNote}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isOhmSafety) AmberWarning else OfficialCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            // Interactive Probe Placement Diagram
            ProbePlacementDiagram(
                redProbe = step.redProbe,
                blackProbe = step.blackProbe,
                meterBadge = step.meterMode.badge,
                statusColor = accent,
                measuredLabel = savedValue?.let { String.format(Locale.US, "%.2f %s", it, step.unit) } ?: "—",
            )

            Text(
                text = step.instruction,
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.92f),
            )
            Text(
                text = "Target Spec: ${formatCleanNumber(step.minPass)} – ${formatCleanNumber(step.maxPass)} ${step.unit}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                color = TelemetryEmerald,
            )

            if (savedValue != null) {
                Text(
                    text = if (status == WireCheckStatus.PASS) step.passHint else step.failHint,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = if (status == WireCheckStatus.PASS) TelemetryEmerald else AmberWarning,
                )
            }

            // Quick tap preset buttons for garage convenience
            if (step.quickPresets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    step.quickPresets.forEach { (label, presetValue) ->
                        Surface(
                            onClick = {
                                draft = formatCleanNumber(presetValue)
                                onSaveAndAdvance(presetValue)
                            },
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = OfficialCyan,
                                )
                            }
                        }
                    }
                }
            }

            // Input & Save
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Meter reading (${step.unit})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OfficialCyan,
                        unfocusedBorderColor = HairlineDivider,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("continuity_step_input"),
                )
                Button(
                    onClick = { onSaveAndAdvance(draft.trim().toDoubleOrNull()) },
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("continuity_save_next_button"),
                ) {
                    Text(if (canNext) "Save & Next" else "Save", fontWeight = FontWeight.Bold)
                }
            }

            // Navigation row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                OutlinedButton(
                    onClick = onPrev,
                    enabled = canPrev,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Previous")
                }
                OutlinedButton(
                    onClick = onNext,
                    enabled = canNext,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Skip / Next")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun ProbePlacementDiagram(
    redProbe: String,
    blackProbe: String,
    meterBadge: String,
    statusColor: Color,
    measuredLabel: String,
) {
    Surface(
        color = ObsidianBlack,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(horizontalAlignment = Alignment.Start, modifier = Modifier.weight(1f)) {
                    Text("RED (+)", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Black), color = CrimsonRedline)
                    Text(redProbe, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 2)
                }
                Surface(
                    color = ElevatedPanel,
                    shape = CircleShape,
                    border = BorderStroke(2.dp, statusColor),
                    modifier = Modifier.size(54.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(meterBadge, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black), color = statusColor)
                        Text(measuredLabel, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontFamily = FontFamily.Monospace), color = PureWhite, maxLines = 1)
                    }
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                    Text("BLACK (−)", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Black), color = GunmetalMuted)
                    Text(blackProbe, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 2)
                }
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
            ) {
                val y = size.height / 2f
                val left = 18f
                val right = size.width - 18f
                val mid = size.width / 2f
                drawLine(
                    color = CrimsonRedline,
                    start = Offset(left, y),
                    end = Offset(mid - 26f, y),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = GunmetalMuted,
                    start = Offset(mid + 26f, y),
                    end = Offset(right, y),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = statusColor.copy(alpha = 0.7f),
                    start = Offset(mid - 22f, y),
                    end = Offset(mid + 22f, y),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                )
                drawCircle(color = CrimsonRedline, radius = 8f, center = Offset(left, y))
                drawCircle(color = PureWhite, radius = 8f, center = Offset(right, y))
            }
        }
    }
}

@Composable
private fun SensorBranchIsolatorCard(
    baselineRefV: Double?,
    branches: List<SensorBranchIsolationState>,
    onSaveBranch: (String, Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("continuity_branch_isolator"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "5V SENSOR BRANCH UNPLUG ISOLATOR",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                color = AmberWarning,
            )
            Text(
                text = if (baselineRefV != null && baselineRefV < 4.70) {
                    String.format(Locale.US, "Baseline rail is LOW (%.2fV). Unplug one sensor at a time and tap its new rail voltage to catch the culprit.", baselineRefV)
                } else {
                    "If the 5V rail sags below 4.7V, unplug shared sensors one at a time and log the resulting voltage below."
                },
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
            )

            branches.forEach { branch ->
                val accent = when (branch.status) {
                    BranchIsolationStatus.RAIL_RECOVERED_CULPRIT -> CrimsonRedline
                    BranchIsolationStatus.RAIL_NORMAL -> TelemetryEmerald
                    BranchIsolationStatus.RAIL_STILL_LOW -> AmberWarning
                    BranchIsolationStatus.UNTESTED -> HairlineDivider
                }
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (branch.status == BranchIsolationStatus.RAIL_RECOVERED_CULPRIT) 1.6.dp else 1.dp, accent),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = branch.sensorName,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = when (branch.status) {
                                    BranchIsolationStatus.RAIL_RECOVERED_CULPRIT -> "CULPRIT!"
                                    BranchIsolationStatus.RAIL_NORMAL -> "OK"
                                    BranchIsolationStatus.RAIL_STILL_LOW -> "STILL LOW"
                                    BranchIsolationStatus.UNTESTED -> "UNTESTED"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                                color = if (branch.status == BranchIsolationStatus.UNTESTED) GunmetalDim else accent,
                            )
                        }
                        Text(branch.note, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        ) {
                            val quickLow = baselineRefV?.takeIf { it < 4.70 } ?: 1.80
                            val lowLabel = String.format(Locale.US, "Still %.1fV", quickLow)
                            Surface(
                                onClick = { onSaveBranch(branch.sensorName, quickLow) },
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(lowLabel, fontSize = 11.sp, color = AmberWarning, fontWeight = FontWeight.Bold)
                                }
                            }
                            Surface(
                                onClick = { onSaveBranch(branch.sensorName, 5.00) },
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.6f)),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text("Back to 5.0V", fontSize = 11.sp, color = TelemetryEmerald, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (branch.measuredRefV != null) {
                                Surface(
                                    onClick = { onSaveBranch(branch.sensorName, null) },
                                    color = ElevatedPanel,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                        Text("Clear", fontSize = 11.sp, color = GunmetalMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCleanNumber(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
