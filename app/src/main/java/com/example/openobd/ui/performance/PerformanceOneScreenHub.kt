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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.WbSunny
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
import com.example.openobd.domain.transport.VehicleLinkStatus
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

private data class VitalTileSpec(
    val label: String,
    val value: String,
    val color: Color,
    val onClick: (() -> Unit)? = null,
)

/**
 * Adaptive single-viewport, ZERO-SCROLL One-Page Live Telemetry Wall uniting:
 * - Dyno Test (live WHP & Torque curves + peaks)
 * - G-G & G-Force Accelerometer (friction circle trail + live G)
 * - EGT & Turbine (exhaust temperature bar + boost + AFR/PR/efficiency)
 * - Noise / Acoustics (SPL meter + 7-band FFT spectrum + inline 1-tap Mic toggle)
 * - All 16 core vehicle vitals visible simultaneously (zero horizontal or vertical scroll!)
 *
 * Includes built-in Reset Peaks, Safe Pace limit pill, Full-Screen, and Touch-Lock toggles.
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
    isAlwaysOn: Boolean = true,
    safePaceLimitKmh: Double? = null,
    onResetPeaks: () -> Unit = {},
    onToggleMic: () -> Unit = {},
    onOpenPaceGuard: () -> Unit = {},
    onToggleAlwaysOn: () -> Unit = {},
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
    val hasSnapshot = snapshot != null
    val rpm = snapshot?.rpm
    val linkStatus = connection.linkHealth.status
    val isLiveOrSim = linkStatus == VehicleLinkStatus.LIVE_VEHICLE || linkStatus == VehicleLinkStatus.SIMULATOR_MODE

    // Build all 16 vitals honestly (showing "--" when offline/unavailable instead of fake zeroes)
    val allVitals = remember(
        snapshot, unitSystem, dragState, fuelEconomy, tpmsUiState,
        batterySohPct, dpfSnapshot, dtcCount, redlineRpm, isLiveOrSim,
    ) {
        val (spd, spdUnit) = UnitFormatter.formatSpeed(snapshot?.speedKmh, unitSystem)
        val (ect, ectUnit) = UnitFormatter.formatTemp(snapshot?.coolantTempC, unitSystem)
        val (iat, iatUnit) = UnitFormatter.formatTemp(snapshot?.intakeAirTempC, unitSystem)
        val speedVal = if (snapshot?.speedKmh != null) "$spd $spdUnit" else "--"
        val ectVal = if (snapshot?.coolantTempC != null) "$ect$ectUnit" else "--"
        val iatVal = if (snapshot?.intakeAirTempC != null) "$iat$iatUnit" else "--"
        val econLabel = if (unitSystem == UnitSystem.METRIC) "L/100" else "MPG"
        val econVal = if (unitSystem == UnitSystem.METRIC) {
            fuelEconomy.instantLPer100km?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
        } else {
            fuelEconomy.instantMpgUs?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
        }
        val dragText = dragState.splits.zeroTo100KmhSec?.let { String.format(Locale.US, "%.2fs", it) } ?: "--"
        val tpmsValidPsi = tpmsUiState.readings.values.map { it.pressurePsi }.average().takeIf { !it.isNaN() }
        val tpmsText = tpmsValidPsi?.let {
            if (unitSystem == UnitSystem.METRIC) String.format(Locale.US, "%.2f bar", it * 0.0689476)
            else String.format(Locale.US, "%.1f psi", it)
        } ?: "--"
        val dpfText = dpfSnapshot?.sootLoadPct?.let { "${it.roundToInt()}%" } ?: "--"
        val battText = batterySohPct?.let { "${it.roundToInt()}%" } ?: "--"
        val ltftText = snapshot?.ltftPercent?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "--"
        val stftText = snapshot?.stftPercent?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "--"
        val mafText = snapshot?.mafGramsPerSec?.let { String.format(Locale.US, "%.1f g/s", it) } ?: "--"
        val loadText = snapshot?.engineLoadPercent?.let { "${it.roundToInt()}%" } ?: "--"
        val tpsText = snapshot?.throttlePercent?.let { "${it.roundToInt()}%" } ?: "--"
        val dtcValue = if (isLiveOrSim || hasSnapshot) "$dtcCount" else "--"
        val dtcColor = when {
            !isLiveOrSim && !hasSnapshot -> GunmetalMuted
            dtcCount > 0 -> CrimsonRedline
            else -> TelemetryEmerald
        }
        listOf(
            VitalTileSpec("RPM", rpm?.roundToInt()?.toString() ?: "--", if ((rpm ?: 0.0) >= redlineRpm) CrimsonRedline else if (rpm != null) OfficialCyan else GunmetalMuted),
            VitalTileSpec("SPEED", speedVal, if (snapshot?.speedKmh != null) PureWhite else GunmetalMuted),
            VitalTileSpec("VOLTS", snapshot?.voltageV?.let { String.format(Locale.US, "%.1fV", it) } ?: "--", if (snapshot?.voltageV != null) TelemetryEmerald else GunmetalMuted),
            VitalTileSpec("COOLANT", ectVal, if ((snapshot?.coolantTempC ?: 0.0) >= 105) CrimsonRedline else if (snapshot?.coolantTempC != null) AmberWarning else GunmetalMuted),
            VitalTileSpec("IAT", iatVal, if (snapshot?.intakeAirTempC != null) SteelSilver else GunmetalMuted),
            VitalTileSpec("LTFT", ltftText, if (abs(snapshot?.ltftPercent ?: 0.0) >= 10.0) AmberWarning else if (snapshot?.ltftPercent != null) TelemetryEmerald else GunmetalMuted),
            VitalTileSpec("STFT", stftText, if (abs(snapshot?.stftPercent ?: 0.0) >= 10.0) AmberWarning else if (snapshot?.stftPercent != null) OfficialCyan else GunmetalMuted),
            VitalTileSpec(econLabel, econVal, if (econVal != "--") OfficialCyan else GunmetalMuted),
            VitalTileSpec("MAF", mafText, if (snapshot?.mafGramsPerSec != null) OfficialCyan else GunmetalMuted),
            VitalTileSpec("LOAD", loadText, if (snapshot?.engineLoadPercent != null) SteelSilver else GunmetalMuted),
            VitalTileSpec("TPS", tpsText, if (snapshot?.throttlePercent != null) AmberWarning else GunmetalMuted),
            VitalTileSpec("DRAG 0-100", dragText, if (dragText != "--") AmberWarning else SteelSilver, onClick = onOpenDrag),
            VitalTileSpec("TPMS", tpmsText, if (tpmsText != "--") OfficialCyan else SteelSilver, onClick = onOpenTpms),
            VitalTileSpec("BATT SOH", battText, if (battText != "--") TelemetryEmerald else SteelSilver, onClick = onOpenBattery),
            VitalTileSpec("DPF SOOT", dpfText, if ((dpfSnapshot?.sootLoadPct ?: 0.0) >= 80.0) CrimsonRedline else SteelSilver, onClick = onOpenDpf),
            VitalTileSpec("DTCs", dtcValue, dtcColor, onClick = onOpenRaceEngineer),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("perf_one_screen_hub"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Shift Light Strip
        val rpmVal = rpm ?: 0.0
        val rpmFrac = (rpmVal / maxRpm.coerceAtLeast(3000)).toFloat().coerceIn(0f, 1f)
        Canvas(modifier = Modifier.fillMaxWidth().height(5.dp)) {
            val segments = 16
            val gap = 3.dp.toPx()
            val segW = (size.width - gap * (segments - 1)) / segments
            for (i in 0 until segments) {
                val thresh = (i + 1).toFloat() / segments
                val lit = rpmFrac >= thresh && rpmVal > 400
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
            IconButton(onClick = onClose, modifier = Modifier.size(38.dp).testTag("perf_hub_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "1-PAGE WALL",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 0.5.sp),
                color = PureWhite,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(6.dp))
            HubBadge(
                text = when (linkStatus) {
                    VehicleLinkStatus.LIVE_VEHICLE -> "LIVE"
                    VehicleLinkStatus.VEHICLE_UNAVAILABLE -> "NO ECU"
                    VehicleLinkStatus.CONNECTION_LOST -> "LOST"
                    VehicleLinkStatus.CONNECTION_FAILED, VehicleLinkStatus.DISCOVERY_FAILED -> "ERR"
                    VehicleLinkStatus.SIMULATOR_MODE -> "SIM"
                    VehicleLinkStatus.CONNECTING -> "CONN"
                    VehicleLinkStatus.DISCONNECTED -> "OFF"
                },
                color = when (linkStatus) {
                    VehicleLinkStatus.LIVE_VEHICLE -> TelemetryEmerald
                    VehicleLinkStatus.VEHICLE_UNAVAILABLE -> AmberWarning
                    VehicleLinkStatus.CONNECTION_LOST, VehicleLinkStatus.CONNECTION_FAILED, VehicleLinkStatus.DISCOVERY_FAILED -> CrimsonRedline
                    VehicleLinkStatus.SIMULATOR_MODE, VehicleLinkStatus.CONNECTING -> OfficialCyan
                    VehicleLinkStatus.DISCONNECTED -> GunmetalMuted
                },
            )
            if (safePaceLimitKmh != null && safePaceLimitKmh > 0.0) {
                Spacer(Modifier.width(6.dp))
                Surface(
                    onClick = onOpenPaceGuard,
                    color = AmberWarning.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.testTag("perf_hub_pace_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(11.dp))
                        Text(
                            text = "LIMIT ${safePaceLimitKmh.roundToInt()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.sp),
                            color = AmberWarning,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PerformanceHubMode.entries.forEach { m ->
                    val sel = m == hubMode
                    FilterChip(
                        selected = sel,
                        onClick = { hubMode = m },
                        label = { Text(m.label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonRedline.copy(alpha = 0.28f),
                            selectedLabelColor = PureWhite,
                            containerColor = ElevatedPanel,
                            labelColor = SteelSilver,
                        ),
                        modifier = Modifier.height(34.dp).testTag("perf_mode_${m.name.lowercase(Locale.US)}"),
                    )
                }
            }
            IconButton(
                onClick = onResetPeaks,
                modifier = Modifier.size(38.dp).testTag("perf_hub_reset_peaks"),
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = "Reset peaks", tint = SteelSilver, modifier = Modifier.size(19.dp))
            }
            IconButton(
                onClick = onToggleAlwaysOn,
                modifier = Modifier.size(38.dp).testTag("perf_hub_always_on_toggle"),
            ) {
                Icon(
                    imageVector = if (isAlwaysOn) Icons.Filled.WbSunny else Icons.Outlined.WbSunny,
                    contentDescription = if (isAlwaysOn) "Turn off always-on screen" else "Keep screen always on",
                    tint = if (isAlwaysOn) AmberWarning else SteelSilver,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onToggleFullScreen,
                modifier = Modifier.size(38.dp).testTag("perf_hub_fullscreen_toggle"),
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
                modifier = Modifier.size(38.dp).testTag("perf_hub_lock_button"),
            ) {
                Icon(Icons.Filled.Lock, contentDescription = "Lock touch screen", tint = CrimsonRedline, modifier = Modifier.size(18.dp))
            }
        }

        // 3. Adaptive Zero-Scroll Single-Viewport Content
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 820.dp
            val twoColPanels = maxWidth >= 560.dp
            val compactHeight = maxHeight < 520.dp

            when (hubMode) {
                PerformanceHubMode.VITALS -> {
                    val cols = if (wide) 4 else if (maxWidth >= 500.dp) 4 else 2
                    VitalsFullGrid(
                        vitals = allVitals,
                        columns = cols,
                        largeText = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                PerformanceHubMode.DYNO_G -> {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (twoColPanels) {
                                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DynoHubPanel(livePowerSamples, livePowerPeak, unitSystem, onOpenDyno, Modifier.weight(1f).fillMaxHeight())
                                    GForceHubPanel(gForceUiState, onOpenGForce, Modifier.weight(1f).fillMaxHeight())
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DynoHubPanel(livePowerSamples, livePowerPeak, unitSystem, onOpenDyno, Modifier.weight(1f).fillMaxWidth())
                                    GForceHubPanel(gForceUiState, onOpenGForce, Modifier.weight(1f).fillMaxWidth())
                                }
                            }
                        }
                        val perfVitals = listOf(allVitals[0], allVitals[1], allVitals[9], allVitals[10], allVitals[11], allVitals[12], allVitals[13], allVitals[15])
                        VitalsFullGrid(
                            vitals = perfVitals,
                            columns = if (wide) 8 else 4,
                            largeText = false,
                            modifier = Modifier.fillMaxWidth().height(if (wide) 62.dp else 104.dp),
                        )
                    }
                }

                PerformanceHubMode.THERM_NVH -> {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (twoColPanels) {
                                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EgtHubPanel(egtUiState, unitSystem, onOpenEgt, Modifier.weight(1f).fillMaxHeight())
                                    AcousticsHubPanel(acousticUiState, onToggleMic, onOpenAcoustics, Modifier.weight(1f).fillMaxHeight())
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    EgtHubPanel(egtUiState, unitSystem, onOpenEgt, Modifier.weight(1f).fillMaxWidth())
                                    AcousticsHubPanel(acousticUiState, onToggleMic, onOpenAcoustics, Modifier.weight(1f).fillMaxWidth())
                                }
                            }
                        }
                        val thermVitals = listOf(allVitals[3], allVitals[4], allVitals[5], allVitals[6], allVitals[7], allVitals[8], allVitals[14], allVitals[2])
                        VitalsFullGrid(
                            vitals = thermVitals,
                            columns = if (wide) 8 else 4,
                            largeText = false,
                            modifier = Modifier.fillMaxWidth().height(if (wide) 62.dp else 104.dp),
                        )
                    }
                }

                PerformanceHubMode.ALL -> {
                    // ALL: 4 hero panels (2x2) + ALL 16 vitals in a ZERO-SCROLL responsive grid!
                    val vitalsHeight = when {
                        wide && !compactHeight -> 112.dp
                        wide -> 98.dp
                        maxHeight >= 760.dp -> 196.dp
                        else -> 112.dp
                    }
                    val vitalsToShow = if (!wide && maxHeight < 760.dp) allVitals.take(8) else allVitals
                    val cols = if (wide) 8 else 4
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DynoHubPanel(livePowerSamples, livePowerPeak, unitSystem, onOpenDyno, Modifier.weight(1f).fillMaxHeight())
                                GForceHubPanel(gForceUiState, onOpenGForce, Modifier.weight(1f).fillMaxHeight())
                            }
                            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                EgtHubPanel(egtUiState, unitSystem, onOpenEgt, Modifier.weight(1f).fillMaxHeight())
                                AcousticsHubPanel(acousticUiState, onToggleMic, onOpenAcoustics, Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                        VitalsFullGrid(
                            vitals = vitalsToShow,
                            columns = cols,
                            largeText = false,
                            modifier = Modifier.fillMaxWidth().height(vitalsHeight),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VitalsFullGrid(
    vitals: List<VitalTileSpec>,
    columns: Int,
    largeText: Boolean,
    modifier: Modifier = Modifier,
) {
    val rows = remember(vitals, columns) { vitals.chunked(columns.coerceAtLeast(1)) }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                rowItems.forEach { spec ->
                    VitalGridTile(
                        spec = spec,
                        largeText = largeText,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                repeat((columns - rowItems.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun VitalGridTile(
    spec: VitalTileSpec,
    largeText: Boolean,
    modifier: Modifier = Modifier,
) {
    val inner: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (largeText) 12.dp else 6.dp, vertical = if (largeText) 10.dp else 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = spec.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (largeText) 12.sp else 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                ),
                color = GunmetalMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(if (largeText) 4.dp else 1.dp))
            Text(
                text = spec.value,
                style = if (largeText) {
                    MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black)
                } else {
                    MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                },
                color = spec.color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (spec.onClick != null) {
        Surface(
            onClick = spec.onClick,
            color = CarbonSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, spec.color.copy(alpha = 0.4f)),
            modifier = modifier,
            content = inner,
        )
    } else {
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HairlineDivider),
            modifier = modifier,
            content = inner,
        )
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
    val hasData = latest != null
    val curWhp = latest?.wheelHp?.let { String.format(Locale.US, "%.0f", it) } ?: "--"
    val curTq = latest?.let {
        String.format(Locale.US, "%.0f", if (unitSystem == UnitSystem.METRIC) it.wheelTorqueNm else it.wheelTorqueFtLb)
    } ?: "--"
    val pkWhp = if (peaks.peakWheelHp > 0.1) "Pk ${peaks.peakWheelHp.roundToInt()}" else "Pk --"
    val peakTqRaw = if (unitSystem == UnitSystem.METRIC) peaks.peakWheelTorqueNm else peaks.peakWheelTorqueFtLb
    val pkTq = if (peakTqRaw > 0.1) "Pk ${peakTqRaw.roundToInt()}" else "Pk --"
    val tqUnit = if (unitSystem == UnitSystem.METRIC) "Nm" else "ft-lb"

    HubPanelCard(
        title = "DYNO TEST",
        subtitle = latest?.estimationSource ?: "WAITING",
        accent = CrimsonRedline,
        icon = Icons.Filled.Speed,
        onExpand = onExpand,
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue("WHP", curWhp, pkWhp, if (hasData) CrimsonRedline else GunmetalMuted)
            MetricBigValue("TQ ($tqUnit)", curTq, pkTq, if (hasData) OfficialCyan else GunmetalMuted)
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawLine(HairlineDivider, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
                drawLine(HairlineDivider, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 0.6f)
                drawLine(HairlineDivider, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 0.6f)
                val tail = samples.takeLast(60)
                if (tail.size >= 2) {
                    val tqSelector: (LivePowerSample) -> Double = {
                        if (unitSystem == UnitSystem.METRIC) it.wheelTorqueNm else it.wheelTorqueFtLb
                    }
                    val maxVal = max(50.0, tail.maxOf { max(it.wheelHp, tqSelector(it) * 0.5) } * 1.15)
                    val hpPath = Path()
                    val tqPath = Path()
                    tail.forEachIndexed { idx, s ->
                        val x = idx.toFloat() / (tail.size - 1) * w
                        val yHp = h - (s.wheelHp / maxVal).toFloat().coerceIn(0f, 1f) * (h - 6f) - 3f
                        val yTq = h - (tqSelector(s) * 0.5 / maxVal).toFloat().coerceIn(0f, 1f) * (h - 6f) - 3f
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
            if (samples.size < 2) {
                EmptyPanelHint("Connect vehicle or run Demo to plot WHP / TQ", CrimsonRedline)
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
    val badgeText = when {
        state.isSimulating -> "SIM"
        !state.isLive && !state.hasSensor -> "NO SENSOR"
        state.isLive -> state.maneuver.label
        else -> "READY"
    }
    HubPanelCard(
        title = "G-G · G-FORCE",
        subtitle = badgeText,
        accent = OfficialCyan,
        icon = Icons.Filled.TrackChanges,
        onExpand = onExpand,
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue(
                "TOTAL G",
                String.format(Locale.US, "%.2f", state.currentCombinedG),
                "Pk ${String.format(Locale.US, "%.2f", state.peaks.maxCombinedG)}",
                if (state.isLive || state.isSimulating) OfficialCyan else GunmetalMuted,
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(String.format(Locale.US, "LAT %+.2fG", state.currentLateralG), fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = TelemetryEmerald)
                Text(String.format(Locale.US, "LNG %+.2fG", state.currentLongitudinalG), fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = AmberWarning)
                Text("±${String.format(Locale.US, "%.1f", state.range.maxG)}G scale", fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = GunmetalMuted)
            }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                val radius = minOf(size.width, size.height) * 0.45f
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxG = state.range.maxG.coerceAtLeast(0.5f)
                listOf(0.33f, 0.66f, 1f).forEach { f ->
                    drawCircle(color = HairlineDivider, radius = radius * f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                }
                drawLine(HairlineDivider, Offset(cx - radius, cy), Offset(cx + radius, cy), strokeWidth = 1f)
                drawLine(HairlineDivider, Offset(cx, cy - radius), Offset(cx, cy + radius), strokeWidth = 1f)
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
        else -> GunmetalMuted
    }
    val frac = ((latest?.egtC ?: 0.0) / state.fuelType.gaugeMaxC.coerceAtLeast(100.0)).toFloat().coerceIn(0f, 1f)
    val pkBoost = if (state.peaks.maxBoostPsi > 0.05) "Pk ${String.format(Locale.US, "%.1f", state.peaks.maxBoostPsi)}" else "Pk --"

    HubPanelCard(
        title = "EGT & TURBINE",
        subtitle = latest?.alertZone?.label ?: if (state.isObdConnected) "NO PID" else "WAITING",
        accent = AmberWarning,
        icon = Icons.Filled.Whatshot,
        onExpand = onExpand,
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue("EGT ($egtUnit)", egtVal, latest?.source?.badge ?: "WAITING", zoneColor)
            MetricBigValue(
                "BOOST",
                latest?.boostPsi?.let { String.format(Locale.US, "%+.1f psi", it) } ?: "--",
                pkBoost,
                if (latest?.boostPsi != null) OfficialCyan else GunmetalMuted,
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
            drawRoundRect(color = ElevatedPanel, size = size, cornerRadius = CornerRadius(7.dp.toPx()))
            if (latest != null) {
                drawRoundRect(color = zoneColor, size = Size(size.width * frac, size.height), cornerRadius = CornerRadius(7.dp.toPx()))
            }
            val warnX = (state.fuelType.warningTempC / state.fuelType.gaugeMaxC).toFloat().coerceIn(0f, 1f) * size.width
            drawLine(PureWhite.copy(alpha = 0.7f), Offset(warnX, 0f), Offset(warnX, size.height), strokeWidth = 2f)
        }
        if (latest == null) {
            Spacer(Modifier.weight(1f))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyPanelHint("Connect vehicle or run Demo for EGT & boost", AmberWarning)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("AFR ${latest?.afr?.let { String.format(Locale.US, "%.1f", it) } ?: "--"}", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = SteelSilver)
            Text("PR ${latest?.pressureRatio?.let { String.format(Locale.US, "%.2f", it) } ?: "--"}", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = SteelSilver)
            Text("η ${latest?.turbineEfficiencyPct?.let { "${it.roundToInt()}%" } ?: "--"}", fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = TelemetryEmerald)
        }
    }
}

@Composable
private fun AcousticsHubPanel(
    state: AcousticAnalyzerUiState,
    onToggleMic: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val frame = state.latestFrame
    val spl = frame?.estimatedSplDb ?: 0.0
    val splColor = when {
        frame == null -> GunmetalMuted
        spl >= 92 -> CrimsonRedline
        spl >= 78 -> AmberWarning
        else -> TelemetryEmerald
    }
    val bands = frame?.bandLevels ?: List(7) { 0.08 }
    val statusBadge = when {
        state.isSimulating -> "SIM"
        state.isCapturing -> "LIVE"
        !state.hasMicPermission -> "NO PERM"
        state.findings.isNotEmpty() -> "${state.findings.size} NOTE"
        else -> "READY"
    }

    HubPanelCard(
        title = "NOISE · ACOUSTICS",
        subtitle = statusBadge,
        accent = TelemetryEmerald,
        icon = Icons.Filled.GraphicEq,
        onExpand = onExpand,
        headerAction = {
            IconButton(
                onClick = onToggleMic,
                modifier = Modifier.size(28.dp).testTag("perf_hub_mic_toggle"),
            ) {
                Icon(
                    imageVector = if (state.isCapturing) Icons.Filled.Mic else Icons.Filled.MicOff,
                    contentDescription = if (state.isCapturing) "Stop mic capture" else "Start mic capture",
                    tint = if (state.isCapturing) TelemetryEmerald else SteelSilver,
                    modifier = Modifier.size(16.dp),
                )
            }
        },
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricBigValue("SPL", if (frame != null) String.format(Locale.US, "%.1f dB", spl) else "--", frame?.zone ?: state.selectedZone.shortLabel, splColor)
            MetricBigValue("DOM Hz", frame?.dominantFreqHz?.let { "${it.roundToInt()}" } ?: "--", "${state.parallelActiveCount} mic(s)", if (frame != null) OfficialCyan else GunmetalMuted)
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
                        frame == null -> GunmetalMuted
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
                EmptyPanelHint(
                    if (state.hasMicPermission) "Tap Mic icon to capture live FFT" else "Tap card to enable mic permission",
                    TelemetryEmerald,
                )
            }
        }
    }
}

@Composable
private fun EmptyPanelHint(text: String, accent: Color) {
    Surface(
        color = ObsidianBlack.copy(alpha = 0.78f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 9.5.sp),
            color = SteelSilver,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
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
    headerAction: (@Composable () -> Unit)? = null,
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
                    if (headerAction != null) headerAction()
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
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 19.sp), color = color, maxLines = 1, softWrap = false)
        Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontFamily = FontFamily.Monospace), color = SteelSilver, maxLines = 1, softWrap = false)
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
