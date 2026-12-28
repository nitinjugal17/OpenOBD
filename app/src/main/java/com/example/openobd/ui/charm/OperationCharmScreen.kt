package com.example.openobd.ui.charm

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.charm.CharmLinkEntry
import com.example.openobd.domain.charm.CharmUiState
import com.example.openobd.domain.charm.OperationCharmParser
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OperationCharmScreen(
    uiState: CharmUiState,
    vehicleLabel: String,
    topDtcCode: String,
    onAutoFetch: (Boolean) -> Unit,
    onSelectMake: (String) -> Unit,
    onSelectYear: (Int) -> Unit,
    onSelectTrim: (CharmLinkEntry) -> Unit,
    onOpenDocument: (CharmLinkEntry, Boolean) -> Unit,
    onCloseDocument: () -> Unit,
    onSaveDocToManuals: (String, String) -> Unit,
    onClearCache: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenVault: () -> Unit = {},
    onOpenImageInVault: (String, String) -> Unit = { _, _ -> },
    onLoadMoreDiagrams: () -> Unit = {},
    onSelectArchiveSource: (com.example.openobd.domain.charm.ManualArchiveSource) -> Unit = {},
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var showMakePicker by remember { mutableStateOf(false) }

    BackHandler {
        if (uiState.selectedDoc != null) onCloseDocument() else onClose()
    }

    Surface(modifier = modifier.fillMaxSize().testTag("charm_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = { if (uiState.selectedDoc != null) onCloseDocument() else onClose() },
                            modifier = Modifier.testTag("charm_back_btn"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "LEMON & CHARM Manuals",
                                color = PureWhite,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "lemon-manuals.la (1960–2025) + charm.li (1982–2014) · Wiring & Offline Cache",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onAutoFetch(true) }, enabled = !uiState.isLoading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = OfficialCyan)
                        }
                    }
                    if (uiState.isLoading || uiState.isLoadingDoc) {
                        LinearProgressIndicator(color = OfficialCyan, trackColor = HairlineDivider, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            val doc = uiState.selectedDoc
            if (doc != null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        CharmCard(doc.title) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (doc.isFromCache) CharmPill("OFFLINE CACHED", AmberWarning) else CharmPill("FETCHED", TelemetryEmerald)
                                if (doc.vehicleLabel.isNotBlank()) CharmPill(doc.vehicleLabel, OfficialCyan)
                                if (doc.hasDiagrams) CharmPill("HAS DIAGRAMS", AmberWarning)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { onSaveDocToManuals(doc.title, "# ${doc.title}\nSource: ${doc.absoluteUrl}\n\n${doc.textContent}") },
                                    colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF041016)),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save Offline", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText(doc.title, doc.textContent))
                                    onShowMessage("Copied document text.")
                                }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy", color = PureWhite, fontSize = 10.sp)
                                }
                                OutlinedButton(onClick = { onOpenExternalUrl(doc.absoluteUrl) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (doc.hasDiagrams) "View Diagrams" else "Open Web", color = OfficialCyan, fontSize = 10.sp)
                                }
                            }
                            if (doc.hasDiagrams) {
                                Text(
                                    if (doc.localDiagramPaths.isNotEmpty()) {
                                        "Cached ${doc.localDiagramPaths.size}/${doc.diagramImageUrls.size} wiring diagram(s) offline — tap any image to zoom."
                                    } else {
                                        "Tip: This page includes diagrams — tap Load Diagrams or View Diagrams in browser."
                                    },
                                    color = if (doc.localDiagramPaths.isNotEmpty()) TelemetryEmerald else AmberWarning,
                                    fontSize = 10.sp,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (doc.diagramImageUrls.size > doc.localDiagramPaths.size) {
                                        OutlinedButton(onClick = onLoadMoreDiagrams, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                                            Text("Cache Diagrams (${doc.diagramImageUrls.size - doc.localDiagramPaths.size} more)", color = AmberWarning, fontSize = 10.sp)
                                        }
                                    }
                                    OutlinedButton(onClick = onOpenVault, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                                        Text("Open Asset Vault", color = OfficialCyan, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (doc.localDiagramPaths.isNotEmpty()) {
                        items(doc.localDiagramPaths.mapIndexed { idx, p -> idx to p }, key = { "diag_${it.second}" }) { (idx, path) ->
                            val imgFile = remember(path) { java.io.File(path) }
                            com.example.openobd.ui.vault.InlineCachedImageCard(
                                title = "${doc.title} — Diagram ${idx + 1} (Offline Cached)",
                                file = imgFile,
                                onOpenFullscreen = { onOpenImageInVault(path, "${doc.title} — Diagram ${idx + 1}") },
                            )
                        }
                    }
                    if (doc.subLinks.isNotEmpty()) {
                        item {
                            CharmCard("Sub-Sections (${doc.subLinks.size})") {
                                doc.subLinks.take(30).forEach { sub ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenDocument(sub, false) }.padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("› ${sub.title}", color = OfficialCyan, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    if (doc.textContent.isNotBlank()) {
                        item {
                            CharmCard("Document Text") {
                                Text(doc.textContent, color = PureWhite, fontSize = 11.sp, lineHeight = 16.sp)
                            }
                        }
                    }
                }
            } else {
                val match = uiState.match
                val filtered = remember(match?.repairEntries, searchQuery) {
                    OperationCharmParser.filterRepairEntries(match?.repairEntries.orEmpty(), searchQuery, limit = 80)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        CharmCard("Auto-Fetch Vehicle Manual") {
                            Text(
                                "Vehicle: ${vehicleLabel.ifBlank { "Set profile or connect OBD" }}",
                                color = PureWhite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                com.example.openobd.domain.charm.ManualArchiveSource.entries.forEach { src ->
                                    FilterChip(
                                        selected = uiState.archiveSource == src,
                                        onClick = { onSelectArchiveSource(src) },
                                        label = { Text(src.label, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
                                            selectedLabelColor = OfficialCyan,
                                            containerColor = ElevatedPanel,
                                            labelColor = PureWhite,
                                        ),
                                    )
                                }
                            }
                            if (uiState.statusText.isNotBlank() && uiState.isLoading) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = OfficialCyan)
                                    Text(uiState.statusText, color = OfficialCyan, fontSize = 10.sp)
                                }
                            }
                            if (match != null) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (match.isFromCache) CharmPill("OFFLINE CACHED", AmberWarning) else CharmPill("ONLINE FETCH", TelemetryEmerald)
                                    CharmPill(match.sourceSite.uppercase(java.util.Locale.US), OfficialCyan)
                                    if (match.matchedMake.isNotBlank()) CharmPill(match.matchedMake, OfficialCyan)
                                    match.matchedYear?.let { CharmPill(if (match.isExactYear) "MY $it EXACT" else "CLOSEST MY $it", if (match.isExactYear) TelemetryEmerald else AmberWarning) }
                                    if (match.repairEntries.isNotEmpty()) CharmPill("${match.repairEntries.size} SECTIONS", OfficialCyan)
                                }
                                if (match.coverageNote.isNotBlank()) {
                                    Text(match.coverageNote, color = if (match.isExactYear) SteelSilver else AmberWarning, fontSize = 10.sp)
                                }
                            }
                            uiState.error?.let { err ->
                                Text(err, color = CrimsonRedline, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { onAutoFetch(false) },
                                    enabled = !uiState.isLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("charm_autofetch_btn"),
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Auto-Fetch", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = { onOpenExternalUrl(match?.matchedTrimUrl?.ifBlank { match.sourceBaseUrl } ?: OperationCharmParser.LEMON_URL) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                                    Text(if (match != null && match.sourceSite.isNotBlank()) "Open ${match.sourceSite}" else "Open Web", color = PureWhite, fontSize = 10.sp)
                                }
                                if (!match?.partsAndLaborUrl.isNullOrBlank()) {
                                    OutlinedButton(onClick = { onOpenExternalUrl(match.partsAndLaborUrl) }, border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.7f)), shape = RoundedCornerShape(8.dp)) {
                                        Text("Parts & Labor", color = OfficialCyan, fontSize = 10.sp)
                                    }
                                }
                                OutlinedButton(onClick = { onOpenExternalUrl(OperationCharmParser.LEMON_URL) }, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(8.dp)) {
                                    Text("LEMON (to 2025)", color = AmberWarning, fontSize = 10.sp)
                                }
                                if (match != null && match.matchedMake.isNotBlank() && match.availableMakes.isNotEmpty()) {
                                    OutlinedButton(onClick = { showMakePicker = !showMakePicker }, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(8.dp)) {
                                        Text(if (showMakePicker) "Hide Makes" else "Change Make", color = SteelSilver, fontSize = 10.sp)
                                    }
                                }
                                if (uiState.cachedDocs.isNotEmpty()) {
                                    OutlinedButton(onClick = onClearCache, border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.6f)), shape = RoundedCornerShape(8.dp)) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear (${uiState.cachedDocs.size})", color = CrimsonRedline, fontSize = 10.sp)
                                    }
                                }
                            }
                            Text(
                                "Notice: LEMON (1960–2025) & Operation CHARM (1982–2014) are independent US/CA Right-to-Repair archives. OpenOBD AI fetches single pages politely on demand and caches them offline.",
                                color = GunmetalMuted,
                                fontSize = 9.sp,
                            )
                        }
                    }

                    if (match != null && match.availableTrims.size > 1) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("SELECT ENGINE / TRIM (${match.availableTrims.size})", color = OfficialCyan, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    match.availableTrims.take(30).forEach { trim ->
                                        FilterChip(
                                            selected = trim.absoluteUrl == match.matchedTrimUrl,
                                            onClick = { onSelectTrim(trim) },
                                            label = { Text(trim.title, fontSize = 10.sp, maxLines = 1) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan, containerColor = ElevatedPanel, labelColor = PureWhite),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (match != null && match.availableYears.isNotEmpty() && !match.isExactYear) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("SWITCH MODEL YEAR (${match.matchedMake})", color = GunmetalMuted, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    match.availableYears.take(15).forEach { y ->
                                        FilterChip(
                                            selected = y == match.matchedYear,
                                            onClick = { onSelectYear(y) },
                                            label = { Text(y.toString(), fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AmberWarning.copy(alpha = 0.2f), selectedLabelColor = AmberWarning, containerColor = ElevatedPanel, labelColor = PureWhite),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (match != null && (match.matchedMake.isBlank() || showMakePicker) && match.availableMakes.isNotEmpty()) {
                        item {
                            CharmCard("Pick a Make in Operation CHARM") {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    match.availableMakes.take(45).forEach { mk ->
                                        OutlinedButton(onClick = { showMakePicker = false; onSelectMake(mk.title) }, border = BorderStroke(1.dp, HairlineDivider), shape = RoundedCornerShape(8.dp)) {
                                            Text(mk.title, color = PureWhite, fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.cachedDocs.isNotEmpty()) {
                        item {
                            Text("SAVED OFFLINE DOCS (${uiState.cachedDocs.size})", color = AmberWarning, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                        items(uiState.cachedDocs.take(5), key = { "c_${it.absoluteUrl}" }) { cd ->
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onOpenDocument(CharmLinkEntry(cd.title, cd.absoluteUrl), false)
                                },
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cd.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(cd.vehicleLabel, color = GunmetalMuted, fontSize = 10.sp)
                                    }
                                    CharmPill("CACHED", AmberWarning)
                                }
                            }
                        }
                    }

                    if (match != null && match.repairEntries.isNotEmpty()) {
                        item {
                            val quickTerms = remember(topDtcCode) {
                                buildList {
                                    if (topDtcCode.isNotBlank()) add(topDtcCode)
                                    addAll(listOf("DTC", "Wiring", "Engine", "Charging", "Brakes", "Torque"))
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search DTC, wiring, torque, starter, brakes...", fontSize = 11.sp) },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp)) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = OfficialCyan,
                                        unfocusedBorderColor = HairlineDivider,
                                        focusedTextColor = PureWhite,
                                        unfocusedTextColor = PureWhite,
                                        cursorColor = OfficialCyan,
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("charm_search_input"),
                                )
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = searchQuery.isBlank(),
                                        onClick = { searchQuery = "" },
                                        label = { Text("All", fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan, containerColor = ElevatedPanel, labelColor = PureWhite),
                                    )
                                    quickTerms.forEach { term ->
                                        FilterChip(
                                            selected = searchQuery.equals(term, ignoreCase = true),
                                            onClick = { searchQuery = if (searchQuery.equals(term, ignoreCase = true)) "" else term },
                                            label = { Text(term, fontSize = 10.sp) },
                                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan, containerColor = ElevatedPanel, labelColor = PureWhite),
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            Text("REPAIR & DIAGNOSIS SECTIONS (${filtered.size}/${match.repairEntries.size})", color = OfficialCyan, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                        items(filtered, key = { it.absoluteUrl }) { entry ->
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                                modifier = Modifier.fillMaxWidth().clickable { onOpenDocument(entry, false) },
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(entry.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (entry.categoryPath.isNotBlank()) {
                                        Text(entry.categoryPath, color = GunmetalMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharmCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            content()
        }
    }
}

@Composable
private fun CharmPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
