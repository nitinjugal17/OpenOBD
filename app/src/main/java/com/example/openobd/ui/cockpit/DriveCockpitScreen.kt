package com.example.openobd.ui.cockpit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.gforce.GForceUiState
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TpmsUiState
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.ui.ConnectionUiState
import com.example.openobd.ui.cappedSp
import com.example.openobd.ui.compactUnitLabel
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
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Adaptive, zero-scroll one-window driving cockpit unifying ALL live telemetry feeds
 * (Speed, RPM shift lights, Engine/Fuel/Trim, WHP/Torque, G-Force circle, 4-Corner TPMS,
 * EGT/Turbine, Battery, DPF, Acoustic Noise, and DTCs/Alerts) and auto-fitting robustly
 * to every phone, landscape dash mount, foldable, tablet, and split-screen window.
 */
@Composable
fun DriveCockpitScreen(
    connection: ConnectionUiState,
    snapshot: VehicleHealthSnapshot?,
    unitSystem: UnitSystem,
    onToggleUnitSystem: () -> Unit,
    fuelEconomy: FuelEconomySnapshot,
    livePowerSamples: List<LivePowerSample>,
    gForceUiState: GForceUiState,
    egtUiState: EgtMonitorUiState,
    tpmsUiState: TpmsUiState,
    acousticUiState: AcousticAnalyzerUiState,
    dpfSnapshot: DpfSnapshot?,
    batterySohPct: Double?,
    dtcCount: Int,
    anomalies: List<AnomalyAlert>,
    maxRpm: Int = 7000,
    redlineRpm: Int = 6200,
    dashboardLayout: DashboardLayoutConfig = DashboardLayoutConfig.DEFAULT,
    sessionPeaks: Map<TelemetryMetric, Double> = emptyMap(),
    onOpenDyno: () -> Unit,
    onOpenDragSuite: () -> Unit,
    onOpenGForce: () -> Unit,
    onOpenEgt: () -> Unit,
    onOpenTpms: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenExport: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var keepScreenOn by remember { mutableStateOf(true) }
    var hudMirror by remember { mutableStateOf(false) }
    var layoutOverride by remember { mutableStateOf(CockpitLayoutOverride.AUTO) }

    // Keep screen awake cleanly while driving cockpit is visible
    val view = LocalView.current
    DisposableEffect(view, keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    val isSim = connection.activeDevice?.transportType == TransportType.SIMULATOR
    val isLive = connection.state == ConnectionState.CONNECTED && !isSim
    val usesAtrvFallback = connection.initReport?.usesAtrvFallback == true
    val rpm = snapshot?.rpm ?: 0.0
    val effectiveMaxRpm = dashboardLayout.maxRpm.coerceAtLeast(maxRpm.coerceAtLeast(3000))
    val effectiveRedlineRpm = dashboardLayout.redlineRpm.coerceAtMost(effectiveMaxRpm - 300).coerceAtLeast(1000)
    val (speedVal, speedUnit) = UnitFormatter.formatSpeed(snapshot?.speedKmh, unitSystem)

    val power = CockpitMetricsFormatter.livePower(livePowerSamples.lastOrNull(), unitSystem)
    val econ = CockpitMetricsFormatter.economy(fuelEconomy, unitSystem)
    val egt = CockpitMetricsFormatter.egt(egtUiState, unitSystem)
    val dpf = CockpitMetricsFormatter.dpf(dpfSnapshot)
    val dtc = CockpitMetricsFormatter.dtc(dtcCount, anomalies.size)
    val noise = CockpitMetricsFormatter.acoustic(
        findingCount = acousticUiState.findings.size,
        latestSplDb = acousticUiState.latestFrame?.estimatedSplDb,
    )

    val pinnedCells = remember(
        dashboardLayout,
        snapshot,
        fuelEconomy,
        unitSystem,
        batterySohPct,
        sessionPeaks,
        usesAtrvFallback,
    ) {
        val baseMetrics = dashboardLayout.pinnedMetrics.distinct()
        val extraHeroMetrics = listOf(
            dashboardLayout.heroMetric,
            dashboardLayout.heroSecondaryLeft,
            dashboardLayout.heroSecondaryRight,
        ).filter { it != TelemetryMetric.RPM && it != TelemetryMetric.SPEED && it !in baseMetrics }
        val mergedLayout = dashboardLayout.copy(pinnedMetrics = (baseMetrics + extraHeroMetrics).distinct())
        CockpitMetricsFormatter.fromDashboardLayout(
            layout = mergedLayout,
            snapshot = snapshot,
            fuel = fuelEconomy,
            units = unitSystem,
            batterySohPct = batterySohPct,
            sessionPeaks = sessionPeaks,
            usesAtrvFallback = usesAtrvFallback,
        )
    }
    val systemCells = listOf(egt, noise, dpf, dtc)
    val allCells = remember(pinnedCells, systemCells) { pinnedCells + systemCells }

    val customHeroBadge = remember(dashboardLayout, snapshot, unitSystem, fuelEconomy, sessionPeaks, usesAtrvFallback) {
        val heroMetric = dashboardLayout.heroMetric
        if (heroMetric != TelemetryMetric.RPM && heroMetric != TelemetryMetric.SPEED) {
            val formatted = heroMetric.formatMetric(
                snapshot = snapshot,
                unitSystem = unitSystem,
                peakRaw = sessionPeaks[heroMetric],
                usesAtrvFallback = usesAtrvFallback,
                maxRpmOverride = effectiveMaxRpm,
                redlineRpmOverride = effectiveRedlineRpm,
                fuelEconomy = fuelEconomy,
            )
            "${heroMetric.shortLabel} ${formatted.valueText}${formatted.unitText}"
        } else {
            null
        }
    }

    Surface(
        color = ObsidianBlack,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { scaleX = if (hudMirror) -1f else 1f }
            .testTag("drive_cockpit_screen"),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            val availableWidthDp = maxWidth.value
            val formFactor = CockpitLayoutResolver.resolve(
                maxWidthDp = availableWidthDp,
                maxHeightDp = maxHeight.value,
                override = layoutOverride,
            )

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (dashboardLayout.showShiftLights) {
                    ShiftLightBar(
                        rpm = rpm,
                        redlineRpm = effectiveRedlineRpm,
                        maxRpm = effectiveMaxRpm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (formFactor == CockpitFormFactor.COMPACT_LANDSCAPE) 6.dp else 8.dp),
                    )
                }

                // Slim control bar (always fits single line)
                CockpitTopBar(
                    isLive = isLive,
                    isSim = isSim,
                    selectedPidCount = pinnedCells.size,
                    unitSystem = unitSystem,
                    keepScreenOn = keepScreenOn,
                    hudMirror = hudMirror,
                    layoutOverride = layoutOverride,
                    formFactor = formFactor,
                    onToggleUnits = onToggleUnitSystem,
                    onToggleKeepOn = { keepScreenOn = !keepScreenOn },
                    onToggleHud = { hudMirror = !hudMirror },
                    onCycleLayout = {
                        val entries = CockpitLayoutOverride.entries
                        layoutOverride = entries[(layoutOverride.ordinal + 1) % entries.size]
                    },
                    onOpenExport = onOpenExport,
                    onClose = onClose,
                )

                // Main adaptive telemetry viewport filling 100% remaining height
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when (formFactor) {
                        CockpitFormFactor.COMPACT_PORTRAIT -> {
                            CompactPortraitCockpit(
                                speedVal = speedVal,
                                speedUnit = speedUnit,
                                rpm = rpm,
                                maxRpm = effectiveMaxRpm,
                                redlineRpm = effectiveRedlineRpm,
                                customHeroBadge = customHeroBadge,
                                power = power,
                                econ = econ,
                                cells = allCells,
                                columns = CockpitLayoutResolver.gridColumns(formFactor, allCells.size),
                                gForceUiState = gForceUiState,
                                tpmsUiState = tpmsUiState,
                                unitSystem = unitSystem,
                                onOpenGForce = onOpenGForce,
                                onOpenTpms = onOpenTpms,
                            )
                        }

                        CockpitFormFactor.COMPACT_LANDSCAPE -> {
                            LandscapeClusterCockpit(
                                speedVal = speedVal,
                                speedUnit = speedUnit,
                                rpm = rpm,
                                maxRpm = effectiveMaxRpm,
                                redlineRpm = effectiveRedlineRpm,
                                customHeroBadge = customHeroBadge,
                                power = power,
                                econ = econ,
                                leftCells = pinnedCells,
                                leftColumns = CockpitLayoutResolver.landscapeLeftColumns(pinnedCells.size),
                                rightTopCells = systemCells,
                                gForceUiState = gForceUiState,
                                tpmsUiState = tpmsUiState,
                                unitSystem = unitSystem,
                                livePowerSamples = livePowerSamples,
                                onOpenGForce = onOpenGForce,
                                onOpenTpms = onOpenTpms,
                                showSparkline = false,
                            )
                        }

                        CockpitFormFactor.MEDIUM_PORTRAIT -> {
                            MediumPortraitCockpit(
                                speedVal = speedVal,
                                speedUnit = speedUnit,
                                rpm = rpm,
                                maxRpm = effectiveMaxRpm,
                                redlineRpm = effectiveRedlineRpm,
                                customHeroBadge = customHeroBadge,
                                power = power,
                                econ = econ,
                                cells = allCells,
                                columns = CockpitLayoutResolver.gridColumns(formFactor, allCells.size),
                                gForceUiState = gForceUiState,
                                tpmsUiState = tpmsUiState,
                                unitSystem = unitSystem,
                                livePowerSamples = livePowerSamples,
                                onOpenGForce = onOpenGForce,
                                onOpenTpms = onOpenTpms,
                            )
                        }

                        CockpitFormFactor.EXPANDED_TABLET -> {
                            LandscapeClusterCockpit(
                                speedVal = speedVal,
                                speedUnit = speedUnit,
                                rpm = rpm,
                                maxRpm = effectiveMaxRpm,
                                redlineRpm = effectiveRedlineRpm,
                                customHeroBadge = customHeroBadge,
                                power = power,
                                econ = econ,
                                leftCells = pinnedCells,
                                leftColumns = CockpitLayoutResolver.landscapeLeftColumns(pinnedCells.size),
                                rightTopCells = systemCells,
                                gForceUiState = gForceUiState,
                                tpmsUiState = tpmsUiState,
                                unitSystem = unitSystem,
                                livePowerSamples = livePowerSamples,
                                onOpenGForce = onOpenGForce,
                                onOpenTpms = onOpenTpms,
                                showSparkline = true,
                            )
                        }
                    }
                }

                // Bottom single-row quick-launch dock (fits all 8 buttons without scroll on tablets)
                CockpitQuickDock(
                    compact = formFactor == CockpitFormFactor.COMPACT_PORTRAIT || formFactor == CockpitFormFactor.COMPACT_LANDSCAPE,
                    fitAllInRow = CockpitLayoutResolver.dockFitsWithoutScroll(availableWidthDp),
                    tightLabels = availableWidthDp < 720f,
                    onOpenDyno = onOpenDyno,
                    onOpenDragSuite = onOpenDragSuite,
                    onOpenGForce = onOpenGForce,
                    onOpenEgt = onOpenEgt,
                    onOpenTpms = onOpenTpms,
                    onOpenBattery = onOpenBattery,
                    onOpenAcoustics = onOpenAcoustics,
                    onOpenExport = onOpenExport,
                )
            }
        }
    }
}

@Composable
private fun CockpitTopBar(
    isLive: Boolean,
    isSim: Boolean,
    selectedPidCount: Int,
    unitSystem: UnitSystem,
    keepScreenOn: Boolean,
    hudMirror: Boolean,
    layoutOverride: CockpitLayoutOverride,
    formFactor: CockpitFormFactor,
    onToggleUnits: () -> Unit,
    onToggleKeepOn: () -> Unit,
    onToggleHud: () -> Unit,
    onCycleLayout: () -> Unit,
    onOpenExport: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("cockpit_close_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Exit drive cockpit",
                    tint = PureWhite,
                )
            }
            Column {
                Text(
                    text = "DRIVE COCKPIT",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = PureWhite,
                    maxLines = 1,
                )
                Text(
                    text = when {
                        isLive -> "LIVE · $selectedPidCount PIDs · ${formFactor.name.replace('_', ' ')}"
                        isSim -> "SIM · $selectedPidCount PIDs · ${formFactor.name.replace('_', ' ')}"
                        else -> "STANDBY · $selectedPidCount PIDs · ${formFactor.name.replace('_', ' ')}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = if (isLive) TelemetryEmerald else if (isSim) AmberWarning else GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CockpitPillAction(
                label = layoutOverride.shortLabel,
                accent = OfficialCyan,
                onClick = onCycleLayout,
                testTag = "cockpit_layout_button",
            )
            CockpitPillAction(
                label = if (unitSystem == UnitSystem.METRIC) "KM/H" else "MPH",
                accent = PureWhite,
                onClick = onToggleUnits,
                testTag = "cockpit_units_button",
            )
            IconButton(
                onClick = onToggleKeepOn,
                modifier = Modifier.testTag("cockpit_keep_on_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.WbSunny,
                    contentDescription = if (keepScreenOn) "Disable keep screen on" else "Keep screen on",
                    tint = if (keepScreenOn) AmberWarning else GunmetalDim,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onToggleHud,
                modifier = Modifier.testTag("cockpit_hud_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Flip,
                    contentDescription = "Toggle windshield HUD mirror",
                    tint = if (hudMirror) OfficialCyan else GunmetalDim,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (formFactor != CockpitFormFactor.COMPACT_PORTRAIT) {
                IconButton(
                    onClick = onOpenExport,
                    modifier = Modifier.testTag("cockpit_export_top_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileDownload,
                        contentDescription = "Export telemetry logs",
                        tint = TelemetryEmerald,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactPortraitCockpit(
    speedVal: String,
    speedUnit: String,
    rpm: Double,
    maxRpm: Int,
    redlineRpm: Int,
    customHeroBadge: String?,
    power: CockpitMetricCell,
    econ: CockpitMetricCell,
    cells: List<CockpitMetricCell>,
    columns: Int,
    gForceUiState: GForceUiState,
    tpmsUiState: TpmsUiState,
    unitSystem: UnitSystem,
    onOpenGForce: () -> Unit,
    onOpenTpms: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Hero band: Speed + RPM Arc + Power/Econ
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.25f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeroSpeedRpmBlock(
                    speedVal = speedVal,
                    speedUnit = speedUnit,
                    rpm = rpm,
                    maxRpm = maxRpm,
                    redlineRpm = redlineRpm,
                    customHeroBadge = customHeroBadge,
                    modifier = Modifier
                        .weight(1.3f)
                        .fillMaxHeight(),
                )
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    CockpitCellCard(
                        cell = power,
                        compact = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                    CockpitCellCard(
                        cell = econ,
                        compact = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }

        // Dynamic Telemetry Matrix showing 100% of selected PIDs + system monitors
        CockpitMetricGrid(
            cells = cells,
            columns = columns,
            compact = true,
            spacing = 5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(2.75f),
        )

        // Bottom dual strip: Mini G-Force + 4-Corner TPMS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.92f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MiniGForceCard(
                gForceUiState = gForceUiState,
                onClick = onOpenGForce,
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight(),
            )
            MiniTpmsCard(
                tpmsUiState = tpmsUiState,
                unitSystem = unitSystem,
                onClick = onOpenTpms,
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun MediumPortraitCockpit(
    speedVal: String,
    speedUnit: String,
    rpm: Double,
    maxRpm: Int,
    redlineRpm: Int,
    customHeroBadge: String?,
    power: CockpitMetricCell,
    econ: CockpitMetricCell,
    cells: List<CockpitMetricCell>,
    columns: Int,
    gForceUiState: GForceUiState,
    tpmsUiState: TpmsUiState,
    unitSystem: UnitSystem,
    livePowerSamples: List<LivePowerSample>,
    onOpenGForce: () -> Unit,
    onOpenTpms: () -> Unit,
) {
    val rowCount = ((cells.size + columns - 1) / columns.coerceAtLeast(1)).coerceAtLeast(1)
    val gridWeight = (1.6f + rowCount * 0.25f).coerceIn(2.0f, 3.0f)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.3f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier
                    .weight(1.45f)
                    .fillMaxHeight(),
            ) {
                HeroSpeedRpmBlock(
                    speedVal = speedVal,
                    speedUnit = speedUnit,
                    rpm = rpm,
                    maxRpm = maxRpm,
                    redlineRpm = redlineRpm,
                    customHeroBadge = customHeroBadge,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                )
            }
            MiniGForceCard(
                gForceUiState = gForceUiState,
                onClick = onOpenGForce,
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.85f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CockpitCellCard(power, compact = false, modifier = Modifier.weight(1f).fillMaxHeight())
            CockpitCellCard(econ, compact = false, modifier = Modifier.weight(1f).fillMaxHeight())
            MiniPowerSparkCard(livePowerSamples, modifier = Modifier.weight(1.3f).fillMaxHeight())
        }

        CockpitMetricGrid(
            cells = cells,
            columns = columns,
            compact = false,
            spacing = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(gridWeight),
        )

        MiniTpmsCard(
            tpmsUiState = tpmsUiState,
            unitSystem = unitSystem,
            onClick = onOpenTpms,
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.75f),
        )
    }
}

@Composable
private fun LandscapeClusterCockpit(
    speedVal: String,
    speedUnit: String,
    rpm: Double,
    maxRpm: Int,
    redlineRpm: Int,
    customHeroBadge: String?,
    power: CockpitMetricCell,
    econ: CockpitMetricCell,
    leftCells: List<CockpitMetricCell>,
    leftColumns: Int,
    rightTopCells: List<CockpitMetricCell>,
    gForceUiState: GForceUiState,
    tpmsUiState: TpmsUiState,
    unitSystem: UnitSystem,
    livePowerSamples: List<LivePowerSample>,
    onOpenGForce: () -> Unit,
    onOpenTpms: () -> Unit,
    showSparkline: Boolean,
) {
    val leftWeight = when {
        leftColumns >= 4 -> 1.45f
        leftColumns == 3 -> 1.25f
        else -> 0.98f
    }
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Left column: ALL user-selected PIDs dynamically packed so zero options overflow
        CockpitMetricGrid(
            cells = leftCells,
            columns = leftColumns,
            compact = !showSparkline || leftColumns >= 3,
            spacing = 5.dp,
            modifier = Modifier
                .weight(leftWeight)
                .fillMaxHeight(),
        )

        // Center column: Hero Speed & RPM Arc + WHP/Econ + optional live sparkline
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HeroSpeedRpmBlock(
                    speedVal = speedVal,
                    speedUnit = speedUnit,
                    rpm = rpm,
                    maxRpm = maxRpm,
                    redlineRpm = redlineRpm,
                    customHeroBadge = customHeroBadge,
                    modifier = Modifier
                        .weight(if (showSparkline) 1.55f else 1.85f)
                        .fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.75f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    CockpitCellCard(power, compact = !showSparkline, modifier = Modifier.weight(1f).fillMaxHeight())
                    CockpitCellCard(econ, compact = !showSparkline, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                if (showSparkline) {
                    MiniPowerSparkCard(
                        samples = livePowerSamples,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.68f),
                    )
                }
            }
        }

        // Right column: EGT/Noise/DPF/DTC + Mini G-G Circle + 4-Corner TPMS
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            CockpitMetricGrid(
                cells = rightTopCells,
                columns = 2,
                compact = !showSparkline,
                spacing = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.3f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.15f),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                MiniGForceCard(
                    gForceUiState = gForceUiState,
                    onClick = onOpenGForce,
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                )
                MiniTpmsCard(
                    tpmsUiState = tpmsUiState,
                    unitSystem = unitSystem,
                    onClick = onOpenTpms,
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun CockpitMetricGrid(
    cells: List<CockpitMetricCell>,
    columns: Int,
    compact: Boolean,
    spacing: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val safeCols = columns.coerceAtLeast(1)
    val rows = cells.chunked(safeCols)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        rows.forEach { rowCells ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                rowCells.forEach { cell ->
                    CockpitCellCard(
                        cell = cell,
                        compact = compact,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                val emptySlots = safeCols - rowCells.size
                repeat(emptySlots) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HeroSpeedRpmBlock(
    speedVal: String,
    speedUnit: String,
    rpm: Double,
    maxRpm: Int,
    redlineRpm: Int,
    customHeroBadge: String? = null,
    modifier: Modifier = Modifier,
) {
    val rpmFrac = (rpm / maxRpm.coerceAtLeast(1000)).coerceIn(0.0, 1.0).toFloat()
    val redFrac = (redlineRpm.toFloat() / maxRpm.coerceAtLeast(1000)).coerceIn(0.5f, 0.98f)
    val arcColor = when {
        rpm >= redlineRpm -> CrimsonRedline
        rpm >= redlineRpm * 0.85 -> AmberWarning
        else -> OfficialCyan
    }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val minDimDp = minOf(maxWidth.value, maxHeight.value)
        val speedSp = (minDimDp * 0.21f).coerceIn(22f, 44f).sp
        val unitSp = (minDimDp * 0.062f).coerceIn(8.5f, 12f).sp
        val rpmSp = (minDimDp * 0.068f).coerceIn(9f, 13f).sp

        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = (size.minDimension * 0.085f).coerceIn(5.dp.toPx(), 12.dp.toPx())
            val d = (size.minDimension - stroke * 1.4f).coerceAtLeast(40f)
            val topLeft = Offset((size.width - d) / 2f, (size.height - d) / 2f)
            val arcSize = Size(d, d)

            // Base arc
            drawArc(
                color = HairlineDivider.copy(alpha = 0.65f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // Redline zone indicator
            drawArc(
                color = CrimsonRedline.copy(alpha = 0.40f),
                startAngle = 135f + 270f * redFrac,
                sweepAngle = 270f * (1f - redFrac),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            // Active RPM sweep
            if (rpmFrac > 0.01f) {
                drawArc(
                    color = arcColor,
                    startAngle = 135f,
                    sweepAngle = 270f * rpmFrac,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = speedVal,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = speedSp,
                    lineHeight = speedSp,
                ),
                color = PureWhite,
                maxLines = 1,
            )
            Text(
                text = speedUnit.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = unitSp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                ),
                color = OfficialCyan,
                maxLines = 1,
            )
            Text(
                text = "${rpm.roundToInt()} RPM",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = rpmSp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = arcColor,
                maxLines = 1,
            )
            if (customHeroBadge != null && minDimDp >= 140f) {
                Text(
                    text = customHeroBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = AmberWarning,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CockpitCellCard(
    cell: CockpitMetricCell,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = toneColor(cell.tone)
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (cell.tone == CockpitTileTone.CRITICAL || cell.tone == CockpitTileTone.CAUTION) {
                accent.copy(alpha = 0.7f)
            } else {
                HairlineDivider
            },
        ),
        modifier = modifier,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val h = maxHeight.value
            val w = maxWidth.value
            val tightH = h < 54f
            val showSub = cell.subText != null && h >= 62f && w >= 88f
            val unitText = compactUnitLabel(cell.unit, w)
            val labelSp = cappedSp(if (compact || tightH || w < 90f) 8.5f else 9.8f, 1.12f)
            val valueBase = when {
                h < 46f || w < 78f -> 12.5f
                compact || tightH || w < 104f || cell.value.length >= 5 -> 14.5f
                h >= 84f && w >= 125f -> 21f
                else -> 18.5f
            }
            val valueSp = cappedSp(valueBase, 1.12f)
            val unitSp = cappedSp(if (compact || tightH || w < 96f) 8.2f else 9.5f, 1.12f)
            val hPad = if (compact || w < 96f) 6.dp else 10.dp
            val vPad = if (tightH) 2.dp else if (compact) 4.dp else 6.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = hPad, vertical = vPad),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = cell.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = labelSp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = labelSp,
                    ),
                    color = GunmetalMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = cell.value,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = valueSp,
                            lineHeight = valueSp,
                        ),
                        color = accent,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = unitText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = unitSp,
                            lineHeight = unitSp,
                        ),
                        color = GunmetalDim,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 1.dp),
                    )
                }
                if (showSub) {
                    Text(
                        text = cell.subText.orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                        ),
                        color = GunmetalDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniGForceCard(
    gForceUiState: GForceUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("cockpit_gforce_tile"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "G-FORCE",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                color = OfficialCyan,
                maxLines = 1,
            )
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(2.dp),
            ) {
                val r = (size.minDimension / 2f).coerceAtLeast(8f)
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(color = HairlineDivider, radius = r, center = center, style = Stroke(1.dp.toPx()))
                drawCircle(color = HairlineDivider.copy(alpha = 0.55f), radius = r * 0.5f, center = center, style = Stroke(1.dp.toPx()))
                drawLine(HairlineDivider.copy(alpha = 0.5f), Offset(center.x - r, center.y), Offset(center.x + r, center.y), 1.dp.toPx())
                drawLine(HairlineDivider.copy(alpha = 0.5f), Offset(center.x, center.y - r), Offset(center.x, center.y + r), 1.dp.toPx())

                val maxG = gForceUiState.range.maxG.coerceAtLeast(0.8f)
                val dx = (gForceUiState.currentLateralG / maxG).coerceIn(-1f, 1f) * r
                val dy = (-gForceUiState.currentLongitudinalG / maxG).coerceIn(-1f, 1f) * r
                val dotCenter = Offset(center.x + dx, center.y + dy)
                drawCircle(color = CrimsonRedline.copy(alpha = 0.3f), radius = 7.dp.toPx(), center = dotCenter)
                drawCircle(color = CrimsonRedline, radius = 3.5.dp.toPx(), center = dotCenter)
            }
            Text(
                text = String.format(Locale.US, "%.2fG · Pk %.2f", gForceUiState.currentCombinedG, gForceUiState.peaks.maxCombinedG),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = FontFamily.Monospace),
                color = PureWhite,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MiniTpmsCard(
    tpmsUiState: TpmsUiState,
    unitSystem: UnitSystem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unit = if (unitSystem == UnitSystem.METRIC) "BAR" else "PSI"
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f)),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("cockpit_tpms_tile"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TPMS", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = TelemetryEmerald)
                Text(unit, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
            }
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TpmsCornerPill("FL", tpmsUiState, TirePosition.FL, unitSystem, Modifier.weight(1f).fillMaxHeight())
                TpmsCornerPill("FR", tpmsUiState, TirePosition.FR, unitSystem, Modifier.weight(1f).fillMaxHeight())
            }
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TpmsCornerPill("RL", tpmsUiState, TirePosition.RL, unitSystem, Modifier.weight(1f).fillMaxHeight())
                TpmsCornerPill("RR", tpmsUiState, TirePosition.RR, unitSystem, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun TpmsCornerPill(
    label: String,
    tpmsUiState: TpmsUiState,
    pos: TirePosition,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val (txt, tone) = CockpitMetricsFormatter.tpmsCornerText(tpmsUiState, pos, unitSystem)
    val accent = toneColor(tone)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(ObsidianBlack.copy(alpha = 0.72f))
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
        Text(
            text = txt,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
        )
    }
}

@Composable
private fun MiniPowerSparkCard(
    samples: List<LivePowerSample>,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.4f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "HP / TORQUE TRACE",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                color = CrimsonRedline,
                maxLines = 1,
            )
            val tail = samples.takeLast(32)
            if (tail.size < 2) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Waiting…", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                }
            } else {
                Canvas(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val w = size.width
                    val h = size.height
                    val maxHp = tail.maxOf { it.wheelHp }.coerceAtLeast(30.0)
                    val maxTq = tail.maxOf { it.wheelTorqueNm }.coerceAtLeast(40.0)
                    val hpPath = Path()
                    val tqPath = Path()
                    tail.forEachIndexed { i, pt ->
                        val x = (i.toFloat() / (tail.size - 1)) * w
                        val yHp = (h * (1.0 - (pt.wheelHp / maxHp).coerceIn(0.0, 1.0))).toFloat()
                        val yTq = (h * (1.0 - (pt.wheelTorqueNm / maxTq).coerceIn(0.0, 1.0))).toFloat()
                        if (i == 0) {
                            hpPath.moveTo(x, yHp)
                            tqPath.moveTo(x, yTq)
                        } else {
                            hpPath.lineTo(x, yHp)
                            tqPath.lineTo(x, yTq)
                        }
                    }
                    drawPath(hpPath, CrimsonRedline, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(tqPath, OfficialCyan, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
private fun ShiftLightBar(
    rpm: Double,
    redlineRpm: Int,
    maxRpm: Int,
    modifier: Modifier = Modifier,
) {
    val segments = 14
    val active = ((rpm / maxRpm.coerceAtLeast(1000)).coerceIn(0.0, 1.0) * segments).roundToInt()
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until segments) {
            val frac = (i + 1).toFloat() / segments
            val on = i < active
            val color = when {
                !on -> HairlineDivider.copy(alpha = 0.45f)
                frac >= redlineRpm.toFloat() / maxRpm.coerceAtLeast(1000) -> CrimsonRedline
                frac >= 0.72f -> AmberWarning
                frac >= 0.48f -> OfficialCyan
                else -> TelemetryEmerald
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(color),
            )
        }
    }
}

@Composable
private fun CockpitQuickDock(
    compact: Boolean,
    fitAllInRow: Boolean,
    tightLabels: Boolean,
    onOpenDyno: () -> Unit,
    onOpenDragSuite: () -> Unit,
    onOpenGForce: () -> Unit,
    onOpenEgt: () -> Unit,
    onOpenTpms: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenExport: () -> Unit,
) {
    val rowModifier = if (fitAllInRow) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(if (tightLabels) 4.dp else 6.dp),
    ) {
        val itemMod = if (fitAllInRow) Modifier.weight(1f) else Modifier.width(if (compact) 72.dp else 88.dp)
        DockButton("Dyno", Icons.Filled.Speed, CrimsonRedline, tightLabels, onOpenDyno, "cockpit_dock_dyno", itemMod)
        DockButton("Drag", Icons.Filled.Timer, AmberWarning, tightLabels, onOpenDragSuite, "cockpit_dock_drag", itemMod)
        DockButton("G-G", Icons.Filled.TrackChanges, OfficialCyan, tightLabels, onOpenGForce, "cockpit_dock_gforce", itemMod)
        DockButton("EGT", Icons.Filled.Whatshot, AmberWarning, tightLabels, onOpenEgt, "cockpit_dock_egt", itemMod)
        DockButton("TPMS", Icons.Filled.TireRepair, TelemetryEmerald, tightLabels, onOpenTpms, "cockpit_dock_tpms", itemMod)
        DockButton("Batt", Icons.Filled.BatteryChargingFull, TelemetryEmerald, tightLabels, onOpenBattery, "cockpit_dock_battery", itemMod)
        DockButton("Noise", Icons.Filled.GraphicEq, OfficialCyan, tightLabels, onOpenAcoustics, "cockpit_dock_noise", itemMod)
        DockButton("Export", Icons.Filled.FileDownload, PureWhite, tightLabels, onOpenExport, "cockpit_dock_export", itemMod)
    }
}

@Composable
private fun DockButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    tightLabel: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = CarbonSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (tightLabel) 4.dp else 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Open $label",
                tint = accent,
                modifier = Modifier.size(if (tightLabel) 14.dp else 16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (tightLabel) 9.5.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = if (tightLabel) 3.dp else 4.dp),
            )
        }
    }
}

@Composable
private fun CockpitPillAction(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        color = ElevatedPanel,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

private fun toneColor(tone: CockpitTileTone): Color = when (tone) {
    CockpitTileTone.NORMAL -> PureWhite
    CockpitTileTone.GOOD -> TelemetryEmerald
    CockpitTileTone.CAUTION -> AmberWarning
    CockpitTileTone.CRITICAL -> CrimsonRedline
    CockpitTileTone.MUTED -> GunmetalDim
}
