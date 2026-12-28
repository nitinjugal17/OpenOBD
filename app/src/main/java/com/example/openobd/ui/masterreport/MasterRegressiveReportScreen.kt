package com.example.openobd.ui.masterreport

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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.masterreport.MasterRegressiveReport
import com.example.openobd.domain.masterreport.SavedRepairManualFile
import com.example.openobd.domain.obdex.ObdexDetail
import com.example.openobd.domain.obdex.ObdexFilter
import com.example.openobd.domain.obdex.ObdexIndexEntry
import com.example.openobd.domain.obdex.ObdexPidSpec
import com.example.openobd.domain.obdex.ObdexPidValidationFinding
import com.example.openobd.domain.vitals.DiscrepancySeverity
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

private enum class MasterTab(val label: String) {
    REPORT("Regressive"),
    MANUAL("Repair Manual"),
    OBDEX("OBDex 9.5K"),
    PIDS("OBDex PIDs"),
}

data class MasterReportUiState(
    val isLoading: Boolean = false,
    val isFetchingDiyGuides: Boolean = false,
    val report: MasterRegressiveReport? = null,
    val savedManuals: List<SavedRepairManualFile> = emptyList(),
    val obdexResults: List<ObdexIndexEntry> = emptyList(),
    val expandedObdexDetail: ObdexDetail? = null,
    val obdexPids: List<ObdexPidSpec> = emptyList(),
    val error: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterRegressiveReportScreen(
    uiState: MasterReportUiState,
    onRefresh: () -> Unit,
    onFetchDiyGuides: () -> Unit,
    onSaveManual: (String, String) -> Unit,
    onDeleteManual: (String) -> Unit,
    onSearchObdex: (String, ObdexFilter) -> Unit,
    onLoadObdexDetail: (String) -> Unit,
    onOpen3dCar: () -> Unit,
    onOpenVpicGuides: () -> Unit,
    onAnalyzeDtc: (String) -> Unit,
    onShareMarkdown: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(MasterTab.REPORT) }
    var obdexQuery by remember { mutableStateOf("") }
    var obdexFilter by remember { mutableStateOf(ObdexFilter.ALL) }

    BackHandler { onClose() }

    LaunchedEffect(activeTab, uiState.report?.obdexStats?.loaded) {
        if (activeTab == MasterTab.OBDEX && uiState.obdexResults.isEmpty()) {
            onSearchObdex(obdexQuery, obdexFilter)
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        onShowMessage("Copied $label.")
    }

    val modeLabel = uiState.report?.dataModeLabel ?: "OFFLINE"
    val modeColor = when (modeLabel) {
        "LIVE" -> TelemetryEmerald
        "SIM" -> AmberWarning
        else -> SteelSilver
    }

    Surface(modifier = modifier.fillMaxSize().testTag("master_report_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("master_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Master Regressive Report & Manual",
                                color = PureWhite,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "OBDex CC0 (9,533 DTCs + 132 PIDs) · All 17 Libs & Tools · DIY Repair Manual",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MPill(modeLabel, modeColor)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MasterTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                color = if (selected) OfficialCyan else ElevatedPanel,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = tab }
                                    .testTag("master_tab_${tab.name.lowercase(Locale.US)}"),
                            ) {
                                Text(
                                    text = tab.label,
                                    color = if (selected) Color(0xFF041016) else PureWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            when (activeTab) {
                MasterTab.REPORT -> RegressiveReportTab(
                    uiState = uiState,
                    onRefresh = onRefresh,
                    onCopyMd = { copyToClipboard("Master Regressive Report", it) },
                    onShareMd = { onShareMarkdown("OpenOBD AI Master Regressive Report", it) },
                    onOpen3dCar = onOpen3dCar,
                    onJumpManual = { activeTab = MasterTab.MANUAL },
                    onAnalyzeDtc = onAnalyzeDtc,
                )

                MasterTab.MANUAL -> RepairManualTab(
                    uiState = uiState,
                    onFetchDiyGuides = onFetchDiyGuides,
                    onSaveManual = onSaveManual,
                    onDeleteManual = onDeleteManual,
                    onCopyMd = { copyToClipboard("DIY Repair Manual", it) },
                    onShareMd = { onShareMarkdown("OpenOBD AI DIY Repair Manual", it) },
                    onOpenVpicGuides = onOpenVpicGuides,
                    onOpen3dCar = onOpen3dCar,
                )

                MasterTab.OBDEX -> ObdexBrowserTab(
                    query = obdexQuery,
                    filter = obdexFilter,
                    results = uiState.obdexResults,
                    expanded = uiState.expandedObdexDetail,
                    totalCodes = uiState.report?.obdexStats?.totalCodes ?: 0,
                    diyCodes = uiState.report?.obdexStats?.diyCodes ?: 0,
                    onQueryChange = {
                        obdexQuery = it
                        onSearchObdex(it, obdexFilter)
                    },
                    onFilterChange = {
                        obdexFilter = it
                        onSearchObdex(obdexQuery, it)
                    },
                    onSelectCode = onLoadObdexDetail,
                    onAnalyzeDtc = onAnalyzeDtc,
                )

                MasterTab.PIDS -> ObdexPidsTab(
                    pids = uiState.obdexPids,
                    liveFindings = uiState.report?.obdexLivePidFindings.orEmpty(),
                    modeLabel = modeLabel,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegressiveReportTab(
    uiState: MasterReportUiState,
    onRefresh: () -> Unit,
    onCopyMd: (String) -> Unit,
    onShareMd: (String) -> Unit,
    onOpen3dCar: () -> Unit,
    onJumpManual: () -> Unit,
    onAnalyzeDtc: (String) -> Unit,
) {
    val report = uiState.report
    if (uiState.isLoading && report == null) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = OfficialCyan)
            Spacer(Modifier.size(10.dp))
            Text("Building master regressive report across all 17 sources…", color = SteelSilver, fontSize = 12.sp)
        }
        return
    }
    if (report == null) return

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        uiState.error?.let { err ->
            item {
                Surface(color = CrimsonRedline.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.5f)), modifier = Modifier.fillMaxWidth()) {
                    Text(err, color = CrimsonRedline, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
                }
            }
        }

        item {
            val hColor = when (report.healthLabel) {
                "HEALTHY" -> TelemetryEmerald
                "WATCH" -> OfficialCyan
                "ACTION" -> AmberWarning
                else -> CrimsonRedline
            }
            MCard(report.vehicleLabel) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MPill("${report.healthLabel} ${report.overallHealthScore}/100", hColor)
                    MPill("${report.sourceMatrix.count { it.active }}/${report.sourceMatrix.size} SOURCES", OfficialCyan)
                    MPill("OBDex ${report.obdexStats.totalCodes}", TelemetryEmerald)
                    if (report.vin.isNotBlank()) MPill(report.vin, SteelSilver)
                }
                Text(report.executiveSummary, color = SteelSilver, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onRefresh,
                        enabled = !uiState.isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("master_refresh"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (uiState.isLoading) "Running…" else "Refresh", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onJumpManual, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Filled.Build, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Repair Manual", color = TelemetryEmerald, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onOpen3dCar, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("3D Car Check", color = OfficialCyan, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onCopyMd(report.markdownReport) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy MD", color = PureWhite, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onShareMd(report.markdownReport) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", color = PureWhite, fontSize = 11.sp)
                    }
                }
            }
        }

        // Multi-trip regression card
        item {
            val reg = report.regressionReport
            MCard("Multi-Trip Regressive Analysis (${report.tripCountForVehicle} saved trips)") {
                if (reg == null) {
                    Text(
                        "Record 2 or more trips with Vital Snapshots auto-logging to unlock baseline-vs-current regression deltas (voltage sag, coolant creep, LTFT/STFT drift, DPF soot, EGT spikes, TPMS leaks & new/cleared DTCs).",
                        color = GunmetalMuted,
                        fontSize = 11.sp,
                    )
                } else {
                    val rc = when (reg.overallSeverity) {
                        DiscrepancySeverity.CRITICAL -> CrimsonRedline
                        DiscrepancySeverity.WARNING -> AmberWarning
                        DiscrepancySeverity.INFO -> OfficialCyan
                        DiscrepancySeverity.OK -> TelemetryEmerald
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MPill("REGRESSION: ${reg.overallSeverity.label.uppercase(Locale.US)}", rc)
                        MPill("${reg.baselineLabel} → ${reg.targetLabel}", SteelSilver)
                    }
                    Text(reg.headlineSummary, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    if (reg.newDtcs.isNotEmpty()) Text("New DTCs: ${reg.newDtcs.joinToString(", ")}", color = CrimsonRedline, fontSize = 10.sp)
                    if (reg.clearedDtcs.isNotEmpty()) Text("Cleared DTCs: ${reg.clearedDtcs.joinToString(", ")}", color = TelemetryEmerald, fontSize = 10.sp)
                    reg.deltas.take(8).forEach { d ->
                        val dc = when (d.severity) {
                            DiscrepancySeverity.CRITICAL -> CrimsonRedline
                            DiscrepancySeverity.WARNING -> AmberWarning
                            DiscrepancySeverity.INFO -> OfficialCyan
                            DiscrepancySeverity.OK -> TelemetryEmerald
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.label, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(d.insight, color = GunmetalMuted, fontSize = 9.sp)
                            }
                            MPill(d.severity.label.uppercase(Locale.US), dc)
                        }
                    }
                }
            }
        }

        // OBDex Live PID range validation
        if (report.obdexLivePidFindings.isNotEmpty()) {
            item {
                val okCnt = report.obdexLivePidFindings.count { it.inRange }
                MCard("OBDex Live Mode-01 Range Check ($okCnt/${report.obdexLivePidFindings.size} OK)") {
                    report.obdexLivePidFindings.forEach { f ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${f.modePid} · ${f.name}", color = PureWhite, fontSize = 11.sp)
                                Text(f.note, color = if (f.inRange) GunmetalMuted else CrimsonRedline, fontSize = 9.sp)
                            }
                            MPill(
                                "${String.format(Locale.US, "%.1f", f.value)} ${f.unit}",
                                if (f.inRange) TelemetryEmerald else CrimsonRedline,
                            )
                        }
                    }
                }
            }
        }

        // Tool digest
        if (report.toolDigest.isNotEmpty()) {
            item {
                MCard("All-Tool Subsystem Digest") {
                    report.toolDigest.forEach { t ->
                        val c = when (t.status) {
                            "CRIT" -> CrimsonRedline
                            "WARN" -> AmberWarning
                            "OK" -> TelemetryEmerald
                            else -> GunmetalMuted
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.label, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(t.detail, color = GunmetalMuted, fontSize = 9.sp)
                            }
                            MPill(t.value, c)
                        }
                    }
                }
            }
        }

        // Active DTCs summary linking to AI + Manual
        if (report.repairManual.dtcChapters.isNotEmpty()) {
            item {
                MCard("Collated Fault Codes (${report.repairManual.dtcChapters.size})") {
                    report.repairManual.dtcChapters.forEach { ch ->
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineDivider),
                            modifier = Modifier.fillMaxWidth().clickable { onAnalyzeDtc(ch.code) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(ch.code, color = OfficialCyan, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                    MPill(ch.severityBadge, if (ch.severityBadge == "CRITICAL") CrimsonRedline else AmberWarning)
                                    if (ch.diyBadge.isNotBlank()) MPill(ch.diyBadge, TelemetryEmerald)
                                    if (ch.costHoursLabel.isNotBlank()) MPill(ch.costHoursLabel, SteelSilver)
                                }
                                Text(ch.title, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                if (ch.affectedParts.isNotEmpty()) {
                                    Text("3D Car: ${ch.affectedParts.joinToString(", ") { it.shortLabel }}", color = GunmetalMuted, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 17-source tandem matrix
        item {
            MCard("All-Library & Tool Tandem Matrix (${report.sourceMatrix.count { it.active }}/${report.sourceMatrix.size})") {
                report.sourceMatrix.forEach { s ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.name, color = if (s.active) PureWhite else GunmetalMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(s.summary, color = GunmetalMuted, fontSize = 9.sp)
                        }
                        MPill(if (s.active) s.licenseOrMode else "OFF", if (s.active) TelemetryEmerald else GunmetalMuted)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepairManualTab(
    uiState: MasterReportUiState,
    onFetchDiyGuides: () -> Unit,
    onSaveManual: (String, String) -> Unit,
    onDeleteManual: (String) -> Unit,
    onCopyMd: (String) -> Unit,
    onShareMd: (String) -> Unit,
    onOpenVpicGuides: () -> Unit,
    onOpen3dCar: () -> Unit,
) {
    val manual = uiState.report?.repairManual ?: return
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            MCard("Unified DIY Repair Manual — ${manual.vehicleLabel}") {
                Text(
                    "Assembles resolution steps from OBDex CC0, iFixit API 2.0, Honda HDS 36K, Caruspex (causes/checks/resets), Wal33D OEM checks, OBDium J2012, Core DB & your PDF Manuals into one exportable manual.",
                    color = SteelSilver,
                    fontSize = 10.sp,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onFetchDiyGuides,
                        enabled = !uiState.isFetchingDiyGuides,
                        colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("manual_fetch_diy"),
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (uiState.isFetchingDiyGuides) "Fetching…" else "Fetch DIY Guides", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { onSaveManual(manual.vehicleLabel, manual.markdownContent) },
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("manual_save_offline"),
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save Manual", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onCopyMd(manual.markdownContent) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy MD", color = PureWhite, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onShareMd(manual.markdownContent) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", color = PureWhite, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onOpenVpicGuides, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(10.dp)) {
                        Text("iFixit Tab", color = OfficialCyan, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onOpen3dCar, border = BorderStroke(1.dp, AmberWarning), shape = RoundedCornerShape(10.dp)) {
                        Text("3D Car", color = AmberWarning, fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            MCard("1. Safety & Triage Warnings") {
                manual.safetyWarnings.forEach { w ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(14.dp))
                        Text(w, color = PureWhite, fontSize = 10.sp)
                    }
                }
            }
        }

        item {
            MCard("2. Vehicle Specifications & DLC Socket") {
                manual.vehicleSpecLines.forEach { line ->
                    Text("• $line", color = SteelSilver, fontSize = 10.sp)
                }
            }
        }

        if (manual.serviceResets.isNotEmpty()) {
            item {
                MCard("3. Service / Oil Reset Guides (${manual.serviceResets.size})") {
                    manual.serviceResets.forEach { r ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(r.title, color = OfficialCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(r.stepsSummary, color = SteelSilver, fontSize = 10.sp)
                        }
                        HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        }

        item {
            MCard("4. Fault Resolution Chapters (${manual.dtcChapters.size})") {
                if (manual.dtcChapters.isEmpty()) {
                    Text("No active DTCs loaded right now. Scan a connected vehicle (or Demo Mode) to generate fault-specific repair chapters automatically.", color = GunmetalMuted, fontSize = 11.sp)
                } else {
                    manual.dtcChapters.forEach { ch ->
                        Surface(color = ElevatedPanel, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, HairlineDivider), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${ch.code} — ${ch.title}", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    MPill(ch.severityBadge, if (ch.severityBadge == "CRITICAL") CrimsonRedline else AmberWarning)
                                    if (ch.diyBadge.isNotBlank()) MPill(ch.diyBadge, TelemetryEmerald)
                                    if (ch.costHoursLabel.isNotBlank()) MPill(ch.costHoursLabel, SteelSilver)
                                }
                                Text(ch.overview, color = SteelSilver, fontSize = 10.sp)
                                if (ch.wal33dOemNote.isNotBlank()) Text("OEM Check: ${ch.wal33dOemNote}", color = AmberWarning, fontSize = 10.sp)
                                if (ch.rankedCauses.isNotEmpty()) {
                                    Text("Likely Causes:", color = OfficialCyan, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    ch.rankedCauses.forEach { Text("• $it", color = SteelSilver, fontSize = 10.sp) }
                                }
                                if (ch.diagnosticSteps.isNotEmpty()) {
                                    Text("Diagnostic Steps:", color = TelemetryEmerald, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                    ch.diagnosticSteps.forEachIndexed { idx, s -> Text("${idx + 1}. $s", color = PureWhite, fontSize = 10.sp) }
                                }
                                if (ch.hondaHdsHelp.isNotBlank()) Text("Honda HDS Help: ${ch.hondaHdsHelp}", color = SteelSilver, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            MCard("5. DIY Step-by-Step Guides — iFixit API 2.0 (${manual.diyGuides.size})") {
                if (manual.diyGuides.isEmpty()) {
                    Text("No cached DIY guides yet. Tap 'Fetch DIY Guides' above (or browse iFixit Tab) to pull real step-by-step repair instructions offline.", color = GunmetalMuted, fontSize = 11.sp)
                } else {
                    manual.diyGuides.forEach { g ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(g.summary.title, color = OfficialCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("${g.summary.difficulty} · ${g.summary.timeRequired} · ${g.steps.size} steps · ${g.tools.size} tools", color = SteelSilver, fontSize = 9.sp)
                            if (g.tools.isNotEmpty()) Text("Tools: ${g.tools.joinToString(", ")}", color = GunmetalMuted, fontSize = 9.sp)
                            g.steps.take(3).forEach { s ->
                                Text("${s.orderBy}. ${s.title.ifBlank { "Step" }}: ${s.lines.joinToString(" ").take(120)}", color = SteelSilver, fontSize = 10.sp)
                            }
                        }
                        HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                    }
                }
            }
        }

        if (uiState.savedManuals.isNotEmpty()) {
            item {
                MCard("Saved Offline Manuals (${uiState.savedManuals.size})") {
                    uiState.savedManuals.forEach { sm ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sm.fileName, color = PureWhite, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text("${(sm.sizeBytes / 1024.0).let { String.format(Locale.US, "%.1f KB", it) }} · saved offline", color = GunmetalMuted, fontSize = 9.sp)
                            }
                            IconButton(onClick = { onDeleteManual(sm.absolutePath) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete manual", tint = CrimsonRedline, modifier = Modifier.size(16.dp))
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
private fun ObdexBrowserTab(
    query: String,
    filter: ObdexFilter,
    results: List<ObdexIndexEntry>,
    expanded: ObdexDetail?,
    totalCodes: Int,
    diyCodes: Int,
    onQueryChange: (String) -> Unit,
    onFilterChange: (ObdexFilter) -> Unit,
    onSelectCode: (String) -> Unit,
    onAnalyzeDtc: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search $totalCodes OBDex CC0 codes ($diyCodes DIY OK)…", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear", tint = SteelSilver, modifier = Modifier.size(16.dp))
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OfficialCyan,
                    unfocusedBorderColor = HairlineDivider,
                    focusedTextColor = PureWhite,
                    unfocusedTextColor = PureWhite,
                    cursorColor = OfficialCyan,
                    focusedContainerColor = ElevatedPanel,
                    unfocusedContainerColor = ElevatedPanel,
                ),
                modifier = Modifier.fillMaxWidth().testTag("obdex_search_input"),
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ObdexFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { onFilterChange(f) },
                        label = { Text(f.label, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan),
                    )
                }
            }
        }
        item {
            Text("Dataset: foerbsnavi/OBDex (CC0 1.0 Public Domain data / MIT code, commit 9ba1ffa). Tap any code to load full prose shard.", color = GunmetalMuted, fontSize = 9.sp)
        }
        items(results, key = { it.code }) { entry ->
            val isExp = expanded?.index?.code == entry.code
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (isExp) OfficialCyan else HairlineDivider),
                modifier = Modifier.fillMaxWidth().clickable { onSelectCode(entry.code) },
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                        Text(entry.code, color = OfficialCyan, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        MPill(entry.categoryLabel, SteelSilver)
                        if (entry.diyPossible) MPill("DIY", TelemetryEmerald)
                        if (entry.limpModePossible) MPill("LIMP", CrimsonRedline)
                        if (entry.costRangeLabel.isNotBlank()) MPill(entry.costRangeLabel, AmberWarning)
                    }
                    Text(entry.title, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    if (isExp && expanded != null) {
                        HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                        Text(expanded.description, color = SteelSilver, fontSize = 10.sp)
                        if (expanded.affectedCar3dParts.isNotEmpty()) {
                            Text("3D Car Hardware: ${expanded.affectedCar3dParts.joinToString(", ") { it.title }}", color = OfficialCyan, fontSize = 10.sp)
                        }
                        if (expanded.causes.isNotEmpty()) {
                            Text("Likely Causes:", color = TelemetryEmerald, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                            expanded.causes.forEach { c ->
                                Text("• [${c.likelihood.uppercase(Locale.US)}] ${c.label}", color = SteelSilver, fontSize = 10.sp)
                            }
                        }
                        if (expanded.symptoms.isNotEmpty()) {
                            Text("Symptoms: ${expanded.symptoms.joinToString(" · ")}", color = GunmetalMuted, fontSize = 10.sp)
                        }
                        if (expanded.relatedCodes.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Related:", color = GunmetalMuted, fontSize = 9.sp)
                                expanded.relatedCodes.forEach { rc ->
                                    Surface(color = ElevatedPanel, shape = RoundedCornerShape(4.dp), border = BorderStroke(0.5.dp, OfficialCyan.copy(alpha = 0.4f)), modifier = Modifier.clickable { onSelectCode(rc) }) {
                                        Text(rc, color = OfficialCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                        OutlinedButton(onClick = { onAnalyzeDtc(entry.code) }, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                            Text("Analyze with Race Engineer (All Libs)", color = TelemetryEmerald, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ObdexPidsTab(
    pids: List<ObdexPidSpec>,
    liveFindings: List<ObdexPidValidationFinding>,
    modeLabel: String,
) {
    val liveByKey = liveFindings.associateBy { it.modePid }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            MCard("OBDex Mode-01 & Mode-09 PID Specs (${pids.size})") {
                Text(
                    if (liveFindings.isEmpty()) "Mode: $modeLabel — connect OBD adapter or Demo Mode for live physical-range checks."
                    else "Mode: $modeLabel — validating ${liveFindings.size} live sensor(s) against OBDex min/max bounds.",
                    color = SteelSilver,
                    fontSize = 10.sp,
                )
            }
        }
        items(pids, key = { it.key }) { p ->
            val live = liveByKey[p.key]
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, when {
                    live == null -> HairlineDivider
                    live.inRange -> TelemetryEmerald.copy(alpha = 0.5f)
                    else -> CrimsonRedline.copy(alpha = 0.7f)
                }),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("0x${p.mode}${p.pid}", color = OfficialCyan, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        Text(p.name, color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (live != null) {
                            MPill(
                                "${String.format(Locale.US, "%.1f", live.value)} ${p.unit}",
                                if (live.inRange) TelemetryEmerald else CrimsonRedline,
                            )
                        } else if (p.unit.isNotBlank()) {
                            MPill(p.unit, SteelSilver)
                        }
                    }
                    if (p.formula.isNotBlank()) Text("Formula: ${p.formula} (${p.bytes}B)", color = GunmetalMuted, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    if (p.minValue != null && p.maxValue != null) Text("Range: ${p.minValue} .. ${p.maxValue} ${p.unit}", color = SteelSilver, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun MCard(title: String, content: @Composable () -> Unit) {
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
private fun MPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
