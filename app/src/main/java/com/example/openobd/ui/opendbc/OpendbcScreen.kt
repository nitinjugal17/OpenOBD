package com.example.openobd.ui.opendbc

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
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
import com.example.openobd.data.opendbc.OpendbcRepository
import com.example.openobd.domain.honda.HondaSignalDecoder
import com.example.openobd.domain.opendbc.DbcFile
import com.example.openobd.domain.opendbc.DbcIndexEntry
import com.example.openobd.domain.opendbc.DbcIndexSnapshot
import com.example.openobd.domain.opendbc.DbcMessage
import com.example.openobd.domain.opendbc.DbcSyncMetadata
import com.example.openobd.domain.opendbc.OpendbcParser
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
import java.util.Locale

private enum class OpendbcTab(val label: String) {
    DBCS("DBCs"),
    MESSAGES("Messages"),
    SYNC("Sync & Bridge"),
}

@Composable
fun OpendbcScreen(
    repository: OpendbcRepository,
    initialDbcName: String = "",
    initialMakeFilter: String = "",
    activeSnifferDbcName: String? = null,
    onAttachToSniffer: (String) -> Unit,
    onOpenCanSniffer: () -> Unit,
    onOpenHondaSuite: () -> Unit,
    onOpenObdbBrowser: () -> Unit,
    onOpenCaruspex: () -> Unit = {},
    onAskAi: (prompt: String, topic: String) -> Unit,
    onFeedback: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(if (initialDbcName.isNotBlank()) OpendbcTab.MESSAGES else OpendbcTab.DBCS) }
    var index by remember { mutableStateOf(DbcIndexSnapshot()) }
    var metadata by remember { mutableStateOf(DbcSyncMetadata()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedDbcName by remember { mutableStateOf(initialDbcName) }
    var selectedDbc by remember { mutableStateOf<DbcFile?>(null) }
    var syncingName by remember { mutableStateOf<String?>(null) }
    var syncStatus by remember { mutableStateOf("") }

    suspend fun reload() {
        index = repository.loadIndex()
        metadata = repository.loadMetadata()
        if (selectedDbc == null) {
            val target = initialDbcName.takeIf { it.isNotBlank() }
                ?: activeSnifferDbcName?.takeIf { it.isNotBlank() }
                ?: index.entries.firstOrNull { initialMakeFilter.isNotBlank() && it.make.contains(initialMakeFilter, ignoreCase = true) }?.name
                ?: (if (initialMakeFilter.isBlank()) index.entries.firstOrNull()?.name else null)
                ?: ""
            if (target.isNotBlank()) {
                selectedDbcName = target
                selectedDbc = repository.loadDbc(target)
            }
        }
        isLoading = false
    }

    LaunchedEffect(Unit) { reload() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("opendbc_screen"),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("opendbc_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "commaai/opendbc CAN LIBRARY",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = String.format(Locale.US, "%d DBCs · %,d Msgs · %,d Signals · MIT", index.totalDbcs, index.totalMessages, index.totalSignals),
                    style = MaterialTheme.typography.bodySmall,
                    color = GunmetalMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                color = AmberWarning.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.padding(end = 10.dp),
            ) {
                Text(
                    text = "OFFLINE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                    color = AmberWarning,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AmberWarning)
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
            OpendbcTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon = when (tab) {
                    OpendbcTab.DBCS -> Icons.Filled.Memory
                    OpendbcTab.MESSAGES -> Icons.Filled.Tune
                    OpendbcTab.SYNC -> Icons.Filled.Sync
                }
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(tab.label, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberWarning.copy(alpha = 0.24f),
                        selectedLabelColor = PureWhite,
                        selectedLeadingIconColor = AmberWarning,
                        containerColor = ElevatedPanel,
                        labelColor = SteelSilver,
                        iconColor = GunmetalMuted,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = HairlineDivider,
                        selectedBorderColor = AmberWarning.copy(alpha = 0.8f),
                    ),
                    modifier = Modifier.testTag("opendbc_tab_${tab.name.lowercase(Locale.US)}"),
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))

        when (activeTab) {
            OpendbcTab.DBCS -> OpendbcListTab(
                entries = index.entries,
                metadata = metadata,
                activeSnifferDbcName = activeSnifferDbcName,
                initialMakeFilter = initialMakeFilter,
                syncingName = syncingName,
                onOpenDbc = { entry ->
                    scope.launch {
                        val loaded = repository.loadDbc(entry.name)
                        if (loaded != null) {
                            selectedDbcName = entry.name
                            selectedDbc = loaded
                            activeTab = OpendbcTab.MESSAGES
                        } else {
                            onFeedback("Unable to parse ${entry.name}")
                        }
                    }
                },
                onAttach = { entry ->
                    onAttachToSniffer(entry.name)
                    onFeedback("Attached ${entry.name} to CAN Bus Sniffer")
                },
                onSync = { entry ->
                    scope.launch {
                        syncingName = entry.name
                        val res = repository.syncDbcFromGitHub(entry)
                        syncStatus = res.message
                        onFeedback(res.message)
                        metadata = repository.loadMetadata()
                        if (selectedDbcName == entry.name) {
                            selectedDbc = repository.loadDbc(entry.name)
                        }
                        syncingName = null
                    }
                },
            )
            OpendbcTab.MESSAGES -> OpendbcMessagesTab(
                dbcName = selectedDbcName,
                dbc = selectedDbc,
                isAttached = activeSnifferDbcName == selectedDbcName,
                onAttach = {
                    onAttachToSniffer(selectedDbcName)
                    onFeedback("Attached $selectedDbcName to live CAN Sniffer")
                },
                onOpenSniffer = onOpenCanSniffer,
                onAskAi = onAskAi,
            )
            OpendbcTab.SYNC -> OpendbcSyncAndBridgeTab(
                index = index,
                metadata = metadata,
                activeSnifferDbcName = activeSnifferDbcName,
                syncStatus = syncStatus,
                onOpenHondaSuite = onOpenHondaSuite,
                onOpenObdbBrowser = onOpenObdbBrowser,
                onOpenCaruspex = onOpenCaruspex,
                onOpenCanSniffer = onOpenCanSniffer,
                onImportDbc = { name, text ->
                    scope.launch {
                        repository.importCustomDbc(name, text)
                            .onSuccess { parsed ->
                                syncStatus = "Imported ${parsed.name}: ${parsed.messageCount} msgs, ${parsed.totalSignals} signals."
                                onFeedback(syncStatus)
                                selectedDbcName = parsed.name
                                selectedDbc = parsed
                                metadata = repository.loadMetadata()
                                activeTab = OpendbcTab.MESSAGES
                            }
                            .onFailure { err ->
                                syncStatus = "Import failed: ${err.message}"
                                onFeedback(syncStatus)
                            }
                    }
                },
            )
        }
    }
}

@Composable
private fun OpendbcListTab(
    entries: List<DbcIndexEntry>,
    metadata: DbcSyncMetadata,
    activeSnifferDbcName: String?,
    initialMakeFilter: String,
    syncingName: String?,
    onOpenDbc: (DbcIndexEntry) -> Unit,
    onAttach: (DbcIndexEntry) -> Unit,
    onSync: (DbcIndexEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var makeFilter by remember(initialMakeFilter) { mutableStateOf(initialMakeFilter.ifBlank { "ALL" }) }

    val makes = remember(entries) {
        (listOf("ALL", "Honda", "Acura", "Toyota / Lexus", "Hyundai / Kia", "Ford", "GM", "Volkswagen / Audi", "Subaru", "Mazda", "Tesla", "BMW", "Nissan") +
            entries.map { it.make }).distinct()
    }

    val filtered = remember(entries, query, makeFilter) {
        val q = query.trim().lowercase(Locale.US)
        entries.filter { e ->
            val mkOk = makeFilter == "ALL" || e.make.equals(makeFilter, ignoreCase = true)
            val qOk = q.isEmpty() ||
                e.name.lowercase(Locale.US).contains(q) ||
                e.title.lowercase(Locale.US).contains(q) ||
                e.make.lowercase(Locale.US).contains(q)
            mkOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("opendbc_list"),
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
                        DbcStatTile("DBCs", entries.size.toString(), AmberWarning, Modifier.weight(1f))
                        DbcStatTile("MESSAGES", String.format(Locale.US, "%,d", entries.sumOf { it.msgCount }), OfficialCyan, Modifier.weight(1f))
                        DbcStatTile("SIGNALS", String.format(Locale.US, "%,d", entries.sumOf { it.sigCount }), TelemetryEmerald, Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search civic, prius, mqb, palisade, tesla…", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = AmberWarning) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = SteelSilver) }
                            }
                        },
                        singleLine = true,
                        colors = dbcFieldColors(AmberWarning),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        makes.take(16).forEach { mk ->
                            FilterChip(
                                selected = makeFilter == mk,
                                onClick = { makeFilter = mk },
                                label = { Text(mk, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AmberWarning.copy(alpha = 0.22f),
                                    selectedLabelColor = AmberWarning,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }
                }
            }
        }

        items(filtered, key = { it.name }) { entry ->
            val isAttached = activeSnifferDbcName == entry.name
            val source = metadata.records[entry.name]?.source ?: "BUNDLED"
            Surface(
                onClick = { onOpenDbc(entry) },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (isAttached) TelemetryEmerald.copy(alpha = 0.7f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            entry.title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        DbcBadge(if (isAttached) "SNIFFER" else source, if (isAttached) TelemetryEmerald else OfficialCyan)
                    }
                    Text(
                        text = "${entry.name} · ${entry.msgCount} msgs · ${entry.sigCount} sigs",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = GunmetalMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onAttach(entry) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Cable, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isAttached) "Attached" else "Use in Sniffer", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = { onSync(entry) }, enabled = syncingName != entry.name) {
                            if (syncingName == entry.name) {
                                CircularProgressIndicator(color = OfficialCyan, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = "Sync from GitHub", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpendbcMessagesTab(
    dbcName: String,
    dbc: DbcFile?,
    isAttached: Boolean,
    onAttach: () -> Unit,
    onOpenSniffer: () -> Unit,
    onAskAi: (String, String) -> Unit,
) {
    var msgQuery by remember { mutableStateOf("") }
    var hexInput by remember { mutableStateOf("12 29 40 57 6E 85 9C B3") }
    var expandedAddr by remember { mutableStateOf<Long?>(null) }

    if (dbc == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Pick any DBC from the DBCs tab to inspect messages and decode raw CAN payloads.", color = SteelSilver)
        }
        return
    }

    val payloadBytes = remember(hexInput) { HondaSignalDecoder.parseHexBytes(hexInput) }
    val filtered = remember(dbc, msgQuery) {
        val q = msgQuery.trim().lowercase(Locale.US)
        dbc.messagesByAddress.values.filter { m ->
            q.isEmpty() ||
                m.name.lowercase(Locale.US).contains(q) ||
                m.addressHex.lowercase(Locale.US).contains(q) ||
                m.signals.any { it.name.lowercase(Locale.US).contains(q) }
        }.take(60)
    }

    LaunchedEffect(dbcName) {
        val first = dbc.messagesByAddress.values.firstOrNull()
        expandedAddr = first?.address
        if (first != null) hexInput = OpendbcParser.sampleHexForMessage(first)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("opendbc_messages_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(dbcName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${dbc.messageCount} messages · ${dbc.totalSignals} signals · ${dbc.valCount} VAL_ tables", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onAttach,
                            colors = ButtonDefaults.buttonColors(containerColor = if (isAttached) TelemetryEmerald else AmberWarning),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1.35f),
                        ) {
                            Icon(if (isAttached) Icons.Filled.CheckCircle else Icons.Filled.Cable, contentDescription = null, tint = ObsidianBlack, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (isAttached) "Active in Sniffer" else "Attach to Sniffer", color = ObsidianBlack, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenSniffer,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.95f),
                        ) {
                            Text("CAN Sniffer", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedTextField(
                        value = msgQuery,
                        onValueChange = { msgQuery = it },
                        label = { Text("Filter Message / Hex ID / Signal") },
                        singleLine = true,
                        colors = dbcFieldColors(AmberWarning),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it },
                        label = { Text("Offline Raw CAN Frame (${payloadBytes.size} bytes)") },
                        singleLine = true,
                        colors = dbcFieldColors(TelemetryEmerald),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        itemsIndexed(filtered, key = { idx, m -> "${m.address}_$idx" }) { _, msg ->
            val expanded = expandedAddr == msg.address
            val decoded = remember(msg, payloadBytes) {
                if (payloadBytes.isNotEmpty()) OpendbcParser.decodeMessage(msg, payloadBytes) else null
            }
            Surface(
                onClick = { expandedAddr = if (expanded) null else msg.address },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (expanded) OfficialCyan.copy(alpha = 0.65f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${msg.addressHex}  ${msg.name}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${msg.size}B · ${msg.sender} · ${msg.signals.size} signal(s)" + if (msg.isExtended) " · 29-bit" else "",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = GunmetalMuted,
                            )
                        }
                        Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = SteelSilver)
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                            msg.signals.take(24).forEach { sig ->
                                val d = decoded?.signals?.firstOrNull { it.name == sig.name }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Text(sig.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace), color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val offsetLabel = if (sig.offset >= 0) "+${sig.offset}" else "${sig.offset}"
                                        Text("${sig.layoutSummary} · ×${sig.factor} $offsetLabel", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFamily = FontFamily.Monospace), color = GunmetalMuted)
                                    }
                                    DbcBadge(d?.formattedValue ?: sig.unit.ifBlank { "raw" }, TelemetryEmerald)
                                }
                            }
                            if (msg.signals.size > 24) {
                                Text("+${msg.signals.size - 24} more signal(s)", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                            }
                            OutlinedButton(
                                onClick = {
                                    val sigList = msg.signals.take(15).joinToString(", ") { "${it.name} (${it.layoutSummary}, ${it.unit})" }
                                    onAskAi(
                                        "Explain opendbc CAN message ${msg.name} (${msg.addressHex}, ${msg.size} bytes, sender ${msg.sender}) from $dbcName. Signals: $sigList.",
                                        "DBC ${msg.name}",
                                    )
                                },
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Explain with AI", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpendbcSyncAndBridgeTab(
    index: DbcIndexSnapshot,
    metadata: DbcSyncMetadata,
    activeSnifferDbcName: String?,
    syncStatus: String,
    onOpenHondaSuite: () -> Unit,
    onOpenObdbBrowser: () -> Unit,
    onOpenCaruspex: () -> Unit,
    onOpenCanSniffer: () -> Unit,
    onImportDbc: (String, String) -> Unit,
) {
    var importName by remember { mutableStateOf("custom_vehicle") }
    var importText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("opendbc_sync_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Unified cross-library bridge hub
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("UNIFIED OFFLINE LIBRARY BRIDGE", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    Text(
                        text = "Active CAN Sniffer DBC: ${activeSnifferDbcName ?: "None attached"}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (activeSnifferDbcName != null) TelemetryEmerald else GunmetalMuted,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenCanSniffer) { Text("CAN Sniffer", maxLines = 1, softWrap = false) }
                        OutlinedButton(onClick = onOpenHondaSuite) { Text("Honda HDS (36K DTCs)", maxLines = 1, softWrap = false) }
                        OutlinedButton(onClick = onOpenObdbBrowser) { Text("OBDb (940 Vehicles)", maxLines = 1, softWrap = false) }
                        OutlinedButton(onClick = onOpenCaruspex) { Text("Caruspex (8.7K Cars · Recalls)", maxLines = 1, softWrap = false) }
                    }
                    if (syncStatus.isNotBlank()) {
                        Text(syncStatus, style = MaterialTheme.typography.bodySmall, color = TelemetryEmerald)
                    }
                }
            }
        }

        // Custom DBC import
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(18.dp))
                        Text("IMPORT CUSTOM .DBC FILE", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
                    }
                    OutlinedTextField(value = importName, onValueChange = { importName = it }, label = { Text("DBC Name") }, singleLine = true, colors = dbcFieldColors(AmberWarning), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = importText, onValueChange = { importText = it }, label = { Text("Paste .dbc text (BO_ / SG_ / VAL_)") }, maxLines = 4, colors = dbcFieldColors(AmberWarning), modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { onImportDbc(importName, importText) },
                        enabled = importName.isNotBlank() && importText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AmberWarning),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Validate & Save Offline", color = ObsidianBlack, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // MIT License attribution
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
                        Text("LICENSE & PROVENANCE (MIT)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = OfficialCyan)
                    }
                    Text(
                        text = "Bundled from commaai/opendbc (commit ${index.commit.ifBlank { "dfc2b59" }}, MIT License). Copyright (c) 2020, Comma.ai, Inc. Read-only decoding only; zero CAN transmit frames generated.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    Text("See THIRD_PARTY_NOTICES.md for full license text and upstream commit info.", style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                }
            }
        }
    }
}

@Composable
private fun DbcStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(color = ElevatedPanel, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, color.copy(alpha = 0.35f)), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black), color = color, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.4.sp), color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DbcBadge(text: String, color: Color) {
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
private fun dbcFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = accent,
    unfocusedLabelColor = GunmetalMuted,
    focusedContainerColor = ElevatedPanel,
    unfocusedContainerColor = ElevatedPanel,
)
