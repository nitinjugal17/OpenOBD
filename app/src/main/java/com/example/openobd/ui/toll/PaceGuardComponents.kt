package com.example.openobd.ui.toll

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RoundaboutRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.location.GpsTrackerStatus
import com.example.openobd.domain.toll.LiveNavigationProgress
import com.example.openobd.domain.toll.LiveRoadAheadState
import com.example.openobd.domain.toll.PaceDestination
import com.example.openobd.domain.toll.PaceDetailTab
import com.example.openobd.domain.toll.PaceRoadSpeedDefaults
import com.example.openobd.domain.toll.PaceRouteAdvisorState
import com.example.openobd.domain.toll.RoadLimiterItem
import com.example.openobd.domain.toll.RoadLimiterType
import com.example.openobd.domain.toll.RoadRouteAnalysis
import com.example.openobd.domain.toll.RouteManeuverStep
import com.example.openobd.domain.toll.RouteTollGateDetail
import com.example.openobd.domain.toll.SpeedLimitSource
import com.example.openobd.domain.toll.TollCheckSeverity
import com.example.openobd.domain.toll.TollSessionState
import com.example.openobd.domain.toll.TollSystemCheck
import com.example.openobd.domain.toll.TollTimeCheckEngine
import com.example.openobd.domain.toll.TollTimeCheckMetrics
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Single action contract passed into TollTimeCheckScreen to keep MainActivity's
 * OpenObdAppShell minimal (below the JVM 64 KB bytecode limit).
 */
sealed interface PaceGuardAction {
    data object RefreshLiveLocation : PaceGuardAction
    data class DestinationQueryChanged(val query: String) : PaceGuardAction
    data class SelectDestination(val destination: PaceDestination) : PaceGuardAction
    data object ClearDestination : PaceGuardAction
    data object AnalyzeCurrentDestination : PaceGuardAction
    data object ClearRouteAnalysis : PaceGuardAction
    data class SetPresetsSheetVisible(val visible: Boolean) : PaceGuardAction
    data class RemoveRecentDestination(val destination: PaceDestination) : PaceGuardAction
    data class SelectRouteOption(val index: Int) : PaceGuardAction
    data class TogglePreferTollRoads(val enabled: Boolean) : PaceGuardAction
    data class SelectTollGate(val gate: RouteTollGateDetail?) : PaceGuardAction
    data class SelectDetailTab(val tab: PaceDetailTab) : PaceGuardAction
    data class SelectLimiter(val limiter: RoadLimiterItem?) : PaceGuardAction
    data object RerouteFromCurrentGps : PaceGuardAction
    data class SetRecorderEnabled(val enabled: Boolean) : PaceGuardAction
    data object MarkTollPassedNow : PaceGuardAction
    data class SetBumpSensitivity(val sensitivity: com.example.openobd.domain.toll.BumpSensitivity) : PaceGuardAction
    data object RefreshUpcomingTolls : PaceGuardAction
    data class ExportTripData(
        val format: com.example.openobd.domain.toll.TripExportFormat,
        val shareViaSheet: Boolean = false,
    ) : PaceGuardAction
    data object ClearRecordedTripData : PaceGuardAction
    data object DismissRecorderNotices : PaceGuardAction
    data object RefreshDearGormint : PaceGuardAction
    data class AddManualPotholeMark(
        val note: String,
        val severity: com.example.openobd.domain.deargormint.JoltSeverity,
        val photoPath: String?,
    ) : PaceGuardAction
    data object SaveCurrentDearGormintInvoice : PaceGuardAction
    data class DraftDearGormintEmail(val invoice: com.example.openobd.domain.deargormint.DearGormintInvoice?) : PaceGuardAction
    data class DeleteDearGormintInvoice(val reportId: String) : PaceGuardAction
    data class SetDearGormintSharing(val enabled: Boolean) : PaceGuardAction
    data class SetDearGormintApiBaseUrl(val url: String) : PaceGuardAction
    data object SyncDearGormintRemote : PaceGuardAction
    data object UploadCurrentRideToDearGormint : PaceGuardAction
    data class VerifyRemotePothole(val id: String, val stillThere: Boolean) : PaceGuardAction
}

@Composable
internal fun LiveSpeedLimitBanner(
    liveRoad: LiveRoadAheadState,
    liveSpeedKmh: Double,
    speedSourceLabel: String,
    isTripActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val limit = liveRoad.speedLimitKmh
    val isOver = liveRoad.isOverCurrentLimit
    val borderColor = if (isOver) CrimsonRedline else OfficialCyan.copy(alpha = 0.35f)
    val speedColor = if (isOver) CrimsonRedline else TelemetryEmerald

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .testTag("pace_guard_live_limit_banner"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Authentic circular speed-limit road sign + exact provenance badge
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(5.dp, if (limit != null) CrimsonRedline else Color.Gray, CircleShape),
                    ) {
                        Text(
                            text = limit?.roundToInt()?.toString() ?: "--",
                            color = Color.Black,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    val badgeColor = speedSourceColor(liveRoad.limitSource)
                    val badgeText = when {
                        limit == null -> "SCAN"
                        liveRoad.authorityBadge.isNotBlank() -> liveRoad.authorityBadge
                        else -> liveRoad.limitSource.badge
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = badgeText.take(14),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = liveRoad.currentRoadName.ifBlank {
                                if (liveRoad.isLoading) "Scanning current road…" else "Current Road"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (liveRoad.isLoading) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = OfficialCyan,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    val areaLine = listOfNotNull(
                        liveRoad.areaLabel.takeIf { it.isNotBlank() },
                        liveRoad.regionLabel.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (areaLine.isNotBlank()) {
                        Text(
                            text = areaLine,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = OfficialCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val details = buildList {
                        if (liveRoad.highwayClass.isNotBlank()) add(PaceRoadSpeedDefaults.formatHighwayLabel(liveRoad.highwayClass))
                        liveRoad.lanes?.let { add("$it lanes") }
                        liveRoad.surface?.let { add(it.replace('_', ' ').replaceFirstChar { c -> c.uppercase() }) }
                        if (liveRoad.sourceLabel.isNotBlank()) add(liveRoad.sourceLabel)
                    }.joinToString(" · ")
                    Text(
                        text = details.ifBlank { "Move outdoors or enable internet for OSM road tags" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (liveRoad.limitExplanation.isNotBlank() && !isOver) {
                        Text(
                            text = liveRoad.limitExplanation,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isOver) {
                        Text(
                            text = "+${liveRoad.overspeedKmh.roundToInt()} km/h over road limit — ease off smoothly",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CrimsonRedline,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${liveSpeedKmh.roundToInt()}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = speedColor,
                    )
                    Text(
                        text = "km/h · $speedSourceLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (liveRoad.nearbyLimiters.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    liveRoad.nearbyLimiters.forEach { item ->
                        val meters = (item.distanceFromStartKm * 1000.0).roundToInt()
                        val distLabel = if (meters >= 1000) "${String.format(Locale.US, "%.1f", item.distanceFromStartKm)} km" else "${meters}m"
                        val accent = limiterColor(item.type)
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = limiterIcon(item.type),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "${item.type.shortLabel} · $distLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold,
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
internal fun RoutePlannerCard(
    gpsStatus: GpsTrackerStatus,
    advisor: PaceRouteAdvisorState,
    recentDestinations: List<PaceDestination>,
    onAction: (PaceGuardAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val origin = advisor.originInfo
    val fix = gpsStatus.latestFix

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, OfficialCyan.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .testTag("pace_guard_route_planner_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // FROM — Live GPS auto-detected origin
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TelemetryEmerald.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (fix != null) TelemetryEmerald else AmberWarning),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (fix != null) "FROM · LIVE GPS" else "FROM · WAITING FOR GPS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (fix != null) TelemetryEmerald else AmberWarning,
                        )
                        if (advisor.isResolvingOrigin) {
                            CircularProgressIndicator(strokeWidth = 1.5.dp, modifier = Modifier.size(11.dp), color = TelemetryEmerald)
                        }
                    }
                    Text(
                        text = when {
                            origin != null -> origin.displayName
                            fix?.latitude != null && fix.longitude != null ->
                                "GPS ${String.format(Locale.US, "%.4f, %.4f", fix.latitude, fix.longitude)}"
                            else -> "Enable location to auto-detect your starting point"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (origin != null && fix?.latitude != null && fix.longitude != null) {
                        Text(
                            text = "${origin.sourceLabel} · ±${fix.accuracyM.toInt()}m" +
                                (if (gpsStatus.isMockLocation) " · mock" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { onAction(PaceGuardAction.RefreshLiveLocation) },
                    modifier = Modifier.testTag("pace_guard_refresh_location_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh live location",
                        tint = TelemetryEmerald,
                    )
                }
            }

            // TO — Ask user for destination!
            OutlinedTextField(
                value = advisor.destinationQuery,
                onValueChange = { onAction(PaceGuardAction.DestinationQueryChanged(it)) },
                label = { Text("Where are you going?") },
                placeholder = { Text("Search city, landmark, or paste Maps link…") },
                leadingIcon = {
                    if (advisor.isSearchingDestinations) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp), color = OfficialCyan)
                    } else {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan)
                    }
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (advisor.destinationQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onAction(PaceGuardAction.ClearDestination) },
                                modifier = Modifier.testTag("pace_guard_clear_dest_button"),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear destination", modifier = Modifier.size(18.dp))
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val txt = clipboard.getText()?.text.orEmpty().trim()
                                    if (txt.isNotEmpty()) onAction(PaceGuardAction.DestinationQueryChanged(txt))
                                },
                                modifier = Modifier.testTag("pace_guard_paste_dest_button"),
                            ) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = "Paste destination", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pace_guard_destination_input"),
            )

            // Autocomplete Suggestions
            AnimatedVisibility(visible = advisor.suggestions.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                ) {
                    advisor.suggestions.forEachIndexed { idx, dest ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAction(PaceGuardAction.SelectDestination(dest)) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("pace_guard_suggestion_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = CrimsonRedline,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dest.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (dest.subtitle.isNotBlank()) {
                                    Text(
                                        text = dest.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (!dest.category.isNullOrBlank()) {
                                Text(
                                    text = dest.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OfficialCyan,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                        if (idx < advisor.suggestions.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                    }
                }
            }

            // Recent Destinations (quick 1-tap chips when no dropdown is showing)
            if (advisor.suggestions.isEmpty() && recentDestinations.isNotEmpty() && !advisor.isAnalyzingRoute) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    recentDestinations.forEach { recent ->
                        FilterChip(
                            selected = advisor.selectedDestination?.name == recent.name,
                            onClick = { onAction(PaceGuardAction.SelectDestination(recent)) },
                            label = {
                                Text(
                                    recent.name.take(20),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
                                selectedLabelColor = OfficialCyan,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            // Route analysis progress
            AnimatedVisibility(visible = advisor.isAnalyzingRoute) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = advisor.analyzeProgressLabel.ifBlank { "Analyzing route, speed limits & hazards…" },
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialCyan,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LinearProgressIndicator(
                        color = OfficialCyan,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Toll / Expressway Only routing toggle (always keeps fastest route first)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = advisor.preferTollRoads,
                    onClick = { onAction(PaceGuardAction.TogglePreferTollRoads(!advisor.preferTollRoads)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Toll,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            text = if (advisor.preferTollRoads) "Toll / Exp Only: ON" else "Toll / Expressway Only",
                            maxLines = 1,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                        selectedLabelColor = OfficialCyan,
                        selectedLeadingIconColor = OfficialCyan,
                    ),
                    modifier = Modifier.testTag("pace_guard_planner_toll_only_chip"),
                )
                Text(
                    text = "Fastest always first",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Route error
            if (!advisor.routeError.isNullOrBlank()) {
                Text(
                    text = advisor.routeError,
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonRedline,
                )
            }

            // Analyze CTA
            val canAnalyze = advisor.selectedDestination != null || advisor.suggestions.isNotEmpty() ||
                advisor.destinationQuery.trim().length >= 3
            Button(
                onClick = { onAction(PaceGuardAction.AnalyzeCurrentDestination) },
                enabled = canAnalyze && !advisor.isAnalyzingRoute,
                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("pace_guard_analyze_route_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (advisor.routeAnalysis != null) "Re-Analyze Route & Limits" else "Analyze Road, Limits & Timing",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
internal fun TimingAdvisorCard(
    analysis: RoadRouteAnalysis,
    onOpenInMaps: () -> Unit,
    onReanalyze: () -> Unit,
    onSaveAsPreset: (() -> Unit)? = null,
    detailTab: PaceDetailTab = PaceDetailTab.SUMMARY,
    liveNavProgress: LiveNavigationProgress? = null,
    isTripActive: Boolean = false,
    tollSectionBumpStats: Map<String, Pair<Int, Int>> = emptyMap(),
    onSelectTollGate: (RouteTollGateDetail?) -> Unit = {},
    onSelectDetailTab: (PaceDetailTab) -> Unit = {},
    onSelectLimiter: (RoadLimiterItem?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val showLiveEta = isTripActive && liveNavProgress != null && !liveNavProgress.isOffRoute &&
        liveNavProgress.alongRouteKm > 0.2 && liveNavProgress.livePaceEtaSec != null
    val displayedEtaSec = if (showLiveEta) {
        liveNavProgress.livePaceEtaSec
    } else {
        analysis.timings.realisticSafePaceSec
    }
    val effectiveNatlPct = remember(analysis) {
        val sum = analysis.postedCoveragePct + analysis.osmZoneCoveragePct + analysis.nationalRuleCoveragePct + analysis.osrmGraphCoveragePct
        if (sum == 0) 100 else analysis.nationalRuleCoveragePct
    }
    val effectiveEtaEpochMs = if (showLiveEta) {
        System.currentTimeMillis() + displayedEtaSec * 1000L
    } else {
        analysis.timings.etaWallClockEpochMs
    }
    val etaClock = remember(effectiveEtaEpochMs) { timeFmt.format(Date(effectiveEtaEpochMs)) }
    val counts = remember(analysis.limiters) { analysis.limiters.groupingBy { it.type }.eachCount() }
    val hasOverpassOverlay = "OSM Overpass" in analysis.dataSources
    val sourceAccent = when {
        analysis.isOfflineFallback -> AmberWarning
        !hasOverpassOverlay -> AmberWarning
        else -> TelemetryEmerald
    }
    val statusBadgeText = when {
        analysis.isOfflineFallback -> "OFFLINE EST"
        !hasOverpassOverlay -> "NAT'L RULE"
        else -> "OSM LIVE"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, sourceAccent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .testTag("pace_guard_timing_advisor_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header + Source Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${analysis.originName} → ${analysis.destination.name}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(analysis.routeLabel)
                            append(" · ${String.format(Locale.US, "%.1f", analysis.roadDistanceKm)} km")
                            append(" · Avg ${analysis.effectiveAvgSpeedLimitKmh.roundToInt()} km/h")
                            append(" · ${analysis.postedCoveragePct}% OSM / ${effectiveNatlPct}% Nat'l")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    color = sourceAccent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = statusBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = sourceAccent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }

            // 5 Compact Tab Chips (Summary / Tolls / Turns / Limiters / Sources)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                PaceDetailTab.entries.forEach { tab ->
                    val selected = tab == detailTab
                    val countSuffix = when (tab) {
                        PaceDetailTab.TOLLS -> if (analysis.tollGates.isNotEmpty()) " (${analysis.tollGates.size})" else ""
                        PaceDetailTab.TURNS -> if (analysis.maneuvers.isNotEmpty()) " (${analysis.maneuvers.size})" else ""
                        PaceDetailTab.LIMITERS -> if (analysis.limiters.isNotEmpty()) " (${analysis.limiters.size})" else ""
                        else -> ""
                    }
                    Surface(
                        onClick = { onSelectDetailTab(tab) },
                        color = if (selected) OfficialCyan.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) OfficialCyan else Color.Transparent,
                        ),
                        modifier = Modifier.testTag("pace_guard_detail_tab_${tab.name.lowercase(Locale.US)}"),
                    ) {
                        Text(
                            text = "${tab.label}$countSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (selected) OfficialCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            when (detailTab) {
                PaceDetailTab.SUMMARY -> {
                    if (!analysis.noticeText.isNullOrBlank()) {
                        Text(
                            text = analysis.noticeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = AmberWarning,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // 4-Column Timing Strip: Legal Min | OSRM | Safe Pace ETA | Arrive By
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TimingTile(
                            label = "Legal Min",
                            value = formatCompactDuration(analysis.timings.legalMinimumSec),
                            sub = "at limit",
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TimingTile(
                            label = "OSRM Est",
                            value = formatCompactDuration(analysis.timings.osrmBaselineSec),
                            sub = "graph base",
                            accent = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TimingTile(
                            label = if (showLiveEta) "Live ETA" else "Safe Pace",
                            value = formatCompactDuration(displayedEtaSec),
                            sub = "${analysis.timings.suggestedCruiseKmh.roundToInt()} km/h",
                            accent = TelemetryEmerald,
                            highlighted = true,
                            modifier = Modifier.weight(1.15f),
                        )
                        TimingTile(
                            label = "Arrive By",
                            value = etaClock,
                            sub = if (analysis.timings.recommendedRestStops > 0) "+${analysis.timings.restBreakMinutes}m rest" else "nonstop",
                            accent = OfficialCyan,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Surface(
                        color = OfficialCyan.copy(alpha = 0.09f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Filled.Schedule, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                            Text(
                                text = analysis.timings.suggestedDepartureNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (analysis.limiters.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            RoadLimiterType.entries.forEach { type ->
                                val c = counts[type] ?: 0
                                if (c > 0) {
                                    val ac = limiterColor(type)
                                    Surface(color = ac.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Icon(limiterIcon(type), contentDescription = null, tint = ac, modifier = Modifier.size(12.dp))
                                            Text(
                                                text = "$c ${type.shortLabel}${if (c > 1) "s" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ac,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PaceDetailTab.TOLLS -> {
                    val gates = analysis.tollGates
                    val passedCount = liveNavProgress?.passedTollCount ?: 0
                    val nextGateId = liveNavProgress?.nextTollGate?.id
                    if (gates.isEmpty()) {
                        Text(
                            text = "No toll plazas flagged on this route via OSM, OSRM, or catalog.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 122.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            gates.forEachIndexed { idx, gate ->
                                val isPassed = idx < passedCount
                                val isNext = gate.id == nextGateId
                                val badgeCol = when {
                                    isPassed -> TelemetryEmerald
                                    isNext -> OfficialCyan
                                    else -> Color(0xFF4DD0E1)
                                }
                                val statusTxt = when {
                                    isPassed -> "PASSED"
                                    isNext -> "NEXT"
                                    else -> "AHEAD"
                                }
                                val bumpStat = tollSectionBumpStats[gate.id]
                                Surface(
                                    onClick = { onSelectTollGate(gate) },
                                    color = badgeCol.copy(alpha = if (isNext) 0.14f else 0.08f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, badgeCol.copy(alpha = if (isNext) 0.6f else 0.3f)),
                                    modifier = Modifier.fillMaxWidth().testTag("pace_guard_toll_tab_item_$idx"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Surface(color = badgeCol, shape = RoundedCornerShape(5.dp)) {
                                                Text(
                                                    text = "T${gate.index}",
                                                    color = Color(0xFF061018),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                            Text(
                                                text = gate.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = "$statusTxt · km ${String.format(Locale.US, "%.1f", gate.distanceFromStartKm)}" +
                                                    if (isNext && liveNavProgress.nextTollEtaMin != null) " (~${liveNavProgress.nextTollEtaMin}m)" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeCol,
                                            )
                                        }
                                        val authLine = buildString {
                                            if (gate.authorityName.isNotBlank()) append(gate.authorityName)
                                            if (gate.authorityPhone.isNotBlank()) append(" · ${gate.authorityPhone}")
                                            if (gate.authorityEmail.isNotBlank()) append(" · ${gate.authorityEmail}")
                                        }
                                        if (authLine.isNotBlank()) {
                                            Text(
                                                text = authLine,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                color = TelemetryEmerald,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = buildString {
                                                append("Source: ${gate.source}")
                                                append(" · FASTag: ").append(gate.fastagTag?.takeIf { it.isNotBlank() } ?: "Not tagged")
                                                append(" · Fee: ").append(gate.feeTag?.takeIf { it.isNotBlank() } ?: "Not tagged")
                                                if (bumpStat != null && bumpStat.first > 0) {
                                                    append(" · ${bumpStat.first} bumps ₹${bumpStat.second}")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                PaceDetailTab.TURNS -> {
                    if (analysis.maneuvers.isEmpty()) {
                        Text(
                            text = "No turn-by-turn steps available for this route.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 152.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            analysis.maneuvers.forEachIndexed { idx, step ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Surface(
                                            color = OfficialCyan.copy(alpha = 0.16f),
                                            shape = CircleShape,
                                            modifier = Modifier.size(20.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = OfficialCyan,
                                                )
                                            }
                                        }
                                        Text(
                                            text = step.instruction,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = "km ${String.format(Locale.US, "%.1f", step.distanceFromStartKm)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                PaceDetailTab.LIMITERS -> {
                    if (analysis.limiters.isEmpty()) {
                        Text(
                            text = if (!hasOverpassOverlay && !analysis.isOfflineFallback) {
                                "Overpass scan busy — showing OSRM route. Tap Refresh shortly to scan bumps, signals & cameras."
                            } else {
                                analysis.timings.limiterSummaryLine
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 152.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            analysis.limiters.forEach { item ->
                                val ac = limiterColor(item.type)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectLimiter(item) }
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.size(18.dp).clip(CircleShape).background(ac),
                                        ) {
                                            Text(item.type.mapSymbol, color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = "km ${String.format(Locale.US, "%.1f", item.distanceFromStartKm)}" +
                                            if (item.estimatedDelaySec > 0) " · +${item.estimatedDelaySec}s" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                PaceDetailTab.SOURCES -> {
                    // Stacked provenance coverage bar
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val pPosted = analysis.postedCoveragePct.coerceAtLeast(0)
                        val pZone = analysis.osmZoneCoveragePct.coerceAtLeast(0)
                        val pNatl = effectiveNatlPct.coerceAtLeast(0)
                        val pOsrm = analysis.osrmGraphCoveragePct.coerceAtLeast(0)
                        val totalP = (pPosted + pZone + pNatl + pOsrm).coerceAtLeast(1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (pPosted > 0) Box(Modifier.weight(pPosted.toFloat() / totalP).height(10.dp).background(TelemetryEmerald))
                            if (pZone > 0) Box(Modifier.weight(pZone.toFloat() / totalP).height(10.dp).background(Color(0xFF4CAF50)))
                            if (pNatl > 0) Box(Modifier.weight(pNatl.toFloat() / totalP).height(10.dp).background(OfficialCyan))
                            if (pOsrm > 0) Box(Modifier.weight(pOsrm.toFloat() / totalP).height(10.dp).background(AmberWarning))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PaceLegendDot("OSM Posted $pPosted%", TelemetryEmerald)
                            if (pZone > 0) PaceLegendDot("OSM Zone $pZone%", Color(0xFF4CAF50))
                            PaceLegendDot("Nat'l Rule $pNatl%", OfficialCyan)
                            if (pOsrm > 0) PaceLegendDot("OSRM Est $pOsrm%", AmberWarning)
                        }
                    }
                    // Road-by-Road authority table
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 128.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        analysis.segments.take(18).forEach { seg ->
                            val sc = speedSourceColor(seg.limitSource)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${seg.roadName} · ${String.format(Locale.US, "%.1f", seg.distanceKm)} km",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = seg.basisExplanation.ifBlank {
                                            "${PaceRoadSpeedDefaults.formatHighwayLabel(seg.highwayClass)}${seg.lanes?.let { " · ${it}L" } ?: ""}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Surface(color = sc.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "${seg.speedLimitKmh.roundToInt()} · ${seg.authorityBadge}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = sc,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Compact Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenInMaps,
                    modifier = Modifier.weight(1.1f).heightIn(min = 38.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Maps", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                if (onSaveAsPreset != null) {
                    OutlinedButton(
                        onClick = onSaveAsPreset,
                        modifier = Modifier.weight(1f).heightIn(min = 38.dp).testTag("pace_guard_save_preset_button"),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onReanalyze,
                    modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
        }
    }
}

private fun speedSourceColor(source: SpeedLimitSource): Color = when (source) {
    SpeedLimitSource.POSTED_OSM -> TelemetryEmerald
    SpeedLimitSource.OSM_ZONE -> Color(0xFF4CAF50)
    SpeedLimitSource.NATIONAL_STD -> OfficialCyan
    SpeedLimitSource.OSRM_GRAPH, SpeedLimitSource.REGIONAL_ESTIMATE -> AmberWarning
    SpeedLimitSource.MANUAL_OVERRIDE -> OfficialCyan
}

@Composable
private fun TimingTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .border(
                width = if (highlighted) 1.dp else 0.dp,
                color = if (highlighted) accent.copy(alpha = 0.45f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = accent,
            maxLines = 1,
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
internal fun AnalyzedRouteMapCard(
    session: TollSessionState,
    metrics: TollTimeCheckMetrics,
    analysis: RoadRouteAnalysis?,
    accent: Color,
    onOpenRouteInMaps: () -> Unit,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val corridor = session.activeCorridor
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val bgCard = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val routePts = analysis?.routePoints.orEmpty()
    val limiters = analysis?.limiters.orEmpty()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxSize() else Modifier)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (routePts.size > 2) "Live Route & Limiters Map" else "Corridor GPS Diagram",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (routePts.size > 2) "OSRM road path with speed bumps, signals, tolls & cameras"
                        else "Offline GPS plot · Search a destination above for live road path",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${(metrics.progressFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.weight(1f) else Modifier.height(190.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(bgCard)
                    .border(1.dp, outlineColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                    val pts = buildList {
                        add(corridor.gateA.lat to corridor.gateA.lon)
                        add(corridor.gateB.lat to corridor.gateB.lon)
                        routePts.forEach { add(it.lat to it.lon) }
                        session.trailPoints.forEach { add(it.lat to it.lon) }
                        if (session.lastLat != null && session.lastLon != null) {
                            add(session.lastLat to session.lastLon)
                        }
                    }
                    val minLat = pts.minOf { it.first }
                    val maxLat = pts.maxOf { it.first }
                    val minLon = pts.minOf { it.second }
                    val maxLon = pts.maxOf { it.second }
                    val latSpan = max(maxLat - minLat, 0.015)
                    val lonSpan = max(maxLon - minLon, 0.015)
                    val effMinLat = minLat - latSpan * 0.14
                    val effMaxLat = maxLat + latSpan * 0.14
                    val effMinLon = minLon - lonSpan * 0.14
                    val effMaxLon = maxLon + lonSpan * 0.14

                    fun toOffset(lat: Double, lon: Double): Offset {
                        val x = ((lon - effMinLon) / (effMaxLon - effMinLon)).toFloat() * size.width
                        val y = (1f - ((lat - effMinLat) / (effMaxLat - effMinLat)).toFloat()) * size.height
                        return Offset(x, y)
                    }

                    // Subtle grid
                    for (i in 1..3) {
                        val frac = i / 4f
                        drawLine(outlineColor.copy(alpha = 0.22f), Offset(0f, size.height * frac), Offset(size.width, size.height * frac), 1.dp.toPx())
                        drawLine(outlineColor.copy(alpha = 0.22f), Offset(size.width * frac, 0f), Offset(size.width * frac, size.height), 1.dp.toPx())
                    }

                    val pA = toOffset(corridor.gateA.lat, corridor.gateA.lon)
                    val pB = toOffset(corridor.gateB.lat, corridor.gateB.lon)

                    // Real road polyline (or straight dashed-style fallback)
                    if (routePts.size >= 2) {
                        val routePath = Path()
                        routePts.forEachIndexed { idx, pt ->
                            val o = toOffset(pt.lat, pt.lon)
                            if (idx == 0) routePath.moveTo(o.x, o.y) else routePath.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = routePath,
                            color = OfficialCyan.copy(alpha = 0.85f),
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    } else {
                        drawLine(OfficialCyan.copy(alpha = 0.5f), pA, pB, 3.dp.toPx(), StrokeCap.Round)
                    }

                    // Limiter markers along road
                    limiters.take(40).forEach { lim ->
                        val o = toOffset(lim.lat, lim.lon)
                        val c = limiterColor(lim.type)
                        drawCircle(color = c.copy(alpha = 0.9f), radius = 4.dp.toPx(), center = o)
                    }

                    // Driven breadcrumb trail
                    if (session.trailPoints.size >= 2) {
                        val trailPath = Path()
                        session.trailPoints.forEachIndexed { idx, pt ->
                            val o = toOffset(pt.lat, pt.lon)
                            if (idx == 0) trailPath.moveTo(o.x, o.y) else trailPath.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = trailPath,
                            color = TelemetryEmerald,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }

                    // Origin & Destination markers
                    drawCircle(TelemetryEmerald, 7.dp.toPx(), pA)
                    drawCircle(Color.White, 2.5.dp.toPx(), pA)
                    drawCircle(CrimsonRedline, 7.dp.toPx(), pB)
                    drawCircle(Color.White, 2.5.dp.toPx(), pB)

                    val curLat = session.lastLat
                    val curLon = session.lastLon
                    if (curLat != null && curLon != null) {
                        val cur = toOffset(curLat, curLon)
                        drawCircle(accent.copy(alpha = 0.30f), 12.dp.toPx(), cur)
                        drawCircle(accent, 5.5.dp.toPx(), cur)
                        drawCircle(Color.White, 2.dp.toPx(), cur)
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PaceLegendDot("Start", TelemetryEmerald)
                    PaceLegendDot("Dest", CrimsonRedline)
                    if (limiters.any { it.type == RoadLimiterType.SPEED_BUMP || it.type == RoadLimiterType.TRAFFIC_SIGNAL }) {
                        PaceLegendDot("Bump/Sig", AmberWarning)
                    }
                    if (limiters.any { it.type == RoadLimiterType.TOLL_BOOTH }) {
                        PaceLegendDot("Toll", OfficialCyan)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(metrics.progressFraction)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent),
                )
            }

            OutlinedButton(
                onClick = onOpenRouteInMaps,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("pace_guard_open_maps_route_button"),
            ) {
                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Turn-by-Turn in Google Maps", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PaceLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun CollapsibleSystemChecksCard(checks: List<TollSystemCheck>) {
    var expanded by remember { mutableStateOf(false) }
    val warnCount = checks.count { it.severity == TollCheckSeverity.WARN || it.severity == TollCheckSeverity.FAIL }
    val summaryColor = if (warnCount > 0) AmberWarning else TelemetryEmerald

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (warnCount > 0) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = summaryColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (warnCount > 0) "Accuracy Checks ($warnCount warning${if (warnCount > 1) "s" else ""})"
                        else "Accuracy Checks (${checks.size}/${checks.size} OK)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Expand checks",
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    checks.forEachIndexed { idx, check ->
                        val (icon, color) = when (check.severity) {
                            TollCheckSeverity.PASS -> Icons.Filled.CheckCircle to TelemetryEmerald
                            TollCheckSeverity.INFO -> Icons.Filled.Info to OfficialCyan
                            TollCheckSeverity.WARN -> Icons.Filled.Warning to AmberWarning
                            TollCheckSeverity.FAIL -> Icons.Filled.ErrorOutline to CrimsonRedline
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Icon(icon, contentDescription = check.severity.name, tint = color, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(check.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color)
                                Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (idx < checks.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                    }
                }
            }
        }
    }
}

private fun limiterIcon(type: RoadLimiterType): ImageVector = when (type) {
    RoadLimiterType.SPEED_BUMP -> Icons.Filled.Warning
    RoadLimiterType.TRAFFIC_SIGNAL -> Icons.Filled.Traffic
    RoadLimiterType.TOLL_BOOTH -> Icons.Filled.Toll
    RoadLimiterType.ROUNDABOUT -> Icons.Filled.RoundaboutRight
    RoadLimiterType.CROSSING -> Icons.AutoMirrored.Filled.DirectionsWalk
    RoadLimiterType.SPEED_CAMERA -> Icons.Filled.CameraAlt
    RoadLimiterType.SCHOOL_ZONE -> Icons.Filled.School
    RoadLimiterType.UNPAVED_SURFACE -> Icons.Filled.Terrain
    RoadLimiterType.DIMENSIONAL_LIMIT -> Icons.Filled.Height
}

private fun limiterColor(type: RoadLimiterType): Color = when (type) {
    RoadLimiterType.SPEED_CAMERA -> CrimsonRedline
    RoadLimiterType.TOLL_BOOTH -> OfficialCyan
    RoadLimiterType.SPEED_BUMP, RoadLimiterType.SCHOOL_ZONE, RoadLimiterType.TRAFFIC_SIGNAL -> AmberWarning
    RoadLimiterType.DIMENSIONAL_LIMIT -> CrimsonRedline
    RoadLimiterType.ROUNDABOUT, RoadLimiterType.CROSSING, RoadLimiterType.UNPAVED_SURFACE -> OfficialCyan
}

@Composable
internal fun ActiveRouteStrip(
    title: String,
    subtitle: String,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    preferTollRoads: Boolean = false,
    onTogglePreferToll: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        color = TelemetryEmerald.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth().testTag("pace_guard_active_route_strip"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Filled.MyLocation, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(
                onClick = { onTogglePreferToll(!preferTollRoads) },
                color = if (preferTollRoads) OfficialCyan.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (preferTollRoads) OfficialCyan else Color.Transparent,
                ),
                modifier = Modifier.testTag("pace_guard_active_strip_toll_toggle"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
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
                        text = "Toll",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (preferTollRoads) OfficialCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("Edit", color = OfficialCyan, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh route", tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun AccuracyChecksDialog(
    checks: List<TollSystemCheck>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Live Accuracy & Safety Checks") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                checks.forEachIndexed { idx, check ->
                    val (icon, color) = when (check.severity) {
                        TollCheckSeverity.PASS -> Icons.Filled.CheckCircle to TelemetryEmerald
                        TollCheckSeverity.INFO -> Icons.Filled.Info to OfficialCyan
                        TollCheckSeverity.WARN -> Icons.Filled.Warning to AmberWarning
                        TollCheckSeverity.FAIL -> Icons.Filled.ErrorOutline to CrimsonRedline
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Icon(icon, contentDescription = check.severity.name, tint = color, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(check.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color)
                            Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (idx < checks.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private fun formatCompactDuration(totalSec: Long): String {
    val safe = totalSec.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return when {
        h > 0L -> "${h}h ${m}m"
        m > 0L -> "${m}m ${if (s > 0L && m < 10L) "${s}s" else ""}".trim()
        else -> "${s}s"
    }
}
