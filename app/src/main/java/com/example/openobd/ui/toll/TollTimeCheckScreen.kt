package com.example.openobd.ui.toll

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.location.GpsTrackerStatus
import com.example.openobd.domain.toll.TollCheckSeverity
import com.example.openobd.domain.toll.TollCorridor
import com.example.openobd.domain.toll.TollCorridorCatalog
import com.example.openobd.domain.toll.TollGatePoint
import com.example.openobd.domain.toll.TollGeoUtils
import com.example.openobd.domain.toll.TollSessionState
import com.example.openobd.domain.toll.TollSystemCheck
import com.example.openobd.domain.toll.TollTimeCheckEngine
import com.example.openobd.domain.toll.TollTimeCheckMetrics
import com.example.openobd.domain.toll.TollTripSummary
import com.example.openobd.domain.toll.TollWaitStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun TollTimeCheckScreen(
    session: TollSessionState,
    customCorridors: List<TollCorridor>,
    metrics: TollTimeCheckMetrics?,
    gpsStatus: GpsTrackerStatus,
    noticeMessage: String?,
    onDismissNotice: () -> Unit,
    onDismissTripSummary: () -> Unit,
    onPermissionUpdated: () -> Unit,
    onStartAtGateA: () -> Unit,
    onStopTrip: () -> Unit,
    onSelectCorridor: (TollCorridor) -> Unit,
    onReverseCorridor: () -> Unit,
    onSaveCustomCorridor: (TollCorridor) -> String?,
    onDeleteCustomCorridor: (String) -> Unit,
    onUpdateSafetyBuffer: (Int) -> Unit,
    onSetAutoCrossGateA: (Boolean) -> Unit,
    onUpdateCorridorOverrides: (Double, Double) -> String?,
    onResolveGateLabel: (Double, Double, (String?) -> Unit) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val effectiveMetrics = metrics ?: remember(session, gpsStatus) {
        TollTimeCheckEngine.computeMetrics(
            session = session,
            liveLat = gpsStatus.latestFix?.latitude ?: session.lastLat,
            liveLon = gpsStatus.latestFix?.longitude ?: session.lastLon,
            liveSpeedKmh = gpsStatus.latestFix?.speedKmh ?: 0.0,
            hasLocationPermission = gpsStatus.hasPermission,
            isLocationProviderEnabled = gpsStatus.isProviderEnabled,
        )
    }

    var pendingStartAfterPerm by remember { mutableStateOf(false) }
    var showPickerDialog by remember { mutableStateOf(false) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var showAdjustDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        onPermissionUpdated()
        if (pendingStartAfterPerm) {
            pendingStartAfterPerm = false
            onStartAtGateA()
        }
    }

    val requestGpsAndMaybeStart: (Boolean) -> Unit = { startTrip ->
        if (gpsStatus.hasPermission) {
            onPermissionUpdated()
            if (startTrip) onStartAtGateA()
        } else {
            pendingStartAfterPerm = startTrip
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    val corridor = session.activeCorridor
    val statusAccent = when (effectiveMetrics.status) {
        TollWaitStatus.ON_PACE_SAFE, TollWaitStatus.LEGAL_TO_CROSS_NOW -> TelemetryEmerald
        TollWaitStatus.MUST_WAIT_AT_GATE, TollWaitStatus.DRIVING_FAST_SLOW_DOWN -> AmberWarning
        TollWaitStatus.WRONG_DIRECTION -> CrimsonRedline
        TollWaitStatus.IDLE -> OfficialCyan
    }

    val searchLat = gpsStatus.latestFix?.latitude ?: session.lastLat ?: corridor.gateB.lat
    val searchLon = gpsStatus.latestFix?.longitude ?: session.lastLon ?: corridor.gateB.lon

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            statusAccent.copy(alpha = 0.09f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("pace_guard_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Safe Pace Guard",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Average-speed corridor & rest stop planner",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    GpsStatusBadge(
                        gpsStatus = gpsStatus,
                        isStale = effectiveMetrics.isGpsStale,
                        onClick = {
                            if (!gpsStatus.hasPermission) {
                                requestGpsAndMaybeStart(false)
                            } else if (!gpsStatus.isProviderEnabled) {
                                openLocationSettings(context)
                            } else {
                                onPermissionUpdated()
                            }
                        },
                    )
                    IconButton(
                        onClick = onReverseCorridor,
                        modifier = Modifier.testTag("pace_guard_reverse_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "Reverse Gate A and Gate B",
                            tint = OfficialCyan,
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Notice banner
                    if (!noticeMessage.isNullOrBlank()) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = OfficialCyan.copy(alpha = 0.14f),
                                ),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = OfficialCyan,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = noticeMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = onDismissNotice) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Dismiss notice",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Trip Summary Card (shown after completing/stopping a corridor trip)
                    val summary = effectiveMetrics.lastTripSummary
                    if (summary != null && !effectiveMetrics.isActive) {
                        item {
                            TripSummaryCard(
                                summary = summary,
                                onDismiss = onDismissTripSummary,
                            )
                        }
                    }

                    // Permission / Location Disabled Banner
                    if (!gpsStatus.hasPermission || !gpsStatus.isProviderEnabled) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = AmberWarning.copy(alpha = 0.14f),
                                ),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.GpsOff,
                                            contentDescription = null,
                                            tint = AmberWarning,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (!gpsStatus.hasPermission) {
                                                "Enable foreground GPS for accurate corridor tracking"
                                            } else {
                                                "Device Location/GPS is turned off"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Text(
                                        text = "Location is used only while you actively monitor a corridor. If unavailable, OBD speed serves as fallback.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Button(
                                        onClick = {
                                            if (!gpsStatus.hasPermission) {
                                                requestGpsAndMaybeStart(false)
                                            } else {
                                                openLocationSettings(context)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                                        modifier = Modifier.testTag("pace_guard_enable_gps_button"),
                                    ) {
                                        Text(
                                            text = if (!gpsStatus.hasPermission) "Grant GPS Access" else "Open Location Settings",
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active Corridor Selector Header Card
                    item {
                        CorridorSummaryCard(
                            corridor = corridor,
                            straightLineKm = effectiveMetrics.straightLineCorridorKm,
                            detourRatio = effectiveMetrics.detourRatio,
                            minSafeTravelSec = ceil(effectiveMetrics.minLegalTravelSec).toLong(),
                            safetyBufferSec = session.safetyBufferSeconds,
                            onChangeCorridor = { showPickerDialog = true },
                            onAdjustLimits = { showAdjustDialog = true },
                            onOpenCustom = { showCustomDialog = true },
                        )
                    }

                    // Hero Verdict & Safe Exit Window Card
                    item {
                        PaceHeroCard(
                            metrics = effectiveMetrics,
                            accent = statusAccent,
                            onFindRestStop = {
                                launchGoogleMapsUrl(
                                    context,
                                    TollGeoUtils.buildGoogleMapsWaitStopUrl(searchLat, searchLon, "rest area highway parking"),
                                )
                            },
                            onFindFuel = {
                                launchGoogleMapsUrl(
                                    context,
                                    TollGeoUtils.buildGoogleMapsWaitStopUrl(searchLat, searchLon, "fuel station"),
                                )
                            },
                            onFindCafe = {
                                launchGoogleMapsUrl(
                                    context,
                                    TollGeoUtils.buildGoogleMapsWaitStopUrl(searchLat, searchLon, "cafe highway food plaza"),
                                )
                            },
                        )
                    }

                    // Primary Start/Stop Control + Safety Buffer + Auto-Start
                    item {
                        PrimaryTripControls(
                            session = session,
                            isActive = effectiveMetrics.isActive,
                            isNearGateA = effectiveMetrics.isNearGateA,
                            onStart = { requestGpsAndMaybeStart(true) },
                            onStop = onStopTrip,
                            onSelectBuffer = onUpdateSafetyBuffer,
                            onToggleAutoStart = onSetAutoCrossGateA,
                        )
                    }

                    // 2x2 Telemetry Grid
                    item {
                        TelemetryGrid(metrics = effectiveMetrics)
                    }

                    // Live Corridor Diagram (Offline GPS Geometry Canvas) + Google Maps Actions
                    item {
                        CorridorMapCard(
                            session = session,
                            metrics = effectiveMetrics,
                            accent = statusAccent,
                            onOpenRouteInMaps = {
                                launchGoogleMapsUrl(
                                    context,
                                    TollGeoUtils.buildGoogleMapsRouteUrl(corridor.gateA, corridor.gateB),
                                )
                            },
                            onPinGateA = {
                                launchGoogleMapsUrl(context, TollGeoUtils.buildGoogleMapsPinUrl(corridor.gateA))
                            },
                            onPinGateB = {
                                launchGoogleMapsUrl(context, TollGeoUtils.buildGoogleMapsPinUrl(corridor.gateB))
                            },
                        )
                    }

                    // Full Diagnostics & Accuracy Checks Card
                    item {
                        SystemChecksCard(checks = effectiveMetrics.checks)
                    }

                    // Responsible Use & Data Transparency Note
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = TelemetryEmerald,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Safe Pace Guard promotes steady, compliant driving and planned rest breaks. Always follow posted signs, weather advisories (such as fog limits), and park only at designated rest areas—never on highway lanes or shoulders. Tap \"Open Route in Maps\" to verify exact live road distance and traffic.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(20.dp)) }
                }
            }
        }
    }

    if (showPickerDialog) {
        CorridorPickerDialog(
            activeId = corridor.id,
            customCorridors = customCorridors,
            onSelect = {
                onSelectCorridor(it)
                showPickerDialog = false
            },
            onDeleteCustom = onDeleteCustomCorridor,
            onAddCustom = {
                showPickerDialog = false
                showCustomDialog = true
            },
            onDismiss = { showPickerDialog = false },
        )
    }

    if (showCustomDialog) {
        CustomCorridorDialog(
            gpsStatus = gpsStatus,
            onResolveLabel = onResolveGateLabel,
            onSave = { newCorridor ->
                val err = onSaveCustomCorridor(newCorridor)
                if (err == null) showCustomDialog = false
                err
            },
            onDismiss = { showCustomDialog = false },
        )
    }

    if (showAdjustDialog) {
        AdjustCorridorDialog(
            corridor = corridor,
            onSave = { distKm, limitKmh ->
                val err = onUpdateCorridorOverrides(distKm, limitKmh)
                if (err == null) showAdjustDialog = false
                err
            },
            onDismiss = { showAdjustDialog = false },
        )
    }
}

@Composable
private fun GpsStatusBadge(
    gpsStatus: GpsTrackerStatus,
    isStale: Boolean,
    onClick: () -> Unit,
) {
    val (label, color) = when {
        !gpsStatus.hasPermission -> "NO PERM" to AmberWarning
        !gpsStatus.isProviderEnabled -> "GPS OFF" to CrimsonRedline
        gpsStatus.isMockLocation -> "MOCK" to AmberWarning
        isStale -> "SEARCH" to AmberWarning
        gpsStatus.providerSource == "GPS" -> {
            val acc = gpsStatus.latestFix?.accuracyM?.toInt()
            (if (acc != null) "±${acc}m" else "GPS") to TelemetryEmerald
        }
        gpsStatus.providerSource == "NETWORK" -> "NET" to OfficialCyan
        else -> "GPS" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.16f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("pace_guard_gps_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (gpsStatus.hasPermission && gpsStatus.isProviderEnabled) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                contentDescription = "GPS status",
                tint = color,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun CorridorSummaryCard(
    corridor: TollCorridor,
    straightLineKm: Double,
    detourRatio: Double,
    minSafeTravelSec: Long,
    safetyBufferSec: Int,
    onChangeCorridor: () -> Unit,
    onAdjustLimits: () -> Unit,
    onOpenCustom: () -> Unit,
) {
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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = corridor.highway.ifBlank { corridor.region },
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialCyan,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = corridor.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onChangeCorridor,
                    modifier = Modifier.testTag("pace_guard_change_corridor_button"),
                ) {
                    Text("Change")
                }
            }
            Text(
                text = "${corridor.gateA.name}  →  ${corridor.gateB.name}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetaPill(
                    label = "${String.format(Locale.US, "%.1f", corridor.roadDistanceKm)} km road",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
                MetaPill(
                    label = "${corridor.speedLimitKmh.toInt()} km/h limit",
                    tint = AmberWarning,
                )
                MetaPill(
                    label = "Min ${TollTimeCheckEngine.formatDurationMmSs(minSafeTravelSec)}",
                    tint = TelemetryEmerald,
                )
            }
            Text(
                text = "Direct ${String.format(Locale.US, "%.1f", straightLineKm)} km (×${String.format(Locale.US, "%.2f", detourRatio)} road factor) · Buffer +${safetyBufferSec}s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (corridor.notes.isNotBlank()) {
                Text(
                    text = corridor.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onAdjustLimits,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_adjust_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Adjust km / Limit", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenCustom,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_new_corridor_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Custom Gate A→B", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun MetaPill(label: String, tint: Color) {
    Surface(
        color = tint.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PaceHeroCard(
    metrics: TollTimeCheckMetrics,
    accent: Color,
    onFindRestStop: () -> Unit,
    onFindFuel: () -> Unit,
    onFindCafe: () -> Unit,
) {
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val earliestStr = remember(metrics.earliestLegalCrossingEpochMs) {
        timeFormat.format(Date(metrics.earliestLegalCrossingEpochMs))
    }
    val heroValue = when {
        !metrics.isActive -> TollTimeCheckEngine.formatDurationMmSs(ceil(metrics.minLegalTravelSec).toLong())
        metrics.status == TollWaitStatus.LEGAL_TO_CROSS_NOW -> "CLEAR"
        metrics.status == TollWaitStatus.MUST_WAIT_AT_GATE -> TollTimeCheckEngine.formatDurationMmSs(metrics.waitBeforeCrossingSec)
        metrics.waitBeforeCrossingSec > 0L -> TollTimeCheckEngine.formatDurationMmSs(metrics.waitBeforeCrossingSec)
        else -> "00:00"
    }
    val heroCaption = when {
        !metrics.isActive -> "Minimum safe travel time (incl. buffer)"
        metrics.status == TollWaitStatus.LEGAL_TO_CROSS_NOW -> "Minimum corridor window completed"
        metrics.status == TollWaitStatus.MUST_WAIT_AT_GATE -> "Suggested rest break before exit plaza"
        metrics.status == TollWaitStatus.DRIVING_FAST_SLOW_DOWN -> "Projected early arrival at current pace"
        metrics.status == TollWaitStatus.WRONG_DIRECTION -> "Verify travel heading toward Gate B"
        else -> "Safe pace — no rest wait required"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            accent.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                    ),
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = accent.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = metrics.status.badge,
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                if (metrics.isActive) {
                    Text(
                        text = "Safe exit after $earliestStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = heroValue,
                fontSize = 46.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                letterSpacing = 1.sp,
                modifier = Modifier.testTag("pace_guard_hero_value"),
            )
            Text(
                text = heroCaption,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = metrics.recommendedActionText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Safe target cruise pace highlight
            val target = metrics.safeTargetSpeedKmh
            if (metrics.isActive && target != null && metrics.status != TollWaitStatus.LEGAL_TO_CROSS_NOW) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recommended cruise pace",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${target.toInt()} km/h",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TelemetryEmerald,
                    )
                }
            }

            // Quick Google Maps Rest-Stop Shortcuts (always useful when planning or arriving early)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onFindRestStop,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_find_rest_stop_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Filled.LocalParking, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rest Area (Maps)")
                }
                OutlinedButton(
                    onClick = onFindFuel,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_find_fuel_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Filled.LocalGasStation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fuel Stop")
                }
                OutlinedButton(
                    onClick = onFindCafe,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_find_cafe_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Filled.LocalCafe, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Food Plaza")
                }
            }
        }
    }
}

@Composable
private fun PrimaryTripControls(
    session: TollSessionState,
    isActive: Boolean,
    isNearGateA: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSelectBuffer: (Int) -> Unit,
    onToggleAutoStart: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!isActive) {
            Button(
                onClick = onStart,
                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("pace_guard_start_button"),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isNearGateA) "Start Trip Now (At Gate A)" else "Start Trip at Gate A",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
            }
        } else {
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("pace_guard_stop_button"),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("End Corridor Trip & View Summary", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Buffer:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val buffers = listOf(0 to "0s", 30 to "+30s", 60 to "+1m", 120 to "+2m", 180 to "+3m")
            buffers.forEach { (sec, label) ->
                FilterChip(
                    selected = session.safetyBufferSeconds == sec,
                    onClick = { onSelectBuffer(sec) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                        selectedLabelColor = OfficialCyan,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_buffer_${sec}_chip"),
                )
            }
            FilterChip(
                selected = session.autoCrossGateA,
                onClick = { onToggleAutoStart(!session.autoCrossGateA) },
                label = { Text("Auto-Start Gate A") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                    selectedLabelColor = TelemetryEmerald,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pace_guard_auto_start_chip"),
            )
        }
    }
}

@Composable
private fun TelemetryGrid(metrics: TollTimeCheckMetrics) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                title = "Avg / Limit",
                value = "${String.format(Locale.US, "%.0f", metrics.currentAvgSpeedKmh)} / ${metrics.corridor.speedLimitKmh.toInt()}",
                sub = "km/h corridor avg",
                accent = if (metrics.currentAvgSpeedKmh > metrics.corridor.speedLimitKmh + 1.0) AmberWarning else TelemetryEmerald,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                title = "Live Speed",
                value = "${String.format(Locale.US, "%.0f", metrics.liveSpeedKmh)} km/h",
                sub = metrics.speedSourceLabel + (metrics.obdSpeedKmh?.let { " · OBD ${it.toInt()}" } ?: ""),
                accent = OfficialCyan,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricTile(
                title = "Left / Driven",
                value = "${String.format(Locale.US, "%.1f", metrics.remainingDistanceKm)} km",
                sub = "${String.format(Locale.US, "%.1f", metrics.drivenDistanceKm)} km done · ${metrics.distanceSourceLabel}",
                accent = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                title = "Elapsed / Min",
                value = TollTimeCheckEngine.formatDurationMmSs(metrics.elapsedSec.toLong()),
                sub = "Min ${TollTimeCheckEngine.formatDurationMmSs(ceil(metrics.minLegalTravelSec).toLong())} · Paused ${TollTimeCheckEngine.formatDurationMmSs(metrics.pausedDurationSec.toLong())}",
                accent = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CorridorMapCard(
    session: TollSessionState,
    metrics: TollTimeCheckMetrics,
    accent: Color,
    onOpenRouteInMaps: () -> Unit,
    onPinGateA: () -> Unit,
    onPinGateB: () -> Unit,
) {
    val corridor = session.activeCorridor
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val bgCard = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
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
                        text = "Corridor GPS Diagram",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Offline live GPS plot · Use Google Maps for road traffic",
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

            // Live Offline GPS Canvas Plot
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bgCard)
                    .border(1.dp, outlineColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                    val gateA = corridor.gateA
                    val gateB = corridor.gateB
                    val pts = buildList {
                        add(gateA.lat to gateA.lon)
                        add(gateB.lat to gateB.lon)
                        session.trailPoints.forEach { add(it.lat to it.lon) }
                        if (session.lastLat != null && session.lastLon != null) {
                            add(session.lastLat to session.lastLon)
                        }
                    }
                    val minLat = pts.minOf { it.first }
                    val maxLat = pts.maxOf { it.first }
                    val minLon = pts.minOf { it.second }
                    val maxLon = pts.maxOf { it.second }
                    val latSpan = max(maxLat - minLat, 0.02)
                    val lonSpan = max(maxLon - minLon, 0.02)
                    val padLat = latSpan * 0.16
                    val padLon = lonSpan * 0.16
                    val effMinLat = minLat - padLat
                    val effMaxLat = maxLat + padLat
                    val effMinLon = minLon - padLon
                    val effMaxLon = maxLon + padLon

                    fun toOffset(lat: Double, lon: Double): Offset {
                        val x = ((lon - effMinLon) / (effMaxLon - effMinLon)).toFloat() * size.width
                        val y = (1f - ((lat - effMinLat) / (effMaxLat - effMinLat)).toFloat()) * size.height
                        return Offset(x, y)
                    }

                    // Subtle grid lines
                    for (i in 1..3) {
                        val frac = i / 4f
                        drawLine(
                            color = outlineColor.copy(alpha = 0.25f),
                            start = Offset(0f, size.height * frac),
                            end = Offset(size.width, size.height * frac),
                            strokeWidth = 1.dp.toPx(),
                        )
                        drawLine(
                            color = outlineColor.copy(alpha = 0.25f),
                            start = Offset(size.width * frac, 0f),
                            end = Offset(size.width * frac, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    val pA = toOffset(gateA.lat, gateA.lon)
                    val pB = toOffset(gateB.lat, gateB.lon)

                    // Direct corridor line
                    drawLine(
                        color = OfficialCyan.copy(alpha = 0.45f),
                        start = pA,
                        end = pB,
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )

                    // Gate B approach ring
                    drawCircle(
                        color = AmberWarning.copy(alpha = 0.18f),
                        radius = 22.dp.toPx(),
                        center = pB,
                    )
                    drawCircle(
                        color = AmberWarning.copy(alpha = 0.5f),
                        radius = 22.dp.toPx(),
                        center = pB,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )

                    // Driven breadcrumb trail
                    if (session.trailPoints.size >= 2) {
                        val path = Path()
                        session.trailPoints.forEachIndexed { idx, pt ->
                            val o = toOffset(pt.lat, pt.lon)
                            if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = path,
                            color = accent,
                            style = Stroke(
                                width = 4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }

                    // Gate A & Gate B pins
                    drawCircle(color = TelemetryEmerald, radius = 7.dp.toPx(), center = pA)
                    drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = pA)
                    drawCircle(color = CrimsonRedline, radius = 7.dp.toPx(), center = pB)
                    drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = pB)

                    // Live vehicle marker
                    val curLat = session.lastLat
                    val curLon = session.lastLon
                    if (curLat != null && curLon != null) {
                        val cur = toOffset(curLat, curLon)
                        drawCircle(color = accent.copy(alpha = 0.30f), radius = 13.dp.toPx(), center = cur)
                        drawCircle(color = accent, radius = 6.dp.toPx(), center = cur)
                        drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = cur)
                    }
                }
                // Legend labels
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LegendDot("Gate A", TelemetryEmerald)
                    LegendDot("Gate B", CrimsonRedline)
                    if (session.lastLat != null) LegendDot("You", accent)
                }
            }

            // Progress Bar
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

            // Google Maps Route & Gate Pin Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onOpenRouteInMaps,
                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_open_maps_route_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Route in Maps", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onPinGateA,
                    modifier = Modifier
                        .weight(0.6f)
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_pin_a_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text("Pin A", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPinGateB,
                    modifier = Modifier
                        .weight(0.6f)
                        .heightIn(min = 48.dp)
                        .testTag("pace_guard_pin_b_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text("Pin B", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SystemChecksCard(checks: List<TollSystemCheck>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Live Accuracy & Safety Checks",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            checks.forEachIndexed { idx, check ->
                val (icon, color) = when (check.severity) {
                    TollCheckSeverity.PASS -> Icons.Filled.CheckCircle to TelemetryEmerald
                    TollCheckSeverity.INFO -> Icons.Filled.Info to OfficialCyan
                    TollCheckSeverity.WARN -> Icons.Filled.Warning to AmberWarning
                    TollCheckSeverity.FAIL -> Icons.Filled.ErrorOutline to CrimsonRedline
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = check.severity.name,
                        tint = color,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = check.title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = color,
                        )
                        Text(
                            text = check.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (idx < checks.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@Composable
private fun TripSummaryCard(
    summary: TollTripSummary,
    onDismiss: () -> Unit,
) {
    val accent = if (summary.completedWithinLimit) TelemetryEmerald else AmberWarning
    Card(
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.12f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (summary.completedWithinLimit) "Last Trip: Within Safe Limit" else "Last Trip: Early / Over Pace",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Dismiss summary", modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = "${summary.gateAName} → ${summary.gateBName}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Distance ${String.format(Locale.US, "%.1f", summary.distanceKm)} km · Time ${TollTimeCheckEngine.formatDurationMmSs(summary.elapsedSec.toLong())} (min ${TollTimeCheckEngine.formatDurationMmSs(ceil(summary.minSafeTravelSec).toLong())})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Avg ${String.format(Locale.US, "%.1f", summary.avgSpeedKmh)} km/h (limit ${summary.speedLimitKmh.toInt()}) · Max ${summary.maxSpeedKmh.toInt()} km/h · Paused ${TollTimeCheckEngine.formatDurationMmSs(summary.pausedSec.toLong())}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CorridorPickerDialog(
    activeId: String,
    customCorridors: List<TollCorridor>,
    onSelect: (TollCorridor) -> Unit,
    onDeleteCustom: (String) -> Unit,
    onAddCustom: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, customCorridors) {
        TollCorridorCatalog.search(query, customCorridors)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Highway Corridor") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Yamuna, Mumbai, M1…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        val selected = item.id == activeId.removeSuffix("-rev")
                        Surface(
                            onClick = { onSelect(item) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) OfficialCyan.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name + if (item.isCustom) " (Custom)" else "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "${item.region} · ${String.format(Locale.US, "%.1f", item.roadDistanceKm)} km · ${item.speedLimitKmh.toInt()} km/h",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (item.isCustom) {
                                    IconButton(onClick = { onDeleteCustom(item.id) }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete custom corridor",
                                            tint = CrimsonRedline,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAddCustom) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Custom A→B")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun CustomCorridorDialog(
    gpsStatus: GpsTrackerStatus,
    onResolveLabel: (Double, Double, (String?) -> Unit) -> Unit,
    onSave: (TollCorridor) -> String?,
    onDismiss: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var name by remember { mutableStateOf("") }
    var gateAName by remember { mutableStateOf("Entry Toll Plaza") }
    var gateACoord by remember { mutableStateOf("") }
    var gateBName by remember { mutableStateOf("Exit Toll Plaza") }
    var gateBCoord by remember { mutableStateOf("") }
    var distKmText by remember { mutableStateOf("") }
    var limitText by remember { mutableStateOf("100") }
    var pasteHint by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val tryAutoCalcDistance = { aRaw: String, bRaw: String ->
        val a = TollGeoUtils.parseGoogleMapsCoordinates(aRaw)
        val b = TollGeoUtils.parseGoogleMapsCoordinates(bRaw)
        if (a != null && b != null && distKmText.isBlank()) {
            val est = TollGeoUtils.haversineKm(a.first, a.second, b.first, b.second) * TollTimeCheckEngine.DEFAULT_ROAD_DETOUR_FACTOR
            distKmText = String.format(Locale.US, "%.1f", est)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Custom Corridor") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        val pair = TollGeoUtils.parseGoogleMapsDirectionsPair(pasted)
                        if (pair != null) {
                            val (a, b) = pair
                            gateACoord = String.format(Locale.US, "%.6f, %.6f", a.first, a.second)
                            gateBCoord = String.format(Locale.US, "%.6f, %.6f", b.first, b.second)
                            val est = TollGeoUtils.haversineKm(a.first, a.second, b.first, b.second) * TollTimeCheckEngine.DEFAULT_ROAD_DETOUR_FACTOR
                            distKmText = String.format(Locale.US, "%.1f", est)
                            pasteHint = "Extracted both Gate A & Gate B from Google Maps directions link!"
                            onResolveLabel(a.first, a.second) { if (it != null) gateAName = it }
                            onResolveLabel(b.first, b.second) { if (it != null) gateBName = it }
                        } else {
                            val single = TollGeoUtils.parseGoogleMapsCoordinates(pasted)
                            if (single != null) {
                                val fmt = String.format(Locale.US, "%.6f, %.6f", single.first, single.second)
                                if (gateACoord.isBlank()) {
                                    gateACoord = fmt
                                    pasteHint = "Pasted coordinate into Gate A."
                                    onResolveLabel(single.first, single.second) { if (it != null) gateAName = it }
                                } else {
                                    gateBCoord = fmt
                                    pasteHint = "Pasted coordinate into Gate B."
                                    onResolveLabel(single.first, single.second) { if (it != null) gateBName = it }
                                }
                                tryAutoCalcDistance(gateACoord, gateBCoord)
                            } else {
                                pasteHint = "Clipboard has no Google Maps link or lat,lon coordinates."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste Google Maps Link / Coords")
                }

                AnimatedVisibility(visible = pasteHint != null) {
                    Text(
                        text = pasteHint.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = OfficialCyan,
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Corridor Name") },
                    placeholder = { Text("e.g. Home → Airport Exp") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Gate A
                OutlinedTextField(
                    value = gateAName,
                    onValueChange = { gateAName = it },
                    label = { Text("Gate A Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = gateACoord,
                        onValueChange = {
                            gateACoord = it
                            tryAutoCalcDistance(it, gateBCoord)
                        },
                        label = { Text("Gate A Lat, Lon or Maps URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val fix = gpsStatus.latestFix
                            if (fix?.latitude != null && fix.longitude != null) {
                                gateACoord = String.format(Locale.US, "%.6f, %.6f", fix.latitude, fix.longitude)
                                onResolveLabel(fix.latitude, fix.longitude) { if (it != null) gateAName = it }
                                tryAutoCalcDistance(gateACoord, gateBCoord)
                            } else {
                                errorText = "No GPS fix yet — paste a Google Maps pin."
                            }
                        },
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = "Use current GPS for Gate A", tint = TelemetryEmerald)
                    }
                }

                // Gate B
                OutlinedTextField(
                    value = gateBName,
                    onValueChange = { gateBName = it },
                    label = { Text("Gate B Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = gateBCoord,
                        onValueChange = {
                            gateBCoord = it
                            tryAutoCalcDistance(gateACoord, it)
                        },
                        label = { Text("Gate B Lat, Lon or Maps URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            val fix = gpsStatus.latestFix
                            if (fix?.latitude != null && fix.longitude != null) {
                                gateBCoord = String.format(Locale.US, "%.6f, %.6f", fix.latitude, fix.longitude)
                                onResolveLabel(fix.latitude, fix.longitude) { if (it != null) gateBName = it }
                                tryAutoCalcDistance(gateACoord, gateBCoord)
                            } else {
                                errorText = "No GPS fix yet — paste a Google Maps pin."
                            }
                        },
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = "Use current GPS for Gate B", tint = CrimsonRedline)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = distKmText,
                        onValueChange = { distKmText = it },
                        label = { Text("Road km") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("Limit km/h") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonRedline,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val a = TollGeoUtils.parseGoogleMapsCoordinates(gateACoord)
                    val b = TollGeoUtils.parseGoogleMapsCoordinates(gateBCoord)
                    if (a == null || b == null) {
                        errorText = "Enter valid Gate A and Gate B coordinates or Google Maps links."
                        return@Button
                    }
                    val straight = TollGeoUtils.haversineKm(a.first, a.second, b.first, b.second)
                    val dist = distKmText.toDoubleOrNull() ?: (straight * TollTimeCheckEngine.DEFAULT_ROAD_DETOUR_FACTOR)
                    val limit = limitText.toDoubleOrNull() ?: 100.0
                    val title = name.trim().ifBlank { "${gateAName.trim()} → ${gateBName.trim()}" }
                    val c = TollCorridor(
                        id = "custom-${UUID.randomUUID().toString().take(8)}",
                        name = title,
                        region = "Custom",
                        highway = "Custom Corridor",
                        gateA = TollGatePoint(gateAName.trim().ifBlank { "Gate A" }, a.first, a.second),
                        gateB = TollGatePoint(gateBName.trim().ifBlank { "Gate B" }, b.first, b.second),
                        roadDistanceKm = dist,
                        speedLimitKmh = limit,
                        isCustom = true,
                    )
                    errorText = onSave(c)
                },
            ) {
                Text("Save Corridor")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun AdjustCorridorDialog(
    corridor: TollCorridor,
    onSave: (Double, Double) -> String?,
    onDismiss: () -> Unit,
) {
    var distText by remember { mutableStateOf(String.format(Locale.US, "%.1f", corridor.roadDistanceKm)) }
    var limitText by remember { mutableStateOf(String.format(Locale.US, "%.0f", corridor.speedLimitKmh)) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Road km & Limit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Straight-line distance is ${String.format(Locale.US, "%.1f", corridor.straightLineKm())} km. Enter the exact Google Maps driving distance and posted speed limit (e.g. 80 km/h in fog).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = distText,
                    onValueChange = { distText = it },
                    label = { Text("Road Distance (km)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("Speed Limit (km/h)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonRedline,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val d = distText.toDoubleOrNull()
                    val l = limitText.toDoubleOrNull()
                    if (d == null || l == null) {
                        errorText = "Enter valid numbers."
                        return@Button
                    }
                    errorText = onSave(d, l)
                },
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun launchGoogleMapsUrl(context: Context, url: String) {
    val allowed = url.startsWith("https://", ignoreCase = true) ||
        url.startsWith("http://", ignoreCase = true) ||
        url.startsWith("geo:", ignoreCase = true)
    if (!allowed) return
    val uri = Uri.parse(url)
    val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        setPackage("com.google.android.apps.maps")
    }
    val launchedMaps = runCatching {
        context.startActivity(mapsIntent)
        true
    }.getOrDefault(false)
    if (!launchedMaps) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }
}

private fun openLocationSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }
}
