package com.example.openobd.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.location.GpsTrackerStatus
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.drag.DragRunSnapshot
import com.example.openobd.domain.drag.DragRunState
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.drag.SpeedSourceMode
import com.example.openobd.ui.components.DragTelemetryChart
import com.example.openobd.ui.components.SectionHeader
import com.example.openobd.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonContainer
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun DragTimingScreen(
    dragState: DragRunSnapshot,
    gpsStatus: GpsTrackerStatus,
    savedRuns: List<SavedDragRun>,
    unitSystem: UnitSystem,
    isSimulatorConnected: Boolean,
    isObdConnected: Boolean,
    onSetSourceMode: (SpeedSourceMode) -> Unit,
    onToggleRollout: (Boolean) -> Unit,
    onRequestStartGps: () -> Unit,
    onArmRun: () -> Unit,
    onStopAndSaveRun: () -> Unit,
    onResetRun: () -> Unit,
    onRunSafetySimulation: () -> Unit,
    onShareTimeSlip: (SavedDragRun) -> Unit,
    onExportCsv: (SavedDragRun) -> Unit,
    onExportJson: (SavedDragRun) -> Unit = {},
    onDeleteRun: (Long) -> Unit,
    onOpenDyno: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var inspectedRunId by remember { mutableStateOf<Long?>(null) }
    val inspectedRun = remember(inspectedRunId, savedRuns) {
        savedRuns.firstOrNull { it.id == inspectedRunId }
    }

    val best0100 = remember(savedRuns) {
        savedRuns.filter { !it.isSimulated }.mapNotNull { it.zeroTo100KmhSec }.minOrNull()
    }
    val bestQuarter = remember(savedRuns) {
        savedRuns.filter { !it.isSimulated }.mapNotNull { it.quarterMileSec }.minOrNull()
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) onRequestStartGps()
    }

    LaunchedEffect(Unit) {
        if (gpsStatus.hasPermission && !gpsStatus.isTracking) {
            onRequestStartGps()
        }
    }

    val speedFactor = if (unitSystem == UnitSystem.METRIC) 1.0 else 0.621371
    val speedUnit = if (unitSystem == UnitSystem.METRIC) "km/h" else "mph"
    val distFactor = if (unitSystem == UnitSystem.METRIC) 1.0 else 3.28084
    val distUnit = if (unitSystem == UnitSystem.METRIC) "m" else "ft"

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("drag_timing_screen"),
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
                        modifier = Modifier.testTag("drag_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = PureWhite,
                        )
                    }
                    Column {
                        Text(
                            text = "DRAG TIMING SUITE",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                        )
                        Text(
                            text = if (unitSystem == UnitSystem.METRIC) {
                                "0–100 km/h · 400m · Telemetry Logger"
                            } else {
                                "0–60 mph · 1/4 Mile · Telemetry Logger"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenDyno,
                        modifier = Modifier.testTag("drag_open_dyno_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Flag,
                            contentDescription = "Open Virtual Dyno",
                            tint = CrimsonRedline,
                        )
                    }
                    StatusPill(
                        label = dragState.activeSourceLabel,
                        color = when {
                            dragState.isSimulated -> AmberWarning
                            dragState.activeSourceLabel.contains("GPS") -> OfficialCyan
                            isObdConnected -> TelemetryEmerald
                            else -> GunmetalMuted
                        },
                    )
                }
            }
        }

        // Prominent Safety Simulation Banner when running synthetic test pull
        if (dragState.isSimulated) {
            item {
                Surface(
                    color = AmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(20.dp))
                        Text(
                            text = "SAFETY SIMULATION MODE — Synthetic pull for indoor testing. Use real GPS/OBD only on a closed track.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberOnContainer,
                        )
                    }
                }
            }
        }

        // Source Mode, GPS Permission, and Rollout Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeedSourceMode.entries.forEach { mode ->
                    val selected = dragState.sourceMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSetSourceMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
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
                        modifier = Modifier.testTag("drag_source_${mode.name.lowercase()}"),
                    )
                }

                FilterChip(
                    selected = dragState.useRollout,
                    onClick = { onToggleRollout(!dragState.useRollout) },
                    label = { Text("1ft Rollout", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                        selectedLabelColor = OfficialCyan,
                        containerColor = CarbonSurface,
                        labelColor = SteelSilver,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = dragState.useRollout,
                        borderColor = HairlineDivider,
                        selectedBorderColor = OfficialCyan,
                    ),
                    modifier = Modifier.testTag("drag_rollout_chip"),
                )

                FilterChip(
                    selected = gpsStatus.isTracking,
                    onClick = {
                        if (!gpsStatus.hasPermission) {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                )
                            )
                        } else {
                            onRequestStartGps()
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (gpsStatus.isTracking) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            text = when {
                                !gpsStatus.hasPermission -> "Enable GPS"
                                gpsStatus.latestFix != null && gpsStatus.sampleRateHz >= 0.5 ->
                                    "±${gpsStatus.latestFix.accuracyM.toInt()}m · ${String.format(Locale.US, "%.1fHz", gpsStatus.sampleRateHz)}"
                                gpsStatus.latestFix != null -> "±${gpsStatus.latestFix.accuracyM.toInt()}m"
                                gpsStatus.isTracking -> "Locking…"
                                else -> "GPS Off"
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                        selectedLabelColor = TelemetryEmerald,
                        selectedLeadingIconColor = TelemetryEmerald,
                        containerColor = CarbonSurface,
                        labelColor = AmberWarning,
                    ),
                    modifier = Modifier.testTag("drag_gps_button"),
                )
            }
        }

        // Christmas-Tree Staging & Live Stopwatch Hero Card
        item {
            val stateColor = when (dragState.state) {
                DragRunState.IDLE -> GunmetalMuted
                DragRunState.ARMED -> AmberWarning
                DragRunState.STAGING -> TelemetryEmerald
                DragRunState.RUNNING -> CrimsonRedline
                DragRunState.FINISHED -> OfficialCyan
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, stateColor.copy(alpha = 0.65f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Staging Tree Indicator Lights
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TreeLight("ARM", dragState.state == DragRunState.ARMED || dragState.state == DragRunState.STAGING || dragState.state == DragRunState.RUNNING, AmberWarning)
                        TreeLight("STAGE", dragState.state == DragRunState.STAGING, TelemetryEmerald)
                        TreeLight("GO", dragState.state == DragRunState.RUNNING, CrimsonRedline)
                        TreeLight("FIN", dragState.state == DragRunState.FINISHED, OfficialCyan)
                    }

                    // Stopwatch
                    Text(
                        text = String.format(Locale.US, "%.2f", dragState.elapsedSec) + " s",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (dragState.state == DragRunState.RUNNING) PureWhite else stateColor,
                        modifier = Modifier.testTag("drag_stopwatch_text"),
                    )

                    Text(
                        text = dragState.statusHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )

                    // Live Speed / Distance / Accel G Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HeroMetricBox(
                            label = "SPEED",
                            value = String.format(Locale.US, "%.1f", dragState.currentSpeedKmh * speedFactor),
                            unit = speedUnit,
                            color = OfficialCyan,
                            modifier = Modifier.weight(1f),
                        )
                        HeroMetricBox(
                            label = "DISTANCE",
                            value = String.format(Locale.US, "%.1f", dragState.distanceM * distFactor),
                            unit = distUnit,
                            color = PureWhite,
                            modifier = Modifier.weight(1f),
                        )
                        HeroMetricBox(
                            label = "ACCEL",
                            value = String.format(Locale.US, "%+.2f", dragState.currentAccelG),
                            unit = "G",
                            color = if (dragState.currentAccelG > 0.35) TelemetryEmerald else SteelSilver,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Primary Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (dragState.state) {
                            DragRunState.IDLE, DragRunState.FINISHED -> {
                                Button(
                                    onClick = onArmRun,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("drag_arm_button"),
                                ) {
                                    Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("ARM RUN", fontWeight = FontWeight.Bold)
                                }
                                if (isSimulatorConnected || !isObdConnected) {
                                    OutlinedButton(
                                        onClick = onRunSafetySimulation,
                                        border = BorderStroke(1.dp, AmberWarning),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .height(50.dp)
                                            .testTag("drag_safety_sim_button"),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Sim Pull", color = AmberWarning)
                                    }
                                }
                            }
                            DragRunState.ARMED, DragRunState.STAGING -> {
                                OutlinedButton(
                                    onClick = onResetRun,
                                    border = BorderStroke(1.dp, HairlineDivider),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("drag_cancel_button"),
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = SteelSilver, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cancel / Disarm", color = SteelSilver)
                                }
                            }
                            DragRunState.RUNNING -> {
                                Button(
                                    onClick = onStopAndSaveRun,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonContainer),
                                    border = BorderStroke(1.dp, CrimsonRedline),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("drag_stop_button"),
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null, tint = RedlineGlow, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("STOP & SAVE", color = PureWhite, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Split Board (NHRA / Dragy Time Slip)
        item {
            val activeSplits = inspectedRun?.let {
                SplitDisplayData(
                    title = if (it.isSimulated) "Inspecting Saved Run (SIM)" else "Inspecting Saved Run",
                    z60 = it.zeroTo60KmhSec,
                    z100 = it.zeroTo100KmhSec,
                    z60m = it.zeroTo60MphSec,
                    sixtyFt = it.sixtyFtSec,
                    eighth = it.eighthMileSec,
                    eighthTrap = it.eighthMileTrapKmh,
                    quarter = it.quarterMileSec,
                    quarterTrap = it.quarterMileTrapKmh,
                    peakG = it.peakAccelG,
                    slope = it.slopePercent,
                    peakSpeed = it.peakSpeedKmh,
                    roll100200 = it.computeRollingSplitSec(100.0, 200.0),
                    roll60130 = it.computeRollingSplitSec(96.56064, 209.21472),
                )
            } ?: SplitDisplayData(
                title = "Live Run Splits",
                z60 = dragState.splits.zeroTo60KmhSec,
                z100 = dragState.splits.zeroTo100KmhSec,
                z60m = dragState.splits.zeroTo60MphSec,
                sixtyFt = dragState.splits.sixtyFtSec,
                eighth = dragState.splits.eighthMileSec,
                eighthTrap = dragState.splits.eighthMileTrapKmh,
                quarter = dragState.splits.quarterMileSec,
                quarterTrap = dragState.splits.quarterMileTrapKmh,
                peakG = dragState.peakAccelG,
                slope = dragState.slopePercent,
                peakSpeed = dragState.peakSpeedKmh,
                roll100200 = dragState.splits.hundredTo200KmhSec,
                roll60130 = dragState.splits.sixtyTo130MphSec,
            )

            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = activeSplits.title.uppercase(),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        if (inspectedRun != null) {
                            FilterChip(
                                selected = false,
                                onClick = { inspectedRunId = null },
                                label = { Text("Show Live", style = MaterialTheme.typography.labelSmall) },
                            )
                        } else if (activeSplits.slope != null) {
                            val valid = abs(activeSplits.slope) <= 1.0
                            StatusPill(
                                label = String.format(Locale.US, "%+.2f%% %s", activeSplits.slope, if (valid) "VALID" else "SLOPE"),
                                color = if (valid) TelemetryEmerald else AmberWarning,
                                dot = false,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SplitCell("0–100 km/h", SavedDragRun.fmtSec(activeSplits.z100), isPrimary = true, isPb = best0100 != null && activeSplits.z100 == best0100, modifier = Modifier.weight(1f))
                        SplitCell("1/4 Mile", SavedDragRun.fmtSec(activeSplits.quarter), sub = activeSplits.quarterTrap?.let { "@ ${String.format(Locale.US, "%.1f", it * speedFactor)} $speedUnit" }, isPrimary = true, isPb = bestQuarter != null && activeSplits.quarter == bestQuarter, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SplitCell("0–60 km/h", SavedDragRun.fmtSec(activeSplits.z60), modifier = Modifier.weight(1f))
                        SplitCell("0–60 mph", SavedDragRun.fmtSec(activeSplits.z60m), modifier = Modifier.weight(1f))
                        SplitCell("60 ft", SavedDragRun.fmtSec(activeSplits.sixtyFt), modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SplitCell("100–200 km/h", SavedDragRun.fmtSec(activeSplits.roll100200), modifier = Modifier.weight(1f))
                        SplitCell("60–130 mph", SavedDragRun.fmtSec(activeSplits.roll60130), modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SplitCell("1/8 Mile", SavedDragRun.fmtSec(activeSplits.eighth), sub = activeSplits.eighthTrap?.let { "@ ${String.format(Locale.US, "%.1f", it * speedFactor)}" }, modifier = Modifier.weight(1f))
                        SplitCell("Peak G", String.format(Locale.US, "%.2f G", activeSplits.peakG), modifier = Modifier.weight(1f))
                        SplitCell("Top Speed", String.format(Locale.US, "%.1f", activeSplits.peakSpeed * speedFactor), sub = speedUnit, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Telemetry Trace Chart
        item {
            val activeSamples = inspectedRun?.samples ?: dragState.samples
            DragTelemetryChart(
                samples = activeSamples,
                unitSystem = unitSystem,
                zeroTo100Sec = inspectedRun?.zeroTo100KmhSec ?: dragState.splits.zeroTo100KmhSec,
                eighthMileSec = inspectedRun?.eighthMileSec ?: dragState.splits.eighthMileSec,
                quarterMileSec = inspectedRun?.quarterMileSec ?: dragState.splits.quarterMileSec,
                title = if (inspectedRun != null) "Saved Telemetry Trace" else "Live Telemetry Trace",
            )
        }

        // Saved Drag Runs Header
        item {
            SectionHeader(
                title = "Logged Runs (${savedRuns.size})",
                subtitle = "Tap any run to inspect curve · export time slip or CSV",
            )
        }

        if (savedRuns.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                ) {
                    Text(
                        text = "No logged runs yet. Arm a real run on a closed track or tap 'Sim Pull' to test the timing suite safely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        } else {
            items(savedRuns, key = { it.id }) { run ->
                val dateStr = remember(run.timestampMs) {
                    SimpleDateFormat("MMM dd · HH:mm", Locale.US).format(Date(run.timestampMs))
                }
                val selected = inspectedRunId == run.id
                Surface(
                    onClick = { inspectedRunId = if (selected) null else run.id },
                    color = if (selected) ElevatedPanel else CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_drag_run_${run.id}"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "0–100: ${SavedDragRun.fmtSec(run.zeroTo100KmhSec)} · 1/4: ${SavedDragRun.fmtSec(run.quarterMileSec)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = PureWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "$dateStr · ${run.sourceMode.label} · ${run.sampleCount} pts${if (run.isSimulated) " · SIM" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (run.isSimulated) AmberWarning else GunmetalMuted,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onShareTimeSlip(run) },
                                    modifier = Modifier.testTag("share_slip_${run.id}"),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "Share time slip", tint = SteelSilver, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onExportCsv(run) },
                                    modifier = Modifier.testTag("export_csv_${run.id}"),
                                ) {
                                    Icon(Icons.Filled.FileDownload, contentDescription = "Export CSV telemetry", tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onExportJson(run) },
                                    modifier = Modifier.testTag("export_json_${run.id}"),
                                ) {
                                    Icon(Icons.Filled.Code, contentDescription = "Export JSON telemetry", tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (selected) inspectedRunId = null
                                        onDeleteRun(run.id)
                                    },
                                    modifier = Modifier.testTag("delete_run_${run.id}"),
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete run", tint = CrimsonRedline, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class SplitDisplayData(
    val title: String,
    val z60: Double?,
    val z100: Double?,
    val z60m: Double?,
    val sixtyFt: Double?,
    val eighth: Double?,
    val eighthTrap: Double?,
    val quarter: Double?,
    val quarterTrap: Double?,
    val peakG: Double,
    val slope: Double?,
    val peakSpeed: Double,
    val roll100200: Double? = null,
    val roll60130: Double? = null,
)

@Composable
private fun TreeLight(label: String, lit: Boolean, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(if (lit) color else color.copy(alpha = 0.16f)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = if (lit) color else GunmetalDim,
        )
    }
}

@Composable
private fun HeroMetricBox(
    label: String,
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HairlineDivider),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalMuted)
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1)
            Text(unit, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim)
        }
    }
}

@Composable
private fun SplitCell(
    label: String,
    value: String,
    sub: String? = null,
    isPrimary: Boolean = false,
    isPb: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = if (isPrimary) ElevatedPanel else ObsidianBlack.copy(alpha = 0.6f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isPb -> AmberWarning
                isPrimary -> OfficialCyan.copy(alpha = 0.35f)
                else -> HairlineDivider
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted, maxLines = 1)
                if (isPb) {
                    Text("PB", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = AmberWarning)
                }
            }
            Text(
                text = value,
                style = if (isPrimary) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isPb) AmberWarning else if (isPrimary) PureWhite else SteelSilver,
                maxLines = 1,
            )
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalDim, maxLines = 1)
            }
        }
    }
}
