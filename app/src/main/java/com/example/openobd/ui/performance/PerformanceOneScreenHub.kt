package com.example.openobd.ui.performance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.acoustics.AcousticAnalyzerUiState
import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.display.PerformanceHubMode
import com.example.openobd.domain.drag.DragRunSnapshot
import com.example.openobd.domain.dyno.LivePowerPeakSummary
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.egt.EgtAlertZone
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.gforce.GForceUiState
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.tpms.TpmsUiState
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.TransportType
import com.example.openobd.ui.ConnectionUiState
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Adaptive single-viewport, zero-scroll Performance & Telemetry Hub uniting:
 * - Dyno Test (live WHP & Torque curves + peaks)
 * - G-G & G-Force Accelerometer (friction circle trail + 4-quadrant peaks)
 * - EGT & Turbine (exhaust temperature bar + boost + turbine efficiency)
 * - Noise / Acoustics (SPL meter + 7-band FFT spectrum + NVH status)
 * - Others (RPM shift bar, Speed, Volts, Coolant, Fuel Trim, Econ, Drag, TPMS, Battery, DPF, DTCs)
 *
 * Includes built-in Immersive Full-Screen and Touch-Lock toggles for track/dyno safety.
 */
@Composable
fun PerformanceOneScreenHub(
    connection: ConnectionUiState,
    snapshot: VehicleHealthSnapshot?,
    unitSystem: UnitSystem,
    livePowerSamples: List<LivePowerSample>,
    livePowerPeak: LivePowerPeakSummary,
    gForceUiState: GForceUiState,
    egtUiState: EgtMonitorUiState,
    acousticUiState: AcousticAnalyzerUiState,
    dragState: DragRunSnapshot,
    fuelEconomy: FuelEconomySnapshot,
    tpmsUiState: TpmsUiState,
    batterySohPct: Double?,
    dpfSnapshot: DpfSnapshot?,
    dtcCount: Int,
    maxRpm: Int = 7000,
    redlineRpm: Int = 6200,
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit,
    onLockScreen: () -> Unit,
    onOpenDyno: () -> Unit,
    onOpenGForce: () -> Unit,
    onOpenEgt: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenDrag: () -> Unit,
    onOpenTpms: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenDpf: () -> Unit,
    onOpenRaceEngineer: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    var hubMode by remember { mutableStateOf(PerformanceHubMode.ALL) }
    val isSim = connection.activeDevice?.transportType == TransportType.SIMULATOR
    val isConnected = connection.state == ConnectionState.CONNECTED
    val rpm = snapshot?.rpm ?: 0.0

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("perf_one_screen_hub"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Shift Light Strip
        val rpmFrac = (rpm / maxRpm.coerceAtLeast(3000)).toFloat().coerceIn(0f, 1f)
        Canvas(modifier = Modifier.fillMaxWidth().height(5.dp)) {
            val segments = 16
            val gap = 3.dp.toPx()
            val segW = (size.width - gap * (segments - 1)) / segments
            for (i in 0 until segments) {
                val thresh = (i + 1).toFloat() / segments
                val lit = rpmFrac >= thresh && rpm > 400
                val c = when {
                    i >= 12 -> CrimsonRedline
                    i >= 8 -> AmberWarning
                    else -> TelemetryEmerald
                }
                drawRoundRect(
                    color = if (lit) c else c.copy(alpha = 0.14f),
                    topLeft = Offset(i * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
        }

        // 2. Slim Top Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface, RoundedCornerShape(12.dp))
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp).testTag("perf_hub_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "PERF WALL",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 0.5.sp),
                color = PureWhite,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(6.dp))
            HubBadge(
                text = when (connection.linkHealth.status) {
                    com.example.openobd.domain.transport.VehicleLinkStatus.LIVE_VEHICLE -> "LIVE"
                    com.example.openobd.domain.transport.VehicleLinkStatus.VEHICLE_UNAVAILABLE -> "NO ECU"
                    com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTION_LOST -> "LOST"
                    com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTION_FAILED,
                    com.example.openobd.domain.transport.VehicleLinkStatus.DISCOVERY_FAILED,
                    -> "ERR"
                    com.example.openobd.domain.transport.VehicleLinkStatus.SIMULATOR_MODE -> "SIM"
                    com.example.openobd.domain.transport.VehicleLinkStatus.CONNECTING -> "CONN"
                    com.example.openobd.domain.transport.VehicleLinkStatus.DISCONNECTED -> "OFF"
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
            Spacer(Modifier.width(6.dp))
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PerformanceHubMode.entries.forEach { m ->
                    val sel = m == hubMode
                    FilterChip(
                        selected = sel,
                        onClick = { hubMode = m },
                        label = { Text(m.label, fontSize = 10.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonRedline.copy(alpha = 0.28f),
                            selectedLabelColor = PureWhite,
                            containerColor = ElevatedPanel,
                            labelColor = SteelSilver,
                        ),
                        modifier = Modifier.height(28.dp).testTag("perf_mode_${m.name.lowercase(Locale.US)}"),
                    )
                }
            }
            IconButton(
                onClick = onToggleFullScreen,
                modifier = Modifier.size(36.dp).testTag("perf_hub_fullscreen_toggle"),
            ) {
                Icon(
                    imageVector = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = if (isFullScreen) "Exit full screen" else "Enter full screen",
                    tint = if (isFullScreen) OfficialCyan else SteelSilver,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(
                onClick = onLockScreen,
                modifier = Modifier.size(36.dp).testTag("perf_hub_lock_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Lock touch screen",
                    tint = CrimsonRedline,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // 3. Adaptive Single-Viewport Main Telemetry Grid (Zero Scrolling!)
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 580.dp
            when {
                hubMode == PerformanceHubMode.DYNO_G -> {
                    if (wide) {
                        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DynoHubPanel(livePowerSamples, livePowerPeak, unitSystem, onOpenDyno, Modifier.weight(1f).fillMaxHeight())
                            GForceHubPanel(gForceUiState, onOpenGForce, Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DynoHubPanel(livePowerSamples, livePowerPeak, unitSystem, onOpenDyno, Modifier.weight(1f).fillMaxWidth())
                            GForceHubPanel(gForceUiState, onOpenGForce, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
                hubMode == PerformanceHubMode.THERM_NVH -> {
                    if (wide) {
                        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EgtHubPanel(egtUiState, unitSystem, onOpenEgt, Modifier.weight(1f).fillMaxHeight())
                            AcousticsHubPanel(acousticUiState, onOpenAcoustics, Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EgtHubPanel(egtUiState, unitSystem, onOpenEgt, Modifier.weight(1f).fillMaxWidth())
                            AcousticsHubPanel(acousticUiState, onOpenAcoustics, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
                else -> {
                    // ALL: 2x2 live motorsport grid (always fits single viewport on phones AND tablets!)
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DynoHubPanel(livePowerSamples, livePowerPeak, unitSystem, onOpenDyno, Modifier.weight(1f).fillMaxHeight())
                            GForceHubPanel(gForceUiState, onOpenGForce, Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EgtHubPanel(egtUiState, unitSystem, onOpenEgt, Modifier.weight(1f).fillMaxHeight())
                            AcousticsHubPanel(acousticUiState, onOpenAcoustics, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }

        // 4. OTHERS Compact Telemetry Strip (RPM, Speed, Volts, Coolant, Trim, Econ, Drag, TPMS, Batt, DPF, DTC)
        val (spd, spdUnit) = UnitFormatter.formatSpeed(snapshot?.speedKmh, unitSystem)
        val (ect, ectUnit) = UnitFormatter.formatTemp(snapshot?.coolantTempC, unitSystem)
        val dragText = dragState.splits.zeroTo100KmhSec?.let { String.format(Locale.US, "%.2fs", it) } ?: "--"
        val tpmsValid = tpmsUiState.readings.values.map { it.pressurePsi }.average().takeIf { !it.isNaN() }
        val tpmsText = tpmsValid?.let { String.format(Locale.US, "%.1f psi", it) } ?: "--"
        val dpfText = dpfSnapshot?.sootLoadPct?.let { "${it.roundToInt()}%" } ?: "--"
        val battText = batterySohPct?.let { "${it.roundToInt()}%" } ?: "--"
        val econText = fuelEconomy.instantLPer100km?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
        val trimText = snapshot?.ltftPercent?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "--"
        val mafText = snapshot?.mafGramsPerSec?.let { String.format(Locale.US, "%.1f g/s", it) } ?: "--"
        val loadText = snapshot?.engineLoadPercent?.let { "${it.roundToInt()}%" } ?: "--"
        val tpsText = snapshot?.throttlePercent?.let { "${it.roundToInt()}%" } ?: "--"
        val (iat, iatUnit) = UnitFormatter.formatTemp(snapshot?.intakeAirTempC, unitSystem)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OtherMiniTile("RPM", "${rpm.roundToInt()}", if (rpm >= redlineRpm) CrimsonRedline else OfficialCyan)
            OtherMiniTile("SPEED", "$spd $spdUnit", PureWhite)
            OtherMiniTile("VOLTS", snapshot?.voltageV?.let { String.format(Locale.US, "%.1fV", it) } ?: "--", TelemetryEmerald)
            OtherMiniTile("ECT", "$ect$ectUnit", if ((snapshot?.coolantTempC ?: 0.0) >= 105) CrimsonRedline else AmberWarning)
            OtherMiniTile("LTFT", trimText, if (abs(snapshot?.ltftPercent ?: 0.0) >= 10.0) AmberWarning else TelemetryEmerald)
            OtherMiniTile("L/100", econText, OfficialCyan)
            OtherMiniTile("DRAG 0-100", dragText, AmberWarning, onClick = onOpenDrag)
            OtherMiniTile("TPMS", tpmsText, OfficialCyan, onClick = onOpenTpms)
            OtherMiniTile("BATT SOH", battText, TelemetryEmerald, onClick = onOpenBattery)
            OtherMiniTile("DPF", dpfText, SteelSilver, onClick = onOpenDpf)
            OtherMiniTile("DTCs", "$dtcCount", if (dtcCount > 0) CrimsonRedline else TelemetryEmerald, onClick = onOpenRaceEngineer)
            OtherMiniTile("MAF", mafText, OfficialCyan)
            OtherMiniTile("LOAD", loadText, SteelSilver)
            OtherMiniTile("TPS", tpsText, AmberWarning)
            OtherMiniTile("IAT", "$iat$iatUnit", SteelSilver)
        }
    }
}

@Composable
private fun DynoHubPanel(
    samples: List<LivePowerSample>,
    peaks: LivePowerPeakSummary,
    unitSystem: UnitSystem,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = samples.lastOrNull()
    val useHp = true
    val curWhp = latest?.wheelHp ?: 0.0
    val curTq = if (unitSystem == UnitSystem.METRIC) latest?.wheelTorqueNm ?: 0.0 else latest?.wheelTorqueFtLb ?: 0.0
    val peakTq = if (unitSystem == UnitSystem.METRIC) peaks.peakWheelTorqueNm else peaks.peakWheelTorqueFtLb
    val tqUnit = if (unitSystem == UnitSystem.METRIC) "Nm" else "ft-lb"

    HubPanelCard(
        title = "DYNO TEST",
        subtitle = latest?.estimationSource ?: "WHP & TQ",
        accent = CrimsonRedline,
        icon = Icons.Filled.Speed,
        onExpand = onExpand,
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue("WHP", String.format(Locale.US, "%.0f", curWhp), "Pk ${peaks.peakWheelHp.roundToInt()}", CrimsonRedline)
            MetricBigValue("TQ ($tqUnit)", String.format(Locale.US, "%.0f", curTq), "Pk ${peakTq.roundToInt()}", OfficialCyan)
        }
        Canvas(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)) {
            val w = size.width
            val h = size.height
            drawLine(HairlineDivider, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
            drawLine(HairlineDivider, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 0.6f)
            drawLine(HairlineDivider, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 0.6f)
            val tail = samples.takeLast(60)
            if (tail.size >= 2 && useHp) {
                val maxHp = max(50.0, tail.maxOf { max(it.wheelHp, it.wheelTorqueNm * 0.5) } * 1.15)
                val hpPath = Path()
                val tqPath = Path()
                tail.forEachIndexed { idx, s ->
                    val x = idx.toFloat() / (tail.size - 1) * w
                    val yHp = h - (s.wheelHp / maxHp).toFloat().coerceIn(0f, 1f) * (h - 6f) - 3f
                    val yTq = h - (s.wheelTorqueNm * 0.5 / maxHp).toFloat().coerceIn(0f, 1f) * (h - 6f) - 3f
                    if (idx == 0) {
                        hpPath.moveTo(x, yHp)
                        tqPath.moveTo(x, yTq)
                    } else {
                        hpPath.lineTo(x, yHp)
                        tqPath.lineTo(x, yTq)
                    }
                }
                drawPath(tqPath, color = OfficialCyan.copy(alpha = 0.85f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                drawPath(hpPath, color = CrimsonRedline, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
private fun GForceHubPanel(
    state: GForceUiState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HubPanelCard(
        title = "G-G · G-FORCE",
        subtitle = state.maneuver.label,
        accent = OfficialCyan,
        icon = Icons.Filled.TrackChanges,
        onExpand = onExpand,
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue("TOTAL G", String.format(Locale.US, "%.2f", state.currentCombinedG), "Pk ${String.format(Locale.US, "%.2f", state.peaks.maxCombinedG)}", OfficialCyan)
            Column(horizontalAlignment = Alignment.End) {
                Text(String.format(Locale.US, "LAT %+.2fG", state.currentLateralG), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TelemetryEmerald)
                Text(String.format(Locale.US, "LNG %+.2fG", state.currentLongitudinalG), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = AmberWarning)
            }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                val radius = minOf(size.width, size.height) * 0.45f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxG = state.range.maxG.coerceAtLeast(0.5f)
                // Rings
                listOf(0.33f, 0.66f, 1f).forEach { f ->
                    drawCircle(color = HairlineDivider, radius = radius * f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                }
                drawLine(HairlineDivider, Offset(cx - radius, cy), Offset(cx + radius, cy), strokeWidth = 1f)
                drawLine(HairlineDivider, Offset(cx, cy - radius), Offset(cx, cy + radius), strokeWidth = 1f)
                // Trail
                val trail = state.trail.takeLast(32)
                for (i in 1 until trail.size) {
                    val p0 = trail[i - 1]
                    val p1 = trail[i]
                    val alpha = i.toFloat() / trail.size * 0.75f
                    drawLine(
                        color = OfficialCyan.copy(alpha = alpha),
                        start = Offset(cx + (p0.lateralG / maxG) * radius, cy - (p0.longitudinalG / maxG) * radius),
                        end = Offset(cx + (p1.lateralG / maxG) * radius, cy - (p1.longitudinalG / maxG) * radius),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                // Live Puck
                val px = (cx + (state.currentLateralG / maxG) * radius).coerceIn(cx - radius, cx + radius)
                val py = (cy - (state.currentLongitudinalG / maxG) * radius).coerceIn(cy - radius, cy + radius)
                drawCircle(color = CrimsonRedline, radius = 6.dp.toPx(), center = Offset(px, py))
                drawCircle(color = PureWhite, radius = 2.5.dp.toPx(), center = Offset(px, py))
            }
        }
    }
}

@Composable
private fun EgtHubPanel(
    state: EgtMonitorUiState,
    unitSystem: UnitSystem,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = state.latest
    val (egtVal, egtUnit) = UnitFormatter.formatTemp(latest?.egtC, unitSystem)
    val zoneColor = when (latest?.alertZone) {
        EgtAlertZone.CRITICAL -> CrimsonRedline
        EgtAlertZone.WARM -> AmberWarning
        EgtAlertZone.OPTIMAL -> TelemetryEmerald
        else -> OfficialCyan
    }
    val frac = ((latest?.egtC ?: 0.0) / state.fuelType.gaugeMaxC.coerceAtLeast(100.0)).toFloat().coerceIn(0f, 1f)

    HubPanelCard(
        title = "EGT & TURBINE",
        subtitle = latest?.alertZone?.label ?: state.fuelType.label,
        accent = AmberWarning,
        icon = Icons.Filled.Whatshot,
        onExpand = onExpand,
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue("EGT ($egtUnit)", egtVal, latest?.source?.badge ?: "WAITING", zoneColor)
            MetricBigValue("BOOST", latest?.boostPsi?.let { String.format(Locale.US, "%+.1f psi", it) } ?: "--", "Pk ${String.format(Locale.US, "%.1f", state.peaks.maxBoostPsi)}", OfficialCyan)
        }
        Spacer(Modifier.height(4.dp))
        // Thermal bar
        Canvas(modifier = Modifier.fillMaxWidth().height(12.dp)) {
            drawRoundRect(color = ElevatedPanel, size = size, cornerRadius = CornerRadius(6.dp.toPx()))
            drawRoundRect(color = zoneColor, size = Size(size.width * frac, size.height), cornerRadius = CornerRadius(6.dp.toPx()))
            val warnX = (state.fuelType.warningTempC / state.fuelType.gaugeMaxC).toFloat() * size.width
            drawLine(PureWhite.copy(alpha = 0.7f), Offset(warnX, 0f), Offset(warnX, size.height), strokeWidth = 2f)
        }
        Spacer(Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("AFR ${latest?.afr?.let { String.format(Locale.US, "%.1f", it) } ?: "--"}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = SteelSilver)
            Text("PR ${latest?.pressureRatio?.let { String.format(Locale.US, "%.2f", it) } ?: "--"}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = SteelSilver)
            Text("η ${latest?.turbineEfficiencyPct?.let { "${it.roundToInt()}%" } ?: "--"}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TelemetryEmerald)
        }
    }
}

@Composable
private fun AcousticsHubPanel(
    state: AcousticAnalyzerUiState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frame = state.latestFrame
    val spl = frame?.estimatedSplDb ?: 0.0
    val splColor = when {
        spl >= 92 -> CrimsonRedline
        spl >= 78 -> AmberWarning
        else -> TelemetryEmerald
    }
    val bands = frame?.bandLevels ?: List(7) { 0.08 }

    HubPanelCard(
        title = "NOISE · ACOUSTICS",
        subtitle = if (state.findings.isNotEmpty()) "${state.findings.size} finding(s)" else if (state.isCapturing) "LIVE" else "READY",
        accent = TelemetryEmerald,
        icon = Icons.Filled.GraphicEq,
        onExpand = onExpand,
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue("SPL", if (frame != null) String.format(Locale.US, "%.1f dB", spl) else "--", frame?.zone ?: state.selectedZone.shortLabel, splColor)
            MetricBigValue("DOM Hz", frame?.dominantFreqHz?.let { "${it.roundToInt()}" } ?: "--", "${state.parallelActiveCount} mic(s)", OfficialCyan)
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = bands.size.coerceAtLeast(1)
                val gap = 5.dp.toPx()
                val barW = (size.width - gap * (count - 1)) / count
                bands.forEachIndexed { idx, lvl ->
                    val f = lvl.toFloat().coerceIn(0.05f, 1f)
                    val barH = size.height * f
                    val c = when {
                        f >= 0.8f -> CrimsonRedline
                        f >= 0.55f -> AmberWarning
                        else -> TelemetryEmerald
                    }
                    drawRoundRect(
                        color = c.copy(alpha = 0.2f),
                        topLeft = Offset(idx * (barW + gap), 0f),
                        size = Size(barW, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                    drawRoundRect(
                        color = c,
                        topLeft = Offset(idx * (barW + gap), size.height - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                }
            }
            if (frame == null) {
                Surface(
                    color = ObsidianBlack.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = "TAP TO CAPTURE MIC",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, letterSpacing = 0.6.sp),
                        color = SteelSilver,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HubPanelCard(
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        onClick = onExpand,
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 0.4.sp), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HubBadge(subtitle, accent)
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Expand $title", tint = GunmetalMuted, modifier = Modifier.size(13.dp))
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
            content()
        }
    }
}

@Composable
private fun MetricBigValue(label: String, value: String, sub: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = GunmetalMuted, maxLines = 1, softWrap = false)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black), color = color, maxLines = 1, softWrap = false)
        Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = FontFamily.Monospace), color = SteelSilver, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun OtherMiniTile(label: String, value: String, color: Color, onClick: (() -> Unit)? = null) {
    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.3.sp), color = GunmetalMuted, maxLines = 1, softWrap = false)
            Text(value, style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = color, maxLines = 1, softWrap = false)
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, color = CarbonSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, color.copy(alpha = 0.4f)), content = content)
    } else {
        Surface(color = CarbonSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HairlineDivider), content = content)
    }
}

@Composable
private fun HubBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(5.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 8.5.sp),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}
