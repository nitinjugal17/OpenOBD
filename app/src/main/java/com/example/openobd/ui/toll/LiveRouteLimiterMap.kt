package com.example.openobd.ui.toll

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ForkLeft
import androidx.compose.material.icons.filled.ForkRight
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.toll.LiveNavigationProgress
import com.example.openobd.domain.toll.RecordedMotionEvent
import com.example.openobd.domain.toll.RoadLimiterItem
import com.example.openobd.domain.toll.RoadLimiterType
import com.example.openobd.domain.toll.RoadRouteAnalysis
import com.example.openobd.domain.toll.RouteManeuverStep
import com.example.openobd.domain.toll.RouteTollGateDetail
import com.example.openobd.domain.toll.TollSessionState
import com.example.openobd.domain.toll.TollTimeCheckMetrics
import com.example.openobd.domain.toll.UpcomingTollSuggestion
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.TelemetryEmerald
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val UnpavedOrange = Color(0xFFFF7043)
private val AltRouteSlate = Color(0xFF78909C)

private data class MapViewport(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val width: Float,
    val height: Float,
    val paddingPx: Float,
    val zoom: Float,
    val pan: Offset,
) {
    private val drawableW = (width - paddingPx * 2f).coerceAtLeast(1f)
    private val drawableH = (height - paddingPx * 2f).coerceAtLeast(1f)
    private val centerX = width * 0.5f
    private val centerY = height * 0.5f
    private val latSpan = (maxLat - minLat).coerceAtLeast(1e-5)
    private val lonSpan = (maxLon - minLon).coerceAtLeast(1e-5)

    fun toScreen(lat: Double, lon: Double): Offset {
        val baseX = paddingPx + ((lon - minLon) / lonSpan).toFloat() * drawableW
        val baseY = paddingPx + (1f - ((lat - minLat) / latSpan).toFloat()) * drawableH
        val zx = centerX + (baseX - centerX) * zoom + pan.x
        val zy = centerY + (baseY - centerY) * zoom + pan.y
        return Offset(zx, zy)
    }

    fun kmPerPixel(): Double {
        val midLat = (minLat + maxLat) * 0.5
        val fullWidthKm = lonSpan * 111.32 * cos(Math.toRadians(midLat)).coerceAtLeast(0.15)
        return fullWidthKm / (drawableW * zoom.coerceAtLeast(1f))
    }
}

private fun buildAspectSafeViewport(
    points: List<Pair<Double, Double>>,
    size: IntSize,
    paddingPx: Float,
    zoom: Float,
    pan: Offset,
    followLatLon: Pair<Double, Double>?,
): MapViewport {
    val rawMinLat = points.minOf { it.first }
    val rawMaxLat = points.maxOf { it.first }
    val rawMinLon = points.minOf { it.second }
    val rawMaxLon = points.maxOf { it.second }
    val midLat = (rawMinLat + rawMaxLat) * 0.5
    val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.2)

    var latSpan = max(rawMaxLat - rawMinLat, 0.014) * 1.24
    var lonSpan = max(rawMaxLon - rawMinLon, 0.014) * 1.24

    val drawW = (size.width - paddingPx * 2f).coerceAtLeast(1f)
    val drawH = (size.height - paddingPx * 2f).coerceAtLeast(1f)
    val viewAspect = drawW / drawH
    val geoAspect = (lonSpan * cosLat) / latSpan
    if (geoAspect < viewAspect) {
        lonSpan = (latSpan * viewAspect) / cosLat
    } else {
        latSpan = (lonSpan * cosLat) / viewAspect
    }

    val centerLat = (rawMinLat + rawMaxLat) * 0.5
    val centerLon = (rawMinLon + rawMaxLon) * 0.5
    val minLat = centerLat - latSpan * 0.5
    val maxLat = centerLat + latSpan * 0.5
    val minLon = centerLon - lonSpan * 0.5
    val maxLon = centerLon + lonSpan * 0.5

    val effectivePan = if (followLatLon != null) {
        val base = MapViewport(minLat, maxLat, minLon, maxLon, size.width.toFloat(), size.height.toFloat(), paddingPx, zoom, Offset.Zero)
        val vPos = base.toScreen(followLatLon.first, followLatLon.second)
        Offset(size.width * 0.5f - vPos.x, size.height * 0.5f - vPos.y)
    } else pan

    return MapViewport(minLat, maxLat, minLon, maxLon, size.width.toFloat(), size.height.toFloat(), paddingPx, zoom, effectivePan)
}

@Composable
internal fun LiveRouteLimiterMap(
    session: TollSessionState,
    metrics: TollTimeCheckMetrics,
    analysis: RoadRouteAnalysis?,
    routeOptions: List<RoadRouteAnalysis>,
    selectedRouteIndex: Int,
    liveNavProgress: LiveNavigationProgress?,
    selectedLimiter: RoadLimiterItem?,
    liveBearingDeg: Float?,
    accent: Color,
    onSelectRoute: (Int) -> Unit,
    onSelectLimiter: (RoadLimiterItem?) -> Unit,
    onReroute: () -> Unit,
    onOpenRouteInMaps: () -> Unit,
    recordedEvents: List<RecordedMotionEvent> = emptyList(),
    upcomingToll: UpcomingTollSuggestion? = null,
    tollGates: List<RouteTollGateDetail> = emptyList(),
    selectedTollGate: RouteTollGateDetail? = null,
    tollSectionBumpStats: Map<String, Pair<Int, Int>> = emptyMap(),
    onSelectTollGate: (RouteTollGateDetail?) -> Unit = {},
    onMarkTollPassed: () -> Unit = {},
    preferTollRoads: Boolean = false,
    tollPreferenceNotice: String? = null,
    onTogglePreferTollRoads: (Boolean) -> Unit = {},
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val corridor = session.activeCorridor
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val bgCard = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    val routePts = analysis?.routePoints.orEmpty()
    val coloredSegs = analysis?.coloredSegments.orEmpty()
    val limiters = analysis?.limiters.orEmpty()
    val effectiveTollGates = if (tollGates.isNotEmpty()) tollGates else analysis?.tollGates.orEmpty()
    val displayedOptions = if (routeOptions.size > 1) routeOptions else emptyList()
    val nextTollGateId = liveNavProgress?.nextTollGate?.id
    val passedTollCount = liveNavProgress?.passedTollCount ?: 0

    val tollPulse = if (nextTollGateId != null) {
        val pulseTransition = rememberInfiniteTransition(label = "toll_pulse")
        val animated by pulseTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "toll_pulse_alpha",
        )
        animated
    } else {
        0.35f
    }

    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var followVehicle by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val allGeoPoints = remember(corridor, routeOptions, analysis, session.trailPoints, session.lastLat, session.lastLon) {
        buildList {
            add(corridor.gateA.lat to corridor.gateA.lon)
            add(corridor.gateB.lat to corridor.gateB.lon)
            routeOptions.forEach { opt -> opt.routePoints.forEach { add(it.lat to it.lon) } }
            analysis?.routePoints?.forEach { add(it.lat to it.lon) }
            session.trailPoints.forEach { add(it.lat to it.lon) }
            if (session.lastLat != null && session.lastLon != null) {
                add(session.lastLat to session.lastLon)
            }
        }.ifEmpty { listOf(12.97 to 77.59, 13.02 to 77.65) }
    }

    val followTarget = if (followVehicle && session.lastLat != null && session.lastLon != null) {
        session.lastLat to session.lastLon
    } else null

    val latestAllPoints by rememberUpdatedState(allGeoPoints)
    val latestLimiters by rememberUpdatedState(limiters)
    val latestSelectedLimiter by rememberUpdatedState(selectedLimiter)
    val latestTollGates by rememberUpdatedState(effectiveTollGates)
    val latestSelectedTollGate by rememberUpdatedState(selectedTollGate)
    val latestZoom by rememberUpdatedState(zoom)
    val latestPan by rememberUpdatedState(pan)
    val latestFollowTarget by rememberUpdatedState(followTarget)
    val latestSize by rememberUpdatedState(canvasSize)
    val latestOnSelectLimiter by rememberUpdatedState(onSelectLimiter)
    val latestOnSelectTollGate by rememberUpdatedState(onSelectTollGate)

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val pinPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.testTag("pace_guard_live_map_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxSize() else Modifier)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Top Turn-by-Turn / Off-Route Banner
            when {
                liveNavProgress?.isOffRoute == true -> {
                    Surface(
                        color = AmberWarning.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().testTag("pace_guard_off_route_banner"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "OFF ROUTE · ${String.format(Locale.US, "%.1f", liveNavProgress.lateralOffRouteKm)} km off path",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AmberWarning,
                                )
                                Text(
                                    text = "Tap Re-route to recalculate from your live GPS.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = onReroute,
                                colors = ButtonDefaults.textButtonColors(contentColor = OfficialCyan),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.testTag("pace_guard_reroute_button"),
                            ) {
                                Text("Re-route", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                liveNavProgress?.nextTurn != null -> {
                    val turn = liveNavProgress.nextTurn
                    val distStr = liveNavProgress.distanceToNextTurnKm?.let { formatTurnDist(it) }.orEmpty()
                    Surface(
                        color = OfficialCyan.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth().testTag("pace_guard_next_turn_banner"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = maneuverIcon(turn),
                                contentDescription = null,
                                tint = OfficialCyan,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = turn.instruction,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (distStr.isNotEmpty()) {
                                Surface(color = OfficialCyan.copy(alpha = 0.22f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = distStr,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = OfficialCyan,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (routePts.size > 2) "Multi-Route & Limiter Map" else "Live GPS Corridor Map",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                onClick = { onTogglePreferTollRoads(!preferTollRoads) },
                                color = if (preferTollRoads) OfficialCyan.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (preferTollRoads) OfficialCyan else outlineColor.copy(alpha = 0.4f)),
                                modifier = Modifier.testTag("pace_guard_map_toll_only_toggle"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Toll,
                                        contentDescription = null,
                                        tint = if (preferTollRoads) OfficialCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = if (preferTollRoads) "Toll Only ON" else "Toll / Exp",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (preferTollRoads) OfficialCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = "${(metrics.progressFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                        }
                    }
                }
            }

            // Multi-Route Selector Chips + Toll/Exp Only Pill
            if (displayedOptions.isNotEmpty() || !tollPreferenceNotice.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (displayedOptions.isNotEmpty()) {
                        Surface(
                            onClick = { onTogglePreferTollRoads(!preferTollRoads) },
                            color = if (preferTollRoads) OfficialCyan.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (preferTollRoads) OfficialCyan else outlineColor.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("pace_guard_chip_toll_only_toggle"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Toll,
                                    contentDescription = null,
                                    tint = if (preferTollRoads) OfficialCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (preferTollRoads) "Toll Only" else "Toll/Exp",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (preferTollRoads) OfficialCyan else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    displayedOptions.forEachIndexed { idx, opt ->
                        val isSelected = idx == selectedRouteIndex
                        val chipBorder = if (isSelected) OfficialCyan else outlineColor.copy(alpha = 0.4f)
                        val chipBg = if (isSelected) OfficialCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        val etaMin = (opt.timings.realisticSafePaceSec / 60.0).roundToInt()
                        Surface(
                            color = chipBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, chipBorder),
                            modifier = Modifier
                                .clickable { onSelectRoute(idx) }
                                .testTag("pace_guard_route_option_$idx"),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = opt.routeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) OfficialCyan else MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (opt.hasTollRoad) {
                                        Surface(
                                            color = OfficialCyan.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Text(
                                                text = "TOLL · ${opt.tollGates.size}",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = OfficialCyan,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    if (opt.expresswayCoveragePct >= 20) {
                                        Surface(
                                            color = TelemetryEmerald.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Text(
                                                text = "Exp ${opt.expresswayCoveragePct}%",
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TelemetryEmerald,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", opt.roadDistanceKm)} km · ${formatMinLabel(etaMin)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = buildString {
                                        if (opt.tollSavingsMinutes > 0) append("${opt.tollSavingsMinutes}m faster · ")
                                        if (opt.viaSummary.isNotBlank()) append(opt.viaSummary.take(20)).append(" · ")
                                        append("OSM ${opt.postedCoveragePct}% · Nat'l ${opt.nationalRuleCoveragePct}%")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    color = if (opt.tollSavingsMinutes > 0 && isSelected) TelemetryEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (!tollPreferenceNotice.isNullOrBlank()) {
                Surface(
                    color = AmberWarning.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("pace_guard_toll_notice"),
                ) {
                    Text(
                        text = tollPreferenceNotice,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = AmberWarning,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Always-Visible Live Toll Gate Ribbon
            if (effectiveTollGates.isNotEmpty()) {
                val nextGate = liveNavProgress?.nextTollGate ?: effectiveTollGates.firstOrNull()
                val nextBumpStat = nextGate?.let { tollSectionBumpStats[it.id] }
                val totalBumps = tollSectionBumpStats.values.sumOf { it.first }
                val totalBillRs = tollSectionBumpStats.values.sumOf { it.second }
                Surface(
                    onClick = { if (nextGate != null) onSelectTollGate(nextGate) },
                    color = OfficialCyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("pace_guard_live_toll_ribbon"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Toll, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                        Text(
                            text = buildString {
                                append("Passed $passedTollCount/${effectiveTollGates.size}")
                                if (nextGate != null) {
                                    append(" · Next: ${nextGate.name.take(22)}")
                                    val dist = liveNavProgress?.distanceToNextTollKm ?: nextGate.distanceFromStartKm
                                    append(" · ${formatTurnDist(dist)}")
                                    liveNavProgress?.nextTollEtaMin?.let { append(" (~${it}m)") }
                                    val authPhone = nextGate.authorityPhone.takeIf { it.isNotBlank() }
                                    val authShort = shortAuthorityName(nextGate.authorityName)
                                    if (authShort.isNotBlank()) {
                                        append(" · $authShort")
                                        if (authPhone != null) append(" $authPhone")
                                    }
                                }
                                if (nextBumpStat != null && nextBumpStat.first > 0) {
                                    append(" · ${nextBumpStat.first} bumps ₹${nextBumpStat.second}")
                                } else if (totalBumps > 0) {
                                    append(" · $totalBumps bumps ₹$totalBillRs")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Interactive Zoom / Pan / Fit / Follow Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.weight(1f) else Modifier.height(240.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .clipToBounds()
                    .background(bgCard)
                    .border(1.dp, outlineColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            val nextZoom = (latestZoom * zoomChange).coerceIn(1f, 6f)
                            zoom = nextZoom
                            if (panChange != Offset.Zero) {
                                followVehicle = false
                                pan = if (nextZoom <= 1.01f) Offset.Zero else latestPan + panChange
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            val sz = latestSize
                            if (sz.width <= 0 || sz.height <= 0) return@detectTapGestures
                            val vp = buildAspectSafeViewport(
                                points = latestAllPoints,
                                size = sz,
                                paddingPx = 28.dp.toPx(),
                                zoom = latestZoom,
                                pan = latestPan,
                                followLatLon = latestFollowTarget,
                            )
                            // Hit-test priority -2 toll gates (T1, T2...) FIRST!
                            var hitGate: RouteTollGateDetail? = null
                            var bestGatePx = 28.dp.toPx()
                            for (gate in latestTollGates) {
                                val p = vp.toScreen(gate.lat, gate.lon)
                                val d = hypot((p.x - tap.x).toDouble(), (p.y - tap.y).toDouble()).toFloat()
                                if (d < bestGatePx) {
                                    bestGatePx = d
                                    hitGate = gate
                                }
                            }
                            if (hitGate != null) {
                                latestOnSelectLimiter(null)
                                latestOnSelectTollGate(
                                    if (hitGate.id == latestSelectedTollGate?.id) null else hitGate,
                                )
                                return@detectTapGestures
                            }
                            var hit: RoadLimiterItem? = null
                            var bestPx = 26.dp.toPx()
                            for (lim in latestLimiters.take(60)) {
                                if (latestTollGates.isNotEmpty() && lim.type == RoadLimiterType.TOLL_BOOTH) continue
                                val p = vp.toScreen(lim.lat, lim.lon)
                                val d = hypot((p.x - tap.x).toDouble(), (p.y - tap.y).toDouble()).toFloat()
                                if (d < bestPx) {
                                    bestPx = d
                                    hit = lim
                                }
                            }
                            if (hit != null) latestOnSelectTollGate(null)
                            latestOnSelectLimiter(
                                if (hit != null && hit.id == latestSelectedLimiter?.id) null else hit,
                            )
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    val vp = buildAspectSafeViewport(
                        points = allGeoPoints,
                        size = sz,
                        paddingPx = 28.dp.toPx(),
                        zoom = zoom,
                        pan = pan,
                        followLatLon = followTarget,
                    )

                    // 1. Subtle coordinate grid
                    for (i in 1..4) {
                        val frac = i / 5f
                        drawLine(outlineColor.copy(alpha = 0.16f), Offset(0f, size.height * frac), Offset(size.width, size.height * frac), 1.dp.toPx())
                        drawLine(outlineColor.copy(alpha = 0.16f), Offset(size.width * frac, 0f), Offset(size.width * frac, size.height), 1.dp.toPx())
                    }

                    // 2. Unselected alternative route polylines (muted dashed)
                    val altDash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                    routeOptions.forEachIndexed { idx, opt ->
                        if (idx == selectedRouteIndex || opt.routePoints.size < 2) return@forEachIndexed
                        val path = Path()
                        opt.routePoints.forEachIndexed { pIdx, pt ->
                            val o = vp.toScreen(pt.lat, pt.lon)
                            if (pIdx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = path,
                            color = AltRouteSlate.copy(alpha = 0.65f),
                            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = altDash),
                        )
                    }

                    // 3. Active route colored by speed limit + road surface
                    val pA = vp.toScreen(corridor.gateA.lat, corridor.gateA.lon)
                    val pB = vp.toScreen(corridor.gateB.lat, corridor.gateB.lon)
                    val unpavedDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    if (coloredSegs.isNotEmpty()) {
                        // Crisp dark casing behind colored segments for contrast
                        val casing = Path()
                        routePts.forEachIndexed { idx, pt ->
                            val o = vp.toScreen(pt.lat, pt.lon)
                            if (idx == 0) casing.moveTo(o.x, o.y) else casing.lineTo(o.x, o.y)
                        }
                        if (routePts.size >= 2) {
                            drawPath(
                                path = casing,
                                color = Color.Black.copy(alpha = 0.45f),
                                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        coloredSegs.forEach { seg ->
                            val s = vp.toScreen(seg.startLat, seg.startLon)
                            val e = vp.toScreen(seg.endLat, seg.endLon)
                            drawLine(
                                color = if (seg.isUnpaved) UnpavedOrange else speedLimitBandColor(seg.speedLimitKmh),
                                start = s,
                                end = e,
                                strokeWidth = 4.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = if (seg.isUnpaved) unpavedDash else null,
                            )
                        }
                    } else if (routePts.size >= 2) {
                        val routePath = Path()
                        routePts.forEachIndexed { idx, pt ->
                            val o = vp.toScreen(pt.lat, pt.lon)
                            if (idx == 0) routePath.moveTo(o.x, o.y) else routePath.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = routePath,
                            color = OfficialCyan.copy(alpha = 0.9f),
                            style = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    } else {
                        drawLine(OfficialCyan.copy(alpha = 0.55f), pA, pB, 3.dp.toPx(), StrokeCap.Round, pathEffect = altDash)
                    }

                    // 4. Speed-colored driven breadcrumb trail
                    if (session.trailPoints.size >= 2) {
                        for (i in 0 until session.trailPoints.lastIndex) {
                            val a = session.trailPoints[i]
                            val b = session.trailPoints[i + 1]
                            val lim = b.limitKmh ?: a.limitKmh ?: corridor.speedLimitKmh
                            val trailColor = when {
                                b.speedKmh > lim + 10.0 -> CrimsonRedline
                                b.speedKmh > lim + 2.0 -> AmberWarning
                                else -> TelemetryEmerald
                            }
                            drawLine(
                                color = trailColor,
                                start = vp.toScreen(a.lat, a.lon),
                                end = vp.toScreen(b.lat, b.lon),
                                strokeWidth = 4.5.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }

                    // 5. Labeled Limiter Badges (skip generic TOLL_BOOTH when dedicated T1..Tn badges render)
                    val sortedLimiters = limiters.take(60)
                        .filter { !(effectiveTollGates.isNotEmpty() && it.type == RoadLimiterType.TOLL_BOOTH) }
                        .sortedBy { lim ->
                            when {
                                lim.id == selectedLimiter?.id -> -1
                                lim.type == RoadLimiterType.TOLL_BOOTH -> 0
                                lim.type == RoadLimiterType.SPEED_CAMERA -> 1
                                lim.type == RoadLimiterType.DIMENSIONAL_LIMIT -> 2
                                lim.type == RoadLimiterType.SCHOOL_ZONE -> 3
                                lim.type == RoadLimiterType.UNPAVED_SURFACE -> 4
                                lim.type == RoadLimiterType.ROUNDABOUT -> 5
                                else -> 6
                            }
                        }
                    val drawnCenters = mutableListOf<Offset>()
                    val minSepPx = 19.dp.toPx()
                    labelPaint.textSize = 9.5.sp.toPx()
                    sortedLimiters.forEach { lim ->
                        val isSel = lim.id == selectedLimiter?.id
                        val o = vp.toScreen(lim.lat, lim.lon)
                        if (!isSel && (o.x < -12f || o.x > size.width + 12f || o.y < -12f || o.y > size.height + 12f)) return@forEach
                        val tooClose = !isSel && drawnCenters.any { hypot((it.x - o.x).toDouble(), (it.y - o.y).toDouble()) < minSepPx }
                        if (tooClose) return@forEach
                        drawnCenters.add(o)
                        val c = mapLimiterColor(lim.type)
                        val r = if (isSel) 11.dp.toPx() else 8.dp.toPx()
                        if (isSel) {
                            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = r + 3.dp.toPx(), center = o)
                        }
                        drawCircle(color = Color(0xFF101820), radius = r + 1.2.dp.toPx(), center = o)
                        drawCircle(color = c, radius = r, center = o)
                        drawIntoCanvas { canvas ->
                            val fm = labelPaint.fontMetrics
                            val baseline = o.y - (fm.ascent + fm.descent) * 0.5f
                            canvas.nativeCanvas.drawText(lim.type.mapSymbol, o.x, baseline, labelPaint)
                        }
                    }

                    // 5a. Priority -2 Dedicated Toll Gate Pills (T1, T2, T3... NEVER hidden by crowding!)
                    labelPaint.textSize = 9.sp.toPx()
                    effectiveTollGates.forEachIndexed { idx, gate ->
                        val o = vp.toScreen(gate.lat, gate.lon)
                        if (o.x < -20f || o.x > size.width + 20f || o.y < -20f || o.y > size.height + 20f) return@forEachIndexed
                        val isPassed = idx < passedTollCount
                        val isNext = gate.id == nextTollGateId
                        val isSel = gate.id == selectedTollGate?.id
                        val badgeColor = when {
                            isPassed -> TelemetryEmerald
                            isNext -> OfficialCyan
                            else -> Color(0xFF4DD0E1)
                        }
                        val pillW = if (gate.index >= 10) 26.dp.toPx() else 22.dp.toPx()
                        val pillH = 16.dp.toPx()
                        val corner = androidx.compose.ui.geometry.CornerRadius(pillH * 0.5f, pillH * 0.5f)
                        if (isNext) {
                            drawCircle(
                                color = OfficialCyan.copy(alpha = tollPulse),
                                radius = (if (isSel) 18.dp else 15.dp).toPx(),
                                center = o,
                            )
                        }
                        if (isSel) {
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(o.x - pillW * 0.5f - 2.5.dp.toPx(), o.y - pillH * 0.5f - 2.5.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(pillW + 5.dp.toPx(), pillH + 5.dp.toPx()),
                                cornerRadius = corner,
                            )
                        }
                        drawRoundRect(
                            color = Color(0xFF0A141D),
                            topLeft = Offset(o.x - pillW * 0.5f - 1.2.dp.toPx(), o.y - pillH * 0.5f - 1.2.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(pillW + 2.4.dp.toPx(), pillH + 2.4.dp.toPx()),
                            cornerRadius = corner,
                        )
                        drawRoundRect(
                            color = badgeColor,
                            topLeft = Offset(o.x - pillW * 0.5f, o.y - pillH * 0.5f),
                            size = androidx.compose.ui.geometry.Size(pillW, pillH),
                            cornerRadius = corner,
                        )
                        drawIntoCanvas { canvas ->
                            val fm = labelPaint.fontMetrics
                            val baseline = o.y - (fm.ascent + fm.descent) * 0.5f
                            canvas.nativeCanvas.drawText("T${gate.index}", o.x, baseline, labelPaint)
                        }
                    }

                    // 5b. Auto-suggested upcoming toll plaza (visible even with NO destination route!)
                    if (upcomingToll != null) {
                        val uPt = vp.toScreen(upcomingToll.lat, upcomingToll.lon)
                        if (uPt.x in -16f..(size.width + 16f) && uPt.y in -16f..(size.height + 16f)) {
                            drawCircle(OfficialCyan.copy(alpha = 0.28f), 14.dp.toPx(), uPt)
                            drawCircle(Color(0xFF0A141D), 10.dp.toPx(), uPt)
                            drawCircle(OfficialCyan, 8.5.dp.toPx(), uPt)
                            drawIntoCanvas { canvas ->
                                labelPaint.textSize = 9.sp.toPx()
                                val fm = labelPaint.fontMetrics
                                val baseline = uPt.y - (fm.ascent + fm.descent) * 0.5f
                                canvas.nativeCanvas.drawText("T", uPt.x, baseline, labelPaint)
                            }
                        }
                    }

                    // 5c. Recorded Bumps (orange diamond) & Rash Driving Events (crimson diamond)
                    recordedEvents.take(50).forEach { ev ->
                        val eLat = ev.lat ?: return@forEach
                        val eLon = ev.lon ?: return@forEach
                        val o = vp.toScreen(eLat, eLon)
                        if (o.x !in -12f..(size.width + 12f) || o.y !in -12f..(size.height + 12f)) return@forEach
                        val d = if (ev.type.isRash) 5.5.dp.toPx() else 5.dp.toPx()
                        val col = if (ev.type.isRash) CrimsonRedline else UnpavedOrange
                        val diamond = Path().apply {
                            moveTo(o.x, o.y - d)
                            lineTo(o.x + d, o.y)
                            lineTo(o.x, o.y + d)
                            lineTo(o.x - d, o.y)
                            close()
                        }
                        drawPath(diamond, color = col)
                        drawPath(diamond, color = Color.White, style = Stroke(width = 1.dp.toPx()))
                    }

                    // 6. Start (A) and Destination (B) pins
                    pinPaint.textSize = 9.sp.toPx()
                    listOf(Triple(pA, TelemetryEmerald, "A"), Triple(pB, CrimsonRedline, "B")).forEach { (pt, col, txt) ->
                        drawCircle(Color.White, 9.5.dp.toPx(), pt)
                        drawCircle(col, 8.dp.toPx(), pt)
                        drawIntoCanvas { canvas ->
                            val fm = pinPaint.fontMetrics
                            val baseline = pt.y - (fm.ascent + fm.descent) * 0.5f
                            canvas.nativeCanvas.drawText(txt, pt.x, baseline, pinPaint)
                        }
                    }

                    // 7. Directional vehicle arrow rotated by bearing
                    val curLat = session.lastLat
                    val curLon = session.lastLon
                    if (curLat != null && curLon != null) {
                        val cur = vp.toScreen(curLat, curLon)
                        drawCircle(accent.copy(alpha = 0.25f), 16.dp.toPx(), cur)
                        if (liveBearingDeg != null && liveBearingDeg.isFinite()) {
                            val rad = (liveBearingDeg - 90f) * (PI / 180.0)
                            val tipR = 11.dp.toPx()
                            val wingR = 8.dp.toPx()
                            val tip = Offset(cur.x + (cos(rad) * tipR).toFloat(), cur.y + (sin(rad) * tipR).toFloat())
                            val left = Offset(cur.x + (cos(rad + 2.35) * wingR).toFloat(), cur.y + (sin(rad + 2.35) * wingR).toFloat())
                            val notch = Offset(cur.x + (cos(rad + PI) * 3.dp.toPx()).toFloat(), cur.y + (sin(rad + PI) * 3.dp.toPx()).toFloat())
                            val right = Offset(cur.x + (cos(rad - 2.35) * wingR).toFloat(), cur.y + (sin(rad - 2.35) * wingR).toFloat())
                            val arrowPath = Path().apply {
                                moveTo(tip.x, tip.y)
                                lineTo(left.x, left.y)
                                lineTo(notch.x, notch.y)
                                lineTo(right.x, right.y)
                                close()
                            }
                            drawPath(arrowPath, color = accent)
                            drawPath(arrowPath, color = Color.White, style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round))
                        } else {
                            drawCircle(accent, 6.dp.toPx(), cur)
                            drawCircle(Color.White, 2.2.dp.toPx(), cur)
                        }
                    }
                }

                // North Arrow (top-left)
                Surface(
                    color = Color.Black.copy(alpha = 0.52f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                ) {
                    Text(
                        text = "N ↑",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }

                // Zoom / Fit / Follow Controls (top-right)
                Column(
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MapControlButton(Icons.Filled.Add, "Zoom in", onClick = {
                        zoom = (zoom * 1.45f).coerceIn(1f, 6f)
                    }, tag = "pace_guard_map_zoom_in")
                    MapControlButton(Icons.Filled.Remove, "Zoom out", onClick = {
                        val next = (zoom / 1.45f).coerceIn(1f, 6f)
                        zoom = next
                        if (next <= 1.05f) {
                            pan = Offset.Zero
                            followVehicle = false
                        }
                    }, tag = "pace_guard_map_zoom_out")
                    MapControlButton(Icons.Filled.FitScreen, "Fit route", onClick = {
                        zoom = 1f
                        pan = Offset.Zero
                        followVehicle = false
                    }, tag = "pace_guard_map_fit")
                    MapControlButton(
                        icon = Icons.Filled.MyLocation,
                        contentDescription = "Follow vehicle",
                        tint = if (followVehicle) TelemetryEmerald else Color.White,
                        onClick = {
                            followVehicle = !followVehicle
                            if (followVehicle && zoom < 1.8f) zoom = 2.4f
                            if (!followVehicle) pan = Offset.Zero
                        },
                        tag = "pace_guard_map_follow",
                    )
                }

                // Next Upcoming Limiter Pill (bottom-left)
                val nextLim = liveNavProgress?.nextLimiter
                if (nextLim != null && selectedLimiter == null) {
                    val distStr = liveNavProgress.distanceToNextLimiterKm?.let { formatTurnDist(it) }.orEmpty()
                    val limCol = mapLimiterColor(nextLim.type)
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, limCol.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .clickable { onSelectLimiter(nextLim) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(16.dp).clip(CircleShape).background(limCol),
                            ) {
                                Text(nextLim.type.mapSymbol, color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Text(
                                text = "${nextLim.type.shortLabel}${if (distStr.isNotEmpty()) " · $distStr" else ""}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Dynamic Metric Scale Bar (bottom-right)
                if (canvasSize.width > 0 && canvasSize.height > 0) {
                    val padPx = with(LocalDensity.current) { 28.dp.toPx() }
                    val vpScale = buildAspectSafeViewport(
                        points = allGeoPoints,
                        size = canvasSize,
                        paddingPx = padPx,
                        zoom = zoom,
                        pan = pan,
                        followLatLon = followTarget,
                    )
                    val targetKm = vpScale.kmPerPixel() * (canvasSize.width * 0.22)
                    val niceKm = pickNiceScaleKm(targetKm)
                    val barFraction = ((niceKm / vpScale.kmPerPixel()) / canvasSize.width).toFloat().coerceIn(0.08f, 0.34f)
                    Surface(
                        color = Color.Black.copy(alpha = 0.52f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (niceKm < 1.0) "${(niceKm * 1000).roundToInt()} m" else "${niceKm.roundToInt()} km",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Box(
                                modifier = Modifier
                                    .width((barFraction * 180f).dp.coerceIn(28.dp, 76.dp))
                                    .height(2.dp)
                                    .background(Color.White),
                            )
                        }
                    }
                }
            }

            // Selected Toll Gate Detail Callout Strip (Dear Gormint enriched!)
            AnimatedVisibility(visible = selectedTollGate != null) {
                selectedTollGate?.let { gate ->
                    val gateIdx = effectiveTollGates.indexOfFirst { it.id == gate.id }
                    val isPassed = gateIdx in 0 until passedTollCount
                    val isNext = gate.id == nextTollGateId
                    val statusColor = when {
                        isPassed -> TelemetryEmerald
                        isNext -> OfficialCyan
                        else -> Color(0xFF4DD0E1)
                    }
                    val statusLabel = when {
                        isPassed -> "PASSED"
                        isNext -> "NEXT"
                        else -> "AHEAD"
                    }
                    val bumpStat = tollSectionBumpStats[gate.id]
                    val fastagLine = buildString {
                        append("FASTag: ").append(gate.fastagTag?.takeIf { it.isNotBlank() } ?: "Not tagged in OSM")
                        append(" · Fee: ").append(gate.feeTag?.takeIf { it.isNotBlank() } ?: "Not tagged in OSM")
                        gate.lanes?.let { append(" · ${it} lanes") }
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.13f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().testTag("pace_guard_selected_toll_strip"),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(color = statusColor, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "T${gate.index}",
                                        color = Color(0xFF061018),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                                Text(
                                    text = gate.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(color = statusColor.copy(alpha = 0.22f), shape = RoundedCornerShape(5.dp)) {
                                    Text(
                                        text = "$statusLabel · ${gate.source}",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                                IconButton(onClick = { onSelectTollGate(null) }, modifier = Modifier.size(22.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close toll detail", modifier = Modifier.size(14.dp))
                                }
                            }
                            Text(
                                text = buildString {
                                    if (gate.roadName.isNotBlank()) append(gate.roadName).append(" · ")
                                    append("km ${String.format(Locale.US, "%.1f", gate.distanceFromStartKm)}")
                                    gate.operator?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                    append(" · ").append(fastagLine)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = buildString {
                                        val authShort = shortAuthorityName(gate.authorityName)
                                        if (authShort.isNotBlank()) {
                                            append(authShort)
                                            if (gate.authorityPhone.isNotBlank()) append(" ${gate.authorityPhone}")
                                            if (gate.authorityEmail.isNotBlank()) append(" · ${gate.authorityEmail}")
                                            append(" · ")
                                        }
                                        if (bumpStat != null && bumpStat.first > 0) {
                                            append("${bumpStat.first} bumps ₹${bumpStat.second}")
                                        } else {
                                            append("0 bumps logged")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (bumpStat != null && bumpStat.first > 0) AmberWarning else TelemetryEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onMarkTollPassed,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(22.dp).testTag("pace_guard_toll_strip_mark_btn"),
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Mark", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
                                }
                            }
                        }
                    }
                }
            }

            // Selected Limiter Tap Inspection Strip
            AnimatedVisibility(visible = selectedLimiter != null) {
                selectedLimiter?.let { lim ->
                    val c = mapLimiterColor(lim.type)
                    Surface(
                        color = c.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, c.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("pace_guard_selected_limiter_strip"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(22.dp).clip(CircleShape).background(c),
                            ) {
                                Text(lim.type.mapSymbol, color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(lim.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = buildString {
                                        append("km ${String.format(Locale.US, "%.1f", lim.distanceFromStartKm)} from start")
                                        if (lim.estimatedDelaySec > 0) append(" · +${lim.estimatedDelaySec}s delay")
                                        lim.limitValue?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onSelectLimiter(null) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Filled.Close, contentDescription = "Close limiter detail", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Legend + OSM · OSRM Attribution
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpeedDot("≥100", OfficialCyan)
                    SpeedDot("80", TelemetryEmerald)
                    SpeedDot("50–70", AmberWarning)
                    SpeedDot("≤40", CrimsonRedline)
                    Text("T:Toll C:Cam B:Bump S:Sig R:Rbt", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = "OSM · OSRM",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }

            // Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(liveNavProgress?.progressFraction ?: metrics.progressFraction)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent),
                )
            }

            // Maps handoff button
            OutlinedButton(
                onClick = onOpenRouteInMaps,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .testTag("pace_guard_open_maps_route_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Turn-by-Turn in Google Maps", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MapControlButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = Color.Black.copy(alpha = 0.58f),
        shape = CircleShape,
        modifier = Modifier.size(34.dp).testTag(tag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SpeedDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun speedLimitBandColor(limitKmh: Double): Color = when {
    limitKmh >= 100.0 -> OfficialCyan
    limitKmh >= 75.0 -> TelemetryEmerald
    limitKmh >= 45.0 -> AmberWarning
    else -> CrimsonRedline
}

internal fun mapLimiterColor(type: RoadLimiterType): Color = when (type) {
    RoadLimiterType.SPEED_CAMERA -> CrimsonRedline
    RoadLimiterType.TOLL_BOOTH -> OfficialCyan
    RoadLimiterType.SPEED_BUMP, RoadLimiterType.SCHOOL_ZONE, RoadLimiterType.TRAFFIC_SIGNAL -> AmberWarning
    RoadLimiterType.DIMENSIONAL_LIMIT -> CrimsonRedline
    RoadLimiterType.UNPAVED_SURFACE -> UnpavedOrange
    RoadLimiterType.ROUNDABOUT, RoadLimiterType.CROSSING -> OfficialCyan
}

private fun maneuverIcon(step: RouteManeuverStep): ImageVector {
    val t = step.type.lowercase(Locale.US)
    val m = step.modifier?.lowercase(Locale.US).orEmpty()
    return when {
        t == "arrive" -> Icons.Filled.Flag
        t == "depart" -> Icons.Filled.Navigation
        t.contains("roundabout") || t.contains("rotary") -> Icons.Filled.RoundaboutRight
        m.contains("uturn") -> Icons.Filled.UTurnLeft
        t == "fork" && m.contains("left") -> Icons.Filled.ForkLeft
        t == "fork" -> Icons.Filled.ForkRight
        m.contains("left") -> Icons.Filled.TurnLeft
        m.contains("right") -> Icons.Filled.TurnRight
        else -> Icons.Filled.Straight
    }
}

private fun pickNiceScaleKm(rawKm: Double): Double {
    val candidates = listOf(0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0)
    return candidates.firstOrNull { it >= rawKm * 0.75 } ?: 100.0
}

private fun formatTurnDist(km: Double): String {
    val m = (km * 1000.0).roundToInt()
    return if (m >= 1000) "${String.format(Locale.US, "%.1f", km)} km" else "${(m / 10) * 10} m"
}

private fun shortAuthorityName(full: String): String {
    val clean = full.trim()
    if (clean.isEmpty()) return ""
    val paren = Regex("\\(([A-Za-z0-9]{2,10})\\)").find(clean)?.groupValues?.getOrNull(1)
    if (!paren.isNullOrBlank()) return paren
    return clean.substringBefore('(').trim().take(16)
}

private fun formatMinLabel(totalMin: Int): String {
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}h ${m}m" else "${max(1, m)}m"
}
