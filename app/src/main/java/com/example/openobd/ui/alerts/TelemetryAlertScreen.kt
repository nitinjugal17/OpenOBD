package com.example.openobd.ui.alerts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.alerts.AlertDirection
import com.example.openobd.domain.alerts.AlertToneStyle
import com.example.openobd.domain.alerts.TelemetryAlertConfig
import com.example.openobd.domain.alerts.TelemetryAlertRule
import com.example.openobd.domain.alerts.TelemetryAlertUnits
import com.example.openobd.domain.alerts.TriggeredTelemetryAlert
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@Composable
fun TelemetryAlertScreen(
    config: TelemetryAlertConfig,
    activeAlerts: List<TriggeredTelemetryAlert>,
    unitSystem: UnitSystem,
    onUpdateConfig: (TelemetryAlertConfig) -> Unit,
    onTestRule: (TelemetryAlertRule) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<TelemetryAlertRule?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("telemetry_alert_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("alerts_close_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column {
                        Text("ALERT THRESHOLDS", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black), color = PureWhite)
                        Text("Audio, haptic & visual warning limits", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                }
                IconButton(
                    onClick = { onUpdateConfig(config.copy(masterMute = !config.masterMute)) },
                    modifier = Modifier.testTag("alerts_master_mute_button"),
                ) {
                    Icon(
                        imageVector = if (config.masterMute) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                        contentDescription = if (config.masterMute) "Unmute alert audio" else "Mute alert audio",
                        tint = if (config.masterMute) AmberWarning else TelemetryEmerald,
                    )
                }
                IconButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("alerts_add_rule_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add alert threshold", tint = OfficialCyan)
                }
            }
        }

        // Global Controls Card
        item {
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (activeAlerts.isNotEmpty()) CrimsonRedline.copy(alpha = 0.7f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Master Audio Mute", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                            Text("Silence tones & vibration while keeping visual alerts", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = config.masterMute,
                            onCheckedChange = { onUpdateConfig(config.copy(masterMute = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = AmberWarning),
                            modifier = Modifier.testTag("alerts_master_mute_switch"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pulsing Visual Banner", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                            Text("Flash crimson HUD banner on dashboard on breach", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = config.visualPulseEnabled,
                            onCheckedChange = { onUpdateConfig(config.copy(visualPulseEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = OfficialCyan),
                        )
                    }
                    OutlinedButton(
                        onClick = { onUpdateConfig(TelemetryAlertConfig.DEFAULT) },
                        modifier = Modifier.fillMaxWidth().testTag("alerts_reset_defaults_button"),
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset Default Limits")
                    }
                }
            }
        }

        // Active Breaches Strip (if any)
        if (activeAlerts.isNotEmpty()) {
            item {
                TelemetryAlertHudBanner(
                    activeAlerts = activeAlerts,
                    unitSystem = unitSystem,
                    masterMute = config.masterMute,
                    visualPulseEnabled = config.visualPulseEnabled,
                    onToggleMute = { onUpdateConfig(config.copy(masterMute = !config.masterMute)) },
                    onConfigure = {},
                    showConfigureButton = false,
                )
            }
        }

        // Rules List
        items(config.rules, key = { it.id }) { rule ->
            val breached = activeAlerts.any { it.rule.id == rule.id }
            val limitText = TelemetryAlertUnits.formatMetricValue(rule.metric, rule.thresholdMetricValue, unitSystem)
            val accent = when {
                breached -> CrimsonRedline
                !rule.enabled -> GunmetalMuted
                rule.direction == AlertDirection.BELOW -> AmberWarning
                else -> OfficialCyan
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = if (breached) 0.85f else 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alert_rule_card_${rule.id}"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(rule.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = if (rule.enabled) PureWhite else GunmetalMuted)
                                if (breached) {
                                    StatusPill(label = "ACTIVE", color = CrimsonRedline, dot = true)
                                }
                            }
                            Text(
                                text = "${rule.metric.shortLabel} ${rule.direction.symbol} $limitText · Cooldown ${rule.cooldownSeconds}s",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent,
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { enabled ->
                                onUpdateConfig(config.copy(rules = config.rules.map { if (it.id == rule.id) it.copy(enabled = enabled) else it }))
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = TelemetryEmerald),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (rule.audioEnabled && rule.toneStyle != AlertToneStyle.NONE) Icons.Filled.VolumeUp else Icons.Filled.NotificationsOff,
                                contentDescription = null,
                                tint = if (rule.audioEnabled) OfficialCyan else GunmetalMuted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(rule.toneStyle.label, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                            if (rule.hapticEnabled) {
                                Icon(Icons.Filled.Vibration, contentDescription = "Haptic enabled", tint = AmberWarning, modifier = Modifier.size(16.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onTestRule(rule) },
                                modifier = Modifier.testTag("alert_test_${rule.id}"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = TelemetryEmerald)
                                Text("Test", color = TelemetryEmerald)
                            }
                            IconButton(onClick = { editingRule = rule }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit threshold", tint = SteelSilver)
                            }
                            IconButton(onClick = {
                                onUpdateConfig(config.copy(rules = config.rules.filterNot { it.id == rule.id }))
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete threshold", tint = CrimsonRedline)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddDialog) {
        AlertRuleEditorDialog(
            title = "Add Custom Alert Limit",
            initial = TelemetryAlertRule(
                metric = TelemetryMetric.MAP,
                label = "Custom Boost Limit",
                direction = AlertDirection.ABOVE,
                thresholdMetricValue = 210.0,
            ),
            unitSystem = unitSystem,
            onDismiss = { showAddDialog = false },
            onSave = { rule ->
                onUpdateConfig(config.copy(rules = config.rules + rule))
                showAddDialog = false
            },
        )
    }

    editingRule?.let { target ->
        AlertRuleEditorDialog(
            title = "Edit ${target.label}",
            initial = target,
            unitSystem = unitSystem,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                onUpdateConfig(config.copy(rules = config.rules.map { if (it.id == target.id) updated else it }))
                editingRule = null
            },
        )
    }
}

/**
 * Reusable live pulsing visual alert HUD banner displayed on the Live Dashboard whenever
 * one or more custom audio/visual alert thresholds are breached.
 */
@Composable
fun TelemetryAlertHudBanner(
    activeAlerts: List<TriggeredTelemetryAlert>,
    unitSystem: UnitSystem,
    masterMute: Boolean,
    visualPulseEnabled: Boolean,
    onToggleMute: () -> Unit,
    onConfigure: () -> Unit,
    showConfigureButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (activeAlerts.isEmpty()) return
    val infinite = rememberInfiniteTransition(label = "hud_alert_pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
        label = "hud_alert_alpha",
    )
    val effectiveAlpha = if (visualPulseEnabled) pulse else 0.9f
    val borderColor = CrimsonRedline.copy(alpha = effectiveAlpha)

    Surface(
        color = CrimsonRedline.copy(alpha = if (visualPulseEnabled) 0.16f + (pulse * 0.12f) else 0.2f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_active_alert_hud"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Warning, contentDescription = "Active threshold breach", tint = CrimsonRedline, modifier = Modifier.size(20.dp))
                    Text(
                        text = "${activeAlerts.size} LIMIT ALERT${if (activeAlerts.size > 1) "S" else ""} ACTIVE",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                        color = PureWhite,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleMute, modifier = Modifier.testTag("hud_alert_mute_button")) {
                        Icon(
                            imageVector = if (masterMute) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                            contentDescription = if (masterMute) "Unmute alerts" else "Mute alerts",
                            tint = if (masterMute) AmberWarning else PureWhite,
                        )
                    }
                    if (showConfigureButton) {
                        TextButton(onClick = onConfigure, modifier = Modifier.testTag("hud_alert_config_button")) {
                            Text("Edit", color = OfficialCyan)
                        }
                    }
                }
            }
            activeAlerts.take(3).forEach { alert ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(alert.rule.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(
                        text = "${alert.formattedCurrent(unitSystem)} ${alert.rule.direction.symbol} ${alert.formattedThreshold(unitSystem)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Black),
                        color = CrimsonRedline,
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertRuleEditorDialog(
    title: String,
    initial: TelemetryAlertRule,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
    onSave: (TelemetryAlertRule) -> Unit,
) {
    var metric by remember { mutableStateOf(initial.metric) }
    var label by remember { mutableStateOf(initial.label) }
    var direction by remember { mutableStateOf(initial.direction) }
    var thresholdText by remember {
        mutableStateOf(
            String.format(
                Locale.US,
                "%.1f",
                TelemetryAlertUnits.metricToDisplay(initial.metric, initial.thresholdMetricValue, unitSystem),
            ).removeSuffix(".0")
        )
    }
    var toneStyle by remember { mutableStateOf(initial.toneStyle) }
    var audioOn by remember { mutableStateOf(initial.audioEnabled) }
    var hapticOn by remember { mutableStateOf(initial.hapticEnabled) }
    var cooldownSec by remember { mutableFloatStateOf(initial.cooldownSeconds.toFloat()) }
    val unitLabel = TelemetryAlertUnits.unitLabel(metric, unitSystem)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        title = { Text(title, color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Parameter", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TelemetryAlertUnits.SUPPORTED_METRICS.forEach { m ->
                        FilterChip(
                            selected = metric == m,
                            onClick = {
                                metric = m
                                if (label.startsWith("Custom ") || label == initial.label) {
                                    label = "${m.shortLabel} Alert"
                                }
                            },
                            label = { Text(m.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.25f),
                                selectedLabelColor = OfficialCyan,
                            ),
                        )
                    }
                }
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Alert Label") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AlertDirection.entries.forEach { d ->
                        FilterChip(
                            selected = direction == d,
                            onClick = { direction = d },
                            label = { Text("${d.symbol} ${d.label}") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = { Text("Limit ($unitLabel)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                Text("Tone Style", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlertToneStyle.entries.forEach { t ->
                        FilterChip(
                            selected = toneStyle == t,
                            onClick = {
                                toneStyle = t
                                audioOn = t != AlertToneStyle.NONE
                            },
                            label = { Text(t.label) },
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Audio Tone", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Switch(checked = audioOn, onCheckedChange = { audioOn = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Haptic Vibration", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    Switch(checked = hapticOn, onCheckedChange = { hapticOn = it })
                }
                Text("Repeat cooldown: ${cooldownSec.toInt()}s", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                Slider(value = cooldownSec, onValueChange = { cooldownSec = it }, valueRange = 2f..30f)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val displayVal = thresholdText.toDoubleOrNull() ?: TelemetryAlertUnits.metricToDisplay(metric, initial.thresholdMetricValue, unitSystem)
                    val canonicalMetric = TelemetryAlertUnits.displayToMetric(metric, displayVal, unitSystem)
                    onSave(
                        initial.copy(
                            metric = metric,
                            label = label.trim().ifBlank { "${metric.shortLabel} Alert" },
                            direction = direction,
                            thresholdMetricValue = canonicalMetric,
                            audioEnabled = audioOn,
                            hapticEnabled = hapticOn,
                            toneStyle = toneStyle,
                            cooldownSeconds = cooldownSec.toInt().coerceIn(2, 30),
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
            ) {
                Text("Save", color = ObsidianBlack)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
