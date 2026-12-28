package com.example.openobd.ui.unified

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.connectors.CollatedModuleTarget
import com.example.openobd.domain.connectors.Gor3aEngineSpec
import com.example.openobd.domain.connectors.SpecComparisonStatus
import com.example.openobd.domain.unified.AllLibsHubEngine
import com.example.openobd.domain.unified.AllLibsUnifiedReport
import com.example.openobd.domain.unified.CleanupExecutionReport
import com.example.openobd.domain.unified.CleanupOptionId
import com.example.openobd.domain.unified.CleanupReadiness
import com.example.openobd.domain.unified.CleanupRunStep
import com.example.openobd.domain.unified.CleanupRunStepStatus
import com.example.openobd.domain.unified.UnifiedCheckStatus
import com.example.openobd.domain.unified.UnifiedDtcConsensus
import com.example.openobd.domain.unified.UnifiedHelpAction
import com.example.openobd.domain.unified.UnifiedLibCheckResult
import com.example.openobd.domain.unified.UnifiedLibGroup
import com.example.openobd.domain.unified.UnifiedLibId
import com.example.openobd.domain.unified.UnifiedRunPreset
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

private enum class AllLibsTab(val label: String) {
    SELECT("Select & Run"),
    COLLATED("Collated"),
    CLEANUP("Smart Cleanup"),
    HELP("Help & Guide"),
}

data class AllLibsHubUiState(
    val isRunning: Boolean = false,
    val progressFraction: Float = 0f,
    val activeStepTitle: String = "",
    val selectedLibs: Set<UnifiedLibId> = UnifiedLibId.entries.toSet(),
    val selectedCleanupOptions: Set<CleanupOptionId> = CleanupOptionId.entries.filter { it.defaultEnabled }.toSet(),
    val isRunningCleanup: Boolean = false,
    val cleanupSteps: List<CleanupRunStep> = emptyList(),
    val cleanupReport: CleanupExecutionReport? = null,
    val report: AllLibsUnifiedReport? = null,
    val error: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllLibsUnifiedHubScreen(
    uiState: AllLibsHubUiState,
    vehicleLabel: String,
    isConnected: Boolean,
    isSimulator: Boolean,
    dtcClearLocked: Boolean,
    onToggleLib: (UnifiedLibId) -> Unit,
    onApplyPreset: (UnifiedRunPreset) -> Unit,
    onRunSelected: () -> Unit,
    onCancelRun: () -> Unit,
    onToggleCleanupOption: (CleanupOptionId) -> Unit,
    onToggleDtcClearLock: (Boolean) -> Unit,
    onRunSmartCleanup: () -> Unit,
    onApplyWeightToDyno: (Gor3aEngineSpec) -> Unit,
    onSaveBackupReport: (String, String) -> Unit,
    onOpenTarget: (CollatedModuleTarget, String) -> Unit,
    onShareMarkdown: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenExternalUrl: (String) -> Unit = {},
    onImportManualPdf: () -> Unit = {},
    onOpenCharm: () -> Unit = {},
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(AllLibsTab.SELECT) }
    var showCleanupConfirm by remember { mutableStateOf(false) }

    BackHandler { onClose() }

    val modeLabel = when {
        isSimulator -> "SIM"
        isConnected -> "LIVE"
        else -> "OFFLINE"
    }
    val modeColor = when (modeLabel) {
        "LIVE" -> TelemetryEmerald
        "SIM" -> AmberWarning
        else -> SteelSilver
    }

    fun copyMd(title: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(title, text))
        onShowMessage("Copied $title.")
    }

    if (showCleanupConfirm) {
        val safety = uiState.report?.cleanupSafety
        val willClearBus = isConnected && !dtcClearLocked &&
            (CleanupOptionId.OBD_MODE_04 in uiState.selectedCleanupOptions || CleanupOptionId.UDS_ALL_ECUS in uiState.selectedCleanupOptions)
        AlertDialog(
            onDismissRequest = { showCleanupConfirm = false },
            containerColor = CarbonSurface,
            title = {
                Text(
                    if (willClearBus) "Confirm Smart Vehicle Cleanup?" else "Run Safe App-Only Cleanup?",
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (willClearBus) {
                            "Selected ECU actions will clear fault codes and reset emissions readiness monitors. Ensure ignition is KEY ON, ENGINE OFF and parking brake is set."
                        } else {
                            "No commands will be sent to the vehicle. Only selected backup, telemetry reset, and cache prune actions will run."
                        },
                        color = SteelSilver,
                        fontSize = 12.sp,
                    )
                    if (willClearBus && safety != null && safety.cautions.isNotEmpty()) {
                        Text(
                            "Cautions (${safety.cautions.size}): ${safety.cautions.firstOrNull().orEmpty()}",
                            color = AmberWarning,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    val effectiveOpts = uiState.selectedCleanupOptions.filter { !it.requiresLiveBus || isConnected }
                    Text(
                        "Will run (${effectiveOpts.size}): " +
                            effectiveOpts.joinToString(", ") { it.title.substringBefore(" ") },
                        color = OfficialCyan,
                        fontSize = 11.sp,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCleanupConfirm = false
                        onRunSmartCleanup()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (willClearBus) CrimsonRedline else TelemetryEmerald,
                        contentColor = if (willClearBus) PureWhite else Color(0xFF041016),
                    ),
                ) {
                    Text(if (willClearBus) "Proceed Cleanup" else "Run Cleanup", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCleanupConfirm = false }) {
                    Text("Cancel", color = SteelSilver)
                }
            },
        )
    }

    Surface(modifier = modifier.fillMaxSize().testTag("all_libs_hub_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("all_libs_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "All-Libs Hub, Cleanup & Help",
                                color = PureWhite,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${uiState.report?.vehicleLabel ?: vehicleLabel.ifBlank { "Detected Vehicle" }} · 18 Dedicated Libs & Checks",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HubPill(modeLabel, modeColor)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AllLibsTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                color = if (selected) OfficialCyan else ElevatedPanel,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = tab }
                                    .testTag("all_libs_tab_${tab.name.lowercase(Locale.US)}"),
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (selected) Color(0xFF041016) else PureWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                    if (uiState.isRunning || uiState.isRunningCleanup) {
                        LinearProgressIndicator(
                            progress = { if (uiState.isRunning) uiState.progressFraction.coerceIn(0.05f, 1f) else 0.7f },
                            color = OfficialCyan,
                            trackColor = HairlineDivider,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            when (activeTab) {
                AllLibsTab.SELECT -> SelectAndRunTab(
                    uiState = uiState,
                    isConnected = isConnected,
                    onToggleLib = onToggleLib,
                    onApplyPreset = onApplyPreset,
                    onRunSelected = {
                        onRunSelected()
                    },
                    onCancelRun = onCancelRun,
                    onJumpCollated = { activeTab = AllLibsTab.COLLATED },
                    onJumpCleanup = { activeTab = AllLibsTab.CLEANUP },
                    onJumpHelp = { activeTab = AllLibsTab.HELP },
                )

                AllLibsTab.COLLATED -> CollatedResultsTab(
                    uiState = uiState,
                    onRunSelected = onRunSelected,
                    onApplyWeight = onApplyWeightToDyno,
                    onSaveBackup = { r -> onSaveBackupReport(r.vehicleLabel, r.markdownReport) },
                    onCopyMd = { r -> copyMd("All-Libs Unified Report", r.markdownReport) },
                    onShareMd = { r -> onShareMarkdown("OpenOBD AI All-Libs Report (${r.vehicleLabel})", r.markdownReport) },
                    onOpenTarget = onOpenTarget,
                    onJumpCleanup = { activeTab = AllLibsTab.CLEANUP },
                )

                AllLibsTab.CLEANUP -> SmartCleanupTab(
                    uiState = uiState,
                    isConnected = isConnected,
                    dtcClearLocked = dtcClearLocked,
                    onToggleOption = onToggleCleanupOption,
                    onToggleLock = onToggleDtcClearLock,
                    onRequestCleanup = { showCleanupConfirm = true },
                    onOpenTarget = onOpenTarget,
                    onJumpHelp = { activeTab = AllLibsTab.HELP },
                )

                AllLibsTab.HELP -> HelpAndGuideTab(
                    uiState = uiState,
                    onOpenTarget = onOpenTarget,
                    onJumpCleanup = { activeTab = AllLibsTab.CLEANUP },
                    onSaveManual = { r -> onSaveBackupReport(r.vehicleLabel, r.markdownReport) },
                    onOpenExternalUrl = onOpenExternalUrl,
                    onImportManualPdf = onImportManualPdf,
                    onOpenCharm = onOpenCharm,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectAndRunTab(
    uiState: AllLibsHubUiState,
    isConnected: Boolean,
    onToggleLib: (UnifiedLibId) -> Unit,
    onApplyPreset: (UnifiedRunPreset) -> Unit,
    onRunSelected: () -> Unit,
    onCancelRun: () -> Unit,
    onJumpCollated: () -> Unit,
    onJumpCleanup: () -> Unit,
    onJumpHelp: () -> Unit,
) {
    val report = uiState.report
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            HubCard("Detected Vehicle & Run Controls") {
                if (report != null) {
                    Text(report.vehicleLabel, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HubPill(report.verdictLabel + (report.score?.let { " $it/100" } ?: ""), verdictColor(report.verdictLabel))
                        HubPill(report.shortTimestamp, OfficialCyan)
                        if (report.isHondaPlatform) HubPill("HONDA HDS", AmberWarning)
                        if (report.vin.isNotBlank()) HubPill("VIN ${report.vin}", SteelSilver)
                    }
                    if (report.dlcSocketHint.isNotBlank()) {
                        Text("OBD DLC Socket: ${report.dlcSocketHint}", color = TelemetryEmerald, fontSize = 10.sp)
                    }
                } else {
                    Text("Select the libraries & checks to run across your detected vehicle.", color = SteelSilver, fontSize = 11.sp)
                }

                if (uiState.isRunning) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = OfficialCyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Text(uiState.activeStepTitle.ifBlank { "Running selected libraries…" }, color = OfficialCyan, fontSize = 11.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { if (uiState.isRunning) onCancelRun() else onRunSelected() },
                        enabled = uiState.isRunning || uiState.selectedLibs.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isRunning) CrimsonRedline else OfficialCyan,
                            contentColor = if (uiState.isRunning) PureWhite else Color(0xFF041016),
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f).testTag("all_libs_run_btn"),
                    ) {
                        Icon(if (uiState.isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (uiState.isRunning) "Stop" else "Run Selected (${uiState.selectedLibs.size}/18)",
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                        )
                    }
                    if (report != null && !uiState.isRunning) {
                        OutlinedButton(onClick = onJumpCollated, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                            Text("Results", color = TelemetryEmerald, fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = onJumpCleanup, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                            Text("Cleanup", color = AmberWarning, fontSize = 11.sp)
                        }
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    UnifiedRunPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(preset.label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(containerColor = ElevatedPanel, labelColor = PureWhite),
                            border = FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = HairlineDivider),
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = onJumpHelp,
                        label = { Text("What do I run?", fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(containerColor = ElevatedPanel, labelColor = OfficialCyan),
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = OfficialCyan.copy(alpha = 0.6f)),
                    )
                }
            }
        }

        UnifiedLibGroup.entries.forEach { group ->
            val libs = UnifiedLibId.entries.filter { it.group == group }
            item(key = "grp_${group.name}") {
                HubCard("${group.label} (${libs.count { it in uiState.selectedLibs }}/${libs.size})") {
                    libs.forEachIndexed { idx, lib ->
                        val checked = lib in uiState.selectedLibs
                        val res = report?.results?.firstOrNull { it.id == lib }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleLib(lib) }
                                .padding(vertical = 4.dp)
                                .testTag("all_libs_chk_${lib.name.lowercase(Locale.US)}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleLib(lib) },
                                colors = CheckboxDefaults.colors(checkedColor = OfficialCyan, checkmarkColor = Color(0xFF041016), uncheckedColor = GunmetalMuted),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(lib.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (lib.requiresLiveBus && !isConnected) {
                                        HubPill("NEEDS OBD", GunmetalMuted)
                                    } else {
                                        HubPill(lib.licenseOrMode, GunmetalMuted)
                                    }
                                }
                                Text(
                                    res?.headline ?: lib.description,
                                    color = if (res != null) SteelSilver else GunmetalMuted,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (res != null) {
                                HubPill(res.status.label, statusColor(res.status))
                            }
                        }
                        if (idx < libs.lastIndex) HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollatedResultsTab(
    uiState: AllLibsHubUiState,
    onRunSelected: () -> Unit,
    onApplyWeight: (Gor3aEngineSpec) -> Unit,
    onSaveBackup: (AllLibsUnifiedReport) -> Unit,
    onCopyMd: (AllLibsUnifiedReport) -> Unit,
    onShareMd: (AllLibsUnifiedReport) -> Unit,
    onOpenTarget: (CollatedModuleTarget, String) -> Unit,
    onJumpCleanup: () -> Unit,
) {
    val report = uiState.report
    if (report == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("No collated run yet.", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRunSelected, colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016))) {
                Text("Run Selected Checks", fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    var expandedId by remember { mutableStateOf<UnifiedLibId?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            HubCard("Collated Verdict") {
                Text(report.vehicleLabel, color = PureWhite, fontWeight = FontWeight.Black, fontSize = 15.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HubPill(report.verdictLabel + (report.score?.let { " $it/100" } ?: ""), verdictColor(report.verdictLabel))
                    HubPill("${report.ranCount}/${report.results.size} RAN", OfficialCyan)
                    HubPill("${report.dtcConsensus.size} DTCs", if (report.dtcConsensus.isEmpty()) TelemetryEmerald else AmberWarning)
                    if (report.oemConflictCount > 0) HubPill("${report.oemConflictCount} OEM CONFLICT", CrimsonRedline)
                    if (report.doNotDriveRecallCount > 0) HubPill("${report.doNotDriveRecallCount} DO NOT DRIVE", CrimsonRedline)
                }
                Text(report.executiveSummary, color = SteelSilver, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = onRunSelected, colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)), shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Re-run", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { onSaveBackup(report) }, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Filled.Save, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", color = TelemetryEmerald, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onCopyMd(report) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy MD", color = PureWhite, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onShareMd(report) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", color = PureWhite, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onJumpCleanup, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cleanup", color = AmberWarning, fontSize = 11.sp)
                    }
                }
            }
        }

        if (report.dtcConsensus.isNotEmpty()) {
            item {
                Text("UNIFIED PER-DTC CONSENSUS (${report.dtcConsensus.size})", color = AmberWarning, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            items(report.dtcConsensus, key = { "dtc_${it.code}" }) { dtc ->
                DtcConsensusCard(dtc = dtc, onOpenTarget = onOpenTarget)
            }
        }

        if (report.primaryEngine != null || report.specComparisons.isNotEmpty()) {
            item {
                HubCard("Factory Specs & Live Benchmarks") {
                    report.primaryEngine?.let { eng ->
                        Text("${eng.make} ${eng.model} · ${eng.engineLabel} (${eng.yearSpanLabel})", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(eng.shortSummary, color = OfficialCyan, fontSize = 11.sp)
                    }
                    report.meterMatch?.let { m ->
                        Text("Class: ${m.vehicleTypeName} (${m.yearSpanLabel}) · MeterApp ISC", color = GunmetalMuted, fontSize = 10.sp)
                    }
                    report.specComparisons.forEach { cmp ->
                        val c = when (cmp.status) {
                            SpecComparisonStatus.MATCH -> TelemetryEmerald
                            SpecComparisonStatus.DELTA -> AmberWarning
                            else -> GunmetalMuted
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${cmp.metric}: ${cmp.factoryValue} vs ${cmp.liveOrDetectedValue}", color = SteelSilver, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            HubPill(cmp.status.label, c)
                        }
                    }
                    report.primaryEngine?.takeIf { it.curbWeightKg != null && it.curbWeightKg > 0 }?.let { eng ->
                        Button(
                            onClick = { onApplyWeight(eng) },
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Apply ${eng.curbWeightKg} kg to Virtual Dyno", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            Text("ALL LIBRARY RESULTS (${report.results.size})", color = OfficialCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        items(report.results, key = { "res_${it.id.name}" }) { res ->
            val isExpanded = expandedId == res.id
            LibResultCard(
                result = res,
                expanded = isExpanded,
                onToggle = { expandedId = if (isExpanded) null else res.id },
                onOpen = { onOpenTarget(res.id.target, res.jumpArg) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DtcConsensusCard(
    dtc: UnifiedDtcConsensus,
    onOpenTarget: (CollatedModuleTarget, String) -> Unit,
) {
    val sevColor = when (dtc.severityBadge) {
        "CRITICAL" -> CrimsonRedline
        "HIGH", "WARNING" -> AmberWarning
        else -> OfficialCyan
    }
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (dtc.hasOemDivergence) CrimsonRedline.copy(alpha = 0.7f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(dtc.code, color = PureWhite, fontWeight = FontWeight.Black, fontSize = 14.sp)
                HubPill(dtc.severityBadge, sevColor)
                if (dtc.diyBadge.isNotBlank()) HubPill(dtc.diyBadge, TelemetryEmerald)
                if (dtc.hasOemDivergence) HubPill("OEM DIFF", CrimsonRedline)
            }
            Text(dtc.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (dtc.costHoursLabel.isNotBlank() || dtc.flagsSummary.isNotBlank()) {
                Text(listOf(dtc.costHoursLabel, dtc.flagsSummary).filter { it.isNotBlank() }.joinToString(" · "), color = OfficialCyan, fontSize = 10.sp)
            }
            if (dtc.sources.isNotEmpty()) {
                Text("Sources (${dtc.sources.size}): ${dtc.sources.joinToString(", ")}", color = GunmetalMuted, fontSize = 10.sp)
            }
            if (dtc.conflictNote.isNotBlank()) {
                Text(dtc.conflictNote, color = AmberWarning, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            if (dtc.topCause.isNotBlank()) Text("Top cause: ${dtc.topCause}", color = SteelSilver, fontSize = 10.sp)
            if (dtc.topStep.isNotBlank()) Text("Next check: ${dtc.topStep}", color = TelemetryEmerald, fontSize = 10.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onOpenTarget(CollatedModuleTarget.RACE_ENGINEER, dtc.code) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                    Text("Analyze (AI+)", color = OfficialCyan, fontSize = 10.sp)
                }
                OutlinedButton(onClick = { onOpenTarget(CollatedModuleTarget.CAR_3D, "") }, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                    Text("3D Car Pin", color = TelemetryEmerald, fontSize = 10.sp)
                }
                OutlinedButton(onClick = { onOpenTarget(CollatedModuleTarget.MASTER_REPORT, dtc.code) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                    Text("Full Chapter", color = PureWhite, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun LibResultCard(
    result: UnifiedLibCheckResult,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = statusColor(result.status)
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (result.status == UnifiedCheckStatus.FAIL) CrimsonRedline.copy(alpha = 0.6f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth().clickable { onToggle() },
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(result.id.title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                HubPill(result.status.label, c)
                Text("${result.durationMs}ms", color = GunmetalMuted, fontSize = 9.sp)
            }
            Text(result.headline, color = SteelSilver, fontSize = 11.sp)
            if (expanded) {
                result.details.forEach { d ->
                    Text("• $d", color = GunmetalMuted, fontSize = 10.sp)
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onOpen, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                        Text(result.jumpLabel, color = OfficialCyan, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SmartCleanupTab(
    uiState: AllLibsHubUiState,
    isConnected: Boolean,
    dtcClearLocked: Boolean,
    onToggleOption: (CleanupOptionId) -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onRequestCleanup: () -> Unit,
    onOpenTarget: (CollatedModuleTarget, String) -> Unit,
    onJumpHelp: () -> Unit,
) {
    val safety = uiState.report?.cleanupSafety
    val readyColor = when (safety?.readiness) {
        CleanupReadiness.READY -> TelemetryEmerald
        CleanupReadiness.CAUTION -> AmberWarning
        CleanupReadiness.BLOCKED_LOCKED -> CrimsonRedline
        else -> SteelSilver
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            HubCard("Pre-Clear Safety Gate (Library-Checked)") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (safety?.readiness == CleanupReadiness.READY) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = readyColor,
                    )
                    Text(safety?.readiness?.label ?: "OFFLINE · APP-ONLY CLEANUP", color = readyColor, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
                safety?.blockers?.forEach { Text("BLOCKER: $it", color = CrimsonRedline, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                safety?.cautions?.forEach { Text("CAUTION: $it", color = AmberWarning, fontSize = 10.sp) }

                HorizontalDivider(color = HairlineDivider)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (dtcClearLocked) Icons.Filled.Lock else Icons.Filled.LockOpen, contentDescription = null, tint = if (dtcClearLocked) AmberWarning else TelemetryEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("DTC Clear Safety Lock", color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(if (dtcClearLocked) "Protected — vehicle clear commands blocked" else "Unlocked — Mode 04 & UDS 0x14 permitted", color = GunmetalMuted, fontSize = 10.sp)
                    }
                    Switch(
                        checked = dtcClearLocked,
                        onCheckedChange = onToggleLock,
                        colors = SwitchDefaults.colors(checkedTrackColor = AmberWarning, uncheckedTrackColor = TelemetryEmerald),
                        modifier = Modifier.testTag("all_libs_clear_lock_switch"),
                    )
                }
            }
        }

        item {
            HubCard("Select Cleanup Actions") {
                CleanupOptionId.entries.forEachIndexed { idx, opt ->
                    val enabledForState = !opt.requiresLiveBus || isConnected
                    val checked = opt in uiState.selectedCleanupOptions && enabledForState
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = enabledForState) { onToggleOption(opt) }
                            .padding(vertical = 4.dp)
                            .testTag("cleanup_opt_${opt.name.lowercase(Locale.US)}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            enabled = enabledForState,
                            onCheckedChange = { onToggleOption(opt) },
                            colors = CheckboxDefaults.colors(checkedColor = if (opt.destructiveOnVehicle) AmberWarning else TelemetryEmerald, checkmarkColor = Color(0xFF041016)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(opt.title, color = if (enabledForState) PureWhite else GunmetalMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                if (opt.requiresLiveBus && !isConnected) HubPill("NEEDS OBD", GunmetalMuted)
                                else if (opt.destructiveOnVehicle) HubPill("ECU WRITE", AmberWarning)
                            }
                            Text(opt.subtitle, color = GunmetalMuted, fontSize = 10.sp)
                        }
                    }
                    if (idx < CleanupOptionId.entries.lastIndex) HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp)
                }

                val hasExecutable = uiState.selectedCleanupOptions.any { opt ->
                    if (!opt.requiresLiveBus) true
                    else isConnected && (!opt.destructiveOnVehicle || !dtcClearLocked)
                }
                Button(
                    onClick = onRequestCleanup,
                    enabled = !uiState.isRunningCleanup && hasExecutable,
                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("all_libs_run_cleanup_btn"),
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (uiState.isRunningCleanup) "Running Cleanup…"
                        else if (isConnected && !dtcClearLocked) "Run Smart Cleanup & Verify"
                        else "Run Safe App-Only Cleanup",
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onOpenTarget(CollatedModuleTarget.ONE_CLICK, "") }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                        Text("1-Click Read-Only Scan", color = OfficialCyan, fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = onJumpHelp, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                        Text("When NOT to Clear?", color = PureWhite, fontSize = 10.sp)
                    }
                }
            }
        }

        if (uiState.cleanupReport != null || uiState.cleanupSteps.isNotEmpty()) {
            item {
                val rep = uiState.cleanupReport
                HubCard(rep?.let { "Cleanup Result: ${it.outcomeLabel}" } ?: "Cleanup Progress") {
                    if (rep != null) {
                        Text(rep.summary, color = if (rep.verifiedClean) TelemetryEmerald else AmberWarning, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        if (rep.backupPath.isNotBlank()) {
                            Text("Backup saved: ${rep.backupPath.substringAfterLast('/').substringAfterLast('\\')}", color = OfficialCyan, fontSize = 10.sp)
                        }
                    }
                    (rep?.steps ?: uiState.cleanupSteps).forEach { st ->
                        val sc = when (st.status) {
                            CleanupRunStepStatus.OK -> TelemetryEmerald
                            CleanupRunStepStatus.WARN -> AmberWarning
                            CleanupRunStepStatus.FAILED -> CrimsonRedline
                            CleanupRunStepStatus.SKIPPED -> GunmetalMuted
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HubPill(st.status.label, sc)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.title, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(st.detail, color = GunmetalMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            HubCard("Pre-Clear Checklist") {
                (safety?.prerequisites ?: listOf(
                    "Park safely with parking brake engaged.",
                    "Set ignition to KEY ON, ENGINE OFF.",
                    "Save a Pre-Clear Backup Report before erasing DTCs.",
                )).forEachIndexed { idx, line ->
                    Text("${idx + 1}. $line", color = SteelSilver, fontSize = 11.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HelpAndGuideTab(
    uiState: AllLibsHubUiState,
    onOpenTarget: (CollatedModuleTarget, String) -> Unit,
    onJumpCleanup: () -> Unit,
    onSaveManual: (AllLibsUnifiedReport) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onImportManualPdf: () -> Unit,
    onOpenCharm: () -> Unit,
) {
    val report = uiState.report
    val cheatSheet = remember { AllLibsHubEngine.libraryCheatSheet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            HubCard("Automatic Guided Next Steps") {
                Text(
                    "Tailored from your detected vehicle and active libraries. Follow top-to-bottom for the safest, fastest fix.",
                    color = SteelSilver,
                    fontSize = 11.sp,
                )
                if (report != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onOpenTarget(CollatedModuleTarget.CAR_3D, "") }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("3D Car X-Ray", color = OfficialCyan, fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { onOpenTarget(CollatedModuleTarget.VEHICLE_360, "") }, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ask External AI", color = TelemetryEmerald, fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { onSaveManual(report) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Filled.Build, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Manual", color = PureWhite, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        if (report != null && report.helpActions.isNotEmpty()) {
            items(report.helpActions, key = { "hlp_${it.priority}_${it.title}" }) { act ->
                HelpActionCard(act = act, onOpenTarget = onOpenTarget, onJumpCleanup = onJumpCleanup)
            }
        }

        item {
            val vLabel = report?.vehicleLabel.orEmpty()
            val topDtc = report?.dtcConsensus?.firstOrNull()?.code.orEmpty()
            val links = remember(vLabel, topDtc) {
                com.example.openobd.domain.vpic.ExternalManualSearchBuilder.buildQuickLinks(vLabel, topDtc)
            }
            HubCard("External Workshop Manuals (cardiagn.com)") {
                Text(
                    "No public API — opens cardiagn.com search in your browser (never scrapes or bypasses checks). Import any PDF/TXT you lawfully saved to index pages offline for RAG & Race Engineer.",
                    color = GunmetalMuted,
                    fontSize = 10.sp,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    links.forEach { link ->
                        OutlinedButton(
                            onClick = { onOpenExternalUrl(link.cardiagnUrl) },
                            border = BorderStroke(1.dp, OfficialCyan),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(link.label, color = OfficialCyan, fontSize = 10.sp)
                        }
                    }
                    links.firstOrNull()?.let { first ->
                        OutlinedButton(
                            onClick = { onOpenExternalUrl(first.googleSiteFallbackUrl) },
                            border = BorderStroke(1.dp, SteelSilver),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text("Google Fallback", color = PureWhite, fontSize = 10.sp)
                        }
                    }
                    Button(
                        onClick = onImportManualPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text("Import PDF/TXT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenCharm,
                        border = BorderStroke(1.dp, AmberWarning),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text("CHARM Auto-Fetch", color = AmberWarning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            HubCard("Which Library Does What? (All 18)") {
                cheatSheet.forEachIndexed { idx, entry ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(entry.libId.title, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                HubPill(entry.libId.shortCode, OfficialCyan)
                            }
                            Text("When: ${entry.whenToUse}", color = GunmetalMuted, fontSize = 10.sp)
                            Text("Gives: ${entry.whatItGives}", color = SteelSilver, fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = { onOpenTarget(entry.libId.target, "") },
                            border = BorderStroke(1.dp, HairlineDivider),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text("Open", color = OfficialCyan, fontSize = 10.sp)
                        }
                    }
                    if (idx < cheatSheet.lastIndex) HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp)
                }
            }
        }
    }
}

@Composable
private fun HelpActionCard(
    act: UnifiedHelpAction,
    onOpenTarget: (CollatedModuleTarget, String) -> Unit,
    onJumpCleanup: () -> Unit,
) {
    val pc = when (act.priority) {
        "URGENT" -> CrimsonRedline
        "SAFETY", "CLEANUP" -> AmberWarning
        "FIX" -> OfficialCyan
        "VERIFY" -> TelemetryEmerald
        else -> SteelSilver
    }
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (act.priority == "URGENT") CrimsonRedline.copy(alpha = 0.7f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HubPill(act.priority, pc)
                Text(act.title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
            }
            Text("Why: ${act.whyItMatters}", color = SteelSilver, fontSize = 10.sp)
            Text("Do: ${act.whatToDo}", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (act.goToCleanupTab) onJumpCleanup()
                        else act.target?.let { onOpenTarget(it, act.targetArg) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = pc, contentColor = if (pc == CrimsonRedline) PureWhite else Color(0xFF041016)),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(act.ctaLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HubCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            content()
        }
    }
}

@Composable
private fun HubPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun statusColor(s: UnifiedCheckStatus): Color = when (s) {
    UnifiedCheckStatus.PASS -> TelemetryEmerald
    UnifiedCheckStatus.WARN -> AmberWarning
    UnifiedCheckStatus.FAIL -> CrimsonRedline
    UnifiedCheckStatus.INFO -> OfficialCyan
    UnifiedCheckStatus.RUNNING -> OfficialCyan
    else -> GunmetalMuted
}

private fun verdictColor(v: String): Color = when {
    v.contains("CRITICAL") -> CrimsonRedline
    v.contains("ACTION") || v.contains("WATCH") -> AmberWarning
    v.contains("HEALTHY") -> TelemetryEmerald
    else -> SteelSilver
}
