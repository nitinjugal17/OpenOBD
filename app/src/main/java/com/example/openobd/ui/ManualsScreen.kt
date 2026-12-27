package com.example.openobd.ui

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.serialization.json.Json
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.openobd.data.local.ScanHistoryEntity
import com.example.openobd.domain.manual.ManualCitation
import com.example.openobd.domain.manual.ManualDocumentInfo
import com.example.openobd.domain.manual.OfficialLookupLinks
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DtcRecord
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.GroundingVerificationMode
import com.example.openobd.domain.ai.OfficialVerificationReport
import com.example.openobd.domain.ai.OfficialVerificationState
import com.example.openobd.ui.components.EmptyStateCard
import com.example.openobd.ui.components.OfficialGroundingCard
import com.example.openobd.ui.components.SectionHeader
import com.example.openobd.ui.components.StatusPill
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ManualsScreen(
    vehicleProfile: VehicleProfile,
    documents: List<ManualDocumentInfo>,
    searchResults: List<ManualCitation>,
    manualImportStatus: String?,
    scanHistory: List<ScanHistoryEntity>,
    activeDtcs: List<DtcRecord>,
    specVerificationState: OfficialVerificationState = OfficialVerificationState.Idle,
    activeAiBackend: ActiveAiBackend = ActiveAiBackend.UNAVAILABLE,
    onVerifySpecOrDtc: (String, GroundingVerificationMode) -> Unit = { _, _ -> },
    onShareVerificationReport: (OfficialVerificationReport) -> Unit = {},
    onCopiedFeedback: (String) -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onSaveProfile: (VehicleProfile) -> Unit,
    onImportManual: (Uri) -> Unit,
    onDeleteManual: (Long) -> Unit,
    onSearchManuals: (String) -> Unit,
    onDeleteScan: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val historyJson = remember { Json { ignoreUnknownKeys = true } }
    var selectedSubTab by remember { mutableIntStateOf(0) }

    var year by remember(vehicleProfile.year) { mutableStateOf(vehicleProfile.year) }
    var make by remember(vehicleProfile.make) { mutableStateOf(vehicleProfile.make) }
    var model by remember(vehicleProfile.model) { mutableStateOf(vehicleProfile.model) }
    var engine by remember(vehicleProfile.engine) { mutableStateOf(vehicleProfile.engine) }
    var vin by remember(vehicleProfile.vin) { mutableStateOf(vehicleProfile.vin) }
    var searchQuery by remember { mutableStateOf("") }
    var verifyQuery by remember { mutableStateOf("") }
    var verifyMode by remember { mutableStateOf(GroundingVerificationMode.TECH_SPEC) }
    var manualPendingDelete by remember { mutableStateOf<ManualDocumentInfo?>(null) }
    var scanPendingDelete by remember { mutableStateOf<ScanHistoryEntity?>(null) }
    val isProfileDirty = year.trim() != vehicleProfile.year.trim() ||
        make.trim() != vehicleProfile.make.trim() ||
        model.trim() != vehicleProfile.model.trim() ||
        engine.trim() != vehicleProfile.engine.trim() ||
        vin.trim() != vehicleProfile.vin.trim()
    val isImportError = manualImportStatus?.startsWith("ERROR:") == true
    val importMessage = manualImportStatus?.removePrefix("ERROR:")?.trim().orEmpty()

    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            onImportManual(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text("MANUALS & HISTORY", style = MaterialTheme.typography.headlineLarge, color = PureWhite)
            Text(
                "Upload service PDFs for exact page citations & browse saved DTC scans",
                style = MaterialTheme.typography.bodySmall,
                color = GunmetalMuted,
            )
        }

        PrimaryTabRow(
            selectedTabIndex = selectedSubTab,
            containerColor = CarbonSurface,
            contentColor = CrimsonRedline,
        ) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                text = { Text("Manuals & Vehicle") },
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                text = { Text("Scan History (${scanHistory.size})") },
            )
        }

        if (selectedSubTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Vehicle Profile Card
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.DirectionsCar, null, tint = CrimsonRedline)
                                Text("VEHICLE PROFILE", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = year,
                                    onValueChange = { year = it.take(4) },
                                    label = { Text("Year") },
                                    singleLine = true,
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier.weight(0.8f),
                                )
                                OutlinedTextField(
                                    value = make,
                                    onValueChange = { make = it },
                                    label = { Text("Make") },
                                    singleLine = true,
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier.weight(1.2f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = model,
                                    onValueChange = { model = it },
                                    label = { Text("Model") },
                                    singleLine = true,
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier.weight(1.2f),
                                )
                                OutlinedTextField(
                                    value = engine,
                                    onValueChange = { engine = it },
                                    label = { Text("Engine") },
                                    singleLine = true,
                                    colors = openObdTextFieldColors(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            OutlinedTextField(
                                value = vin,
                                onValueChange = { vin = it.uppercase().take(17) },
                                label = { Text("VIN (optional — enables recall lookup)") },
                                singleLine = true,
                                colors = openObdTextFieldColors(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    onSaveProfile(
                                        vehicleProfile.copy(
                                            id = 1L,
                                            year = year.trim(),
                                            make = make.trim(),
                                            model = model.trim(),
                                            engine = engine.trim(),
                                            vin = vin.trim().uppercase(Locale.US),
                                        )
                                    )
                                },
                                enabled = isProfileDirty,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonRedline,
                                    disabledContainerColor = ElevatedPanel,
                                    disabledContentColor = GunmetalMuted,
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_vehicle_profile_button"),
                            ) {
                                Text(if (isProfileDirty) "Save Vehicle Profile" else "Vehicle Profile Saved", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Import Technical Manual
                item {
                    SectionHeader(
                        title = "Technical Document Library",
                        subtitle = "PDF, TXT, MD, or CSV — indexed locally for offline & cloud AI citations",
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            docPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "text/markdown",
                                    "text/x-markdown",
                                    "text/csv",
                                    "text/comma-separated-values",
                                )
                            )
                        },
                        enabled = manualImportStatus == null || isImportError,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_manual_button"),
                    ) {
                        Icon(Icons.Filled.UploadFile, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import Service Manual / Parts Spec", fontWeight = FontWeight.Bold)
                    }
                    AnimatedVisibility(visible = manualImportStatus != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = importMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isImportError) CrimsonRedline else TelemetryEmerald,
                            )
                            if (!isImportError) {
                                LinearProgressIndicator(
                                    color = TelemetryEmerald,
                                    trackColor = HairlineDivider,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                if (documents.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            title = "No Manuals Uploaded Yet",
                            description = "Upload your factory service manual, wiring PDF, or torque spec sheet so OpenOBD AI can cite exact pages & OEM part numbers before falling back to official websites.",
                            accent = TelemetryEmerald,
                        )
                    }
                } else {
                    items(documents, key = { it.id }) { doc ->
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.4f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Filled.Description, null, tint = TelemetryEmerald)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(doc.title, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val sizeLabel = if (doc.sizeBytes > 0L) {
                                        if (doc.sizeBytes >= 1024L * 1024L) " · %.1f MB".format(Locale.US, doc.sizeBytes / (1024.0 * 1024.0))
                                        else " · ${(doc.sizeBytes / 1024L).coerceAtLeast(1L)} KB"
                                    } else ""
                                    Text("${doc.pageCount} pages · ${doc.chunkCount} indexed sections$sizeLabel", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                }
                                IconButton(onClick = { manualPendingDelete = doc }) {
                                    Icon(Icons.Filled.Delete, "Remove manual", tint = SteelSilver)
                                }
                            }
                        }
                    }

                    // Search preview inside uploaded manuals
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    onSearchManuals(it)
                                },
                                label = { Text("Search manuals (DTC, torque, Nm, O2, part)…") },
                                leadingIcon = { Icon(Icons.Filled.Search, null, tint = GunmetalMuted) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = {
                                            searchQuery = ""
                                            onSearchManuals("")
                                        }) {
                                            Icon(Icons.Filled.Close, "Clear search", tint = SteelSilver)
                                        }
                                    }
                                },
                                singleLine = true,
                                colors = openObdTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manual_search_input"),
                            )
                        }
                    }

                    if (searchQuery.isNotBlank() && searchResults.isEmpty()) {
                        item {
                            Surface(
                                color = ElevatedPanel,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HairlineDivider),
                                modifier = Modifier.fillMaxWidth().testTag("manual_search_empty"),
                            ) {
                                Text(
                                    text = "No matches found for \"${searchQuery.trim()}\" in your ${documents.size} uploaded manual(s). Try a shorter term, DTC code (e.g. P0171), or unit (e.g. Nm, O2, fuse).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSilver,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    items(searchResults) { hit ->
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StatusPill(label = "${hit.documentTitle} · p.${hit.pageNumber}", color = TelemetryEmerald, dot = false)
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString("${hit.documentTitle} (p.${hit.pageNumber}):\n${hit.excerpt}"))
                                            onCopiedFeedback("Copied excerpt from p.${hit.pageNumber}")
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, "Copy manual excerpt", tint = SteelSilver, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(hit.excerpt, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                            }
                        }
                    }
                }

                // Live Gemini Google Search Grounding Verifier for Technical Specs & DTCs
                item {
                    Spacer(Modifier.height(6.dp))
                    SectionHeader(
                        title = "Verify Specs & DTCs Online",
                        subtitle = "Live Gemini Google Search grounding against official OEM & NHTSA portals",
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manuals_grounding_verifier_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilterChip(
                                    selected = verifyMode == GroundingVerificationMode.TECH_SPEC,
                                    onClick = { verifyMode = GroundingVerificationMode.TECH_SPEC },
                                    label = { Text("Technical Spec") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                        selectedLabelColor = OfficialCyan,
                                        containerColor = ElevatedPanel,
                                        labelColor = SteelSilver,
                                    ),
                                    modifier = Modifier.testTag("grounding_mode_spec"),
                                )
                                FilterChip(
                                    selected = verifyMode == GroundingVerificationMode.DTC,
                                    onClick = { verifyMode = GroundingVerificationMode.DTC },
                                    label = { Text("DTC Code") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                        selectedLabelColor = TelemetryEmerald,
                                        containerColor = ElevatedPanel,
                                        labelColor = SteelSilver,
                                    ),
                                    modifier = Modifier.testTag("grounding_mode_dtc"),
                                )
                            }

                            OutlinedTextField(
                                value = verifyQuery,
                                onValueChange = { verifyQuery = it },
                                label = {
                                    Text(
                                        if (verifyMode == GroundingVerificationMode.TECH_SPEC) {
                                            "Spec (e.g. oil capacity, lug nut torque, plug gap)"
                                        } else {
                                            "DTC code (e.g. P0171, P0420, P1320)"
                                        }
                                    )
                                },
                                leadingIcon = { Icon(Icons.Filled.Public, null, tint = OfficialCyan) },
                                singleLine = true,
                                colors = openObdTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("manuals_verify_query_input"),
                            )

                            val quickSuggestions = if (verifyMode == GroundingVerificationMode.TECH_SPEC) {
                                listOf(
                                    "Wheel lug nut torque spec",
                                    "Engine oil viscosity & capacity",
                                    "Spark plug OEM part & gap",
                                    "Coolant type & capacity",
                                )
                            } else {
                                buildList {
                                    activeDtcs.map { it.code }.distinct().take(2).forEach { add(it) }
                                    addAll(listOf("P0171", "P0420", "P0300"))
                                }.distinct().take(4)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                quickSuggestions.forEach { preset ->
                                    FilterChip(
                                        selected = verifyQuery.equals(preset, ignoreCase = true),
                                        onClick = {
                                            verifyQuery = preset
                                            onVerifySpecOrDtc(preset, verifyMode)
                                        },
                                        label = { Text(preset, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TelemetryEmerald.copy(alpha = 0.2f),
                                            selectedLabelColor = TelemetryEmerald,
                                            containerColor = ElevatedPanel,
                                            labelColor = SteelSilver,
                                        ),
                                    )
                                }
                            }

                            OfficialGroundingCard(
                                tagKey = "manuals_spec_verifier",
                                title = "GEMINI GOOGLE SEARCH GROUNDING",
                                description = "Verifies specs for ${vehicleProfile.displayTitle()} against official manufacturer service portals, NHTSA/EPA databases, and OEM catalogs with clickable citation links.",
                                buttonLabel = if (verifyMode == GroundingVerificationMode.TECH_SPEC) {
                                    "Verify Technical Spec"
                                } else {
                                    "Verify DTC Code"
                                },
                                state = specVerificationState,
                                activeBackend = activeAiBackend,
                                onVerify = { onVerifySpecOrDtc(verifyQuery, verifyMode) },
                                onOpenUrl = { url ->
                                    if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                                        }
                                    }
                                },
                                onShareReport = onShareVerificationReport,
                                onCopiedFeedback = onCopiedFeedback,
                                onOpenSettings = onOpenAiSettings,
                            )
                        }
                    }
                }

                // Official Website Verification Portals
                item {
                    Spacer(Modifier.height(6.dp))
                    SectionHeader(
                        title = "Official Lookup Portals",
                        subtitle = "Instant manual verification for recalls, TSBs, and OEM specs",
                    )
                    Spacer(Modifier.height(8.dp))
                    val portalDtc = if (verifyMode == GroundingVerificationMode.DTC && Regex("^[PBCU][0-9A-F]{4}$", RegexOption.IGNORE_CASE).matches(verifyQuery.trim())) {
                        verifyQuery.trim().uppercase(Locale.US)
                    } else {
                        activeDtcs.firstOrNull()?.code
                    }
                    val links = OfficialLookupLinks.buildForVehicle(vehicleProfile, portalDtc)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        links.forEach { link ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (link.url.startsWith("https://", ignoreCase = true) || link.url.startsWith("http://", ignoreCase = true)) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, link.url.toUri()))
                                            }
                                        }
                                    },
                                color = CarbonSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(link.title, style = MaterialTheme.typography.titleSmall, color = OfficialCyan)
                                        Text(link.subtitle, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                                    }
                                    Icon(Icons.Filled.OpenInNew, null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Local Scan History Tab
            val fmt = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.US) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (scanHistory.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.History,
                            title = "No Saved Scans Yet",
                            description = "Open Live → All Tools → Full Module Scan and tap 'Log to History' (or save from Live → Scan DTCs) to store snapshots locally.",
                            accent = OfficialCyan,
                        )
                    }
                } else {
                    items(scanHistory, key = { it.id }) { scan ->
                        val savedDtcs = remember(scan.dtcsJson) {
                            runCatching { historyJson.decodeFromString<List<DtcRecord>>(scan.dtcsJson) }.getOrDefault(emptyList())
                        }
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(fmt.format(Date(scan.timestampMs)), style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                        Text("${scan.vehicleLabel} · ${scan.adapterName}", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                                    }
                                    IconButton(onClick = { scanPendingDelete = scan }) {
                                        Icon(Icons.Filled.Delete, "Delete scan", tint = SteelSilver)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatusPill(
                                        label = "${scan.dtcCount} DTC(s)",
                                        color = if (scan.dtcCount > 0) CrimsonRedline else TelemetryEmerald,
                                    )
                                    StatusPill(
                                        label = "${scan.anomalyCount} Alert(s)",
                                        color = if (scan.anomalyCount > 0) com.example.ui.theme.AmberWarning else TelemetryEmerald,
                                    )
                                }
                                if (savedDtcs.isNotEmpty()) {
                                    Text(
                                        text = savedDtcs.joinToString(" · ") { "${it.code} (${it.description.take(36)})" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CrimsonRedline,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (scan.anomaliesSummary.isNotBlank()) {
                                    Text(scan.anomaliesSummary, style = MaterialTheme.typography.bodySmall, color = SteelSilver)
                                }
                                if (scan.trendSummaryText.isNotBlank()) {
                                    Text(
                                        scan.trendSummaryText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GunmetalMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    manualPendingDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { manualPendingDelete = null },
            containerColor = CarbonSurface,
            title = { Text("Remove Manual?", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = { Text("Permanently remove \"${doc.title}\" (${doc.pageCount} pages, ${doc.chunkCount} indexed sections) from local storage?", color = SteelSilver) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteManual(doc.id)
                    manualPendingDelete = null
                }) { Text("Remove", color = CrimsonRedline, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { manualPendingDelete = null }) { Text("Cancel", color = SteelSilver) }
            },
        )
    }

    scanPendingDelete?.let { scan ->
        AlertDialog(
            onDismissRequest = { scanPendingDelete = null },
            containerColor = CarbonSurface,
            title = { Text("Delete Saved Scan?", color = PureWhite, fontWeight = FontWeight.Bold) },
            text = { Text("Delete the scan snapshot for ${scan.vehicleLabel} (${scan.dtcCount} DTC(s))?", color = SteelSilver) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteScan(scan.id)
                    scanPendingDelete = null
                }) { Text("Delete", color = CrimsonRedline, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { scanPendingDelete = null }) { Text("Cancel", color = SteelSilver) }
            },
        )
    }
}
