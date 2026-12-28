package com.example.openobd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Whatshot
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.alerts.TriggeredTelemetryAlert
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.ui.alerts.TelemetryAlertHudBanner
import com.example.openobd.ui.cockpit.CockpitLayoutResolver
import com.example.openobd.domain.anomaly.RollingTrendPoint
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dashboard.DashboardPreset
import com.example.openobd.domain.dashboard.GaugeSkinTheme
import com.example.openobd.domain.dashboard.GaugeTileStyle
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.obd.AllUnitsSensorReport
import com.example.openobd.domain.obd.DtcDatabase
import com.example.openobd.domain.obd.DpfHealthLevel
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcCleanupOutcome
import com.example.openobd.domain.obd.DtcCleanupReport
import com.example.openobd.domain.obd.DtcMode
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.SimulatorScenario
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.ui.components.AnomalyBannerCard
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.FuelEconomyTripCard
import com.example.openobd.ui.components.LocalGaugeSkin
import com.example.openobd.ui.components.MiniArcGaugeTile
import com.example.openobd.ui.components.PrimaryTelemetryHeroGauge
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.dyno.PowerEstimationMode
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.ui.components.LivePowerTorqueChartCard
import com.example.openobd.ui.components.RollingTelemetryChartCard
import com.example.openobd.ui.components.SectionHeader
import com.example.openobd.ui.components.ShiftLightStrip
import com.example.openobd.ui.components.StatusPill
import com.example.openobd.ui.components.TelemetryBarTile
import com.example.openobd.ui.components.toPalette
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

@Composable
fun LiveDashboardScreen(
    connection: ConnectionUiState,
    snapshot: VehicleHealthSnapshot?,
    anomalies: List<AnomalyAlert>,
    dtcs: List<DtcRecord>,
    isBusyDtc: Boolean,
    unitSystem: UnitSystem,
    onSetUnitSystem: (UnitSystem) -> Unit,
    dashboardLayout: DashboardLayoutConfig,
    sessionPeaks: Map<TelemetryMetric, Double>,
    fuelEconomy: FuelEconomySnapshot,
    rollingTrends: List<RollingTrendPoint>,
    onClearRollingTrends: () -> Unit,
    ecuInfo: EcuDeepInfo?,
    cleanupReport: DtcCleanupReport?,
    dtcClearLocked: Boolean,
    onOpenEcuScreen: () -> Unit,
    onOpenTerminal: (startOnFlashTab: Boolean) -> Unit,
    onResetTripEconomy: () -> Unit,
    onOpenDragSuite: () -> Unit,
    onOpenDyno: () -> Unit = {},
    onOpenGForceScreen: () -> Unit = {},
    gForcePeakBadge: String? = null,
    onOpenEgtScreen: () -> Unit = {},
    egtPeakBadge: String? = null,
    onOpenTrackExportSheet: () -> Unit = {},
    onOpenAcousticScreen: () -> Unit = {},
    acousticBadge: String? = null,
    onOpenCockpit: () -> Unit = {},
    onOpenWiringScreen: () -> Unit = {},
    livePowerSamples: List<LivePowerSample> = emptyList(),
    livePowerPeak: LivePowerPeakSummary = LivePowerPeakSummary(),
    dynoConfig: DynoVehicleConfig = DynoVehicleConfig.DEFAULT,
    livePowerFuelProfile: PowerFuelProfile = PowerFuelProfile.GASOLINE,
    livePowerMode: PowerEstimationMode = PowerEstimationMode.MAF_RPM,
    onSelectLivePowerFuelProfile: (PowerFuelProfile) -> Unit = {},
    onSelectLivePowerMode: (PowerEstimationMode) -> Unit = {},
    onUpdateVehicleWeightKg: (Double) -> Unit = {},
    onResetLivePowerChart: () -> Unit = {},
    onOpenFullScan: () -> Unit = {},
    allSensorsReport: AllUnitsSensorReport? = null,
    onOpenAllSensors: () -> Unit = {},
    onOpenDtcDatabase: (String) -> Unit = {},
    dpfSnapshot: DpfSnapshot? = null,
    onOpenDpfScreen: () -> Unit = {},
    onOpenBatteryTester: () -> Unit = {},
    onOpenTpmsScreen: () -> Unit = {},
    batteryBadgeText: String? = null,
    onOpenProSuite: () -> Unit = {},
    onOpenHondaSuite: (String) -> Unit = {},
    onOpenObdbBrowser: () -> Unit = {},
    onOpenOpendbc: () -> Unit = {},
    onOpenCaruspex: () -> Unit = {},
    onOpenMotorsportDtc: () -> Unit = {},
    onOpenPerfHub: () -> Unit = {},
    onOpenVehicle360: () -> Unit = {},
    onOpenOneClickDiag: () -> Unit = {},
    simpleMode: Boolean = true,
    onToggleSimpleMode: () -> Unit = {},
    onOpenToolHub: () -> Unit = {},
    openCustomizerRequestCount: Int = 0,
    onOpenCustomizerRequestConsumed: () -> Unit = {},
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    onLockScreen: () -> Unit = {},
    activeCustomAlerts: List<TriggeredTelemetryAlert> = emptyList(),
    alertMasterMute: Boolean = false,
    alertVisualPulse: Boolean = true,
    onOpenAlertsScreen: () -> Unit = {},
    onToggleAlertsMute: () -> Unit = {},
    onApplyPreset: (DashboardPreset) -> Unit,
    onSetHeroMetric: (TelemetryMetric) -> Unit,
    onSetSecondaryLeft: (TelemetryMetric) -> Unit,
    onSetSecondaryRight: (TelemetryMetric) -> Unit,
    onSetTileStyle: (GaugeTileStyle) -> Unit,
    onSetSkinTheme: (GaugeSkinTheme) -> Unit,
    onSetShowShiftLights: (Boolean) -> Unit,
    onSetRedlineConfig: (maxRpm: Int, redlineRpm: Int) -> Unit,
    onMovePinnedMetric: (fromIndex: Int, toIndex: Int) -> Unit,
    onTogglePinnedMetric: (TelemetryMetric) -> Unit,
    onResetDashboardLayout: () -> Unit,
    onResetSessionPeaks: () -> Unit,
    onSelectScenario: (SimulatorScenario) -> Unit,
    onDiagnoseAnomaly: (AnomalyAlert) -> Unit,
    onRefreshDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    onSaveScan: () -> Unit,
    onShareReport: () -> Unit,
    sessionSampleCount: Int = 0,
    onExportSession: (com.example.openobd.domain.export.SessionExportFormat) -> Unit = {},
    onOpenPartCamera: () -> Unit,
    onGoToScanner: () -> Unit,
    onStartSimulator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showClearDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showCustomizerSheet by remember { mutableStateOf(false) }
    LaunchedEffect(openCustomizerRequestCount) {
        if (openCustomizerRequestCount > 0) {
            showCustomizerSheet = true
            onOpenCustomizerRequestConsumed()
        }
    }
    var isEditingLayout by remember { mutableStateOf(false) }
    var forceFullFeed by remember { mutableStateOf(false) }
    var selectedDtcFilter by remember { mutableStateOf<DtcMode?>(null) }

    val isConnected = connection.state == ConnectionState.CONNECTED
    val isSimulator = connection.activeDevice?.transportType == TransportType.SIMULATOR
    val usesAtrvFallback = connection.initReport?.usesAtrvFallback == true

    val heroFormatted = dashboardLayout.heroMetric.formatMetric(
        snapshot = snapshot,
        unitSystem = unitSystem,
        peakRaw = sessionPeaks[dashboardLayout.heroMetric],
        usesAtrvFallback = usesAtrvFallback,
        maxRpmOverride = dashboardLayout.maxRpm,
        redlineRpmOverride = dashboardLayout.redlineRpm,
        fuelEconomy = fuelEconomy,
    )
    val leftFormatted = dashboardLayout.heroSecondaryLeft.formatMetric(
        snapshot = snapshot,
        unitSystem = unitSystem,
        peakRaw = sessionPeaks[dashboardLayout.heroSecondaryLeft],
        usesAtrvFallback = usesAtrvFallback,
        maxRpmOverride = dashboardLayout.maxRpm,
        redlineRpmOverride = dashboardLayout.redlineRpm,
        fuelEconomy = fuelEconomy,
    )
    val rightFormatted = dashboardLayout.heroSecondaryRight.formatMetric(
        snapshot = snapshot,
        unitSystem = unitSystem,
        peakRaw = sessionPeaks[dashboardLayout.heroSecondaryRight],
        usesAtrvFallback = usesAtrvFallback,
        maxRpmOverride = dashboardLayout.maxRpm,
        redlineRpmOverride = dashboardLayout.redlineRpm,
        fuelEconomy = fuelEconomy,
    )

    val skinPalette = remember(dashboardLayout.skinTheme) { dashboardLayout.skinTheme.toPalette() }

    CompositionLocalProvider(LocalGaugeSkin provides skinPalette) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(skinPalette.screenBg),
    ) {
        val availableWidthDp = maxWidth.value
        val availableHeightDp = maxHeight.value
        val tabletMode = TabletDashboardLayoutResolver.resolveMode(availableWidthDp, availableHeightDp)
        val pidGridColumns = CockpitLayoutResolver.dashboardGridColumns(availableWidthDp)
        val isWideTablet = tabletMode != TabletDashboardMode.PHONE_FEED

        val pinnedFormatted = remember(
            dashboardLayout,
            snapshot,
            unitSystem,
            sessionPeaks,
            usesAtrvFallback,
            fuelEconomy,
        ) {
            dashboardLayout.pinnedMetrics.distinct().map { metric ->
                metric.formatMetric(
                    snapshot = snapshot,
                    unitSystem = unitSystem,
                    peakRaw = sessionPeaks[metric],
                    usesAtrvFallback = usesAtrvFallback,
                    maxRpmOverride = dashboardLayout.maxRpm,
                    redlineRpmOverride = dashboardLayout.redlineRpm,
                    fuelEconomy = fuelEconomy,
                )
            }
        }

        if (isWideTablet && !forceFullFeed) {
            TabletOneScreenDashboard(
                mode = tabletMode,
                availableWidthDp = availableWidthDp,
                connection = connection,
                snapshot = snapshot,
                unitSystem = unitSystem,
                dashboardLayout = dashboardLayout,
                heroFormatted = heroFormatted,
                leftFormatted = leftFormatted,
                rightFormatted = rightFormatted,
                pinnedFormatted = pinnedFormatted,
                rollingTrends = rollingTrends,
                livePowerSamples = livePowerSamples,
                livePowerPeak = livePowerPeak,
                fuelEconomy = fuelEconomy,
                anomalies = anomalies,
                activeCustomAlerts = activeCustomAlerts,
                dtcCount = dtcs.size,
                gForcePeakBadge = gForcePeakBadge,
                egtPeakBadge = egtPeakBadge,
                acousticBadge = acousticBadge,
                palette = skinPalette,
                onToggleUnits = {
                    val next = if (unitSystem == UnitSystem.METRIC) UnitSystem.IMPERIAL else UnitSystem.METRIC
                    onSetUnitSystem(next)
                },
                onSwitchToFullFeed = { forceFullFeed = true },
                onOpenCustomizer = { showCustomizerSheet = true },
                onOpenCockpit = onOpenCockpit,
                onOpenAlertsScreen = onOpenAlertsScreen,
                onOpenPartCamera = onOpenPartCamera,
                onOpenExport = { showExportDialog = true },
                onClearRollingTrends = onClearRollingTrends,
                onResetTripEconomy = onResetTripEconomy,
                onPromoteHero = onSetHeroMetric,
                onOpenDyno = onOpenDyno,
                onOpenDragSuite = onOpenDragSuite,
                onOpenGForce = onOpenGForceScreen,
                onOpenEgt = onOpenEgtScreen,
                onOpenTpms = onOpenTpmsScreen,
                onOpenAcoustics = onOpenAcousticScreen,
                onOpenBattery = onOpenBatteryTester,
                onOpenFullScan = onOpenFullScan,
                onOpenHondaSuite = { onOpenHondaSuite(dtcs.firstOrNull()?.code.orEmpty()) },
                onOpenObdbBrowser = onOpenObdbBrowser,
                onOpenOpendbc = onOpenOpendbc,
                onOpenCaruspex = onOpenCaruspex,
                onOpenMotorsportDtc = onOpenMotorsportDtc,
                onOpenPerfHub = onOpenPerfHub,
                onOpenVehicle360 = onOpenVehicle360,
                onOpenOneClickDiag = onOpenOneClickDiag,
                onOpenEcuScreen = onOpenEcuScreen,
                onClearDtcs = onClearDtcs,
                dtcClearLocked = dtcClearLocked,
                simpleMode = simpleMode,
                onToggleSimpleMode = onToggleSimpleMode,
                onOpenToolHub = onOpenToolHub,
                isFullScreen = isFullScreen,
                onToggleFullScreen = onToggleFullScreen,
                onLockScreen = onLockScreen,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            if (isWideTablet && forceFullFeed) {
                BackHandler { forceFullFeed = false }
            }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header Bar
        item {
            if (!connection.linkHealth.status.isHealthyLive) {
                com.example.openobd.ui.components.VehicleLinkStatusBanner(
                    health = connection.linkHealth,
                    compact = isSimulator,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "LIVE TELEMETRY",
                        style = MaterialTheme.typography.headlineLarge,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    StatusPill(
                        label = when (connection.linkHealth.status) {
                            com.example.openobd.domain.transport.VehicleLinkStatus.LIVE_VEHICLE -> "LIVE"
                            com.example.openobd.domain.transport.VehicleLinkStatus.VEHICLE_UNAVAILABLE -> "NO ECU"
                            com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTION_LOST -> "LOST"
                            com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTION_FAILED,
                            com.example.openobd.domain.transport.VehicleLinkStatus.DISCOVERY_FAILED,
                            -> "ERR"
                            com.example.openobd.domain.transport.VehicleLinkStatus.SIMULATOR_MODE -> "SIM"
                            com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTING -> "CONN"
                            com.example.openobd.domain.transport.VehicleLinkStatus.DISCONNECTED -> "IDLE"
                        },
                        color = when (connection.linkHealth.status) {
                            com.example.openobd.domain.transport.VehicleLinkStatus.LIVE_VEHICLE -> TelemetryEmerald
                            com.example.openobd.domain.transport.VehicleLinkStatus.VEHICLE_UNAVAILABLE -> AmberWarning
                            com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTION_LOST,
                            com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTION_FAILED,
                            com.example.openobd.domain.transport.VehicleLinkStatus.DISCOVERY_FAILED,
                            -> CrimsonRedline
                            com.example.openobd.domain.transport.VehicleLinkStatus.SIMULATOR_MODE,
                            com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTING,
                            -> OfficialCyan
                            com.example.openobd.domain.transport.VehicleLinkStatus.DISCONNECTED -> GunmetalMuted
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = connection.activeDevice?.name ?: "No adapter connected",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isWideTablet) {
                            TextButton(
                                onClick = { forceFullFeed = false },
                                modifier = Modifier.testTag("tablet_return_one_screen_button"),
                            ) {
                                Text("ONE-SCREEN", color = OfficialCyan, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                            }
                            IconButton(
                                onClick = onOpenCockpit,
                                modifier = Modifier.testTag("dashboard_cockpit_header_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Dashboard,
                                    contentDescription = "Open fullscreen drive cockpit",
                                    tint = OfficialCyan,
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenAlertsScreen,
                            modifier = Modifier.testTag("dashboard_alerts_header_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = "Configure audio/visual alert thresholds",
                                tint = if (activeCustomAlerts.isNotEmpty()) CrimsonRedline else AmberWarning,
                            )
                        }
                        IconButton(
                            onClick = onOpenDragSuite,
                            modifier = Modifier.testTag("dashboard_open_drag_button"),
                        ) {
                            Icon(Icons.Filled.Timer, contentDescription = "Open drag timing suite", tint = AmberWarning)
                        }
                        IconButton(
                            onClick = { showCustomizerSheet = true },
                            modifier = Modifier.testTag("dashboard_customize_button"),
                        ) {
                            Icon(Icons.Filled.DashboardCustomize, contentDescription = "Customize gauge layout", tint = OfficialCyan)
                        }
                        IconButton(
                            onClick = onOpenPartCamera,
                            modifier = Modifier.testTag("dashboard_scan_part_button"),
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Scan broken part", tint = SteelSilver)
                        }
                        IconButton(
                            onClick = { showExportDialog = true },
                            modifier = Modifier.testTag("dashboard_share_report_button"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Export session log or report", tint = SteelSilver)
                        }
                    }
                }
            }
        }

        // Pulsing Visual Alert HUD (shown immediately whenever a custom threshold is breached)
        if (activeCustomAlerts.isNotEmpty()) {
            item {
                TelemetryAlertHudBanner(
                    activeAlerts = activeCustomAlerts,
                    unitSystem = unitSystem,
                    masterMute = alertMasterMute,
                    visualPulseEnabled = alertVisualPulse,
                    onToggleMute = onToggleAlertsMute,
                    onConfigure = onOpenAlertsScreen,
                )
            }
        }

        // Racing Telemetry Preset & Quick Edit Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DashboardPreset.entries.forEach { preset ->
                    val selected = dashboardLayout.activePresetId == preset.id
                    FilterChip(
                        selected = selected,
                        onClick = { onApplyPreset(preset) },
                        label = {
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        },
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
                        modifier = Modifier.testTag("quick_preset_${preset.id}"),
                    )
                }
                FilterChip(
                    selected = isEditingLayout,
                    onClick = { isEditingLayout = !isEditingLayout },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isEditingLayout) Icons.Filled.Check else Icons.Filled.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(if (isEditingLayout) "Done" else "Reorder", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                        selectedLabelColor = OfficialCyan,
                        selectedLeadingIconColor = OfficialCyan,
                        containerColor = CarbonSurface,
                        labelColor = SteelSilver,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isEditingLayout,
                        borderColor = HairlineDivider,
                        selectedBorderColor = OfficialCyan,
                    ),
                    modifier = Modifier.testTag("toggle_edit_layout_chip"),
                )
                if (sessionPeaks.isNotEmpty()) {
                    FilterChip(
                        selected = false,
                        onClick = onResetSessionPeaks,
                        label = { Text("Reset Peaks", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CarbonSurface,
                            labelColor = AmberWarning,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = AmberWarning.copy(alpha = 0.45f),
                            selectedBorderColor = AmberWarning,
                        ),
                        modifier = Modifier.testTag("reset_peaks_chip"),
                    )
                }
            }
        }

        // One-Tap Gauge Skin Switcher Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SKIN",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = skinPalette.textMuted,
                    modifier = Modifier.padding(end = 2.dp),
                )
                GaugeSkinTheme.entries.forEach { skinTheme ->
                    val preview = skinTheme.toPalette()
                    val selected = dashboardLayout.skinTheme == skinTheme
                    FilterChip(
                        selected = selected,
                        onClick = { onSetSkinTheme(skinTheme) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(preview.primaryAccent),
                            )
                        },
                        label = {
                            Text(
                                text = skinTheme.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = preview.cardSurface,
                            selectedLabelColor = preview.textPrimary,
                            containerColor = skinPalette.cardSurface,
                            labelColor = skinPalette.textMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = skinPalette.border,
                            selectedBorderColor = preview.primaryAccent,
                        ),
                        modifier = Modifier.testTag("skin_chip_${skinTheme.id}"),
                    )
                }
            }
        }

        // One-Tap Global Units Toggle Row (syncs across all gauges, charts, fuel & drag screens)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "UNITS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = skinPalette.textMuted,
                    modifier = Modifier.padding(end = 2.dp),
                )
                UnitSystem.entries.forEach { unit ->
                    val selected = unitSystem == unit
                    val shortLabel = if (unit == UnitSystem.METRIC) "Metric · km/h, °C" else "Imperial · mph, °F"
                    FilterChip(
                        selected = selected,
                        onClick = { onSetUnitSystem(unit) },
                        label = {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = skinPalette.secondaryAccent.copy(alpha = 0.22f),
                            selectedLabelColor = skinPalette.secondaryAccent,
                            containerColor = skinPalette.cardSurface,
                            labelColor = skinPalette.textMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = skinPalette.border,
                            selectedBorderColor = skinPalette.secondaryAccent,
                        ),
                        modifier = Modifier.testTag("dashboard_unit_chip_${unit.name}"),
                    )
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

        // Optional Motorsport 12-LED Shift Light Strip
        if (dashboardLayout.showShiftLights) {
            item {
                ShiftLightStrip(
                    rpm = snapshot?.rpm,
                    maxRpm = dashboardLayout.maxRpm,
                    redlineRpm = dashboardLayout.redlineRpm,
                )
            }
        }

        // Dynamic Primary Hero Gauge
        item {
            PrimaryTelemetryHeroGauge(
                hero = heroFormatted,
                leftSecondary = leftFormatted,
                rightSecondary = rightFormatted,
                redlineFraction = dashboardLayout.heroMetric.redlineFraction(
                    maxRpmOverride = dashboardLayout.maxRpm,
                    redlineRpmOverride = dashboardLayout.redlineRpm,
                ),
            )
        }

        // Live Anomaly Alerts (before MIL triggers)
        items(anomalies, key = { it.ruleId }) { alert ->
            AnomalyBannerCard(
                alert = alert,
                onDiagnoseClick = { onDiagnoseAnomaly(alert) },
            )
        }

        // Real-Time Fuel Economy (MPG / L/100km) & Trip Efficiency Scoring Gauge
        item {
            FuelEconomyTripCard(
                economy = fuelEconomy,
                unitSystem = unitSystem,
                onResetTrip = onResetTripEconomy,
            )
        }

        // Quick Launch: GPS & OBD Drag Timing Suite
        if (!simpleMode) item {
            Surface(
                onClick = onOpenDragSuite,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, skinPalette.primaryAccent.copy(alpha = 0.50f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_drag_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = skinPalette.primaryAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "DRAG TIMING & TELEMETRY",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "0–100 km/h · 1/4 mile · GPS+OBD · CSV export",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "OPEN", color = skinPalette.primaryAccent, dot = false)
                }
            }
        }

        // Quick Launch: Adaptive One-Window Drive Cockpit
        if (!simpleMode) item {
            Surface(
                onClick = onOpenCockpit,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, OfficialCyan.copy(alpha = 0.85f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_cockpit_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Dashboard,
                            contentDescription = "Open one-window drive cockpit",
                            tint = OfficialCyan,
                            modifier = Modifier.size(24.dp),
                        )
                        Column {
                            Text(
                                text = "ONE-WINDOW DRIVE COCKPIT",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "All live telemetry in one screen · Portrait, Landscape & HUD",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "AUTO FIT", color = OfficialCyan, dot = true)
                }
            }
        }

        // Quick Launch: Virtual Dynamometer (WHP & Torque)
        if (!simpleMode) item {
            Surface(
                onClick = onOpenDyno,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_dyno_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = CrimsonRedline,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "VIRTUAL DYNAMOMETER",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "Est. WHP & Torque · Weight, aero & drag curves",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "DYNO", color = CrimsonRedline, dot = false)
                }
            }
        }

        // Quick Launch: G-Force Accelerometer Gauge
        if (!simpleMode) item {
            Surface(
                onClick = onOpenGForceScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_gforce_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TrackChanges,
                            contentDescription = "Open G-force accelerometer gauge",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "G-FORCE ACCELEROMETER",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "Lateral & braking G-G friction circle · Live trace",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = gForcePeakBadge ?: "G-G",
                        color = OfficialCyan,
                        dot = false,
                    )
                }
            }
        }

        // Quick Launch: Wiring Check, Bus Map & Open-Source Diagram Collage
        if (!simpleMode) item {
            Surface(
                onClick = onOpenWiringScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_wiring_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cable,
                            contentDescription = "Open wiring check and diagram mapper",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "WIRING CHECK & DIAGRAMS",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "16-pin DLC · Guided 5V Ref Test · Bus Map · Diagrams",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = "DLC",
                        color = OfficialCyan,
                        dot = false,
                    )
                }
            }
        }

        // Quick Launch: EGT Telemetry Monitor & Turbine Efficiency Calculator
        if (!simpleMode) item {
            Surface(
                onClick = onOpenEgtScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_egt_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Whatshot,
                            contentDescription = "Open EGT and turbine efficiency monitor",
                            tint = AmberWarning,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "EGT & TURBINE MONITOR",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "Exhaust temp · Airflow/AFR · Turbo efficiency calc",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = egtPeakBadge ?: "EGT",
                        color = AmberWarning,
                        dot = false,
                    )
                }
            }
        }

        // Quick Launch: Track Telemetry CSV / JSON Export Hub
        if (!simpleMode) item {
            Surface(
                onClick = onOpenTrackExportSheet,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_track_export_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileDownload,
                            contentDescription = "Open track data export hub",
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "TRACK DATA EXPORT (CSV / JSON)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "Dyno, runs, G-force & EGT logs for desktop analysis",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = "EXPORT",
                        color = TelemetryEmerald,
                        dot = false,
                    )
                }
            }
        }

        // Quick Launch: Multi-Mic Vehicle Acoustic & Noise Diagnostic Analyzer
        if (!simpleMode) item {
            Surface(
                onClick = onOpenAcousticScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_acoustics_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = "Open vehicle noise analyzer",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "NOISE & ACOUSTIC MAP",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "Multi-mic BT/USB FFT mapping & fault diagnostics",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = acousticBadge ?: "ANALYZE",
                        color = OfficialCyan,
                        dot = acousticBadge != null,
                    )
                }
            }
        }

        // Quick Launch: Automated Full-Vehicle Multi-ECU DTC Scan
        if (!simpleMode) item {
            Surface(
                onClick = onOpenFullScan,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_full_scan_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "FULL-VEHICLE ECU SCAN",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "9 ECUs · Severity scoring · 1-tap history log",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "SCAN", color = TelemetryEmerald, dot = false)
                }
            }
        }

        // Quick Launch: All-Units Sensor Discovery & Decoder
        if (!simpleMode) item {
            val undecoded = allSensorsReport?.undecodedSensors?.size ?: 0
            val decoded = allSensorsReport?.decodedSensors?.size ?: 0
            val unitsCount = allSensorsReport?.respondingUnits?.size ?: 0
            val bannerAccent = when {
                allSensorsReport == null -> OfficialCyan
                undecoded > 0 -> AmberWarning
                else -> TelemetryEmerald
            }
            val bannerSubtitle = when {
                allSensorsReport == null -> "Discover Mode 01 + UDS 22 · Flag undecoded hex"
                allSensorsReport.isScanning -> allSensorsReport.currentStepLabel.ifBlank { "Scanning all ECU units…" }
                else -> "$decoded decoded · $undecoded undecoded · $unitsCount units"
            }
            Surface(
                onClick = onOpenAllSensors,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_all_sensors_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = null,
                            tint = bannerAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "ALL SENSORS & DECODER",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = bannerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = if (allSensorsReport != null && undecoded > 0) "$undecoded RAW" else "DECODE",
                        color = bannerAccent,
                        dot = false,
                    )
                }
            }
        }

        // Quick Launch: Offline DTC Code Database & Lookup Tool
        if (!simpleMode) item {
            val stats = remember { DtcDatabase.stats }
            val topCode = dtcs.firstOrNull()?.code
            val accent = if (dtcs.isNotEmpty()) CrimsonRedline else OfficialCyan
            Surface(
                onClick = { onOpenDtcDatabase(topCode.orEmpty()) },
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_dtc_database_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "DTC CODE DATABASE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = if (topCode != null) {
                                    "Look up active $topCode · ${stats.totalEntries} offline codes"
                                } else {
                                    "${stats.totalEntries} SAE & OEM P1xxx codes · Offline search"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = if (topCode != null) topCode else "LOOKUP",
                        color = accent,
                        dot = false,
                    )
                }
            }
        }

        // Quick Launch & Live Strip: Diesel DPF & Soot Monitor
        item {
            val dpfSupported = dpfSnapshot?.supported == true
            val dpfLevel = dpfSnapshot?.healthLevel ?: DpfHealthLevel.UNSUPPORTED
            val dpfAccent = if (dpfSupported) dpfHealthColor(dpfLevel) else AmberWarning
            val sootPct = dpfSnapshot?.sootLoadPct
            val dpfSubtitle = if (dpfSupported) {
                val parts = buildList {
                    sootPct?.let { add("Soot ${it.toInt()}%") }
                    dpfSnapshot.diffPressureKpa?.let {
                        val (v, u) = UnitFormatter.formatPressure(it, unitSystem)
                        add("ΔP $v $u")
                    }
                    dpfSnapshot.inletTempC?.let {
                        val (v, u) = UnitFormatter.formatTemp(it, unitSystem)
                        add("$v $u")
                    }
                }
                if (parts.isNotEmpty()) parts.joinToString(" · ") else dpfSnapshot.dataSourceNote
            } else {
                "Check Diesel DPF / Soot / Regen"
            }
            Surface(
                onClick = onOpenDpfScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, dpfAccent.copy(alpha = if (dpfSupported) 0.65f else 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_dpf_banner"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = "Open Diesel DPF and soot monitor",
                                tint = dpfAccent,
                                modifier = Modifier.size(22.dp),
                            )
                            Column {
                                Text(
                                    text = if (dpfSupported) "DIESEL DPF & SOOT MONITOR" else "DPF / SOOT & REGEN SUITE",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = skinPalette.textPrimary,
                                )
                                Text(
                                    text = dpfSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = skinPalette.textMuted,
                                )
                            }
                        }
                        StatusPill(
                            label = if (dpfSupported) dpfLevel.label else "DPF",
                            color = dpfAccent,
                            dot = dpfSupported && (dpfLevel == DpfHealthLevel.HIGH_SOOT || dpfLevel == DpfHealthLevel.CRITICAL_BLOCKED),
                        )
                    }
                    if (dpfSupported && sootPct != null) {
                        LinearProgressIndicator(
                            progress = { (sootPct / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = dpfAccent,
                            trackColor = GunmetalDim,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }
                }
            }
        }

        // Quick Launch: Battery & Alternator Tester (KONNWEI BK/KW, BM2/BM6, Open-HW ESP32/INA226)
        if (!simpleMode) item {
            val battV = snapshot?.voltageV
            val battAccent = when {
                battV == null -> OfficialCyan
                battV < 11.8 -> CrimsonRedline
                battV < 12.2 -> AmberWarning
                battV > 14.9 -> CrimsonRedline
                else -> TelemetryEmerald
            }
            Surface(
                onClick = onOpenBatteryTester,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, battAccent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_battery_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = "Open battery and alternator tester",
                            tint = battAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "BATTERY & ALTERNATOR TESTER",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = if (battV != null) {
                                    "${"%.2f".format(java.util.Locale.US, battV)} V OBD · KONNWEI / Open-HW BLE"
                                } else {
                                    "KONNWEI BK/KW, BM2/BM6 & ESP32/INA226 BLE"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = batteryBadgeText ?: "TEST",
                        color = battAccent,
                        dot = false,
                    )
                }
            }
        }

        // Quick Launch: TPMS & Load-Based Tire Pressure Calculator
        if (!simpleMode) item {
            Surface(
                onClick = onOpenTpmsScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_tpms_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TireRepair,
                            contentDescription = "Open TPMS and tire pressure calculator",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "TPMS & TIRE PRESSURE CALC",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "BLE/OBD sensors · Weight, fuel & passenger PSI math",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = "CHECK",
                        color = OfficialCyan,
                        dot = false,
                    )
                }
            }
        }

        // Calm, Plain-English Quick Hub when Simple Mode is ON (replaces acronym banner stack!)
        if (simpleMode) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("simple_dashboard_hub")) {
                    Surface(
                        onClick = onOpenOneClickDiag,
                        color = TelemetryEmerald.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.3.dp, TelemetryEmerald.copy(alpha = 0.8f)),
                        modifier = Modifier.fillMaxWidth().testTag("dashboard_one_click_diag_banner"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(26.dp))
                                Column {
                                    Text("Check My Car", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = PureWhite)
                                    Text("One tap checks engine, battery, tires, wiring & recalls", style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                                }
                            }
                            StatusPill(label = "START", color = TelemetryEmerald, dot = false)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = onOpenMotorsportDtc,
                            color = skinPalette.cardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, (if (dtcs.isNotEmpty()) AmberWarning else HairlineDivider)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(if (dtcs.isNotEmpty()) "Fault Codes (${dtcs.size})" else "Fault Codes", fontWeight = FontWeight.Bold, color = PureWhite)
                                Text("Plain-English fixes", style = MaterialTheme.typography.labelSmall, color = skinPalette.textMuted)
                            }
                        }
                        Surface(
                            onClick = onOpenVehicle360,
                            color = skinPalette.cardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f).testTag("dashboard_vehicle_360_banner"),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Ask AI", fontWeight = FontWeight.Bold, color = OfficialCyan)
                                Text("Summary & AI search", style = MaterialTheme.typography.labelSmall, color = skinPalette.textMuted)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            onClick = onOpenBatteryTester,
                            color = skinPalette.cardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Battery", fontWeight = FontWeight.Bold, color = PureWhite)
                                Text(batteryBadgeText ?: "Check voltage", style = MaterialTheme.typography.labelSmall, color = skinPalette.textMuted)
                            }
                        }
                        Surface(
                            onClick = onOpenToolHub,
                            color = skinPalette.cardSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.weight(1f).testTag("simple_all_tools_tile"),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("All Tools", fontWeight = FontWeight.Bold, color = PureWhite)
                                Text("Tires, wiring, noise & Pro", style = MaterialTheme.typography.labelSmall, color = skinPalette.textMuted)
                            }
                        }
                    }
                    TextButton(onClick = onToggleSimpleMode, modifier = Modifier.align(Alignment.End)) {
                        Text("Switch to Pro View (all shortcuts)", color = AmberWarning, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Quick Launch: Offline Honda / Acura HDS Diagnostic Suite (HondaDiagnosticSuite, GPL-3.0)
        if (!simpleMode) item {
            Surface(
                onClick = { onOpenHondaSuite(dtcs.firstOrNull()?.code.orEmpty()) },
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_honda_suite_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = "Open Honda / Acura HDS Suite",
                            tint = CrimsonRedline,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "HONDA / ACURA HDS SUITE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "36K DTCs · 182 Systems · 25.8K Signals · DIAG-H · Offline",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "HDS", color = CrimsonRedline, dot = false)
                }
            }
        }

        // Quick Launch: Offline OBDb Open Signal Catalog + Dynamic GitHub Sync
        if (!simpleMode) item {
            Surface(
                onClick = onOpenObdbBrowser,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_obdb_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Dashboard,
                            contentDescription = "Open OBDb Signal Catalog",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "OBDb OPEN SIGNAL CATALOG",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "940 Vehicles · 17 Offline Starter · Live GitHub Sync",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "SYNC", color = OfficialCyan, dot = false)
                }
            }
        }

        // Quick Launch: Offline commaai/opendbc CAN DBC Library
        if (!simpleMode) item {
            Surface(
                onClick = onOpenOpendbc,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_opendbc_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cable,
                            contentDescription = "Open opendbc CAN DBC Library",
                            tint = AmberWarning,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "opendbc CAN DBC LIBRARY",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "92 DBCs · 5.6K Msgs · 43.4K Signals · Live Sniffer",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "DBC", color = AmberWarning, dot = false)
                }
            }
        }

        // Quick Launch: Offline SenseiIssei/Caruspex Intelligence Hub
        if (!simpleMode) item {
            Surface(
                onClick = onOpenCaruspex,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_caruspex_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = "Open Caruspex Intelligence Hub",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "CARUSPEX INTELLIGENCE HUB",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "8.7K Cars · 16.1K DTCs · 12.9K Recalls · 35 EV Packs",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "CPX", color = OfficialCyan, dot = false)
                }
            }
        }

        // Quick Launch: AI + All-Local-Libs Motorsport Race Engineer DTC Analyzer
        if (!simpleMode) item {
            Surface(
                onClick = onOpenMotorsportDtc,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_race_engineer_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Open Race Engineer DTC Analyzer",
                            tint = CrimsonRedline,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "RACE ENGINEER DTC ANALYZER",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "AI + All 4 Offline Libs · Track Talk & Exact Fixes",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "AI+", color = CrimsonRedline, dot = false)
                }
            }
        }

        // Quick Launch: Unified One-Screen Performance Wall (Dyno, G-G, EGT, Acoustics, Others)
        if (!simpleMode) item {
            Surface(
                onClick = onOpenPerfHub,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_perf_hub_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Open All-in-One Performance Wall",
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "ALL-IN-ONE PERFORMANCE WALL",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "Dyno · G-G · G-Force · EGT · Acoustics · Others",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "ONE", color = TelemetryEmerald, dot = false)
                }
            }
        }

        // Quick Launch: One-Click 14-Stage All-Libs Master Diagnosis (OBD, UDS, HDS, OBDb, DBC, Caruspex, DPF, Batt, TPMS, EGT, NVH, Wiring, AI)
        if (!simpleMode) item {
            Surface(
                onClick = onOpenOneClickDiag,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.3.dp, TelemetryEmerald.copy(alpha = 0.85f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_one_click_diag_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Run One-Click 14-Stage Master Diagnosis",
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "ONE-CLICK MASTER DIAGNOSIS",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "14-Stage Sweep · UDS · HDS · OBDb · opendbc · Wiring · TPMS · AI",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "1-CLICK", color = TelemetryEmerald, dot = false)
                }
            }
        }

        // Quick Launch: Unified Vehicle 360° Hub & Zero-Key External AI Search/Import
        if (!simpleMode) item {
            Surface(
                onClick = onOpenVehicle360,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_vehicle_360_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Open Vehicle 360° & External AI Hub",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "VEHICLE 360° & EXTERNAL AI",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "All Libs in Tandem · ChatGPT/Perplexity Handoff & Import",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "360°", color = OfficialCyan, dot = false)
                }
            }
        }

        // Quick Launch: Pro Engineering Suite (Screens, CAN/DoIP/KWP, ecu.zip DB, PyCLI, 15-Lang)
        if (!simpleMode) item {
            Surface(
                onClick = onOpenProSuite,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_pro_suite_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = "Open Pro Engineering Suite",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "PRO ENGINEERING SUITE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "Custom Screens · CAN/DoIP/KWP · ecu.zip · PyCLI · 15 Lang",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "PRO", color = OfficialCyan, dot = false)
                }
            }
        }

        // Quick Launch: Custom Audio/Visual Alert Thresholds
        if (!simpleMode) item {
            val alertAccent = if (activeCustomAlerts.isNotEmpty()) CrimsonRedline else AmberWarning
            Surface(
                onClick = onOpenAlertsScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, alertAccent.copy(alpha = if (activeCustomAlerts.isNotEmpty()) 0.75f else 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_alerts_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "Open custom telemetry alert thresholds",
                            tint = alertAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "AUDIO / VISUAL ALERT LIMITS",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = if (activeCustomAlerts.isNotEmpty()) {
                                    "${activeCustomAlerts.size} active breach(es) · Tap to edit or mute"
                                } else {
                                    "Max boost, coolant overheat, RPM & low voltage tones"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (activeCustomAlerts.isNotEmpty()) CrimsonRedline else skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = if (activeCustomAlerts.isNotEmpty()) "${activeCustomAlerts.size} HIT" else if (alertMasterMute) "MUTED" else "ARMED",
                        color = if (activeCustomAlerts.isNotEmpty()) CrimsonRedline else if (alertMasterMute) GunmetalMuted else TelemetryEmerald,
                        dot = activeCustomAlerts.isNotEmpty(),
                    )
                }
            }
        }

        // Quick Launch: Deep ECU Info, VIN, DTC Cleanup & Lock Settings
        if (!simpleMode) item {
            val vinInfo = ecuInfo?.vinInfo
            val milOn = ecuInfo?.milReadiness?.milOn
            val readiness = ecuInfo?.milReadiness
            val ecuAccent = when {
                milOn == true -> CrimsonRedline
                dtcClearLocked -> AmberWarning
                vinInfo != null -> TelemetryEmerald
                else -> OfficialCyan
            }
            val subtitle = when {
                vinInfo != null && readiness != null ->
                    "VIN ${vinInfo.vin} · ${readiness.completeCount}/${readiness.supportedCount} ready"
                vinInfo != null ->
                    "VIN ${vinInfo.vin} · ${ecuInfo.protocolName}"
                isConnected ->
                    "Tap to read VIN, OEM details, readiness & locks"
                else ->
                    "VIN decoder · Deep ECU settings · Safety & BCM locks"
            }
            Surface(
                onClick = onOpenEcuScreen,
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ecuAccent.copy(alpha = 0.50f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_ecu_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (dtcClearLocked) Icons.Filled.Lock else Icons.Filled.DirectionsCar,
                            contentDescription = "Open ECU details, VIN and locks",
                            tint = ecuAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = vinInfo?.shortSummary?.uppercase() ?: "ECU, VIN & LOCK SETTINGS",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(
                        label = when {
                            milOn == true -> "MIL ON"
                            dtcClearLocked -> "LOCKED"
                            vinInfo != null -> "ECU OK"
                            else -> "ECU"
                        },
                        color = ecuAccent,
                        dot = milOn == true || vinInfo != null,
                    )
                }
            }
        }

        // Quick Launch: ECU Flash, Command Execution Terminal & Help Assistant
        if (!simpleMode) item {
            Surface(
                onClick = { onOpenTerminal(false) },
                color = skinPalette.cardSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.48f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_terminal_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Terminal,
                            contentDescription = "Open ECU flash, command terminal and help assistant",
                            tint = OfficialCyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "ECU FLASH & COMMAND TERMINAL",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = skinPalette.textPrimary,
                            )
                            Text(
                                text = "AT / OBD-II / UDS shell · Live help assistant · Safe flash workbench",
                                style = MaterialTheme.typography.bodySmall,
                                color = skinPalette.textMuted,
                            )
                        }
                    }
                    StatusPill(label = "SHELL", color = OfficialCyan, dot = false)
                }
            }
        }

        // Interactive 60-Second Rolling Trends (RPM, Boost/Vacuum, Coolant Temp)
        item {
            RollingTelemetryChartCard(
                points = rollingTrends,
                unitSystem = unitSystem,
                onClearHistory = onClearRollingTrends,
            )
        }

        // Real-Time Horsepower & Torque Estimation Chart (Live RPM + MAF + Vehicle Weight)
        item {
            LivePowerTorqueChartCard(
                samples = livePowerSamples,
                peakSummary = livePowerPeak,
                latestSnapshot = snapshot,
                dynoConfig = dynoConfig,
                fuelProfile = livePowerFuelProfile,
                estimationMode = livePowerMode,
                unitSystem = unitSystem,
                isSimulated = connection.activeDevice?.transportType == TransportType.SIMULATOR,
                onSelectFuelProfile = onSelectLivePowerFuelProfile,
                onSelectEstimationMode = onSelectLivePowerMode,
                onUpdateTotalWeightKg = onUpdateVehicleWeightKg,
                onResetChart = onResetLivePowerChart,
                onOpenVirtualDyno = onOpenDyno,
            )
        }

        // Active Sensor Stream Header
        item {
            SectionHeader(
                title = "Active Sensor Stream",
                subtitle = if (isEditingLayout) {
                    "Use arrows to reorder · star to set hero · X to hide"
                } else {
                    "${dashboardLayout.pinnedMetrics.size} PIDs · ${dashboardLayout.tileStyle.label} view"
                },
                trailing = {
                    if (isEditingLayout) {
                        TextButton(
                            onClick = { showCustomizerSheet = true },
                            modifier = Modifier.testTag("add_pid_inline_button"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add PID", color = OfficialCyan)
                        }
                    }
                },
            )
        }

        // Customizable Adaptive Multi-Column Telemetry Grid (2 phone / 3 tablet portrait / 4 tablet landscape)
        val rows = dashboardLayout.pinnedMetrics.chunked(pidGridColumns)
        items(
            items = rows.indices.toList(),
            key = { rowIndex -> "pid_row_${pidGridColumns}_${rows[rowIndex].joinToString("_") { it.name }}" },
        ) { rowIndex ->
            val rowMetrics = rows[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowMetrics.forEachIndexed { colIndex, metric ->
                    val globalIndex = rowIndex * pidGridColumns + colIndex
                    val formatted = metric.formatMetric(
                        snapshot = snapshot,
                        unitSystem = unitSystem,
                        peakRaw = sessionPeaks[metric],
                        usesAtrvFallback = usesAtrvFallback,
                        maxRpmOverride = dashboardLayout.maxRpm,
                        redlineRpmOverride = dashboardLayout.redlineRpm,
                        fuelEconomy = fuelEconomy,
                    )
                    val moveBack = { onMovePinnedMetric(globalIndex, globalIndex - 1) }
                    val moveForward = { onMovePinnedMetric(globalIndex, globalIndex + 1) }
                    val promote = { onSetHeroMetric(metric) }
                    val remove = { onTogglePinnedMetric(metric) }
                    val canMoveBack = globalIndex > 0
                    val canMoveForward = globalIndex < dashboardLayout.pinnedMetrics.lastIndex
                    val canRemove = dashboardLayout.pinnedMetrics.size > 1

                    if (dashboardLayout.tileStyle == GaugeTileStyle.MINI_ARC) {
                        MiniArcGaugeTile(
                            formatted = formatted,
                            redlineFraction = metric.redlineFraction(
                                maxRpmOverride = dashboardLayout.maxRpm,
                                redlineRpmOverride = dashboardLayout.redlineRpm,
                            ),
                            isEditing = isEditingLayout,
                            canMoveBack = canMoveBack,
                            canMoveForward = canMoveForward,
                            canRemove = canRemove,
                            onMoveBack = moveBack,
                            onMoveForward = moveForward,
                            onPromoteHero = promote,
                            onRemove = remove,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        TelemetryBarTile(
                            formatted = formatted,
                            isEditing = isEditingLayout,
                            canMoveBack = canMoveBack,
                            canMoveForward = canMoveForward,
                            canRemove = canRemove,
                            onMoveBack = moveBack,
                            onMoveForward = moveForward,
                            onPromoteHero = promote,
                            onRemove = remove,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val emptySlots = pidGridColumns - rowMetrics.size
                repeat(emptySlots) {
                    Spacer(modifier = Modifier.weight(1f))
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

        // Last DTC Cleanup & Post-Clear Sync Summary Banner
        if (cleanupReport != null) {
            item {
                val reportColor = when (cleanupReport.outcome) {
                    DtcCleanupOutcome.VERIFIED_CLEAN -> TelemetryEmerald
                    DtcCleanupOutcome.PERMANENT_REMAIN,
                    DtcCleanupOutcome.LOCKED_BY_SAFETY -> AmberWarning
                    DtcCleanupOutcome.ACTIVE_FAULT_PERSISTED,
                    DtcCleanupOutcome.CLEAR_FAILED -> CrimsonRedline
                }
                val reportLabel = when (cleanupReport.outcome) {
                    DtcCleanupOutcome.VERIFIED_CLEAN -> "VERIFIED CLEAN"
                    DtcCleanupOutcome.PERMANENT_REMAIN -> "PERMANENT LEFT"
                    DtcCleanupOutcome.ACTIVE_FAULT_PERSISTED -> "FAULT PERSISTS"
                    DtcCleanupOutcome.LOCKED_BY_SAFETY -> "SAFETY LOCKED"
                    DtcCleanupOutcome.CLEAR_FAILED -> "CLEAR FAILED"
                }
                Surface(
                    onClick = onOpenEcuScreen,
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, reportColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_cleanup_report_banner"),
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
                                text = "LAST CLEANUP & SYNC",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = reportColor,
                            )
                            StatusPill(label = reportLabel, color = reportColor, dot = false)
                        }
                        Text(
                            text = cleanupReport.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = SteelSilver,
                        )
                        Text(
                            text = "Stored ${cleanupReport.beforeStoredCount}→${cleanupReport.afterStoredCount} · " +
                                "Pending ${cleanupReport.beforePendingCount}→${cleanupReport.afterPendingCount} · " +
                                "Permanent ${cleanupReport.beforePermanentCount}→${cleanupReport.afterPermanentCount} · Tap for steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                }
            }
        }

        // Mode filter chips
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
            itemsIndexed(filteredDtcs, key = { idx, it -> "${it.mode.name}_${it.code}_$idx" }) { _, dtc ->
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

        // Clear DTCs (Mode 04) button with safety lock & dialog
        item {
            OutlinedButton(
                onClick = {
                    if (dtcClearLocked) onOpenEcuScreen() else showClearDialog = true
                },
                enabled = isConnected && !isBusyDtc,
                border = BorderStroke(
                    1.dp,
                    when {
                        !isConnected -> HairlineDivider
                        dtcClearLocked -> AmberWarning
                        else -> CrimsonRedline
                    },
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_dtcs_button"),
            ) {
                val btnTint = when {
                    !isConnected -> GunmetalDim
                    dtcClearLocked -> AmberWarning
                    else -> CrimsonRedline
                }
                Icon(
                    imageVector = if (dtcClearLocked) Icons.Filled.Lock else Icons.Filled.DeleteSweep,
                    contentDescription = if (dtcClearLocked) "DTC clear is locked" else "Clear DTCs",
                    tint = btnTint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (dtcClearLocked) {
                        "DTC Clear Locked — Open ECU & Locks"
                    } else {
                        "Clear & Sync DTCs (Mode 04)"
                    },
                    color = btnTint,
                )
            }
        }
    }
    } // else (full feed)
    } // BoxWithConstraints
    } // CompositionLocalProvider(LocalGaugeSkin)

    if (showCustomizerSheet) {
        DashboardCustomizerSheet(
            layout = dashboardLayout,
            snapshot = snapshot,
            unitSystem = unitSystem,
            onSetUnitSystem = onSetUnitSystem,
            fuelEconomy = fuelEconomy,
            onDismiss = { showCustomizerSheet = false },
            onApplyPreset = onApplyPreset,
            onSetHeroMetric = onSetHeroMetric,
            onSetSecondaryLeft = onSetSecondaryLeft,
            onSetSecondaryRight = onSetSecondaryRight,
            onSetTileStyle = onSetTileStyle,
            onSetSkinTheme = onSetSkinTheme,
            onSetShowShiftLights = onSetShowShiftLights,
            onSetRedlineConfig = onSetRedlineConfig,
            onMovePinned = onMovePinnedMetric,
            onTogglePinned = onTogglePinnedMetric,
            onResetLayout = onResetDashboardLayout,
        )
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

    if (showExportDialog) {
        com.example.openobd.ui.components.ExportSessionDialog(
            sampleCount = sessionSampleCount,
            dtcCount = dtcs.size,
            anomalyCount = anomalies.size,
            unitSystem = unitSystem,
            onExportFile = onExportSession,
            onSharePlainText = onShareReport,
            onDismiss = { showExportDialog = false },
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
