package com.example.openobd.ui.gforce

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.gforce.DrivingManeuver
import com.example.openobd.domain.gforce.GForceFilterMode
import com.example.openobd.domain.gforce.GForceMountMode
import com.example.openobd.domain.gforce.GForceRange
import com.example.openobd.domain.gforce.GForceUiState
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonOnContainer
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
fun GForceGaugeScreen(
    uiState: GForceUiState,
    unitSystem: UnitSystem,
    speedKmh: Double?,
    rpm: Double?,
    isObdConnected: Boolean,
    onSelectRange: (GForceRange) -> Unit,
    onSelectMountMode: (GForceMountMode) -> Unit,
    onSelectFilterMode: (GForceFilterMode) -> Unit,
    onTogglePeakPolygon: () -> Unit,
    onToggleInvertLateral: () -> Unit,
    onCalibrateZero: () -> Unit,
    onResetPeaks: () -> Unit,
    onToggleSimulation: () -> Unit,
    loggedSampleCount: Int = 0,
    onExportSession: (com.example.openobd.domain.export.SessionExportFormat) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val speedFactor = if (unitSystem == UnitSystem.METRIC) 1.0 else 0.621371
    val speedUnit = if (unitSystem == UnitSystem.METRIC) "km/h" else "mph"

    val pillColor = when {
        uiState.isSimulating -> AmberWarning
        uiState.isLive -> TelemetryEmerald
        !uiState.hasSensor -> CrimsonRedline
        else -> GunmetalMuted
    }
    val pillLabel = when {
        uiState.isSimulating -> "SIM MODE"
        uiState.isLive && uiState.sampleRateHz >= 1f ->
            String.format(Locale.US, "LIVE %.0f Hz", uiState.sampleRateHz)
        uiState.isLive -> "LIVE"
        !uiState.hasSensor -> "NO SENSOR"
        else -> "STANDBY"
    }

    val maneuverColor = when (uiState.maneuver) {
        DrivingManeuver.HARD_BRAKE, DrivingManeuver.TRAIL_BRAKE_LEFT, DrivingManeuver.TRAIL_BRAKE_RIGHT -> RedlineGlow
        DrivingManeuver.BRAKING -> AmberWarning
        DrivingManeuver.LAUNCH_ACCEL, DrivingManeuver.POWER_EXIT_LEFT, DrivingManeuver.POWER_EXIT_RIGHT -> TelemetryEmerald
        DrivingManeuver.ACCELERATING -> TelemetryEmerald
        DrivingManeuver.CORNER_LEFT, DrivingManeuver.CORNER_RIGHT -> OfficialCyan
        DrivingManeuver.CRUISE -> GunmetalMuted
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("gforce_screen"),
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
                        modifier = Modifier.testTag("gforce_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = PureWhite,
                        )
                    }
                    Column {
                        Text(
                            text = "G-FORCE GAUGE",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                        )
                        Text(
                            text = if (uiState.usesLinearAccel) {
                                "Linear accelerometer · Gravity-compensated"
                            } else {
                                uiState.sensorName
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                }
                StatusPill(label = pillLabel, color = pillColor, dot = true)
            }
        }

        // Prominent Safety Simulation Banner when active
        item {
            AnimatedVisibility(visible = uiState.isSimulating) {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gforce_sim_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Safety Simulation Mode active — sweeping synthetic braking, launch & cornering loads.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberOnContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Missing sensor warning
        item {
            AnimatedVisibility(visible = !uiState.hasSensor && !uiState.isSimulating) {
                Surface(
                    color = CrimsonContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sensors,
                            contentDescription = null,
                            tint = CrimsonOnContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonOnContainer,
                        )
                    }
                }
            }
        }

        // Main Friction Circle Gauge Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Top maneuver + calibration indicator row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            label = uiState.maneuver.label,
                            color = maneuverColor,
                            dot = true,
                        )
                        Text(
                            text = if (uiState.calibration.isCalibrated) "ZEROED" else "UNZEROED",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (uiState.calibration.isCalibrated) TelemetryEmerald else GunmetalDim,
                        )
                    }

                    // Friction Circle G-G Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 360.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        GForceFrictionCircleCanvas(
                            lateralG = uiState.currentLateralG,
                            longitudinalG = uiState.currentLongitudinalG,
                            combinedG = uiState.currentCombinedG,
                            range = uiState.range,
                            peaks = uiState.peaks,
                            trail = uiState.trail,
                            showPeakPolygon = uiState.showPeakPolygon,
                        )
                    }

                    // Live Digital Readout Triad
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GReadoutCell(
                            label = "LATERAL",
                            value = String.format(Locale.US, "%+.2f", uiState.currentLateralG),
                            sub = when {
                                uiState.currentLateralG > 0.05f -> "RIGHT G"
                                uiState.currentLateralG < -0.05f -> "LEFT G"
                                else -> "G"
                            },
                            accent = OfficialCyan,
                            modifier = Modifier.weight(1f),
                        )
                        GReadoutCell(
                            label = "LONGITUDINAL",
                            value = String.format(Locale.US, "%+.2f", uiState.currentLongitudinalG),
                            sub = when {
                                uiState.currentLongitudinalG > 0.05f -> "ACCEL G"
                                uiState.currentLongitudinalG < -0.05f -> "BRAKE G"
                                else -> "G"
                            },
                            accent = if (uiState.currentLongitudinalG < -0.05f) RedlineGlow else TelemetryEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        GReadoutCell(
                            label = "COMBINED",
                            value = String.format(Locale.US, "%.2f", uiState.currentCombinedG),
                            sub = String.format(Locale.US, "PK %.2f G", uiState.peaks.maxCombinedG),
                            accent = AmberWarning,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Action Controls Row (Zero, Reset Peaks, Safety Sim)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onCalibrateZero,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OfficialCyan,
                        contentColor = ObsidianBlack,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gforce_zero_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Zero", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onResetPeaks,
                    border = BorderStroke(1.dp, HairlineDivider),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gforce_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    Text("Reset", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = onToggleSimulation,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isSimulating) CrimsonRedline else ElevatedPanel,
                        contentColor = PureWhite,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gforce_sim_button"),
                ) {
                    Icon(
                        imageVector = if (uiState.isSimulating) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        if (uiState.isSimulating) "Stop" else "Sim",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        // Export Session CSV / JSON
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onExportSession(com.example.openobd.domain.export.SessionExportFormat.CSV) },
                    enabled = loggedSampleCount > 0,
                    border = BorderStroke(1.dp, if (loggedSampleCount > 0) OfficialCyan.copy(alpha = 0.6f) else HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gforce_export_csv_button"),
                ) {
                    Text(
                        text = "Export CSV ($loggedSampleCount)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (loggedSampleCount > 0) OfficialCyan else GunmetalMuted,
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = { onExportSession(com.example.openobd.domain.export.SessionExportFormat.JSON) },
                    enabled = loggedSampleCount > 0,
                    border = BorderStroke(1.dp, if (loggedSampleCount > 0) TelemetryEmerald.copy(alpha = 0.6f) else HairlineDivider),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gforce_export_json_button"),
                ) {
                    Text(
                        text = "Export JSON",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (loggedSampleCount > 0) TelemetryEmerald else GunmetalMuted,
                        maxLines = 1,
                    )
                }
            }
        }

        // 4-Quadrant Peak Hold Envelope
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "PEAK G ENVELOPE",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PeakTile("MAX BRAKE", uiState.peaks.maxBrakeG, RedlineGlow, Modifier.weight(1f))
                        PeakTile("MAX ACCEL", uiState.peaks.maxAccelG, TelemetryEmerald, Modifier.weight(1f))
                        PeakTile("MAX LEFT", uiState.peaks.maxLeftG, OfficialCyan, Modifier.weight(1f))
                        PeakTile("MAX RIGHT", uiState.peaks.maxRightG, OfficialCyan, Modifier.weight(1f))
                    }
                }
            }
        }

        // Scale, Mount, Filter & Display Options
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "CALIBRATION & SCALE",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GForceRange.entries.forEach { range ->
                            FilterChip(
                                selected = uiState.range == range,
                                onClick = { onSelectRange(range) },
                                label = { Text(range.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline,
                                    selectedLabelColor = PureWhite,
                                ),
                                modifier = Modifier.testTag("gforce_range_${range.name.lowercase()}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GForceMountMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.mountMode == mode,
                                onClick = { onSelectMountMode(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan,
                                    selectedLabelColor = ObsidianBlack,
                                ),
                                modifier = Modifier.testTag("gforce_mount_${mode.name.lowercase()}"),
                            )
                        }
                        FilterChip(
                            selected = uiState.showPeakPolygon,
                            onClick = onTogglePeakPolygon,
                            label = { Text("Peak Zone") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald,
                                selectedLabelColor = ObsidianBlack,
                            ),
                            modifier = Modifier.testTag("gforce_peak_polygon_chip"),
                        )
                        FilterChip(
                            selected = uiState.invertLateralAxis,
                            onClick = onToggleInvertLateral,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text("Invert L/R") },
                            modifier = Modifier.testTag("gforce_invert_lat_chip"),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GForceFilterMode.entries.forEach { filter ->
                            FilterChip(
                                selected = uiState.filterMode == filter,
                                onClick = { onSelectFilterMode(filter) },
                                label = { Text("Filter: ${filter.label}") },
                                modifier = Modifier.testTag("gforce_filter_${filter.name.lowercase()}"),
                            )
                        }
                    }
                }
            }
        }

        // Dual-Trace Axis Oscilloscope
        item {
            GForceTimeSeriesChart(
                samples = uiState.waveform,
                range = uiState.range,
            )
        }

        // Live OBD Speed & RPM Context Strip
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "OBD CONTEXT",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GunmetalMuted,
                        )
                        Text(
                            text = if (isObdConnected) "Live ECU speed & RPM linked" else "Connect OBD adapter for speed correlation",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalDim,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("SPEED", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                            Text(
                                text = speedKmh?.let { String.format(Locale.US, "%.0f %s", it * speedFactor, speedUnit) } ?: "--",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = PureWhite,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("RPM", style = MaterialTheme.typography.labelSmall, color = GunmetalDim)
                            Text(
                                text = rpm?.let { String.format(Locale.US, "%.0f", it) } ?: "--",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = PureWhite,
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun GReadoutCell(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = GunmetalDim,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PeakTile(
    label: String,
    valueG: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalMuted,
                maxLines = 1,
            )
            Text(
                text = String.format(Locale.US, "%.2f", valueG),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = color,
                maxLines = 1,
            )
            Text(
                text = "G",
                style = MaterialTheme.typography.labelSmall,
                color = GunmetalDim,
            )
        }
    }
}
