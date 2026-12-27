package com.example.openobd.ui.toll

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Toll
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.toll.BumpSensitivity
import com.example.openobd.domain.toll.RoadEventSeverity
import com.example.openobd.domain.toll.TollTimeCheckEngine
import com.example.openobd.domain.toll.TripExportFormat
import com.example.openobd.domain.toll.TripRecorderState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact Always-On GPS + Gyro + Bump/Rash + Auto Toll-Gate-to-Toll-Gate strip displayed right
 * inside Safe Pace Guard (works even with NO destination entered!).
 */
@Composable
internal fun AutoTollAndRecorderStrip(
    recorder: TripRecorderState,
    bumpBillRs: Int = 0,
    onToggleEnabled: (Boolean) -> Unit,
    onMarkTollPassed: () -> Unit,
    onOpenDetailsAndExport: () -> Unit,
    onOpenDearGormint: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val activeAccent = when {
        !recorder.isEnabled -> MaterialTheme.colorScheme.outlineVariant
        recorder.activeTollLegVerdict == "EASE OFF" || recorder.activeTollLegVerdict == "REST BEFORE TOLL" -> AmberWarning
        else -> TelemetryEmerald
    }
    val nextToll = recorder.upcomingToll
    val lastToll = recorder.lastTollCrossing

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, activeAccent.copy(alpha = if (recorder.isEnabled) 0.5f else 0.3f)),
        modifier = modifier.fillMaxWidth().testTag("pace_guard_recorder_strip"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Top Row: Always-On Switch + Live Counts + Gyro/Export Sheet Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.FiberManualRecord,
                    contentDescription = null,
                    tint = if (recorder.isEnabled) CrimsonRedline else Color.Gray,
                    modifier = Modifier.size(12.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (recorder.isEnabled) {
                            "REC ON · ${recorder.totalBumpCount} bumps · ${recorder.totalRashCount} rash · Score ${recorder.smoothnessScore}"
                        } else {
                            "Always-On GPS & Gyro Recorder (${recorder.gpsPointsCount} pts)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (recorder.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(recorder.gpsQualityLabel)
                            if (recorder.gpsRejectedJumpCount > 0) append(" · ${recorder.gpsRejectedJumpCount} rej")
                            if (recorder.liveGyro.hasGyro) append(" · Gyro ${recorder.liveGyro.sampleRateHz.roundToInt()}Hz")
                            else if (recorder.liveGyro.hasAccel) append(" · Accel")
                            append(" · ${String.format(Locale.US, "%.1f", recorder.gpsTotalDistanceKm)} km")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onOpenDearGormint,
                    contentPadding = PaddingValues(horizontal = 7.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = 32.dp).testTag("pace_guard_open_dear_gormint_button"),
                ) {
                    Text(
                        text = if (bumpBillRs > 0) "₹$bumpBillRs Bill" else "₹ Bill",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (bumpBillRs > 0) AmberWarning else OfficialCyan,
                    )
                }
                OutlinedButton(
                    onClick = onOpenDetailsAndExport,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = 32.dp).testTag("pace_guard_open_export_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Data", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                }
                Switch(
                    checked = recorder.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = TelemetryEmerald,
                    ),
                    modifier = Modifier.testTag("pace_guard_recorder_switch"),
                )
            }

            // Bottom Row: Auto Upcoming Toll & Last Toll Crossing (works with NO destination!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Toll, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (nextToll != null) {
                            "Next Toll: ${nextToll.name} · ${String.format(Locale.US, "%.1f", nextToll.distanceKm)} km (~${nextToll.etaMin}m)"
                        } else {
                            val road = recorder.autoDetectedRoadName.ifBlank { "Scanning road" }
                            "$road · No upcoming toll within 65 km"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OfficialCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (lastToll != null) {
                            val elapsedStr = TollTimeCheckEngine.formatDurationMmSs(recorder.activeTollLegElapsedSec)
                            val avgStr = "${recorder.activeTollLegAvgKmh.roundToInt()} km/h"
                            "Last: ${lastToll.tollName.take(18)} · $elapsedStr ago · $avgStr · ${recorder.activeLegBumpCount}b/${recorder.activeLegRashCount}r · ${recorder.activeTollLegVerdict}"
                        } else {
                            "Cross any plaza or tap Mark Toll to time Toll → Toll"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onMarkTollPassed,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = 30.dp).testTag("pace_guard_mark_toll_button"),
                ) {
                    Icon(Icons.Filled.Flag, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Mark Toll", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = AmberWarning, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Full Trip Recorder, Live Gyro/Accel, Bumps & Rash Feed, Toll-to-Toll Legs, and Export/Download Dialog.
 */
@Composable
internal fun TripRecorderExportDialog(
    recorder: TripRecorderState,
    onSetSensitivity: (BumpSensitivity) -> Unit,
    onRefreshTolls: () -> Unit,
    onMarkTollPassed: () -> Unit,
    onExport: (TripExportFormat, Boolean) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Sensors, contentDescription = null, tint = OfficialCyan)
                    Text("GPS, Gyro & Toll Recorder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = formatBytes(recorder.storageBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!recorder.lastExportNotice.isNullOrBlank()) {
                    Surface(color = TelemetryEmerald.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = recorder.lastExportNotice,
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryEmerald,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }

                // Live Sensor & Smoothness Summary
                val g = recorder.liveGyro
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Live IMU · Score ${recorder.smoothnessScore}/100 · Peak ${String.format(Locale.US, "%.2fg", g.peakG)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (recorder.smoothnessScore >= 85) TelemetryEmerald else AmberWarning,
                        )
                        Text(
                            text = "Accel (g): X ${fmtSigned(g.accelXG)}  Y ${fmtSigned(g.accelYG)}  Z ${fmtSigned(g.accelZG)}" +
                                (if (g.usesLinearAccel) " (linear)" else " (filtered)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (g.hasGyro) {
                                "Gyro (°/s): R ${fmtSigned(g.gyroXDegS)}  P ${fmtSigned(g.gyroYDegS)}  Y ${fmtSigned(g.gyroZDegS)} · ${g.sampleRateHz.roundToInt()} Hz"
                            } else {
                                "Gyroscope not present — using accelerometer bump & corner detection"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "GPS: ${recorder.gpsPointsCount} pts · ${recorder.gpsRejectedJumpCount} jump/weak filtered · ${String.format(Locale.US, "%.2f", recorder.gpsTotalDistanceKm)} km",
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                        )
                    }
                }

                // Bump Sensitivity Chips
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Bump / Pothole Sensitivity", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BumpSensitivity.entries.forEach { sens ->
                            FilterChip(
                                selected = recorder.bumpSensitivity == sens,
                                onClick = { onSetSensitivity(sens) },
                                label = { Text("${sens.label} (${sens.thresholdG}g)", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                ),
                            )
                        }
                    }
                }

                // Download / Export Buttons (Full JSON + CSVs + GPX + Share)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Download Full Data (Downloads/OpenOBD/)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { onExport(TripExportFormat.FULL_JSON, false) },
                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1.3f).testTag("export_full_json_button"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Full JSON", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onExport(TripExportFormat.FULL_JSON, true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).testTag("share_full_json_button"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", fontSize = 11.sp)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            TripExportFormat.GPS_CSV to "GPS CSV",
                            TripExportFormat.EVENTS_CSV to "Gyro/Bumps CSV",
                            TripExportFormat.TOLL_LEGS_CSV to "Toll Legs CSV",
                            TripExportFormat.GPX to "GPX Track",
                        ).forEach { (fmt, label) ->
                            OutlinedButton(
                                onClick = { onExport(fmt, false) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 34.dp),
                            ) {
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // Upcoming & Last Toll Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = onRefreshTolls, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Filled.Toll, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Scan Tolls", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onMarkTollPassed, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mark Toll Now", fontSize = 11.sp)
                    }
                }

                // Completed Toll-to-Toll Legs
                if (recorder.completedTollLegs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Toll-to-Toll Legs (${recorder.completedTollLegs.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        recorder.completedTollLegs.take(5).forEach { leg ->
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = "${leg.fromTollName} → ${leg.toTollName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", leg.distanceKm)} km · ${TollTimeCheckEngine.formatDurationMmSs(leg.elapsedSec)} · Avg ${leg.avgSpeedKmh.roundToInt()} km/h · ${leg.bumpCount} bumps · ${leg.rashCount} rash · Score ${leg.smoothnessScore}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = if (leg.wasWithinLimit) TelemetryEmerald else AmberWarning,
                                    )
                                }
                            }
                        }
                    }
                }

                // Recent Bumps & Rash Events
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Recent Bumps & Rash Events (${recorder.totalBumpCount} bumps · ${recorder.totalRashCount} rash)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (recorder.recentEvents.isEmpty()) {
                        Text(
                            text = "No bumps or rash events recorded yet. Turn Always-On Recorder ON while driving (or tap the tablet firmly on High sensitivity to verify bump capture).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        recorder.recentEvents.take(8).forEach { ev ->
                            val c = when (ev.severity) {
                                RoadEventSeverity.SEVERE -> CrimsonRedline
                                RoadEventSeverity.MODERATE -> AmberWarning
                                RoadEventSeverity.MILD -> OfficialCyan
                            }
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
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(18.dp).clip(CircleShape).background(c),
                                    ) {
                                        Text(ev.type.mapSymbol, color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Column {
                                        Text(
                                            text = "${ev.type.label} (${ev.severity.label})",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${ev.note} · ${ev.speedKmh.roundToInt()} km/h",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = timeFmt.format(Date(ev.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { confirmClear = true }, colors = ButtonDefaults.textButtonColors(contentColor = CrimsonRedline)) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear Logs")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", fontWeight = FontWeight.Bold) }
        },
    )

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonRedline) },
            title = { Text("Clear all recorded trip data?") },
            text = { Text("This deletes saved GPS points, gyro bump/rash events, and completed toll-to-toll legs from this device. Export first if you want a backup.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = CrimsonRedline),
                ) { Text("Delete Logs", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

private fun fmtSigned(v: Float): String = String.format(Locale.US, "%+.2f", v)

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> "${bytes / 1_024L} KB"
    else -> "$bytes B"
}
