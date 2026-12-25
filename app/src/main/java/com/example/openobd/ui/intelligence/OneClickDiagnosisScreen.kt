package com.example.openobd.ui.intelligence

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.dtc.PitWallFlag
import com.example.openobd.domain.intelligence.DiagStageCategory
import com.example.openobd.domain.intelligence.DiagStageId
import com.example.openobd.domain.intelligence.DiagStageStatus
import com.example.openobd.domain.intelligence.OneClickActionItem
import com.example.openobd.domain.intelligence.OneClickDiagnosisReport
import com.example.openobd.domain.intelligence.OneClickStageResult
import com.example.openobd.domain.intelligence.Vehicle360ToolTarget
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

private fun simpleTitleFor(id: DiagStageId): String = when (id) {
    DiagStageId.IDENTITY_VIN -> "Car Identity"
    DiagStageId.OBD_LIVE_DTC -> "Engine & Warning Codes"
    DiagStageId.UDS_MULTI_ECU -> "Car Computer Modules"
    DiagStageId.HONDA_HDS -> "Honda Specialist Data"
    DiagStageId.OBDB_SIGNALS -> "Extra Live Sensors"
    DiagStageId.OPENDBC_CAN -> "Car Network Signals"
    DiagStageId.CARUSPEX_INTEL -> "Recalls & Service Guides"
    DiagStageId.DPF_EMISSIONS -> "Diesel Filter (DPF)"
    DiagStageId.BATTERY_ELECTRICAL -> "Battery & Charging"
    DiagStageId.TPMS_PRESSURE -> "Tire Pressure"
    DiagStageId.PERF_EGT_THERMAL -> "Performance & Heat"
    DiagStageId.ACOUSTICS_NVH -> "Engine Noise Check"
    DiagStageId.WIRING_CONTINUITY -> "Wiring & Grounds"
    DiagStageId.SYNTHESIS_RAG_AI -> "Manuals & AI Help"
}

private enum class StageFilterChip(val label: String, val simpleLabel: String) {
    ALL("All (14)", "All"),
    ISSUES("Issues", "Problems"),
    LIBS("Libs (UDS/HDS/OBDb/DBC)", "Car Systems"),
    HARDWARE("Wiring / TPMS / Batt / DPF", "Hardware"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OneClickDiagnosisScreen(
    report: OneClickDiagnosisReport?,
    isObdConnected: Boolean,
    isSimulator: Boolean,
    vehicleLabel: String,
    linkHealth: com.example.openobd.domain.transport.VehicleLinkHealth = com.example.openobd.domain.transport.VehicleLinkHealth.disconnected(),
    simpleMode: Boolean = true,
    onRunFullDiagnosis: () -> Unit,
    onCancelDiagnosis: () -> Unit,
    onNavigateTool: (Vehicle360ToolTarget, String) -> Unit,
    onSendAllToExternalAi: (OneClickDiagnosisReport) -> Unit,
    onOpenVehicle360: () -> Unit,
    onShareReport: (OneClickDiagnosisReport) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var activeFilter by remember { mutableStateOf(StageFilterChip.ALL) }
    var showTechDetails by remember(simpleMode) { mutableStateOf(!simpleMode) }
    var expandedStageIds by remember(simpleMode) {
        mutableStateOf(
            if (simpleMode) emptySet()
            else setOf(
                DiagStageId.UDS_MULTI_ECU,
                DiagStageId.OPENDBC_CAN,
                DiagStageId.WIRING_CONTINUITY,
                DiagStageId.TPMS_PRESSURE,
            )
        )
    }

    val isRunning = report?.isRunning == true
    val allStages = report?.stages ?: remember { DiagStageId.entries.map { OneClickStageResult(id = it) } }
    val filteredStages = remember(allStages, activeFilter) {
        when (activeFilter) {
            StageFilterChip.ALL -> allStages
            StageFilterChip.ISSUES -> allStages.filter { it.status == DiagStageStatus.FAIL || it.status == DiagStageStatus.WARN }
            StageFilterChip.LIBS -> allStages.filter { it.id.category == DiagStageCategory.LIBRARY }
            StageFilterChip.HARDWARE -> allStages.filter { it.id.category == DiagStageCategory.HARDWARE }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("one_click_diag_screen"),
        color = ObsidianBlack,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ---- Top Header ----
            Surface(color = CarbonSurface, tonalElevation = 0.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("one_click_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (simpleMode) "FULL HEALTH CHECK" else "ONE-CLICK MASTER DIAGNOSIS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val modeLabel = when {
                            isSimulator -> "SIMULATOR · 14-Stage All-Libs Sweep"
                            isObdConnected -> "LIVE OBD (READ-ONLY) · 14-Stage Sweep"
                            else -> "OFFLINE ALL-LIBS · 14-Stage Sweep"
                        }
                        Text(
                            text = "${report?.vehicleLabel ?: vehicleLabel.ifBlank { "Vehicle" }} · $modeLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (report != null && !isRunning) {
                        IconButton(
                            onClick = { onShareReport(report) },
                            modifier = Modifier.testTag("one_click_share_btn"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share report", tint = SteelSilver)
                        }
                    }
                    IconButton(
                        onClick = { if (isRunning) onCancelDiagnosis() else onRunFullDiagnosis() },
                        modifier = Modifier.testTag("one_click_rerun_btn"),
                    ) {
                        Icon(
                            if (isRunning) Icons.Filled.Stop else Icons.Filled.Refresh,
                            contentDescription = if (isRunning) "Stop scan" else "Re-run",
                            tint = if (isRunning) CrimsonRedline else TelemetryEmerald,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HairlineDivider),
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!linkHealth.status.isHealthyLive) {
                    item(key = "link_health_banner") {
                        com.example.openobd.ui.components.VehicleLinkStatusBanner(
                            health = linkHealth,
                            compact = isSimulator,
                        )
                    }
                }

                // ---- Master Health Hero Card ----
                item(key = "hero") {
                    MasterHealthHeroCard(
                        report = report,
                        isRunning = isRunning,
                        onRunFullDiagnosis = onRunFullDiagnosis,
                        onCancelDiagnosis = onCancelDiagnosis,
                        onSendAllToExternalAi = onSendAllToExternalAi,
                        onOpenVehicle360 = onOpenVehicle360,
                    )
                }

                // ---- Quick Subsystem Strip ----
                item(key = "quick_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickJumpPill("UDS Scan", Icons.Filled.Memory, OfficialCyan) { onNavigateTool(Vehicle360ToolTarget.FULL_SCAN, "") }
                        QuickJumpPill("Honda HDS", Icons.Filled.DirectionsCar, AmberWarning) { onNavigateTool(Vehicle360ToolTarget.HONDA_HDS, "") }
                        QuickJumpPill("OBDb", Icons.Filled.Hub, TelemetryEmerald) { onNavigateTool(Vehicle360ToolTarget.OBDB_BROWSER, "") }
                        QuickJumpPill("opendbc", Icons.Filled.GraphicEq, OfficialCyan) { onNavigateTool(Vehicle360ToolTarget.OPENDBC, "") }
                        QuickJumpPill("Wiring", Icons.Filled.Cable, AmberWarning) { onNavigateTool(Vehicle360ToolTarget.WIRING, "") }
                        QuickJumpPill("TPMS", Icons.Filled.TireRepair, TelemetryEmerald) { onNavigateTool(Vehicle360ToolTarget.TPMS, "") }
                        QuickJumpPill("Battery", Icons.Filled.BatteryChargingFull, OfficialCyan) { onNavigateTool(Vehicle360ToolTarget.BATTERY, "") }
                        QuickJumpPill("DPF", Icons.Filled.Whatshot, AmberWarning) { onNavigateTool(Vehicle360ToolTarget.DPF, "") }
                        QuickJumpPill("Perf Wall", Icons.Filled.Speed, TelemetryEmerald) { onNavigateTool(Vehicle360ToolTarget.PERF_WALL, "") }
                    }
                }

                // ---- Prioritized Action Plan ----
                if (report != null && report.topActions.isNotEmpty() && !isRunning) {
                    item(key = "actions") {
                        PrioritizedActionsCard(
                            actions = report.topActions,
                            onActionClick = { act -> onNavigateTool(act.jumpTarget, act.jumpArg) },
                        )
                    }
                }

                // ---- Filter Chips ----
                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StageFilterChip.entries.forEach { chip ->
                            val selected = activeFilter == chip
                            val countSuffix = if (chip == StageFilterChip.ISSUES && report != null) {
                                " (${report.failCount + report.warnCount})"
                            } else ""
                            FilterChip(
                                selected = selected,
                                onClick = { activeFilter = chip },
                                label = {
                                    Text(
                                        text = "${if (simpleMode) chip.simpleLabel else chip.label}$countSuffix",
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = CarbonSurface,
                                    labelColor = SteelSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HairlineDivider,
                                    selectedBorderColor = OfficialCyan,
                                ),
                                modifier = Modifier.testTag("one_click_filter_${chip.name.lowercase(Locale.US)}"),
                            )
                        }
                    }
                }

                // ---- Empty Issues Callout ----
                if (filteredStages.isEmpty()) {
                    item(key = "empty_filter") {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = TelemetryEmerald)
                                Text(
                                    text = "Zero warnings or faults across all completed diagnostic stages.",
                                    color = PureWhite,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }

                // ---- 14 Expandable Stage Cards ----
                items(filteredStages, key = { it.id.name }) { stage ->
                    val expanded = stage.id in expandedStageIds ||
                        stage.status == DiagStageStatus.FAIL ||
                        (!simpleMode && stage.status == DiagStageStatus.WARN)
                    StageResultCard(
                        stage = stage,
                        simpleMode = simpleMode,
                        showTechnical = showTechDetails,
                        expanded = expanded,
                        onToggleShowTechnical = { showTechDetails = !showTechDetails },
                        onToggleExpand = {
                            expandedStageIds = if (stage.id in expandedStageIds) {
                                expandedStageIds - stage.id
                            } else {
                                expandedStageIds + stage.id
                            }
                        },
                        onJump = { onNavigateTool(stage.jumpTarget, stage.jumpArg) },
                    )
                }

                item(key = "safety_footer") {
                    Text(
                        text = "Safety: Strictly read-only across OBD-II, UDS, Honda 29-bit VCAN, OBDb (01/21/22), and opendbc passive CAN. Zero clears, writes, unlocks, or fuzzing.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasterHealthHeroCard(
    report: OneClickDiagnosisReport?,
    isRunning: Boolean,
    onRunFullDiagnosis: () -> Unit,
    onCancelDiagnosis: () -> Unit,
    onSendAllToExternalAi: (OneClickDiagnosisReport) -> Unit,
    onOpenVehicle360: () -> Unit,
) {
    val flagColor = when (report?.pitWallFlag) {
        PitWallFlag.BOX_NOW -> CrimsonRedline
        PitWallFlag.CAUTION_LIMP -> AmberWarning
        PitWallFlag.STAY_OUT -> TelemetryEmerald
        null -> OfficialCyan
    }
    val scoreText = report?.let { "${it.masterScore}" } ?: "--"
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, flagColor.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("one_click_hero_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Score Gauge Badge
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(flagColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            progress = { report?.progressFraction ?: 0.05f },
                            color = OfficialCyan,
                            trackColor = ElevatedPanel,
                            strokeWidth = 5.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = scoreText,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = flagColor,
                            lineHeight = 24.sp,
                        )
                        Text(
                            text = if (isRunning) "${report?.completedCount ?: 0}/14" else "/100",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = SteelSilver,
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            color = flagColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = when {
                                    isRunning -> "SWEEP RUNNING"
                                    report != null -> report.pitWallFlag.label
                                    else -> "READY · ALL 14 LIBS"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = flagColor,
                                letterSpacing = 0.6.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                        if (report != null && !isRunning) {
                            Text(
                                text = String.format(Locale.US, "%.1fs", report.durationSec),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = GunmetalMuted,
                            )
                        }
                    }
                    Text(
                        text = report?.plainSummary?.ifBlank { "Tap Run to diagnose OBD, UDS, HDS, OBDb, opendbc, Caruspex, DPF, Battery, TPMS, EGT, Acoustics, Wiring & AI Manuals together." }
                            ?: "Tap Run to diagnose OBD-II, UDS, Honda HDS, OBDb, opendbc, Caruspex, DPF, Battery, TPMS, EGT, Acoustics, Wiring & Manuals in one click.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite,
                        lineHeight = 17.sp,
                    )
                }
            }

            if (isRunning) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { report?.progressFraction ?: 0.05f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = OfficialCyan,
                        trackColor = ElevatedPanel,
                    )
                    Text(
                        text = "Stage ${(report?.completedCount ?: 0) + 1}/14 · ${report?.currentStageTitle.orEmpty()}",
                        fontSize = 11.sp,
                        color = OfficialCyan,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            if (report != null && report.completedCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CountPill("PASS ${report.passCount}", TelemetryEmerald)
                    CountPill("WARN ${report.warnCount}", AmberWarning)
                    CountPill("FAIL ${report.failCount}", CrimsonRedline)
                    CountPill("INFO ${report.infoCount}", OfficialCyan)
                    if (report.skippedCount > 0) CountPill("SKIP ${report.skippedCount}", GunmetalMuted)
                    CountPill(report.scanProfile.shortLabel, SteelSilver)
                }
            }

            // Primary Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { if (isRunning) onCancelDiagnosis() else onRunFullDiagnosis() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) CrimsonRedline else TelemetryEmerald,
                        contentColor = ObsidianBlack,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("one_click_run_button"),
                ) {
                    Icon(
                        if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isRunning) "Stop Sweep" else if (report != null && !isRunning) "Re-Run Full Diagnosis" else "Run Full 1-Click Diagnosis",
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { if (report != null) onSendAllToExternalAi(report) },
                    enabled = report != null && !isRunning && report.completedCount > 0,
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("one_click_send_external_ai_btn"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Send All to External AI", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenVehicle360,
                    border = BorderStroke(1.dp, HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("one_click_open_v360_btn"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("360° Hub", color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PrioritizedActionsCard(
    actions: List<OneClickActionItem>,
    onActionClick: (OneClickActionItem) -> Unit,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("one_click_actions_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "PRIORITIZED ACTION PLAN (${actions.size})",
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                color = AmberWarning,
            )
            actions.take(6).forEach { act ->
                val accent = when (act.priority) {
                    "URGENT" -> CrimsonRedline
                    "WARN" -> AmberWarning
                    "RECOMMENDED" -> OfficialCyan
                    else -> SteelSilver
                }
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onActionClick(act) },
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            color = accent.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text(
                                text = act.priority,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(act.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (act.detail.isNotBlank()) {
                                Text(act.detail, fontSize = 10.sp, color = SteelSilver, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open", tint = accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StageResultCard(
    stage: OneClickStageResult,
    simpleMode: Boolean,
    showTechnical: Boolean,
    expanded: Boolean,
    onToggleShowTechnical: () -> Unit,
    onToggleExpand: () -> Unit,
    onJump: () -> Unit,
) {
    val accent = when (stage.status) {
        DiagStageStatus.PASS -> TelemetryEmerald
        DiagStageStatus.WARN -> AmberWarning
        DiagStageStatus.FAIL -> CrimsonRedline
        DiagStageStatus.RUNNING -> OfficialCyan
        DiagStageStatus.INFO -> OfficialCyan
        DiagStageStatus.SKIPPED, DiagStageStatus.QUEUED -> GunmetalMuted
    }
    val statusIcon = when (stage.status) {
        DiagStageStatus.PASS -> Icons.Filled.CheckCircle
        DiagStageStatus.WARN -> Icons.Filled.Warning
        DiagStageStatus.FAIL -> Icons.Filled.Error
        DiagStageStatus.RUNNING -> Icons.Filled.Refresh
        DiagStageStatus.INFO -> Icons.Filled.Info
        DiagStageStatus.SKIPPED, DiagStageStatus.QUEUED -> Icons.Filled.Info
    }

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (stage.status == DiagStageStatus.FAIL || stage.status == DiagStageStatus.RUNNING) 1.2.dp else 1.dp,
            color = if (stage.status in setOf(DiagStageStatus.PASS, DiagStageStatus.WARN, DiagStageStatus.FAIL, DiagStageStatus.RUNNING)) accent.copy(alpha = 0.55f) else HairlineDivider,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("one_click_stage_${stage.id.name.lowercase(Locale.US)}"),
    ) {
        Column(modifier = Modifier.clickable { onToggleExpand() }.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(statusIcon, contentDescription = stage.status.label, tint = accent, modifier = Modifier.size(18.dp))
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(5.dp),
                ) {
                    Text(
                        text = if (simpleMode) "${stage.id.order}" else "${stage.id.order}·${stage.id.shortBadge}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (simpleMode) simpleTitleFor(stage.id) else stage.id.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stage.headline,
                        fontSize = 11.sp,
                        color = SteelSilver,
                        maxLines = if (expanded) 4 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (stage.durationMs > 0L) {
                    Text(
                        text = "${stage.durationMs}ms",
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = GunmetalMuted,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Expand",
                    tint = SteelSilver,
                    modifier = Modifier.size(18.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val linesToShow = if (showTechnical) stage.detailLines else stage.detailLines.take(2)
                    linesToShow.forEach { ln ->
                        Text(
                            text = "• $ln",
                            fontSize = 11.sp,
                            color = SteelSilver,
                            lineHeight = 15.sp,
                        )
                    }
                    if (!showTechnical && stage.detailLines.size > 2) {
                        Text(
                            text = "Show technical details (+${stage.detailLines.size - 2})",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = OfficialCyan,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clickable { onToggleShowTechnical() },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = onJump,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text(
                                text = "Open ${stage.jumpLabel}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun QuickJumpPill(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = Modifier.clickable { onClick() },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PureWhite)
        }
    }
}
