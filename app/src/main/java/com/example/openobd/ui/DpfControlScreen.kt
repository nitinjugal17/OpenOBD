package com.example.openobd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.obd.CleanupStepStatus
import com.example.openobd.domain.obd.DpfCleanupOutcome
import com.example.openobd.domain.obd.DpfCleanupReport
import com.example.openobd.domain.obd.DpfCleanupStep
import com.example.openobd.domain.obd.DpfDecoder
import com.example.openobd.domain.obd.DpfHealthLevel
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.ui.components.DpfAshMonitorCard
import com.example.openobd.ui.components.DpfSootArcGauge
import com.example.openobd.ui.components.SectionHeader
import com.example.openobd.ui.components.StatusPill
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
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@Composable
fun DpfControlScreen(
    dpfSnapshot: DpfSnapshot?,
    cleanupReport: DpfCleanupReport?,
    cleanupSteps: List<DpfCleanupStep>,
    isBusy: Boolean,
    isConnected: Boolean,
    ecuSettingsLocked: Boolean,
    coolantTempC: Double?,
    speedKmh: Double?,
    batteryVoltageV: Double?,
    activeDtcs: List<DtcRecord>,
    unitSystem: UnitSystem,
    onRefreshDpf: () -> Unit,
    onStartRegen: () -> Unit,
    onResetAdaptation: () -> Unit,
    onOpenEcuControls: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var showRegenConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val health = dpfSnapshot?.healthLevel ?: DpfHealthLevel.UNSUPPORTED
    val healthColor = dpfHealthColor(health)
    val preconditions = remember(coolantTempC, speedKmh, batteryVoltageV, activeDtcs, dpfSnapshot?.sootLoadPct) {
        DpfDecoder.evaluatePreconditions(
            coolantTempC = coolantTempC,
            speedKmh = speedKmh,
            batteryVoltageV = batteryVoltageV,
            activeDtcs = activeDtcs,
            sootLoadPct = dpfSnapshot?.sootLoadPct,
        )
    }
    val blockersFailed = preconditions.count { it.isBlocker && !it.passed }
    val regenReady = isConnected && !ecuSettingsLocked && !isBusy && blockersFailed == 0

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("dpf_control_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("dpf_close_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to dashboard", tint = PureWhite)
                    }
                    Column {
                        Text("DIESEL DPF SUITE", style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                        Text(
                            text = dpfSnapshot?.systemLabel ?: "Soot · Ash · Pressure · Service Regen",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                }
                IconButton(
                    onClick = onRefreshDpf,
                    enabled = isConnected && !isBusy,
                    modifier = Modifier.testTag("dpf_refresh_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh actual DPF levels", tint = OfficialCyan)
                }
            }
        }

        // Hero Radial Soot Level Gauge & Exhaust Telemetry Card
        item {
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, healthColor.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dpf_hero_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DpfSootArcGauge(
                        sootLoadPct = dpfSnapshot?.sootLoadPct,
                        healthLevel = health,
                        accentColor = healthColor,
                        regenActive = dpfSnapshot?.regenActive == true || isBusy,
                    )

                    Text(
                        text = health.guidance,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (health == DpfHealthLevel.CRITICAL_BLOCKED) CrimsonRedline else SteelSilver,
                    )

                    // Key Exhaust & Filter Telemetry Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val (dpVal, dpUnit) = UnitFormatter.formatPressure(dpfSnapshot?.diffPressureKpa, unitSystem)
                        val (inVal, tUnit) = UnitFormatter.formatTemp(dpfSnapshot?.inletTempC, unitSystem)
                        val (outVal, _) = UnitFormatter.formatTemp(dpfSnapshot?.outletTempC, unitSystem)
                        DpfMetricTile("Diff Pressure", "$dpVal $dpUnit", OfficialCyan, Modifier.weight(1f))
                        DpfMetricTile("Inlet Temp", "$inVal $tUnit", AmberWarning, Modifier.weight(1f))
                        DpfMetricTile("Outlet Temp", "$outVal $tUnit", CrimsonRedline, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val egtText = dpfSnapshot?.egtBank1TempC?.let {
                            val (v, u) = UnitFormatter.formatTemp(it, unitSystem)
                            "$v $u"
                        } ?: "--"
                        val distText = dpfSnapshot?.distanceSinceRegenKm?.let {
                            if (unitSystem == UnitSystem.METRIC) "${it.toInt()} km"
                            else "${(it * 0.621371).toInt()} mi"
                        } ?: "--"
                        val adblueText = dpfSnapshot?.adblueLevelPct?.let { "${it.toInt()}%" } ?: "--"
                        DpfMetricTile("EGT Bank 1", egtText, AmberWarning, Modifier.weight(1f))
                        DpfMetricTile("Since Regen", distText, TelemetryEmerald, Modifier.weight(1f))
                        DpfMetricTile("AdBlue / DEF", adblueText, OfficialCyan, Modifier.weight(1f))
                    }
                    Text(
                        text = dpfSnapshot?.dataSourceNote ?: "Connect a diesel/DPF vehicle to read live soot levels",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
            }
        }

        // Dedicated Oil Ash Accumulation Monitor Card
        item {
            DpfAshMonitorCard(dpfSnapshot = dpfSnapshot)
        }

        // Manual Forced Regeneration Control Panel
        item {
            val statusLabel = when {
                !isConnected -> "OFFLINE"
                isBusy -> "RUNNING"
                ecuSettingsLocked -> "LOCKED"
                blockersFailed > 0 -> "$blockersFailed BLOCKED"
                else -> "READY"
            }
            val statusColor = when {
                !isConnected -> GunmetalMuted
                isBusy -> AmberWarning
                ecuSettingsLocked -> AmberWarning
                blockersFailed > 0 -> CrimsonRedline
                else -> TelemetryEmerald
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dpf_regen_control_panel"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MANUAL FORCED REGENERATION",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = when {
                                    regenReady -> "All safety checks passed — ready to command UDS 31 01 0F 01"
                                    ecuSettingsLocked -> "Unlock ECU Settings Safety Lock to enable write routines"
                                    !isConnected -> "Connect a diesel vehicle or Diesel DPF Soot simulator"
                                    isBusy -> "Executing routine & polling live exhaust burn-down…"
                                    else -> "Resolve $blockersFailed precondition blocker(s) below before starting"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (regenReady) TelemetryEmerald else SteelSilver,
                            )
                        }
                        StatusPill(label = statusLabel, color = statusColor, dot = isBusy || regenReady)
                    }

                    if (ecuSettingsLocked) {
                        OutlinedButton(
                            onClick = onOpenEcuControls,
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dpf_unlock_ecu_button"),
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Safety Lock ON — Unlock in ECU Controls", color = AmberWarning)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showRegenConfirm = true },
                            enabled = isConnected && !isBusy && !ecuSettingsLocked,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("dpf_start_regen_button"),
                        ) {
                            Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBusy) "Regen Active…" else "Force DPF Regen")
                        }
                        OutlinedButton(
                            onClick = { showResetConfirm = true },
                            enabled = isConnected && !isBusy && !ecuSettingsLocked,
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dpf_reset_adaptation_button"),
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ash Reset", color = OfficialCyan)
                        }
                    }
                    if (isBusy) {
                        LinearProgressIndicator(
                            color = AmberWarning,
                            trackColor = HairlineDivider,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Preconditions Checklist
        item {
            SectionHeader(title = "Regeneration Safety Preconditions")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                preconditions.forEach { check ->
                    val color = when {
                        check.passed -> TelemetryEmerald
                        check.isBlocker -> CrimsonRedline
                        else -> AmberWarning
                    }
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = if (check.passed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = color,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column {
                                    Text(check.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                                    Text(check.requirement, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                }
                            }
                            Text(check.currentValue, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = color)
                        }
                    }
                }
            }
        }

        // Live Cleanup Progress / Last Report
        if (cleanupSteps.isNotEmpty() || cleanupReport != null) {
            item {
                val report = cleanupReport
                val outcomeColor = when (report?.outcome) {
                    DpfCleanupOutcome.REGEN_VERIFIED_CLEAN -> TelemetryEmerald
                    DpfCleanupOutcome.REGEN_PARTIAL,
                    DpfCleanupOutcome.LOCKED_BY_SAFETY -> AmberWarning
                    DpfCleanupOutcome.BLOCKED_PRECONDITIONS,
                    DpfCleanupOutcome.NOT_SUPPORTED_BY_ECU,
                    DpfCleanupOutcome.FAILED -> CrimsonRedline
                    null -> OfficialCyan
                }
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, outcomeColor.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = report?.summary ?: "Executing DPF regeneration workflow…",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = outcomeColor,
                        )
                        if (report != null && (report.beforeSootPct != null || report.beforeDiffPressureKpa != null || report.peakRegenTempC != null)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val sootDelta = if (report.beforeSootPct != null && report.afterSootPct != null) {
                                    "${report.beforeSootPct.toInt()}% → ${report.afterSootPct.toInt()}%"
                                } else "--"
                                val dpDelta = if (report.beforeDiffPressureKpa != null && report.afterDiffPressureKpa != null) {
                                    val (bVal, u) = UnitFormatter.formatPressure(report.beforeDiffPressureKpa, unitSystem)
                                    val (aVal, _) = UnitFormatter.formatPressure(report.afterDiffPressureKpa, unitSystem)
                                    "$bVal→$aVal $u"
                                } else "--"
                                val peakText = report.peakRegenTempC?.let {
                                    val (v, u) = UnitFormatter.formatTemp(it, unitSystem)
                                    "$v $u"
                                } ?: "--"
                                DpfMetricTile("Soot Δ", sootDelta, outcomeColor, Modifier.weight(1f))
                                DpfMetricTile("Pressure Δ", dpDelta, OfficialCyan, Modifier.weight(1f))
                                DpfMetricTile("Peak Temp", peakText, AmberWarning, Modifier.weight(1f))
                            }
                        }
                        val stepsToShow = report?.steps ?: cleanupSteps
                        stepsToShow.forEach { st ->
                            val stColor = when (st.status) {
                                CleanupStepStatus.SUCCESS -> TelemetryEmerald
                                CleanupStepStatus.RUNNING -> OfficialCyan
                                CleanupStepStatus.WARNING -> AmberWarning
                                CleanupStepStatus.ERROR -> CrimsonRedline
                                else -> GunmetalDim
                            }
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(st.title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = stColor)
                                    Text(st.command, style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                                }
                                Text(st.detail, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showRegenConfirm) {
        AlertDialog(
            onDismissRequest = { showRegenConfirm = false },
            containerColor = CarbonSurface,
            title = { Text("Start Stationary DPF Regen?", color = PureWhite) },
            text = {
                Text(
                    "Park outdoors away from flammable materials, set transmission to Park/Neutral with handbrake engaged, and keep the engine idling. Exhaust temperatures may exceed 600 °C during burn-down.",
                    color = SteelSilver,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRegenConfirm = false
                        onStartRegen()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                    modifier = Modifier.testTag("confirm_dpf_regen_button"),
                ) {
                    Text("Start Regen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRegenConfirm = false }) { Text("Cancel", color = GunmetalMuted) }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = CarbonSurface,
            title = { Text("Reset DPF Ash & Sensor Adaptation?", color = PureWhite) },
            text = {
                Text(
                    "Only run this reset after physically cleaning or replacing the DPF filter or differential pressure sensor. Resetting on a clogged filter can cause limp mode or damage.",
                    color = SteelSilver,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetAdaptation()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                    modifier = Modifier.testTag("confirm_dpf_reset_button"),
                ) {
                    Text("Reset Now", color = ObsidianBlack)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel", color = GunmetalMuted) }
            },
        )
    }
}

@Composable
private fun DpfMetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1)
        }
    }
}

fun dpfHealthColor(level: DpfHealthLevel): Color = when (level) {
    DpfHealthLevel.OPTIMAL -> TelemetryEmerald
    DpfHealthLevel.MODERATE -> OfficialCyan
    DpfHealthLevel.HIGH_SOOT -> AmberWarning
    DpfHealthLevel.CRITICAL_BLOCKED -> CrimsonRedline
    DpfHealthLevel.UNSUPPORTED -> GunmetalMuted
}
