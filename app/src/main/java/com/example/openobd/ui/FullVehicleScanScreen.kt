package com.example.openobd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.obd.CaringCaribouScriptBuilder
import com.example.openobd.domain.obd.DtcSeverity
import com.example.openobd.domain.obd.EcuModuleScanResult
import com.example.openobd.domain.obd.EcuModuleScanStatus
import com.example.openobd.domain.obd.EcuModuleTarget
import com.example.openobd.domain.obd.EcuScanProfile
import com.example.openobd.domain.obd.FullVehicleScanReport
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

private enum class ScanFilter(val label: String) {
    ALL("All ECUs"),
    CRITICAL("Critical"),
    HIGH("High"),
    MODERATE("Moderate"),
    INFO("Info"),
    CLEAN("Clean"),
}

@Composable
fun FullVehicleScanScreen(
    report: FullVehicleScanReport?,
    isConnected: Boolean,
    selectedProfile: EcuScanProfile = EcuScanProfile.STANDARD_ISO,
    onSelectProfile: (EcuScanProfile) -> Unit = {},
    onCopyText: (String, String) -> Unit = { _, _ -> },
    onShareScript: (String, String) -> Unit = { _, _ -> },
    onOpenHondaHds: () -> Unit = {},
    onStartScan: () -> Unit,
    onLogToHistory: () -> Unit,
    onShareReport: (FullVehicleScanReport) -> Unit,
    onAskAi: (String) -> Unit,
    onClose: () -> Unit,
    dtcClearLocked: Boolean = true,
    onClearAllDtcs: () -> Unit = {},
    onClearModuleDtcs: (EcuModuleTarget) -> Unit = {},
    onOpenEcuControls: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var activeFilter by remember { mutableStateOf(ScanFilter.ALL) }
    var expandedModules by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showKaliScript by remember { mutableStateOf(false) }
    var pendingClearAll by remember { mutableStateOf(false) }
    var pendingClearModule by remember { mutableStateOf<EcuModuleTarget?>(null) }

    val isScanning = report?.isScanning == true

    val filteredModules = remember(report, activeFilter) {
        val list = report?.modules.orEmpty()
        when (activeFilter) {
            ScanFilter.ALL -> list
            ScanFilter.CRITICAL -> list.filter { m -> m.findings.any { it.severity == DtcSeverity.CRITICAL } }
            ScanFilter.HIGH -> list.filter { m -> m.findings.any { it.severity == DtcSeverity.HIGH } }
            ScanFilter.MODERATE -> list.filter { m -> m.findings.any { it.severity == DtcSeverity.MODERATE } }
            ScanFilter.INFO -> list.filter { m -> m.findings.any { it.severity == DtcSeverity.INFO } }
            ScanFilter.CLEAN -> list.filter { it.status == EcuModuleScanStatus.CLEAN }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("full_vehicle_scan_screen"),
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
                        modifier = Modifier.testTag("full_scan_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = PureWhite,
                        )
                    }
                    Column {
                        Text(
                            text = "FULL-VEHICLE SCAN",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                        )
                        Text(
                            text = "Multi-ECU DTC Sweep · Severity Classification",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = { report?.let(onShareReport) },
                    enabled = report != null && !isScanning,
                    modifier = Modifier.testTag("full_scan_share_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share full vehicle scan report",
                        tint = if (report != null && !isScanning) SteelSilver else GunmetalDim,
                    )
                }
            }
        }

        // Brand UDS Addressing Profile Selector + Kali Linux / CaringCaribou Companion
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("full_scan_profile_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("UDS ADDRESSING PROFILE", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                        OutlinedButton(onClick = onOpenHondaHds, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Honda 29-bit HDS", fontSize = 10.sp, maxLines = 1, softWrap = false)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EcuScanProfile.entries.forEach { prof ->
                            FilterChip(
                                selected = prof == selectedProfile,
                                onClick = { onSelectProfile(prof) },
                                label = { Text(prof.shortLabel, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                                modifier = Modifier.testTag("full_scan_profile_${prof.name.lowercase(Locale.US)}"),
                            )
                        }
                    }
                    Text(selectedProfile.summary, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showKaliScript = !showKaliScript },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("full_scan_kali_toggle"),
                        ) {
                            Text(if (showKaliScript) "Hide Kali / CaringCaribou" else "Kali / CaringCaribou Script", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                    }
                    AnimatedVisibility(visible = showKaliScript) {
                        val script = remember(selectedProfile) { CaringCaribouScriptBuilder.buildReadOnlyScript(selectedProfile) }
                        Surface(color = ObsidianBlack, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f))) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(script, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TelemetryEmerald)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(onClick = { onCopyText("CaringCaribou Read-Only", script) }, modifier = Modifier.weight(1f)) {
                                        Text("Copy Commands", fontSize = 11.sp)
                                    }
                                    OutlinedButton(onClick = { onShareScript("Kali CaringCaribou — ${selectedProfile.label}", script) }, modifier = Modifier.weight(1f)) {
                                        Text("Share Script", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Health Score & Progress Card
        item {
            val scoreColor = when {
                report == null || isScanning -> OfficialCyan
                report.criticalCount > 0 || report.healthScore < 50 -> CrimsonRedline
                report.highCount > 0 || report.healthScore < 80 -> AmberWarning
                else -> TelemetryEmerald
            }
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("full_scan_summary_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isScanning -> "SCANNING ALL ECUs…"
                                    report == null -> "READY TO SWEEP ${selectedProfile.modules.size} MODULES"
                                    report.allFindings.isEmpty() -> "ALL RESPONDING ECUs CLEAN"
                                    else -> "${report.allFindings.size} FAULT(S) CLASSIFIED"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = when {
                                    isScanning -> "Probing ${report.currentModuleName}"
                                    report == null -> selectedProfile.modules.joinToString(" · ") { "${it.id} ${it.txHeader}" }
                                    else -> "${report.respondingCount}/${report.modules.size} ECUs responded in ${String.format(Locale.US, "%.1f", report.durationSec)} s"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (report != null && !isScanning && report.respondingCount > 0) "${report.healthScore}" else "--",
                                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                                color = scoreColor,
                            )
                            Text(
                                text = "HEALTH / 100",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                                color = GunmetalMuted,
                            )
                        }
                    }

                    if (isScanning && report != null) {
                        LinearProgressIndicator(
                            progress = { report.progressFraction },
                            color = OfficialCyan,
                            trackColor = HairlineDivider,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    }

                    if (report != null && !isScanning) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SeverityCountPill("Crit", report.criticalCount, CrimsonRedline, Modifier.weight(1f))
                            SeverityCountPill("High", report.highCount, Color(0xFFFF7A30), Modifier.weight(1f))
                            SeverityCountPill("Mod", report.moderateCount, AmberWarning, Modifier.weight(1f))
                            SeverityCountPill("Info", report.infoCount, OfficialCyan, Modifier.weight(1f))
                        }
                    }

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onStartScan,
                            enabled = isConnected && !isScanning,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("full_scan_start_button"),
                        ) {
                            Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (report == null) "Start Full Scan" else "Re-Scan ECUs")
                        }
                        if (report != null && !isScanning) {
                            OutlinedButton(
                                onClick = onLogToHistory,
                                enabled = !report.isLoggedToHistory,
                                border = BorderStroke(
                                    1.dp,
                                    if (report.isLoggedToHistory) TelemetryEmerald else OfficialCyan,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("full_scan_log_history_button"),
                            ) {
                                Icon(
                                    imageVector = if (report.isLoggedToHistory) Icons.Filled.CheckCircle else Icons.Filled.BookmarkAdd,
                                    contentDescription = null,
                                    tint = if (report.isLoggedToHistory) TelemetryEmerald else OfficialCyan,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (report.isLoggedToHistory) "Saved ✓" else "Log to History",
                                    color = if (report.isLoggedToHistory) TelemetryEmerald else OfficialCyan,
                                )
                            }
                        }
                    }

                    if (report != null && !isScanning && report.allFindings.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { pendingClearAll = true },
                            enabled = isConnected,
                            border = BorderStroke(1.dp, (if (dtcClearLocked) AmberWarning else CrimsonRedline).copy(alpha = 0.75f)),
                            modifier = Modifier.fillMaxWidth().testTag("full_scan_clear_all_button"),
                        ) {
                            Icon(
                                imageVector = if (dtcClearLocked) Icons.Filled.Lock else Icons.Filled.CleaningServices,
                                contentDescription = null,
                                tint = if (dtcClearLocked) AmberWarning else CrimsonRedline,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (dtcClearLocked) "Clear All ECU Faults (Locked)" else "Clear All ECU Faults (UDS 14)",
                                color = if (dtcClearLocked) AmberWarning else CrimsonRedline,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    if (!isConnected) {
                        Text(
                            text = "Connect an OBD-II adapter or start the Simulator from the Scanner tab to sweep all ECUs.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                        )
                    }
                }
            }
        }

        // Filter Chips
        if (report != null && report.modules.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScanFilter.entries.forEach { f ->
                        val count = when (f) {
                            ScanFilter.ALL -> report.modules.size
                            ScanFilter.CRITICAL -> report.modules.count { m -> m.findings.any { it.severity == DtcSeverity.CRITICAL } }
                            ScanFilter.HIGH -> report.modules.count { m -> m.findings.any { it.severity == DtcSeverity.HIGH } }
                            ScanFilter.MODERATE -> report.modules.count { m -> m.findings.any { it.severity == DtcSeverity.MODERATE } }
                            ScanFilter.INFO -> report.modules.count { m -> m.findings.any { it.severity == DtcSeverity.INFO } }
                            ScanFilter.CLEAN -> report.cleanCount
                        }
                        FilterChip(
                            selected = activeFilter == f,
                            onClick = { activeFilter = f },
                            label = { Text("${f.label} ($count)", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonRedline.copy(alpha = 0.25f),
                                selectedLabelColor = PureWhite,
                                labelColor = GunmetalMuted,
                            ),
                            modifier = Modifier.testTag("full_scan_filter_${f.name}"),
                        )
                    }
                }
            }
        }

        // Per-ECU Module Cards
        items(filteredModules, key = { it.module.id }) { modResult ->
            val isExpanded = modResult.module.id in expandedModules || modResult.status == EcuModuleScanStatus.FAULTS_FOUND
            EcuModuleCard(
                result = modResult,
                expanded = isExpanded,
                isConnected = isConnected,
                dtcClearLocked = dtcClearLocked,
                onClearModuleDtcs = { pendingClearModule = modResult.module },
                onToggleExpand = {
                    val id = modResult.module.id
                    expandedModules = if (id in expandedModules) expandedModules - id else expandedModules + id
                },
                onAskAi = onAskAi,
            )
        }

        if (report == null) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HealthAndSafety,
                            contentDescription = null,
                            tint = OfficialCyan,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = "Automated Multi-ECU Diagnostic Sweep",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = "Queries universal OBD-II Modes 03/07/0A on the Engine ECM and ISO 14229 UDS 19 02 across transmission, ABS, airbag, steering, climate, hybrid BMS, body, and cluster modules.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (pendingClearAll) {
        AlertDialog(
            onDismissRequest = { pendingClearAll = false },
            containerColor = CarbonSurface,
            title = {
                Text(
                    if (dtcClearLocked) "DTC Clear Lock Is ON" else "Clear Faults on All Responding ECUs?",
                    color = PureWhite,
                )
            },
            text = {
                Text(
                    if (dtcClearLocked) {
                        "Unlock DTC Clear Safety Lock in ECU Controls or Settings before clearing ECU fault memory."
                    } else {
                        "This sends UDS 14 FF FF FF once to each ECU with faults found and re-scans Mode 03/07/0A. Keep ignition ON with engine OFF."
                    },
                    color = SteelSilver,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingClearAll = false
                        if (dtcClearLocked) onOpenEcuControls() else onClearAllDtcs()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dtcClearLocked) AmberWarning else CrimsonRedline,
                    ),
                ) {
                    Text(
                        if (dtcClearLocked) "Open ECU Locks" else "Clear All Faults",
                        color = if (dtcClearLocked) ObsidianBlack else PureWhite,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearAll = false }) {
                    Text("Cancel", color = GunmetalMuted)
                }
            },
        )
    }

    pendingClearModule?.let { mod ->
        AlertDialog(
            onDismissRequest = { pendingClearModule = null },
            containerColor = CarbonSurface,
            title = {
                Text(
                    if (dtcClearLocked) "DTC Clear Lock Is ON" else "Clear ${mod.id} Fault Memory?",
                    color = PureWhite,
                )
            },
            text = {
                Text(
                    if (dtcClearLocked) {
                        "Unlock DTC Clear Safety Lock in ECU Controls or Settings before clearing ${mod.name} (${mod.txHeader})."
                    } else {
                        "Sends UDS 14 FF FF FF once to ${mod.name} (${mod.txHeader}→${mod.rxHeader}) and flushes the adapter buffer. Keep ignition ON, engine OFF."
                    },
                    color = SteelSilver,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingClearModule = null
                        if (dtcClearLocked) onOpenEcuControls() else onClearModuleDtcs(mod)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dtcClearLocked) AmberWarning else CrimsonRedline,
                    ),
                ) {
                    Text(
                        if (dtcClearLocked) "Open ECU Locks" else "Clear ${mod.id}",
                        color = if (dtcClearLocked) ObsidianBlack else PureWhite,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearModule = null }) {
                    Text("Cancel", color = GunmetalMuted)
                }
            },
        )
    }
}

@Composable
private fun SeverityCountPill(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = color.copy(alpha = if (count > 0) 0.16f else 0.06f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = if (count > 0) 0.6f else 0.2f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (count > 0) color else GunmetalDim,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (count > 0) PureWhite else GunmetalDim,
            )
        }
    }
}

@Composable
private fun EcuModuleCard(
    result: EcuModuleScanResult,
    expanded: Boolean,
    isConnected: Boolean,
    dtcClearLocked: Boolean,
    onClearModuleDtcs: () -> Unit,
    onToggleExpand: () -> Unit,
    onAskAi: (String) -> Unit,
) {
    val worstColor = when {
        result.status == EcuModuleScanStatus.SCANNING -> OfficialCyan
        result.status == EcuModuleScanStatus.CLEAN -> TelemetryEmerald
        result.status == EcuModuleScanStatus.NO_RESPONSE || result.status == EcuModuleScanStatus.PENDING -> GunmetalMuted
        else -> severityColor(result.worstSeverity ?: DtcSeverity.MODERATE)
    }

    Surface(
        onClick = onToggleExpand,
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, worstColor.copy(alpha = if (result.findings.isNotEmpty()) 0.65f else 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("full_scan_module_${result.module.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(worstColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = result.module.id,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                            color = worstColor,
                        )
                    }
                    Column {
                        Text(
                            text = result.module.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = "${result.module.category} · ${result.module.txHeader}→${result.module.rxHeader}" +
                                if (result.responseMs > 0) " · ${result.responseMs} ms" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val badgeLabel = if (result.findings.isNotEmpty()) "${result.findings.size} FAULT" else result.status.label
                    Surface(
                        color = worstColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = worstColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse module details" else "Expand module details",
                        tint = GunmetalMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (result.rawSummary.isNotBlank()) {
                        Text(
                            text = result.rawSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = SteelSilver,
                        )
                    }
                    if (result.findings.isEmpty()) {
                        Text(
                            text = when (result.status) {
                                EcuModuleScanStatus.CLEAN -> "No stored, pending, or permanent trouble codes reported."
                                EcuModuleScanStatus.NO_RESPONSE -> "Module did not respond — vehicle may not equip this ECU or it uses a proprietary gateway."
                                EcuModuleScanStatus.SCANNING -> "Waiting for module response…"
                                else -> "Pending sweep."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    } else {
                        result.findings.forEach { f ->
                            val sevColor = severityColor(f.severity)
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, sevColor.copy(alpha = 0.45f)),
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
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(
                                                imageVector = when (f.severity) {
                                                    DtcSeverity.CRITICAL -> Icons.Filled.Error
                                                    DtcSeverity.HIGH, DtcSeverity.MODERATE -> Icons.Filled.Warning
                                                    DtcSeverity.INFO -> Icons.Filled.Info
                                                },
                                                contentDescription = f.severity.label,
                                                tint = sevColor,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = f.dtc.code,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                                color = PureWhite,
                                            )
                                            Text(
                                                text = f.severity.label.uppercase(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                color = sevColor,
                                            )
                                        }
                                        Text(
                                            text = f.dtc.mode.displayLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = GunmetalMuted,
                                        )
                                    }
                                    Text(
                                        text = f.dtc.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSilver,
                                    )
                                    Text(
                                        text = "Action: ${f.actionGuidance}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sevColor.copy(alpha = 0.92f),
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val summary = result.findings.joinToString(", ") { "${it.dtc.code} (${it.severity.label})" }
                                onAskAi("Explain these ${result.module.name} (${result.module.id}) trouble codes and prioritized repair steps: $summary")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Ask AI Mechanic about ${result.module.id} faults", color = OfficialCyan, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onClearModuleDtcs,
                            enabled = isConnected,
                            border = BorderStroke(1.dp, (if (dtcClearLocked) AmberWarning else CrimsonRedline).copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth().testTag("full_scan_clear_${result.module.id}"),
                        ) {
                            Icon(
                                imageVector = if (dtcClearLocked) Icons.Filled.Lock else Icons.Filled.CleaningServices,
                                contentDescription = null,
                                tint = if (dtcClearLocked) AmberWarning else CrimsonRedline,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (dtcClearLocked) "Clear ${result.module.id} Faults (Locked)" else "Clear ${result.module.id} Faults (UDS 14)",
                                color = if (dtcClearLocked) AmberWarning else CrimsonRedline,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun severityColor(severity: DtcSeverity): Color = when (severity) {
    DtcSeverity.CRITICAL -> CrimsonRedline
    DtcSeverity.HIGH -> Color(0xFFFF7A30)
    DtcSeverity.MODERATE -> AmberWarning
    DtcSeverity.INFO -> OfficialCyan
}
