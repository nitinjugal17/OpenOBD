package com.example.openobd.ui.battery

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.battery.BatteryChemistry
import com.example.openobd.domain.battery.BatteryConfig
import com.example.openobd.domain.battery.BatteryConnectionStatus
import com.example.openobd.domain.battery.BatteryOverallVerdict
import com.example.openobd.domain.battery.BatteryRatingStandard
import com.example.openobd.domain.battery.BatteryTestAnalyzer
import com.example.openobd.domain.battery.BatteryTesterUiState
import com.example.openobd.domain.battery.DiscoveredBatteryDevice
import com.example.openobd.domain.battery.SavedBatteryTest
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.StatusPill
import com.example.openobd.ui.openObdTextFieldColors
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BatteryHistoryFilter(val label: String) {
    ALL("All"),
    HARDWARE("Hardware"),
    SIMULATED("Simulated"),
}

@Composable
fun BatteryTesterScreen(
    state: BatteryTesterUiState,
    savedTests: List<SavedBatteryTest>,
    isObdConnected: Boolean,
    vehicleTitle: String,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onConnectBleDevice: (DiscoveredBatteryDevice) -> Unit,
    onStartObdVoltageFeed: () -> Unit,
    onProbeObdBatteryBms: () -> Unit = {},
    onStartSimulationMode: () -> Unit,
    onDisconnect: () -> Unit,
    onUpdateConfig: (BatteryConfig) -> Unit,
    onRunFullAutoSuite: () -> Unit = {},
    onRunHealthTest: () -> Unit,
    onRunCrankingTest: () -> Unit,
    onRunChargingTest: () -> Unit,
    onEvaluateParasiticDraw: (Double, Double) -> Unit = { _, _ -> },
    onEvaluateCableDrop: (Double, Double?) -> Unit = { _, _ -> },
    onToggleBmsChecklist: (String) -> Unit = {},
    onOpenTpmsScreen: () -> Unit = {},
    onSaveCurrentResult: (String) -> Unit,
    onSendRawCommand: (String) -> Unit,
    onDeleteTest: (Long) -> Unit,
    onShareTest: (SavedBatteryTest) -> Unit,
    onExportAll: (Boolean) -> Unit, // true = JSON, false = CSV
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var historyFilter by remember { mutableStateOf(BatteryHistoryFilter.ALL) }
    var noteText by remember { mutableStateOf("") }
    var rawCmdText by remember { mutableStateOf("") }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        if (granted) onStartBleScan()
    }

    val requestScan = {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        btPermissionLauncher.launch(perms)
    }

    val isActive = state.connectionStatus == BatteryConnectionStatus.CONNECTED ||
        state.connectionStatus == BatteryConnectionStatus.SIMULATING ||
        state.connectionStatus == BatteryConnectionStatus.OBD_FEED

    val statusColor = when (state.connectionStatus) {
        BatteryConnectionStatus.CONNECTED -> TelemetryEmerald
        BatteryConnectionStatus.OBD_FEED -> OfficialCyan
        BatteryConnectionStatus.SIMULATING -> AmberWarning
        BatteryConnectionStatus.CONNECTING -> OfficialCyan
        BatteryConnectionStatus.ERROR -> CrimsonRedline
        BatteryConnectionStatus.DISCONNECTED -> GunmetalMuted
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("battery_tester_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("battery_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "BATTERY & ALTERNATOR",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (state.connectedDeviceName.isNotBlank()) {
                        "${state.connectedDeviceName} · ${state.activeProtocol.shortLabel}"
                    } else {
                        "KONNWEI BK/KW · BM2/BM6 · Open-HW ESP32/INA226"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(
                label = when (state.connectionStatus) {
                    BatteryConnectionStatus.CONNECTED -> "LIVE HW"
                    BatteryConnectionStatus.SIMULATING -> "SIMULATION"
                    BatteryConnectionStatus.OBD_FEED -> "OBD FEED"
                    BatteryConnectionStatus.CONNECTING -> "LINKING"
                    BatteryConnectionStatus.ERROR -> "ERROR"
                    BatteryConnectionStatus.DISCONNECTED -> "OFFLINE"
                },
                color = statusColor,
                dot = isActive,
                modifier = Modifier.padding(end = 10.dp),
            )
        }

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = CarbonSurface,
            contentColor = OfficialCyan,
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Live & Test") },
                modifier = Modifier.testTag("battery_tab_live"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Tools & BMS") },
                modifier = Modifier.testTag("battery_tab_tools"),
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("History (${savedTests.size})") },
                modifier = Modifier.testTag("battery_tab_history"),
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = { Text("Open HW") },
                modifier = Modifier.testTag("battery_tab_openhw"),
            )
        }

        when (selectedTab) {
            0 -> LiveAndTestTab(
                state = state,
                previousTest = savedTests.firstOrNull(),
                isActive = isActive,
                isObdConnected = isObdConnected,
                vehicleTitle = vehicleTitle,
                noteText = noteText,
                onNoteChange = { noteText = it },
                onStartScan = requestScan,
                onStopScan = onStopBleScan,
                onConnectDevice = onConnectBleDevice,
                onStartObdFeed = onStartObdVoltageFeed,
                onProbeObdBatteryBms = onProbeObdBatteryBms,
                onStartSim = onStartSimulationMode,
                onDisconnect = onDisconnect,
                onUpdateConfig = onUpdateConfig,
                onRunFullSuite = onRunFullAutoSuite,
                onRunHealthTest = onRunHealthTest,
                onRunCrankingTest = onRunCrankingTest,
                onRunChargingTest = onRunChargingTest,
                onSaveResult = {
                    onSaveCurrentResult(noteText)
                    noteText = ""
                },
            )
            1 -> BatteryToolsAndBmsTab(
                state = state,
                isObdConnected = isObdConnected,
                onProbeObdBatteryBms = onProbeObdBatteryBms,
                onEvaluateParasiticDraw = onEvaluateParasiticDraw,
                onEvaluateCableDrop = onEvaluateCableDrop,
                onToggleBmsItem = onToggleBmsChecklist,
                onOpenTpmsScreen = onOpenTpmsScreen,
            )
            2 -> HistoryTab(
                tests = savedTests,
                filter = historyFilter,
                onFilterChange = { historyFilter = it },
                onDelete = onDeleteTest,
                onShare = onShareTest,
                onExportAll = onExportAll,
            )
            3 -> OpenHardwareSpecTab(
                state = state,
                rawCmd = rawCmdText,
                onRawCmdChange = { rawCmdText = it },
                onSendRaw = {
                    if (rawCmdText.isNotBlank()) {
                        onSendRawCommand(rawCmdText)
                        rawCmdText = ""
                    }
                },
            )
        }
    }
}

@Composable
private fun LiveAndTestTab(
    state: BatteryTesterUiState,
    previousTest: SavedBatteryTest?,
    isActive: Boolean,
    isObdConnected: Boolean,
    vehicleTitle: String,
    noteText: String,
    onNoteChange: (String) -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectDevice: (DiscoveredBatteryDevice) -> Unit,
    onStartObdFeed: () -> Unit,
    onProbeObdBatteryBms: () -> Unit,
    onStartSim: () -> Unit,
    onDisconnect: () -> Unit,
    onUpdateConfig: (BatteryConfig) -> Unit,
    onRunFullSuite: () -> Unit,
    onRunHealthTest: () -> Unit,
    onRunCrankingTest: () -> Unit,
    onRunChargingTest: () -> Unit,
    onSaveResult: () -> Unit,
) {
    var showConfig by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.connectionStatus == BatteryConnectionStatus.SIMULATING) {
            item {
                Surface(
                    color = AmberWarning.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Warning, null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Text(
                            text = "SAFETY SIMULATION MODE — synthetic battery/cranking/alternator waveforms for bench preview.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AmberWarning,
                        )
                    }
                }
            }
        }

        // Hardware Connection Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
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
                        Text(
                            text = "HARDWARE SOURCE",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = OfficialCyan,
                        )
                        if (isActive) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.7f)),
                                modifier = Modifier.height(48.dp).testTag("battery_disconnect_button"),
                            ) {
                                Icon(Icons.Filled.Stop, null, tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Disconnect", color = CrimsonRedline, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = if (state.isScanning) onStopScan else onStartScan,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isScanning) CrimsonRedline else OfficialCyan,
                                contentColor = ObsidianBlack,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("battery_scan_ble_button"),
                        ) {
                            Icon(
                                if (state.isScanning) Icons.Filled.Stop else Icons.AutoMirrored.Filled.BluetoothSearching,
                                null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isScanning) "Stop Scan" else "Scan BLE", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onStartObdFeed,
                            enabled = isObdConnected,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isObdConnected) TelemetryEmerald.copy(alpha = 0.7f) else HairlineDivider),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("battery_obd_feed_button"),
                        ) {
                            Icon(Icons.Filled.Bolt, null, tint = if (isObdConnected) TelemetryEmerald else GunmetalMuted, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("OBD Feed", color = if (isObdConnected) TelemetryEmerald else GunmetalMuted, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onStartSim,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(0.9f).height(48.dp).testTag("battery_sim_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Demo", color = AmberWarning, maxLines = 1)
                        }
                    }

                    state.statusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    }

                    if (state.isScanning) {
                        LinearProgressIndicator(
                            color = OfficialCyan,
                            trackColor = HairlineDivider,
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        )
                    }

                    if (state.discoveredDevices.isNotEmpty() && !isActive) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            state.discoveredDevices.take(8).forEach { dev ->
                                Surface(
                                    onClick = { onConnectDevice(dev) },
                                    color = ElevatedPanel,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (dev.isSignatureMatch) TelemetryEmerald.copy(alpha = 0.6f) else HairlineDivider,
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("battery_device_${dev.address.replace(":", "")}"),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                Icons.Filled.Bluetooth,
                                                null,
                                                tint = if (dev.isSignatureMatch) TelemetryEmerald else OfficialCyan,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Column {
                                                Text(dev.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${dev.protocolHint.shortLabel} · ${dev.address}${dev.rssi?.let { " · ${it} dBm" }.orEmpty()}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = GunmetalMuted,
                                                )
                                            }
                                        }
                                        StatusPill(
                                            label = if (dev.isSignatureMatch) "MATCH" else "BLE",
                                            color = if (dev.isSignatureMatch) TelemetryEmerald else SteelSilver,
                                            dot = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Reading Hero + Waveform
        item {
            val live = state.liveReading
            val voltColor = when {
                live == null -> GunmetalMuted
                live.voltageV < 11.8 -> CrimsonRedline
                live.voltageV in 11.8..12.2 -> AmberWarning
                live.voltageV > 14.9 -> CrimsonRedline
                live.voltageV > 13.4 -> OfficialCyan
                else -> TelemetryEmerald
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (live != null) voltColor.copy(alpha = 0.6f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("battery_live_hero_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column {
                            Text(
                                text = "TERMINAL VOLTAGE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                                color = GunmetalMuted,
                            )
                            Text(
                                text = live?.let { "${"%.2f".format(Locale.US, it.voltageV)} V" } ?: "--.-- V",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = voltColor,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = vehicleTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = SteelSilver,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${state.config.chemistry.displayName} · ${state.config.ratedValue} ${state.config.standard.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GunmetalMuted,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BatteryMetricTile(
                            label = "CURRENT",
                            value = live?.currentA?.let { "${"%.1f".format(Locale.US, it)} A" } ?: "--",
                            accent = OfficialCyan,
                            modifier = Modifier.weight(1f),
                        )
                        BatteryMetricTile(
                            label = "RESISTANCE",
                            value = (live?.resistanceMohm ?: state.healthResult?.internalResistanceMohm)?.let {
                                "${"%.2f".format(Locale.US, it)} mΩ"
                            } ?: "--",
                            accent = AmberWarning,
                            modifier = Modifier.weight(1f),
                        )
                        BatteryMetricTile(
                            label = "TEMP",
                            value = "${"%.0f".format(Locale.US, live?.temperatureC ?: state.config.ambientTempC)}°C",
                            accent = TelemetryEmerald,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    BatteryVoltageWaveformChart(
                        samples = state.liveWaveform,
                        accentColor = voltColor.takeIf { live != null } ?: OfficialCyan,
                    )

                    if (state.connectionStatus == BatteryConnectionStatus.OBD_FEED) {
                        val obd = state.obdBatterySnapshot
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().testTag("battery_obd_telemetry_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "OBD-II DIRECT · ${obd?.enginePhaseLabel ?: "ATRV + PID 0142"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = OfficialCyan,
                                    )
                                    OutlinedButton(
                                        onClick = onProbeObdBatteryBms,
                                        enabled = !state.isRunningTest,
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                        modifier = Modifier.height(48.dp).testTag("battery_obd_probe_bms_button"),
                                    ) {
                                        Text("Probe BMS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    BatteryMetricTile(
                                        label = "PIN-16",
                                        value = obd?.adapterPin16VoltageV?.let { "${"%.2f".format(Locale.US, it)}V" } ?: "--",
                                        accent = OfficialCyan,
                                        modifier = Modifier.weight(1f),
                                    )
                                    BatteryMetricTile(
                                        label = "ECU 0142",
                                        value = obd?.ecuModuleVoltageV?.let { "${"%.2f".format(Locale.US, it)}V" } ?: "--",
                                        accent = TelemetryEmerald,
                                        modifier = Modifier.weight(1f),
                                    )
                                    BatteryMetricTile(
                                        label = "DROP ΔV",
                                        value = obd?.harnessDropV?.let { "${"%.2f".format(Locale.US, it)}V" } ?: "--",
                                        accent = if ((obd?.harnessDropV ?: 0.0) > 0.30) CrimsonRedline else AmberWarning,
                                        modifier = Modifier.weight(1f),
                                    )
                                    BatteryMetricTile(
                                        label = "RPM",
                                        value = obd?.engineRpm?.toString() ?: "--",
                                        accent = PureWhite,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (obd != null && obd.bmsProbeSummary.isNotBlank()) {
                                    Text(
                                        text = obd.bmsProbeSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SteelSilver,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Battery Rating Config
        item {
            Surface(
                onClick = { showConfig = !showConfig },
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("battery_config_toggle"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "BATTERY SPEC · ${state.config.chemistry.displayName} · ${state.config.ratedValue} ${state.config.standard.label}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(if (showConfig) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, "Toggle battery specs", tint = SteelSilver)
                    }

                    AnimatedVisibility(visible = showConfig) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Chemistry", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                BatteryChemistry.entries.forEach { chem ->
                                    FilterChip(
                                        selected = state.config.chemistry == chem,
                                        onClick = { onUpdateConfig(state.config.copy(chemistry = chem)) },
                                        label = { Text(chem.displayName, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                            selectedLabelColor = TelemetryEmerald,
                                            containerColor = ElevatedPanel,
                                            labelColor = SteelSilver,
                                        ),
                                    )
                                }
                            }
                            Text("Rating Standard", style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                BatteryRatingStandard.entries.forEach { std ->
                                    FilterChip(
                                        selected = state.config.standard == std,
                                        onClick = { onUpdateConfig(state.config.copy(standard = std)) },
                                        label = { Text(std.label, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = OfficialCyan,
                                            containerColor = ElevatedPanel,
                                            labelColor = SteelSilver,
                                        ),
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = state.config.ratedValue.toString(),
                                    onValueChange = { raw ->
                                        raw.filter { it.isDigit() }.toIntOrNull()?.let { v ->
                                            onUpdateConfig(state.config.copy(ratedValue = v.coerceIn(50, 3000)))
                                        }
                                    },
                                    label = { Text("Rated (${state.config.standard.label})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("battery_rated_cca_input"),
                                )
                                OutlinedTextField(
                                    value = state.config.ambientTempC.toInt().toString(),
                                    onValueChange = { raw ->
                                        raw.toDoubleOrNull()?.let { t ->
                                            onUpdateConfig(state.config.copy(ambientTempC = t.coerceIn(-30.0, 65.0)))
                                        }
                                    },
                                    label = { Text("Temp (°C)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("battery_temp_input"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Diagnostic Test Action Suite
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "PROFESSIONAL DIAGNOSTIC TESTS",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                        color = TelemetryEmerald,
                    )
                    if (state.isRunningTest) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = state.activeTestProgress ?: "Running diagnostic test…",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = OfficialCyan,
                            )
                            LinearProgressIndicator(
                                color = TelemetryEmerald,
                                trackColor = HairlineDivider,
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                    Button(
                        onClick = onRunFullSuite,
                        enabled = isActive && !state.isRunningTest,
                        colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("battery_run_full_suite_button"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run Full Auto Suite (Health → Crank → Charge)", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onRunHealthTest,
                            enabled = isActive && !state.isRunningTest,
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("battery_run_health_button"),
                        ) {
                            Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Health", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = onRunCrankingTest,
                            enabled = isActive && !state.isRunningTest,
                            colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("battery_run_cranking_button"),
                        ) {
                            Icon(Icons.Filled.ElectricBolt, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cranking", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = onRunChargingTest,
                            enabled = isActive && !state.isRunningTest,
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("battery_run_charging_button"),
                        ) {
                            Icon(Icons.Filled.BatteryChargingFull, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Charging", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Health Test Verdict Card
        state.healthResult?.let { h ->
            item {
                val color = verdictColor(h.verdict)
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth().testTag("battery_health_result_card"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("BATTERY HEALTH", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = SteelSilver)
                            StatusPill(h.verdict.label, color, dot = true)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BatteryMetricTile("SOH", "${h.sohPct.toInt()}%", color, Modifier.weight(1f))
                            BatteryMetricTile("SOC", "${h.socPct.toInt()}%", OfficialCyan, Modifier.weight(1f))
                            BatteryMetricTile("MEAS CCA", "${h.measuredCca}", PureWhite, Modifier.weight(1f))
                            BatteryMetricTile("INT RES", "${"%.1f".format(Locale.US, h.internalResistanceMohm)} mΩ", AmberWarning, Modifier.weight(1f))
                        }
                        Text(h.recommendation, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                        val delta = remember(h, previousTest) {
                            BatteryTestAnalyzer.compareWithPrevious(h, previousTest)
                        }
                        if (delta != null) {
                            val dSohColor = if (delta.deltaSohPct >= -1.0) TelemetryEmerald else AmberWarning
                            val dRColor = if (delta.deltaResistanceMohm <= 0.3) TelemetryEmerald else CrimsonRedline
                            val dateFmt = remember { SimpleDateFormat("MMM d", Locale.US) }
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                                modifier = Modifier.fillMaxWidth().testTag("battery_delta_strip"),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "vs ${dateFmt.format(Date(delta.previousDateMs))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GunmetalMuted,
                                    )
                                    Text(
                                        "ΔSOH ${"%+.0f".format(Locale.US, delta.deltaSohPct)}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        color = dSohColor,
                                    )
                                    Text(
                                        "ΔR ${"%+.2f".format(Locale.US, delta.deltaResistanceMohm)} mΩ",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        color = dRColor,
                                    )
                                    Text(
                                        "ΔV ${"%+.2f".format(Locale.US, delta.deltaVoltageV)} V",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                        color = OfficialCyan,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cranking Result Card
        state.crankingResult?.let { c ->
            item {
                val accent = if (c.isHealthy) TelemetryEmerald else CrimsonRedline
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().testTag("battery_cranking_result_card"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("CRANKING / STARTER TEST", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = SteelSilver)
                            StatusPill(c.verdictLabel, accent, dot = false)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BatteryMetricTile("MIN VOLT", "${"%.2f".format(Locale.US, c.minVoltageV)} V", accent, Modifier.weight(1f))
                            BatteryMetricTile("SAG DROP", "${"%.2f".format(Locale.US, c.sagDropV)} V", AmberWarning, Modifier.weight(1f))
                            BatteryMetricTile("TIME", "${c.durationMs} ms", OfficialCyan, Modifier.weight(1f))
                        }
                        if (c.peakCrankAmpsA != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BatteryMetricTile("PEAK A (${c.ampBasisBadge})", "${"%.0f".format(Locale.US, c.peakCrankAmpsA)} A", AmberWarning, Modifier.weight(1f))
                                BatteryMetricTile("AVG A", c.avgCrankAmpsA?.let { "${"%.0f".format(Locale.US, it)} A" } ?: "--", PureWhite, Modifier.weight(1f))
                                BatteryMetricTile("USED mAh", c.crankMahUsed?.let { "${"%.1f".format(Locale.US, it)}" } ?: "--", OfficialCyan, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Charging Result Card
        state.chargingResult?.let { ch ->
            item {
                val accent = if (ch.isHealthy) TelemetryEmerald else CrimsonRedline
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().testTag("battery_charging_result_card"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("CHARGING & ALTERNATOR RIPPLE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = SteelSilver)
                            StatusPill(ch.verdictLabel, accent, dot = false)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BatteryMetricTile("IDLE", "${"%.2f".format(Locale.US, ch.idleVoltageV)} V", OfficialCyan, Modifier.weight(1f))
                            BatteryMetricTile("LOADED", "${"%.2f".format(Locale.US, ch.loadedVoltageV)} V", accent, Modifier.weight(1f))
                            BatteryMetricTile("RIPPLE", "${ch.rippleMv.toInt()} mV", if (ch.rippleMv > 450) CrimsonRedline else TelemetryEmerald, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Save Test Record Card
        if (state.healthResult != null || state.crankingResult != null || state.chargingResult != null) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = onNoteChange,
                            label = { Text("Technician note (optional, e.g. cold morning check)") },
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("battery_note_input"),
                        )
                        Button(
                            onClick = onSaveResult,
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("battery_save_report_button"),
                        ) {
                            Icon(Icons.Filled.Save, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Professional Report to Database", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HistoryTab(
    tests: List<SavedBatteryTest>,
    filter: BatteryHistoryFilter,
    onFilterChange: (BatteryHistoryFilter) -> Unit,
    onDelete: (Long) -> Unit,
    onShare: (SavedBatteryTest) -> Unit,
    onExportAll: (Boolean) -> Unit,
) {
    val fmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US) }
    val filtered = remember(tests, filter) {
        when (filter) {
            BatteryHistoryFilter.ALL -> tests
            BatteryHistoryFilter.HARDWARE -> tests.filterNot { it.isSimulated }
            BatteryHistoryFilter.SIMULATED -> tests.filter { it.isSimulated }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "DEGRADATION TREND",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = TelemetryEmerald,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { onExportAll(false) },
                                enabled = filtered.isNotEmpty(),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.height(48.dp).testTag("battery_export_csv_button"),
                            ) {
                                Icon(Icons.Filled.FileDownload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("CSV")
                            }
                            OutlinedButton(
                                onClick = { onExportAll(true) },
                                enabled = filtered.isNotEmpty(),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.height(48.dp).testTag("battery_export_json_button"),
                            ) {
                                Text("JSON")
                            }
                        }
                    }
                    BatterySohTrendChart(tests = filtered)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BatteryHistoryFilter.entries.forEach { f ->
                            FilterChip(
                                selected = filter == f,
                                onClick = { onFilterChange(f) },
                                label = { Text(f.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.History,
                    title = "No Saved Battery Tests",
                    description = "Run a Health, Cranking, or Charging test using a KONNWEI/open-hardware tester, OBD Feed, or Demo mode and save the report here.",
                    accent = OfficialCyan,
                )
            }
        } else {
            items(filtered, key = { it.id }) { test ->
                SavedBatteryTestCard(
                    test = test,
                    formattedDate = fmt.format(Date(test.timestampMs)),
                    onShare = { onShare(test) },
                    onDelete = { onDelete(test.id) },
                )
            }
        }
    }
}

@Composable
private fun SavedBatteryTestCard(
    test: SavedBatteryTest,
    formattedDate: String,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember(test.id) { mutableStateOf(false) }
    val vColor = verdictColor(test.overallVerdict)
    Surface(
        onClick = { expanded = !expanded },
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (expanded) vColor.copy(alpha = 0.65f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth().testTag("battery_history_card_${test.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(formattedDate, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(
                        "${test.vehicleLabel.ifBlank { "Vehicle" }} · ${test.hardwareName}${if (test.isSimulated) " [SIM]" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(test.overallVerdict.label, vColor, dot = false)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BatteryMetricTile("VOLT", "${"%.2f".format(Locale.US, test.restingVoltageV)} V", OfficialCyan, Modifier.weight(1f))
                BatteryMetricTile("SOH", "${test.sohPct.toInt()}%", vColor, Modifier.weight(1f))
                BatteryMetricTile("CCA", "${test.measuredCca}", PureWhite, Modifier.weight(1f))
                BatteryMetricTile("mΩ", "${"%.1f".format(Locale.US, test.internalResistanceMohm)}", AmberWarning, Modifier.weight(1f))
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (test.crankingMinV != null) {
                        Text(
                            "Cranking: min ${"%.2f".format(Locale.US, test.crankingMinV)} V · ${test.crankingDurationMs ?: 0} ms · ${test.crankingVerdict}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                    }
                    if (test.chargingLoadedV != null || test.chargingIdleV != null) {
                        Text(
                            "Charging: idle ${"%.2f".format(Locale.US, test.chargingIdleV ?: 0.0)} V · loaded ${"%.2f".format(Locale.US, test.chargingLoadedV ?: 0.0)} V · ripple ${test.rippleMv?.toInt() ?: 0} mV",
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                    }
                    if (test.waveform.size >= 2) {
                        BatteryVoltageWaveformChart(samples = test.waveform, accentColor = vColor)
                    }
                    if (test.notes.isNotBlank()) {
                        Text("Notes: ${test.notes}", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onShare,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Filled.Share, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Certificate", color = OfficialCyan)
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.testTag("battery_delete_${test.id}")) {
                            Icon(Icons.Filled.Delete, "Delete battery test", tint = CrimsonRedline)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenHardwareSpecTab(
    state: BatteryTesterUiState,
    rawCmd: String,
    onRawCmdChange: (String) -> Unit,
    onSendRaw: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.DeveloperBoard, null, tint = TelemetryEmerald)
                        Text("SUPPORTED HARDWARE & BLE UUIDS", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    }
                    SpecRow("KONNWEI BK100/BK200/KW650", "BLE Service 0xFFF0 (FFF1/FFF2 notify/write)")
                    SpecRow("BM2 / BM6 / Ancel BM200", "BLE Service 0xFFF0 (binary mV / 0.01V)")
                    SpecRow("ESP32 / nRF52 Open HW", "Nordic UART 6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
                    SpecRow("HM-10 / JDY / Arduino", "BLE Serial 0xFFE0 / 0xFFE1")
                    SpecRow("BLE Battery Service", "Standard 0x180F / 0x2A19 (%)")
                    SpecRow("OBD-II Fallback", "Reads live ATRV / PID 0x42 via ELM327")
                }
            }
        }

        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("OPEN-HARDWARE STREAM FORMATS", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                    Text("Send any of these UTF-8 lines over BLE UART every 100–500 ms (ESP32 + INA219/INA226 + DS18B20):", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    CodeBlock("""{"v":12.64,"i":-0.18,"t":24.5,"r":4.1,"cca":635}""")
                    CodeBlock("""V=12.64,I=-0.18,R=4.1,T=24.5,CCA=635""")
                    CodeBlock("""12.64V""")
                }
            }
        }

        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("RAW BLE CONSOLE", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = rawCmd,
                            onValueChange = onRawCmdChange,
                            placeholder = { Text("e.g. READ or 0xAA 0x01 0x00", color = GunmetalMuted) },
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f).testTag("battery_raw_cmd_input"),
                        )
                        IconButton(
                            onClick = onSendRaw,
                            enabled = state.connectionStatus == BatteryConnectionStatus.CONNECTED,
                            modifier = Modifier.testTag("battery_send_raw_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send raw BLE command",
                                tint = if (state.connectionStatus == BatteryConnectionStatus.CONNECTED) OfficialCyan else GunmetalMuted,
                            )
                        }
                    }
                    Surface(
                        color = ObsidianBlack,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (state.rawLogLines.isEmpty()) {
                                Text("No raw hardware frames yet.", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = GunmetalMuted)
                            } else {
                                state.rawLogLines.takeLast(14).forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = when {
                                            line.startsWith("RX:") -> TelemetryEmerald
                                            line.startsWith("TX:") -> OfficialCyan
                                            line.startsWith("ERR:") -> CrimsonRedline
                                            else -> SteelSilver
                                        },
                                        maxLines = 2,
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
}

@Composable
private fun BatteryMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.4.sp),
                color = GunmetalMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, modifier = Modifier.weight(0.46f))
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald, modifier = Modifier.weight(0.54f))
    }
}

@Composable
private fun CodeBlock(text: String) {
    Surface(
        color = ObsidianBlack,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = TelemetryEmerald,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

private fun verdictColor(verdict: BatteryOverallVerdict): Color = when (verdict) {
    BatteryOverallVerdict.GOOD -> TelemetryEmerald
    BatteryOverallVerdict.GOOD_RECHARGE -> OfficialCyan
    BatteryOverallVerdict.CHARGE_RETEST -> AmberWarning
    BatteryOverallVerdict.REPLACE, BatteryOverallVerdict.BAD_CELL -> CrimsonRedline
    BatteryOverallVerdict.PENDING -> GunmetalMuted
}
