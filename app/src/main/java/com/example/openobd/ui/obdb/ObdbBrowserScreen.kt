package com.example.openobd.ui.obdb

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.data.obdb.ObdbRepository
import com.example.openobd.domain.honda.HondaSignalDecoder
import com.example.openobd.domain.obdb.ObdbCacheSource
import com.example.openobd.domain.obdb.ObdbCachedRecord
import com.example.openobd.domain.obdb.ObdbCatalogEntry
import com.example.openobd.domain.obdb.ObdbCommandDef
import com.example.openobd.domain.obdb.ObdbLiveReadResult
import com.example.openobd.domain.obdb.ObdbSignalDecoder
import com.example.openobd.domain.obdb.ObdbSignalSet
import com.example.openobd.domain.obdb.ObdbSyncMetadata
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ObdbTab(val label: String) {
    VEHICLES("Vehicles"),
    SIGNALS("Signals"),
    SYNC("Sync & Info"),
}

private val QUICK_MAKES = listOf(
    "ALL", "LOCAL", "Honda", "Toyota", "Ford", "Chevrolet", "Hyundai", "Kia", "BMW", "Volkswagen", "Mazda", "Jeep",
)

@Composable
fun ObdbBrowserScreen(
    repository: ObdbRepository,
    vehicleHint: String = "",
    isObdConnected: Boolean = false,
    isReadingLive: Boolean = false,
    liveReadResult: ObdbLiveReadResult? = null,
    matchingDbcName: (String) -> String? = { null },
    onOpenMatchingDbc: (String) -> Unit = {},
    onOpenCaruspex: (String) -> Unit = {},
    onReadCommandLive: (ObdbCommandDef) -> Unit = {},
    onFeedback: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(ObdbTab.VEHICLES) }
    var catalog by remember { mutableStateOf<List<ObdbCatalogEntry>>(emptyList()) }
    var metadata by remember { mutableStateOf(ObdbSyncMetadata()) }
    var isLoading by remember { mutableStateOf(true) }
    var isSyncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf("") }
    var selectedRepo by remember { mutableStateOf("Honda-Civic") }
    var selectedSignalSet by remember { mutableStateOf<ObdbSignalSet?>(null) }
    var loadingRepo by remember { mutableStateOf<String?>(null) }

    suspend fun reloadLocal() {
        val cat = repository.loadCatalog()
        val meta = repository.loadMetadata()
        catalog = cat.vehicles
        metadata = meta
        val localHit = meta.records.values.firstOrNull {
            vehicleHint.isNotBlank() && it.repo.replace('-', ' ').contains(vehicleHint, ignoreCase = true)
        }?.repo
        if (selectedSignalSet == null) {
            val target = localHit
                ?: if (meta.records.containsKey(meta.recordKey("Honda-Civic"))) "Honda-Civic"
                else meta.records.values.firstOrNull()?.repo
                ?: "Honda-Civic"
            selectedRepo = target
            selectedSignalSet = repository.loadSignalSet(target)
        }
        isLoading = false
    }

    LaunchedEffect(Unit) {
        reloadLocal()
        // Quiet, rate-limit-friendly background delta sync if auto-sync is enabled and stale (> 6h)
        val staleMs = 6L * 60L * 60L * 1000L
        val lastChecked = metadata.catalogLastCheckedMs
        if (metadata.autoSyncOnOpen && System.currentTimeMillis() - lastChecked > staleMs) {
            isSyncing = true
            val res = repository.syncCatalogFromGitHub(forceFull = false)
            syncMessage = res.message
            reloadLocal()
            isSyncing = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("obdb_browser_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("obdb_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "OBDb SIGNAL CATALOG",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val cachedCount = metadata.records.size
                Text(
                    text = String.format(Locale.US, "%d Vehicles · %d Offline Ready · CC BY-SA 4.0", catalog.size, cachedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val pillColor = when {
                isSyncing -> OfficialCyan
                metadata.catalogSource == "github" && metadata.lastError == null -> TelemetryEmerald
                else -> AmberWarning
            }
            val pillLabel = when {
                isSyncing -> "SYNCING"
                metadata.catalogSource == "github" && metadata.lastError == null -> "SYNCED"
                else -> "OFFLINE"
            }
            Surface(
                color = pillColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.padding(end = 10.dp),
            ) {
                Text(
                    text = pillLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                    color = pillColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = OfficialCyan)
            }
            return@Column
        }

        // Tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface.copy(alpha = 0.7f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ObdbTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon = when (tab) {
                    ObdbTab.VEHICLES -> Icons.Filled.DirectionsCar
                    ObdbTab.SIGNALS -> Icons.Filled.Tune
                    ObdbTab.SYNC -> Icons.Filled.Sync
                }
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(tab.label, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                        selectedLabelColor = PureWhite,
                        selectedLeadingIconColor = OfficialCyan,
                        containerColor = ElevatedPanel,
                        labelColor = SteelSilver,
                        iconColor = GunmetalMuted,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = HairlineDivider,
                        selectedBorderColor = OfficialCyan.copy(alpha = 0.8f),
                    ),
                    modifier = Modifier.testTag("obdb_tab_${tab.name.lowercase(Locale.US)}"),
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        when (activeTab) {
            ObdbTab.VEHICLES -> ObdbVehiclesTab(
                catalog = catalog,
                metadata = metadata,
                loadingRepo = loadingRepo,
                isSyncing = isSyncing,
                syncMessage = syncMessage,
                onSyncCatalog = {
                    scope.launch {
                        isSyncing = true
                        val res = repository.syncCatalogFromGitHub(forceFull = false)
                        syncMessage = res.message
                        onFeedback(res.message)
                        reloadLocal()
                        isSyncing = false
                    }
                },
                onOpenVehicle = { entry ->
                    scope.launch {
                        loadingRepo = entry.repo
                        val local = repository.loadSignalSet(entry.repo)
                        if (local != null) {
                            selectedRepo = entry.repo
                            selectedSignalSet = local
                            activeTab = ObdbTab.SIGNALS
                        } else {
                            val res = repository.syncVehicleSignalSet(entry.repo, entry.branch, "default.json", entry.updatedAt)
                            syncMessage = res.message
                            onFeedback(res.message)
                            reloadLocal()
                            val fetched = repository.loadSignalSet(entry.repo)
                            if (fetched != null) {
                                selectedRepo = entry.repo
                                selectedSignalSet = fetched
                                activeTab = ObdbTab.SIGNALS
                            }
                        }
                        loadingRepo = null
                    }
                },
                onUpdateVehicle = { entry ->
                    scope.launch {
                        loadingRepo = entry.repo
                        val res = repository.syncVehicleSignalSet(entry.repo, entry.branch, "default.json", entry.updatedAt)
                        syncMessage = res.message
                        onFeedback(res.message)
                        reloadLocal()
                        if (selectedRepo == entry.repo) {
                            selectedSignalSet = repository.loadSignalSet(entry.repo)
                        }
                        loadingRepo = null
                    }
                },
            )
            ObdbTab.SIGNALS -> ObdbSignalsTab(
                repo = selectedRepo,
                signalSet = selectedSignalSet,
                metadata = metadata,
                catalog = catalog,
                matchingDbc = matchingDbcName(selectedRepo),
                onOpenMatchingDbc = onOpenMatchingDbc,
                onOpenCaruspex = onOpenCaruspex,
                isObdConnected = isObdConnected,
                isReadingLive = isReadingLive,
                liveReadResult = liveReadResult,
                onReadCommandLive = onReadCommandLive,
                onSyncVariant = { variant ->
                    scope.launch {
                        isSyncing = true
                        val branch = catalog.firstOrNull { it.repo == selectedRepo }?.branch ?: "main"
                        val res = repository.syncVehicleSignalSet(selectedRepo, branch, variant)
                        syncMessage = res.message
                        onFeedback(res.message)
                        reloadLocal()
                        selectedSignalSet = repository.loadSignalSet(selectedRepo, variant) ?: selectedSignalSet
                        isSyncing = false
                    }
                },
                onDiscoverVariants = {
                    scope.launch {
                        isSyncing = true
                        val branch = catalog.firstOrNull { it.repo == selectedRepo }?.branch ?: "main"
                        val files = repository.fetchAvailableVariants(selectedRepo, branch)
                        onFeedback(if (files.isEmpty()) "Offline or no variant list found." else "Found ${files.size} variant file(s): ${files.joinToString(", ")}")
                        reloadLocal()
                        isSyncing = false
                    }
                },
                onSelectLocalVariant = { variant ->
                    scope.launch {
                        val loaded = repository.loadSignalSet(selectedRepo, variant)
                        if (loaded != null) {
                            selectedSignalSet = loaded
                        } else {
                            val branch = catalog.firstOrNull { it.repo == selectedRepo }?.branch ?: "main"
                            val res = repository.syncVehicleSignalSet(selectedRepo, branch, variant)
                            onFeedback(res.message)
                            reloadLocal()
                            selectedSignalSet = repository.loadSignalSet(selectedRepo, variant) ?: selectedSignalSet
                        }
                    }
                },
            )
            ObdbTab.SYNC -> ObdbSyncAndInfoTab(
                catalogCount = catalog.size,
                metadata = metadata,
                isSyncing = isSyncing,
                syncMessage = syncMessage,
                onToggleAutoSync = { enabled ->
                    scope.launch {
                        repository.setAutoSyncOnOpen(enabled)
                        reloadLocal()
                    }
                },
                onDeltaSync = {
                    scope.launch {
                        isSyncing = true
                        val res = repository.syncCatalogFromGitHub(forceFull = false)
                        syncMessage = res.message
                        onFeedback(res.message)
                        reloadLocal()
                        isSyncing = false
                    }
                },
                onFullSync = {
                    scope.launch {
                        isSyncing = true
                        val res = repository.syncCatalogFromGitHub(forceFull = true)
                        syncMessage = res.message
                        onFeedback(res.message)
                        reloadLocal()
                        isSyncing = false
                    }
                },
                onUpdateDownloaded = {
                    scope.launch {
                        isSyncing = true
                        val res = repository.syncAllDownloadedVehicles()
                        syncMessage = res.message
                        onFeedback(res.message)
                        reloadLocal()
                        isSyncing = false
                    }
                },
                onImportJson = { repoName, rawJson ->
                    scope.launch {
                        val res = repository.importLocalSignalSet(repoName, "default.json", rawJson)
                        res.onSuccess { ss ->
                            syncMessage = "Imported ${ss.repo}: ${ss.commands.size} cmds, ${ss.totalSignals} signals."
                            onFeedback(syncMessage)
                            reloadLocal()
                            selectedRepo = ss.repo
                            selectedSignalSet = ss
                            activeTab = ObdbTab.SIGNALS
                        }.onFailure { err ->
                            syncMessage = "Import failed: ${err.message}"
                            onFeedback(syncMessage)
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun ObdbVehiclesTab(
    catalog: List<ObdbCatalogEntry>,
    metadata: ObdbSyncMetadata,
    loadingRepo: String?,
    isSyncing: Boolean,
    syncMessage: String,
    onSyncCatalog: () -> Unit,
    onOpenVehicle: (ObdbCatalogEntry) -> Unit,
    onUpdateVehicle: (ObdbCatalogEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var chipFilter by remember { mutableStateOf("ALL") }

    val localByRepo = remember(metadata.records) {
        metadata.records.values.associateBy { it.repo }
    }

    val filtered = remember(catalog, query, chipFilter, localByRepo) {
        val q = query.trim().lowercase(Locale.US)
        catalog.filter { entry ->
            val chipOk = when (chipFilter) {
                "ALL" -> true
                "LOCAL" -> entry.repo in localByRepo
                else -> entry.make.equals(chipFilter, ignoreCase = true)
            }
            val queryOk = q.isEmpty() ||
                entry.repo.lowercase(Locale.US).contains(q) ||
                entry.displayTitle.lowercase(Locale.US).contains(q)
            chipOk && queryOk
        }.sortedWith(
            compareByDescending<ObdbCatalogEntry> { it.repo in localByRepo }
                .thenByDescending { it.sizeKb },
        ).take(120)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("obdb_vehicles_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ObdbStatTile("CATALOG", catalog.size.toString(), OfficialCyan, Modifier.weight(1f))
                        ObdbStatTile("OFFLINE", localByRepo.size.toString(), TelemetryEmerald, Modifier.weight(1f))
                        ObdbStatTile("SHOWING", filtered.size.toString(), AmberWarning, Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search Honda Civic, RAV4, F-150, IONIQ…", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = SteelSilver)
                                }
                            }
                        },
                        singleLine = true,
                        colors = obdbTextFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth().testTag("obdb_vehicle_search"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        QUICK_MAKES.forEach { mk ->
                            FilterChip(
                                selected = chipFilter == mk,
                                onClick = { chipFilter = mk },
                                label = { Text(mk, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (mk == "LOCAL") TelemetryEmerald.copy(alpha = 0.22f) else OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = if (mk == "LOCAL") TelemetryEmerald else OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = syncMessage.ifBlank { "Offline-ready catalog · syncs deltas from GitHub when online." },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (syncMessage.contains("Offline") || syncMessage.contains("rate")) AmberWarning else GunmetalMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        OutlinedButton(onClick = onSyncCatalog, enabled = !isSyncing) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSyncing) "Sync…" else "Sync", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        items(filtered, key = { it.repo }) { entry ->
            val rec = localByRepo[entry.repo]
            val busy = loadingRepo == entry.repo
            ObdbVehicleCard(
                entry = entry,
                record = rec,
                busy = busy,
                onOpen = { onOpenVehicle(entry) },
                onUpdate = { onUpdateVehicle(entry) },
            )
        }
    }
}

@Composable
private fun ObdbVehicleCard(
    entry: ObdbCatalogEntry,
    record: ObdbCachedRecord?,
    busy: Boolean,
    onOpen: () -> Unit,
    onUpdate: () -> Unit,
) {
    val badgeColor = when (record?.source) {
        ObdbCacheSource.GITHUB_SYNC -> TelemetryEmerald
        ObdbCacheSource.BUNDLED -> OfficialCyan
        ObdbCacheSource.CUSTOM_IMPORT -> AmberWarning
        null -> GunmetalMuted
    }
    val badgeLabel = record?.source?.label ?: "GITHUB"

    Surface(
        onClick = onOpen,
        color = CarbonSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (record != null) badgeColor.copy(alpha = 0.35f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = entry.displayTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaText = if (record != null) {
                    "${record.commandCount} cmds · ${record.signalCount} signals · ${record.variant}"
                } else {
                    "${entry.repo} · ${entry.sizeKb} KB repo"
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ObdbMiniBadge(badgeLabel, badgeColor)
                if (busy) {
                    CircularProgressIndicator(color = OfficialCyan, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else if (record != null) {
                    IconButton(onClick = onUpdate, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Check GitHub update", tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Icon(Icons.Filled.CloudDownload, contentDescription = "Download from GitHub", tint = OfficialCyan, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObdbSignalsTab(
    repo: String,
    signalSet: ObdbSignalSet?,
    metadata: ObdbSyncMetadata,
    catalog: List<ObdbCatalogEntry>,
    matchingDbc: String? = null,
    onOpenMatchingDbc: (String) -> Unit = {},
    onOpenCaruspex: (String) -> Unit = {},
    isObdConnected: Boolean,
    isReadingLive: Boolean,
    liveReadResult: ObdbLiveReadResult?,
    onReadCommandLive: (ObdbCommandDef) -> Unit,
    onSyncVariant: (String) -> Unit,
    onDiscoverVariants: () -> Unit,
    onSelectLocalVariant: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var yearText by remember { mutableStateOf("") }
    var payloadHex by remember { mutableStateOf("00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00") }
    var expandedCmdIdx by remember { mutableStateOf<Int?>(0) }

    if (signalSet == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = "Select a vehicle from the Vehicles tab to browse or download its OBDb v3 signalset.",
                style = MaterialTheme.typography.bodyMedium,
                color = SteelSilver,
            )
        }
        return
    }

    val modelYear = yearText.trim().toIntOrNull()
    val payloadBytes = remember(payloadHex) { HondaSignalDecoder.parseHexBytes(payloadHex) }
    val variants = remember(metadata, repo) {
        metadata.records.values
            .filter { it.repo == repo }
            .flatMap { listOf(it.variant) + it.availableVariants }
            .distinct()
            .ifEmpty { listOf("default.json") }
    }

    val filteredCommands = remember(signalSet, query, modelYear) {
        val q = query.trim().lowercase(Locale.US)
        signalSet.commands.filter { cmd ->
            val yearOk = modelYear == null || cmd.filter == null || cmd.filter.matches(modelYear)
            val queryOk = q.isEmpty() ||
                cmd.hdr.lowercase(Locale.US).contains(q) ||
                cmd.requestHex.lowercase(Locale.US).contains(q) ||
                cmd.signals.any { s ->
                    s.id.lowercase(Locale.US).contains(q) ||
                        s.name.lowercase(Locale.US).contains(q) ||
                        (s.path?.lowercase(Locale.US)?.contains(q) == true)
                }
            yearOk && queryOk
        }.take(60)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("obdb_signals_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = repo.replace('-', ' '),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                                color = PureWhite,
                            )
                            Text(
                                text = "${signalSet.variant} · ${signalSet.ecus.size} ECUs · ${signalSet.commands.size} cmds · ${signalSet.totalSignals} signals",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = GunmetalMuted,
                            )
                        }
                        OutlinedButton(onClick = { onSyncVariant(signalSet.variant) }) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Update", maxLines = 1, softWrap = false)
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        variants.forEach { v ->
                            FilterChip(
                                selected = signalSet.variant == v,
                                onClick = { onSelectLocalVariant(v) },
                                label = { Text(v, maxLines = 1, softWrap = false) },
                            )
                        }
                        OutlinedButton(onClick = onDiscoverVariants) {
                            Text("Check Years", maxLines = 1, softWrap = false)
                        }
                        if (matchingDbc != null) {
                            OutlinedButton(onClick = { onOpenMatchingDbc(matchingDbc) }) {
                                Text("DBC: ${matchingDbc.take(18)}", maxLines = 1, softWrap = false)
                            }
                        }
                        OutlinedButton(onClick = { onOpenCaruspex(signalSet.repo) }) {
                            Text("Recalls & Socket", maxLines = 1, softWrap = false)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search PID / Signal / Path") },
                            singleLine = true,
                            colors = obdbTextFieldColors(OfficialCyan),
                            modifier = Modifier.weight(1.5f),
                        )
                        OutlinedTextField(
                            value = yearText,
                            onValueChange = { yearText = it.filter { ch -> ch.isDigit() }.take(4) },
                            label = { Text("Year") },
                            singleLine = true,
                            colors = obdbTextFieldColors(OfficialCyan),
                            modifier = Modifier.weight(0.65f),
                        )
                    }

                    OutlinedTextField(
                        value = payloadHex,
                        onValueChange = { payloadHex = it },
                        label = { Text("Offline Payload Hex (${payloadBytes.size} bytes after 41/61/62)") },
                        singleLine = false,
                        maxLines = 2,
                        colors = obdbTextFieldColors(TelemetryEmerald),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (liveReadResult != null) {
            item {
                Surface(
                    color = ElevatedPanel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (liveReadResult.error == null) TelemetryEmerald.copy(alpha = 0.6f) else AmberWarning.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "LIVE READ: ${liveReadResult.command.hdr} → ${liveReadResult.command.requestHex}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = OfficialCyan,
                        )
                        if (liveReadResult.error != null) {
                            Text(liveReadResult.error, style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                        } else {
                            Text("Payload: ${liveReadResult.payloadHex}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = SteelSilver)
                            liveReadResult.readings.take(8).forEach { rd ->
                                Text(
                                    text = "• ${rd.name}: ${rd.formattedValue}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TelemetryEmerald,
                                )
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(filteredCommands, key = { idx, c -> "${c.hdr}_${c.requestHex}_$idx" }) { idx, cmd ->
            val expanded = expandedCmdIdx == idx
            val (txHex, rxHex) = remember(cmd) { ObdbSignalDecoder.resolveCanHeaders(cmd) }
            Surface(
                onClick = { expandedCmdIdx = if (expanded) null else idx },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (expanded) OfficialCyan.copy(alpha = 0.65f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${cmd.requestHex}  (${cmd.signals.size} signal${if (cmd.signals.size == 1) "" else "s"})",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = "TX $txHex" + (rxHex?.let { " · RX $it" } ?: "") + (cmd.filter?.let { " · ${it.badgeLabel()}" } ?: ""),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = GunmetalMuted,
                            )
                        }
                        Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = SteelSilver)
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                            cmd.signals.take(24).forEach { sig ->
                                val reading = remember(sig, payloadBytes) { ObdbSignalDecoder.decodeSignal(sig, payloadBytes) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(sig.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${sig.id} · b${sig.fmt.bix}:${sig.fmt.len}" + if (sig.fmt.isEnum) " (enum)" else " (${sig.fmt.mul}/${sig.fmt.div} +${sig.fmt.add})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                            color = GunmetalMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    ObdbMiniBadge(
                                        reading.formattedValue,
                                        if (reading.error.isNotEmpty() || reading.isNullBound) GunmetalMuted else TelemetryEmerald,
                                    )
                                }
                            }
                            if (cmd.signals.size > 24) {
                                Text("+${cmd.signals.size - 24} more signal(s)", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            }
                            if (ObdbSignalDecoder.isAllowedReadService(cmd.service)) {
                                Button(
                                    onClick = { onReadCommandLive(cmd) },
                                    enabled = isObdConnected && !isReadingLive,
                                    colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                                ) {
                                    Text(if (isObdConnected) "Read Live (Read-Only)" else "Connect ELM327 to Read Live", color = ObsidianBlack, maxLines = 1, softWrap = false)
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
private fun ObdbSyncAndInfoTab(
    catalogCount: Int,
    metadata: ObdbSyncMetadata,
    isSyncing: Boolean,
    syncMessage: String,
    onToggleAutoSync: (Boolean) -> Unit,
    onDeltaSync: () -> Unit,
    onFullSync: () -> Unit,
    onUpdateDownloaded: () -> Unit,
    onImportJson: (String, String) -> Unit,
) {
    var importRepo by remember { mutableStateOf("Custom-Vehicle") }
    var importJsonText by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("obdb_sync_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("DYNAMIC GITHUB SYNC (github.com/OBDb)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(
                        text = "Delta catalog sync checks only recently updated repos via ETag. Individual signalsets download via raw.githubusercontent.com (no 60/hr API cap) and validate JSON before replacing offline copies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto-sync catalog on open (6h cooldown)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                        Switch(
                            checked = metadata.autoSyncOnOpen,
                            onCheckedChange = onToggleAutoSync,
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBlack, checkedTrackColor = TelemetryEmerald),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = onDeltaSync, enabled = !isSyncing, colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan), modifier = Modifier.weight(1f)) {
                            Text("Delta Sync", color = ObsidianBlack, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = onUpdateDownloaded, enabled = !isSyncing, modifier = Modifier.weight(1f)) {
                            Text("Update Local", maxLines = 1, softWrap = false)
                        }
                    }
                    OutlinedButton(onClick = onFullSync, enabled = !isSyncing, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Full Catalog Refresh ($catalogCount repos)", maxLines = 1, softWrap = false)
                    }

                    val lastChecked = if (metadata.catalogLastCheckedMs > 0) fmt.format(Date(metadata.catalogLastCheckedMs)) else "Bundled snapshot"
                    Text(
                        text = "Source: ${metadata.catalogSource} · Last check: $lastChecked · API quota left: ${metadata.rateLimitRemaining ?: "—"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = SteelSilver,
                    )
                    if (syncMessage.isNotBlank() || !metadata.lastError.isNullOrBlank()) {
                        Text(
                            text = syncMessage.ifBlank { metadata.lastError.orEmpty() },
                            style = MaterialTheme.typography.bodySmall,
                            color = if ((metadata.lastError != null && syncMessage.isBlank()) || syncMessage.contains("Offline")) AmberWarning else TelemetryEmerald,
                        )
                    }
                }
            }
        }

        // Custom / offline JSON import
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Text("IMPORT LOCAL SIGNALSET JSON", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    }
                    OutlinedTextField(
                        value = importRepo,
                        onValueChange = { importRepo = it },
                        label = { Text("Vehicle ID (e.g. Honda-Jazz)") },
                        singleLine = true,
                        colors = obdbTextFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = importJsonText,
                        onValueChange = { importJsonText = it },
                        label = { Text("Paste OBDb v3 JSON") },
                        maxLines = 4,
                        colors = obdbTextFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onImportJson(importRepo, importJsonText) },
                        enabled = importRepo.isNotBlank() && importJsonText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Validate & Save Offline", color = ObsidianBlack, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Required CC BY-SA 4.0 attribution & Clutch Engineering notice
        item {
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp))
                        Text("ATTRIBUTION & LICENSE (CC BY-SA 4.0)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp), color = OfficialCyan)
                    }
                    Text(
                        text = "Vehicle signal definitions adapted from the OBDb (https://github.com/OBDb), by OBDb contributors, licensed under CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/).",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    Text(
                        text = "Maintainer notice: Shipping a product with OBDb data? Email obdb@clutch.engineering and join the Pelican Discord before launch so maintainers can share vehicle signal fixes. See THIRD_PARTY_NOTICES.md.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun ObdbStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black), color = color, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.4.sp), color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ObdbMiniBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 10.sp),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun obdbTextFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = accent,
    unfocusedLabelColor = GunmetalMuted,
    focusedContainerColor = ElevatedPanel,
    unfocusedContainerColor = ElevatedPanel,
)
