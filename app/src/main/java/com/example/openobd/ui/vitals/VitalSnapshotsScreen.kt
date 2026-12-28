package com.example.openobd.ui.vitals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.vitals.VitalRecorderLiveState
import com.example.openobd.domain.vitals.DiscrepancySeverity
import com.example.openobd.domain.vitals.MultiTripDiscrepancyAnalyzer
import com.example.openobd.domain.vitals.TripComparisonReport
import com.example.openobd.domain.vitals.VehicleVitalSnapshot
import com.example.openobd.domain.vitals.VitalLogRetentionConfig
import com.example.openobd.domain.vitals.VitalMetricDelta
import com.example.openobd.domain.vitals.VitalStorageMath
import com.example.openobd.domain.vitals.VitalTripRecord
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Multi-Trip Vehicle Vital Snapshots, Discrepancy Analyzer & Storage/Interval Manager.
 */
@Composable
fun VitalSnapshotsScreen(
    config: VitalLogRetentionConfig,
    recorderState: VitalRecorderLiveState,
    trips: List<VitalTripRecord>,
    comparisonReport: TripComparisonReport?,
    isVehicleConnected: Boolean,
    isSimulatedConnection: Boolean,
    onUpdateConfig: (VitalLogRetentionConfig) -> Unit,
    onCaptureManual: () -> Unit,
    onCompareTrips: (baselineId: Long, targetId: Long) -> Unit,
    onCompareHistory: (targetId: Long) -> Unit,
    onDeleteTrip: (Long) -> Unit,
    onExportCsv: (tripId: Long?) -> Unit,
    onExportJson: (tripId: Long?) -> Unit,
    onExportDiffCsv: (TripComparisonReport) -> Unit,
    onPruneToQuota: () -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var activeTab by remember { mutableIntStateOf(0) }
    var selectedTargetId by remember(trips) {
        mutableLongStateOf(trips.firstOrNull()?.id ?: -1L)
    }
    var selectedBaselineId by remember(trips) {
        mutableLongStateOf(trips.getOrNull(1)?.id ?: trips.firstOrNull()?.id ?: -1L)
    }
    var useHistoryBaseline by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var nowTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(recorderState.nextScheduledAtMs) {
        while (true) {
            nowTickMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    LaunchedEffect(activeTab, selectedBaselineId, selectedTargetId, useHistoryBaseline, trips.size) {
        if (activeTab == 1 && selectedTargetId > 0L && trips.any { it.id == selectedTargetId }) {
            if (useHistoryBaseline) {
                onCompareHistory(selectedTargetId)
            } else if (selectedBaselineId > 0L && trips.any { it.id == selectedBaselineId }) {
                onCompareTrips(selectedBaselineId, selectedTargetId)
            }
        }
    }

    val stats = recorderState.storageStats
    val statusBadgeColor = when {
        !config.autoRecordEnabled -> GunmetalMuted
        isVehicleConnected && !isSimulatedConnection -> TelemetryEmerald
        isVehicleConnected && isSimulatedConnection && config.includeSimulated -> AmberWarning
        else -> OfficialCyan
    }
    val statusBadgeText = when {
        !config.autoRecordEnabled -> "PAUSED"
        isVehicleConnected && isSimulatedConnection && !config.includeSimulated -> "SIM SKIPPED"
        isVehicleConnected -> "AUTO ${VitalLogRetentionConfig.formatIntervalLabel(config.intervalSec)}"
        else -> "READY · ${VitalLogRetentionConfig.formatIntervalLabel(config.intervalSec)}"
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("vital_snapshots_screen"),
        color = ObsidianBlack,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonSurface)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("vital_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "VITAL SNAPSHOTS & TRIP DIFF",
                            color = PureWhite,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            color = statusBadgeColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.7f)),
                        ) {
                            Text(
                                text = statusBadgeText,
                                color = statusBadgeColor,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "${stats.tripCount} ${if (stats.tripCount == 1) "trip" else "trips"} · ${stats.snapshotCount} ${if (stats.snapshotCount == 1) "log" else "logs"} · ${VitalStorageMath.formatBytes(stats.totalEstimatedBytes)} / ${config.maxStorageMb} MB quota",
                        color = GunmetalMuted,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Button(
                    onClick = onCaptureManual,
                    enabled = isVehicleConnected,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TelemetryEmerald,
                        contentColor = Color.Black,
                        disabledContainerColor = ElevatedPanel,
                        disabledContentColor = GunmetalMuted,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp).testTag("vital_save_now_btn"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Save Now", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Tabs
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = CarbonSurface,
                contentColor = OfficialCyan,
                indicator = { positions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(positions[activeTab]),
                        color = OfficialCyan,
                    )
                },
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Trips & Log (${trips.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("vital_tab_trips"),
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Compare & Diff", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("vital_tab_compare"),
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("Storage", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Filled.Storage, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("vital_tab_storage"),
                )
            }

            when (activeTab) {
                0 -> TripsAndIntervalTab(
                    config = config,
                    recorderState = recorderState,
                    trips = trips,
                    isVehicleConnected = isVehicleConnected,
                    isSimulatedConnection = isSimulatedConnection,
                    nowTickMs = nowTickMs,
                    onUpdateConfig = onUpdateConfig,
                    onCompareWithPrevious = { target ->
                        selectedTargetId = target.id
                        val prior = trips.firstOrNull { it.id != target.id && it.vehicleKey == target.vehicleKey }
                            ?: trips.firstOrNull { it.id != target.id }
                        if (prior != null) {
                            selectedBaselineId = prior.id
                            useHistoryBaseline = false
                        } else {
                            useHistoryBaseline = true
                        }
                        activeTab = 1
                    },
                    onExportCsv = onExportCsv,
                    onExportJson = onExportJson,
                    onDeleteTrip = onDeleteTrip,
                )
                1 -> CompareDiffTab(
                    trips = trips,
                    selectedBaselineId = selectedBaselineId,
                    selectedTargetId = selectedTargetId,
                    useHistoryBaseline = useHistoryBaseline,
                    report = comparisonReport,
                    onSelectBaseline = { id ->
                        selectedBaselineId = id
                        useHistoryBaseline = false
                    },
                    onSelectTarget = { id -> selectedTargetId = id },
                    onToggleHistory = { useHistoryBaseline = it },
                    onExportDiffCsv = onExportDiffCsv,
                )
                else -> StorageTab(
                    config = config,
                    recorderState = recorderState,
                    onUpdateConfig = onUpdateConfig,
                    onPruneToQuota = onPruneToQuota,
                    onExportAllCsv = { onExportCsv(null) },
                    onExportAllJson = { onExportJson(null) },
                    onRequestClearAll = { showClearConfirm = true },
                )
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = CarbonSurface,
            title = { Text("Clear All Vital Snapshots?", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Deletes all ${stats.tripCount} saved trip(s) and ${stats.snapshotCount} snapshot row(s) (${VitalStorageMath.formatBytes(stats.totalEstimatedBytes)}). Export CSV/JSON first if you want a backup.",
                    color = GunmetalMuted,
                    fontSize = 12.5.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                ) {
                    Text("Delete All", color = CrimsonRedline, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = OfficialCyan)
                }
            },
        )
    }
}

@Composable
private fun TripsAndIntervalTab(
    config: VitalLogRetentionConfig,
    recorderState: VitalRecorderLiveState,
    trips: List<VitalTripRecord>,
    isVehicleConnected: Boolean,
    isSimulatedConnection: Boolean,
    nowTickMs: Long,
    onUpdateConfig: (VitalLogRetentionConfig) -> Unit,
    onCompareWithPrevious: (VitalTripRecord) -> Unit,
    onExportCsv: (Long?) -> Unit,
    onExportJson: (Long?) -> Unit,
    onDeleteTrip: (Long) -> Unit,
) {
    val stats = recorderState.storageStats
    val forecast = VitalStorageMath.buildForecastRow(config.intervalSec, config, stats.avgBytesPerSnapshot)
    val nextInSec = recorderState.nextScheduledAtMs?.let { ((it - nowTickMs) / 1000L).coerceAtLeast(0L) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Active Session Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (isVehicleConnected && recorderState.activeTripId != null) TelemetryEmerald.copy(alpha = 0.6f) else HairlineDivider,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    recorderState.activeTripId != null -> "RECORDING · ${recorderState.activeTripVehicleLabel}"
                                    isVehicleConnected && isSimulatedConnection && !config.includeSimulated -> "DEMO CONNECTED (NOT LOGGED)"
                                    isVehicleConnected -> "VEHICLE ONLINE · AUTO PAUSED"
                                    else -> "WAITING FOR VEHICLE CONNECTION"
                                },
                                color = if (recorderState.activeTripId != null) TelemetryEmerald else PureWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = when {
                                    recorderState.activeTripId != null ->
                                        "${recorderState.activeTripSampleCount} ${if (recorderState.activeTripSampleCount == 1) "log" else "logs"} saved · Last: ${recorderState.lastTriggerLabel.ifBlank { "--" }}${nextInSec?.let { " · Next in ${it}s" }.orEmpty()}"
                                    isVehicleConnected && isSimulatedConnection && !config.includeSimulated ->
                                        "Enable 'Include Demo / Sim' below to log simulated trips."
                                    else -> "Connect an OBD-II adapter to automatically record vital snapshots each trip."
                                },
                                color = GunmetalMuted,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = config.autoRecordEnabled,
                            onCheckedChange = { onUpdateConfig(config.copy(autoRecordEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = TelemetryEmerald),
                            modifier = Modifier.testTag("vital_auto_record_switch"),
                        )
                    }
                }
            }
        }

        // Interval Planner & Live Forecast Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Timeline, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Text("SNAPSHOT INTERVAL & LOG FORECAST", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        VitalLogRetentionConfig.INTERVAL_PRESETS_SEC.forEach { sec ->
                            val label = VitalLogRetentionConfig.formatIntervalLabel(sec)
                            FilterChip(
                                selected = config.intervalSec == sec,
                                onClick = { onUpdateConfig(config.copy(intervalSec = sec)) },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = GunmetalMuted,
                                ),
                                modifier = Modifier.testTag("vital_interval_$sec"),
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ForecastTile("LOGS / HR", "${forecast.logsPerHour.toInt()}", OfficialCyan, Modifier.weight(1f))
                        ForecastTile("30 MIN TRIP", "${forecast.logsPer30MinTrip} logs", TelemetryEmerald, Modifier.weight(1f))
                        ForecastTile("DATA / HR", VitalStorageMath.formatBytes(forecast.bytesPerHour), AmberWarning, Modifier.weight(1f))
                        ForecastTile(
                            "QUOTA ROOM",
                            String.format(Locale.US, "%.0f %s", stats.remainingHoursAtInterval, if (stats.remainingHoursAtInterval.toInt() == 1) "hr" else "hrs"),
                            PureWhite,
                            Modifier.weight(1f),
                        )
                    }
                    ToggleRow("Save on Connect & Disconnect", config.saveOnConnectAndDisconnect) {
                        onUpdateConfig(config.copy(saveOnConnectAndDisconnect = it))
                    }
                    ToggleRow("Instant log on new DTC / Critical anomaly", config.saveOnDtcOrCriticalAnomaly) {
                        onUpdateConfig(config.copy(saveOnDtcOrCriticalAnomaly = it))
                    }
                    ToggleRow("Include Demo / Simulator trips (off by default)", config.includeSimulated) {
                        onUpdateConfig(config.copy(includeSimulated = it))
                    }
                }
            }
        }

        // Trip List
        if (trips.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = GunmetalMuted, modifier = Modifier.size(30.dp))
                        Text("No Saved Vital Trips Yet", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Once your OBD-II adapter connects to a real vehicle, OpenOBD AI logs vitals every ${VitalLogRetentionConfig.formatIntervalLabel(config.intervalSec)} automatically for multi-trip comparison.",
                            color = GunmetalMuted,
                            fontSize = 11.5.sp,
                        )
                    }
                }
            }
        } else {
            items(trips, key = { it.id }) { trip ->
                VitalTripCard(
                    trip = trip,
                    isActive = trip.id == recorderState.activeTripId,
                    avgBytesPerSnapshot = stats.avgBytesPerSnapshot,
                    onCompare = { onCompareWithPrevious(trip) },
                    onExportCsv = { onExportCsv(trip.id) },
                    onExportJson = { onExportJson(trip.id) },
                    onDelete = { onDeleteTrip(trip.id) },
                )
            }
        }
    }
}

@Composable
private fun VitalTripCard(
    trip: VitalTripRecord,
    isActive: Boolean,
    avgBytesPerSnapshot: Long,
    onCompare: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onDelete: () -> Unit,
) {
    val dateStr = remember(trip.startedAtMs) {
        SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.US).format(Date(trip.startedAtMs))
    }
    val dtcCount = trip.allDtcCodes.size
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            when {
                isActive -> TelemetryEmerald.copy(alpha = 0.7f)
                dtcCount > 0 -> CrimsonRedline.copy(alpha = 0.6f)
                else -> HairlineDivider
            },
        ),
        modifier = Modifier.fillMaxWidth().testTag("vital_trip_card_${trip.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            trip.vehicleLabel,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isActive) {
                            MiniBadge("LIVE", TelemetryEmerald)
                        }
                        if (trip.isSimulated) {
                            MiniBadge("SIM", AmberWarning)
                        }
                        if (dtcCount > 0) {
                            MiniBadge("$dtcCount DTC", CrimsonRedline)
                        }
                    }
                    val tripTotalEstBytes = trip.estimatedBytes + trip.sampleCount.toLong() * avgBytesPerSnapshot
                    Text(
                        "$dateStr · ${VitalStorageMath.formatDuration(trip.durationSec)} · ${trip.sampleCount} ${if (trip.sampleCount == 1) "log" else "logs"} · ~${VitalStorageMath.formatBytes(tripTotalEstBytes)}",
                        color = GunmetalMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete trip", tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactVitalChip("Coolant Peak", trip.peakCoolantC?.let { String.format(Locale.US, "%.0f°C", it) } ?: "--", Modifier.weight(1f))
                CompactVitalChip("Volt Avg/Min", trip.avgVoltageV?.let { String.format(Locale.US, "%.2fV", it) } ?: "--", Modifier.weight(1f))
                CompactVitalChip(
                    "Fuel Trim",
                    if (trip.avgStftPct != null && trip.avgLtftPct != null) {
                        String.format(Locale.US, "%+.1f%%", trip.avgStftPct + trip.avgLtftPct)
                    } else "--",
                    Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onCompare,
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Icon(Icons.Filled.CompareArrows, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compare", color = OfficialCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onExportCsv,
                    border = BorderStroke(1.dp, HairlineDivider),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text("CSV", color = PureWhite, fontSize = 10.5.sp)
                }
                OutlinedButton(
                    onClick = onExportJson,
                    border = BorderStroke(1.dp, HairlineDivider),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text("JSON", color = PureWhite, fontSize = 10.5.sp)
                }
            }
        }
    }
}

@Composable
private fun CompareDiffTab(
    trips: List<VitalTripRecord>,
    selectedBaselineId: Long,
    selectedTargetId: Long,
    useHistoryBaseline: Boolean,
    report: TripComparisonReport?,
    onSelectBaseline: (Long) -> Unit,
    onSelectTarget: (Long) -> Unit,
    onToggleHistory: (Boolean) -> Unit,
    onExportDiffCsv: (TripComparisonReport) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (trips.isEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Record at least 1–2 vehicle trips to compare vitals and spot discrepancies.",
                        color = GunmetalMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
            return@LazyColumn
        }

        // Trip Selection Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !useHistoryBaseline,
                            onClick = { onToggleHistory(false) },
                            label = { Text("Trip A vs Trip B", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                                selectedLabelColor = OfficialCyan,
                            ),
                        )
                        FilterChip(
                            selected = useHistoryBaseline,
                            onClick = { onToggleHistory(true) },
                            label = { Text("Target vs History Avg", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.24f),
                                selectedLabelColor = TelemetryEmerald,
                            ),
                        )
                    }

                    Text("Target Trip (B — Latest)", color = TelemetryEmerald, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        trips.take(15).forEach { t ->
                            FilterChip(
                                selected = t.id == selectedTargetId,
                                onClick = { onSelectTarget(t.id) },
                                label = { Text(MultiTripDiscrepancyAnalyzer.formatTripShortLabel(t), fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                    selectedLabelColor = TelemetryEmerald,
                                ),
                            )
                        }
                    }

                    if (!useHistoryBaseline) {
                        Text("Baseline Trip (A — Reference)", color = OfficialCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            trips.take(15).forEach { t ->
                                FilterChip(
                                    selected = t.id == selectedBaselineId,
                                    onClick = { onSelectBaseline(t.id) },
                                    label = { Text(MultiTripDiscrepancyAnalyzer.formatTripShortLabel(t), fontSize = 10.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                        selectedLabelColor = OfficialCyan,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (report != null) {
            val sevColor = severityColor(report.overallSeverity)
            item {
                Surface(
                    color = sevColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MiniBadge(report.overallSeverity.label.uppercase(Locale.US), sevColor)
                                Text(report.vehicleLabel, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = { onExportDiffCsv(report) },
                                border = BorderStroke(1.dp, sevColor.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, tint = sevColor, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Export Diff", color = sevColor, fontSize = 10.5.sp)
                            }
                        }
                        Text(report.headlineSummary, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        Text(report.recommendation, color = GunmetalMuted, fontSize = 11.sp)
                        if (report.newDtcs.isNotEmpty()) {
                            Text("NEW DTCs: ${report.newDtcs.joinToString(", ")}", color = CrimsonRedline, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        if (report.clearedDtcs.isNotEmpty()) {
                            Text("CLEARED DTCs: ${report.clearedDtcs.joinToString(", ")}", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            items(report.deltas, key = { it.metricId }) { delta ->
                DeltaRowCard(delta)
            }
        }
    }
}

@Composable
private fun DeltaRowCard(delta: VitalMetricDelta) {
    val c = severityColor(delta.severity)
    val baseStr = delta.baselineValue?.let { String.format(Locale.US, "%.2f", it) } ?: "--"
    val tgtStr = delta.targetValue?.let { String.format(Locale.US, "%.2f", it) } ?: "--"
    val dStr = delta.delta?.let { String.format(Locale.US, "%+.2f %s", it, delta.unit) } ?: "--"

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (delta.severity.rank >= 2) c.copy(alpha = 0.65f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("${delta.label} (${delta.aggregation})", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(dStr, color = c, fontWeight = FontWeight.Black, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                    MiniBadge(delta.severity.label.uppercase(Locale.US), c)
                }
            }
            Text(
                "Base: $baseStr ${delta.unit}  →  Target: $tgtStr ${delta.unit}${delta.deltaPercent?.takeIf { abs(it) >= 0.5 }?.let { String.format(Locale.US, "  (%+.1f%%)", it) }.orEmpty()}",
                color = GunmetalMuted,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
            )
            Text(delta.insight, color = Color(0xFFC5CBD6), fontSize = 11.sp)
        }
    }
}

@Composable
private fun StorageTab(
    config: VitalLogRetentionConfig,
    recorderState: VitalRecorderLiveState,
    onUpdateConfig: (VitalLogRetentionConfig) -> Unit,
    onPruneToQuota: () -> Unit,
    onExportAllCsv: () -> Unit,
    onExportAllJson: () -> Unit,
    onRequestClearAll: () -> Unit,
) {
    val stats = recorderState.storageStats
    val usageColor = when {
        stats.dominantUsageFraction >= 0.9f -> CrimsonRedline
        stats.dominantUsageFraction >= 0.7f -> AmberWarning
        else -> TelemetryEmerald
    }
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Storage Usage Hero
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, usageColor.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().testTag("vital_storage_hero"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("ON-DEVICE STORAGE USAGE", color = usageColor, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text(
                            "${(stats.dominantUsageFraction * 100f).toInt()}% of quota",
                            color = usageColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { stats.dominantUsageFraction },
                        color = usageColor,
                        trackColor = ElevatedPanel,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ForecastTile("VITAL LOGS", VitalStorageMath.formatBytes(stats.totalEstimatedBytes), usageColor, Modifier.weight(1f))
                        ForecastTile("ROWS", "${stats.snapshotCount} / ${stats.maxSnapshots}", OfficialCyan, Modifier.weight(1f))
                        ForecastTile("APP DB TOTAL", VitalStorageMath.formatBytes(stats.actualDbFileBytes), PureWhite, Modifier.weight(1f))
                        ForecastTile("AVG / LOG", VitalStorageMath.formatBytes(stats.avgBytesPerSnapshot), AmberWarning, Modifier.weight(1f))
                    }
                    Text(
                        buildString {
                            append("Other DB tables (manuals, AI chat, scans, drag, battery): ~${VitalStorageMath.formatBytes(stats.otherTablesApproxBytes)}")
                            if (stats.oldestTimestampMs != null && stats.newestTimestampMs != null) {
                                append(" · Span: ${dateFmt.format(Date(stats.oldestTimestampMs))} → ${dateFmt.format(Date(stats.newestTimestampMs))}")
                            }
                        },
                        color = GunmetalMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        // Quota Config
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("STORAGE QUOTA (AUTO-PRUNES OLDEST FIRST)", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VitalLogRetentionConfig.STORAGE_QUOTA_PRESETS_MB.forEach { mb ->
                            FilterChip(
                                selected = config.maxStorageMb == mb,
                                onClick = { onUpdateConfig(config.copy(maxStorageMb = mb)) },
                                label = { Text("$mb MB", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                                    selectedLabelColor = OfficialCyan,
                                ),
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onPruneToQuota,
                            border = BorderStroke(1.dp, AmberWarning),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Prune Now", color = AmberWarning, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onExportAllCsv,
                            border = BorderStroke(1.dp, OfficialCyan),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Export CSV", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onExportAllJson,
                            border = BorderStroke(1.dp, TelemetryEmerald),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Export JSON", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = onRequestClearAll,
                        border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.8f)),
                        modifier = Modifier.fillMaxWidth().testTag("vital_clear_all_btn"),
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear All Vital Snapshots", color = CrimsonRedline, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Interval Impact Forecast Table
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "LOGS CREATED PER INTERVAL (${config.maxStorageMb} MB / ${config.maxSnapshots} ROWS)",
                        color = AmberWarning,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("Interval", color = GunmetalMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.9f))
                        Text("Logs/hr", color = GunmetalMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.85f))
                        Text("Data/hr", color = GunmetalMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        Text("MB/mo*", color = GunmetalMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.9f))
                        Text("Quota hrs", color = GunmetalMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.95f))
                    }
                    HorizontalDivider(color = HairlineDivider)
                    VitalLogRetentionConfig.INTERVAL_PRESETS_SEC.forEach { sec ->
                        val row = VitalStorageMath.buildForecastRow(sec, config, stats.avgBytesPerSnapshot)
                        val selected = sec == config.intervalSec
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) OfficialCyan.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { onUpdateConfig(config.copy(intervalSec = sec)) }
                                .padding(vertical = 5.dp, horizontal = 2.dp),
                        ) {
                            Text(
                                VitalLogRetentionConfig.formatIntervalLabel(sec) + if (selected) " ★" else "",
                                color = if (selected) OfficialCyan else PureWhite,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(0.9f),
                            )
                            Text("${row.logsPerHour.toInt()}", color = PureWhite, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.85f))
                            Text(VitalStorageMath.formatBytes(row.bytesPerHour), color = TelemetryEmerald, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                            Text(String.format(Locale.US, "%.2f", row.mbPerMonthDailyHour), color = AmberWarning, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.9f))
                            Text(String.format(Locale.US, "%.0f h", row.maxHoursInQuota), color = PureWhite, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.95f))
                        }
                    }
                    Text("*Assumes 1 hour online driving per day.", color = GunmetalMuted, fontSize = 9.5.sp)
                }
            }
        }

        // Per-vehicle breakdown
        if (stats.perVehicle.isNotEmpty()) {
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("PER-VEHICLE STORAGE", color = TelemetryEmerald, fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                        stats.perVehicle.forEach { v ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(v.vehicleLabel, color = PureWhite, fontSize = 11.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${v.tripCount} ${if (v.tripCount == 1) "trip" else "trips"} · ${v.snapshotCount} ${if (v.snapshotCount == 1) "log" else "logs"} · ${VitalStorageMath.formatBytes(v.estimatedBytes)}",
                                    color = OfficialCyan,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(9.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, color = GunmetalMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
    }
}

@Composable
private fun CompactVitalChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
            Text(label, color = GunmetalMuted, fontSize = 9.sp, maxLines = 1)
            Text(value, color = PureWhite, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
    }
}

@Composable
private fun MiniBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = PureWhite, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = OfficialCyan),
        )
    }
}

private fun severityColor(severity: DiscrepancySeverity): Color = when (severity) {
    DiscrepancySeverity.CRITICAL -> CrimsonRedline
    DiscrepancySeverity.WARNING -> AmberWarning
    DiscrepancySeverity.INFO -> OfficialCyan
    DiscrepancySeverity.OK -> TelemetryEmerald
}
