package com.example.openobd.ui.honda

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.openobd.data.honda.HondaDatabaseStore
import com.example.openobd.domain.honda.HondaCanRule
import com.example.openobd.domain.honda.HondaDatabaseStats
import com.example.openobd.domain.honda.HondaDiagHDtcBit
import com.example.openobd.domain.honda.HondaDiagHDtcDecoder
import com.example.openobd.domain.honda.HondaDtcInfo
import com.example.openobd.domain.honda.HondaEcuEntry
import com.example.openobd.domain.honda.HondaIdentityDecoder
import com.example.openobd.domain.honda.HondaLiveProbeReport
import com.example.openobd.domain.honda.HondaPresets
import com.example.openobd.domain.honda.HondaSignal
import com.example.openobd.domain.honda.HondaSignalDecoder
import com.example.openobd.domain.honda.HondaSignalHelp
import com.example.openobd.domain.honda.HondaSystem
import com.example.openobd.domain.honda.HondaUdsAllowlist
import com.example.openobd.domain.honda.HondaValueConverter
import com.example.openobd.domain.honda.HondaVcan
import com.example.openobd.domain.obd.DtcRecord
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class HondaSuiteTab(val label: String) {
    DTCS("DTCs"),
    SYSTEMS("Systems"),
    SIGNALS("Signals"),
    DIAGH("DIAG-H & Safety"),
}

private val QUICK_HONDA_DTCS = listOf("P0420", "P0300", "P0171", "P0700", "P1456", "P2646", "U0100")
private val QUICK_DTC_SYSTEMS = listOf("ALL", "CANFI", "CANAT", "CANABS", "CANSRS", "CANEPS", "CANBCU")

@Composable
fun HondaSuiteScreen(
    store: HondaDatabaseStore,
    initialQuery: String = "",
    activeDtcs: List<DtcRecord> = emptyList(),
    isObdConnected: Boolean = false,
    isProbingLive: Boolean = false,
    liveProbeReport: HondaLiveProbeReport? = null,
    onRunLiveProbe: () -> Unit = {},
    onOpenHondaDbcs: () -> Unit = {},
    onOpenCaruspex: () -> Unit = {},
    onShareText: (subject: String, body: String) -> Unit,
    onAskAi: (prompt: String, topic: String) -> Unit,
    onFeedback: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }

    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(HondaSuiteTab.DTCS) }
    var signalSystemSelection by remember { mutableStateOf("CANFI") }
    var dbStats by remember { mutableStateOf<HondaDatabaseStats?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isLoadingDb by remember { mutableStateOf(true) }
    var retryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(retryTick) {
        isLoadingDb = true
        loadError = null
        runCatching { store.stats() }
            .onSuccess { stats ->
                dbStats = stats
                isLoadingDb = false
            }
            .onFailure { err ->
                loadError = err.message ?: "Unable to open bundled Honda database"
                isLoadingDb = false
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("honda_suite_screen"),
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
                modifier = Modifier.testTag("honda_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PureWhite,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "HONDA / ACURA HDS SUITE",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    ),
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = dbStats?.let {
                    String.format(Locale.US, "%,d DTCs · %d Systems · %,d Signals", it.dtcs, it.systems, it.signals)
                } ?: "Loading offline HDS 3.105.12 database…"
                Text(
                    text = subtitle,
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
                        letterSpacing = 0.5.sp,
                    ),
                    color = TelemetryEmerald,
                    maxLines = 1,
                    softWrap = false,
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

        if (isLoadingDb) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = CrimsonRedline)
                    Text(
                        text = "Preparing offline Honda HDS database…",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "First open extracts the bundled 4.4 MB archive to app storage for instant offline queries.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            }
            return@Column
        }

        if (loadError != null || dbStats == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = CrimsonRedline, modifier = Modifier.size(36.dp))
                    Text(
                        text = "Offline database error",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = loadError ?: "Database unavailable",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    Button(
                        onClick = { retryTick++ },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", color = PureWhite)
                    }
                }
            }
            return@Column
        }

        val stats = dbStats ?: return@Column

        // Tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface.copy(alpha = 0.7f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HondaSuiteTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon = when (tab) {
                    HondaSuiteTab.DTCS -> Icons.Filled.Warning
                    HondaSuiteTab.SYSTEMS -> Icons.Filled.Memory
                    HondaSuiteTab.SIGNALS -> Icons.Filled.Tune
                    HondaSuiteTab.DIAGH -> Icons.Filled.Security
                }
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    leadingIcon = {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(tab.label, maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonRedline.copy(alpha = 0.24f),
                        selectedLabelColor = PureWhite,
                        selectedLeadingIconColor = CrimsonRedline,
                        containerColor = ElevatedPanel,
                        labelColor = SteelSilver,
                        iconColor = GunmetalMuted,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = HairlineDivider,
                        selectedBorderColor = CrimsonRedline.copy(alpha = 0.8f),
                    ),
                    modifier = Modifier.testTag("honda_tab_${tab.name.lowercase(Locale.US)}"),
                )
            }
        }

        // India Honda / Acura quick model & 29-bit VCAN context strip
        Surface(
            color = CarbonSurface.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = OfficialCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "INDIA 29-BIT VCAN",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 9.5.sp),
                        color = OfficialCyan,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = "City · Civic · Amaze · Jazz · WR-V · CR-V · Elevate · Brio · Accord  |  ATSP7 · TX 18DA00F1",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = SteelSilver,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(HairlineDivider),
        )

        when (activeTab) {
            HondaSuiteTab.DTCS -> HondaDtcsTab(
                store = store,
                stats = stats,
                initialQuery = initialQuery,
                activeDtcs = activeDtcs,
                onCopy = { label, text ->
                    clipboard.setText(AnnotatedString(text))
                    onFeedback("Copied $label")
                },
                onShare = onShareText,
                onAskAi = onAskAi,
            )
            HondaSuiteTab.SYSTEMS -> HondaSystemsTab(
                store = store,
                stats = stats,
                isObdConnected = isObdConnected,
                isProbingLive = isProbingLive,
                liveProbeReport = liveProbeReport,
                onRunLiveProbe = onRunLiveProbe,
                onOpenHondaDbcs = onOpenHondaDbcs,
                onOpenCaruspex = onOpenCaruspex,
                onInspectSignalSystem = { sys ->
                    if (sys.isNotBlank()) signalSystemSelection = sys
                    activeTab = HondaSuiteTab.SIGNALS
                },
                onCopy = { label, text ->
                    clipboard.setText(AnnotatedString(text))
                    onFeedback("Copied $label")
                },
            )
            HondaSuiteTab.SIGNALS -> HondaSignalsTab(
                store = store,
                stats = stats,
                initialSystem = signalSystemSelection,
                onSystemChanged = { signalSystemSelection = it },
                onCopy = { label, text ->
                    clipboard.setText(AnnotatedString(text))
                    onFeedback("Copied $label")
                },
            )
            HondaSuiteTab.DIAGH -> HondaDiagHAndSafetyTab(
                store = store,
                stats = stats,
                onCopy = { label, text ->
                    clipboard.setText(AnnotatedString(text))
                    onFeedback("Copied $label")
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HondaDtcsTab(
    store: HondaDatabaseStore,
    stats: HondaDatabaseStats,
    initialQuery: String,
    activeDtcs: List<DtcRecord>,
    onCopy: (String, String) -> Unit,
    onShare: (String, String) -> Unit,
    onAskAi: (String, String) -> Unit,
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery.ifBlank { "P0420" }) }
    var selectedSystem by remember { mutableStateOf("ALL") }
    var onlyWithHelp by remember { mutableStateOf(false) }
    var hideTemp by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<HondaDtcInfo>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var expandedKey by remember { mutableStateOf<String?>(null) }

    val activeCodes = remember(activeDtcs) {
        activeDtcs.map { it.code.uppercase(Locale.US) }.distinct()
    }

    LaunchedEffect(query, selectedSystem, onlyWithHelp, hideTemp) {
        isSearching = true
        delay(120L)
        val fetched = runCatching {
            store.searchDtcs(
                query = query,
                systemFilter = selectedSystem,
                onlyWithHelp = onlyWithHelp,
                hideTemporary = hideTemp,
                limit = 80,
            )
        }.getOrDefault(emptyList())
        results = fetched
        val currentExpanded = expandedKey
        if (fetched.isEmpty()) {
            expandedKey = null
        } else if (currentExpanded == null || fetched.indices.none { "${dtcKey(fetched[it])}_$it" == currentExpanded }) {
            expandedKey = "${dtcKey(fetched.first())}_0"
        }
        isSearching = false
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("honda_dtcs_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HondaStatTile("HDS DTCs", String.format(Locale.US, "%,d", stats.dtcs), CrimsonRedline, Modifier.weight(1f))
                        HondaStatTile("HELP TEXT", String.format(Locale.US, "%,d", stats.helpEntries), OfficialCyan, Modifier.weight(1f))
                        HondaStatTile("MATCHES", results.size.toString(), TelemetryEmerald, Modifier.weight(1f))
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text("SAE (P0420), Honda code (67-1), or keyword…", color = GunmetalMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = CrimsonRedline) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = SteelSilver)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = hondaTextFieldColors(CrimsonRedline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("honda_dtc_search_input"),
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        (activeCodes + QUICK_HONDA_DTCS).distinct().take(9).forEach { code ->
                            val isActive = code in activeCodes
                            FilterChip(
                                selected = query.equals(code, ignoreCase = true),
                                onClick = {
                                    query = code
                                    expandedKey = null
                                },
                                label = {
                                    Text(
                                        code,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = if (isActive) CrimsonRedline.copy(alpha = 0.2f) else ElevatedPanel,
                                    labelColor = if (isActive) PureWhite else SteelSilver,
                                    selectedContainerColor = CrimsonRedline.copy(alpha = 0.3f),
                                    selectedLabelColor = PureWhite,
                                ),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QUICK_DTC_SYSTEMS.forEach { sys ->
                            FilterChip(
                                selected = selectedSystem == sys,
                                onClick = { selectedSystem = sys },
                                label = { Text(sys, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                        FilterChip(
                            selected = onlyWithHelp,
                            onClick = { onlyWithHelp = !onlyWithHelp },
                            label = { Text("Has Help", maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TelemetryEmerald.copy(alpha = 0.22f),
                                selectedLabelColor = TelemetryEmerald,
                                containerColor = ElevatedPanel,
                                labelColor = SteelSilver,
                            ),
                        )
                        FilterChip(
                            selected = hideTemp,
                            onClick = { hideTemp = !hideTemp },
                            label = { Text("Hide Temp", maxLines = 1, softWrap = false) },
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

        if (isSearching && results.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CrimsonRedline, modifier = Modifier.size(28.dp))
                }
            }
        } else if (results.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No matching Honda DTCs",
                    subtitle = "Try clearing the system filter, turning off 'Hide Temp', or searching by keyword (e.g. 'VTEC', 'CATALYST', 'ABS').",
                )
            }
        } else {
            itemsIndexed(results, key = { index, item -> "${dtcKey(item)}_$index" }) { index, item ->
                val key = "${dtcKey(item)}_$index"
                val expanded = expandedKey == key
                HondaDtcCard(
                    info = item,
                    expanded = expanded,
                    onToggle = { expandedKey = if (expanded) null else key },
                    onCopy = {
                        val txt = formatDtcShare(item)
                        onCopy("${item.code} (${item.system})", txt)
                    },
                    onShare = {
                        onShare("Honda HDS ${item.code} (${item.system})", formatDtcShare(item))
                    },
                    onAskAi = {
                        val prompt = buildString {
                            append("Analyze Honda/Acura HDS DTC ${item.code}")
                            if (item.hondaCode.isNotBlank()) append(" (Honda flash code ${item.hondaCode})")
                            append(" in system ${item.system}: ${item.description}.")
                            if (item.helpText.isNotBlank()) {
                                append("\n\nHDS Help Reference:\n")
                                append(item.helpText.take(1200))
                            }
                            append("\n\nProvide prioritized root causes, live data checks, and pin/circuit verification steps.")
                        }
                        onAskAi(prompt, "Honda ${item.code}")
                    },
                )
            }
        }
    }
}

@Composable
private fun HondaDtcCard(
    info: HondaDtcInfo,
    expanded: Boolean,
    onToggle: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onAskAi: () -> Unit,
) {
    val accent = when {
        info.temporary -> AmberWarning
        info.code.startsWith("U") -> OfficialCyan
        else -> CrimsonRedline
    }
    Surface(
        onClick = onToggle,
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (expanded) accent.copy(alpha = 0.7f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = accent.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = info.code.ifBlank { info.hondaCode.ifBlank { "DTC" } },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                        ),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = info.description.ifBlank { "(No description)" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = PureWhite,
                        maxLines = if (expanded) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        MiniBadge(info.system, OfficialCyan)
                        if (info.hondaCode.isNotBlank()) MiniBadge("HDS ${info.hondaCode}", SteelSilver)
                        if (info.subcode != 0) MiniBadge("Sub ${info.subcode}", GunmetalMuted)
                        if (info.temporary) MiniBadge("TEMP", AmberWarning)
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = SteelSilver,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                    if (info.helpText.isNotBlank()) {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "HDS TROUBLESHOOTING HELP (${info.helpKey})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                                    color = OfficialCyan,
                                )
                                Text(
                                    text = info.helpText.take(2200),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SteelSilver,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No expanded HDS help text attached to this entry.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GunmetalMuted,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onCopy, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onAskAi,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonRedline),
                            modifier = Modifier.weight(1.1f),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp), tint = PureWhite)
                            Spacer(Modifier.width(4.dp))
                            Text("Ask AI", color = PureWhite, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HondaSystemsTab(
    store: HondaDatabaseStore,
    stats: HondaDatabaseStats,
    isObdConnected: Boolean,
    isProbingLive: Boolean,
    liveProbeReport: HondaLiveProbeReport?,
    onRunLiveProbe: () -> Unit,
    onOpenHondaDbcs: () -> Unit,
    onOpenCaruspex: () -> Unit,
    onInspectSignalSystem: (String) -> Unit,
    onCopy: (String, String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedFamily by remember { mutableStateOf("ALL") }
    var families by remember { mutableStateOf<List<String>>(emptyList()) }
    var systems by remember { mutableStateOf<List<HondaSystem>>(emptyList()) }
    var signalSystemSet by remember { mutableStateOf<Set<String>>(emptySet()) }
    var canRules by remember { mutableStateOf<Map<Int, List<HondaCanRule>>>(emptyMap()) }

    // Identity decoder state
    var ecuSystem by remember { mutableStateOf("CANFI") }
    var ecuIdInput by remember { mutableStateOf(HondaPresets.ECU_ID_SAMPLE) }
    var ecuMatch by remember { mutableStateOf<HondaEcuEntry?>(null) }
    var partInput by remember { mutableStateOf(HondaPresets.PART_NUMBER_SAMPLE) }
    var f190HexInput by remember { mutableStateOf(HondaPresets.JDM_F190_SAMPLE_HEX) }

    LaunchedEffect(Unit) {
        families = listOf("ALL") + runCatching { store.systemFamilies() }.getOrDefault(emptyList())
        canRules = runCatching { store.canRules() }.getOrDefault(emptyMap())
        signalSystemSet = runCatching { store.signalSystems().toSet() }.getOrDefault(emptySet())
    }

    LaunchedEffect(query, selectedFamily) {
        systems = runCatching { store.systems(query = query, familyFilter = selectedFamily) }.getOrDefault(emptyList())
    }

    LaunchedEffect(ecuSystem, ecuIdInput) {
        ecuMatch = runCatching { store.matchEcu(ecuSystem, ecuIdInput) }.getOrNull()
    }

    val f190Bytes = remember(f190HexInput) { HondaSignalDecoder.parseHexBytes(f190HexInput) }
    val decodedVin = remember(f190Bytes) { HondaIdentityDecoder.vinOf(f190Bytes) }
    val decodedChassis = remember(f190Bytes) { HondaIdentityDecoder.chassisOf(f190Bytes) }
    val formattedPart = remember(partInput) { HondaIdentityDecoder.hondaPartNumber(partInput) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("honda_systems_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Live read-only VCAN probe card
        item {
            Surface(
                color = ElevatedPanel,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "READ-ONLY 29-BIT VCAN PROBE",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            Text(
                                text = "Sends 3E 00, 22 F1 90 & 19 02 FF on ISO 15765-4 29-bit (ATSP7), restoring ATSP0 afterwards.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GunmetalMuted,
                            )
                        }
                        MiniBadge(if (isObdConnected) "READY" else "NO ELM", if (isObdConnected) TelemetryEmerald else AmberWarning)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onRunLiveProbe,
                            enabled = isObdConnected && !isProbingLive,
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan),
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isProbingLive) {
                                CircularProgressIndicator(color = ObsidianBlack, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Probing…", color = ObsidianBlack, maxLines = 1, softWrap = false)
                            } else {
                                Text("Run Honda VCAN Probe", color = ObsidianBlack, maxLines = 1, softWrap = false)
                            }
                        }
                        OutlinedButton(onClick = { onInspectSignalSystem("CANFI") }) {
                            Text("Signals", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = onOpenHondaDbcs) {
                            Text("DBCs", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = onOpenCaruspex) {
                            Text("Caruspex", maxLines = 1, softWrap = false)
                        }
                    }
                    if (liveProbeReport != null) {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = liveProbeReport.summary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (liveProbeReport.ecus.isNotEmpty()) TelemetryEmerald else AmberWarning,
                                )
                                liveProbeReport.ecus.forEach { ecu ->
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "0x%02X · VIN=%s · Chassis=%s · %d DTC(s)",
                                            ecu.address,
                                            ecu.vin ?: "—",
                                            ecu.jdmChassis ?: "—",
                                            ecu.dtcs.size,
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = SteelSilver,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Offline Identity Decoder (ECU wildcard + 5-3-3 part number + JDM F190 chassis)
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "HONDA IDENTITY DECODER (OFFLINE)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = ecuSystem,
                            onValueChange = { ecuSystem = it.uppercase(Locale.US) },
                            label = { Text("System") },
                            singleLine = true,
                            colors = hondaTextFieldColors(OfficialCyan),
                            modifier = Modifier.weight(0.9f),
                        )
                        OutlinedTextField(
                            value = ecuIdInput,
                            onValueChange = { ecuIdInput = it.uppercase(Locale.US) },
                            label = { Text("ECU ID (hex)") },
                            singleLine = true,
                            colors = hondaTextFieldColors(OfficialCyan),
                            modifier = Modifier.weight(1.4f),
                        )
                    }
                    Text(
                        text = ecuMatch?.let { "Match (${String.format(Locale.US, "%,d", stats.ecuPatterns)} patterns): ${it.name} [${it.idPattern}]" }
                            ?: "No strict (<50% wildcard) match found for '$ecuIdInput' in $ecuSystem.",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (ecuMatch != null) TelemetryEmerald else GunmetalMuted,
                    )

                    OutlinedTextField(
                        value = partInput,
                        onValueChange = { partInput = it },
                        label = { Text("Honda Part Number (e.g. 78100T2FA710M1)") },
                        singleLine = true,
                        colors = hondaTextFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "5-3-3 Format: $formattedPart",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = OfficialCyan,
                    )

                    OutlinedTextField(
                        value = f190HexInput,
                        onValueChange = { f190HexInput = it },
                        label = { Text("DID 0xF190 Payload (Hex)") },
                        singleLine = true,
                        colors = hondaTextFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { f190HexInput = HondaPresets.JDM_F190_SAMPLE_HEX }) {
                            Text("JDM GK3 Sample", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(onClick = { f190HexInput = HondaPresets.US_VIN_F190_SAMPLE_HEX }) {
                            Text("ISO VIN Sample", maxLines = 1, softWrap = false)
                        }
                    }
                    Text(
                        text = when {
                            decodedVin != null -> "ISO 3779 VIN: $decodedVin"
                            decodedChassis != null -> "JDM Chassis: $decodedChassis (distinct from 17-char VIN)"
                            else -> "Unrecognized F190 payload"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = if (decodedVin != null || decodedChassis != null) TelemetryEmerald else AmberWarning,
                    )
                }
            }
        }

        // System search + family chips
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        HondaStatTile("SYSTEMS", stats.systems.toString(), CrimsonRedline, Modifier.weight(1f))
                        HondaStatTile("CAN RULES", stats.canRules.toString(), OfficialCyan, Modifier.weight(1f))
                        HondaStatTile("SHOWING", systems.size.toString(), TelemetryEmerald, Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search CANFI, ABS, CVT, SRS, IMA…", color = GunmetalMuted) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan) },
                        singleLine = true,
                        colors = hondaTextFieldColors(OfficialCyan),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        families.forEach { fam ->
                            FilterChip(
                                selected = selectedFamily == fam,
                                onClick = { selectedFamily = fam },
                                label = { Text(fam, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }
                }
            }
        }

        // Systems list
        items(systems, key = { it.name }) { sys ->
            val hasSignals = sys.name in signalSystemSet
            Surface(
                onClick = {
                    if (hasSignals) onInspectSignalSystem(sys.name)
                    else onCopy(sys.name, "${sys.display.ifBlank { sys.name }} (${sys.name} · ${sys.family} · ${sys.type})")
                },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (hasSignals) OfficialCyan.copy(alpha = 0.28f) else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = sys.display.ifBlank { sys.name },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = PureWhite,
                        )
                        Text(
                            text = "${sys.name} · ${sys.type}" + if (hasSignals) " · Tap for signals" else "",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = if (hasSignals) OfficialCyan else GunmetalMuted,
                        )
                    }
                    MiniBadge(sys.family.ifBlank { "—" }, OfficialCyan)
                }
            }
        }

        // Sample CAN discovery rules summary
        item {
            Text(
                text = "HDS 29-BIT CAN DISCOVERY RULES (${stats.canRules} TOTAL)",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
                color = SteelSilver,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        items(canRules.entries.take(24).toList(), key = { "addr_${it.key}" }) { (addr, rules) ->
            val txHex = HondaVcan.txHeaderHex(addr)
            val rxHex = HondaVcan.rxHeaderHex(addr)
            Surface(
                onClick = {
                    val summary = rules.joinToString("\n") { "${it.systemType}: ${it.ruleText}" }
                    onCopy(String.format(Locale.US, "0x%02X rules", addr), "TX=$txHex RX=$rxHex\n$summary")
                },
                color = CarbonSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = String.format(Locale.US, "Address 0x%02X", addr),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = CrimsonRedline,
                        )
                        Text(
                            text = "TX $txHex · RX $rxHex",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = OfficialCyan,
                        )
                    }
                    rules.take(4).forEach { r ->
                        Text(
                            text = "• ${r.systemType}: ${r.ruleText}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = SteelSilver,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (rules.size > 4) {
                        Text("+${rules.size - 4} more rule branch(es)", style = MaterialTheme.typography.labelSmall, color = GunmetalMuted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HondaSignalsTab(
    store: HondaDatabaseStore,
    stats: HondaDatabaseStats,
    initialSystem: String,
    onSystemChanged: (String) -> Unit,
    onCopy: (String, String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var availableSystems by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedSystem by remember(initialSystem) { mutableStateOf(initialSystem.ifBlank { "CANFI" }) }
    var didHexText by remember(initialSystem) { mutableStateOf(if (initialSystem.equals("CANFI", ignoreCase = true) || initialSystem.isBlank()) "2610" else "") }
    var signalQuery by remember { mutableStateOf("") }
    var frameHex by remember { mutableStateOf(HondaPresets.SIGNAL_SAMPLES.first().sampleHex) }
    var signals by remember { mutableStateOf<List<HondaSignal>>(emptyList()) }
    var helpCache by remember { mutableStateOf<Map<String, HondaSignalHelp?>>(emptyMap()) }
    var expandedSignalId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        availableSystems = runCatching { store.signalSystems() }.getOrDefault(listOf("CANFI"))
    }

    val cleanedDid = remember(didHexText) { didHexText.trim().removePrefix("0x").removePrefix("0X") }
    val didInt = remember(cleanedDid) { cleanedDid.toIntOrNull(16) }
    val didInvalid = cleanedDid.isNotEmpty() && didInt == null

    LaunchedEffect(selectedSystem, didInt, signalQuery) {
        signals = runCatching {
            store.searchSignals(
                system = selectedSystem,
                didFilter = didInt,
                query = signalQuery,
                limit = 60,
            )
        }.getOrDefault(emptyList())
    }

    val frameBytes = remember(frameHex) { HondaSignalDecoder.parseHexBytes(frameHex) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("honda_signals_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        HondaStatTile("SIGNALS", String.format(Locale.US, "%,d", stats.signals), OfficialCyan, Modifier.weight(1f))
                        HondaStatTile("CONVERTERS", String.format(Locale.US, "%,d", stats.converters), TelemetryEmerald, Modifier.weight(1f))
                        HondaStatTile("SIG HELP", String.format(Locale.US, "%,d", stats.signalHelpEntries), AmberWarning, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val quickSystems = (listOf(selectedSystem, "CANFI", "CANAT", "CANABS", "CANSRS", "CANEPS") + availableSystems).distinct().take(20)
                        quickSystems.forEach { sys ->
                            FilterChip(
                                selected = selectedSystem == sys,
                                onClick = {
                                    selectedSystem = sys
                                    expandedSignalId = null
                                    onSystemChanged(sys)
                                    didHexText = if (sys == "CANFI") "2610" else ""
                                },
                                label = { Text(sys, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OfficialCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = OfficialCyan,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = didHexText,
                            onValueChange = { didHexText = it.uppercase(Locale.US) },
                            label = { Text("DID (hex)") },
                            placeholder = { Text("All") },
                            singleLine = true,
                            colors = hondaTextFieldColors(OfficialCyan),
                            modifier = Modifier.weight(0.75f),
                        )
                        OutlinedTextField(
                            value = signalQuery,
                            onValueChange = { signalQuery = it },
                            label = { Text("Symbol / Name") },
                            singleLine = true,
                            colors = hondaTextFieldColors(OfficialCyan),
                            modifier = Modifier.weight(1.45f),
                        )
                    }
                    if (didInvalid) {
                        Text(
                            text = "Invalid hex DID '$didHexText' — showing all DIDs for $selectedSystem.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarning,
                        )
                    }
                    OutlinedTextField(
                        value = frameHex,
                        onValueChange = { frameHex = it },
                        label = { Text("Offline Hex Frame Payload (${frameBytes.size} bytes)") },
                        singleLine = false,
                        maxLines = 3,
                        colors = hondaTextFieldColors(TelemetryEmerald),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HondaPresets.SIGNAL_SAMPLES.forEach { preset ->
                            OutlinedButton(
                                onClick = {
                                    selectedSystem = preset.system
                                    didHexText = String.format(Locale.US, "%04X", preset.did)
                                    frameHex = preset.sampleHex
                                },
                            ) {
                                Text(preset.didHex, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        if (signals.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No signals match filter",
                    subtitle = "Clear the DID field to browse all signals for $selectedSystem.",
                )
            }
        } else {
            items(signals, key = { "${it.system}_${it.did}_${it.id}" }) { sig ->
                val sigKey = "${sig.system}_${sig.did}_${sig.id}"
                val expanded = expandedSignalId == sigKey
                val reading = remember(sig, frameBytes) {
                    if (frameBytes.isNotEmpty()) HondaSignalDecoder.decode(sig, frameBytes) else null
                }
                val conv = sig.converters.firstOrNull()
                val helpCacheKey = "${sig.system}:${sig.symbol}"
                val helpEntry = helpCache[helpCacheKey]

                Surface(
                    onClick = {
                        expandedSignalId = if (expanded) null else sigKey
                        if (!expanded && !helpCache.containsKey(helpCacheKey)) {
                            scope.launch {
                                val h = runCatching { store.signalHelp(sig.system, sig.symbol) }.getOrNull()
                                helpCache = helpCache + (helpCacheKey to h)
                            }
                        }
                    },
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
                                    text = "${sig.symbol} — ${sig.description}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = PureWhite,
                                    maxLines = if (expanded) 3 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${sig.didHex} · ${sig.parts.joinToString("+") { "B${it.offset}&0x${it.mask.toString(16).uppercase(Locale.US)}" }}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = GunmetalMuted,
                                )
                            }
                            if (reading != null && reading.error.isEmpty()) {
                                Surface(
                                    color = TelemetryEmerald.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = reading.display(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = TelemetryEmerald,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            } else {
                                MiniBadge(sig.outUnit.ifBlank { "raw" }, SteelSilver)
                            }
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(HairlineDivider))
                                if (conv != null) {
                                    Text(
                                        text = "Converter #${conv.id} (eq ${conv.equation}): ${HondaValueConverter.describeFormula(conv)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = OfficialCyan,
                                    )
                                    if (conv.states.isNotEmpty()) {
                                        Text(
                                            text = "States: " + conv.states.take(6).joinToString(" · ") { "${it.low.toInt()}→${it.text}" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SteelSilver,
                                        )
                                    }
                                }
                                if (reading != null) {
                                    Text(
                                        text = if (reading.error.isEmpty()) "Raw: ${reading.rawText}  →  ${reading.display()}" else reading.error,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = if (reading.error.isEmpty()) TelemetryEmerald else AmberWarning,
                                    )
                                }
                                if (helpEntry != null && helpEntry.body.isNotBlank()) {
                                    Surface(
                                        color = ElevatedPanel,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = helpEntry.body.take(1200),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SteelSilver,
                                            modifier = Modifier.padding(8.dp),
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        onCopy(sig.symbol, "${sig.system} ${sig.didHex} ${sig.symbol} (${sig.description}): ${reading?.display() ?: sig.outUnit}")
                                    },
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy Signal", maxLines = 1, softWrap = false)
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
private fun HondaDiagHAndSafetyTab(
    store: HondaDatabaseStore,
    stats: HondaDatabaseStats,
    onCopy: (String, String) -> Unit,
) {
    var diaghSystems by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedSystem by remember { mutableStateOf("ABSNK12") }
    var bitMap by remember { mutableStateOf<List<HondaDiagHDtcBit>>(emptyList()) }
    var byteInput by remember { mutableStateOf("0:07") }

    LaunchedEffect(Unit) {
        val list = runCatching { store.diaghSystems() }.getOrDefault(emptyList())
        diaghSystems = list
        if (list.isNotEmpty() && selectedSystem !in list) selectedSystem = list.first()
    }

    LaunchedEffect(selectedSystem) {
        bitMap = runCatching { store.diaghDtcMap(selectedSystem) }.getOrDefault(emptyList())
    }

    val decoded = remember(bitMap, byteInput) {
        val bytes = HondaDiagHDtcDecoder.parseAddressBytes(byteInput)
        HondaDiagHDtcDecoder.decode(bitMap, bytes)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("honda_diagh_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // DIAG-H bit-mapped DTC decoder
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "DIAG-H BIT-MAPPED DTC DECODER",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Text(
                        text = "Decodes K-line/DIAG-H readout bytes against ${String.format(Locale.US, "%,d", stats.diaghBits)} HDS bit mappings (single-bit = confirmed, multi-bit = uncertain).",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        diaghSystems.forEach { sys ->
                            FilterChip(
                                selected = selectedSystem == sys,
                                onClick = { selectedSystem = sys },
                                label = { Text(sys, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonRedline.copy(alpha = 0.24f),
                                    selectedLabelColor = PureWhite,
                                    containerColor = ElevatedPanel,
                                    labelColor = SteelSilver,
                                ),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = byteInput,
                        onValueChange = { byteInput = it },
                        label = { Text("Module Bytes (addr:hex, e.g. 0:07, 1:02)") },
                        singleLine = true,
                        colors = hondaTextFieldColors(CrimsonRedline),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        HondaStatTile("PRESENT", decoded.present.size.toString(), CrimsonRedline, Modifier.weight(1f))
                        HondaStatTile("UNCERTAIN", decoded.uncertain.size.toString(), AmberWarning, Modifier.weight(1f))
                        HondaStatTile("UNREAD", decoded.unreadAddresses.size.toString(), GunmetalMuted, Modifier.weight(1f))
                    }
                    if (decoded.present.isNotEmpty()) {
                        Surface(
                            color = CrimsonRedline.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Confirmed Single-Bit DTCs", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = CrimsonRedline)
                                decoded.present.take(12).forEach { bit ->
                                    Text(
                                        text = "${bit.codeLabel}  (${bit.symbol})  @ addr 0x${bit.address.toString(16).uppercase(Locale.US)} mask 0x${bit.mask.toString(16).uppercase(Locale.US)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        color = PureWhite,
                                    )
                                }
                            }
                        }
                    }
                    if (decoded.uncertain.isNotEmpty()) {
                        Text(
                            text = "Uncertain (multi-bit masks): " + decoded.uncertain.joinToString(", ") { it.codeLabel },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = AmberWarning,
                        )
                    }
                }
            }
        }

        // Read-only UDS safety policy matrix
        item {
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(18.dp))
                        Text(
                            text = "READ-ONLY UDS SAFETY ALLOWLIST",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite,
                        )
                    }
                    HondaUdsAllowlist.POLICY_MATRIX.forEach { rule ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            MiniBadge(rule.sidHex, if (rule.allowed) TelemetryEmerald else CrimsonRedline)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.name, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = PureWhite)
                                Text(rule.policy, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
                            }
                        }
                    }
                }
            }
        }

        // Attribution / GPL-3.0-or-later license card
        item {
            Surface(
                onClick = {
                    onCopy(
                        "HondaDiagnosticSuite Attribution",
                        "HondaDiagnosticSuite (https://github.com/huhwhatbruh/HondaDiagnosticSuite, commit 501d4ba) — GPL-3.0-or-later. Database: ${stats.source}.",
                    )
                },
                color = ElevatedPanel,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SOURCE & LICENSE (GPL-3.0-OR-LATER)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                        color = OfficialCyan,
                    )
                    Text(
                        text = "Derived from HondaDiagnosticSuite (commit 501d4ba, GPL-3.0-or-later). Database metadata: ${stats.source}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SteelSilver,
                    )
                    Text(
                        text = "Upstream note: hondascan.db is derived from Honda HDS 3.105.12 diagnostic tables for interoperability; the GPL covers project code, not Honda's rights in original data. See THIRD_PARTY_NOTICES.md.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GunmetalMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun HondaStatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                ),
                color = color,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.4.sp),
                color = GunmetalMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyStateCard(title: String, subtitle: String) {
    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HairlineDivider),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = PureWhite)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GunmetalMuted)
        }
    }
}

@Composable
private fun hondaTextFieldColors(accent: Color) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = accent,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedLabelColor = accent,
    unfocusedLabelColor = GunmetalMuted,
    focusedContainerColor = ElevatedPanel,
    unfocusedContainerColor = ElevatedPanel,
)

private fun dtcKey(info: HondaDtcInfo): String =
    "${info.system}_${info.code}_${info.subcode}_${info.hondaCode}_${if (info.temporary) 1 else 0}"

private fun formatDtcShare(info: HondaDtcInfo): String = buildString {
    append("Honda HDS DTC: ${info.code}")
    if (info.hondaCode.isNotBlank()) append(" (${info.hondaCode})")
    append("\nSystem: ${info.system}")
    if (info.subcode != 0) append(" | Subcode: ${info.subcode}")
    if (info.temporary) append(" | Temporary")
    append("\nDescription: ${info.description}")
    if (info.helpText.isNotBlank()) {
        append("\n\nHDS Help:\n")
        append(info.helpText)
    }
    append("\n\nSource: HondaDiagnosticSuite (GPL-3.0-or-later) / HDS 3.105.12")
}
