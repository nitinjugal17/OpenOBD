package com.example.openobd.ui.mechobdium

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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.caruspex.TorqueExpressionEvaluator
import com.example.openobd.domain.mechobdium.MechObdiumCoverageStats
import com.example.openobd.domain.mechobdium.MechObdiumDtcFilter
import com.example.openobd.domain.mechobdium.ObdiumModelPid
import com.example.openobd.domain.mechobdium.ObdiumOfflineExplainer
import com.example.openobd.domain.mechobdium.ObdiumPidInfo
import com.example.openobd.domain.mechobdium.ObdiumReplayEntry
import com.example.openobd.domain.mechobdium.SyncedMechObdiumDtc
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
import java.util.Locale

private enum class MoTab(val label: String) {
    DTCS("DTCs"),
    GME_PIDS("GME PIDs"),
    MODE01("Mode 01"),
    REPLAY_SYNC("Replay & Sync"),
}

/**
 * Offline unified hub for `speed785/open-mechanic` (`MIT`) and `provrb/obdium` (`GPL-3.0`),
 * synced seamlessly with OpenOBD AI's DTC Analyzer, Custom PID Editor, Vehicle 360°, and 1-Click Check.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpenMechanicObdiumScreen(
    stats: MechObdiumCoverageStats,
    searchDtcs: (String, MechObdiumDtcFilter) -> List<SyncedMechObdiumDtc>,
    searchModelPids: (String) -> List<ObdiumModelPid>,
    evaluatePidHex: (String, String) -> Result<Double>,
    searchPidInfos: (String) -> List<ObdiumPidInfo>,
    searchReplay: (String, String) -> List<ObdiumReplayEntry>,
    onImportAllModelPids: () -> Unit,
    onImportSingleModelPid: (ObdiumModelPid) -> Unit,
    onAnalyzeDtc: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    initialQuery: String = "",
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    val clipboard = LocalClipboardManager.current

    var activeTab by remember { mutableStateOf(MoTab.DTCS) }
    var dtcQuery by remember(initialQuery) { mutableStateOf(initialQuery) }
    var dtcFilter by remember { mutableStateOf(MechObdiumDtcFilter.ALL) }
    var expandedDtc by remember { mutableStateOf<String?>(null) }
    var pidQuery by remember { mutableStateOf("") }
    var testHexInput by remember { mutableStateOf("0B B8") }
    var m01Query by remember { mutableStateOf("") }
    var replayQuery by remember { mutableStateOf("") }
    var replayPrefix by remember { mutableStateOf("") }

    Surface(modifier = modifier.fillMaxSize().testTag("mech_obdium_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("mo_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Open-Mechanic & OBDium", color = PureWhite, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Offline · ${stats.unionUniqueDtcCount} DTCs · ${stats.obdiumModelPidCount} GME PIDs · ${stats.obdiumMode01PidInfoCount} M01 · ${stats.obdiumReplayFrameCount} Replay",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            color = TelemetryEmerald.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                "50.9 KB",
                                color = TelemetryEmerald,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MoTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                color = if (selected) OfficialCyan else ElevatedPanel,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = tab }
                                    .testTag("mo_tab_${tab.name.lowercase(Locale.US)}"),
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (selected) Color(0xFF041016) else PureWhite,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            when (activeTab) {
                MoTab.DTCS -> {
                    val results = remember(dtcQuery, dtcFilter, stats.unionUniqueDtcCount) {
                        searchDtcs(dtcQuery, dtcFilter)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            SearchBox(
                                value = dtcQuery,
                                onValueChange = { dtcQuery = it },
                                placeholder = "Search P/C/B/U code or fault (e.g. P0087, B1201, U0100)…",
                                tag = "mo_dtc_search",
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MechObdiumDtcFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = dtcFilter == f,
                                        onClick = { dtcFilter = f },
                                        label = { Text(f.label, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = OfficialCyan.copy(alpha = 0.2f),
                                            selectedLabelColor = OfficialCyan,
                                        ),
                                    )
                                }
                            }
                        }
                        item {
                            Text(
                                "Showing ${results.size} offline DTCs (synced into Core, Race Engineer, Vehicle 360° & 1-Click Check)",
                                color = GunmetalMuted,
                                fontSize = 10.sp,
                            )
                        }
                        items(results, key = { it.code }) { item ->
                            val isExp = expandedDtc == item.code
                            val sevColor = when (item.severity) {
                                "do_not_drive", "critical" -> CrimsonRedline
                                "warning" -> AmberWarning
                                else -> TelemetryEmerald
                            }
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isExp) sevColor.copy(alpha = 0.7f) else HairlineDivider),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    expandedDtc = if (isExp) null else item.code
                                },
                            ) {
                                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(item.code, color = sevColor, fontWeight = FontWeight.Black, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                                        TagPill(item.severity.uppercase(Locale.US), sevColor)
                                        item.sources.forEach { src ->
                                            TagPill(src, if (src == "Open-Mechanic") OfficialCyan else TelemetryEmerald)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        Text(item.category, color = GunmetalMuted, fontSize = 9.sp)
                                    }
                                    Text(item.title, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    if (isExp) {
                                        item.offlineExplanation?.let { exp ->
                                            Text(
                                                "J2012 Structure: ${exp.system} · ${if (exp.isGeneric) "Generic SAE" else "Manufacturer-specific"}" +
                                                    (exp.area?.let { " · $it" } ?: ""),
                                                color = SteelSilver,
                                                fontSize = 10.sp,
                                            )
                                        }
                                        if (item.openMechanic != null && item.obdiumDescription != null &&
                                            !item.openMechanic.description.equals(item.obdiumDescription, ignoreCase = true)
                                        ) {
                                            Text("OBDium alt: ${item.obdiumDescription}", color = GunmetalMuted, fontSize = 10.sp)
                                        }
                                        Text(ObdiumOfflineExplainer.SAFETY_DISCLAIMER, color = GunmetalMuted, fontSize = 9.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { onAnalyzeDtc(item.code) },
                                                colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Analyze (AI+)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString("${item.code}: ${item.title}"))
                                                    onShowMessage("Copied ${item.code}")
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                border = BorderStroke(1.dp, HairlineDivider),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Copy", color = PureWhite, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                MoTab.GME_PIDS -> {
                    val pids = remember(pidQuery, stats.obdiumModelPidCount) { searchModelPids(pidQuery) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            SearchBox(
                                value = pidQuery,
                                onValueChange = { pidQuery = it },
                                placeholder = "Search GM Extended Mode-22 PID (e.g. 221105, MAF, Coolant)…",
                                tag = "mo_pid_search",
                            )
                        }
                        item {
                            Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = testHexInput,
                                            onValueChange = { testHexInput = it },
                                            label = { Text("Test Hex Bytes (A B…)") },
                                            singleLine = true,
                                            colors = searchColors(),
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(
                                            onClick = onImportAllModelPids,
                                            colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("mo_import_all_pids"),
                                        ) {
                                            Icon(Icons.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Sync 127", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                    }
                                    Text("Evaluated live using OpenOBD's shared TorqueExpressionEvaluator · Sync adds deduplicated Mode-22 PIDs into Custom PID Editor.", color = GunmetalMuted, fontSize = 10.sp)
                                }
                            }
                        }
                        items(pids, key = { it.pid }) { pid ->
                            val evalText = remember(pid.equation, testHexInput) {
                                evaluatePidHex(pid.equation, testHexInput).fold(
                                    onSuccess = { TorqueExpressionEvaluator.formatValue(it, pid.unit) },
                                    onFailure = { "Invalid hex" },
                                )
                            }
                            Surface(color = CarbonSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(pid.pid, color = OfficialCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                            TagPill(pid.model, AmberWarning)
                                            if (pid.unit.isNotBlank()) TagPill(pid.unit, SteelSilver)
                                        }
                                        Text(pid.description, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Formula: ${pid.equation}  →  $evalText", color = TelemetryEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    IconButton(onClick = { onImportSingleModelPid(pid) }) {
                                        Icon(Icons.Filled.PlaylistAdd, contentDescription = "Add PID", tint = OfficialCyan)
                                    }
                                }
                            }
                        }
                    }
                }

                MoTab.MODE01 -> {
                    val infos = remember(m01Query, stats.obdiumMode01PidInfoCount) { searchPidInfos(m01Query) }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item {
                            SearchBox(
                                value = m01Query,
                                onValueChange = { m01Query = it },
                                placeholder = "Search standard Mode 01 PID (e.g. A6, Odometer, DEF, 0C)…",
                                tag = "mo_m01_search",
                            )
                        }
                        items(infos, key = { "${it.mode}${it.pid}" }) { info ->
                            Surface(color = CarbonSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${info.mode}${info.pid}", color = OfficialCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(info.name, color = PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        if (info.formula.isNotBlank()) {
                                            Text("Formula: ${info.formula}", color = GunmetalMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                    if (info.unit.isNotBlank()) TagPill(info.unit, TelemetryEmerald)
                                }
                            }
                        }
                    }
                }

                MoTab.REPLAY_SYNC -> {
                    val replays = remember(replayQuery, replayPrefix, stats.obdiumReplayFrameCount) {
                        searchReplay(replayQuery, replayPrefix)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Surface(color = CarbonSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.45f))) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Filled.Storage, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(16.dp))
                                        Text("Offline Dataset Sync Matrix", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatChip("OPEN-MECH", "${stats.openMechanicDtcCount} DTCs", OfficialCyan)
                                        StatChip("OBDIUM", "${stats.obdiumDtcCount} DTCs", TelemetryEmerald)
                                        StatChip("UNION", "${stats.unionUniqueDtcCount} uniq", TelemetryEmerald)
                                        StatChip("GME PIDS", "${stats.obdiumModelPidCount} M22", AmberWarning)
                                        StatChip("MODE 01", "${stats.obdiumMode01PidInfoCount} refs", OfficialCyan)
                                        StatChip("REPLAY", "${stats.obdiumReplayFrameCount} frames", AmberWarning)
                                    }
                                    Text(
                                        "Synced offline with Core DTC DB, Caruspex (16,121 DTCs / 12,949 recalls), Honda HDS (36K), OBDb (940 repos), opendbc (92 DBCs), Race Engineer AI+, Vehicle 360° & 1-Click Check.",
                                        color = SteelSilver,
                                        fontSize = 10.sp,
                                    )
                                    Text(
                                        "Attribution: speed785/open-mechanic (MIT, fc01063) & provrb/obdium (GPL-3.0, d27529b). Note: OBDium's 67 MB vpic.sqlite.xz NHTSA dump is excluded to keep APK size compact (VIN decoding is already handled offline by Caruspex's 1,279 WMIs + 5,086 model rules + 759 JDM frames).",
                                        color = GunmetalMuted,
                                        fontSize = 9.5.sp,
                                    )
                                }
                            }
                        }
                        item {
                            Text("RECORDED REPLAY FIXTURES (REPLAY ONLY — NEVER LIVE)", color = AmberWarning, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp)
                            Spacer(Modifier.height(4.dp))
                            SearchBox(
                                value = replayQuery,
                                onValueChange = { replayQuery = it },
                                placeholder = "Search request or hex response (e.g. 010C, 03, 7E8)…",
                                tag = "mo_replay_search",
                            )
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("" to "All", "01" to "Mode 01", "02" to "Freeze 02", "03" to "DTC 03", "22" to "Mode 22").forEach { (pfx, lbl) ->
                                    FilterChip(
                                        selected = replayPrefix == pfx,
                                        onClick = { replayPrefix = pfx },
                                        label = { Text(lbl, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AmberWarning.copy(alpha = 0.2f),
                                            selectedLabelColor = AmberWarning,
                                        ),
                                    )
                                }
                            }
                        }
                        items(replays) { entry ->
                            Surface(color = CarbonSurface, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HairlineDivider)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("TX ${entry.request}", color = OfficialCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                        TagPill("REPLAY", AmberWarning)
                                        if (entry.requestType.isNotBlank()) Text(entry.requestType, color = GunmetalMuted, fontSize = 9.sp)
                                    }
                                    Text(entry.response.replace("\n", " "), color = SteelSilver, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
private fun SearchBox(value: String, onValueChange: (String) -> Unit, placeholder: String, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 11.sp) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = SteelSilver, modifier = Modifier.size(16.dp))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = searchColors(),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun searchColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = OfficialCyan,
    unfocusedBorderColor = HairlineDivider,
    focusedTextColor = PureWhite,
    unfocusedTextColor = PureWhite,
    focusedContainerColor = CarbonSurface,
    unfocusedContainerColor = CarbonSurface,
)

@Composable
private fun TagPill(label: String, tint: Color) {
    Surface(
        color = tint.copy(alpha = 0.16f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
    ) {
        Text(label, color = tint, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp))
    }
}

@Composable
private fun StatChip(label: String, value: String, tint: Color) {
    Surface(color = ElevatedPanel, shape = RoundedCornerShape(8.dp)) {
        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
            Text(label, color = GunmetalMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Text(value, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
    }
}
