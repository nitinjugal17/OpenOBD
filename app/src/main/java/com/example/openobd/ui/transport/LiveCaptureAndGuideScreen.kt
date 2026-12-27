package com.example.openobd.ui.transport

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.obd.AuditVerdict
import com.example.openobd.domain.obd.LiveCaptureReport
import com.example.openobd.domain.obd.SensorDecodeCheck
import com.example.openobd.domain.transport.BleAdapterGuideProfile
import com.example.openobd.domain.transport.BleAdapterProfileCatalog
import com.example.openobd.domain.transport.BleAdapterType
import com.example.openobd.domain.transport.BleLinkDiagnostics
import com.example.openobd.domain.transport.ObdDevice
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

enum class LiveCaptureGuideTab(val label: String) {
    SETUP("Setup Guide"),
    CAPTURE("Live Capture"),
    HARDWARE("Hardware & Libs"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveCaptureAndGuideScreen(
    activeDevice: ObdDevice?,
    targetDevice: ObdDevice?,
    isConnected: Boolean,
    isSimulator: Boolean,
    bleDiagnostics: BleLinkDiagnostics?,
    report: LiveCaptureReport?,
    initialTab: LiveCaptureGuideTab = LiveCaptureGuideTab.SETUP,
    onRunLiveCapture: () -> Unit,
    onStopLiveCapture: () -> Unit,
    onCopyText: (label: String, text: String) -> Unit,
    onShareReport: (LiveCaptureReport) -> Unit,
    onOpenProNetworks: () -> Unit,
    onGoToScanner: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    val detectedProfile = remember(targetDevice, activeDevice, bleDiagnostics?.serviceUuid, report?.adapterVersion) {
        BleAdapterProfileCatalog.resolve(
            device = targetDevice ?: activeDevice,
            serviceUuid = bleDiagnostics?.serviceUuid,
            adapterVersion = report?.adapterVersion,
        )
    }
    var selectedType by remember(detectedProfile.type) { mutableStateOf(detectedProfile.type) }
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var completedSteps by remember(selectedType) { mutableStateOf(setOf<Int>()) }

    val profile: BleAdapterGuideProfile = remember(selectedType) {
        BleAdapterProfileCatalog.profileFor(selectedType)
    }
    val isRunning = report?.isRunning == true

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("live_capture_guide_screen"),
    ) {
        // Header
        Surface(color = CarbonSurface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("live_capture_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ADAPTER SETUP & LIVE CAPTURE",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = PureWhite,
                    )
                    Text(
                        text = "${profile.type.shortLabel} · ${if (isConnected) (if (isSimulator) "SIMULATOR" else "LIVE LINKED") else "OFFLINE GUIDE"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isConnected && !isSimulator) TelemetryEmerald else OfficialCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (report != null && !isRunning) {
                    IconButton(onClick = { onShareReport(report) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share capture report", tint = OfficialCyan)
                    }
                }
            }
        }

        // 3 Top-level Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveCaptureGuideTab.entries.forEach { tab ->
                val selected = activeTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                        selectedLabelColor = OfficialCyan,
                        containerColor = ElevatedPanel,
                        labelColor = SteelSilver,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = HairlineDivider,
                        selectedBorderColor = OfficialCyan,
                    ),
                    modifier = Modifier.testTag("capture_guide_tab_${tab.name.lowercase(Locale.US)}"),
                )
            }
        }
        HorizontalDivider(color = HairlineDivider)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Adapter Model Selector Strip (always available so users see instructions for any BLE model/type)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if ((targetDevice ?: activeDevice) != null) {
                            "DETECTED: ${detectedProfile.displayName} (tap another to compare)"
                        } else {
                            "SELECT YOUR BLE / USB / WI-FI ADAPTER MODEL"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = GunmetalMuted,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BleAdapterType.entries.forEach { t ->
                            val sel = selectedType == t
                            FilterChip(
                                selected = sel,
                                onClick = { selectedType = t },
                                label = { Text(t.badge, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline.copy(alpha = 0.25f),
                                    selectedLabelColor = PureWhite,
                                    containerColor = CarbonSurface,
                                    labelColor = SteelSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = sel,
                                    borderColor = HairlineDivider,
                                    selectedBorderColor = CrimsonRedline,
                                ),
                                modifier = Modifier.testTag("adapter_type_chip_${t.name.lowercase(Locale.US)}"),
                            )
                        }
                    }
                }
            }

            when (activeTab) {
                LiveCaptureGuideTab.SETUP -> {
                    // Profile Summary & Pairing Rule Card
                    item {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Bluetooth, null, tint = OfficialCyan, modifier = Modifier.size(20.dp))
                                    Text(profile.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black, color = PureWhite, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        label = if (profile.supportsAtmaMonitor) "ATMA OK" else "POLL SAFE",
                                        color = if (profile.supportsAtmaMonitor) TelemetryEmerald else AmberWarning,
                                        dot = false,
                                    )
                                }
                                Text(profile.chipFamily, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                                Surface(
                                    color = AmberWarning.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.Warning, null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                                        Text(profile.osPairingRule, style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                    }
                                }
                                ProfileSpecLine("Service UUID", profile.serviceUuidHint)
                                ProfileSpecLine("Write (TX)", profile.writeCharHint)
                                ProfileSpecLine("Notify (RX)", profile.notifyCharHint)
                                ProfileSpecLine("MTU Policy", profile.mtuGuidance)
                                ProfileSpecLine("Expected OK", profile.sampleInitExpectation)
                            }
                        }
                    }

                    // Interactive Step-by-Step Setup Checklist
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "STEP-BY-STEP SETUP (${completedSteps.size}/${profile.setupSteps.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite,
                            )
                            Text(
                                "Tap steps to check off",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                    }
                    items(profile.setupSteps, key = { "${profile.type.name}_${it.stepNumber}" }) { step ->
                        val checked = step.stepNumber in completedSteps
                        Surface(
                            color = if (checked) TelemetryEmerald.copy(alpha = 0.10f) else CarbonSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (checked) TelemetryEmerald.copy(alpha = 0.6f) else HairlineDivider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    completedSteps = if (checked) completedSteps - step.stepNumber else completedSteps + step.stepNumber
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = if (checked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (checked) TelemetryEmerald else SteelSilver,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${step.stepNumber}. ${step.title}", fontWeight = FontWeight.Bold, color = PureWhite, fontSize = 13.sp)
                                    Text(step.detail, color = SteelSilver, fontSize = 12.sp)
                                    step.commandHint?.let { hint ->
                                        Surface(color = ObsidianBlack, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                hint,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = OfficialCyan,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quirks & Fixes
                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("MODEL QUIRKS & TROUBLESHOOTING", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = AmberWarning)
                                profile.quirksAndFixes.forEach { q ->
                                    Text("• $q", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                                }
                                Spacer(Modifier.height(4.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { activeTab = LiveCaptureGuideTab.CAPTURE },
                                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Go to Live Capture", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = onGoToScanner,
                                        border = BorderStroke(1.dp, OfficialCyan),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text("Open Scanner", color = OfficialCyan)
                                    }
                                }
                            }
                        }
                    }
                }

                LiveCaptureGuideTab.CAPTURE -> {
                    // Action Banner
                    item {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (isConnected) TelemetryEmerald.copy(alpha = 0.5f) else AmberWarning.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Router, null, tint = if (isConnected) TelemetryEmerald else AmberWarning)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isConnected) "Ready for Read-Only Live Capture" else "No Adapter Connected",
                                            fontWeight = FontWeight.Bold,
                                            color = PureWhite,
                                            fontSize = 14.sp,
                                        )
                                        Text(
                                            text = if (isConnected) {
                                                "Polls ATI, ATRV, ATDPN, ATDP, 0100/0120/0140 & 11 core PIDs, then cross-checks ObdPidRegistry vs ComprehensiveSensorCatalog."
                                            } else {
                                                "Connect a BLE / USB / Wi-Fi adapter (or Demo Mode) on the Scanner tab to capture live frames."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SteelSilver,
                                        )
                                    }
                                }
                                if (isRunning) {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = OfficialCyan,
                                        trackColor = ObsidianBlack,
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (isConnected) {
                                        Button(
                                            onClick = if (isRunning) onStopLiveCapture else onRunLiveCapture,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isRunning) CrimsonRedline else TelemetryEmerald,
                                                contentColor = if (isRunning) PureWhite else ObsidianBlack,
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("run_live_capture_btn"),
                                        ) {
                                            Icon(if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isRunning) "Stop Capture" else "Run Live Capture", fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Button(
                                            onClick = onGoToScanner,
                                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Text("Connect Adapter", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (report != null && !isRunning) {
                                        OutlinedButton(
                                            onClick = { onCopyText("Live Capture Report", report.buildShareReportText()) },
                                            border = BorderStroke(1.dp, OfficialCyan),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Icon(Icons.Filled.ContentCopy, null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy", color = OfficialCyan)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onOpenProNetworks,
                                        border = BorderStroke(1.dp, HairlineDivider),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text("Raw CAN / SLCAN", color = SteelSilver)
                                    }
                                }
                            }
                        }
                    }

                    // Live BLE GATT Diagnostics Card (shown when BLE transport has reported diagnostics)
                    if (bleDiagnostics != null) {
                        item {
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("LIVE BLE GATT DIAGNOSTICS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = OfficialCyan)
                                    ProfileSpecLine("Service UUID", bleDiagnostics.serviceUuid)
                                    ProfileSpecLine("Write Char", "${bleDiagnostics.writeCharUuid} (${bleDiagnostics.writeMode})")
                                    ProfileSpecLine("Notify Char", "${bleDiagnostics.notifyCharUuid} (${bleDiagnostics.notifyMode})")
                                    ProfileSpecLine(
                                        "MTU / CCCD",
                                        "${bleDiagnostics.negotiatedMtuPayload}B payload${if (bleDiagnostics.mtuSkippedForStability) " (skipped for stability)" else ""} · CCCD=${if (bleDiagnostics.cccdEnabled) "ENABLED" else "FALLBACK"}",
                                    )
                                    ProfileSpecLine("Byte Traffic", "TX ${bleDiagnostics.txBytes} B · RX ${bleDiagnostics.rxBytes} B")
                                    bleDiagnostics.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                                        Text("Note: $err", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                                    }
                                }
                            }
                        }
                    }

                    // Protocol Analyzer & Summary
                    if (report != null) {
                        item {
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("PROTOCOL ANALYSIS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PureWhite)
                                        StatusPill(
                                            label = "ATDPN ${report.protocolSpec.code}",
                                            color = if (report.protocolSpec.code == "0") AmberWarning else TelemetryEmerald,
                                            dot = false,
                                        )
                                    }
                                    Text(report.protocolSpec.name, fontWeight = FontWeight.Bold, color = OfficialCyan, fontSize = 14.sp)
                                    ProfileSpecLine("Bus / Speed", "${report.protocolSpec.busType} · ${report.protocolSpec.bitrate} · ${report.protocolSpec.headerBits}")
                                    ProfileSpecLine("Firmware", report.adapterVersion)
                                    ProfileSpecLine(
                                        "Battery / PIDs",
                                        "${report.batteryVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"} · ${report.supportedPidCount} PIDs · avg ${report.avgLatencyMs} ms",
                                    )
                                    Text(report.protocolSpec.vehicleNotes, style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill("PASS ${report.passCount}", TelemetryEmerald, dot = false)
                                        StatusPill("WARN ${report.warnCount}", AmberWarning, dot = false)
                                        StatusPill("MISMATCH ${report.mismatchCount}", CrimsonRedline, dot = false)
                                        StatusPill("NO DATA ${report.noDataCount}", GunmetalMuted, dot = false)
                                    }
                                }
                            }
                        }

                        // Sensor Decode Verification Rows
                        if (report.sensorChecks.isNotEmpty()) {
                            item {
                                Text(
                                    "SENSOR DECODING AUDIT (${report.sensorChecks.size} PIDS)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite,
                                )
                            }
                            items(report.sensorChecks, key = { it.command }) { check ->
                                SensorAuditCard(check)
                            }
                        }

                        // Raw TX -> RX Capture Log
                        if (report.frames.isNotEmpty()) {
                            item {
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "RAW TX → RX CAPTURE LOG (${report.frames.size} FRAMES)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PureWhite,
                                        )
                                        report.frames.forEach { f ->
                                            val c = when (f.status) {
                                                "OK" -> TelemetryEmerald
                                                "NO_DATA" -> AmberWarning
                                                else -> CrimsonRedline
                                            }
                                            Text(
                                                text = "> ${f.command} [${f.status} · ${f.latencyMs}ms]  ${f.rawReply.replace('\n', ' ').take(90)}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = c,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LiveCaptureGuideTab.HARDWARE -> {
                    item {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Build, null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                                    Text("HARDWARE NEEDED (${profile.type.badge})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PureWhite)
                                }
                                profile.hardwareNeeded.forEach { hw ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Filled.CheckCircle, null, tint = TelemetryEmerald, modifier = Modifier.size(15.dp))
                                        Text(hw, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Memory, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                    Text("LIBRARY & PROTOCOL STACK", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = PureWhite)
                                }
                                profile.librariesUsed.forEach { lib ->
                                    Surface(
                                        color = ElevatedPanel,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, HairlineDivider),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(lib.name, fontWeight = FontWeight.Bold, color = PureWhite, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                                StatusPill(
                                                    label = lib.status,
                                                    color = if (lib.status.contains("Offline")) TelemetryEmerald else OfficialCyan,
                                                    dot = false,
                                                )
                                            }
                                            Text(lib.role, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.VerifiedUser, null, tint = TelemetryEmerald, modifier = Modifier.size(20.dp))
                                Text(
                                    "All diagnostic captures in OpenOBD AI are strictly read-only. Never use write commands (`O` active CAN, Mode 04 clear, UDS 0x2E/0x31) while driving.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSilver,
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SensorAuditCard(check: SensorDecodeCheck) {
    val accent = when (check.verdict) {
        AuditVerdict.PASS -> TelemetryEmerald
        AuditVerdict.WARN -> AmberWarning
        AuditVerdict.MISMATCH, AuditVerdict.ERROR -> CrimsonRedline
        AuditVerdict.NO_DATA -> GunmetalMuted
    }
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${check.command} · ${check.label}",
                    fontWeight = FontWeight.Bold,
                    color = PureWhite,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(check.verdict.label, accent, dot = false)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (check.primaryValue == "—") "—" else "${check.primaryValue} ${check.unit}",
                    fontWeight = FontWeight.Black,
                    color = accent,
                    fontSize = 14.sp,
                )
                Text(
                    text = "cat: ${check.catalogValue} · ${check.latencyMs}ms",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = GunmetalDim,
                )
            }
            Text(
                text = "HEX: ${check.payloadHex.ifBlank { "—" }} · ${check.formula}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = OfficialCyan,
            )
            Text(check.note, fontSize = 10.sp, color = SteelSilver)
        }
    }
}

@Composable
private fun ProfileSpecLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = GunmetalMuted,
            modifier = Modifier.width(88.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = PureWhite,
            modifier = Modifier.weight(1f),
        )
    }
}
