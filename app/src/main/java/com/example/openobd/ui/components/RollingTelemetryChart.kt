package com.example.openobd.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.StackedLineChart
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.anomaly.RollingTrendBuffer
import com.example.openobd.domain.anomaly.RollingTrendPoint
import com.example.openobd.domain.anomaly.SeriesStats
import com.example.openobd.domain.anomaly.UnitSystem
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class TrendWindow(val seconds: Int, val label: String) {
    S15(15, "15s"),
    S30(30, "30s"),
    S60(60, "60s"),
}

private val PLOT_HORIZONTAL_INSET = 8.dp
private val PLOT_VERTICAL_INSET = 8.dp

/**
 * Interactive 60-second rolling telemetry chart built natively in Jetpack Compose Canvas.
 * Supports RPM, Boost/Vacuum (derived from MAP 010B), and Coolant Temperature with:
 * - Time-window switcher (15s / 30s / 60s)
 * - Stacked (3 dedicated lanes with Y-axis & threshold labels) vs Overlay (multi-axis) toggle
 * - Individual series toggles with live readouts and trend direction indicators
 * - Pause/Resume freeze-frame + timestamp-locked touch/drag crosshair scrubbing
 * - Floating inspector strip showing exact T-Xs age and values across all 3 series
 * - Min / Avg / Max stats strip and one-tap history reset
 */
@Composable
fun RollingTelemetryChartCard(
    points: List<RollingTrendPoint>,
    unitSystem: UnitSystem,
    onClearHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    var selectedWindow by remember { mutableStateOf(TrendWindow.S60) }
    var stackedMode by remember { mutableStateOf(true) }
    var showRpm by remember { mutableStateOf(true) }
    var showBoost by remember { mutableStateOf(true) }
    var showCoolant by remember { mutableStateOf(true) }
    var isPaused by remember { mutableStateOf(false) }
    var frozenPoints by remember { mutableStateOf<List<RollingTrendPoint>>(emptyList()) }
    var scrubbedTimestampMs by remember { mutableStateOf<Long?>(null) }

    val activePoints = if (isPaused) frozenPoints else points
    val latestTs = activePoints.lastOrNull()?.timestampMs ?: 0L
    val windowPoints = remember(activePoints, selectedWindow, latestTs) {
        if (activePoints.isEmpty()) emptyList()
        else {
            val cutoff = latestTs - (selectedWindow.seconds * 1_000L)
            activePoints.filter { it.timestampMs >= cutoff }
        }
    }

    val safeScrubIdx = remember(windowPoints, scrubbedTimestampMs) {
        val target = scrubbedTimestampMs ?: return@remember null
        RollingTrendBuffer.nearestIndexForTimestamp(windowPoints, target)
    }
    val isInspecting = safeScrubIdx != null || isPaused
    val focusedPoint = safeScrubIdx?.let { windowPoints[it] } ?: windowPoints.lastOrNull()
    val focusedAgeSec = if (focusedPoint != null && latestTs > 0L) {
        ((latestTs - focusedPoint.timestampMs) / 1000.0).coerceAtLeast(0.0)
    } else 0.0

    val boostUnit = if (unitSystem == UnitSystem.METRIC) "bar" else "psi"
    val tempUnit = if (unitSystem == UnitSystem.METRIC) "°C" else "°F"

    val convertTemp: (Double) -> Double = { c ->
        if (unitSystem == UnitSystem.METRIC) c else (c * 9.0 / 5.0) + 32.0
    }
    val boostSelector: (RollingTrendPoint) -> Double? = { pt ->
        if (unitSystem == UnitSystem.METRIC) pt.boostBar else pt.boostPsi
    }
    val formatBoost: (RollingTrendPoint?) -> String = { pt ->
        boostSelector(pt ?: RollingTrendPoint(0L))?.let { String.format(Locale.US, "%+.2f", it) } ?: "--"
    }
    val formatTemp: (RollingTrendPoint?) -> String = { pt ->
        pt?.coolantTempC?.let { "${convertTemp(it).roundToInt()}" } ?: "--"
    }
    val formatRpm: (RollingTrendPoint?) -> String = { pt ->
        pt?.rpm?.roundToInt()?.toString() ?: "--"
    }

    val rpmValues = remember(windowPoints) { windowPoints.mapNotNull { it.rpm } }
    val boostValues = remember(windowPoints, unitSystem) {
        windowPoints.mapNotNull { if (unitSystem == UnitSystem.METRIC) it.boostBar else it.boostPsi }
    }
    val coolantValues = remember(windowPoints, unitSystem) {
        windowPoints.mapNotNull { it.coolantTempC?.let(convertTemp) }
    }

    val rpmStats = remember(rpmValues) { RollingTrendBuffer.computeStats(rpmValues) }
    val boostStats = remember(boostValues) { RollingTrendBuffer.computeStats(boostValues) }
    val coolantStats = remember(coolantValues) { RollingTrendBuffer.computeStats(coolantValues) }

    val rpmDelta = remember(rpmValues) { RollingTrendBuffer.deltaFromAverage(rpmValues) }
    val boostDelta = remember(boostValues) { RollingTrendBuffer.deltaFromAverage(boostValues) }
    val coolantDelta = remember(coolantValues) { RollingTrendBuffer.deltaFromAverage(coolantValues) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("rolling_telemetry_chart_card"),
        color = skin.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isInspecting) skin.secondaryAccent.copy(alpha = 0.72f) else skin.border,
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawSkinBackdrop(skin = skin)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Header + Pause/Resume + Clear + Mode Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedWindow.seconds}S ROLLING TRENDS",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = skin.textPrimary,
                        )
                        Text(
                            text = when {
                                safeScrubIdx != null ->
                                    String.format(Locale.US, "Pinned at T-%.1fs · double-tap to live", focusedAgeSec)
                                isPaused ->
                                    "Paused · ${windowPoints.size} buffered pts"
                                windowPoints.isEmpty() ->
                                    "Waiting for live ECU samples"
                                else ->
                                    "Drag to scrub · ${windowPoints.size} live pts"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isInspecting) skin.secondaryAccent else skin.textMuted,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (isPaused) {
                                    isPaused = false
                                    scrubbedTimestampMs = null
                                } else {
                                    frozenPoints = points
                                    isPaused = true
                                }
                            },
                            enabled = points.isNotEmpty() || isPaused,
                            modifier = Modifier.testTag("trend_pause_resume_button"),
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = if (isPaused) "Resume live trend stream" else "Pause trend chart",
                                tint = if (isPaused) skin.secondaryAccent else skin.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                isPaused = false
                                frozenPoints = emptyList()
                                scrubbedTimestampMs = null
                                onClearHistory()
                            },
                            enabled = points.isNotEmpty() || frozenPoints.isNotEmpty(),
                            modifier = Modifier.testTag("trend_clear_history_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "Clear rolling trend history",
                                tint = if (points.isNotEmpty()) skin.textMuted else skin.textDim,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Time-window + Lanes/Overlay + Series Toggle Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrendWindow.entries.forEach { w ->
                        val selected = selectedWindow == w
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedWindow = w
                                scrubbedTimestampMs = null
                            },
                            label = {
                                Text(
                                    w.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = skin.primaryAccent,
                                selectedLabelColor = skin.screenBg,
                                containerColor = skin.screenBg,
                                labelColor = skin.textMuted,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = skin.border,
                                selectedBorderColor = skin.primaryAccent,
                            ),
                            modifier = Modifier.testTag("trend_window_${w.seconds}s"),
                        )
                    }

                    FilterChip(
                        selected = stackedMode,
                        onClick = { stackedMode = !stackedMode },
                        leadingIcon = {
                            Icon(
                                imageVector = if (stackedMode) Icons.Filled.StackedLineChart else Icons.Filled.ShowChart,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                if (stackedMode) "Lanes" else "Overlay",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = skin.recessedSurface,
                            selectedLabelColor = skin.textPrimary,
                            selectedLeadingIconColor = skin.secondaryAccent,
                            containerColor = skin.screenBg,
                            labelColor = skin.textMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = stackedMode,
                            borderColor = skin.border,
                            selectedBorderColor = skin.secondaryAccent.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier.testTag("trend_mode_toggle"),
                    )

                    SeriesToggleChip(
                        label = "RPM ${formatRpm(focusedPoint)}",
                        color = skin.seriesRpm,
                        selected = showRpm,
                        onClick = { if (showBoost || showCoolant || !showRpm) showRpm = !showRpm },
                        tag = "trend_toggle_rpm",
                    )
                    SeriesToggleChip(
                        label = "BOOST ${formatBoost(focusedPoint)} $boostUnit",
                        color = skin.seriesBoost,
                        selected = showBoost,
                        onClick = { if (showRpm || showCoolant || !showBoost) showBoost = !showBoost },
                        tag = "trend_toggle_boost",
                    )
                    SeriesToggleChip(
                        label = "COOLANT ${formatTemp(focusedPoint)}$tempUnit",
                        color = skin.seriesCoolant,
                        selected = showCoolant,
                        onClick = { if (showRpm || showBoost || !showCoolant) showCoolant = !showCoolant },
                        tag = "trend_toggle_coolant",
                    )
                }

                // Floating Scrub Inspector Strip (shown whenever inspecting a point or paused)
                AnimatedVisibility(visible = isInspecting && focusedPoint != null) {
                    Surface(
                        color = skin.recessedSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, skin.secondaryAccent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trend_inspector_strip"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "SAMPLE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                                    color = skin.textMuted,
                                )
                                Text(
                                    text = String.format(Locale.US, "T-%.1fs", focusedAgeSec),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = skin.secondaryAccent,
                                )
                            }
                            InspectorMetric(label = "RPM", value = formatRpm(focusedPoint), color = skin.seriesRpm)
                            InspectorMetric(
                                label = "BOOST",
                                value = "${formatBoost(focusedPoint)} $boostUnit",
                                color = skin.seriesBoost,
                            )
                            InspectorMetric(
                                label = "COOLANT",
                                value = "${formatTemp(focusedPoint)}$tempUnit",
                                color = skin.seriesCoolant,
                            )
                        }
                    }
                }

                // Interactive Plot Area
                if (windowPoints.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(skin.screenBg.copy(alpha = 0.65f))
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timeline,
                            contentDescription = null,
                            tint = skin.secondaryAccent.copy(alpha = 0.7f),
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "No Live Samples Yet",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = skin.textPrimary,
                        )
                        Text(
                            text = "Connect an ELM327 adapter or launch the simulator to plot rolling 60-second RPM, Boost & Coolant trends.",
                            style = MaterialTheme.typography.bodySmall,
                            color = skin.textMuted,
                        )
                    }
                } else {
                    val windowMs = (selectedWindow.seconds * 1_000L).toDouble()
                    val startTs = latestTs - windowMs

                    fun updateScrubFromX(xPx: Float, widthPx: Float, horizontalInsetPx: Float) {
                        val plotWidth = (widthPx - horizontalInsetPx * 2f).coerceAtLeast(1f)
                        val frac = ((xPx - horizontalInsetPx) / plotWidth).coerceIn(0f, 1f)
                        val targetTs = (startTs + frac * windowMs).roundToLong()
                        val idx = RollingTrendBuffer.nearestIndexForTimestamp(windowPoints, targetTs)
                        if (idx != null) {
                            scrubbedTimestampMs = windowPoints[idx].timestampMs
                        }
                    }

                    val scrubModifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(windowPoints, selectedWindow) {
                            val insetPx = PLOT_HORIZONTAL_INSET.toPx()
                            detectTapGestures(
                                onTap = { offset -> updateScrubFromX(offset.x, size.width.toFloat(), insetPx) },
                                onDoubleTap = {
                                    scrubbedTimestampMs = null
                                    isPaused = false
                                },
                            )
                        }
                        .pointerInput(windowPoints, selectedWindow) {
                            val insetPx = PLOT_HORIZONTAL_INSET.toPx()
                            detectHorizontalDragGestures(
                                onDragStart = { offset -> updateScrubFromX(offset.x, size.width.toFloat(), insetPx) },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    updateScrubFromX(change.position.x, size.width.toFloat(), insetPx)
                                },
                            )
                        }

                    if (stackedMode) {
                        Column(
                            modifier = scrubModifier,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (showRpm) {
                                val maxRpm = maxOf(2500.0, (rpmStats?.max ?: 2000.0) * 1.15)
                                SingleSeriesLane(
                                    title = "ENGINE RPM",
                                    valueText = "${formatRpm(focusedPoint)} rpm",
                                    deltaText = formatDelta(rpmDelta, decimals = 0, suffix = ""),
                                    deltaPositive = (rpmDelta ?: 0.0) >= 0.0,
                                    accent = skin.seriesRpm,
                                    points = windowPoints,
                                    startTs = startTs,
                                    windowMs = windowMs,
                                    valueSelector = { it.rpm },
                                    minBound = 0.0,
                                    maxBound = maxRpm,
                                    minLabel = "0",
                                    maxLabel = formatAxisRpm(maxRpm),
                                    referenceLine = 6200.0.takeIf { it < maxRpm },
                                    referenceLabel = "6.2k",
                                    referenceColor = skin.redlineGlow,
                                    scrubbedIndex = safeScrubIdx,
                                    laneHeight = 72.dp,
                                )
                            }
                            if (showBoost) {
                                val unitScale = if (unitSystem == UnitSystem.METRIC) 1.0 else 14.5038
                                val minB = minOf(-1.0 * unitScale, (boostStats?.min ?: (-0.7 * unitScale)) * 1.15)
                                val maxB = maxOf(0.25 * unitScale, (boostStats?.max ?: (0.1 * unitScale)) * 1.25)
                                SingleSeriesLane(
                                    title = "BOOST / VAC (MAP)",
                                    valueText = "${formatBoost(focusedPoint)} $boostUnit",
                                    deltaText = formatDelta(boostDelta, decimals = 2, suffix = ""),
                                    deltaPositive = (boostDelta ?: 0.0) >= 0.0,
                                    accent = skin.seriesBoost,
                                    points = windowPoints,
                                    startTs = startTs,
                                    windowMs = windowMs,
                                    valueSelector = boostSelector,
                                    minBound = minB,
                                    maxBound = maxB,
                                    minLabel = String.format(Locale.US, "%+.1f", minB),
                                    maxLabel = String.format(Locale.US, "%+.1f", maxB),
                                    referenceLine = 0.0,
                                    referenceLabel = "0 $boostUnit",
                                    scrubbedIndex = safeScrubIdx,
                                    laneHeight = 72.dp,
                                )
                            }
                            if (showCoolant) {
                                val isMetric = unitSystem == UnitSystem.METRIC
                                val warnThreshold = if (isMetric) 105.0 else 221.0
                                val minFallback = if (isMetric) 40.0 else 104.0
                                val maxFallback = if (isMetric) 95.0 else 203.0
                                val pad = if (isMetric) 10.0 else 18.0
                                val minFloor = if (isMetric) 0.0 else 32.0
                                val minC = ((coolantStats?.min ?: minFallback) - pad).coerceAtLeast(minFloor)
                                val maxC = maxOf(
                                    (coolantStats?.max ?: maxFallback) + pad,
                                    warnThreshold + if (isMetric) 5.0 else 10.0,
                                )
                                SingleSeriesLane(
                                    title = "COOLANT TEMP",
                                    valueText = "${formatTemp(focusedPoint)} $tempUnit",
                                    deltaText = formatDelta(coolantDelta, decimals = 1, suffix = tempUnit),
                                    deltaPositive = (coolantDelta ?: 0.0) >= 0.0,
                                    accent = skin.seriesCoolant,
                                    points = windowPoints,
                                    startTs = startTs,
                                    windowMs = windowMs,
                                    valueSelector = { it.coolantTempC?.let(convertTemp) },
                                    minBound = minC,
                                    maxBound = maxC,
                                    minLabel = "${minC.roundToInt()}$tempUnit",
                                    maxLabel = "${maxC.roundToInt()}$tempUnit",
                                    referenceLine = warnThreshold,
                                    referenceLabel = "${warnThreshold.roundToInt()}$tempUnit",
                                    referenceColor = skin.redlineGlow,
                                    scrubbedIndex = safeScrubIdx,
                                    laneHeight = 72.dp,
                                )
                            }
                        }
                    } else {
                        OverlayMultiSeriesCanvas(
                            points = windowPoints,
                            startTs = startTs,
                            windowMs = windowMs,
                            unitSystem = unitSystem,
                            showRpm = showRpm,
                            showBoost = showBoost,
                            showCoolant = showCoolant,
                            scrubbedIndex = safeScrubIdx,
                            modifier = scrubModifier.height(198.dp),
                        )
                    }

                    // Time Axis Footer aligned with horizontal grid ticks
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PLOT_HORIZONTAL_INSET),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("-${selectedWindow.seconds}s", style = axisLabelStyle(skin.textDim))
                        Text("-${(selectedWindow.seconds * 3) / 4}s", style = axisLabelStyle(skin.textDim))
                        Text("-${selectedWindow.seconds / 2}s", style = axisLabelStyle(skin.textDim))
                        Text("-${selectedWindow.seconds / 4}s", style = axisLabelStyle(skin.textDim))
                        if (isInspecting) {
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = skin.secondaryAccent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(skin.secondaryAccent.copy(alpha = 0.16f))
                                    .clickable {
                                        scrubbedTimestampMs = null
                                        isPaused = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("trend_resume_live_button"),
                            )
                        } else {
                            Text(
                                "NOW",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = skin.primaryAccent,
                            )
                        }
                    }
                }

                // Window Min / Avg / Max Stats Strip
                if (windowPoints.isNotEmpty()) {
                    HorizontalDivider(color = skin.border)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (showRpm && rpmStats != null) {
                            CompactStatSummary(
                                label = "RPM",
                                stats = rpmStats,
                                formatValue = { it.roundToInt().toString() },
                                accent = skin.seriesRpm,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (showBoost && boostStats != null) {
                            CompactStatSummary(
                                label = "BOOST ($boostUnit)",
                                stats = boostStats,
                                formatValue = { String.format(Locale.US, "%+.2f", it) },
                                accent = skin.seriesBoost,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (showCoolant && coolantStats != null) {
                            CompactStatSummary(
                                label = "COOLANT ($tempUnit)",
                                stats = coolantStats,
                                formatValue = { it.roundToInt().toString() },
                                accent = skin.seriesCoolant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleSeriesLane(
    title: String,
    valueText: String,
    deltaText: String?,
    deltaPositive: Boolean,
    accent: Color,
    points: List<RollingTrendPoint>,
    startTs: Double,
    windowMs: Double,
    valueSelector: (RollingTrendPoint) -> Double?,
    minBound: Double,
    maxBound: Double,
    minLabel: String,
    maxLabel: String,
    referenceLine: Double?,
    referenceLabel: String? = null,
    referenceColor: Color? = null,
    scrubbedIndex: Int?,
    laneHeight: Dp,
) {
    val skin = LocalGaugeSkin.current
    val textMeasurer = rememberTextMeasurer()
    val resolvedRefColor = referenceColor ?: skin.textMuted
    val axisStyle = TextStyle(color = skin.textDim, fontSize = 8.sp, fontWeight = FontWeight.Medium)
    val refStyle = TextStyle(color = resolvedRefColor.copy(alpha = 0.85f), fontSize = 8.sp, fontWeight = FontWeight.Bold)

    Surface(
        color = skin.screenBg.copy(alpha = 0.72f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, skin.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PLOT_HORIZONTAL_INSET, vertical = PLOT_VERTICAL_INSET),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = skin.textMuted,
                    )
                    if (deltaText != null) {
                        Text(
                            text = (if (deltaPositive) "▲ " else "▼ ") + deltaText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                            color = if (deltaPositive) accent.copy(alpha = 0.85f) else skin.textMuted,
                        )
                    }
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(laneHeight),
            ) {
                val w = size.width
                val h = size.height
                val span = (maxBound - minBound).coerceAtLeast(0.01)

                // Vertical quarter-window gridlines
                for (q in 1..3) {
                    val gx = w * (q / 4f)
                    drawLine(
                        color = skin.border.copy(alpha = 0.35f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, h),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Horizontal midline
                drawLine(
                    color = skin.border.copy(alpha = 0.65f),
                    start = Offset(0f, h / 2f),
                    end = Offset(w, h / 2f),
                    strokeWidth = 1.dp.toPx(),
                )

                // Reference threshold dashed line + label
                if (referenceLine != null && referenceLine in minBound..maxBound) {
                    val ry = (h * (1.0 - (referenceLine - minBound) / span)).toFloat()
                    drawLine(
                        color = resolvedRefColor.copy(alpha = 0.60f),
                        start = Offset(0f, ry),
                        end = Offset(w, ry),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f),
                    )
                    if (!referenceLabel.isNullOrBlank()) {
                        val refMeasured = textMeasurer.measure(referenceLabel, style = refStyle)
                        val labelY = (ry - refMeasured.size.height - 2f).coerceIn(0f, (h - refMeasured.size.height).coerceAtLeast(0f))
                        drawText(
                            textLayoutResult = refMeasured,
                            topLeft = Offset((w - refMeasured.size.width - 2f).coerceAtLeast(0f), labelY),
                        )
                    }
                }

                // Subtle Y-axis min / max labels (left edge)
                val maxMeasured = textMeasurer.measure(maxLabel, style = axisStyle)
                val minMeasured = textMeasurer.measure(minLabel, style = axisStyle)
                drawText(textLayoutResult = maxMeasured, topLeft = Offset(2f, 0f))
                drawText(
                    textLayoutResult = minMeasured,
                    topLeft = Offset(2f, (h - minMeasured.size.height).coerceAtLeast(0f)),
                )

                val coords = ArrayList<Offset>(points.size)
                var scrubOffset: Offset? = null
                points.forEachIndexed { i, pt ->
                    val v = valueSelector(pt) ?: return@forEachIndexed
                    val x = (((pt.timestampMs - startTs) / windowMs) * w).toFloat().coerceIn(0f, w)
                    val y = (h * (1.0 - ((v - minBound) / span).coerceIn(0.0, 1.0))).toFloat()
                    val off = Offset(x, y)
                    coords.add(off)
                    if (scrubbedIndex == i) scrubOffset = off
                }

                if (coords.size >= 2) {
                    val linePath = buildSmoothPath(coords)
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, h)
                        lineTo(coords.first().x, h)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = if (skin.showNeonGlow) 0.36f else 0.28f),
                                accent.copy(alpha = 0.01f),
                            ),
                        ),
                    )
                    if (skin.showNeonGlow) {
                        drawPath(
                            path = linePath,
                            color = accent.copy(alpha = 0.32f),
                            style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    drawPath(
                        path = linePath,
                        color = accent,
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                if (coords.isNotEmpty()) {
                    val tip = coords.last()
                    drawCircle(color = accent.copy(alpha = 0.35f), radius = 6.dp.toPx(), center = tip)
                    drawCircle(color = skin.textPrimary, radius = 3.dp.toPx(), center = tip)
                }

                if (scrubOffset != null) {
                    drawLine(
                        color = skin.textPrimary.copy(alpha = 0.65f),
                        start = Offset(scrubOffset!!.x, 0f),
                        end = Offset(scrubOffset!!.x, h),
                        strokeWidth = 1.2.dp.toPx(),
                    )
                    drawCircle(color = accent, radius = 5.dp.toPx(), center = scrubOffset!!)
                    drawCircle(color = skin.textPrimary, radius = 2.5.dp.toPx(), center = scrubOffset!!)
                }
            }
        }
    }
}

@Composable
private fun OverlayMultiSeriesCanvas(
    points: List<RollingTrendPoint>,
    startTs: Double,
    windowMs: Double,
    unitSystem: UnitSystem,
    showRpm: Boolean,
    showBoost: Boolean,
    showCoolant: Boolean,
    scrubbedIndex: Int?,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = TextStyle(color = skin.textDim, fontSize = 8.sp, fontWeight = FontWeight.Medium)

    Surface(
        color = skin.screenBg.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, skin.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PLOT_HORIZONTAL_INSET, vertical = PLOT_VERTICAL_INSET),
        ) {
            val w = size.width
            val h = size.height

            // Horizontal & vertical gridlines
            for (i in 0..4) {
                val y = h * (i / 4f)
                drawLine(
                    color = skin.border.copy(alpha = 0.55f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            for (q in 1..3) {
                val gx = w * (q / 4f)
                drawLine(
                    color = skin.border.copy(alpha = 0.32f),
                    start = Offset(gx, 0f),
                    end = Offset(gx, h),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Normalized top/bottom labels
            val topLabel = textMeasurer.measure("100%", style = axisStyle)
            val midLabel = textMeasurer.measure("50%", style = axisStyle)
            val lowLabel = textMeasurer.measure("0%", style = axisStyle)
            drawText(topLabel, topLeft = Offset(2f, 0f))
            drawText(midLabel, topLeft = Offset(2f, (h - midLabel.size.height) / 2f))
            drawText(lowLabel, topLeft = Offset(2f, (h - lowLabel.size.height).coerceAtLeast(0f)))

            // Draw single vertical crosshair aligned with scrubbed timestamp
            if (scrubbedIndex != null && scrubbedIndex in points.indices) {
                val scrubX = (((points[scrubbedIndex].timestampMs - startTs) / windowMs) * w)
                    .toFloat()
                    .coerceIn(0f, w)
                drawLine(
                    color = skin.textPrimary.copy(alpha = 0.58f),
                    start = Offset(scrubX, 0f),
                    end = Offset(scrubX, h),
                    strokeWidth = 1.2.dp.toPx(),
                )
            }

            fun drawNormalizedSeries(
                color: Color,
                valueSelector: (RollingTrendPoint) -> Double?,
                minVal: Double,
                maxVal: Double,
            ) {
                val span = (maxVal - minVal).coerceAtLeast(0.01)
                val coords = ArrayList<Offset>(points.size)
                var scrubPt: Offset? = null
                points.forEachIndexed { idx, pt ->
                    val v = valueSelector(pt) ?: return@forEachIndexed
                    val x = (((pt.timestampMs - startTs) / windowMs) * w).toFloat().coerceIn(0f, w)
                    val y = (h * (1.0 - ((v - minVal) / span).coerceIn(0.0, 1.0))).toFloat()
                    val off = Offset(x, y)
                    coords.add(off)
                    if (scrubbedIndex == idx) scrubPt = off
                }
                if (coords.size >= 2) {
                    val path = buildSmoothPath(coords)
                    if (skin.showNeonGlow) {
                        drawPath(
                            path = path,
                            color = color.copy(alpha = 0.30f),
                            style = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                if (coords.isNotEmpty()) {
                    drawCircle(color = color, radius = 4.dp.toPx(), center = coords.last())
                }
                if (scrubPt != null) {
                    drawCircle(color = color, radius = 5.5.dp.toPx(), center = scrubPt!!)
                    drawCircle(color = skin.textPrimary, radius = 2.5.dp.toPx(), center = scrubPt!!)
                }
            }

            if (showRpm) {
                val maxRpm = maxOf(3000.0, (points.mapNotNull { it.rpm }.maxOrNull() ?: 2500.0) * 1.15)
                drawNormalizedSeries(skin.seriesRpm, { it.rpm }, 0.0, maxRpm)
            }
            if (showBoost) {
                val selector: (RollingTrendPoint) -> Double? = {
                    if (unitSystem == UnitSystem.METRIC) it.boostBar else it.boostPsi
                }
                val lo = if (unitSystem == UnitSystem.METRIC) -1.0 else -14.5
                val hi = maxOf(
                    if (unitSystem == UnitSystem.METRIC) 0.5 else 7.5,
                    (points.mapNotNull(selector).maxOrNull() ?: 0.0) * 1.25,
                )
                drawNormalizedSeries(skin.seriesBoost, selector, lo, hi)
            }
            if (showCoolant) {
                val lo = if (unitSystem == UnitSystem.METRIC) 40.0 else 104.0
                val hi = if (unitSystem == UnitSystem.METRIC) 120.0 else 248.0
                drawNormalizedSeries(
                    skin.seriesCoolant,
                    { c -> c.coolantTempC?.let { if (unitSystem == UnitSystem.METRIC) it else (it * 9.0 / 5.0) + 32.0 } },
                    lo,
                    hi,
                )
            }
        }
    }
}

private fun buildSmoothPath(coords: List<Offset>): Path {
    val path = Path()
    if (coords.isEmpty()) return path
    path.moveTo(coords[0].x, coords[0].y)
    for (i in 1 until coords.size) {
        val prev = coords[i - 1]
        val curr = coords[i]
        val midX = (prev.x + curr.x) / 2f
        path.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
    }
    return path
}

private fun formatAxisRpm(value: Double): String {
    return if (value >= 1000.0) String.format(Locale.US, "%.1fk", value / 1000.0)
    else value.roundToInt().toString()
}

private fun formatDelta(delta: Double?, decimals: Int, suffix: String): String? {
    delta ?: return null
    val mag = abs(delta)
    if (decimals == 0 && mag < 15.0) return null
    if (decimals == 1 && mag < 0.5) return null
    if (decimals == 2 && mag < 0.02) return null
    val num = if (decimals == 0) mag.roundToInt().toString()
    else String.format(Locale.US, "%.${decimals}f", mag)
    return "$num$suffix"
}

private fun axisLabelStyle(color: Color) = TextStyle(
    color = color,
    fontSize = 10.sp,
    fontWeight = FontWeight.Medium,
)

@Composable
private fun InspectorMetric(
    label: String,
    value: String,
    color: Color,
) {
    val skin = LocalGaugeSkin.current
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
            color = skin.textMuted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = color,
        )
    }
}

@Composable
private fun SeriesToggleChip(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val skin = LocalGaugeSkin.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (selected) color else skin.textDim),
            )
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.16f),
            selectedLabelColor = color,
            containerColor = skin.screenBg,
            labelColor = skin.textMuted,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = skin.border,
            selectedBorderColor = color.copy(alpha = 0.6f),
        ),
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun CompactStatSummary(
    label: String,
    stats: SeriesStats,
    formatValue: (Double) -> String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val skin = LocalGaugeSkin.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = skin.textMuted,
            maxLines = 1,
        )
        Text(
            text = "${formatValue(stats.min)} · ${formatValue(stats.max)}",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
        )
        Text(
            text = "avg ${formatValue(stats.avg)}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = skin.textDim,
            maxLines = 1,
        )
    }
}
