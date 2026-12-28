package com.example.openobd.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.alerts.TriggeredTelemetryAlert
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.RollingTrendPoint
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dashboard.FormattedTelemetryValue
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.ui.components.GaugeSkinPalette
import com.example.openobd.ui.components.ShiftLightStrip
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.TelemetryEmerald

enum class TabletDashboardMode {
    PHONE_FEED,
    COMPACT_LANDSCAPE_ONE_SCREEN,
    TABLET_PORTRAIT_ONE_SCREEN,
    TABLET_LANDSCAPE_ONE_SCREEN,
}

/**
 * Pure-Kotlin layout decision helper ensuring all critical gauges, live graphs,
 * and user-selected PIDs fit inside one non-scrolling screen across all tablets,
 * foldables, car head units, landscape phones, and split-screen multi-window panes.
 */
object TabletDashboardLayoutResolver {
    fun resolveMode(availableWidthDp: Float, availableHeightDp: Float): TabletDashboardMode = when {
        // Wide short screens (landscape phones, car head units, half-height split-screen tablets)
        availableWidthDp >= 640f && availableHeightDp in 300f..479f ->
            TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN
        // 600.dp portrait tablets reserve ~80.dp for NavigationRail, leaving ~520.dp content width
        availableWidthDp >= 500f && availableHeightDp >= 640f && availableHeightDp > availableWidthDp ->
            TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN
        availableWidthDp >= 760f && availableHeightDp >= 480f ->
            TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN
        availableWidthDp >= 580f && availableHeightDp >= 480f ->
            TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN
        else -> TabletDashboardMode.PHONE_FEED
    }

    fun pinnedGridColumns(mode: TabletDashboardMode, metricCount: Int, availableWidthDp: Float): Int {
        val count = metricCount.coerceAtLeast(1)
        return when (mode) {
            TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN -> when {
                count <= 4 -> 2
                count <= 12 -> 3
                else -> 4
            }
            TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN -> when {
                count <= 4 -> 1
                count <= 10 -> 2
                count <= 15 -> 3
                else -> 4
            }
            TabletDashboardMode.TABLET_PORTRAIT_ONE_SCREEN -> when {
                availableWidthDp < 640f -> if (count <= 4) 2 else 3
                availableWidthDp >= 720f && count == 10 -> 5
                availableWidthDp >= 720f && count == 15 -> 5
                availableWidthDp >= 720f && count == 9 -> 3
                count <= 6 -> 3
                count <= 16 -> 4
                else -> 5
            }
            TabletDashboardMode.PHONE_FEED -> if (availableWidthDp >= 580f) 3 else 2
        }
    }

    fun useTightDockLabels(availableWidthDp: Float): Boolean = availableWidthDp < 920f

    fun splitDockIntoTwoRows(availableWidthDp: Float): Boolean = availableWidthDp < 780f
}

@Composable
internal fun TabletOneScreenDashboard(
    mode: TabletDashboardMode,
    availableWidthDp: Float,
    connection: ConnectionUiState,
    snapshot: VehicleHealthSnapshot?,
    unitSystem: UnitSystem,
    dashboardLayout: DashboardLayoutConfig,
    heroFormatted: FormattedTelemetryValue,
    leftFormatted: FormattedTelemetryValue,
    rightFormatted: FormattedTelemetryValue,
    pinnedFormatted: List<FormattedTelemetryValue>,
    rollingTrends: List<RollingTrendPoint>,
    livePowerSamples: List<LivePowerSample>,
    livePowerPeak: LivePowerPeakSummary,
    fuelEconomy: FuelEconomySnapshot,
    anomalies: List<AnomalyAlert>,
    activeCustomAlerts: List<TriggeredTelemetryAlert>,
    dtcCount: Int,
    gForcePeakBadge: String?,
    egtPeakBadge: String?,
    acousticBadge: String?,
    palette: GaugeSkinPalette,
    onToggleUnits: () -> Unit,
    onSwitchToFullFeed: () -> Unit,
    onOpenCustomizer: () -> Unit,
    onOpenCockpit: () -> Unit,
    onOpenAlertsScreen: () -> Unit,
    onOpenPartCamera: () -> Unit,
    onOpenExport: () -> Unit,
    onClearRollingTrends: () -> Unit,
    onResetTripEconomy: () -> Unit,
    onPromoteHero: (TelemetryMetric) -> Unit,
    onOpenDyno: () -> Unit,
    onOpenDragSuite: () -> Unit,
    onOpenGForce: () -> Unit,
    onOpenEgt: () -> Unit,
    onOpenTpms: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenFullScan: () -> Unit,
    onOpenHondaSuite: () -> Unit = {},
    onOpenObdbBrowser: () -> Unit = {},
    onOpenOpendbc: () -> Unit = {},
    onOpenCaruspex: () -> Unit = {},
    onOpenMotorsportDtc: () -> Unit = {},
    onOpenPerfHub: () -> Unit = {},
    onOpenVehicle360: () -> Unit = {},
    onOpenOneClickDiag: () -> Unit = {},
    onOpenEcuScreen: () -> Unit = {},
    onClearDtcs: () -> Unit = {},
    dtcClearLocked: Boolean = true,
    simpleMode: Boolean = true,
    onToggleSimpleMode: () -> Unit = {},
    onOpenToolHub: () -> Unit = {},
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    onLockScreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isConnected = connection.state == ConnectionState.CONNECTED
    val isSim = connection.activeDevice?.transportType == TransportType.SIMULATOR
    val totalAlerts = anomalies.size + activeCustomAlerts.size
    val splitDock = TabletDashboardLayoutResolver.splitDockIntoTwoRows(availableWidthDp) &&
        mode != TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN
    val tightDock = !splitDock && TabletDashboardLayoutResolver.useTightDockLabels(availableWidthDp)
    val gridCols = TabletDashboardLayoutResolver.pinnedGridColumns(mode, pinnedFormatted.size, availableWidthDp)
    val isShortLandscape = mode == TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg)
            .padding(horizontal = if (isShortLandscape) 8.dp else 10.dp, vertical = if (isShortLandscape) 4.dp else 6.dp)
            .testTag("tablet_one_screen_dashboard"),
        verticalArrangement = Arrangement.spacedBy(if (isShortLandscape) 4.dp else 6.dp),
    ) {
        // Slim single-row header adapting cleanly down to 500.dp width
        TabletDashboardHeader(
            isConnected = isConnected,
            isSim = isSim,
            deviceName = connection.activeDevice?.name ?: "No adapter connected",
            linkHealth = connection.linkHealth,
            totalAlerts = totalAlerts,
            unitSystem = unitSystem,
            availableWidthDp = availableWidthDp,
            showSubtitle = !isShortLandscape && availableWidthDp >= 620f,
            palette = palette,
            onToggleUnits = onToggleUnits,
            onSwitchToFullFeed = onSwitchToFullFeed,
            onOpenCustomizer = onOpenCustomizer,
            onOpenCockpit = onOpenCockpit,
            onOpenAlerts = onOpenAlertsScreen,
            onOpenCamera = onOpenPartCamera,
            onOpenExport = onOpenExport,
            onOpenHondaSuite = onOpenHondaSuite,
            onOpenObdbBrowser = onOpenObdbBrowser,
            onOpenOpendbc = onOpenOpendbc,
            onOpenCaruspex = onOpenCaruspex,
            onOpenMotorsportDtc = onOpenMotorsportDtc,
            onOpenPerfHub = onOpenPerfHub,
            onOpenVehicle360 = onOpenVehicle360,
            onOpenOneClickDiag = onOpenOneClickDiag,
            simpleMode = simpleMode,
            onToggleSimpleMode = onToggleSimpleMode,
            onOpenToolHub = onOpenToolHub,
            isFullScreen = isFullScreen,
            onToggleFullScreen = onToggleFullScreen,
            onLockScreen = onLockScreen,
        )

        // Explicit vehicle link health banner when unavailable, link lost, connection failed, or discovery failed
        if (connection.linkHealth.status.isErrorState || (!isConnected && !isSim && !isShortLandscape)) {
            com.example.openobd.ui.components.VehicleLinkStatusBanner(
                health = connection.linkHealth,
                compact = true,
            )
        }

        // Optional Motorsport Shift Light Strip
        if (dashboardLayout.showShiftLights) {
            ShiftLightStrip(
                rpm = snapshot?.rpm,
                maxRpm = dashboardLayout.maxRpm,
                redlineRpm = dashboardLayout.redlineRpm,
            )
        }

        // Single-line active alert banner so critical warnings are never missed
        if (totalAlerts > 0 && !isShortLandscape) {
            val alertSummary = activeCustomAlerts.firstOrNull()?.rule?.label
                ?: anomalies.firstOrNull()?.title
                ?: "$totalAlerts active alerts"
            Surface(
                color = palette.alertSurface,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, palette.redlineAccent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAlertsScreen)
                    .testTag("tablet_active_alert_strip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = "Active alert",
                        tint = palette.redlineAccent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (totalAlerts > 1) "$alertSummary (+${totalAlerts - 1} more)" else alertSummary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = cappedSp(10f, 1.12f),
                            fontWeight = FontWeight.Bold,
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Main zero-scroll adaptive viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (mode) {
                TabletDashboardMode.COMPACT_LANDSCAPE_ONE_SCREEN -> {
                    // Side-by-side live graphs maximize vertical height on short car head units & split screens
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TabletHeroGaugeCard(
                            hero = heroFormatted,
                            leftSecondary = leftFormatted,
                            rightSecondary = rightFormatted,
                            redlineFraction = dashboardLayout.heroMetric.redlineFraction(
                                maxRpmOverride = dashboardLayout.maxRpm,
                                redlineRpmOverride = dashboardLayout.redlineRpm,
                            ),
                            palette = palette,
                            onCustomizeClick = onOpenCustomizer,
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxHeight(),
                        )
                        Row(
                            modifier = Modifier
                                .weight(1.32f)
                                .fillMaxHeight(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TabletRollingTrendsCard(
                                points = rollingTrends,
                                unitSystem = unitSystem,
                                palette = palette,
                                onClearHistory = onClearRollingTrends,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                            TabletPowerTorqueCard(
                                samples = livePowerSamples,
                                peakSummary = livePowerPeak,
                                unitSystem = unitSystem,
                                palette = palette,
                                onOpenDyno = onOpenDyno,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                        TabletPidGrid(
                            metrics = pinnedFormatted,
                            columns = gridCols,
                            tileStyle = dashboardLayout.tileStyle,
                            maxRpm = dashboardLayout.maxRpm,
                            redlineRpm = dashboardLayout.redlineRpm,
                            palette = palette,
                            spacing = 4.dp,
                            onPromoteHero = onPromoteHero,
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxHeight(),
                        )
                    }
                }

                TabletDashboardMode.TABLET_LANDSCAPE_ONE_SCREEN -> {
                    val rightWeight = when {
                        gridCols >= 4 -> 1.35f
                        gridCols == 3 -> 1.22f
                        else -> 1.0f
                    }
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.02f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            TabletHeroGaugeCard(
                                hero = heroFormatted,
                                leftSecondary = leftFormatted,
                                rightSecondary = rightFormatted,
                                redlineFraction = dashboardLayout.heroMetric.redlineFraction(
                                    maxRpmOverride = dashboardLayout.maxRpm,
                                    redlineRpmOverride = dashboardLayout.redlineRpm,
                                ),
                                palette = palette,
                                onCustomizeClick = onOpenCustomizer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1.48f),
                            )
                            TabletFuelStatusCard(
                                fuelEconomy = fuelEconomy,
                                unitSystem = unitSystem,
                                alertCount = totalAlerts,
                                dtcCount = dtcCount,
                                gForceBadge = gForcePeakBadge,
                                egtBadge = egtPeakBadge,
                                acousticBadge = acousticBadge,
                                palette = palette,
                                onResetTrip = onResetTripEconomy,
                                onOpenAlerts = onOpenAlertsScreen,
                                onOpenDtcs = onOpenEcuScreen,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(0.68f),
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.16f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            TabletRollingTrendsCard(
                                points = rollingTrends,
                                unitSystem = unitSystem,
                                palette = palette,
                                onClearHistory = onClearRollingTrends,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            )
                            TabletPowerTorqueCard(
                                samples = livePowerSamples,
                                peakSummary = livePowerPeak,
                                unitSystem = unitSystem,
                                palette = palette,
                                onOpenDyno = onOpenDyno,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            )
                        }

                        TabletPidGrid(
                            metrics = pinnedFormatted,
                            columns = gridCols,
                            tileStyle = dashboardLayout.tileStyle,
                            maxRpm = dashboardLayout.maxRpm,
                            redlineRpm = dashboardLayout.redlineRpm,
                            palette = palette,
                            spacing = 6.dp,
                            onPromoteHero = onPromoteHero,
                            modifier = Modifier
                                .weight(rightWeight)
                                .fillMaxHeight(),
                        )
                    }
                }

                else -> {
                    // Tablet PORTRAIT / Foldable: Hero+Fuel -> 60s Trends -> HP/Torque -> ALL Selected PIDs
                    val pidRows = ((pinnedFormatted.size + gridCols - 1) / gridCols.coerceAtLeast(1)).coerceAtLeast(1)
                    val pidGridWeight = (0.95f + pidRows * 0.22f).coerceIn(1.25f, 1.95f)
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1.12f),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            TabletHeroGaugeCard(
                                hero = heroFormatted,
                                leftSecondary = leftFormatted,
                                rightSecondary = rightFormatted,
                                redlineFraction = dashboardLayout.heroMetric.redlineFraction(
                                    maxRpmOverride = dashboardLayout.maxRpm,
                                    redlineRpmOverride = dashboardLayout.redlineRpm,
                                ),
                                palette = palette,
                                onCustomizeClick = onOpenCustomizer,
                                modifier = Modifier
                                    .weight(1.22f)
                                    .fillMaxHeight(),
                            )
                            TabletFuelStatusCard(
                                fuelEconomy = fuelEconomy,
                                unitSystem = unitSystem,
                                alertCount = totalAlerts,
                                dtcCount = dtcCount,
                                gForceBadge = gForcePeakBadge,
                                egtBadge = egtPeakBadge,
                                acousticBadge = acousticBadge,
                                palette = palette,
                                onResetTrip = onResetTripEconomy,
                                onOpenAlerts = onOpenAlertsScreen,
                                onOpenDtcs = onOpenEcuScreen,
                                modifier = Modifier
                                    .weight(0.95f)
                                    .fillMaxHeight(),
                            )
                        }

                        TabletRollingTrendsCard(
                            points = rollingTrends,
                            unitSystem = unitSystem,
                            palette = palette,
                            onClearHistory = onClearRollingTrends,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.88f),
                        )

                        TabletPowerTorqueCard(
                            samples = livePowerSamples,
                            peakSummary = livePowerPeak,
                            unitSystem = unitSystem,
                            palette = palette,
                            onOpenDyno = onOpenDyno,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.84f),
                        )

                        TabletPidGrid(
                            metrics = pinnedFormatted,
                            columns = gridCols,
                            tileStyle = dashboardLayout.tileStyle,
                            maxRpm = dashboardLayout.maxRpm,
                            redlineRpm = dashboardLayout.redlineRpm,
                            palette = palette,
                            spacing = 6.dp,
                            onPromoteHero = onPromoteHero,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(pidGridWeight),
                        )
                    }
                }
            }
        }

        // Non-scrolling quick-launch dock: 1x10 on wide tablets (>=780dp), 2x5 on narrower portrait tablets
        val gap = if (tightDock) 4.dp else 6.dp
        val dockItems = if (simpleMode) {
            listOf(
                TabletDockSpec("Check Car", Icons.Filled.AutoAwesome, TelemetryEmerald, onOpenOneClickDiag, "tablet_dock_simple_check"),
                TabletDockSpec(if (dtcCount > 0) "Faults ($dtcCount)" else "Fault Codes", Icons.Filled.Warning, if (dtcCount > 0) CrimsonRedline else TelemetryEmerald, onOpenMotorsportDtc, "tablet_dock_simple_faults"),
                TabletDockSpec(if (dtcClearLocked) "Clear / ECU" else "Clear DTCs", Icons.Filled.Build, if (dtcCount > 0) AmberWarning else OfficialCyan, onOpenEcuScreen, "tablet_dock_simple_ecu"),
                TabletDockSpec("Driving", Icons.Filled.Dashboard, OfficialCyan, onOpenCockpit, "tablet_dock_simple_drive"),
                TabletDockSpec("All Tools", Icons.Filled.GridView, palette.textPrimary, onOpenToolHub, "tablet_dock_simple_tools"),
            )
        } else {
            listOf(
                TabletDockSpec(if (tightDock) "DTC:$dtcCount" else "Scan ($dtcCount)", Icons.Filled.Warning, if (dtcCount > 0) CrimsonRedline else TelemetryEmerald, onOpenFullScan, "tablet_dock_scan"),
                TabletDockSpec(if (tightDock) "HUD" else "Cockpit", Icons.Filled.Dashboard, OfficialCyan, onOpenCockpit, "tablet_dock_cockpit"),
                TabletDockSpec("Dyno", Icons.Filled.Speed, CrimsonRedline, onOpenDyno, "tablet_dock_dyno"),
                TabletDockSpec("Drag", Icons.Filled.Timer, AmberWarning, onOpenDragSuite, "tablet_dock_drag"),
                TabletDockSpec("G-G", Icons.Filled.TrackChanges, OfficialCyan, onOpenGForce, "tablet_dock_gforce"),
                TabletDockSpec("EGT", Icons.Filled.Whatshot, AmberWarning, onOpenEgt, "tablet_dock_egt"),
                TabletDockSpec("TPMS", Icons.Filled.TireRepair, TelemetryEmerald, onOpenTpms, "tablet_dock_tpms"),
                TabletDockSpec(if (tightDock) "Mic" else "Noise", Icons.Filled.GraphicEq, OfficialCyan, onOpenAcoustics, "tablet_dock_noise"),
                TabletDockSpec("Batt", Icons.Filled.BatteryChargingFull, TelemetryEmerald, onOpenBattery, "tablet_dock_battery"),
                TabletDockSpec(if (tightDock) "All" else "Tools", Icons.Filled.GridView, palette.textPrimary, onOpenToolHub, "tablet_dock_all_tools"),
            )
        }
        if (splitDock && !simpleMode) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                dockItems.chunked(5).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        rowItems.forEach { item ->
                            TabletDockChip(
                                label = item.label,
                                icon = item.icon,
                                accent = item.accent,
                                tight = availableWidthDp < 580f,
                                palette = palette,
                                onClick = item.onClick,
                                testTag = item.testTag,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                dockItems.forEach { item ->
                    TabletDockChip(
                        label = item.label,
                        icon = item.icon,
                        accent = item.accent,
                        tight = tightDock,
                        palette = palette,
                        onClick = item.onClick,
                        testTag = item.testTag,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private data class TabletDockSpec(
    val label: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit,
    val testTag: String,
)

@Composable
private fun TabletDashboardHeader(
    isConnected: Boolean,
    isSim: Boolean,
    deviceName: String,
    linkHealth: com.example.openobd.domain.transport.VehicleLinkHealth,
    totalAlerts: Int,
    unitSystem: UnitSystem,
    availableWidthDp: Float,
    showSubtitle: Boolean,
    palette: GaugeSkinPalette,
    onToggleUnits: () -> Unit,
    onSwitchToFullFeed: () -> Unit,
    onOpenCustomizer: () -> Unit,
    onOpenCockpit: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenHondaSuite: () -> Unit,
    onOpenObdbBrowser: () -> Unit,
    onOpenOpendbc: () -> Unit,
    onOpenCaruspex: () -> Unit,
    onOpenMotorsportDtc: () -> Unit,
    onOpenPerfHub: () -> Unit,
    onOpenVehicle360: () -> Unit,
    onOpenOneClickDiag: () -> Unit,
    simpleMode: Boolean,
    onToggleSimpleMode: () -> Unit,
    onOpenToolHub: () -> Unit,
    isFullScreen: Boolean,
    onToggleFullScreen: () -> Unit,
    onLockScreen: () -> Unit,
) {
    val compactActions = availableWidthDp < 740f
    val titleText = when {
        availableWidthDp < 580f -> "LIVE"
        availableWidthDp < 680f -> "TELEMETRY"
        else -> "LIVE TELEMETRY"
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = cappedSp(if (availableWidthDp < 620f) 14f else 16f, 1.12f),
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.7.sp,
                        ),
                        color = palette.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showSubtitle) {
                        Text(
                            text = deviceName,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = cappedSp(9.5f, 1.1f)),
                            color = GunmetalMuted,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                StatusPill(
                    label = when (linkHealth.status) {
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
                    color = when (linkHealth.status) {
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (simpleMode) 6.dp else 2.dp),
            ) {
                if (simpleMode) {
                    HeaderPillButton(
                        label = "Check Car",
                        accent = TelemetryEmerald,
                        borderColor = TelemetryEmerald.copy(alpha = 0.8f),
                        onClick = onOpenOneClickDiag,
                        testTag = "tablet_one_click_diag_button",
                    )
                    HeaderPillButton(
                        label = "Ask AI",
                        accent = OfficialCyan,
                        borderColor = OfficialCyan.copy(alpha = 0.7f),
                        onClick = onOpenVehicle360,
                        testTag = "tablet_v360_button",
                    )
                    HeaderPillButton(
                        label = "Tools",
                        accent = palette.textPrimary,
                        borderColor = palette.border,
                        onClick = onOpenToolHub,
                        testTag = "tablet_open_tools_button",
                    )
                    HeaderPillButton(
                        label = "Pro View",
                        accent = AmberWarning,
                        borderColor = AmberWarning.copy(alpha = 0.55f),
                        onClick = onToggleSimpleMode,
                        testTag = "tablet_mode_toggle_button",
                    )
                    if (isFullScreen) {
                        HeaderPillButton(
                            label = "Exit FS",
                            accent = OfficialCyan,
                            borderColor = OfficialCyan.copy(alpha = 0.6f),
                            onClick = onToggleFullScreen,
                            testTag = "tablet_fullscreen_button",
                        )
                    }
                    IconButton(
                        onClick = onLockScreen,
                        modifier = Modifier.testTag("tablet_lock_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Lock screen touch",
                            tint = SteelSilver,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                } else {
                HeaderPillButton(
                    label = "Simple",
                    accent = TelemetryEmerald,
                    borderColor = TelemetryEmerald.copy(alpha = 0.7f),
                    onClick = onToggleSimpleMode,
                    testTag = "tablet_mode_toggle_button",
                )
                HeaderPillButton(
                    label = if (unitSystem == UnitSystem.METRIC) "KM/H" else "MPH",
                    accent = palette.textPrimary,
                    borderColor = palette.border,
                    onClick = onToggleUnits,
                    testTag = "tablet_units_toggle",
                )
                HeaderPillButton(
                    label = if (compactActions) "ALL" else "ALL FEED",
                    accent = OfficialCyan,
                    borderColor = OfficialCyan.copy(alpha = 0.5f),
                    onClick = onSwitchToFullFeed,
                    testTag = "tablet_switch_full_feed_button",
                )
                HeaderPillButton(
                    label = "HDS",
                    accent = CrimsonRedline,
                    borderColor = CrimsonRedline.copy(alpha = 0.6f),
                    onClick = onOpenHondaSuite,
                    testTag = "tablet_honda_suite_button",
                )
                HeaderPillButton(
                    label = "OBDb",
                    accent = TelemetryEmerald,
                    borderColor = TelemetryEmerald.copy(alpha = 0.55f),
                    onClick = onOpenObdbBrowser,
                    testTag = "tablet_obdb_button",
                )
                HeaderPillButton(
                    label = "DBC",
                    accent = AmberWarning,
                    borderColor = AmberWarning.copy(alpha = 0.55f),
                    onClick = onOpenOpendbc,
                    testTag = "tablet_opendbc_button",
                )
                HeaderPillButton(
                    label = "CPX",
                    accent = OfficialCyan,
                    borderColor = OfficialCyan.copy(alpha = 0.55f),
                    onClick = onOpenCaruspex,
                    testTag = "tablet_caruspex_button",
                )
                HeaderPillButton(
                    label = "ENG",
                    accent = TelemetryEmerald,
                    borderColor = TelemetryEmerald.copy(alpha = 0.55f),
                    onClick = onOpenMotorsportDtc,
                    testTag = "tablet_race_engineer_button",
                )
                HeaderPillButton(
                    label = "ONE",
                    accent = OfficialCyan,
                    borderColor = OfficialCyan.copy(alpha = 0.65f),
                    onClick = onOpenPerfHub,
                    testTag = "tablet_perf_hub_button",
                )
                HeaderPillButton(
                    label = "DIAG",
                    accent = TelemetryEmerald,
                    borderColor = TelemetryEmerald.copy(alpha = 0.8f),
                    onClick = onOpenOneClickDiag,
                    testTag = "tablet_one_click_diag_button",
                )
                HeaderPillButton(
                    label = "360°",
                    accent = TelemetryEmerald,
                    borderColor = TelemetryEmerald.copy(alpha = 0.7f),
                    onClick = onOpenVehicle360,
                    testTag = "tablet_v360_button",
                )
                HeaderPillButton(
                    label = if (isFullScreen) "EXIT" else "FS",
                    accent = if (isFullScreen) OfficialCyan else Color.LightGray,
                    borderColor = (if (isFullScreen) OfficialCyan else Color.Gray).copy(alpha = 0.5f),
                    onClick = onToggleFullScreen,
                    testTag = "tablet_fullscreen_button",
                )
                HeaderPillButton(
                    label = "LOCK",
                    accent = CrimsonRedline,
                    borderColor = CrimsonRedline.copy(alpha = 0.55f),
                    onClick = onLockScreen,
                    testTag = "tablet_lock_button",
                )
                IconButton(
                    onClick = onOpenAlerts,
                    modifier = Modifier.testTag("dashboard_alerts_header_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = "Alerts and thresholds",
                        tint = if (totalAlerts > 0) CrimsonRedline else AmberWarning,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onOpenCustomizer,
                    modifier = Modifier.testTag("dashboard_customize_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DashboardCustomize,
                        contentDescription = "Customize dashboard gauges",
                        tint = OfficialCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (availableWidthDp >= 560f) {
                    IconButton(
                        onClick = onOpenCockpit,
                        modifier = Modifier.testTag("dashboard_cockpit_header_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Dashboard,
                            contentDescription = "Open fullscreen drive cockpit",
                            tint = TelemetryEmerald,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (!compactActions) {
                    IconButton(
                        onClick = onOpenCamera,
                        modifier = Modifier.testTag("dashboard_scan_part_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = "Scan broken part",
                            tint = palette.textMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onOpenExport,
                    modifier = Modifier.testTag("dashboard_share_report_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Export session log or report",
                        tint = palette.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun HeaderPillButton(
    label: String,
    accent: Color,
    borderColor: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = cappedSp(10f, 1.12f),
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
