package com.example.openobd.ui.tpms

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.tpms.DiscoveredTpmsDevice
import com.example.openobd.domain.tpms.DrivetrainLayout
import com.example.openobd.domain.tpms.TireLoadCalculationBreakdown
import com.example.openobd.domain.tpms.TireLoadConfig
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TirePressureCalculator
import com.example.openobd.domain.tpms.TpmsConnectionStatus
import com.example.openobd.domain.tpms.TpmsFuelType
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.TpmsUiState
import com.example.openobd.domain.tpms.WheelActionSeverity
import com.example.openobd.domain.tpms.WheelRecommendation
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
import java.util.Locale

@Composable
fun TpmsAndPressureScreen(
    state: TpmsUiState,
    unitSystem: UnitSystem,
    isObdConnected: Boolean,
    vehicleTitle: String,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onConnectReceiver: (DiscoveredTpmsDevice) -> Unit,
    onProbeObdTpms: () -> Unit,
    onStartSimulation: () -> Unit,
    onDisconnect: () -> Unit,
    onUpdateLoadConfig: (TireLoadConfig) -> Unit,
    onSwapWheels: (TirePosition, TirePosition) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val breakdown = remember(state.loadConfig) { TirePressureCalculator.calculate(state.loadConfig) }
    val wheelRecs = remember(state.readings, breakdown) {
        TirePressureCalculator.evaluateWheels(state.readings, breakdown)
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) onStartBleScan()
    }
    val requestScan = {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        btPermissionLauncher.launch(perms)
    }

    val isActive = state.connectionStatus == TpmsConnectionStatus.CONNECTED_BLE ||
        state.connectionStatus == TpmsConnectionStatus.CONNECTED_OBD ||
        state.connectionStatus == TpmsConnectionStatus.SIMULATING

    val statusColor = when (state.connectionStatus) {
        TpmsConnectionStatus.CONNECTED_BLE -> TelemetryEmerald
        TpmsConnectionStatus.CONNECTED_OBD -> OfficialCyan
        TpmsConnectionStatus.SIMULATING -> AmberWarning
        TpmsConnectionStatus.SCANNING, TpmsConnectionStatus.CONNECTING -> OfficialCyan
        TpmsConnectionStatus.ERROR -> CrimsonRedline
        TpmsConnectionStatus.DISCONNECTED -> GunmetalMuted
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("tpms_screen"),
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
                modifier = Modifier.testTag("tpms_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TPMS & TIRE PRESSURE",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$vehicleTitle · Load-Based Inflation Calculator",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(
                label = when (state.connectionStatus) {
                    TpmsConnectionStatus.CONNECTED_BLE -> "LIVE BLE"
                    TpmsConnectionStatus.CONNECTED_OBD -> "OBD TPMS"
                    TpmsConnectionStatus.SIMULATING -> "SIMULATION"
                    TpmsConnectionStatus.SCANNING -> "SCANNING"
                    TpmsConnectionStatus.CONNECTING -> "LINKING"
                    TpmsConnectionStatus.ERROR -> "ERROR"
                    TpmsConnectionStatus.DISCONNECTED -> "OFFLINE"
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
                text = { Text("Live TPMS") },
                modifier = Modifier.testTag("tpms_tab_live"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Weight & Calc") },
                modifier = Modifier.testTag("tpms_tab_calc"),
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Sensors & Spec") },
                modifier = Modifier.testTag("tpms_tab_sensors"),
            )
        }

        when (selectedTab) {
            0 -> LiveTpmsTab(
                state = state,
                breakdown = breakdown,
                wheelRecs = wheelRecs,
                unitSystem = unitSystem,
                isActive = isActive,
                isObdConnected = isObdConnected,
                onStartScan = requestScan,
                onStopScan = onStopBleScan,
                onConnectReceiver = onConnectReceiver,
                onProbeObd = onProbeObdTpms,
                onStartSim = onStartSimulation,
                onDisconnect = onDisconnect,
                onOpenCalcTab = { selectedTab = 1 },
            )
            1 -> WeightAndCalcTab(
                config = state.loadConfig,
                breakdown = breakdown,
                unitSystem = unitSystem,
                onUpdateConfig = onUpdateLoadConfig,
            )
            2 -> SensorsAndSpecTab(
                state = state,
                onSwapWheels = onSwapWheels,
                onProbeObd = onProbeObdTpms,
                isObdConnected = isObdConnected,
            )
        }
    }
}

@Composable
private fun LiveTpmsTab(
    state: TpmsUiState,
    breakdown: TireLoadCalculationBreakdown,
    wheelRecs: List<WheelRecommendation>,
    unitSystem: UnitSystem,
    isActive: Boolean,
    isObdConnected: Boolean,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectReceiver: (DiscoveredTpmsDevice) -> Unit,
    onProbeObd: () -> Unit,
    onStartSim: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenCalcTab: () -> Unit,
) {
    val recByPos = remember(wheelRecs) { wheelRecs.associateBy { it.position } }
    val alerts = remember(wheelRecs) {
        wheelRecs.filter { it.severity == WheelActionSeverity.CRITICAL || it.severity == WheelActionSeverity.WARNING && it.actualPsi != null }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.connectionStatus == TpmsConnectionStatus.SIMULATING) {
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
                            "SAFETY SIMULATION MODE — synthetic 4-wheel TPMS telemetry for preview without valve sensors.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AmberWarning,
                        )
                    }
                }
            }
        }

        // Source controls
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "TPMS SOURCE",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                            color = OfficialCyan,
                        )
                        if (isActive) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.7f)),
                                modifier = Modifier.height(48.dp).testTag("tpms_disconnect_button"),
                            ) {
                                Icon(Icons.Filled.Stop, null, tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Disconnect", color = CrimsonRedline, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = if (state.isScanning) onStopScan else onStartScan,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isScanning) CrimsonRedline else OfficialCyan,
                                contentColor = ObsidianBlack,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("tpms_scan_ble_button"),
                        ) {
                            Icon(if (state.isScanning) Icons.Filled.Stop else Icons.Filled.BluetoothSearching, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (state.isScanning) "Stop" else "Scan BLE", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onProbeObd,
                            enabled = isObdConnected && !state.isProbingObd,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isObdConnected) TelemetryEmerald.copy(alpha = 0.7f) else HairlineDivider),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("tpms_probe_obd_button"),
                        ) {
                            Icon(Icons.Filled.DirectionsCar, null, tint = if (isObdConnected) TelemetryEmerald else GunmetalMuted, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (state.isProbingObd) "Probing…" else "OBD Check", color = if (isObdConnected) TelemetryEmerald else GunmetalMuted, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onStartSim,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.weight(0.85f).height(48.dp).testTag("tpms_demo_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Demo", color = AmberWarning, maxLines = 1)
                        }
                    }

                    state.statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    }
                    if (state.isScanning || state.isProbingObd) {
                        LinearProgressIndicator(
                            color = OfficialCyan,
                            trackColor = HairlineDivider,
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        )
                    }
                    if (state.discoveredDevices.isNotEmpty() && !isActive) {
                        state.discoveredDevices.take(6).forEach { dev ->
                            Surface(
                                onClick = { onConnectReceiver(dev) },
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (dev.isAdvertisementSensor) TelemetryEmerald.copy(alpha = 0.6f) else HairlineDivider),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${if (dev.isAdvertisementSensor) "BLE-ADV" else "GATT"} · ${dev.address}${dev.rssi?.let { " · $it dBm" }.orEmpty()}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = GunmetalMuted,
                                        )
                                    }
                                    StatusPill(if (dev.isAdvertisementSensor) "LIVE" else "LINK", OfficialCyan, dot = false)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Target pressure summary strip
        item {
            Surface(
                onClick = onOpenCalcTab,
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("tpms_target_summary_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "RECOMMENDED TARGET (${if (state.loadConfig.tiresAreWarm) "WARM" else "COLD"})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = OfficialCyan,
                        )
                        Text(
                            "F ${formatPressure(breakdown.recommendedFrontPsi, unitSystem)}  ·  R ${formatPressure(breakdown.recommendedRearPsi, unitSystem)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            "${"%.0f".format(Locale.US, breakdown.totalVehicleMassKg)} kg total · ${state.loadConfig.passengerCount} pax · ${state.loadConfig.fuelFillPct}% fuel · ${state.loadConfig.cargoKg.toInt()} kg cargo",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                    Icon(Icons.Filled.Calculate, "Edit weight & pressure calculator", tint = OfficialCyan)
                }
            }
        }

        // Active Alerts Strip
        if (alerts.isNotEmpty() || breakdown.isFrontOverloaded || breakdown.isRearOverloaded) {
            item {
                Surface(
                    color = CrimsonRedline.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        alerts.forEach { a ->
                            Text("• ${a.position.fullLabel}: ${a.actionLabel}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = CrimsonRedline)
                        }
                        if (breakdown.isFrontOverloaded || breakdown.isRearOverloaded) {
                            Text(
                                "• Load exceeds Tire Load Index ${state.loadConfig.tireLoadIndex} (${breakdown.maxTireLoadKg} kg max per tire)! Reduce cargo or verify tire rating.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = CrimsonRedline,
                            )
                        }
                    }
                }
            }
        }

        // 4-Corner Vehicle Chassis Layout
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("tpms_chassis_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "4-CORNER LIVE TIRE MONITOR",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                        color = PureWhite,
                    )
                    // Front Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        recByPos[TirePosition.FL]?.let { rec ->
                            WheelCard(
                                rec = rec,
                                reading = state.readings[TirePosition.FL],
                                unitSystem = unitSystem,
                                modifier = Modifier.weight(1f),
                            )
                        } ?: Spacer(modifier = Modifier.weight(1f))
                        ChassisTopDownGlyph(
                            recByPos = recByPos,
                            modifier = Modifier.width(74.dp).height(132.dp),
                        )
                        recByPos[TirePosition.FR]?.let { rec ->
                            WheelCard(
                                rec = rec,
                                reading = state.readings[TirePosition.FR],
                                unitSystem = unitSystem,
                                modifier = Modifier.weight(1f),
                            )
                        } ?: Spacer(modifier = Modifier.weight(1f))
                    }
                    // Rear Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        recByPos[TirePosition.RL]?.let { rec ->
                            WheelCard(
                                rec = rec,
                                reading = state.readings[TirePosition.RL],
                                unitSystem = unitSystem,
                                modifier = Modifier.weight(1f),
                            )
                        } ?: Spacer(modifier = Modifier.weight(1f))
                        Column(
                            modifier = Modifier.width(74.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("FRONT ↑", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            Text("REAR ↓", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        recByPos[TirePosition.RR]?.let { rec ->
                            WheelCard(
                                rec = rec,
                                reading = state.readings[TirePosition.RR],
                                unitSystem = unitSystem,
                                modifier = Modifier.weight(1f),
                            )
                        } ?: Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // OBD TPMS Probe Result summary
        state.obdProbeResult?.let { probe ->
            item {
                val accent = if (probe.ecuResponded) TelemetryEmerald else AmberWarning
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("OBD-II TPMS ECU CHECK", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accent)
                            StatusPill(if (probe.ecuResponded) "FOUND" else "NOT FOUND", accent, dot = false)
                        }
                        Text(probe.summary, style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun WheelCard(
    rec: WheelRecommendation,
    reading: TpmsSensorReading?,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val accent = when (rec.severity) {
        WheelActionSeverity.OK -> TelemetryEmerald
        WheelActionSeverity.ADJUST -> AmberWarning
        WheelActionSeverity.WARNING -> AmberWarning
        WheelActionSeverity.CRITICAL -> CrimsonRedline
    }
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (reading != null) accent.copy(alpha = 0.7f) else HairlineDivider),
        modifier = modifier.testTag("tpms_wheel_${rec.position.shortLabel}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(rec.position.shortLabel, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                Text(
                    if (reading != null) "${reading.temperatureC.toInt()}°C" else "--",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (rec.tempWarning) CrimsonRedline else GunmetalMuted,
                )
            }
            Text(
                text = reading?.let { formatPressure(it.pressurePsi, unitSystem) } ?: "--.-",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                color = if (reading != null) accent else GunmetalMuted,
                maxLines = 1,
            )
            Text(
                text = "Target ${formatPressure(rec.targetPsi, unitSystem)}",
                style = MaterialTheme.typography.labelSmall,
                color = SteelSilver,
            )
            Text(
                text = rec.actionLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            reading?.batteryPct?.let { batt ->
                Text(
                    text = "Batt $batt%${if (rec.lowBatteryWarning) " LOW" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (rec.lowBatteryWarning) CrimsonRedline else GunmetalMuted,
                )
            }
        }
    }
}

@Composable
private fun ChassisTopDownGlyph(
    recByPos: Map<TirePosition, WheelRecommendation>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        fun wheelColor(pos: TirePosition): Color = when (recByPos[pos]?.severity) {
            WheelActionSeverity.OK -> TelemetryEmerald
            WheelActionSeverity.ADJUST, WheelActionSeverity.WARNING -> AmberWarning
            WheelActionSeverity.CRITICAL -> CrimsonRedline
            null -> GunmetalMuted
        }
        // Car body
        drawRoundRect(
            color = ElevatedPanel,
            topLeft = Offset(w * 0.18f, h * 0.06f),
            size = Size(w * 0.64f, h * 0.88f),
            cornerRadius = CornerRadius(20f, 20f),
        )
        drawRoundRect(
            color = OfficialCyan.copy(alpha = 0.5f),
            topLeft = Offset(w * 0.18f, h * 0.06f),
            size = Size(w * 0.64f, h * 0.88f),
            cornerRadius = CornerRadius(20f, 20f),
            style = Stroke(width = 2.5f),
        )
        // Windshield
        drawRoundRect(
            color = OfficialCyan.copy(alpha = 0.18f),
            topLeft = Offset(w * 0.27f, h * 0.23f),
            size = Size(w * 0.46f, h * 0.16f),
            cornerRadius = CornerRadius(8f, 8f),
        )
        // 4 tires
        val tw = w * 0.16f
        val th = h * 0.21f
        drawRoundRect(wheelColor(TirePosition.FL), Offset(0f, h * 0.14f), Size(tw, th), CornerRadius(6f, 6f))
        drawRoundRect(wheelColor(TirePosition.FR), Offset(w - tw, h * 0.14f), Size(tw, th), CornerRadius(6f, 6f))
        drawRoundRect(wheelColor(TirePosition.RL), Offset(0f, h * 0.65f), Size(tw, th), CornerRadius(6f, 6f))
        drawRoundRect(wheelColor(TirePosition.RR), Offset(w - tw, h * 0.65f), Size(tw, th), CornerRadius(6f, 6f))
    }
}

@Composable
private fun WeightAndCalcTab(
    config: TireLoadConfig,
    breakdown: TireLoadCalculationBreakdown,
    unitSystem: UnitSystem,
    onUpdateConfig: (TireLoadConfig) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("tpms_calc_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Recommended Pressure Hero Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().testTag("tpms_calc_hero_card"),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "RECOMMENDED TIRE PRESSURE (${if (config.tiresAreWarm) "WARM" else "COLD"})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                        color = TelemetryEmerald,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("FRONT AXLE", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                Text(
                                    formatPressure(breakdown.recommendedFrontPsi, unitSystem),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                    color = if (breakdown.isFrontOverloaded) CrimsonRedline else TelemetryEmerald,
                                )
                                Text(
                                    "${"%.0f".format(Locale.US, breakdown.perWheelFrontKg)} kg/tire",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelSilver,
                                )
                            }
                        }
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("REAR AXLE", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                Text(
                                    formatPressure(breakdown.recommendedRearPsi, unitSystem),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                    color = if (breakdown.isRearOverloaded) CrimsonRedline else OfficialCyan,
                                )
                                Text(
                                    "${"%.0f".format(Locale.US, breakdown.perWheelRearKg)} kg/tire",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelSilver,
                                )
                            }
                        }
                    }
                    Text(
                        "Total Loaded Mass: ${"%.0f".format(Locale.US, breakdown.totalVehicleMassKg)} kg  ·  Fuel ${"%.0f".format(Locale.US, breakdown.fuelMassKg)} kg  ·  Passengers ${"%.0f".format(Locale.US, breakdown.passengerMassKg)} kg  ·  Cargo/Roof ${"%.0f".format(Locale.US, breakdown.cargoAndRoofMassKg)} kg",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                }
            }
        }

        // Vehicle & Placard Spec
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("VEHICLE & PLACARD BASELINE", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.curbWeightKg.toInt().toString(),
                            onValueChange = { raw ->
                                raw.filter { it.isDigit() }.toDoubleOrNull()?.let {
                                    onUpdateConfig(config.copy(curbWeightKg = it.coerceIn(600.0, 4500.0)))
                                }
                            },
                            label = { Text("Curb (kg)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f).testTag("tpms_curb_weight_input"),
                        )
                        OutlinedTextField(
                            value = config.placardFrontPsi.toInt().toString(),
                            onValueChange = { raw ->
                                raw.filter { it.isDigit() || it == '.' }.toDoubleOrNull()?.let {
                                    onUpdateConfig(config.copy(placardFrontPsi = it.coerceIn(20.0, 80.0)))
                                }
                            },
                            label = { Text("Placard F (PSI)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = config.placardRearPsi.toInt().toString(),
                            onValueChange = { raw ->
                                raw.filter { it.isDigit() || it == '.' }.toDoubleOrNull()?.let {
                                    onUpdateConfig(config.copy(placardRearPsi = it.coerceIn(20.0, 80.0)))
                                }
                            },
                            label = { Text("Placard R (PSI)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DrivetrainLayout.entries.forEach { drv ->
                            FilterChip(
                                selected = config.drivetrain == drv,
                                onClick = { onUpdateConfig(config.copy(drivetrain = drv)) },
                                label = { Text(drv.label, maxLines = 1) },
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
                            value = config.tireLoadIndex.toString(),
                            onValueChange = { raw ->
                                raw.filter { it.isDigit() }.toIntOrNull()?.let {
                                    onUpdateConfig(config.copy(tireLoadIndex = it.coerceIn(82, 120)))
                                }
                            },
                            label = { Text("Load Index (82–120)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = config.maxSidewallColdPsi.toInt().toString(),
                            onValueChange = { raw ->
                                raw.filter { it.isDigit() }.toDoubleOrNull()?.let {
                                    onUpdateConfig(config.copy(maxSidewallColdPsi = it.coerceIn(32.0, 80.0)))
                                }
                            },
                            label = { Text("Max Cold (PSI)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Fuel, Passengers, Cargo & Temperature
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("FUEL, PASSENGERS & CARGO LOAD", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TpmsFuelType.entries.forEach { ft ->
                            FilterChip(
                                selected = config.fuelType == ft,
                                onClick = { onUpdateConfig(config.copy(fuelType = ft)) },
                                label = { Text(ft.name, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                    selectedLabelColor = TelemetryEmerald,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }

                    if (config.fuelType != TpmsFuelType.EV) {
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Fuel Level (${config.fuelFillPct}% of ${config.fuelTankLiters.toInt()}L)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                Text("${"%.1f".format(Locale.US, breakdown.fuelMassKg)} kg", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = AmberWarning)
                            }
                            Slider(
                                value = config.fuelFillPct.toFloat(),
                                onValueChange = { onUpdateConfig(config.copy(fuelFillPct = it.toInt())) },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(thumbColor = AmberWarning, activeTrackColor = AmberWarning),
                            )
                        }
                    }

                    // Passenger Stepper
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Passengers", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = PureWhite)
                            Text("${config.avgPassengerKg.toInt()} kg avg · ${"%.0f".format(Locale.US, breakdown.passengerMassKg)} kg total", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onUpdateConfig(config.copy(passengerCount = (config.passengerCount - 1).coerceAtLeast(0))) },
                                modifier = Modifier.testTag("tpms_pax_minus"),
                            ) {
                                Icon(Icons.Filled.Remove, "Remove passenger", tint = PureWhite)
                            }
                            Text(
                                config.passengerCount.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                color = OfficialCyan,
                            )
                            IconButton(
                                onClick = { onUpdateConfig(config.copy(passengerCount = (config.passengerCount + 1).coerceAtMost(8))) },
                                modifier = Modifier.testTag("tpms_pax_plus"),
                            ) {
                                Icon(Icons.Filled.Add, "Add passenger", tint = PureWhite)
                            }
                        }
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Trunk / Cargo Load", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            Text("${config.cargoKg.toInt()} kg", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = OfficialCyan)
                        }
                        Slider(
                            value = config.cargoKg.toFloat(),
                            onValueChange = { onUpdateConfig(config.copy(cargoKg = it.toInt().toDouble())) },
                            valueRange = 0f..500f,
                            colors = SliderDefaults.colors(thumbColor = OfficialCyan, activeTrackColor = OfficialCyan),
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Roof Rack / Box Load", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            Text("${config.roofLoadKg.toInt()} kg", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                        }
                        Slider(
                            value = config.roofLoadKg.toFloat(),
                            onValueChange = { onUpdateConfig(config.copy(roofLoadKg = it.toInt().toDouble())) },
                            valueRange = 0f..150f,
                            colors = SliderDefaults.colors(thumbColor = SteelSilver, activeTrackColor = SteelSilver),
                        )
                    }

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ambient Temperature", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            Text("${config.ambientTempC.toInt()}°C", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
                        }
                        Slider(
                            value = config.ambientTempC.toFloat(),
                            onValueChange = { onUpdateConfig(config.copy(ambientTempC = it.toInt().toDouble())) },
                            valueRange = -20f..50f,
                            colors = SliderDefaults.colors(thumbColor = TelemetryEmerald, activeTrackColor = TelemetryEmerald),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tires driven recently (Warm)?", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                            Text("Adds +3.5 PSI warm allowance so hot tires aren't under-filled", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = config.tiresAreWarm,
                            onCheckedChange = { onUpdateConfig(config.copy(tiresAreWarm = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = AmberWarning),
                            modifier = Modifier.testTag("tpms_warm_switch"),
                        )
                    }
                }
            }
        }

        // Step-by-Step Transparent Calculation Breakdown
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("tpms_formula_breakdown_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "TRA / ETRTO CALCULATION BREAKDOWN",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                        color = OfficialCyan,
                    )
                    breakdown.calculationSteps.forEach { step ->
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (step.startsWith("⚠")) AmberWarning else SteelSilver,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SensorsAndSpecTab(
    state: TpmsUiState,
    onSwapWheels: (TirePosition, TirePosition) -> Unit,
    onProbeObd: () -> Unit,
    isObdConnected: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Tire Rotation / Position Swap
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.SwapHoriz, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Text("TIRE ROTATION / SENSOR SWAP", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                onSwapWheels(TirePosition.FL, TirePosition.RL)
                                onSwapWheels(TirePosition.FR, TirePosition.RR)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("tpms_rotate_fb_button"),
                        ) { Text("Swap F ↔ R", maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                onSwapWheels(TirePosition.FL, TirePosition.FR)
                                onSwapWheels(TirePosition.RL, TirePosition.RR)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("tpms_rotate_lr_button"),
                        ) { Text("Swap L ↔ R", maxLines = 1) }
                    }
                    Button(
                        onClick = onProbeObd,
                        enabled = isObdConnected && !state.isProbingObd,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tpms_probe_obd_spec_button"),
                    ) {
                        Icon(Icons.Filled.Sensors, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-Probe Vehicle ECU for Factory TPMS", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Protocol Spec
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SUPPORTED OPEN-HARDWARE & BLE FORMATS", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                    Text("• BLE Valve Sensors: 18-byte BR/0x00AC/Jansite manufacturer advertisement packets", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    Text("• ESP32-TPMS JSON: {\"pos\":\"FL\",\"psi\":33.4,\"t\":26.0,\"bat\":92}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
                    Text("• CSV Stream: FL,33.4,26.0,92  (or kPa if > 110)", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                    Text("• OBD-II Probe: Scans UDS headers 7E0 / 726 / 750 / 7C0 / 730 for factory TPMS DIDs.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                }
            }
        }

        // Raw RX Packet Log
        if (state.rawLogLines.isNotEmpty()) {
            item {
                Text("RAW TPMS PACKET LOG", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = GunmetalMuted)
            }
            items(state.rawLogLines.takeLast(20).reversed()) { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = SteelSilver,
                )
            }
        }
    }
}

private fun formatPressure(psi: Double, unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "${"%.1f".format(Locale.US, psi)} PSI"
    UnitSystem.METRIC -> "${"%.2f".format(Locale.US, TirePressureCalculator.psiToBar(psi))} bar"
}
