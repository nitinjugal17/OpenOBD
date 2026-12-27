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
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terminal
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.tpms.DiscoveredTpmsDevice
import com.example.openobd.domain.tpms.DrivetrainLayout
import com.example.openobd.domain.tpms.SavedTpmsSensor
import com.example.openobd.domain.tpms.TireLoadCalculationBreakdown
import com.example.openobd.domain.tpms.TireLoadConfig
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TirePressureCalculator
import com.example.openobd.domain.tpms.TireSpeedRating
import com.example.openobd.domain.tpms.TpmsConnectionStatus
import com.example.openobd.domain.tpms.TpmsDecoderProfile
import com.example.openobd.domain.tpms.TpmsFuelType
import com.example.openobd.domain.tpms.TpmsMassUnit
import com.example.openobd.domain.tpms.TpmsMonitoringConfig
import com.example.openobd.domain.tpms.TpmsPressureUnit
import com.example.openobd.domain.tpms.TpmsProtocolParser
import com.example.openobd.domain.tpms.TpmsSensorReading
import com.example.openobd.domain.tpms.TpmsTempUnit
import com.example.openobd.domain.tpms.TpmsUiState
import com.example.openobd.domain.tpms.TpmsUnitConverter
import com.example.openobd.domain.tpms.TpmsVolumeUnit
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
    onSetShowAllNearbyBle: (Boolean) -> Unit = {},
    onSaveSensor: (
        address: String,
        name: String,
        position: TirePosition,
        sensorId: String,
        isReceiverGatt: Boolean,
    ) -> Boolean = { _, _, _, _, _ -> false },
    onSaveSensorFull: ((
        address: String,
        name: String,
        position: TirePosition,
        sensorId: String,
        isReceiverGatt: Boolean,
        decoderProfile: TpmsDecoderProfile,
        pressureOffsetPsi: Double,
        tempOffsetC: Double,
        notes: String,
        enabled: Boolean,
        previousAddress: String?,
        aesKeyHex: String,
    ) -> Boolean)? = null,
    onReassignSensor: (String, TirePosition) -> Unit = { _, _ -> },
    onToggleSensorEnabled: (String) -> Unit = {},
    onUpdateMonitoringConfig: (TpmsMonitoringConfig) -> Unit = {},
    onExportBackupJson: () -> String = { "{}" },
    onImportBackupJson: (String) -> Boolean = { false },
    onRemoveSavedSensor: (address: String) -> Unit = {},
    onRelinkSavedSensors: (SavedTpmsSensor?) -> Unit = {},
    vehicleProfile: VehicleProfile = VehicleProfile(),
    onSyncObdVehicleDetails: () -> Unit = {},
    onSaveCarDetails: (VehicleProfile, TireLoadConfig, Double, Boolean) -> Unit = { _, _, _, _ -> },
    onClearDebugPackets: () -> Unit = {},
    onUsbBtAction: (String) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val evalNowMs = state.lastMonitorTickMs.takeIf { it > 0L } ?: remember { System.currentTimeMillis() }
    val breakdown = remember(state.loadConfig) { TirePressureCalculator.calculate(state.loadConfig) }
    val wheelRecs = remember(state.readings, breakdown, state.monitoringConfig, state.savedSensors, evalNowMs) {
        TirePressureCalculator.evaluateWheels(
            readings = state.readings,
            breakdown = breakdown,
            monitoringConfig = state.monitoringConfig,
            nowMs = evalNowMs,
            savedSensors = state.savedSensors,
        )
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) onStartBleScan()
    }
    var sensorPendingAdd by remember { mutableStateOf<DiscoveredTpmsDevice?>(null) }
    var sensorPendingEdit by remember { mutableStateOf<SavedTpmsSensor?>(null) }
    var sensorPendingReassign by remember { mutableStateOf<SavedTpmsSensor?>(null) }
    var sensorPendingDelete by remember { mutableStateOf<SavedTpmsSensor?>(null) }
    var showManualAddDialog by remember { mutableStateOf(false) }
    var manualAddPosition by remember { mutableStateOf<TirePosition?>(null) }
    var showSaveCarDialog by remember { mutableStateOf(false) }
    var showDebugHud by remember { mutableStateOf(false) }
    var debugHudInitialMode by remember { mutableIntStateOf(0) }

    val requestScan = {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        btPermissionLauncher.launch(perms)
    }

    val isConnecting = state.connectionStatus == TpmsConnectionStatus.CONNECTING
    val isActive = state.connectionStatus == TpmsConnectionStatus.CONNECTED_BLE ||
        state.connectionStatus == TpmsConnectionStatus.CONNECTED_OBD ||
        state.connectionStatus == TpmsConnectionStatus.SIMULATING ||
        isConnecting

    val statusColor = when (state.connectionStatus) {
        TpmsConnectionStatus.CONNECTED_BLE -> TelemetryEmerald
        TpmsConnectionStatus.CONNECTED_OBD -> OfficialCyan
        TpmsConnectionStatus.SIMULATING -> AmberWarning
        TpmsConnectionStatus.SCANNING, TpmsConnectionStatus.CONNECTING -> OfficialCyan
        TpmsConnectionStatus.ERROR -> CrimsonRedline
        TpmsConnectionStatus.DISCONNECTED -> GunmetalMuted
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("tpms_screen"),
    ) {
    Column(
        modifier = Modifier.fillMaxSize(),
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
                    text = "${state.obdVehicleContext.displayTitle().takeUnless { it == "Vehicle not set" } ?: vehicleTitle} · ${state.monitoringConfig.pressureUnit.shortUnit} / ${state.monitoringConfig.tempUnit.shortUnit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.discrepancies.isNotEmpty()) {
                val crit = state.discrepancies.any { it.severity == WheelActionSeverity.CRITICAL }
                StatusPill(
                    label = "${state.discrepancies.size}!",
                    color = if (crit) CrimsonRedline else AmberWarning,
                    dot = crit,
                    modifier = Modifier.padding(end = 6.dp),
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
                modifier = Modifier.padding(end = 2.dp),
            )
            IconButton(
                onClick = { showDebugHud = !showDebugHud },
                modifier = Modifier.testTag("tpms_debug_hud_toggle"),
            ) {
                Icon(
                    Icons.Filled.Terminal,
                    contentDescription = "Open BLE Debug HUD",
                    tint = if (showDebugHud) TelemetryEmerald else OfficialCyan,
                    modifier = Modifier.size(22.dp),
                )
            }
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

        PersistentDiscrepancyBanner(
            discrepancies = state.discrepancies,
            onClick = { selectedTab = 0 },
        )

        when (selectedTab) {
            0 -> LiveTpmsTab(
                state = state,
                breakdown = breakdown,
                wheelRecs = wheelRecs,
                unitSystem = unitSystem,
                isActive = isActive,
                isObdConnected = isObdConnected,
                nowMs = evalNowMs,
                onStartScan = requestScan,
                onStopScan = onStopBleScan,
                onConnectReceiver = onConnectReceiver,
                onAddDiscoveredSensor = { dev -> sensorPendingAdd = dev },
                onEditSavedSensor = { saved -> sensorPendingEdit = saved },
                onOpenManualAdd = { pos ->
                    manualAddPosition = pos
                    showManualAddDialog = true
                },
                onToggleShowAllNearby = onSetShowAllNearbyBle,
                onRelinkSaved = onRelinkSavedSensors,
                onRequestRemoveSaved = { saved -> sensorPendingDelete = saved },
                onRequestReassignSaved = { saved -> sensorPendingReassign = saved },
                onToggleSavedEnabled = onToggleSensorEnabled,
                onProbeObd = onProbeObdTpms,
                onStartSim = onStartSimulation,
                onDisconnect = onDisconnect,
                onOpenCalcTab = { selectedTab = 1 },
                onUpdateMonitoringConfig = onUpdateMonitoringConfig,
                onSyncObdVehicle = onSyncObdVehicleDetails,
                onOpenSaveCarDialog = { showSaveCarDialog = true },
                onOpenDebugHud = {
                    debugHudInitialMode = 0
                    showDebugHud = true
                },
                onOpenLiveTest = {
                    debugHudInitialMode = 1
                    showDebugHud = true
                },
                onProbeGatt = { addr ->
                    onUsbBtAction("gatt_probe:$addr")
                    debugHudInitialMode = 2
                    showDebugHud = true
                },
            )
            1 -> WeightAndCalcTab(
                config = state.loadConfig,
                monitoringConfig = state.monitoringConfig,
                obdVehicleContext = state.obdVehicleContext,
                isSyncingObd = state.isSyncingObdVehicle,
                breakdown = breakdown,
                onUpdateConfig = onUpdateLoadConfig,
                onUpdateMonitoringConfig = onUpdateMonitoringConfig,
                onSyncObdVehicle = onSyncObdVehicleDetails,
                onOpenSaveCarDialog = { showSaveCarDialog = true },
            )
            2 -> SensorsAndSpecTab(
                state = state,
                onSwapWheels = onSwapWheels,
                onUpdateMonitoringConfig = onUpdateMonitoringConfig,
                onExportBackupJson = onExportBackupJson,
                onImportBackupJson = onImportBackupJson,
                onProbeObd = onProbeObdTpms,
                isObdConnected = isObdConnected,
            )
        }
    }

    TpmsDebugHudOverlay(
        visible = showDebugHud,
        packets = state.debugPackets,
        pressureUnit = state.monitoringConfig.pressureUnit,
        tempUnit = state.monitoringConfig.tempUnit,
        isScanning = state.isScanning,
        onStartScan = requestScan,
        onClear = onClearDebugPackets,
        onDismiss = { showDebugHud = false },
        gattServices = state.gattServices,
        usbBtState = state.usbBtState,
        liveTestState = state.liveTestState,
        initialMode = debugHudInitialMode,
        onUsbBtAction = onUsbBtAction,
    )
    }

    val saveUnified: (String, String, TirePosition, String, Boolean, TpmsDecoderProfile, Double, Double, String, Boolean, String?, String) -> Boolean =
        { addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex ->
            onSaveSensorFull?.invoke(addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex)
                ?: onSaveSensor(addr, name, pos, id, isRx)
        }

    sensorPendingAdd?.let { pending ->
        AddEditTpmsSensorDialog(
            initialAddress = pending.address,
            initialName = pending.name,
            initialSensorId = pending.previewSensorId,
            initialIsReceiver = pending.isReceiverGatt && !pending.isAdvertisementSensor,
            existingSaved = state.savedSensors,
            rawPreviewHex = pending.rawPreviewHex,
            rawCompanyIds = pending.mfgCompanyIds,
            rawServiceUuids = pending.serviceUuids,
            rawAdHex = pending.rawAdHex,
            discoveredDevices = state.discoveredDevices,
            onDismiss = { sensorPendingAdd = null },
            onConfirm = { addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex ->
                if (saveUnified(addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex)) {
                    sensorPendingAdd = null
                }
            },
        )
    }

    sensorPendingEdit?.let { editing ->
        val matchedDisc = state.discoveredDevices.firstOrNull { d ->
            TpmsProtocolParser.resolveSavedSensor(listOf(editing), d.address, d.previewSensorId) != null
        }
        AddEditTpmsSensorDialog(
            initialAddress = editing.address,
            initialName = editing.name,
            initialSensorId = editing.sensorId,
            initialIsReceiver = editing.isReceiverGatt,
            existingSaved = state.savedSensors,
            editingOriginalAddress = editing.address,
            rawPreviewHex = matchedDisc?.rawPreviewHex.orEmpty().ifBlank { editing.lastRawHex },
            rawCompanyIds = matchedDisc?.mfgCompanyIds.orEmpty().ifEmpty { listOfNotNull(editing.lastMfgCompanyId) },
            rawServiceUuids = matchedDisc?.serviceUuids.orEmpty().ifEmpty { editing.lastServiceUuids },
            rawAdHex = matchedDisc?.rawAdHex.orEmpty(),
            discoveredDevices = state.discoveredDevices,
            onDismiss = { sensorPendingEdit = null },
            onConfirm = { addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex ->
                if (saveUnified(addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex)) {
                    sensorPendingEdit = null
                }
            },
        )
    }

    sensorPendingReassign?.let { target ->
        ReassignWheelDialog(
            sensor = target,
            existingSaved = state.savedSensors,
            onSelectPosition = { newPos ->
                if (newPos != target.position) {
                    onReassignSensor(target.address, newPos)
                }
                sensorPendingReassign = null
            },
            onDismiss = { sensorPendingReassign = null },
        )
    }

    sensorPendingDelete?.let { del ->
        AlertDialog(
            onDismissRequest = { sensorPendingDelete = null },
            containerColor = CarbonSurface,
            title = { Text("Remove Saved Sensor?", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remove ${del.name} (${del.address}) from ${del.position.fullLabel}? You can re-add it anytime during BLE scan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SteelSilver,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveSavedSensor(del.address)
                        sensorPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline, contentColor = PureWhite),
                    modifier = Modifier.height(48.dp).testTag("tpms_confirm_delete_button"),
                ) {
                    Text("Remove", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { sensorPendingDelete = null },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Cancel", color = SteelSilver)
                }
            },
        )
    }

    if (showManualAddDialog) {
        AddEditTpmsSensorDialog(
            initialAddress = "",
            initialName = manualAddPosition?.let { "TPMS ${it.shortLabel}" }.orEmpty(),
            initialIsReceiver = false,
            existingSaved = state.savedSensors,
            initialPosition = manualAddPosition,
            discoveredDevices = state.discoveredDevices,
            onDismiss = {
                showManualAddDialog = false
                manualAddPosition = null
            },
            onConfirm = { addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex ->
                if (saveUnified(addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex)) {
                    showManualAddDialog = false
                    manualAddPosition = null
                }
            },
        )
    }

    if (showSaveCarDialog) {
        SaveCarDetailsDialog(
            currentProfile = vehicleProfile,
            currentLoadConfig = state.loadConfig,
            currentMonitoringConfig = state.monitoringConfig,
            isObdConnected = isObdConnected,
            onSave = { prof, loadCfg, sparePsi, spareOn ->
                onSaveCarDetails(prof, loadCfg, sparePsi, spareOn)
                showSaveCarDialog = false
            },
            onDismiss = { showSaveCarDialog = false },
        )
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
    nowMs: Long,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectReceiver: (DiscoveredTpmsDevice) -> Unit,
    onAddDiscoveredSensor: (DiscoveredTpmsDevice) -> Unit,
    onEditSavedSensor: (SavedTpmsSensor) -> Unit,
    onOpenManualAdd: (TirePosition?) -> Unit,
    onToggleShowAllNearby: (Boolean) -> Unit,
    onRelinkSaved: (SavedTpmsSensor?) -> Unit,
    onRequestRemoveSaved: (SavedTpmsSensor) -> Unit,
    onRequestReassignSaved: (SavedTpmsSensor) -> Unit,
    onToggleSavedEnabled: (String) -> Unit,
    onProbeObd: () -> Unit,
    onStartSim: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenCalcTab: () -> Unit,
    onUpdateMonitoringConfig: (TpmsMonitoringConfig) -> Unit,
    onSyncObdVehicle: () -> Unit,
    onOpenSaveCarDialog: () -> Unit,
    onOpenDebugHud: () -> Unit = {},
    onOpenLiveTest: () -> Unit = {},
    onProbeGatt: (String) -> Unit = {},
) {
    val pUnit = state.monitoringConfig.pressureUnit
    val tUnit = state.monitoringConfig.tempUnit
    val mUnit = state.monitoringConfig.massUnit
    val clipboard = LocalClipboardManager.current
    val recByPos = remember(wheelRecs) { wheelRecs.associateBy { it.position } }
    var discoveredFilter by remember { mutableIntStateOf(0) } // 0=All, 1=TPMS/Live, 2=Unmapped
    val mappedWheelCount = remember(state.savedSensors, state.monitoringConfig.spareEnabled) {
        val allowed = if (state.monitoringConfig.spareEnabled) TirePosition.entries.toSet() else TirePosition.ROAD_WHEELS.toSet()
        state.savedSensors.filter { !it.isReceiverGatt && it.enabled && it.position in allowed }.map { it.position }.toSet().size
    }
    val totalWheelSlots = if (state.monitoringConfig.spareEnabled) 5 else 4
    val tpmsLiveCount = remember(state.discoveredDevices) {
        state.discoveredDevices.count { it.isAdvertisementSensor || it.isLikelyTpms }
    }
    val unmappedCount = remember(state.discoveredDevices, state.savedSensors) {
        state.discoveredDevices.count {
            TpmsProtocolParser.resolveSavedSensor(state.savedSensors, it.address, it.previewSensorId) == null
        }
    }
    val undecodedMappedCount = remember(state.discoveredDevices, state.savedSensors, state.readings) {
        state.savedSensors.count { saved ->
            !saved.isReceiverGatt && saved.enabled &&
                state.readings[saved.position] == null &&
                state.discoveredDevices.any { d ->
                    d.rawPreviewHex.isNotBlank() &&
                        TpmsProtocolParser.resolveSavedSensor(listOf(saved), d.address, d.previewSensorId) != null
                }
        }
    }
    val filteredDiscovered = remember(state.discoveredDevices, discoveredFilter, state.savedSensors) {
        when (discoveredFilter) {
            1 -> state.discoveredDevices.filter { it.isAdvertisementSensor || it.isLikelyTpms }
            2 -> state.discoveredDevices.filter {
                TpmsProtocolParser.resolveSavedSensor(state.savedSensors, it.address, it.previewSensorId) == null
            }
            else -> state.discoveredDevices
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            WorldwideUnitQuickBar(
                config = state.monitoringConfig,
                onUpdateConfig = onUpdateMonitoringConfig,
            )
        }
        item {
            ObdVehicleDetailsCard(
                context = state.obdVehicleContext,
                loadConfig = state.loadConfig,
                monitoringConfig = state.monitoringConfig,
                isSyncing = state.isSyncingObdVehicle,
                onSyncObd = onSyncObdVehicle,
                onEditCarDetails = onOpenSaveCarDialog,
            )
        }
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
                            "SAFETY SIMULATION MODE — synthetic ${if (state.monitoringConfig.spareEnabled) "5-wheel (incl. Stepney)" else "4-wheel"} TPMS telemetry for preview without valve sensors.",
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
                                Text(
                                    if (state.connectionStatus == TpmsConnectionStatus.CONNECTING) "Cancel" else "Disconnect",
                                    color = CrimsonRedline,
                                    fontWeight = FontWeight.Bold,
                                )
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
                            Icon(if (state.isScanning) Icons.Filled.Stop else Icons.AutoMirrored.Filled.BluetoothSearching, null, modifier = Modifier.size(16.dp))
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

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = state.showAllNearbyBle,
                            onClick = { onToggleShowAllNearby(!state.showAllNearbyBle) },
                            label = { Text(if (state.showAllNearbyBle) "Showing all BLE" else "TPMS-only filter", maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                selectedLabelColor = OfficialCyan,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier.height(48.dp).testTag("tpms_show_all_ble_chip"),
                        )
                        OutlinedButton(
                            onClick = { onOpenManualAdd(null) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(48.dp).testTag("tpms_manual_add_button"),
                        ) {
                            Icon(Icons.Filled.Add, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add by MAC/ID", color = OfficialCyan, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenLiveTest,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(48.dp).testTag("tpms_open_live_test_button"),
                        ) {
                            Icon(Icons.Filled.Sensors, null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (state.liveTestState.running) "Live Test (${state.liveTestState.elapsedSec}s)" else "Live Test",
                                color = TelemetryEmerald,
                                maxLines = 1,
                            )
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
                    if (state.discoveredDevices.isNotEmpty()) {
                        Text(
                            "NEARBY BLE SENSORS (${state.discoveredDevices.size} found)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GunmetalMuted,
                        )
                        Text(
                            "Unmapped BLE sensors are preview-only and never trigger discrepancy alerts until mapped to a wheel.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = discoveredFilter == 0,
                                onClick = { discoveredFilter = 0 },
                                label = { Text("All (${state.discoveredDevices.size})", maxLines = 1) },
                                modifier = Modifier.height(48.dp).testTag("tpms_filter_all"),
                            )
                            FilterChip(
                                selected = discoveredFilter == 1,
                                onClick = { discoveredFilter = 1 },
                                label = { Text("TPMS/Live ($tpmsLiveCount)", maxLines = 1) },
                                modifier = Modifier.height(48.dp).testTag("tpms_filter_live"),
                            )
                            FilterChip(
                                selected = discoveredFilter == 2,
                                onClick = { discoveredFilter = 2 },
                                label = { Text("Unmapped ($unmappedCount)", maxLines = 1) },
                                modifier = Modifier.height(48.dp).testTag("tpms_filter_unassigned"),
                            )
                        }
                        filteredDiscovered.forEach { dev ->
                            val savedMatch = TpmsProtocolParser.resolveSavedSensor(
                                savedSensors = state.savedSensors,
                                deviceAddress = dev.address,
                                sensorId = dev.previewSensorId,
                            )
                            val discEncFfe0 = remember(dev.rawPreviewHex, dev.previewCompanyId, dev.mfgCompanyIds, dev.address, dev.serviceUuids, dev.rawAdHex) {
                                if (dev.isAdvertisementSensor || dev.rawPreviewHex.isBlank()) null
                                else {
                                    val rawBytes = dev.rawPreviewHex.split(Regex("\\s+")).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
                                    TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                                        bytes = rawBytes,
                                        companyId = dev.previewCompanyId ?: dev.mfgCompanyIds.firstOrNull(),
                                        deviceAddress = dev.address,
                                        serviceUuids = dev.serviceUuids,
                                        rawAdHex = dev.rawAdHex,
                                    )
                                }
                            }
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        savedMatch != null -> TelemetryEmerald.copy(alpha = 0.8f)
                                        dev.isAdvertisementSensor -> TelemetryEmerald.copy(alpha = 0.55f)
                                        discEncFfe0 != null -> AmberWarning.copy(alpha = 0.65f)
                                        dev.isLikelyTpms -> OfficialCyan.copy(alpha = 0.45f)
                                        else -> HairlineDivider
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("tpms_discovered_${dev.address}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                if (discEncFfe0 != null && dev.name == "BLE Sensor") "JK Tyre / 0xFFE0" else dev.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (discEncFfe0 != null && dev.name == "BLE Sensor") AmberWarning else PureWhite,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (discEncFfe0 != null) {
                                                Text(
                                                    "ENC · AES-128",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                                    color = AmberWarning,
                                                )
                                            }
                                            savedMatch?.let {
                                                Text(
                                                    "MAPPED ${it.position.shortLabel}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                                    color = TelemetryEmerald,
                                                )
                                            } ?: Text(
                                                "UNMAPPED",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                                                color = GunmetalMuted,
                                            )
                                        }
                                        Text(
                                            buildString {
                                                append(if (dev.isAdvertisementSensor) "BLE-ADV" else if (dev.isReceiverGatt) "GATT" else "BLE")
                                                append(" · ").append(dev.address)
                                                dev.rssi?.let { append(" · ").append(it).append(" dBm") }
                                                if (dev.packetCount > 1) append(" · ").append(dev.packetCount).append(" pkts")
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = GunmetalMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val liveForDisc = savedMatch?.takeIf { it.enabled }?.let { state.readings[it.position] }
                                        val hasTrimOffset = savedMatch != null &&
                                            (savedMatch.pressureOffsetPsi != 0.0 || savedMatch.tempOffsetC != 0.0)
                                        if (liveForDisc != null) {
                                            Text(
                                                buildString {
                                                    append(formatTpmsPressure(liveForDisc.pressurePsi, pUnit))
                                                    append(" · ").append(formatTpmsTemp(liveForDisc.temperatureC, tUnit))
                                                    liveForDisc.batteryPct?.let { append(" · $it%") }
                                                    if (liveForDisc.sensorId.isNotEmpty()) append(" · ID ${liveForDisc.sensorId}")
                                                    if (liveForDisc.decoderUsed.isNotEmpty()) append(" · ${liveForDisc.decoderUsed}")
                                                    if (hasTrimOffset && dev.previewPsi != null) {
                                                        append(" (raw ${formatTpmsPressure(dev.previewPsi, pUnit)})")
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                                                color = TelemetryEmerald,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else if (dev.previewPsi != null) {
                                            Text(
                                                buildString {
                                                    if (savedMatch != null) append("RAW ")
                                                    append(formatTpmsPressure(dev.previewPsi, pUnit))
                                                    dev.previewTempC?.let { append(" · ${formatTpmsTemp(it, tUnit)}") }
                                                    dev.previewBatteryPct?.let { append(" · $it%") }
                                                    if (dev.previewSensorId.isNotEmpty()) append(" · ID ${dev.previewSensorId}")
                                                    if (dev.previewDecoder.isNotEmpty()) append(" · ${dev.previewDecoder}")
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                                                color = if (savedMatch != null) GunmetalMuted else TelemetryEmerald,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else if (discEncFfe0 != null) {
                                            Text(
                                                "Encrypted 0xFFE0 MAC+16B · tap Map for pairing key",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold),
                                                color = AmberWarning,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else if (dev.rawPreviewHex.isNotEmpty()) {
                                            Text(
                                                "HEX ${dev.rawPreviewHex}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = SteelSilver,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (dev.isReceiverGatt && !dev.isAdvertisementSensor) {
                                        OutlinedButton(
                                            onClick = { onAddDiscoveredSensor(dev) },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.height(48.dp).testTag("tpms_add_sensor_${dev.address}"),
                                        ) {
                                            Text(if (savedMatch != null) "Edit" else "Save", color = TelemetryEmerald, maxLines = 1)
                                        }
                                        Button(
                                            onClick = { onConnectReceiver(dev) },
                                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier.height(48.dp).testTag("tpms_link_device_${dev.address}"),
                                        ) {
                                            Text("Link", fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    } else {
                                        if (discEncFfe0 != null) {
                                            OutlinedButton(
                                                onClick = { onProbeGatt(dev.address) },
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier.height(48.dp).testTag("tpms_probe_gatt_${dev.address}"),
                                            ) {
                                                Text("GATT", color = OfficialCyan, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                        Button(
                                            onClick = { onAddDiscoveredSensor(dev) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (savedMatch != null) ElevatedPanel else OfficialCyan,
                                                contentColor = if (savedMatch != null) TelemetryEmerald else ObsidianBlack,
                                            ),
                                            border = if (savedMatch != null) BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)) else null,
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            modifier = Modifier.height(48.dp).testTag("tpms_add_sensor_${dev.address}"),
                                        ) {
                                            Text(if (savedMatch != null) "Edit" else "Map", fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Continuous Discrepancy Monitor Card
        item {
            DiscrepancyMonitorCard(
                discrepancies = state.discrepancies,
                readings = state.readings,
                monitoringConfig = state.monitoringConfig,
                unitSystem = unitSystem,
                lastMonitorTickMs = state.lastMonitorTickMs,
                mappedWheelCount = mappedWheelCount,
                totalWheelSlots = totalWheelSlots,
                unmappedDiscoveredCount = unmappedCount,
                isScanning = state.isScanning,
                undecodedMappedCount = undecodedMappedCount,
            )
        }

        // Saved / Linked Sensors Card (persistent AES-256 auto-relinking)
        if (state.savedSensors.isNotEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("tpms_saved_sensors_card"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Filled.Lock, null, tint = TelemetryEmerald, modifier = Modifier.size(14.dp))
                                Text(
                                    "SAVED SENSORS (${state.savedSensors.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                                    color = TelemetryEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { onRelinkSaved(null) },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(48.dp).testTag("tpms_relink_all_button"),
                            ) {
                                Icon(Icons.Filled.Refresh, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Relink All", color = OfficialCyan, maxLines = 1)
                            }
                        }
                        state.savedSensors.forEach { saved ->
                            val isLinked = state.linkedReceiverAddress?.equals(saved.address, ignoreCase = true) == true
                            val live = state.readings[saved.position]
                            val matchedDisc = state.discoveredDevices.firstOrNull { d ->
                                TpmsProtocolParser.resolveSavedSensor(listOf(saved), d.address, d.previewSensorId) != null
                            }
                            val heardUndecoded = !saved.isReceiverGatt && saved.enabled &&
                                live == null && matchedDisc != null && matchedDisc.rawPreviewHex.isNotBlank()
                            val encryptedFrame = remember(matchedDisc?.rawPreviewHex, matchedDisc?.previewCompanyId, matchedDisc?.rawAdHex, matchedDisc?.serviceUuids, saved.address) {
                                if (!heardUndecoded || matchedDisc == null) null
                                else {
                                    val rawBytes = Regex("[0-9a-fA-F]{2}")
                                        .findAll(matchedDisc.rawPreviewHex)
                                        .map { it.value.toInt(16).toByte() }
                                        .toList()
                                        .toByteArray()
                                    TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                                        bytes = rawBytes,
                                        companyId = matchedDisc.previewCompanyId ?: matchedDisc.mfgCompanyIds.firstOrNull(),
                                        deviceAddress = matchedDisc.address,
                                        serviceUuids = matchedDisc.serviceUuids,
                                        rawAdHex = matchedDisc.rawAdHex,
                                    )
                                }
                            }
                            val displayPsi = live?.pressurePsi ?: saved.lastPressurePsi
                            val displayTempC = live?.temperatureC ?: saved.lastTempC
                            val displaySeenMs = live?.timestampMs ?: saved.lastSeenMs
                            val displayDecoder = live?.decoderUsed?.takeIf { it.isNotBlank() } ?: saved.lastDecoderUsed
                            val isPersistedOnly = live == null && saved.lastPressurePsi != null
                            val ageMs = displaySeenMs?.let { (nowMs - it).coerceAtLeast(0L) }
                            val staleLimitMs = state.monitoringConfig.staleTimeoutSec * 1000L
                            val isStale = saved.enabled && !saved.isReceiverGatt && ageMs != null && ageMs > staleLimitMs
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        !saved.enabled -> GunmetalMuted.copy(alpha = 0.4f)
                                        isLinked -> TelemetryEmerald
                                        heardUndecoded -> AmberWarning.copy(alpha = 0.75f)
                                        isStale -> AmberWarning.copy(alpha = 0.7f)
                                        saved.position.isSpare -> AmberWarning.copy(alpha = 0.4f)
                                        else -> HairlineDivider
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("tpms_saved_${saved.address}"),
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Surface(
                                            onClick = { onRequestReassignSaved(saved) },
                                            color = (if (saved.position.isSpare) AmberWarning else OfficialCyan).copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, (if (saved.position.isSpare) AmberWarning else OfficialCyan).copy(alpha = 0.65f)),
                                            modifier = Modifier.height(48.dp).testTag("tpms_saved_pos_${saved.address}"),
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 10.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    saved.position.shortLabel,
                                                    color = if (saved.position.isSpare) AmberWarning else OfficialCyan,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace,
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    saved.name,
                                                    color = if (saved.enabled) PureWhite else GunmetalMuted,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                if (!saved.enabled) {
                                                    Text("PAUSED", style = MaterialTheme.typography.labelSmall, color = AmberWarning, fontWeight = FontWeight.Bold)
                                                } else if (saved.isReceiverGatt && !isLinked && state.connectionStatus == TpmsConnectionStatus.CONNECTING) {
                                                    Text("LINKING…", style = MaterialTheme.typography.labelSmall, color = OfficialCyan, fontWeight = FontWeight.Bold)
                                                } else if (saved.isReceiverGatt) {
                                                    Text("BRIDGE", style = MaterialTheme.typography.labelSmall, color = OfficialCyan, fontWeight = FontWeight.Bold)
                                                } else if (heardUndecoded && encryptedFrame != null) {
                                                    Text("ENCRYPTED", style = MaterialTheme.typography.labelSmall, color = AmberWarning, fontWeight = FontWeight.Bold)
                                                } else if (heardUndecoded) {
                                                    Text("FORMAT?", style = MaterialTheme.typography.labelSmall, color = AmberWarning, fontWeight = FontWeight.Bold)
                                                } else if (isStale) {
                                                    Text("STALE", style = MaterialTheme.typography.labelSmall, color = AmberWarning, fontWeight = FontWeight.Bold)
                                                } else if (live == null && saved.lastPressurePsi == null) {
                                                    Text(
                                                        if (state.isScanning) "SCANNING" else "PAUSED SCAN",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (state.isScanning) OfficialCyan else GunmetalMuted,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                            Text(
                                                buildString {
                                                    append(saved.address)
                                                    if (saved.isReceiverGatt) append(" · GATT Bridge")
                                                    if (displayDecoder.isNotEmpty()) append(" · $displayDecoder")
                                                    displayPsi?.let {
                                                        append(" · ")
                                                        if (isPersistedOnly) append("last ")
                                                        append(formatTpmsPressure(it, pUnit))
                                                    }
                                                    displayTempC?.let { append(" · ").append(formatTpmsTemp(it, tUnit)) }
                                                    displaySeenMs?.let { append(" · ").append(formatTpmsAge(it, nowMs)) }
                                                    if (heardUndecoded && matchedDisc != null) {
                                                        append(" · heard ${matchedDisc.packetCount} pkts")
                                                        matchedDisc.rssi?.let { append(" (${it} dBm)") }
                                                    } else if (isStale) {
                                                        append(" · parked sensors may sleep 2–5m")
                                                    } else if (!saved.isReceiverGatt && live == null && saved.lastPressurePsi == null) {
                                                        append(if (state.isScanning) " · awaiting broadcast" else " · tap Scan BLE")
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                color = when {
                                                    isLinked -> TelemetryEmerald
                                                    heardUndecoded -> AmberWarning
                                                    else -> GunmetalMuted
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (heardUndecoded && matchedDisc != null) {
                                                if (encryptedFrame != null) {
                                                    val keyStatus = if (saved.aesKeyHex.length == 32) {
                                                        "AES key set (no matching plaintext layout)"
                                                    } else {
                                                        "needs 16B AES-128 key"
                                                    }
                                                    Text(
                                                        "0xFFE0 MAC+16B AES-128 block ($keyStatus) · ${encryptedFrame.cipherBlockHex}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                                        color = AmberWarning,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                } else {
                                                    val cidHint = (matchedDisc.previewCompanyId ?: matchedDisc.mfgCompanyIds.firstOrNull())
                                                        ?.let { "0x%04X".format(Locale.US, it) } ?: "svc"
                                                    val uuidHint = matchedDisc.serviceUuids.take(2)
                                                        .joinToString(",") { it.substringAfter("0000").take(4).uppercase(Locale.US) }
                                                        .ifEmpty { "none" }
                                                    Text(
                                                        "CID $cidHint · UUID $uuidHint · HEX ${matchedDisc.rawPreviewHex}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                                        color = AmberWarning,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            if (saved.pressureOffsetPsi != 0.0 || saved.tempOffsetC != 0.0 || saved.notes.isNotBlank()) {
                                                Text(
                                                    buildString {
                                                        if (saved.pressureOffsetPsi != 0.0) append("Trim ${TpmsUnitConverter.formatPressureSignedDelta(saved.pressureOffsetPsi, pUnit)} ")
                                                        if (saved.tempOffsetC != 0.0) append("Temp ${TpmsUnitConverter.formatTempSignedDelta(saved.tempOffsetC, tUnit)} ")
                                                        if (saved.notes.isNotBlank()) append("· ${saved.notes}")
                                                    }.trim(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SteelSilver,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (heardUndecoded && matchedDisc != null) {
                                            if (encryptedFrame != null) {
                                                OutlinedButton(
                                                    onClick = { onEditSavedSensor(saved) },
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.75f)),
                                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .testTag("tpms_aes_key_${saved.address}"),
                                                ) {
                                                    Text("Key", color = AmberWarning, maxLines = 1)
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    onConnectReceiver(matchedDisc)
                                                    onOpenDebugHud()
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("tpms_inspect_gatt_${saved.address}"),
                                            ) {
                                                Icon(Icons.Filled.Terminal, null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("GATT", color = OfficialCyan, maxLines = 1)
                                            }
                                            IconButton(
                                                onClick = {
                                                    val cidHint = (matchedDisc.previewCompanyId ?: matchedDisc.mfgCompanyIds.firstOrNull())
                                                        ?.let { "0x%04X".format(Locale.US, it) } ?: "svc"
                                                    val uuidHint = matchedDisc.serviceUuids.take(3)
                                                        .joinToString(",") { it.substringAfter("0000").take(4).uppercase(Locale.US) }
                                                        .ifEmpty { "none" }
                                                    val diag = "MAC=${matchedDisc.address} NAME=${matchedDisc.name} CID=$cidHint UUID=$uuidHint HEX=${matchedDisc.rawPreviewHex}" +
                                                        (if (matchedDisc.rawAdHex.isNotBlank()) " AD=${matchedDisc.rawAdHex}" else "")
                                                    copyTpmsTextSafely(clipboard, diag)
                                                },
                                                modifier = Modifier.testTag("tpms_copy_raw_${saved.address}"),
                                            ) {
                                                Icon(Icons.Filled.ContentCopy, "Copy raw BLE packet", tint = AmberWarning)
                                            }
                                        }
                                        IconButton(
                                            onClick = { onToggleSavedEnabled(saved.address) },
                                            modifier = Modifier.testTag("tpms_toggle_saved_${saved.address}"),
                                        ) {
                                            Icon(
                                                if (saved.enabled) Icons.Filled.PauseCircleOutline else Icons.Filled.PlayCircleOutline,
                                                if (saved.enabled) "Pause sensor" else "Enable sensor",
                                                tint = if (saved.enabled) SteelSilver else TelemetryEmerald,
                                            )
                                        }
                                        IconButton(
                                            onClick = { onEditSavedSensor(saved) },
                                            modifier = Modifier.testTag("tpms_edit_saved_${saved.address}"),
                                        ) {
                                            Icon(Icons.Filled.Edit, "Edit sensor mapping", tint = OfficialCyan)
                                        }
                                        IconButton(
                                            onClick = { onRelinkSaved(saved) },
                                            modifier = Modifier.testTag("tpms_relink_one_${saved.address}"),
                                        ) {
                                            Icon(Icons.Filled.Link, "Relink sensor", tint = TelemetryEmerald)
                                        }
                                        IconButton(
                                            onClick = { onRequestRemoveSaved(saved) },
                                            modifier = Modifier.testTag("tpms_remove_saved_${saved.address}"),
                                        ) {
                                            Icon(Icons.Filled.Delete, "Remove saved sensor", tint = CrimsonRedline)
                                        }
                                    }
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
                            buildString {
                                append("F ${formatTpmsPressure(breakdown.recommendedFrontPsi, pUnit)}  ·  R ${formatTpmsPressure(breakdown.recommendedRearPsi, pUnit)}")
                                if (state.monitoringConfig.spareEnabled) {
                                    append("  ·  SP ${formatTpmsPressure(state.monitoringConfig.spareTargetPsi, pUnit)}")
                                }
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "F: ${TpmsUnitConverter.formatSecondaryPressures(breakdown.recommendedFrontPsi, pUnit)}  |  R: ${TpmsUnitConverter.formatSecondaryPressures(breakdown.recommendedRearPsi, pUnit)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = TelemetryEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${TpmsUnitConverter.formatMass(breakdown.totalVehicleMassKg, mUnit)} total · ${state.loadConfig.passengerCount} pax · ${state.loadConfig.fuelFillPct}% fuel · ${TpmsUnitConverter.formatMass(state.loadConfig.cargoKg, mUnit)} cargo",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                    Icon(Icons.Filled.Calculate, "Edit weight & pressure calculator", tint = OfficialCyan)
                }
            }
        }

        // 5-Wheel Vehicle Chassis Layout (incl. Stepney / Spare)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth().testTag("tpms_chassis_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (state.monitoringConfig.spareEnabled) "5-WHEEL LIVE TIRE MONITOR (INCL. STEPNEY)" else "4-CORNER LIVE TIRE MONITOR",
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
                                pressureUnit = pUnit,
                                tempUnit = tUnit,
                                nowMs = nowMs,
                                onTapUnmapped = { onOpenManualAdd(TirePosition.FL) },
                                modifier = Modifier.weight(1f),
                            )
                        } ?: Spacer(modifier = Modifier.weight(1f))
                        ChassisTopDownGlyph(
                            recByPos = recByPos,
                            showSpare = state.monitoringConfig.spareEnabled,
                            modifier = Modifier.width(74.dp).height(132.dp),
                        )
                        recByPos[TirePosition.FR]?.let { rec ->
                            WheelCard(
                                rec = rec,
                                reading = state.readings[TirePosition.FR],
                                pressureUnit = pUnit,
                                tempUnit = tUnit,
                                nowMs = nowMs,
                                onTapUnmapped = { onOpenManualAdd(TirePosition.FR) },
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
                                pressureUnit = pUnit,
                                tempUnit = tUnit,
                                nowMs = nowMs,
                                onTapUnmapped = { onOpenManualAdd(TirePosition.RL) },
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
                                pressureUnit = pUnit,
                                tempUnit = tUnit,
                                nowMs = nowMs,
                                onTapUnmapped = { onOpenManualAdd(TirePosition.RR) },
                                modifier = Modifier.weight(1f),
                            )
                        } ?: Spacer(modifier = Modifier.weight(1f))
                    }
                    // Dedicated Spare / Stepney Card
                    if (state.monitoringConfig.spareEnabled) {
                        recByPos[TirePosition.SPARE]?.let { spareRec ->
                            WheelCard(
                                rec = spareRec,
                                reading = state.readings[TirePosition.SPARE],
                                pressureUnit = pUnit,
                                tempUnit = tUnit,
                                nowMs = nowMs,
                                titleOverride = "SP · SPARE / STEPNEY${if (state.monitoringConfig.isSpaceSaverSpare) " (DONUT)" else ""}",
                                onTapUnmapped = { onOpenManualAdd(TirePosition.SPARE) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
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
    pressureUnit: TpmsPressureUnit,
    tempUnit: TpmsTempUnit,
    nowMs: Long,
    titleOverride: String? = null,
    onTapUnmapped: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val shownReading = reading?.takeIf { rec.isMapped || it.sourceLabel != "BLE-ADV" }
    val isNeutralEmpty = shownReading == null && (!rec.isMapped || rec.isPaused)
    val accent = when {
        isNeutralEmpty -> GunmetalMuted
        rec.severity == WheelActionSeverity.OK -> TelemetryEmerald
        rec.severity == WheelActionSeverity.ADJUST -> AmberWarning
        rec.severity == WheelActionSeverity.WARNING -> AmberWarning
        else -> CrimsonRedline
    }
    Surface(
        onClick = { if (shownReading == null && !rec.isMapped) onTapUnmapped?.invoke() },
        enabled = shownReading == null && !rec.isMapped && onTapUnmapped != null,
        color = ElevatedPanel,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (shownReading != null) accent.copy(alpha = 0.7f) else HairlineDivider),
        modifier = modifier.testTag("tpms_wheel_${rec.position.shortLabel}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    titleOverride ?: rec.position.shortLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (rec.position.isSpare) AmberWarning else PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    if (shownReading != null) formatTpmsTemp(shownReading.temperatureC, tempUnit) else "--",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (rec.tempWarning) CrimsonRedline else GunmetalMuted,
                )
            }
            Text(
                text = shownReading?.let { formatTpmsPressure(it.pressurePsi, pressureUnit) } ?: "--.-",
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                color = if (shownReading != null) accent else GunmetalMuted,
                maxLines = 1,
            )
            if (shownReading != null) {
                Text(
                    text = TpmsUnitConverter.formatSecondaryPressures(shownReading.pressurePsi, pressureUnit),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Target ${formatTpmsPressure(rec.targetPsi, pressureUnit)}",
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
            val footerParts = buildList {
                shownReading?.batteryPct?.let { add("Batt $it%${if (rec.lowBatteryWarning) " LOW" else ""}") }
                if (shownReading != null && shownReading.sourceLabel != "SIM") add(formatTpmsAge(shownReading.timestampMs, nowMs))
                if (shownReading?.decoderUsed?.isNotEmpty() == true) add(shownReading.decoderUsed)
                if (shownReading == null && !rec.isMapped && onTapUnmapped != null) add("Tap to map")
            }
            if (footerParts.isNotEmpty()) {
                Text(
                    text = footerParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (rec.lowBatteryWarning) CrimsonRedline else GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ChassisTopDownGlyph(
    recByPos: Map<TirePosition, WheelRecommendation>,
    showSpare: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        fun wheelColor(pos: TirePosition): Color {
            val rec = recByPos[pos] ?: return GunmetalMuted
            if (rec.actualPsi == null && (!rec.isMapped || rec.isPaused)) return GunmetalMuted
            return when (rec.severity) {
                WheelActionSeverity.OK -> TelemetryEmerald
                WheelActionSeverity.ADJUST, WheelActionSeverity.WARNING -> AmberWarning
                WheelActionSeverity.CRITICAL -> CrimsonRedline
            }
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
        // 4 road tires
        val tw = w * 0.16f
        val th = h * 0.21f
        drawRoundRect(wheelColor(TirePosition.FL), Offset(0f, h * 0.14f), Size(tw, th), CornerRadius(6f, 6f))
        drawRoundRect(wheelColor(TirePosition.FR), Offset(w - tw, h * 0.14f), Size(tw, th), CornerRadius(6f, 6f))
        drawRoundRect(wheelColor(TirePosition.RL), Offset(0f, h * 0.65f), Size(tw, th), CornerRadius(6f, 6f))
        drawRoundRect(wheelColor(TirePosition.RR), Offset(w - tw, h * 0.65f), Size(tw, th), CornerRadius(6f, 6f))
        // Stepney / Spare wheel bay inside trunk
        if (showSpare) {
            drawCircle(
                color = wheelColor(TirePosition.SPARE).copy(alpha = 0.25f),
                radius = w * 0.19f,
                center = Offset(w * 0.5f, h * 0.77f),
            )
            drawCircle(
                color = wheelColor(TirePosition.SPARE),
                radius = w * 0.19f,
                center = Offset(w * 0.5f, h * 0.77f),
                style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))),
            )
        }
    }
}

@Composable
private fun WeightAndCalcTab(
    config: TireLoadConfig,
    monitoringConfig: TpmsMonitoringConfig,
    obdVehicleContext: com.example.openobd.domain.tpms.TpmsObdVehicleContext,
    isSyncingObd: Boolean,
    breakdown: TireLoadCalculationBreakdown,
    onUpdateConfig: (TireLoadConfig) -> Unit,
    onUpdateMonitoringConfig: (TpmsMonitoringConfig) -> Unit,
    onSyncObdVehicle: () -> Unit,
    onOpenSaveCarDialog: () -> Unit,
) {
    val pUnit = monitoringConfig.pressureUnit
    val tUnit = monitoringConfig.tempUnit
    val mUnit = monitoringConfig.massUnit
    val vUnit = monitoringConfig.volumeUnit
    val formattedSteps = remember(config, breakdown, monitoringConfig) {
        TirePressureCalculator.formatCalculationSteps(config, breakdown, monitoringConfig)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("tpms_calc_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            WorldwideUnitQuickBar(
                config = monitoringConfig,
                onUpdateConfig = onUpdateMonitoringConfig,
            )
        }

        item {
            ObdVehicleDetailsCard(
                context = obdVehicleContext,
                loadConfig = config,
                monitoringConfig = monitoringConfig,
                isSyncing = isSyncingObd,
                onSyncObd = onSyncObdVehicle,
                onEditCarDetails = onOpenSaveCarDialog,
            )
        }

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
                                    formatTpmsPressure(breakdown.recommendedFrontPsi, pUnit),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                    color = if (breakdown.isFrontOverloaded) CrimsonRedline else TelemetryEmerald,
                                )
                                Text(
                                    TpmsUnitConverter.formatSecondaryPressures(breakdown.recommendedFrontPsi, pUnit),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                    color = GunmetalMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${TpmsUnitConverter.formatMass(breakdown.perWheelFrontKg, mUnit)}/tire",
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
                                    formatTpmsPressure(breakdown.recommendedRearPsi, pUnit),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                    color = if (breakdown.isRearOverloaded) CrimsonRedline else OfficialCyan,
                                )
                                Text(
                                    TpmsUnitConverter.formatSecondaryPressures(breakdown.recommendedRearPsi, pUnit),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                    color = GunmetalMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${TpmsUnitConverter.formatMass(breakdown.perWheelRearKg, mUnit)}/tire",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SteelSilver,
                                )
                            }
                        }
                    }
                    Text(
                        "Total: ${TpmsUnitConverter.formatMass(breakdown.totalVehicleMassKg, mUnit)} · Fuel ${TpmsUnitConverter.formatMass(breakdown.fuelMassKg, mUnit)} · Pax ${TpmsUnitConverter.formatMass(breakdown.passengerMassKg, mUnit)} · Cargo/Roof ${TpmsUnitConverter.formatMass(breakdown.cargoAndRoofMassKg, mUnit)}",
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
                    Text("VEHICLE, TIRE SPEC & PLACARD", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericDraftTextField(
                            value = TpmsUnitConverter.fromKg(config.curbWeightKg, mUnit),
                            syncKey = mUnit,
                            allowDecimal = false,
                            format = { it.toInt().toString() },
                            onValidNumber = { entered ->
                                onUpdateConfig(config.copy(curbWeightKg = TpmsUnitConverter.toKg(entered, mUnit).coerceIn(600.0, 4500.0)))
                            },
                            label = "Curb (${mUnit.shortUnit})",
                            modifier = Modifier.weight(1f).testTag("tpms_curb_weight_input"),
                        )
                        NumericDraftTextField(
                            value = TpmsUnitConverter.fromPsi(config.placardFrontPsi, pUnit),
                            syncKey = pUnit,
                            allowDecimal = true,
                            format = { TpmsUnitConverter.formatPressureValueOnly(TpmsUnitConverter.toPsi(it, pUnit), pUnit) },
                            onValidNumber = { entered ->
                                onUpdateConfig(config.copy(placardFrontPsi = TpmsUnitConverter.toPsi(entered, pUnit).coerceIn(20.0, 80.0)))
                            },
                            label = "Front (${pUnit.shortUnit})",
                            modifier = Modifier.weight(1f).testTag("tpms_front_placard_input"),
                        )
                        NumericDraftTextField(
                            value = TpmsUnitConverter.fromPsi(config.placardRearPsi, pUnit),
                            syncKey = pUnit,
                            allowDecimal = true,
                            format = { TpmsUnitConverter.formatPressureValueOnly(TpmsUnitConverter.toPsi(it, pUnit), pUnit) },
                            onValidNumber = { entered ->
                                onUpdateConfig(config.copy(placardRearPsi = TpmsUnitConverter.toPsi(entered, pUnit).coerceIn(20.0, 80.0)))
                            },
                            label = "Rear (${pUnit.shortUnit})",
                            modifier = Modifier.weight(1f).testTag("tpms_rear_placard_input"),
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
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericDraftTextField(
                            value = config.tireLoadIndex.toDouble(),
                            syncKey = "load_index",
                            allowDecimal = false,
                            format = { it.toInt().toString() },
                            onValidNumber = { entered ->
                                onUpdateConfig(config.copy(tireLoadIndex = entered.toInt().coerceIn(82, 120)))
                            },
                            label = "Load Index",
                            modifier = Modifier.weight(1f).testTag("tpms_load_index_input"),
                        )
                        NumericDraftTextField(
                            value = TpmsUnitConverter.fromPsi(config.maxSidewallColdPsi, pUnit),
                            syncKey = pUnit,
                            allowDecimal = true,
                            format = { TpmsUnitConverter.formatPressureValueOnly(TpmsUnitConverter.toPsi(it, pUnit), pUnit) },
                            onValidNumber = { entered ->
                                onUpdateConfig(config.copy(maxSidewallColdPsi = TpmsUnitConverter.toPsi(entered, pUnit).coerceIn(32.0, 80.0)))
                            },
                            label = "Max Cold (${pUnit.shortUnit})",
                            modifier = Modifier.weight(1f).testTag("tpms_max_cold_input"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.tireSizeCode,
                            onValueChange = { onUpdateConfig(config.copy(tireSizeCode = it.uppercase(Locale.US))) },
                            label = { Text("Tire Size") },
                            placeholder = { Text("205/55 R16") },
                            singleLine = true,
                            colors = openObdTextFieldColors(),
                            modifier = Modifier.weight(1.3f).testTag("tpms_tire_size_input"),
                        )
                        NullableNumericDraftTextField(
                            value = config.measuredTreadDepthMm,
                            format = { "%.1f".format(Locale.US, it) },
                            onValidNumber = { parsed ->
                                onUpdateConfig(config.copy(measuredTreadDepthMm = parsed?.coerceIn(0.0, 14.0)))
                            },
                            label = "Tread (mm)",
                            placeholder = "e.g. 5.0",
                            modifier = Modifier.weight(1f).testTag("tpms_tread_depth_input"),
                        )
                    }
                    Text("Speed Rating (${config.speedRating.maxKmh} km/h / ${config.speedRating.maxMph} mph)", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TireSpeedRating.entries.forEach { sr ->
                            FilterChip(
                                selected = config.speedRating == sr,
                                onClick = { onUpdateConfig(config.copy(speedRating = sr)) },
                                label = { Text("${sr.code} (${sr.maxKmh})", maxLines = 1) },
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Nitrogen Filled Tires (N₂)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            Text("Reduces moisture expansion & notes stability in thermal alerts", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                        }
                        Switch(
                            checked = config.nitrogenFilled,
                            onCheckedChange = { onUpdateConfig(config.copy(nitrogenFilled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = TelemetryEmerald),
                            modifier = Modifier.testTag("tpms_nitrogen_switch"),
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
                                modifier = Modifier.height(48.dp),
                            )
                        }
                    }

                    if (config.fuelType != TpmsFuelType.EV) {
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Fuel Level (${config.fuelFillPct}% of ${TpmsUnitConverter.formatVolume(config.fuelTankLiters, vUnit)})", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                Text(TpmsUnitConverter.formatMass(breakdown.fuelMassKg, mUnit), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = AmberWarning)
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
                            Text("${TpmsUnitConverter.formatMass(config.avgPassengerKg, mUnit)} avg · ${TpmsUnitConverter.formatMass(breakdown.passengerMassKg, mUnit)} total", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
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
                            Text(TpmsUnitConverter.formatMass(config.cargoKg, mUnit), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = OfficialCyan)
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
                            Text(TpmsUnitConverter.formatMass(config.roofLoadKg, mUnit), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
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
                            Text(formatTpmsTemp(config.ambientTempC, tUnit), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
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
                            Text("Adds +${TpmsUnitConverter.formatPressure(3.5, pUnit)} warm allowance so hot tires aren't under-filled", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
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
                    formattedSteps.forEach { step ->
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (step.startsWith("⚠")) AmberWarning else SteelSilver,
                        )
                    }
                }
            }
        }

        // Worldwide Interactive Unit Converter & Tire Spec Decoder
        item {
            WorldwideUnitConverterCard(
                monitoringConfig = monitoringConfig,
                loadConfig = config,
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SensorsAndSpecTab(
    state: TpmsUiState,
    onSwapWheels: (TirePosition, TirePosition) -> Unit,
    onUpdateMonitoringConfig: (TpmsMonitoringConfig) -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupJson: (String) -> Boolean,
    onProbeObd: () -> Unit,
    isObdConnected: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Tire Rotation / Position Swap (incl. Stepney)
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
                        Text("TIRE ROTATION / STEPNEY SWAP", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = PureWhite)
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
                    if (state.monitoringConfig.spareEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TirePosition.ROAD_WHEELS.forEach { wheel ->
                                OutlinedButton(
                                    onClick = { onSwapWheels(TirePosition.SPARE, wheel) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.height(48.dp).testTag("tpms_rotate_sp_${wheel.shortLabel}"),
                                ) {
                                    Text("SP ↔ ${wheel.shortLabel}", color = AmberWarning, maxLines = 1)
                                }
                            }
                        }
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

        // Monitoring Rules & Stepney Config
        item {
            MonitoringRulesCard(
                config = state.monitoringConfig,
                onUpdateConfig = onUpdateMonitoringConfig,
            )
        }

        // AES-256 Storage & JSON Backup/Restore
        item {
            SecureBackupCard(
                savedCount = state.savedSensors.size,
                isEncrypted = state.isStorageEncrypted,
                onExportBackupJson = onExportBackupJson,
                onImportBackupJson = onImportBackupJson,
            )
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
                    Text("SUPPORTED BLE & OPEN-HARDWARE FORMATS", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                    Text("• 16–18B BR / SYST / Jansite / S2 (LE Pa & °C×100, incl. Android stripped frames & SPARE 0x84/0x05)", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    Text("• 7–15B Big-Endian valve clones (Treel, Sensy, JK-TPMS, 70mai, kPa×10)", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    Text("• 6–10B Compact generic payloads ([pos, pHi, pLo, temp+40, batt, flags])", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                    Text("• ESP32-TPMS JSON: {\"pos\":\"SPARE\",\"psi\":36.0,\"t\":26.0,\"bat\":92}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = TelemetryEmerald)
                    Text("• CSV/KV Stream: FL,33.4,26.0,92  or  POS=STEPNEY;KPA=248;T=25", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                    Text("• OBD-II Probe: Scans UDS headers 7E0 / 726 / 750 / 7C0 / 730 (4- or 5-wheel replies).", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                }
            }
        }

        // Raw RX Packet Log (includes GATT service/characteristic table & live notifications)
        if (state.rawLogLines.isNotEmpty()) {
            item {
                val rawLogClipboard = LocalClipboardManager.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "RAW TPMS & GATT LOG (${state.rawLogLines.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = GunmetalMuted,
                    )
                    TextButton(
                        onClick = {
                            copyTpmsTextSafely(rawLogClipboard, state.rawLogLines.joinToString("\n"))
                        },
                        modifier = Modifier.height(48.dp).testTag("tpms_copy_raw_log"),
                    ) {
                        Icon(Icons.Filled.ContentCopy, "Copy TPMS GATT log", tint = OfficialCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Log", color = OfficialCyan)
                    }
                }
            }
            items(state.rawLogLines.takeLast(60).reversed()) { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = SteelSilver,
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun NumericDraftTextField(
    value: Double,
    syncKey: Any,
    allowDecimal: Boolean,
    format: (Double) -> String,
    onValidNumber: (Double) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    var draft by remember(syncKey) { mutableStateOf(format(value)) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value, syncKey, isFocused) {
        if (!isFocused) {
            val formatted = format(value)
            if (draft != formatted) draft = formatted
        }
    }

    OutlinedTextField(
        value = draft,
        onValueChange = { raw ->
            val sanitized = sanitizeNumericInput(raw, allowDecimal)
            draft = sanitized
            sanitized.toDoubleOrNull()?.let { num ->
                if (num.isFinite() && num > 0.0) {
                    onValidNumber(num)
                }
            }
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
        ),
        singleLine = true,
        colors = openObdTextFieldColors(),
        modifier = modifier.onFocusChanged { focusState ->
            val focusedNow = focusState.isFocused
            if (isFocused && !focusedNow) {
                val parsed = draft.toDoubleOrNull()
                if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                    onValidNumber(parsed)
                }
                draft = format(value)
            }
            isFocused = focusedNow
        },
    )
}

@Composable
private fun NullableNumericDraftTextField(
    value: Double?,
    format: (Double) -> String,
    onValidNumber: (Double?) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf(value?.let(format).orEmpty()) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            val formatted = value?.let(format).orEmpty()
            if (draft != formatted) draft = formatted
        }
    }

    OutlinedTextField(
        value = draft,
        onValueChange = { raw ->
            val sanitized = sanitizeNumericInput(raw, allowDecimal = true)
            draft = sanitized
            when {
                sanitized.isEmpty() -> onValidNumber(null)
                else -> sanitized.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }?.let(onValidNumber)
            }
        },
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        colors = openObdTextFieldColors(),
        modifier = modifier.onFocusChanged { focusState ->
            val focusedNow = focusState.isFocused
            if (isFocused && !focusedNow) {
                draft = value?.let(format).orEmpty()
            }
            isFocused = focusedNow
        },
    )
}

private fun sanitizeNumericInput(raw: String, allowDecimal: Boolean): String {
    if (!allowDecimal) return raw.filter { it.isDigit() }
    val out = StringBuilder(raw.length)
    var seenDot = false
    for (ch in raw) {
        when {
            ch.isDigit() -> out.append(ch)
            ch == '.' && !seenDot -> {
                seenDot = true
                out.append(ch)
            }
        }
    }
    return out.toString()
}
