package com.example.openobd.ui.electrical

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.electrical.AlternatorHealthState
import com.example.openobd.domain.electrical.AmpMeasurementBasis
import com.example.openobd.domain.electrical.CrankBreakoutCause
import com.example.openobd.domain.electrical.CrankBreakoutEventRecord
import com.example.openobd.domain.electrical.CrankWaveformPoint
import com.example.openobd.domain.electrical.ElectricalPowerAndCrankEngine
import com.example.openobd.domain.electrical.ElectricalTripSummaryRecord
import com.example.openobd.domain.electrical.LiveElectricalSnapshot
import com.example.openobd.domain.electrical.LiveElectricalTrendPoint
import com.example.openobd.ui.components.EmptyStateCard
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CrankAndAmpsScreen(
    live: LiveElectricalSnapshot,
    crankEvents: List<CrankBreakoutEventRecord>,
    tripSummaries: List<ElectricalTripSummaryRecord>,
    isVehicleConnected: Boolean,
    isRunningCrankTest: Boolean,
    crankTestProgress: String?,
    onRunCrankTest: () -> Unit,
    onOpenBatteryTester: () -> Unit,
    onExportCranksCsv: () -> Unit,
    onExportTripsCsv: () -> Unit,
    onExportJson: () -> Unit,
    onDeleteCrankEvent: (Long) -> Unit,
    onDeleteTripSummary: (Long) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    var activeTab by remember { mutableIntStateOf(0) }
    var showClearDialog by remember { mutableStateOf(false) }

    val badgeColor = when {
        !live.hasLiveVehicle -> GunmetalDim
        live.altState == AlternatorHealthState.OVER_VOLTAGE || live.altState == AlternatorHealthState.LOW_OUTPUT -> CrimsonRedline
        live.crankWatchStatus == "BROWNOUT" -> CrimsonRedline
        live.altState == AlternatorHealthState.IDLE_DEFICIT || live.altState == AlternatorHealthState.CHARGING_HIGH_LOAD -> AmberWarning
        else -> TelemetryEmerald
    }

    Surface(
        color = ObsidianBlack,
        modifier = modifier.fillMaxSize().testTag("crank_amps_screen"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonSurface)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("crank_amps_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "CRANK BREAKOUT & LIVE AMPS",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StatusPill(label = live.basis.badge, color = badgeColor, dot = live.hasLiveVehicle)
                    }
                    Text(
                        text = if (live.hasLiveVehicle) {
                            "${live.altState.label} · Watch: ${live.crankWatchStatus} · ${live.busVoltageSource}"
                        } else {
                            "Offline — connects automatically to log crank sag, brownouts & amp balance"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = onRunCrankTest,
                    enabled = isVehicleConnected && !isRunningCrankTest,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberWarning,
                        contentColor = ObsidianBlack,
                        disabledContainerColor = ElevatedPanel,
                        disabledContentColor = GunmetalMuted,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp).testTag("crank_run_test_btn"),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Crank Test", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            SecondaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = CarbonSurface,
                contentColor = OfficialCyan,
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Live Amps & Alt", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Filled.Bolt, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("crank_tab_live"),
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Breakouts (${crankEvents.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Filled.ElectricBolt, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("crank_tab_breakouts"),
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("Trips (${tripSummaries.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Filled.History, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("crank_tab_trips"),
                )
            }

            when (activeTab) {
                0 -> LiveAmpsAndAltTab(
                    live = live,
                    isRunningCrankTest = isRunningCrankTest,
                    crankTestProgress = crankTestProgress,
                    latestEvent = crankEvents.firstOrNull(),
                    onOpenBatteryTester = onOpenBatteryTester,
                    onJumpToBreakouts = { activeTab = 1 },
                )
                1 -> CrankBreakoutsTab(
                    events = crankEvents,
                    onExportCsv = onExportCranksCsv,
                    onExportJson = onExportJson,
                    onRequestClearAll = { showClearDialog = true },
                    onDeleteEvent = onDeleteCrankEvent,
                )
                2 -> ElectricalTripsTab(
                    trips = tripSummaries,
                    onExportCsv = onExportTripsCsv,
                    onExportJson = onExportJson,
                    onRequestClearAll = { showClearDialog = true },
                    onDeleteTrip = onDeleteTripSummary,
                )
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = CarbonSurface,
            title = { Text("Clear Crank & Amp Logs?", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Deletes ${crankEvents.size} crank breakout event(s) and ${tripSummaries.size} electrical trip summary record(s). Export CSV/JSON first if needed.",
                    color = SteelSilver,
                    fontSize = 12.5.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    onClearAll()
                }) {
                    Text("Delete All", color = CrimsonRedline, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = OfficialCyan)
                }
            },
        )
    }
}

@Composable
private fun LiveAmpsAndAltTab(
    live: LiveElectricalSnapshot,
    isRunningCrankTest: Boolean,
    crankTestProgress: String?,
    latestEvent: CrankBreakoutEventRecord?,
    onOpenBatteryTester: () -> Unit,
    onJumpToBreakouts: () -> Unit,
) {
    val netColor = when {
        live.netBatteryCurrentA == null -> GunmetalDim
        live.netBatteryCurrentA >= 0.3 -> TelemetryEmerald
        live.netBatteryCurrentA <= -0.5 -> CrimsonRedline
        else -> AmberWarning
    }
    val watchColor = when (live.crankWatchStatus) {
        "BROWNOUT" -> CrimsonRedline
        "CRANKING", "RECOVERING" -> AmberWarning
        "RECOVERED" -> TelemetryEmerald
        "ARMED" -> OfficialCyan
        else -> GunmetalDim
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isRunningCrankTest) {
            item {
                Surface(
                    color = AmberWarning.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(crankTestProgress ?: "Capturing high-speed crank waveform…", color = AmberWarning, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        LinearProgressIndicator(color = AmberWarning, trackColor = ElevatedPanel, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)))
                    }
                }
            }
        }

        // Hero Live Balance Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, (if (live.hasLiveVehicle) TelemetryEmerald else HairlineDivider).copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().testTag("crank_live_hero_card"),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("REAL-TIME AMP USAGE & GENERATION", color = OfficialCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                        StatusPill(live.altState.label, if (live.hasLiveVehicle) netColor else GunmetalDim, dot = live.hasLiveVehicle)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroAmpTile("AMPS USED (LOAD)", ElectricalPowerAndCrankEngine.formatAmps(live.ampsUsedA), live.wattsUsedW?.let { String.format(Locale.US, "%.0f W", it) } ?: "-- W", AmberWarning, Modifier.weight(1f))
                        HeroAmpTile("ALT GENERATED", ElectricalPowerAndCrankEngine.formatAmps(live.ampsGeneratedA), live.wattsGeneratedW?.let { String.format(Locale.US, "%.0f W", it) } ?: "-- W", TelemetryEmerald, Modifier.weight(1f))
                        HeroAmpTile(
                            "NET BATTERY",
                            ElectricalPowerAndCrankEngine.formatSignedAmps(live.netBatteryCurrentA),
                            when {
                                live.netBatteryCurrentA == null -> "Offline"
                                live.netBatteryCurrentA >= 0.3 -> "Charging"
                                live.netBatteryCurrentA <= -0.3 -> "Draining"
                                else -> "Balanced"
                            },
                            netColor,
                            Modifier.weight(1f),
                        )
                        HeroAmpTile("BUS VOLTAGE", live.busVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "-- V", live.rpm?.let { "${it.toInt()} RPM" } ?: "No RPM", OfficialCyan, Modifier.weight(1f))
                    }
                    Text(live.statusHeadline, color = SteelSilver, fontSize = 11.5.sp)
                }
            }
        }

        // Alternator Headroom & RPM Capacity Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.BatteryChargingFull, null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
                            Text("ALTERNATOR / DC-DC OUTPUT & HEADROOM", color = TelemetryEmerald, fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                        }
                        Text(
                            live.alternatorUtilizationPct?.let { String.format(Locale.US, "%.0f%% load", it) } ?: "--",
                            color = if ((live.alternatorUtilizationPct ?: 0.0) > 85) CrimsonRedline else OfficialCyan,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ((live.alternatorUtilizationPct ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat() },
                        color = when {
                            (live.alternatorUtilizationPct ?: 0.0) >= 85.0 -> CrimsonRedline
                            (live.alternatorUtilizationPct ?: 0.0) >= 65.0 -> AmberWarning
                            else -> TelemetryEmerald
                        },
                        trackColor = ElevatedPanel,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactMetricTile("RATED MAX", String.format(Locale.US, "%.0f A", live.alternatorCapacityA), PureWhite, Modifier.weight(1f))
                        CompactMetricTile("AVAIL @ RPM", String.format(Locale.US, "%.0f A", live.alternatorAvailableAtRpmA), OfficialCyan, Modifier.weight(1f))
                        CompactMetricTile("HEADROOM", ElectricalPowerAndCrankEngine.formatAmps(live.headroomA), TelemetryEmerald, Modifier.weight(1f))
                        CompactMetricTile("RECHARGE", String.format(Locale.US, "+%.1f A", live.rechargeAbsorptionA), AmberWarning, Modifier.weight(1f))
                    }
                }
            }
        }

        // Live Dual-Series Amps & Voltage Trend Chart
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("LIVE TREND (LOAD A vs ALT GEN A)", color = OfficialCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LegendDot("Gen A", TelemetryEmerald)
                            LegendDot("Used A", AmberWarning)
                            LegendDot("Volt", OfficialCyan)
                        }
                    }
                    LiveAmpDualTrendChart(points = live.recentTrend)
                }
            }
        }

        // Cumulative Trip Energy Card
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "CURRENT TRIP ENERGY (${live.tripElapsedSec}s · ${live.sampleCount} samples)",
                        color = AmberWarning,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactMetricTile("Ah USED", ElectricalPowerAndCrankEngine.formatAh(live.tripAhUsed), AmberWarning, Modifier.weight(1f))
                        CompactMetricTile("Ah GENERATED", ElectricalPowerAndCrankEngine.formatAh(live.tripAhGenerated), TelemetryEmerald, Modifier.weight(1f))
                        CompactMetricTile(
                            "NET Ah",
                            String.format(Locale.US, "%+.3f Ah", live.tripNetAh),
                            if (live.tripNetAh >= 0.0) TelemetryEmerald else CrimsonRedline,
                            Modifier.weight(1f),
                        )
                        CompactMetricTile("PEAK LOAD", String.format(Locale.US, "%.1f A", live.peakLoadA), PureWhite, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactMetricTile("Wh USED", String.format(Locale.US, "%.1f Wh", live.tripWhUsed), AmberWarning, Modifier.weight(1f))
                        CompactMetricTile("Wh GEN", String.format(Locale.US, "%.1f Wh", live.tripWhGenerated), TelemetryEmerald, Modifier.weight(1f))
                        CompactMetricTile("MIN VOLT", live.minVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "--", CrimsonRedline, Modifier.weight(1f))
                        CompactMetricTile("MAX VOLT", live.maxVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "--", OfficialCyan, Modifier.weight(1f))
                    }
                }
            }
        }

        // Post-Connect Crank Breakout Watch Card
        item {
            Surface(
                color = watchColor.copy(alpha = 0.09f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, watchColor.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth().clickable { if (latestEvent != null) onJumpToBreakouts() },
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                if (live.crankWatchStatus == "BROWNOUT") Icons.Filled.Warning else Icons.Filled.ElectricBolt,
                                null,
                                tint = watchColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Text("POST-CONNECT CRANK WATCH · ${live.crankWatchStatus}", color = watchColor, fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                        }
                        Text(
                            "${live.crankCount} ${if (live.crankCount == 1) "crank" else "cranks"} · ${live.breakoutCount} ${if (live.breakoutCount == 1) "fault" else "faults"}",
                            color = SteelSilver,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (latestEvent != null) {
                        Text(latestEvent.headline, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(latestEvent.recommendation, color = GunmetalMuted, fontSize = 11.sp)
                    } else {
                        Text(
                            "Automatically logs pre-crank V, starter peak/avg A, mAh used, ELM/ECU reset banners, empty-poll stalls, and reconnect outage duration whenever you start the engine.",
                            color = SteelSilver,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
        }

        // Measurement Transparency Card
        item {
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("BASIS: ${live.basis.badge} — ${live.basis.description}", color = SteelSilver, fontSize = 10.5.sp)
                    Text(
                        "Standard OBD-II (0142/ATRV) reports voltage only. Without a BLE shunt/clamp (e.g. INA226 / BM2 / KONNWEI), crank amps use Ohm's law ΔV ÷ (R_batt + 6 mΩ harness) and running amps model active modules + RPM-derated alternator output. Pair a BLE clamp in Battery & Alternator for direct MEAS amperes.",
                        color = GunmetalMuted,
                        fontSize = 10.sp,
                    )
                    OutlinedButton(
                        onClick = onOpenBatteryTester,
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Open Battery & Alternator Tester (BLE Clamp / Full Suite)", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CrankBreakoutsTab(
    events: List<CrankBreakoutEventRecord>,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onRequestClearAll: () -> Unit,
    onDeleteEvent: (Long) -> Unit,
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy · HH:mm:ss", Locale.US) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportCsv,
                    enabled = events.isNotEmpty(),
                    border = BorderStroke(1.dp, OfficialCyan),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.FileDownload, null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = events.isNotEmpty(),
                    border = BorderStroke(1.dp, TelemetryEmerald),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("JSON", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRequestClearAll,
                    enabled = events.isNotEmpty(),
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.8f)),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.DeleteSweep, null, tint = CrimsonRedline, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", color = CrimsonRedline, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (events.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.ElectricBolt,
                    title = "No Crank Breakout Events Yet",
                    description = "Connect to your vehicle and start the engine (or tap Crank Test) to automatically log sag, starter amps, mAh drawn, outage ms & alternator recovery.",
                    accent = AmberWarning,
                )
            }
        } else {
            items(events, key = { it.id }) { ev ->
                CrankBreakoutCard(
                    event = ev,
                    formattedDate = dateFmt.format(Date(ev.startedAtMs)),
                    onDelete = { onDeleteEvent(ev.id) },
                )
            }
        }
    }
}

@Composable
private fun CrankBreakoutCard(
    event: CrankBreakoutEventRecord,
    formattedDate: String,
    onDelete: () -> Unit,
) {
    var expanded by remember(event.id) { mutableStateOf(false) }
    val causeColor = if (event.cause.isFault) CrimsonRedline else TelemetryEmerald
    Surface(
        onClick = { expanded = !expanded },
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, causeColor.copy(alpha = if (expanded) 0.8f else 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("crank_event_card_${event.id}"),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(event.cause.label.uppercase(Locale.US), causeColor, dot = false)
                        StatusPill(event.basis.badge, if (event.basis == AmpMeasurementBasis.MEASURED) TelemetryEmerald else OfficialCyan, dot = false)
                        if (event.isSimulated && event.basis != AmpMeasurementBasis.SIMULATED) StatusPill("SIM", AmberWarning, dot = false)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "${event.vehicleLabel} · $formattedDate",
                        color = PureWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Trigger: ${event.triggerSource} · Adapter: ${event.adapterName.ifBlank { "OBD" }}",
                        color = GunmetalMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete event", tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactMetricTile("PRE → MIN V", String.format(Locale.US, "%.2f→%.2f", event.preCrankVoltageV, event.minVoltageV), causeColor, Modifier.weight(1f))
                CompactMetricTile("PEAK AMPS", String.format(Locale.US, "%.0f A", event.peakCrankAmpsA), AmberWarning, Modifier.weight(1f))
                CompactMetricTile("mAh USED", String.format(Locale.US, "%.1f mAh", event.crankMahUsed), OfficialCyan, Modifier.weight(1f))
                CompactMetricTile("OUTAGE", "${event.outageMs} ms", if (event.outageMs > 0) CrimsonRedline else TelemetryEmerald, Modifier.weight(1f))
            }
            Text(event.headline, color = SteelSilver, fontSize = 11.5.sp)

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactMetricTile("AVG AMPS", String.format(Locale.US, "%.0f A", event.avgCrankAmpsA), AmberWarning, Modifier.weight(1f))
                        CompactMetricTile("CRANK MS", "${event.crankDurationMs} ms", PureWhite, Modifier.weight(1f))
                        CompactMetricTile("R ASSUMED", String.format(Locale.US, "%.1f mΩ", event.assumedResistanceMohm), GunmetalMuted, Modifier.weight(1f))
                        CompactMetricTile("RISE->CHG", event.riseToChargeMs?.let { "${it} ms" } ?: "--", TelemetryEmerald, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactMetricTile("POST ALT", ElectricalPowerAndCrankEngine.formatAmps(event.postAltGenAmpsA), TelemetryEmerald, Modifier.weight(1f))
                        CompactMetricTile("POST LOAD", ElectricalPowerAndCrankEngine.formatAmps(event.postLoadUsedAmpsA), AmberWarning, Modifier.weight(1f))
                        CompactMetricTile("LINK DROPS", "${event.linkDropCount}", if (event.linkDropCount > 0) CrimsonRedline else TelemetryEmerald, Modifier.weight(1f))
                        CompactMetricTile("ELM RESET", if (event.resetBannerSeen) "YES" else "NO", if (event.resetBannerSeen) CrimsonRedline else TelemetryEmerald, Modifier.weight(1f))
                    }
                    if (event.waveform.size >= 2) {
                        CrankWaveformDualChart(points = event.waveform)
                    }
                    Text("Recommendation: ${event.recommendation}", color = PureWhite, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ElectricalTripsTab(
    trips: List<ElectricalTripSummaryRecord>,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onRequestClearAll: () -> Unit,
    onDeleteTrip: (Long) -> Unit,
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.US) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportCsv,
                    enabled = trips.isNotEmpty(),
                    border = BorderStroke(1.dp, OfficialCyan),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Trips CSV", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onExportJson,
                    enabled = trips.isNotEmpty(),
                    border = BorderStroke(1.dp, TelemetryEmerald),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("All JSON", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRequestClearAll,
                    enabled = trips.isNotEmpty(),
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.8f)),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Clear", color = CrimsonRedline, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (trips.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.History,
                    title = "No Trip Amp Summaries Yet",
                    description = "Connected sessions automatically save Ah used, Ah generated by the alternator, net balance, voltage extremes, cranks & breakouts every 10 seconds and on disconnect.",
                    accent = OfficialCyan,
                )
            }
        } else {
            items(trips, key = { it.id }) { t ->
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (t.breakoutCount > 0) CrimsonRedline.copy(alpha = 0.6f) else HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(t.vehicleLabel, color = PureWhite, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (t.isSimulated) StatusPill("SIM", AmberWarning, dot = false)
                                    if (t.endedAtMs == null) StatusPill("LIVE", TelemetryEmerald, dot = true)
                                }
                                Text(
                                    "${dateFmt.format(Date(t.startedAtMs))} · ${t.durationSec}s · ${t.sampleCount} pts · ${t.basis.badge}",
                                    color = GunmetalMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            IconButton(onClick = { onDeleteTrip(t.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete trip", tint = CrimsonRedline, modifier = Modifier.size(16.dp))
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactMetricTile("Ah USED", ElectricalPowerAndCrankEngine.formatAh(t.ahUsed), AmberWarning, Modifier.weight(1f))
                            CompactMetricTile("Ah GEN", ElectricalPowerAndCrankEngine.formatAh(t.ahGenerated), TelemetryEmerald, Modifier.weight(1f))
                            CompactMetricTile("NET Ah", String.format(Locale.US, "%+.3f", t.netAh), if (t.netAh >= 0) TelemetryEmerald else CrimsonRedline, Modifier.weight(1f))
                            CompactMetricTile("CRANKS", "${t.crankCount}/${t.breakoutCount}f", if (t.breakoutCount > 0) CrimsonRedline else OfficialCyan, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactMetricTile("PK LOAD", String.format(Locale.US, "%.1f A", t.peakLoadA), PureWhite, Modifier.weight(1f))
                            CompactMetricTile("PK GEN", String.format(Locale.US, "%.1f A", t.peakGenA), TelemetryEmerald, Modifier.weight(1f))
                            CompactMetricTile("MIN V", t.minVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "--", CrimsonRedline, Modifier.weight(1f))
                            CompactMetricTile("MAX V", t.maxVoltageV?.let { String.format(Locale.US, "%.2f V", it) } ?: "--", OfficialCyan, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveAmpDualTrendChart(points: List<LiveElectricalTrendPoint>) {
    if (points.size < 2) {
        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            Text("Waiting for live telemetry samples to plot Load A vs Alternator Gen A…", color = GunmetalMuted, fontSize = 11.sp)
        }
        return
    }
    val maxA = maxOf(20.0, points.maxOf { maxOf(it.ampsUsedA, it.ampsGeneratedA) } * 1.15)
    val minV = minOf(11.0, points.minOf { it.voltageV } - 0.3)
    val maxV = maxOf(15.0, points.maxOf { it.voltageV } + 0.3)
    val vRange = (maxV - minV).coerceAtLeast(1.0)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(String.format(Locale.US, "%.0f A", maxA), color = GunmetalMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            Text(String.format(Locale.US, "%.1f–%.1f V", minV, maxV), color = OfficialCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(132.dp).padding(vertical = 4.dp)) {
            val w = size.width
            val h = size.height
            val stepX = w / (points.size - 1).coerceAtLeast(1).toFloat()
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            drawLine(HairlineDivider, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f, pathEffect = dash)

            val genPath = Path()
            val usedPath = Path()
            val voltPath = Path()
            points.forEachIndexed { idx, p ->
                val x = idx * stepX
                val yGen = (h - (p.ampsGeneratedA / maxA) * h).toFloat().coerceIn(0f, h)
                val yUsed = (h - (p.ampsUsedA / maxA) * h).toFloat().coerceIn(0f, h)
                val yVolt = (h - ((p.voltageV - minV) / vRange) * h).toFloat().coerceIn(0f, h)
                if (idx == 0) {
                    genPath.moveTo(x, yGen); usedPath.moveTo(x, yUsed); voltPath.moveTo(x, yVolt)
                } else {
                    genPath.lineTo(x, yGen); usedPath.lineTo(x, yUsed); voltPath.lineTo(x, yVolt)
                }
            }
            drawPath(voltPath, color = OfficialCyan.copy(alpha = 0.55f), style = Stroke(width = 2.5f, cap = StrokeCap.Round))
            drawPath(usedPath, color = AmberWarning, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            drawPath(genPath, color = TelemetryEmerald, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun CrankWaveformDualChart(points: List<CrankWaveformPoint>) {
    val maxA = maxOf(50.0, points.maxOf { it.ampsDrawnA } * 1.15)
    val minV = minOf(8.5, points.minOf { it.voltageV } - 0.4)
    val maxV = maxOf(14.8, points.maxOf { it.voltageV } + 0.4)
    val vRange = (maxV - minV).coerceAtLeast(1.0)
    val maxT = (points.last().offsetMs - points.first().offsetMs).coerceAtLeast(1L).toFloat()
    val startT = points.first().offsetMs

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Voltage (Cyan) vs Crank Amps (Amber)", color = GunmetalMuted, fontSize = 9.5.sp)
            Text(String.format(Locale.US, "Pk %.0f A", points.maxOf { it.ampsDrawnA }), color = AmberWarning, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(126.dp).padding(vertical = 4.dp)) {
            val w = size.width
            val h = size.height
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            if (9.6 in minV..maxV) {
                val y96 = (h - ((9.6 - minV) / vRange) * h).toFloat()
                drawLine(CrimsonRedline.copy(alpha = 0.6f), Offset(0f, y96), Offset(w, y96), strokeWidth = 1.5f, pathEffect = dash)
            }
            val vPath = Path()
            val aPath = Path()
            points.forEachIndexed { idx, p ->
                val x = ((p.offsetMs - startT) / maxT) * w
                val yV = (h - ((p.voltageV - minV) / vRange) * h).toFloat().coerceIn(0f, h)
                val yA = (h - (p.ampsDrawnA / maxA) * h).toFloat().coerceIn(0f, h)
                if (idx == 0) {
                    vPath.moveTo(x, yV); aPath.moveTo(x, yA)
                } else {
                    vPath.lineTo(x, yV); aPath.lineTo(x, yA)
                }
                if (p.eventTag in setOf("SAG", "DROP", "RESET")) {
                    val dotColor = if (p.eventTag == "SAG") AmberWarning else CrimsonRedline
                    drawCircle(color = dotColor, radius = 6f, center = Offset(x, yV))
                }
            }
            drawPath(aPath, color = AmberWarning, style = Stroke(width = 3f, cap = StrokeCap.Round))
            drawPath(vPath, color = OfficialCyan, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun HeroAmpTile(label: String, value: String, sub: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(label, color = GunmetalMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = color, fontSize = 12.5.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = SteelSilver, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CompactMetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
            Text(label, color = GunmetalMuted, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(value, color = color, fontSize = 11.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(7.dp).background(color, RoundedCornerShape(3.5.dp)))
        Text(label, color = GunmetalMuted, fontSize = 9.sp)
    }
}
