package com.example.openobd.ui.deargormint

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.openobd.domain.deargormint.DearGormintInvoice
import com.example.openobd.domain.deargormint.DearGormintJoltSpot
import com.example.openobd.domain.deargormint.DearGormintPotholePin
import com.example.openobd.domain.deargormint.DearGormintRates
import com.example.openobd.domain.deargormint.DearGormintUiState
import com.example.openobd.domain.deargormint.JoltSeverity
import com.example.openobd.domain.deargormint.PotholeMapStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.TelemetryEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

private enum class DearGormintTab(val label: String) {
    BILL("Bump Bill"),
    MAP("India Map"),
    HISTORY("History"),
    CREDITS("Credits & API"),
}

@Composable
fun DearGormintDialog(
    state: DearGormintUiState,
    onMarkPotholeWithPhoto: (String, JoltSeverity) -> Unit,
    onDraftEmail: (DearGormintInvoice?) -> Unit,
    onSaveInvoice: () -> Unit,
    onDeleteInvoice: (String) -> Unit,
    onSetSharingEnabled: (Boolean) -> Unit,
    onSaveApiBaseUrl: (String) -> Unit,
    onSyncRemote: () -> Unit,
    onUploadRide: () -> Unit,
    onVerifyRemotePothole: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(DearGormintTab.BILL) }
    var showMarkDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("dear_gormint_dialog"),
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(AmberWarning.copy(alpha = 0.18f)),
                    ) {
                        Text("₹", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = AmberWarning)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dear Gormint · Bump Bill",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "Satire with a purpose · Inspired by Pankaj Tanwar (@the2ndfloorguy)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    state.currentInvoice?.let { inv ->
                        Surface(color = AmberWarning.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "₹${inv.totalBillRs}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberWarning,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh Dear Gormint")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Dear Gormint")
                    }
                }

                // 4 Centered Tabs
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DearGormintTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        Surface(
                            onClick = { activeTab = tab },
                            color = if (selected) AmberWarning.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (selected) AmberWarning else Color.Transparent),
                            modifier = Modifier.weight(1f).testTag("dg_tab_${tab.name.lowercase(Locale.US)}"),
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (selected) AmberWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }

                // Live status toast
                if (!state.statusMessage.isNullOrBlank()) {
                    Surface(color = OfficialCyan.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = OfficialCyan,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                // Tab Content
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeTab) {
                        DearGormintTab.BILL -> BumpBillTab(
                            state = state,
                            onMarkPothole = { showMarkDialog = true },
                            onDraftEmail = { onDraftEmail(state.currentInvoice) },
                            onSaveInvoice = onSaveInvoice,
                            onOpenJhatkasInMaps = {
                                val worst = state.rideSpots.firstOrNull { it.lat != null && it.lon != null }
                                if (worst?.lat != null && worst.lon != null) {
                                    openUrl(context, String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", worst.lat, worst.lon))
                                } else {
                                    openUrl(context, DearGormintRates.LIVE_MAP_URL)
                                }
                            },
                            onOpenPortal = { url -> openUrl(context, url) },
                        )
                        DearGormintTab.MAP -> IndiaMapTab(
                            state = state,
                            onSyncRemote = onSyncRemote,
                            onUploadRide = onUploadRide,
                            onVerifyPin = onVerifyRemotePothole,
                            onOpenUrl = { url -> openUrl(context, url) },
                        )
                        DearGormintTab.HISTORY -> HistoryTab(
                            state = state,
                            onDraftEmail = onDraftEmail,
                            onDeleteInvoice = onDeleteInvoice,
                        )
                        DearGormintTab.CREDITS -> CreditsAndApiTab(
                            state = state,
                            onSetSharingEnabled = onSetSharingEnabled,
                            onSaveApiBaseUrl = onSaveApiBaseUrl,
                            onSyncRemote = onSyncRemote,
                            onOpenUrl = { url -> openUrl(context, url) },
                        )
                    }
                }
            }
        }
    }

    if (showMarkDialog) {
        MarkPotholeDialog(
            onSubmit = { note, sev ->
                showMarkDialog = false
                onMarkPotholeWithPhoto(note, sev)
            },
            onDismiss = { showMarkDialog = false },
        )
    }
}

@Composable
private fun BumpBillTab(
    state: DearGormintUiState,
    onMarkPothole: () -> Unit,
    onDraftEmail: () -> Unit,
    onSaveInvoice: () -> Unit,
    onOpenJhatkasInMaps: () -> Unit,
    onOpenPortal: (String) -> Unit,
) {
    val inv = state.currentInvoice
    val auth = state.currentAuthority
    var showLegal by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Itemized Bump Bill Invoice Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(
                            text = "ITEMISED BUMP BILL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = AmberWarning,
                        )
                        Text(
                            text = "Report ID: ${inv?.reportId ?: "—"} · ${String.format(Locale.US, "%.2f", inv?.distanceKm ?: 0.0)} km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "₹${inv?.totalBillRs ?: 0}",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AmberWarning,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                BillLineRow("Minor jolt (₹${DearGormintRates.MINOR_RS})", "${inv?.minorCount ?: 0}", "₹${inv?.minorSubtotalRs ?: 0}", OfficialCyan)
                BillLineRow("Major jolt (₹${DearGormintRates.MAJOR_RS})", "${inv?.majorCount ?: 0}", "₹${inv?.majorSubtotalRs ?: 0}", AmberWarning)
                BillLineRow("Severe jolt (₹${DearGormintRates.SEVERE_RS})", "${inv?.severeCount ?: 0}", "₹${inv?.severeSubtotalRs ?: 0}", CrimsonRedline)
                BillLineRow(
                    "Bad-stretch surcharge (Major/Severe)",
                    if ((inv?.badStretchSurchargeRs ?: 0) > 0) "YES" else "—",
                    "₹${inv?.badStretchSurchargeRs ?: 0}",
                    if ((inv?.badStretchSurchargeRs ?: 0) > 0) CrimsonRedline else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Jolt Intensity Chart
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(14.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Jolt Intensity Over Ride (${state.rideSpots.size} jolts / marks)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (state.rideSpots.isEmpty()) {
                    Text(
                        text = "No potholes detected yet. Turn Always-On Recorder ON in Safe Pace Guard while riding, or tap \"Mark Pothole + Photo\" below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    JoltIntensityBarChart(spots = state.rideSpots, modifier = Modifier.fillMaxWidth().height(90.dp))
                }
            }
        }

        // Responsible Road Authority Card
        if (auth != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.35f)),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = auth.office.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "${auth.roadType.label} · ${auth.roadRefOrName}${if (auth.placeLabel.isNotBlank()) " · ${auth.placeLabel}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OfficialCyan,
                            )
                        }
                        Surface(color = OfficialCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = auth.roadType.code,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = OfficialCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "To: ${auth.allToEmails.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (auth.allCcEmails.isNotEmpty()) {
                        Text(
                            text = "CC (MoRTH): ${auth.allCcEmails.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (auth.office.phone.isNotBlank()) {
                            Text("Helpline: ${auth.office.phone}", style = MaterialTheme.typography.labelSmall, color = TelemetryEmerald, fontWeight = FontWeight.Bold)
                        }
                        if (auth.office.portalUrl.isNotBlank()) {
                            Text(
                                text = "Official Portal ↗",
                                style = MaterialTheme.typography.labelSmall,
                                color = OfficialCyan,
                                modifier = Modifier.clickable { onOpenPortal(auth.office.portalUrl) },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier.clickable { showLegal = !showLegal },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Legal Basis", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                            Icon(if (showLegal) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                        }
                    }
                    AnimatedVisibility(visible = showLegal) {
                        Text(
                            text = auth.legalBasis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        // Action Buttons Row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onMarkPothole,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                modifier = Modifier.weight(1f).testTag("dg_mark_pothole_button"),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Mark Pothole", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onDraftEmail,
                enabled = inv != null,
                colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                modifier = Modifier.weight(1f).testTag("dg_draft_email_button"),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.Email, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Draft Email", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onSaveInvoice,
                enabled = inv != null,
                modifier = Modifier.weight(1f).testTag("dg_save_invoice_button"),
            ) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Save Ride Bill", fontSize = 12.sp)
            }
            OutlinedButton(onClick = onOpenJhatkasInMaps, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Open in Maps", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun IndiaMapTab(
    state: DearGormintUiState,
    onSyncRemote: () -> Unit,
    onUploadRide: () -> Unit,
    onVerifyPin: (String, Boolean) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val hasApi = state.config.apiBaseUrl.trim().startsWith("http")
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Official Live Map & Citizen Feed Handoffs
        Card(
            colors = CardDefaults.cardColors(containerColor = OfficialCyan.copy(alpha = 0.12f)),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "India's Live Pothole Map — deargormint.com",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OfficialCyan,
                )
                Text(
                    text = "View crowd-sourced potholes across India, report directly from your browser, check grey (7d+ stale) spots, and browse citizen news.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpenUrl(DearGormintRates.LIVE_MAP_URL) },
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                        modifier = Modifier.weight(1f).testTag("dg_open_live_map_web"),
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Live Map ↗", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onOpenUrl(DearGormintRates.CITIZEN_FEED_URL) },
                        modifier = Modifier.weight(1f).testTag("dg_open_citizen_feed_web"),
                    ) {
                        Icon(Icons.Filled.RssFeed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Citizen Feed ↗", fontSize = 12.sp)
                    }
                }
            }
        }

        // Local + Remote Pothole Pin Map
        val localPins = state.rideSpots.filter { it.lat != null && it.lon != null }
        val remotePins = state.remotePotholes
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (hasApi) "Synced Pothole Map (${remotePins.size} remote · ${localPins.size} local)"
                        else "Local Ride Jolts & Marks (${localPins.size} pins)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (hasApi) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = onSyncRemote, enabled = !state.isSyncing) { Text("Sync") }
                            TextButton(onClick = onUploadRide, enabled = !state.isSyncing && state.config.anonymousSharingEnabled) { Text("Upload") }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                ) {
                    val allPts = buildList {
                        localPins.forEach { s ->
                            val lat = s.lat ?: return@forEach
                            val lon = s.lon ?: return@forEach
                            add(lat to lon)
                        }
                        remotePins.forEach { add(it.lat to it.lon) }
                    }
                    if (allPts.isEmpty()) {
                        Text(
                            text = if (hasApi) "Tap Sync to load potholes from your configured API." else "No GPS-pinned jolts or manual pothole marks yet. Open deargormint.com/map for India's public map.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        )
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                            val minLat = allPts.minOf { it.first }
                            val maxLat = allPts.maxOf { it.first }
                            val minLon = allPts.minOf { it.second }
                            val maxLon = allPts.maxOf { it.second }
                            val latSpan = max(maxLat - minLat, 0.01)
                            val lonSpan = max(maxLon - minLon, 0.01)
                            fun toPt(lat: Double, lon: Double): Offset = Offset(
                                ((lon - minLon) / lonSpan).toFloat() * size.width,
                                (1f - ((lat - minLat) / latSpan).toFloat()) * size.height,
                            )
                            remotePins.forEach { p ->
                                val c = when (p.status) {
                                    PotholeMapStatus.STALE -> Color.Gray
                                    PotholeMapStatus.FIXED -> TelemetryEmerald
                                    PotholeMapStatus.CONFIRMED -> AmberWarning
                                    PotholeMapStatus.ACTIVE -> severityColor(p.maxSeverity)
                                }
                                drawCircle(c.copy(alpha = 0.85f), 6.dp.toPx(), toPt(p.lat, p.lon))
                            }
                            localPins.forEach { s ->
                                val pt = toPt(s.lat ?: 0.0, s.lon ?: 0.0)
                                drawCircle(Color.White, 6.5.dp.toPx(), pt)
                                drawCircle(severityColor(s.severity), 5.dp.toPx(), pt)
                            }
                        }
                    }
                }
            }
        }

        // Remote pins verification list (stale 7d+ verify buttons)
        remotePins.take(10).forEach { pin ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${pin.road.ifBlank { "Pothole" }} · ${pin.count} reports · ${pin.status.label}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text("${pin.authority} · ${String.format(Locale.US, "%.4f, %.4f", pin.lat, pin.lon)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onVerifyPin(pin.id, true) }) { Text("Still there", color = AmberWarning, fontSize = 11.sp) }
                    TextButton(onClick = { onVerifyPin(pin.id, false) }) { Text("Fixed", color = TelemetryEmerald, fontSize = 11.sp) }
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(
    state: DearGormintUiState,
    onDraftEmail: (DearGormintInvoice?) -> Unit,
    onDeleteInvoice: (String) -> Unit,
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // All-Time Total Hero
        Card(
            colors = CardDefaults.cardColors(containerColor = AmberWarning.copy(alpha = 0.14f)),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("ALL-TIME BUMP BILL", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = AmberWarning)
                    Text("${state.savedInvoices.size} saved rides · ${state.allTimeJolts} total jolts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("₹${state.allTimeBillRs}", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = AmberWarning)
            }
        }

        if (state.savedInvoices.isEmpty()) {
            Text(
                text = "No saved rides yet. Tap \"Save Ride Bill\" in the Bump Bill tab to build your history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            state.savedInvoices.forEach { inv ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${inv.reportId} · ₹${inv.totalBillRs}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = AmberWarning,
                            )
                            Text(
                                text = "${inv.roadName.ifBlank { inv.authorityName }} · ${String.format(Locale.US, "%.1f", inv.distanceKm)} km · ${dateFmt.format(Date(inv.createdAtMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${inv.minorCount} minor · ${inv.majorCount} major · ${inv.severeCount} severe · ${inv.authorityName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onDraftEmail(inv) }) {
                            Icon(Icons.Filled.Email, contentDescription = "Draft email", tint = OfficialCyan)
                        }
                        IconButton(onClick = { onDeleteInvoice(inv.reportId) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete invoice", tint = CrimsonRedline)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditsAndApiTab(
    state: DearGormintUiState,
    onSetSharingEnabled: (Boolean) -> Unit,
    onSaveApiBaseUrl: (String) -> Unit,
    onSyncRemote: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var apiInput by remember(state.config.apiBaseUrl) { mutableStateOf(state.config.apiBaseUrl) }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Privacy & Opt-In Sharing
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = TelemetryEmerald)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Anonymous Pothole Sharing (Opt-In)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Rides stay on your device by default. When turned ON with an API backend URL configured, only anonymous jolt coordinates, intensity, and mark photos you choose are shared.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.config.anonymousSharingEnabled,
                    onCheckedChange = onSetSharingEnabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = TelemetryEmerald, checkedThumbColor = Color.White),
                )
            }
        }

        // Optional API.md v1 Base URL
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Optional Dear Gormint API v1 URL", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "Leave blank to use offline authority directory (v${state.directoryVersion}) + deargormint.com/map browser handoff. Configure only if running or connecting to a Dear Gormint API.md v1 server.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = apiInput,
                    onValueChange = { apiInput = it },
                    placeholder = { Text("https://your-deargormint-api.example") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSaveApiBaseUrl(apiInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                    ) { Text("Save URL") }
                    OutlinedButton(onClick = onSyncRemote, enabled = apiInput.trim().startsWith("http")) { Text("Test & Sync") }
                }
            }
        }

        // Safety & Satire Disclaimer
        Card(colors = CardDefaults.cardColors(containerColor = AmberWarning.copy(alpha = 0.12f)), shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                    Text("Safety & Disclaimer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = AmberWarning)
                }
                Text(
                    text = "Use a secure, vibration-dampening mount and touch the phone only when stopped.\n\nDear Gormint (Dear Government) is satire and is not affiliated with, endorsed by, or connected to any government body. Amounts are humorous estimates, not real claims. Phone sensors detect road impacts; confirming a pothole needs a visual check.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Credit & Open-Source Links
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(14.dp)) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Credit & Open Source (MIT)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(
                    text = "Original concept inspired by Pankaj Tanwar (@the2ndfloorguy), whose viral December 2026 ride logged 14 jolts and a ₹970 bill on a 10.4 km office commute. Offline authority directory bundled from aieduservices/dear-gormint-web (MIT, v${state.directoryVersion}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "deargormint.com" to DearGormintRates.WEBSITE_URL,
                        "Original Repo" to DearGormintRates.ORIGINAL_GITHUB_URL,
                        "@the2ndfloorguy" to DearGormintRates.ORIGINAL_X_URL,
                        "Android Repo" to DearGormintRates.ANDROID_GITHUB_URL,
                        "Web/Map Repo" to DearGormintRates.WEB_GITHUB_URL,
                    ).forEach { (label, url) ->
                        OutlinedButton(onClick = { onOpenUrl(url) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                            Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(label, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JoltIntensityBarChart(spots: List<DearGormintJoltSpot>, modifier: Modifier = Modifier) {
    val shown = spots.takeLast(40)
    val maxG = (shown.maxOfOrNull { it.peakG } ?: 1f).coerceAtLeast(1f)
    Canvas(modifier = modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF0E141B)).padding(6.dp)) {
        val barSlot = size.width / shown.size.coerceAtLeast(1)
        val barW = (barSlot * 0.72f).coerceAtLeast(3f)
        shown.forEachIndexed { idx, s ->
            val h = ((s.peakG / maxG) * (size.height * 0.88f)).coerceAtLeast(4f)
            val x = idx * barSlot + (barSlot - barW) * 0.5f
            drawRoundRect(
                color = severityColor(s.severity),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(3f, 3f),
            )
        }
    }
}

@Composable
private fun BillLineRow(label: String, qty: String, amount: String, accent: Color) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(qty, style = MaterialTheme.typography.labelMedium, color = accent, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
        Text(amount, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = accent, modifier = Modifier.width(72.dp), textAlign = TextAlign.End)
    }
}

@Composable
private fun MarkPotholeDialog(
    onSubmit: (String, JoltSeverity) -> Unit,
    onDismiss: () -> Unit,
) {
    var note by remember { mutableStateOf("") }
    var sev by remember { mutableStateOf(JoltSeverity.MAJOR) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mark Pothole & Snap Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Capture a crater spot at your current GPS location (camera opens next).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    JoltSeverity.entries.forEach { s ->
                        FilterChip(
                            selected = sev == s,
                            onClick = { sev = s },
                            label = { Text("${s.label} ₹${s.rateRs}", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = severityColor(s).copy(alpha = 0.25f)),
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("e.g., deep crater, left lane") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(note, sev) }, colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline)) {
                Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Mark & Photo")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun severityColor(sev: JoltSeverity): Color = when (sev) {
    JoltSeverity.MINOR -> OfficialCyan
    JoltSeverity.MAJOR -> AmberWarning
    JoltSeverity.SEVERE -> CrimsonRedline
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
