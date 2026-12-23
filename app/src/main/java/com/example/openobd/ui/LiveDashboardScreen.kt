package com.example.openobd.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.SimulatorScenario
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.ui.components.AnomalyBannerCard
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.SectionHeader
import com.example.openobd.ui.components.StatusPill
import com.example.openobd.ui.components.TachometerArcGauge
import com.example.openobd.ui.components.TelemetryTile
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
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald
import kotlin.math.abs

@Composable
fun LiveDashboardScreen(
    connection: ConnectionUiState,
    snapshot: VehicleHealthSnapshot?,
    anomalies: List<AnomalyAlert>,
    dtcs: List<DtcRecord>,
    isBusyDtc: Boolean,
    unitSystem: UnitSystem,
    onSelectScenario: (SimulatorScenario) -> Unit,
    onDiagnoseAnomaly: (AnomalyAlert) -> Unit,
    onRefreshDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    onSaveScan: () -> Unit,
    onShareReport: () -> Unit,
    onOpenPartCamera: () -> Unit,
    onGoToScanner: () -> Unit,
    onStartSimulator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showClearDialog by remember { mutableStateOf(false) }
    var selectedDtcFilter by remember { mutableStateOf<DtcMode?>(null) }

    val isConnected = connection.state == ConnectionState.CONNECTED
    val isSimulator = connection.activeDevice?.transportType == TransportType.SIMULATOR

    val (speedVal, speedUnit) = UnitFormatter.formatSpeed(snapshot?.speedKmh, unitSystem)
    val (coolantVal, coolantUnit) = UnitFormatter.formatTemp(snapshot?.coolantTempC, unitSystem)
    val (iatVal, iatUnit) = UnitFormatter.formatTemp(snapshot?.intakeAirTempC, unitSystem)
    val (mapVal, mapUnit) = UnitFormatter.formatPressure(snapshot?.mapKpa, unitSystem)
    val voltVal = snapshot?.voltageV?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "--"

    val combinedTrim = snapshot?.combinedFuelTrimPercent
    val trimAlert = combinedTrim != null && abs(combinedTrim) > 15.0
    val coolantAlert = (snapshot?.coolantTempC ?: 0.0) > 105.0
    val voltAlert = snapshot?.voltageV?.let { v ->
        val rpm = snapshot.rpm ?: 0.0
        (rpm > 600.0 && (v < 13.2 || v > 14.9)) || (rpm == 0.0 && v < 12.1)
    } ?: false

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE TELEMETRY",
                        style = MaterialTheme.typography.headlineLarge,
                        color = PureWhite,
                    )
                    Text(
                        text = connection.activeDevice?.name ?: "No adapter connected",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        label = if (isSimulator) "SIM LIVE" else if (isConnected) "ECU LIVE" else "IDLE",
                        color = if (isConnected) TelemetryEmerald else GunmetalMuted,
                    )
                    IconButton(
                        onClick = onOpenPartCamera,
                        modifier = Modifier.testTag("dashboard_scan_part_button"),
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = "Scan broken part", tint = OfficialCyan)
                    }
                    IconButton(
                        onClick = onShareReport,
                        modifier = Modifier.testTag("dashboard_share_report_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Export diagnostic report", tint = SteelSilver)
                    }
                }
            }
        }

        if (!isConnected) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Speed,
                    title = "Not Connected to an ECU",
                    description = "Connect a Konnwei/ELM327 adapter on the Scanner tab or launch the Virtual ELM327 Simulator to inspect live PID streams and anomaly alerts.",
                    accent = CrimsonRedline,
                    actionLabel = "Launch ELM327 Simulator",
                    onAction = onStartSimulator,
                )
            }
            item {
                OutlinedButton(
                    onClick = onGoToScanner,
                    border = BorderStroke(1.dp, HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, tint = SteelSilver, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Bluetooth / Wi-Fi Scanner", color = SteelSilver)
                }
            }
        }

        // Simulator scenario hot-switcher
        if (isConnected && isSimulator) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SIMULATOR FAULT SCENARIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SimulatorScenario.entries.forEach { scenario ->
                            val selected = connection.simulatorScenario == scenario
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectScenario(scenario) },
                                label = { Text(scenario.shortBadge + " · " + scenario.displayName, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline,
                                    selectedLabelColor = PureWhite,
                                    containerColor = CarbonSurface,
                                    labelColor = SteelSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HairlineDivider,
                                    selectedBorderColor = CrimsonRedline,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Hero Tachometer Gauge
        item {
            TachometerArcGauge(
                rpm = snapshot?.rpm,
                speedText = speedVal,
                speedUnit = speedUnit,
                voltageText = voltVal,
            )
        }

        // Live Anomaly Alerts (before MIL triggers!)
        items(anomalies, key = { it.ruleId }) { alert ->
            AnomalyBannerCard(
                alert = alert,
                onDiagnoseClick = { onDiagnoseAnomaly(alert) },
            )
        }

        // Live PID Grid (2-column compact rows)
        item {
            SectionHeader(
                title = "Active Sensor Stream",
                subtitle = connection.lastRawFrame.takeIf { it.isNotBlank() }?.let { "RX: $it" }
                    ?: "Core SAE J1979 Mode 01 PIDs",
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryTile(
                        label = "Coolant Temp",
                        value = coolantVal,
                        unit = coolantUnit,
                        pidHint = "0105",
                        isAlert = coolantAlert,
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryTile(
                        label = "Battery Volt",
                        value = voltVal,
                        unit = "V",
                        pidHint = if (connection.initReport?.usesAtrvFallback == true) "ATRV" else "0142",
                        isAlert = voltAlert,
                        accentColor = if (voltAlert) RedlineGlow else TelemetryEmerald,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryTile(
                        label = "STFT Bank 1",
                        value = snapshot?.stftPercent?.let { "%+.1f".format(it) } ?: "--",
                        unit = "%",
                        pidHint = "0106",
                        isAlert = trimAlert,
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryTile(
                        label = "LTFT Bank 1",
                        value = snapshot?.ltftPercent?.let { "%+.1f".format(it) } ?: "--",
                        unit = "%",
                        pidHint = "0107",
                        isAlert = trimAlert,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryTile(
                        label = "MAF Air Flow",
                        value = snapshot?.mafGramsPerSec?.let { "%.2f".format(it) } ?: "--",
                        unit = "g/s",
                        pidHint = "0110",
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryTile(
                        label = "Engine Load",
                        value = snapshot?.engineLoadPercent?.let { "%.0f".format(it) } ?: "--",
                        unit = "%",
                        pidHint = "0104",
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryTile(
                        label = "Throttle Pos",
                        value = snapshot?.throttlePercent?.let { "%.1f".format(it) } ?: "--",
                        unit = "%",
                        pidHint = "0111",
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryTile(
                        label = "Intake MAP",
                        value = mapVal,
                        unit = mapUnit,
                        pidHint = "010B",
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TelemetryTile(
                        label = "Intake Air Temp",
                        value = iatVal,
                        unit = iatUnit,
                        pidHint = "010F",
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryTile(
                        label = "Combined Trim",
                        value = combinedTrim?.let { "%+.1f".format(it) } ?: "--",
                        unit = "%",
                        pidHint = "S+L",
                        isAlert = trimAlert,
                        accentColor = if (trimAlert) AmberWarning else TelemetryEmerald,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // DTC Reader & Clear Section
        item {
            Spacer(Modifier.height(6.dp))
            SectionHeader(
                title = "Trouble Codes (DTCs)",
                subtitle = "Modes 03 Stored · 07 Pending · 0A Permanent",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onSaveScan,
                            modifier = Modifier.testTag("save_scan_history_button"),
                        ) {
                            Icon(Icons.Filled.BookmarkAdd, contentDescription = "Save scan to history", tint = SteelSilver)
                        }
                        IconButton(
                            onClick = onRefreshDtcs,
                            modifier = Modifier.testTag("refresh_dtcs_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Scan DTCs", tint = CrimsonRedline)
                        }
                    }
                },
            )
            AnimatedVisibility(visible = isBusyDtc) {
                LinearProgressIndicator(
                    color = CrimsonRedline,
                    trackColor = HairlineDivider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }
        }

        // Mode filter chips + Clear button
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = selectedDtcFilter == null,
                    onClick = { selectedDtcFilter = null },
                    label = { Text("All (${dtcs.size})", style = MaterialTheme.typography.labelSmall) },
                    colors = dtcChipColors(),
                )
                DtcMode.entries.forEach { mode ->
                    val count = dtcs.count { it.mode == mode }
                    FilterChip(
                        selected = selectedDtcFilter == mode,
                        onClick = { selectedDtcFilter = mode },
                        label = { Text("${mode.displayLabel} ($count)", style = MaterialTheme.typography.labelSmall) },
                        colors = dtcChipColors(),
                    )
                }
            }
        }

        val filteredDtcs = if (selectedDtcFilter == null) dtcs else dtcs.filter { it.mode == selectedDtcFilter }
        if (filteredDtcs.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("No DTCs in Selected Mode", style = MaterialTheme.typography.titleSmall, color = TelemetryEmerald)
                            Text("Anomaly monitor remains active for early faults.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                    }
                }
            }
        } else {
            items(filteredDtcs, key = { "${it.mode.name}_${it.code}" }) { dtc ->
                val accent = when (dtc.mode) {
                    DtcMode.STORED_03 -> CrimsonRedline
                    DtcMode.PENDING_07 -> AmberWarning
                    DtcMode.PERMANENT_0A -> GunmetalDim
                }
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = dtc.code,
                                style = MaterialTheme.typography.headlineMedium,
                                color = accent,
                            )
                            StatusPill(label = dtc.mode.displayLabel, color = accent, dot = false)
                        }
                        Text(
                            text = dtc.system.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                        Text(
                            text = dtc.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                    }
                }
            }
        }

        // Clear DTCs (Mode 04) button with safety dialog
        item {
            OutlinedButton(
                onClick = { showClearDialog = true },
                enabled = isConnected && !isBusyDtc,
                border = BorderStroke(1.dp, if (isConnected) CrimsonRedline else HairlineDivider),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_dtcs_button"),
            ) {
                Icon(Icons.Filled.DeleteSweep, null, tint = if (isConnected) CrimsonRedline else GunmetalDim, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Clear Stored & Pending DTCs (Mode 04)",
                    color = if (isConnected) CrimsonRedline else GunmetalDim,
                )
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = CarbonSurface,
            title = { Text("Clear Fault Codes (Mode 04)?", color = PureWhite) },
            text = {
                Text(
                    "Clearing DTCs resets the Check Engine Light and emissions readiness monitors. " +
                        "Permanent (0A) codes remain until the ECU verifies the repair. Confirm only when you have recorded current codes.",
                    color = SteelSilver,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearDtcs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                    modifier = Modifier.testTag("confirm_clear_dtcs_button"),
                ) {
                    Text("Clear Now", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = GunmetalMuted)
                }
            },
        )
    }
}

@Composable
private fun dtcChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = CrimsonRedline,
    selectedLabelColor = PureWhite,
    containerColor = ElevatedPanel,
    labelColor = SteelSilver,
)
