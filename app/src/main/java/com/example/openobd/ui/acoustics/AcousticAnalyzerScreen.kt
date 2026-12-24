package com.example.openobd.ui.acoustics

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.acoustics.AcousticDiagnosticReport
import com.example.openobd.domain.acoustics.AcousticZone
import com.example.openobd.domain.acoustics.AudioInputDeviceInfo
import com.example.openobd.domain.acoustics.DriveCondition
import com.example.openobd.domain.acoustics.MicSourceType
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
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
import com.example.ui.theme.RedlineGlow
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale

@Composable
fun AcousticAnalyzerScreen(
    uiState: AcousticAnalyzerUiState,
    onPermissionGranted: () -> Unit,
    onRefreshMics: () -> Unit,
    onToggleMicSelection: (Int) -> Unit,
    onAssignMicZone: (Int, AcousticZone) -> Unit,
    onSelectZone: (AcousticZone) -> Unit,
    onSelectDriveCondition: (DriveCondition) -> Unit,
    onToggleAutoDriveCondition: () -> Unit,
    onStartCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onToggleSimulation: () -> Unit,
    onGenerateReport: () -> Unit,
    onResetData: () -> Unit,
    onShareReport: (AcousticDiagnosticReport) -> Unit,
    onExportCsv: (AcousticDiagnosticReport) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Live Map", "Zone Matrix", "Report")

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onPermissionGranted()
            onStartCapture()
        }
    }

    val statusColor = when {
        uiState.isSimulating -> AmberWarning
        uiState.isCapturing && uiState.parallelActiveCount > 1 -> TelemetryEmerald
        uiState.isCapturing -> OfficialCyan
        else -> GunmetalMuted
    }
    val statusBadge = when {
        uiState.isSimulating -> "SIM MODE"
        uiState.isCapturing && uiState.parallelActiveCount > 1 -> "${uiState.parallelActiveCount} MICS"
        uiState.isCapturing -> "LIVE"
        else -> "READY"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("acoustic_analyzer_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("acoustic_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to dashboard",
                        tint = PureWhite,
                    )
                }
                Column {
                    Text(
                        text = "SOUND ANALYZER",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "Multi-mic NVH map · FFT fault helper",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
            }
            StatusPill(label = statusBadge, color = statusColor, dot = true)
        }

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = CarbonSurface,
            contentColor = PureWhite,
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = {
                        selectedTab = idx
                        if (idx == 2) onGenerateReport()
                    },
                    text = {
                        val badge = if (idx == 2 && uiState.findings.isNotEmpty()) " (${uiState.findings.size})" else ""
                        Text("$label$badge", style = MaterialTheme.typography.labelLarge)
                    },
                )
            }
        }

        when (selectedTab) {
            0 -> LiveAcousticMapTab(
                uiState = uiState,
                onRequestStart = {
                    if (uiState.hasMicPermission) onStartCapture()
                    else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onStopCapture = onStopCapture,
                onToggleSimulation = onToggleSimulation,
                onRefreshMics = onRefreshMics,
                onToggleMicSelection = onToggleMicSelection,
                onAssignMicZone = onAssignMicZone,
                onSelectZone = onSelectZone,
                onSelectDriveCondition = onSelectDriveCondition,
                onToggleAutoDriveCondition = onToggleAutoDriveCondition,
                onResetData = onResetData,
            )

            1 -> ZoneMatrixTab(uiState = uiState)

            2 -> FaultReportTab(
                report = uiState.report,
                onRegenerate = onGenerateReport,
                onShare = onShareReport,
                onExportCsv = onExportCsv,
            )
        }
    }
}

@Composable
private fun LiveAcousticMapTab(
    uiState: AcousticAnalyzerUiState,
    onRequestStart: () -> Unit,
    onStopCapture: () -> Unit,
    onToggleSimulation: () -> Unit,
    onRefreshMics: () -> Unit,
    onToggleMicSelection: (Int) -> Unit,
    onAssignMicZone: (Int, AcousticZone) -> Unit,
    onSelectZone: (AcousticZone) -> Unit,
    onSelectDriveCondition: (DriveCondition) -> Unit,
    onToggleAutoDriveCondition: () -> Unit,
    onResetData: () -> Unit,
) {
    val activeMicZones = uiState.availableMics.filter { it.isActive }.map { it.assignedZone }.toSet()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AnimatedVisibility(visible = uiState.isSimulating) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Safety Simulation Mode — sweeping synthetic Engine Bay, Wheel, Cabin & Exhaust sounds.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberOnContainer,
                        )
                    }
                }
            }
        }

        // Control Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { if (uiState.isCapturing) onStopCapture() else onRequestStart() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isCapturing) CrimsonRedline else TelemetryEmerald,
                        contentColor = if (uiState.isCapturing) PureWhite else ObsidianBlack,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("acoustic_record_button"),
                ) {
                    Icon(
                        imageVector = if (uiState.isCapturing) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        if (uiState.isCapturing) "Stop Recording" else "Start Mics",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Button(
                    onClick = onToggleSimulation,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isSimulating) AmberWarning else ElevatedPanel,
                        contentColor = if (uiState.isSimulating) ObsidianBlack else PureWhite,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("acoustic_sim_button"),
                ) {
                    Icon(
                        imageVector = if (uiState.isSimulating) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(if (uiState.isSimulating) "Stop Sim" else "Sim Sweep")
                }

                IconButton(
                    onClick = onResetData,
                    modifier = Modifier.testTag("acoustic_reset_button"),
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = "Reset acoustic logs", tint = GunmetalMuted)
                }
            }
        }

        // Status hint
        item {
            Text(
                text = "${uiState.statusMessage} (${uiState.totalSamplesLogged} samples)",
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
            )
        }

        // Interactive Vehicle Acoustic Zone Map
        item {
            VehicleAcousticMapCanvas(
                selectedZone = uiState.selectedZone,
                zoneSummaries = uiState.zoneSummaries,
                activeMicZones = activeMicZones,
                onSelectZone = onSelectZone,
            )
        }

        // Drive Condition Tagging
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "DRIVE CONDITION (FOR FAULT CORRELATION)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = GunmetalMuted,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = uiState.autoDetectDriveCondition,
                        onClick = onToggleAutoDriveCondition,
                        label = { Text("Auto OBD") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan,
                            selectedLabelColor = ObsidianBlack,
                        ),
                    )
                    DriveCondition.entries.forEach { cond ->
                        FilterChip(
                            selected = uiState.driveCondition == cond,
                            onClick = { onSelectDriveCondition(cond) },
                            label = { Text(cond.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonRedline,
                                selectedLabelColor = PureWhite,
                            ),
                        )
                    }
                }
            }
        }

        // Live 7-band FFT Spectrum
        item {
            AcousticSpectrumCard(frame = uiState.latestFrame)
        }

        // Parallel Microphones Hardware List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MICROPHONES (${uiState.availableMics.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "Assign wireless BT, USB, or built-in mics to zones in parallel",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                }
                IconButton(onClick = onRefreshMics, modifier = Modifier.testTag("acoustic_refresh_mics")) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Rescan microphones", tint = OfficialCyan)
                }
            }
        }

        if (uiState.availableMics.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No microphone hardware detected yet. Connect a Bluetooth/USB mic and tap Refresh, or run Sim Sweep.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(uiState.availableMics, key = { it.id }) { mic ->
                MicrophoneCard(
                    mic = mic,
                    onToggleSelect = { onToggleMicSelection(mic.id) },
                    onAssignZone = { z -> onAssignMicZone(mic.id, z) },
                )
            }
        }
    }
}

@Composable
private fun MicrophoneCard(
    mic: AudioInputDeviceInfo,
    onToggleSelect: () -> Unit,
    onAssignZone: (AcousticZone) -> Unit,
) {
    val icon = when (mic.type) {
        MicSourceType.BLUETOOTH_WIRELESS -> Icons.Filled.BluetoothAudio
        MicSourceType.USB_EXTERNAL -> Icons.Filled.Usb
        MicSourceType.WIRED_HEADSET -> Icons.Filled.HeadsetMic
        else -> Icons.Filled.Mic
    }
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (mic.isActive) TelemetryEmerald else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleSelect() },
            ) {
                Checkbox(checked = mic.isSelected, onCheckedChange = { onToggleSelect() })
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (mic.isActive) TelemetryEmerald else OfficialCyan,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(mic.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1)
                    Text(
                        text = mic.statusNote + (mic.lastSplDb?.let { String.format(Locale.US, " · %.1f dB", it) } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (mic.isActive) TelemetryEmerald else GunmetalMuted,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AcousticZone.entries.forEach { z ->
                    FilterChip(
                        selected = mic.assignedZone == z,
                        onClick = { onAssignZone(z) },
                        label = { Text(z.shortLabel, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoneMatrixTab(uiState: AcousticAnalyzerUiState) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (uiState.zoneSummaries.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = GunmetalMuted, modifier = Modifier.size(32.dp))
                        Text("No zones mapped yet", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text(
                            "Record inside the cabin, under the hood, near wheels, or run Sim Sweep on the Live Map tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                }
            }
        } else {
            items(uiState.zoneSummaries) { z ->
                val col = severityColor(z.severity)
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, col.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${z.zone.displayName} · ${z.driveCondition.shortLabel}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Dom %.0f Hz · Crest %.1f dB · %d samples",
                                    z.dominantFreqHz,
                                    z.avgCrestDb,
                                    z.sampleCount,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                            if (z.avgRpm != null || z.avgSpeedKmh != null) {
                                Text(
                                    text = "OBD: ${z.avgRpm?.let { "${it.toInt()} rpm" } ?: "--"} · ${z.avgSpeedKmh?.let { "${it.toInt()} km/h" } ?: "--"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OfficialCyan,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = String.format(Locale.US, "%.1f dB", z.avgSplDb),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = col,
                            )
                            Text(
                                text = String.format(Locale.US, "PK %.0f · %s", z.peakSplDb, z.severity.label),
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalDim,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FaultReportTab(
    report: AcousticDiagnosticReport?,
    onRegenerate: () -> Unit,
    onShare: (AcousticDiagnosticReport) -> Unit,
    onExportCsv: (AcousticDiagnosticReport) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (report == null || report.totalSamples == 0) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = GunmetalMuted, modifier = Modifier.size(32.dp))
                        Text("No Acoustic Report Yet", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text(
                            "Capture audio from vehicle zones (engine bay, cabin, wheels, exhaust) or run Sim Sweep first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                }
            }
            return@LazyColumn
        }

        // Score Summary Card
        item {
            val scoreColor = when {
                report.overallScore >= 85 -> TelemetryEmerald
                report.overallScore >= 65 -> AmberWarning
                else -> RedlineGlow
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NVH HEALTH SCORE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = GunmetalMuted,
                            )
                            Text(
                                text = "${report.overallScore} / 100",
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = scoreColor,
                            )
                        }
                        if (report.isSimulated) {
                            StatusPill(label = "SAFETY SIM", color = AmberWarning, dot = true)
                        } else {
                            StatusPill(label = "${report.zonesMapped} ZONES", color = OfficialCyan, dot = true)
                        }
                    }
                    Text(report.summaryHeadline, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                    Text(
                        text = "Mics: ${report.microphonesUsed.joinToString(", ").ifBlank { "None" }} · ${report.totalSamples} samples",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onShare(report) },
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("acoustic_share_report"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = { onExportCsv(report) },
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("acoustic_export_csv"),
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("CSV", color = TelemetryEmerald)
                        }
                        OutlinedButton(
                            onClick = onRegenerate,
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.testTag("acoustic_regen_report"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh report", tint = PureWhite, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (report.findings.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No abnormal mechanical noise signatures detected across the mapped zones.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TelemetryEmerald,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(report.findings, key = { it.id }) { finding ->
                val accent = severityAccent(finding.severityName)
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = finding.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                                modifier = Modifier.weight(1f),
                            )
                            StatusPill(label = finding.severity.label, color = accent, dot = false)
                        }
                        Text(
                            text = "${finding.zone.displayName} · ${finding.driveCondition.shortLabel} · ${finding.confidencePct}% confidence",
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                        )
                        Text("Likely cause: ${finding.likelyCause}", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                        Text("Evidence: ${finding.evidenceSummary}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        Spacer(Modifier.height(2.dp))
                        finding.inspectionSteps.forEach { step ->
                            Text("• $step", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                        Text(
                            text = "Fix: ${finding.recommendedFix}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TelemetryEmerald,
                        )
                    }
                }
            }
        }
    }
}
