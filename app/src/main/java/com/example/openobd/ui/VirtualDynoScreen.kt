package com.example.openobd.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.drag.DragRunSnapshot
import com.example.openobd.domain.drag.DragRunState
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dyno.DynoAxisMode
import com.example.openobd.domain.dyno.DynoRunResult
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.dyno.PowerEstimationMode
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.domain.dyno.VirtualDynoEngine
import com.example.openobd.ui.components.DynoCurveChart
import com.example.openobd.ui.components.DynoVehicleConfigCard
import com.example.openobd.ui.components.LivePowerTorqueChartCard
import com.example.openobd.ui.components.SectionHeader
import com.example.openobd.ui.components.SimulatedDrumDynoCard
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

private const val LIVE_PULL_ID = -1L

@Composable
fun VirtualDynoScreen(
    dynoConfig: DynoVehicleConfig,
    savedRuns: List<SavedDragRun>,
    liveDragState: DragRunSnapshot,
    vehicleLabel: String,
    unitSystem: UnitSystem,
    isObdConnected: Boolean,
    onUpdateDynoConfig: (DynoVehicleConfig) -> Unit,
    onArmLivePull: () -> Unit,
    onStopAndSavePull: () -> Unit,
    onRunSafetySimPull: () -> Unit,
    onOpenDragSuite: () -> Unit,
    onShareDynoSheet: (DynoRunResult) -> Unit,
    onClose: () -> Unit,
    livePowerSamples: List<LivePowerSample> = emptyList(),
    livePowerPeak: LivePowerPeakSummary = LivePowerPeakSummary(),
    latestSnapshot: VehicleHealthSnapshot? = null,
    livePowerFuelProfile: PowerFuelProfile = PowerFuelProfile.GASOLINE,
    livePowerMode: PowerEstimationMode = PowerEstimationMode.MAF_RPM,
    isSimulatedConnection: Boolean = false,
    onSelectLivePowerFuelProfile: (PowerFuelProfile) -> Unit = {},
    onSelectLivePowerMode: (PowerEstimationMode) -> Unit = {},
    onUpdateVehicleWeightKg: (Double) -> Unit = {},
    onUpdateEngineDisplacementL: (Double) -> Unit = {},
    onResetLivePowerChart: () -> Unit = {},
    onExportLiveDyno: (com.example.openobd.domain.export.SessionExportFormat) -> Unit = {},
    onExportDrumDynoCsv: (
        com.example.openobd.domain.dyno.DrumDynoCurveSummary,
        com.example.openobd.domain.dyno.DrumDynoCurveSummary?,
        String,
    ) -> Unit = { _, _, _ -> },
    onExportDrumDynoPdf: (
        com.example.openobd.domain.dyno.DrumDynoCurveSummary,
        com.example.openobd.domain.dyno.DrumDynoCurveSummary?,
        String,
    ) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val speedUnit = if (unitSystem == UnitSystem.METRIC) "km/h" else "mph"
    val speedFactor = if (unitSystem == UnitSystem.METRIC) 1.0 else 0.621371192
    val torqueUnit = if (unitSystem == UnitSystem.METRIC) "Nm" else "lb-ft"

    var selectedRunId by remember(savedRuns.firstOrNull()?.id) {
        mutableStateOf(
            when {
                liveDragState.state == DragRunState.RUNNING -> LIVE_PULL_ID
                savedRuns.isNotEmpty() -> savedRuns.first().id
                liveDragState.samples.size >= 3 -> LIVE_PULL_ID
                else -> null
            }
        )
    }
    var compareRunId by remember { mutableStateOf<Long?>(null) }
    var axisMode by remember { mutableStateOf(DynoAxisMode.RPM) }
    var showCrankHp by remember { mutableStateOf(true) }

    // Manual drag calculator inputs (fallback or custom slip testing)
    var manualEtText by remember { mutableStateOf("") }
    var manualTrapText by remember { mutableStateOf("") }
    var manualZero100Text by remember { mutableStateOf("") }

    val activeLiveResult = remember(liveDragState, dynoConfig, vehicleLabel) {
        if (liveDragState.samples.size >= 3) {
            VirtualDynoEngine.analyzeLiveSnapshot(liveDragState, vehicleLabel, dynoConfig)
        } else {
            null
        }
    }

    val primaryRun = remember(selectedRunId, savedRuns) {
        savedRuns.firstOrNull { it.id == selectedRunId }
    }

    val primaryResult = remember(selectedRunId, primaryRun, activeLiveResult, dynoConfig) {
        when {
            selectedRunId == LIVE_PULL_ID -> activeLiveResult
            primaryRun != null -> VirtualDynoEngine.analyzeSavedDragRun(primaryRun, dynoConfig)
            activeLiveResult != null -> activeLiveResult
            else -> null
        }
    }

    val compareResult = remember(compareRunId, savedRuns, dynoConfig, selectedRunId) {
        val id = compareRunId ?: return@remember null
        if (id == selectedRunId) return@remember null
        savedRuns.firstOrNull { it.id == id }?.let {
            VirtualDynoEngine.analyzeSavedDragRun(it, dynoConfig)
        }
    }

    val manualEstimate = remember(manualEtText, manualTrapText, manualZero100Text, dynoConfig, unitSystem) {
        val et = manualEtText.toDoubleOrNull()
        val trapRaw = manualTrapText.toDoubleOrNull()
        val trapKmh = trapRaw?.let { if (unitSystem == UnitSystem.METRIC) it else it / 0.621371192 }
        val z100 = manualZero100Text.toDoubleOrNull()
        if (et == null && trapKmh == null && z100 == null) null
        else VirtualDynoEngine.estimateFromDragMetrics(dynoConfig, et, trapKmh, z100)
    }

    val isLiveRunning = liveDragState.state == DragRunState.RUNNING ||
        liveDragState.state == DragRunState.STAGING ||
        liveDragState.state == DragRunState.ARMED

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("virtual_dyno_screen"),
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
                        modifier = Modifier.testTag("dyno_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to dashboard",
                            tint = PureWhite,
                        )
                    }
                    Column {
                        Text(
                            text = "VIRTUAL DYNO",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PureWhite,
                        )
                        Text(
                            text = "WHP · Torque · Weight & Drag Curve Estimator",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(
                        label = if (primaryResult?.isSimulated == true) "SIM" else if (isLiveRunning) "REC" else if (isObdConnected) "LIVE" else "EST",
                        color = when {
                            primaryResult?.isSimulated == true -> AmberWarning
                            isLiveRunning -> CrimsonRedline
                            isObdConnected -> TelemetryEmerald
                            else -> OfficialCyan
                        },
                    )
                    IconButton(
                        onClick = { primaryResult?.let(onShareDynoSheet) },
                        enabled = primaryResult != null && primaryResult.peakWheelHp > 0.0,
                        modifier = Modifier.testTag("dyno_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share dyno sheet",
                            tint = if (primaryResult != null && primaryResult.peakWheelHp > 0.0) SteelSilver else GunmetalDim,
                        )
                    }
                }
            }
        }

        if (livePowerSamples.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onExportLiveDyno(com.example.openobd.domain.export.SessionExportFormat.CSV) },
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dyno_export_csv_button"),
                    ) {
                        Text(
                            text = "Export Dyno CSV (${livePowerSamples.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = OfficialCyan,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = { onExportLiveDyno(com.example.openobd.domain.export.SessionExportFormat.JSON) },
                        border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dyno_export_json_button"),
                    ) {
                        Text(
                            text = "Export JSON",
                            style = MaterialTheme.typography.labelMedium,
                            color = PureWhite,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Hero Peak HP / Torque Summary Card
        item {
            DynoHeroSummaryCard(
                result = primaryResult,
                compareResult = compareResult,
                unitSystem = unitSystem,
                torqueUnit = torqueUnit,
                speedUnit = speedUnit,
                speedFactor = speedFactor,
            )
        }

        // Real-Time MAF + RPM + Vehicle Weight HP & Torque Chart
        item {
            LivePowerTorqueChartCard(
                samples = livePowerSamples,
                peakSummary = livePowerPeak,
                latestSnapshot = latestSnapshot,
                dynoConfig = dynoConfig,
                fuelProfile = livePowerFuelProfile,
                estimationMode = livePowerMode,
                unitSystem = unitSystem,
                isSimulated = isSimulatedConnection,
                onSelectFuelProfile = onSelectLivePowerFuelProfile,
                onSelectEstimationMode = onSelectLivePowerMode,
                onUpdateTotalWeightKg = onUpdateVehicleWeightKg,
                onResetChart = onResetLivePowerChart,
            )
        }

        // Simulated Virtual Drum Dyno (RPM + Engine Load BMEP Curves)
        item {
            SimulatedDrumDynoCard(
                dynoConfig = dynoConfig,
                fuelProfile = livePowerFuelProfile,
                unitSystem = unitSystem,
                livePowerSamples = livePowerSamples,
                latestSnapshot = latestSnapshot,
                isObdConnected = isObdConnected,
                isSimulatedConnection = isSimulatedConnection,
                onSelectFuelProfile = onSelectLivePowerFuelProfile,
                onUpdateDisplacementL = onUpdateEngineDisplacementL,
                onExportCsv = onExportDrumDynoCsv,
                onExportPdf = onExportDrumDynoPdf,
            )
        }

        // Live Pull Controls
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (isLiveRunning) CrimsonRedline.copy(alpha = 0.7f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DYNO PULL CAPTURE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = liveDragState.statusHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLiveRunning) AmberWarning else GunmetalMuted,
                            )
                        }
                        if (isLiveRunning) {
                            Text(
                                text = String.format(Locale.US, "%.0f %s", liveDragState.currentSpeedKmh * speedFactor, speedUnit),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = OfficialCyan,
                            )
                        }
                    }

                    // Real-time WHP / Wheel Torque / Accel G / Drag Loss strip during OBD-II driving or pull
                    livePowerSamples.lastOrNull()?.let { latest ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ElevatedPanel, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("dyno_live_telemetry_strip"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            SecondaryMetric("Live WHP", "${latest.wheelHp.toInt()} whp", CrimsonRedline)
                            val tq = if (unitSystem == UnitSystem.METRIC) latest.wheelTorqueNm else latest.wheelTorqueFtLb
                            SecondaryMetric("Torque", "${tq.toInt()} $torqueUnit", OfficialCyan)
                            SecondaryMetric(
                                "Accel",
                                latest.accelG?.let { String.format(Locale.US, "%+.2fG", it) } ?: "--",
                                TelemetryEmerald,
                            )
                            SecondaryMetric(
                                "RPM",
                                "${latest.rpm.toInt()}",
                                AmberWarning,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isLiveRunning) {
                            Button(
                                onClick = {
                                    onStopAndSavePull()
                                    selectedRunId = LIVE_PULL_ID
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dyno_stop_pull_button"),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop & Analyze")
                            }
                        } else {
                            Button(
                                onClick = {
                                    onArmLivePull()
                                    selectedRunId = LIVE_PULL_ID
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dyno_arm_pull_button"),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Arm Live Pull")
                            }
                            OutlinedButton(
                                onClick = {
                                    onRunSafetySimPull()
                                    selectedRunId = LIVE_PULL_ID
                                },
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dyno_sim_pull_button"),
                            ) {
                                Icon(Icons.Filled.Bolt, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sim Pull", color = AmberWarning)
                            }
                        }
                    }
                }
            }
        }

        // Source Run & Comparison Overlay Picker
        if (savedRuns.isNotEmpty() || activeLiveResult != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeader(title = "Select Pull Source")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (activeLiveResult != null) {
                            FilterChip(
                                selected = selectedRunId == LIVE_PULL_ID,
                                onClick = { selectedRunId = LIVE_PULL_ID },
                                label = { Text(activeLiveResult.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                    selectedLabelColor = PureWhite,
                                    labelColor = GunmetalMuted,
                                ),
                                modifier = Modifier.testTag("dyno_source_live"),
                            )
                        }
                        savedRuns.forEach { run ->
                            FilterChip(
                                selected = selectedRunId == run.id,
                                onClick = { selectedRunId = run.id },
                                label = {
                                    val tag = if (run.isSimulated) " (Sim)" else ""
                                    Text("Run #${run.id}$tag", fontSize = 11.sp)
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline.copy(alpha = 0.24f),
                                    selectedLabelColor = PureWhite,
                                    labelColor = GunmetalMuted,
                                ),
                                modifier = Modifier.testTag("dyno_source_run_${run.id}"),
                            )
                        }
                    }

                    if (savedRuns.size >= 2) {
                        Text(
                            text = "Overlay Compare Run",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = compareRunId == null,
                                onClick = { compareRunId = null },
                                label = { Text("None", fontSize = 11.sp) },
                                modifier = Modifier.testTag("dyno_compare_none"),
                            )
                            savedRuns.filter { it.id != selectedRunId }.forEach { run ->
                                FilterChip(
                                    selected = compareRunId == run.id,
                                    onClick = { compareRunId = if (compareRunId == run.id) null else run.id },
                                    label = {
                                        val tag = if (run.isSimulated) " (Sim)" else ""
                                        Text("vs #${run.id}$tag", fontSize = 11.sp)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                        selectedLabelColor = PureWhite,
                                        labelColor = GunmetalMuted,
                                    ),
                                    modifier = Modifier.testTag("dyno_compare_run_${run.id}"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Interactive Dyno Curve Chart
        item {
            DynoCurveChart(
                result = primaryResult,
                compareResult = compareResult,
                unitSystem = unitSystem,
                axisMode = axisMode,
                showCrankHp = showCrankHp,
                onSelectAxis = { axisMode = it },
                onToggleCrankHp = { showCrankHp = !showCrankHp },
            )
            if (primaryResult != null) {
                Text(
                    text = primaryResult.dataQualityNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = GunmetalMuted,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        // Empty State Action Banner
        if (primaryResult == null && savedRuns.isEmpty()) {
            item {
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = null,
                            tint = OfficialCyan,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "No acceleration runs logged yet",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                        Text(
                            text = "Tap Sim Pull above to preview a full dyno curve safely, or open the Drag Timing Suite to log a closed-track run.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                        OutlinedButton(
                            onClick = onOpenDragSuite,
                            modifier = Modifier.testTag("dyno_open_drag_suite_button"),
                        ) {
                            Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Drag Timing Suite")
                        }
                    }
                }
            }
        }

        // Vehicle Weight, Drivetrain & Environment Config
        item {
            DynoVehicleConfigCard(
                config = dynoConfig,
                unitSystem = unitSystem,
                onUpdateConfig = onUpdateDynoConfig,
            )
        }

        // Drag-Run Cross-Check & Manual Time-Slip Estimator
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dyno_drag_estimator_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "DRAG SLIP POWER ESTIMATOR",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "Cross-checks wheel & crank HP from 1/4 mile trap speed, ET, and 0–100 km/h using your configured vehicle weight.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                    )

                    primaryResult?.dragEstimate?.let { est ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            EstimateCell("1/4 Trap WHP", est.quarterMileTrapWhp, est.quarterMileTrapBhp, OfficialCyan, Modifier.weight(1f))
                            EstimateCell("1/4 ET WHP", est.quarterMileEtWhp, est.quarterMileEtBhp, TelemetryEmerald, Modifier.weight(1f))
                            EstimateCell("0–100 Peak", est.zeroTo100PeakEstWhp, null, AmberWarning, Modifier.weight(1f))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = manualEtText,
                            onValueChange = { manualEtText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("1/4 ET (s)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = dynoTextFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dyno_manual_et_input"),
                        )
                        OutlinedTextField(
                            value = manualTrapText,
                            onValueChange = { manualTrapText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Trap ($speedUnit)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = dynoTextFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dyno_manual_trap_input"),
                        )
                        OutlinedTextField(
                            value = manualZero100Text,
                            onValueChange = { manualZero100Text = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("0–100 (s)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = dynoTextFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dyno_manual_z100_input"),
                        )
                    }

                    manualEstimate?.let { est ->
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                EstimateCell("Manual Trap", est.quarterMileTrapWhp, est.quarterMileTrapBhp, OfficialCyan, Modifier.weight(1f))
                                EstimateCell("Manual ET", est.quarterMileEtWhp, est.quarterMileEtBhp, TelemetryEmerald, Modifier.weight(1f))
                                EstimateCell("0–100 Est", est.zeroTo100PeakEstWhp, null, AmberWarning, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun DynoHeroSummaryCard(
    result: DynoRunResult?,
    compareResult: DynoRunResult?,
    unitSystem: UnitSystem,
    torqueUnit: String,
    speedUnit: String,
    speedFactor: Double,
) {
    val whpVal = result?.takeIf { it.peakWheelHp > 0.0 }?.peakWheelHp
    val bhpVal = result?.takeIf { it.peakCrankHp > 0.0 }?.peakCrankHp
    val kwVal = result?.takeIf { it.peakWheelKw > 0.0 }?.peakWheelKw
    val tqVal = if (unitSystem == UnitSystem.METRIC) result?.peakWheelTorqueNm else result?.peakWheelTorqueFtLb
    val cmpWhp = compareResult?.takeIf { it.peakWheelHp > 0.0 }?.peakWheelHp
    val cmpTq = if (unitSystem == UnitSystem.METRIC) compareResult?.peakWheelTorqueNm else compareResult?.peakWheelTorqueFtLb

    val hpDelta = if (whpVal != null && cmpWhp != null) whpVal - cmpWhp else null
    val tqDelta = if (tqVal != null && cmpTq != null) tqVal - cmpTq else null

    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.50f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dyno_hero_summary_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WHEEL HORSEPOWER",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                        color = GunmetalMuted,
                    )
                    Text(
                        text = whpVal?.let { String.format(Locale.US, "%.0f", it) } ?: "--",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                        color = CrimsonRedline,
                    )
                    val hpSub = buildString {
                        if (kwVal != null) append("${String.format(Locale.US, "%.0f", kwVal)} kW")
                        result?.peakWheelHpRpm?.let {
                            if (isNotEmpty()) append(" · ")
                            append("@ ${it.toInt()} RPM")
                        } ?: result?.peakWheelHpSpeedKmh?.let {
                            if (isNotEmpty()) append(" · ")
                            append("@ ${(it * speedFactor).toInt()} $speedUnit")
                        }
                    }
                    Text(
                        text = hpSub.ifBlank { "WHP peak" },
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelSilver,
                    )
                    hpDelta?.let {
                        Text(
                            text = String.format(Locale.US, "%+.0f whp vs cmp", it),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (it >= 0) TelemetryEmerald else CrimsonRedline,
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WHEEL TORQUE ($torqueUnit)",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                        color = GunmetalMuted,
                    )
                    Text(
                        text = tqVal?.let { String.format(Locale.US, "%.0f", it) } ?: "--",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Black),
                        color = OfficialCyan,
                    )
                    val tqSub = result?.peakWheelTorqueRpm?.let { "@ ${it.toInt()} RPM" }
                        ?: if (result != null) "Needs RPM PID" else "$torqueUnit peak"
                    Text(
                        text = tqSub,
                        style = MaterialTheme.typography.labelSmall,
                        color = SteelSilver,
                    )
                    tqDelta?.let {
                        Text(
                            text = String.format(Locale.US, "%+.0f %s vs cmp", it, torqueUnit),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (it >= 0) TelemetryEmerald else CrimsonRedline,
                        )
                    }
                }
            }

            // Secondary metrics bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonSurface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SecondaryMetric("Est. Crank", bhpVal?.let { "${it.toInt()} bhp" } ?: "--", AmberWarning)
                SecondaryMetric(
                    "Power / Wt",
                    result?.takeIf { it.powerToWeightHpPerTon > 0.0 }?.let { String.format(Locale.US, "%.0f whp/t", it.powerToWeightHpPerTon) } ?: "--",
                    TelemetryEmerald,
                )
                SecondaryMetric(
                    "Loss",
                    result?.let { "${it.config.drivetrain.label} ${it.config.effectiveLossPct.toInt()}%" } ?: "--",
                    SteelSilver,
                )
            }
        }
    }
}

@Composable
private fun SecondaryMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted)
        Text(value, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun EstimateCell(
    label: String,
    whp: Double?,
    bhp: Double?,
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
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = GunmetalMuted, maxLines = 1)
            Text(
                text = whp?.let { "${it.toInt()} whp" } ?: "--",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (whp != null) color else GunmetalDim,
            )
            if (bhp != null) {
                Text(
                    text = "~${bhp.toInt()} bhp",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = SteelSilver,
                )
            }
        }
    }
}

@Composable
private fun dynoTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = OfficialCyan,
    unfocusedLabelColor = GunmetalMuted,
    cursorColor = OfficialCyan,
)
