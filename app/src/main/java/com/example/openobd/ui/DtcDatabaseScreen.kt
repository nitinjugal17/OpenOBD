package com.example.openobd.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.DtcAiAdvisorState
import com.example.openobd.domain.ai.DtcAiRepairAdvice
import com.example.openobd.domain.ai.OfficialVerificationReport
import com.example.openobd.domain.ai.OfficialVerificationState
import com.example.openobd.domain.obd.DtcCategory
import com.example.openobd.domain.obd.DtcCodeStructure
import com.example.openobd.domain.obd.DtcDatabase
import com.example.openobd.domain.obd.DtcEntry
import com.example.openobd.domain.obd.DtcManufacturer
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.DtcScope
import com.example.openobd.domain.obd.DtcSeverity
import com.example.openobd.ui.components.DtcAiAdvisorCard
import com.example.openobd.ui.components.OfficialGroundingCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver
import com.example.ui.theme.TelemetryEmerald

private enum class DtcPrimaryFilter(val label: String) {
    ALL("All"),
    GENERIC("Generic (SAE)"),
    OEM("OEM / P1xxx"),
    POWERTRAIN("Powertrain"),
    OTHER_BUS("C/B/U Codes"),
    SAVED("Saved"),
}

@Composable
fun DtcDatabaseScreen(
    initialQuery: String = "",
    activeDtcs: List<DtcRecord> = emptyList(),
    bookmarkedCodes: Set<String> = emptySet(),
    aiAdviceMap: Map<String, DtcAiAdvisorState> = emptyMap(),
    verificationMap: Map<String, OfficialVerificationState> = emptyMap(),
    activeAiBackend: ActiveAiBackend = ActiveAiBackend.UNAVAILABLE,
    onRequestAiAdviceForEntry: (DtcEntry) -> Unit = {},
    onRequestAiAdviceForStructure: (DtcCodeStructure) -> Unit = {},
    onVerifyEntryOfficial: (DtcEntry) -> Unit = {},
    onVerifyStructureOfficial: (DtcCodeStructure) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onShareVerificationReport: (OfficialVerificationReport) -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onOpenHondaSuite: (String) -> Unit = {},
    onOpenCaruspexDtc: (String) -> Unit = {},
    onOpenMotorsportDtc: (String) -> Unit = {},
    onOpenMechObdium: (String) -> Unit = {},
    onToggleBookmark: (String) -> Unit,
    onShareEntry: (DtcEntry, DtcAiRepairAdvice?) -> Unit,
    onAskAi: (String, String) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val clipboard = LocalClipboardManager.current
    val dbStats = remember { DtcDatabase.stats }

    var query by remember { mutableStateOf(initialQuery) }
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) query = initialQuery
    }
    var primaryFilter by remember { mutableStateOf(DtcPrimaryFilter.ALL) }
    var selectedMake by remember { mutableStateOf<DtcManufacturer?>(null) }
    var selectedSeverity by remember { mutableStateOf<DtcSeverity?>(null) }

    val results = remember(query, primaryFilter, selectedMake, selectedSeverity, bookmarkedCodes) {
        val scopeFilter = when (primaryFilter) {
            DtcPrimaryFilter.GENERIC -> DtcScope.GENERIC
            DtcPrimaryFilter.OEM -> DtcScope.MANUFACTURER
            else -> null
        }
        val categoryFilter = when (primaryFilter) {
            DtcPrimaryFilter.POWERTRAIN -> DtcCategory.POWERTRAIN
            else -> null
        }
        val onlyCodes = if (primaryFilter == DtcPrimaryFilter.SAVED) bookmarkedCodes else null
        val base = DtcDatabase.search(
            query = query,
            scopeFilter = scopeFilter,
            categoryFilter = categoryFilter,
            manufacturerFilter = selectedMake,
            severityFilter = selectedSeverity,
            onlyCodes = onlyCodes,
        )
        if (primaryFilter == DtcPrimaryFilter.OTHER_BUS) {
            base.filter { it.category != DtcCategory.POWERTRAIN }
        } else {
            base
        }
    }

    val decodedStructure = remember(query) { DtcDatabase.decodeStructure(query) }
    val showStructureCard = decodedStructure != null && (results.isEmpty() || DtcDatabase.isValidDtcCode(query))

    val activeCodesDistinct = remember(activeDtcs) {
        activeDtcs.map { it.code.uppercase() }.distinct()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("dtc_database_screen"),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("dtc_db_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PureWhite,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DTC CODE DATABASE",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${dbStats.totalEntries} codes · ${dbStats.manufacturersCovered} OEM makes · 100% Offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                color = TelemetryEmerald.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.padding(end = 10.dp),
            ) {
                Text(
                    text = "OFFLINE",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = TelemetryEmerald,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HairlineDivider),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Stats strip + Search input card
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DtcStatTile("TOTAL", dbStats.totalEntries.toString(), OfficialCyan, Modifier.weight(1f))
                            DtcStatTile("SAE GEN", dbStats.genericCount.toString(), TelemetryEmerald, Modifier.weight(1f))
                            DtcStatTile("OEM P1", dbStats.manufacturerCount.toString(), AmberWarning, Modifier.weight(1f))
                            DtcStatTile("MAKES", dbStats.manufacturersCovered.toString(), SteelSilver, Modifier.weight(1f))
                        }

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = {
                                Text(
                                    "Code (P0171, 1320), symptom, or make…",
                                    color = GunmetalMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan)
                            },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(
                                        onClick = { query = "" },
                                        modifier = Modifier.testTag("dtc_db_clear_search"),
                                    ) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear search", tint = SteelSilver)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = OfficialCyan,
                                unfocusedBorderColor = HairlineDivider,
                                focusedTextColor = PureWhite,
                                unfocusedTextColor = PureWhite,
                                focusedContainerColor = ElevatedPanel,
                                unfocusedContainerColor = ElevatedPanel,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dtc_db_search_input"),
                        )

                        OutlinedButton(
                            onClick = { onOpenHondaSuite(query) },
                            border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dtc_db_open_honda_suite"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MenuBook,
                                contentDescription = null,
                                tint = CrimsonRedline,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Search 36,000 Honda / Acura HDS Codes (Offline)",
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = { onOpenCaruspexDtc(query) },
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dtc_db_open_caruspex"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = OfficialCyan,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Caruspex Safety & Triage: 16,121 DTCs (Offline)",
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        OutlinedButton(
                            onClick = { onOpenMechObdium(query) },
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dtc_db_open_mech_obdium"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = TelemetryEmerald,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Open-Mechanic & OBDium: 4,730 DTCs + 127 GME PIDs",
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Button(
                            onClick = { onOpenMotorsportDtc(query) },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dtc_db_open_race_engineer"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = ObsidianBlack,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Race Engineer Analyzer (AI + All 4 Libs)",
                                color = ObsidianBlack,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (activeCodesDistinct.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "ACTIVE ON VEHICLE — TAP TO LOOK UP",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                    ),
                                    color = CrimsonRedline,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    activeCodesDistinct.forEach { code ->
                                        FilterChip(
                                            selected = query.equals(code, ignoreCase = true),
                                            onClick = {
                                                query = code
                                                primaryFilter = DtcPrimaryFilter.ALL
                                                selectedMake = null
                                                selectedSeverity = null
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Filled.Warning,
                                                    contentDescription = null,
                                                    tint = CrimsonRedline,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            },
                                            label = {
                                                Text(
                                                    code,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = CrimsonRedline.copy(alpha = 0.14f),
                                                labelColor = PureWhite,
                                                selectedContainerColor = CrimsonRedline.copy(alpha = 0.28f),
                                                selectedLabelColor = PureWhite,
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = query.equals(code, ignoreCase = true),
                                                borderColor = CrimsonRedline.copy(alpha = 0.6f),
                                                selectedBorderColor = CrimsonRedline,
                                            ),
                                            modifier = Modifier.testTag("dtc_active_chip_${code.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Primary scope/category filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DtcPrimaryFilter.entries.forEach { filter ->
                        val label = if (filter == DtcPrimaryFilter.SAVED) {
                            "${filter.label} (${bookmarkedCodes.size})"
                        } else {
                            filter.label
                        }
                        val accent = when (filter) {
                            DtcPrimaryFilter.OEM -> AmberWarning
                            DtcPrimaryFilter.GENERIC -> TelemetryEmerald
                            else -> OfficialCyan
                        }
                        FilterChip(
                            selected = primaryFilter == filter,
                            onClick = {
                                primaryFilter = filter
                                if (filter == DtcPrimaryFilter.GENERIC) selectedMake = null
                            },
                            label = { Text(label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.22f),
                                selectedLabelColor = accent,
                                containerColor = CarbonSurface,
                                labelColor = SteelSilver,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = primaryFilter == filter,
                                borderColor = HairlineDivider,
                                selectedBorderColor = accent.copy(alpha = 0.7f),
                            ),
                            modifier = Modifier.testTag("dtc_filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }

            // Manufacturer chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedMake == null,
                        onClick = { selectedMake = null },
                        label = { Text("All Makes", maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
                            selectedLabelColor = OfficialCyan,
                            containerColor = ElevatedPanel,
                            labelColor = SteelSilver,
                        ),
                        modifier = Modifier.testTag("dtc_make_all"),
                    )
                    DtcManufacturer.entries.filter { it != DtcManufacturer.GENERIC }.forEach { make ->
                        FilterChip(
                            selected = selectedMake == make,
                            onClick = {
                                selectedMake = if (selectedMake == make) null else make
                                if (selectedMake != null && primaryFilter == DtcPrimaryFilter.GENERIC) {
                                    primaryFilter = DtcPrimaryFilter.OEM
                                }
                            },
                            label = { Text(make.shortLabel, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberWarning.copy(alpha = 0.22f),
                                selectedLabelColor = AmberWarning,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier.testTag("dtc_make_${make.shortLabel.lowercase()}"),
                        )
                    }
                }
            }

            // Severity quick filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedSeverity == null,
                        onClick = { selectedSeverity = null },
                        label = { Text("Any Severity", maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OfficialCyan.copy(alpha = 0.18f),
                            selectedLabelColor = OfficialCyan,
                            containerColor = CarbonSurface,
                            labelColor = SteelSilver,
                        ),
                        modifier = Modifier.testTag("dtc_severity_all"),
                    )
                    DtcSeverity.entries.forEach { sev ->
                        val color = dtcSeverityAccent(sev)
                        FilterChip(
                            selected = selectedSeverity == sev,
                            onClick = { selectedSeverity = if (selectedSeverity == sev) null else sev },
                            label = { Text(sev.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.22f),
                                selectedLabelColor = color,
                                containerColor = CarbonSurface,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier.testTag("dtc_severity_${sev.name.lowercase()}"),
                        )
                    }
                }
            }

            // SAE J2012 Code Anatomy Decoder Card
            if (showStructureCard && decodedStructure != null) {
                item {
                    val structKey = "${decodedStructure.normalizedCode}:STRUCTURE"
                    DtcStructureBreakdownCard(
                        structure = decodedStructure,
                        inCatalog = results.any { it.code.equals(decodedStructure.normalizedCode, ignoreCase = true) },
                        aiState = aiAdviceMap[structKey] ?: DtcAiAdvisorState.Idle,
                        verificationState = verificationMap[structKey] ?: OfficialVerificationState.Idle,
                        activeAiBackend = activeAiBackend,
                        onRequestAiAdvice = { onRequestAiAdviceForStructure(decodedStructure) },
                        onVerifyOfficial = { onVerifyStructureOfficial(decodedStructure) },
                        onOpenUrl = onOpenUrl,
                        onShareVerificationReport = onShareVerificationReport,
                        onCopiedFeedback = onCopiedFeedback,
                        onOpenAiSettings = onOpenAiSettings,
                        onAskAi = {
                            val prompt = "Explain OBD-II / OEM diagnostic trouble code ${decodedStructure.normalizedCode} " +
                                "(${decodedStructure.categoryLabel}, ${decodedStructure.scope.label}, subsystem: ${decodedStructure.subsystemLabel}). " +
                                "Give likely meanings across major automakers, common causes, and step-by-step troubleshooting."
                            onAskAi(prompt, "DTC ${decodedStructure.normalizedCode}")
                        },
                    )
                }
            }

            // Result count header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${results.size} match${if (results.size == 1) "" else "es"} found offline",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = SteelSilver,
                    )
                    if (selectedMake != null || selectedSeverity != null || primaryFilter != DtcPrimaryFilter.ALL || query.isNotBlank()) {
                        Surface(
                            onClick = {
                                query = ""
                                primaryFilter = DtcPrimaryFilter.ALL
                                selectedMake = null
                                selectedSeverity = null
                            },
                            color = Color.Transparent,
                            modifier = Modifier.testTag("dtc_db_reset_filters"),
                        ) {
                            Text(
                                text = "Reset filters",
                                style = MaterialTheme.typography.labelMedium,
                                color = OfficialCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }

            if (results.isEmpty()) {
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dtc_db_empty_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MenuBook,
                                contentDescription = null,
                                tint = GunmetalMuted,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = if (primaryFilter == DtcPrimaryFilter.SAVED && bookmarkedCodes.isEmpty()) {
                                    "No saved codes yet"
                                } else {
                                    "No exact offline catalog entry"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = if (primaryFilter == DtcPrimaryFilter.SAVED && bookmarkedCodes.isEmpty()) {
                                    "Tap the bookmark icon on any code to save it for quick offline reference."
                                } else if (decodedStructure != null) {
                                    "See the SAE J2012 structure breakdown above, or tap Ask AI for OEM-specific guidance."
                                } else {
                                    "Try searching a code (e.g. P0171, P1320, 0420) or a keyword like misfire, lean, VTEC, or DPF."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = GunmetalMuted,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = results,
                    key = { "${it.code}:${it.manufacturer.name}" },
                ) { entry ->
                    val cacheKey = "${entry.code.uppercase()}:${entry.manufacturer.name}"
                    val aiState = aiAdviceMap[cacheKey] ?: DtcAiAdvisorState.Idle
                    val verificationState = verificationMap[cacheKey] ?: OfficialVerificationState.Idle
                    val aiAdvice = (aiState as? DtcAiAdvisorState.Success)?.advice
                    DtcDatabaseEntryCard(
                        entry = entry,
                        isBookmarked = entry.code.uppercase() in bookmarkedCodes,
                        initiallyExpanded = results.size <= 2 && query.isNotBlank(),
                        aiState = aiState,
                        verificationState = verificationState,
                        activeAiBackend = activeAiBackend,
                        onRequestAiAdvice = { onRequestAiAdviceForEntry(entry) },
                        onVerifyOfficial = { onVerifyEntryOfficial(entry) },
                        onOpenUrl = onOpenUrl,
                        onShareVerificationReport = onShareVerificationReport,
                        onCopiedFeedback = onCopiedFeedback,
                        onOpenAiSettings = onOpenAiSettings,
                        onToggleBookmark = { onToggleBookmark(entry.code) },
                        onCopy = {
                            val text = if (aiAdvice != null) {
                                "${entry.buildShareText()}\n\n${aiAdvice.formatSummaryText()}"
                            } else {
                                entry.buildShareText()
                            }
                            clipboard.setText(AnnotatedString(text))
                            onCopiedFeedback("Copied ${entry.code} details")
                        },
                        onShare = { onShareEntry(entry, aiAdvice) },
                        onAskAi = { onAskAi(entry.buildAiPrompt(), "DTC ${entry.code}") },
                    )
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun DtcStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp, fontSize = 10.sp),
                color = GunmetalMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DtcStructureBreakdownCard(
    structure: DtcCodeStructure,
    inCatalog: Boolean,
    aiState: DtcAiAdvisorState,
    verificationState: OfficialVerificationState,
    activeAiBackend: ActiveAiBackend,
    onRequestAiAdvice: () -> Unit,
    onVerifyOfficial: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onShareVerificationReport: (OfficialVerificationReport) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    onOpenAiSettings: () -> Unit,
    onAskAi: () -> Unit,
) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dtc_structure_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SAE J2012 CODE STRUCTURE",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                    ),
                    color = OfficialCyan,
                )
                DtcMiniBadge(
                    text = structure.normalizedCode,
                    accent = OfficialCyan,
                    monospace = true,
                )
            }
            StructureRow("1st char (${structure.categoryChar})", structure.categoryLabel)
            StructureRow("2nd char (${structure.normalizedCode[1]})", structure.scopeExplanation)
            StructureRow("3rd char (${structure.subsystemChar})", structure.subsystemLabel)
            StructureRow("Last 2 (${structure.faultIndexHex})", "Specific fault index 0x${structure.faultIndexHex}")

            if (!inCatalog) {
                Spacer(Modifier.height(2.dp))
                DtcAiAdvisorCard(
                    code = structure.normalizedCode,
                    state = aiState,
                    activeBackend = activeAiBackend,
                    onRequestAdvice = onRequestAiAdvice,
                    onOpenSettings = onOpenAiSettings,
                )
                OfficialGroundingCard(
                    tagKey = "struct_${structure.normalizedCode}",
                    title = "VERIFY ON OFFICIAL PORTALS",
                    description = "Use Gemini Google Search grounding to check ${structure.normalizedCode} against OEM service portals, TSBs, and NHTSA records.",
                    buttonLabel = "Verify ${structure.normalizedCode} via Google Search",
                    state = verificationState,
                    activeBackend = activeAiBackend,
                    onVerify = onVerifyOfficial,
                    onOpenUrl = onOpenUrl,
                    onShareReport = onShareVerificationReport,
                    onCopiedFeedback = onCopiedFeedback,
                    onOpenSettings = onOpenAiSettings,
                )
                OutlinedButton(
                    onClick = onAskAi,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("dtc_structure_ask_ai"),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Full Chat About ${structure.normalizedCode}", color = PureWhite, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StructureRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = SteelSilver,
            modifier = Modifier.width(108.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = PureWhite,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DtcDatabaseEntryCard(
    entry: DtcEntry,
    isBookmarked: Boolean,
    initiallyExpanded: Boolean,
    aiState: DtcAiAdvisorState,
    verificationState: OfficialVerificationState,
    activeAiBackend: ActiveAiBackend,
    onRequestAiAdvice: () -> Unit,
    onVerifyOfficial: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onShareVerificationReport: (OfficialVerificationReport) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    onOpenAiSettings: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onAskAi: () -> Unit,
) {
    var expanded by remember(entry.code, entry.manufacturer, initiallyExpanded) {
        mutableStateOf(initiallyExpanded)
    }
    val severityColor = dtcSeverityAccent(entry.severity)
    val scopeColor = if (entry.scope == DtcScope.MANUFACTURER) AmberWarning else TelemetryEmerald

    Surface(
        onClick = { expanded = !expanded },
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (expanded) severityColor.copy(alpha = 0.72f) else HairlineDivider,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dtc_entry_card_${entry.code.lowercase()}_${entry.manufacturer.shortLabel.lowercase()}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Top badges + bookmark
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    DtcMiniBadge(entry.code, severityColor, monospace = true, bold = true)
                    DtcMiniBadge(entry.scope.shortLabel, scopeColor)
                    if (entry.manufacturer != DtcManufacturer.GENERIC) {
                        DtcMiniBadge(entry.manufacturer.shortLabel, OfficialCyan)
                    }
                    DtcMiniBadge(entry.severity.label.uppercase(), severityColor)
                }
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier.testTag("dtc_bookmark_${entry.code.lowercase()}"),
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (isBookmarked) "Remove bookmark" else "Save code",
                        tint = if (isBookmarked) AmberWarning else SteelSilver,
                    )
                }
            }

            // Title + system + expand chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = if (entry.manufacturer != DtcManufacturer.GENERIC) {
                            "${entry.system} · ${entry.manufacturer.displayName}"
                        } else {
                            entry.system
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse details" else "Expand details",
                    tint = SteelSilver,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(HairlineDivider),
                    )
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )

                    if (entry.symptoms.isNotEmpty()) {
                        DtcBulletSection("SYMPTOMS", entry.symptoms, AmberWarning)
                    }
                    if (entry.commonCauses.isNotEmpty()) {
                        DtcBulletSection("COMMON CAUSES", entry.commonCauses, CrimsonRedline)
                    }
                    if (entry.diagnosticSteps.isNotEmpty()) {
                        DtcNumberedSection("DIAGNOSTIC CHECKS", entry.diagnosticSteps, TelemetryEmerald)
                    }
                    if (entry.relatedPids.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "RELATED LIVE PIDS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                ),
                                color = OfficialCyan,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                entry.relatedPids.forEach { pid ->
                                    DtcMiniBadge(pid, OfficialCyan, monospace = true)
                                }
                            }
                        }
                    }

                    DtcAiAdvisorCard(
                        code = entry.code,
                        state = aiState,
                        activeBackend = activeAiBackend,
                        onRequestAdvice = onRequestAiAdvice,
                        onOpenSettings = onOpenAiSettings,
                    )

                    OfficialGroundingCard(
                        tagKey = "${entry.code}_${entry.manufacturer.shortLabel}",
                        title = "OFFICIAL PORTAL VERIFICATION",
                        description = "Cross-check ${entry.code} (${entry.manufacturer.displayName}) against official automaker portals, NHTSA recalls/TSBs, and SAE specs.",
                        buttonLabel = "Verify ${entry.code} on Official Portals",
                        state = verificationState,
                        activeBackend = activeAiBackend,
                        onVerify = onVerifyOfficial,
                        onOpenUrl = onOpenUrl,
                        onShareReport = onShareVerificationReport,
                        onCopiedFeedback = onCopiedFeedback,
                        onOpenSettings = onOpenAiSettings,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCopy,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dtc_copy_${entry.code.lowercase()}"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = SteelSilver, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", color = PureWhite, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onShare,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dtc_share_${entry.code.lowercase()}"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = PureWhite, maxLines = 1)
                        }
                        Button(
                            onClick = onAskAi,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OfficialCyan,
                                contentColor = ObsidianBlack,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("dtc_ask_ai_${entry.code.lowercase()}"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ask AI", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DtcBulletSection(title: String, items: List<String>, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            ),
            color = accent,
        )
        items.forEach { item ->
            Text(
                text = "• $item",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite,
            )
        }
    }
}

@Composable
private fun DtcNumberedSection(title: String, items: List<String>, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            ),
            color = accent,
        )
        items.forEachIndexed { idx, item ->
            Text(
                text = "${idx + 1}. $item",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite,
            )
        }
    }
}

@Composable
private fun DtcMiniBadge(
    text: String,
    accent: Color,
    monospace: Boolean = false,
    bold: Boolean = false,
) {
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            ),
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun dtcSeverityAccent(severity: DtcSeverity): Color = when (severity) {
    DtcSeverity.CRITICAL -> CrimsonRedline
    DtcSeverity.HIGH -> AmberWarning
    DtcSeverity.MODERATE -> OfficialCyan
    DtcSeverity.INFO -> TelemetryEmerald
}
