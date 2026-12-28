package com.example.openobd.ui.connectors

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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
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
import com.example.openobd.domain.connectors.CollatedDtcAnalysis
import com.example.openobd.domain.connectors.CollatedModuleLink
import com.example.openobd.domain.connectors.CollatedModuleTarget
import com.example.openobd.domain.connectors.CollatedSpecComparison
import com.example.openobd.domain.connectors.CollatedVehicleReport
import com.example.openobd.domain.connectors.ConnectorCoverageStats
import com.example.openobd.domain.connectors.DtcAgreementStatus
import com.example.openobd.domain.connectors.Gor3aEngineSpec
import com.example.openobd.domain.connectors.MeterAppVehicleRecord
import com.example.openobd.domain.connectors.SpecComparisonStatus
import com.example.openobd.domain.connectors.Wal33dDtcEntry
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

private enum class ConnectorTab(val label: String) {
    COLLATED("Collated"),
    WAL33D("Wal33D DTCs"),
    GOR3A("gor3a Specs"),
    METERAPP("MeterApp DB"),
}

data class CollatedReportUiState(
    val isLoading: Boolean = false,
    val stats: ConnectorCoverageStats = ConnectorCoverageStats(),
    val report: CollatedVehicleReport? = null,
    val wal33dResults: List<Wal33dDtcEntry> = emptyList(),
    val gor3aResults: List<Gor3aEngineSpec> = emptyList(),
    val meterAppResults: List<MeterAppVehicleRecord> = emptyList(),
    val error: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectorLibsReportScreen(
    uiState: CollatedReportUiState,
    defaultVehicleQuery: String,
    onRefreshReport: () -> Unit,
    onSearchWal33d: (String, String) -> Unit,
    onSearchGor3a: (String) -> Unit,
    onSearchMeterApp: (String, String) -> Unit,
    onApplyWeightToDyno: (Gor3aEngineSpec) -> Unit,
    onAnalyzeDtc: (String) -> Unit,
    onOpenModuleLink: (CollatedModuleTarget, String) -> Unit = { _, _ -> },
    onShareReport: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(ConnectorTab.COLLATED) }
    var walQuery by remember { mutableStateOf("") }
    var walMfr by remember { mutableStateOf("ALL") }
    var gorQuery by remember(defaultVehicleQuery) { mutableStateOf(defaultVehicleQuery) }
    var meterQuery by remember(defaultVehicleQuery) { mutableStateOf(defaultVehicleQuery) }
    var meterType by remember { mutableStateOf("ALL") }

    BackHandler { onClose() }

    LaunchedEffect(activeTab, uiState.stats.loaded) {
        if (!uiState.stats.loaded) return@LaunchedEffect
        when (activeTab) {
            ConnectorTab.WAL33D -> if (uiState.wal33dResults.isEmpty()) onSearchWal33d(walQuery, walMfr)
            ConnectorTab.GOR3A -> if (uiState.gor3aResults.isEmpty()) onSearchGor3a(gorQuery)
            ConnectorTab.METERAPP -> if (uiState.meterAppResults.isEmpty()) onSearchMeterApp(meterQuery, meterType)
            ConnectorTab.COLLATED -> Unit
        }
    }

    val modeLabel = uiState.report?.dataModeLabel ?: "OFFLINE"
    val modeColor = when (modeLabel) {
        "LIVE" -> TelemetryEmerald
        "SIM" -> AmberWarning
        else -> SteelSilver
    }

    Surface(modifier = modifier.fillMaxSize().testTag("connector_libs_screen"), color = ObsidianBlack) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(color = CarbonSurface, tonalElevation = 2.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.testTag("connectors_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Collated Vehicle Report (All Libs)",
                                color = PureWhite,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Wal33D · gor3a · MeterApp · Caruspex · OBDb · opendbc · HDS · OBDex",
                                color = OfficialCyan,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ConnBadge(modeLabel, modeColor)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ConnectorTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                color = if (selected) OfficialCyan else ElevatedPanel,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) OfficialCyan else HairlineDivider),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { activeTab = tab }
                                    .testTag("connectors_tab_${tab.name.lowercase(Locale.US)}"),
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
                ConnectorTab.COLLATED -> CollatedReportTab(
                    uiState = uiState,
                    onRefresh = onRefreshReport,
                    onApplyWeight = onApplyWeightToDyno,
                    onAnalyzeDtc = onAnalyzeDtc,
                    onCopyMarkdown = { md ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Collated Vehicle Report", md))
                        onShowMessage("Copied collated Markdown report.")
                    },
                    onShareMarkdown = onShareReport,
                    onOpenModuleLink = onOpenModuleLink,
                    onJumpTab = { activeTab = it },
                )

                ConnectorTab.WAL33D -> Wal33dTab(
                    query = walQuery,
                    mfrFilter = walMfr,
                    results = uiState.wal33dResults,
                    statsLoaded = uiState.stats.loaded,
                    totalRows = uiState.stats.wal33dRowCount,
                    onQueryChange = {
                        walQuery = it
                        onSearchWal33d(it, walMfr)
                    },
                    onMfrChange = {
                        walMfr = it
                        onSearchWal33d(walQuery, it)
                    },
                    onAnalyzeDtc = onAnalyzeDtc,
                )

                ConnectorTab.GOR3A -> Gor3aTab(
                    query = gorQuery,
                    results = uiState.gor3aResults,
                    totalEngines = uiState.stats.gor3aEngineCount,
                    onQueryChange = {
                        gorQuery = it
                        onSearchGor3a(it)
                    },
                    onApplyWeight = onApplyWeightToDyno,
                )

                ConnectorTab.METERAPP -> MeterAppTab(
                    query = meterQuery,
                    typeFilter = meterType,
                    results = uiState.meterAppResults,
                    totalExpanded = uiState.stats.meterAppExpandedRowCount,
                    totalMakes = uiState.stats.meterAppMakeCount,
                    totalSources = uiState.stats.meterAppSourceCount,
                    onQueryChange = {
                        meterQuery = it
                        onSearchMeterApp(it, meterType)
                    },
                    onTypeChange = {
                        meterType = it
                        onSearchMeterApp(meterQuery, it)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollatedReportTab(
    uiState: CollatedReportUiState,
    onRefresh: () -> Unit,
    onApplyWeight: (Gor3aEngineSpec) -> Unit,
    onAnalyzeDtc: (String) -> Unit,
    onCopyMarkdown: (String) -> Unit,
    onShareMarkdown: (String) -> Unit,
    onOpenModuleLink: (CollatedModuleTarget, String) -> Unit,
    onJumpTab: (ConnectorTab) -> Unit,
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
            Text("Collating Wal33D, gor3a & MeterApp offline bundles…", color = SteelSilver, fontSize = 12.sp)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        uiState.error?.let { err ->
            item {
                Surface(
                    color = CrimsonRedline.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonRedline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(err, color = CrimsonRedline, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
                }
            }
        }

        if (report != null) {
            item {
                val confColor = when (report.consensusConfidence) {
                    "HIGH" -> TelemetryEmerald
                    "MEDIUM" -> OfficialCyan
                    "LOW" -> AmberWarning
                    else -> GunmetalMuted
                }
                ConnCard(report.vehicleLabel) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ConnBadge("CONSENSUS ${report.consensusConfidence} (${report.consensusScore}/100)", confColor)
                        ConnBadge(report.vehicleTypeLabel, OfficialCyan)
                        ConnBadge(report.dataModeLabel, if (report.dataModeLabel == "LIVE") TelemetryEmerald else AmberWarning)
                        if (report.vin.isNotBlank()) ConnBadge("VIN ${report.vin}", SteelSilver)
                    }
                    if (report.matchedSources.isNotEmpty()) {
                        Text(
                            "Matched sources: ${report.matchedSources.joinToString(" · ")}",
                            color = SteelSilver,
                            fontSize = 10.sp,
                        )
                    }
                    Text(
                        "Offline DB totals: ${report.stats.wal33dRowCount} Wal33D DTCs (${report.stats.wal33dManufacturers} brands) · ${report.stats.gor3aEngineCount} gor3a engines · ${report.stats.meterAppExpandedRowCount} MeterApp model-years",
                        color = GunmetalMuted,
                        fontSize = 10.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRefresh,
                            enabled = !uiState.isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = Color(0xFF041016)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).testTag("connectors_refresh_report"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (uiState.isLoading) "Collating…" else "Refresh Report", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onCopyMarkdown(report.markdownReport) },
                            border = BorderStroke(1.dp, TelemetryEmerald),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("connectors_copy_md"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = TelemetryEmerald, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy MD", color = TelemetryEmerald, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onShareMarkdown(report.markdownReport) },
                            border = BorderStroke(1.dp, SteelSilver),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("connectors_share_md"),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = PureWhite, fontSize = 11.sp)
                        }
                    }
                }
            }

            if (report.indiaCoverageNote.isNotBlank()) {
                item {
                    Surface(
                        color = CarbonSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                            Text(report.indiaCoverageNote, color = SteelSilver, fontSize = 10.sp)
                        }
                    }
                }
            }

            if (report.moduleLinks.isNotEmpty()) {
                item {
                    ConnCard("Connected Modules & Deep Links (${report.moduleLinks.count { it.active }}/${report.moduleLinks.size} active)") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            report.moduleLinks.forEach { link ->
                                val c = if (link.active) TelemetryEmerald else SteelSilver
                                Surface(
                                    color = if (link.active) c.copy(alpha = 0.14f) else ElevatedPanel,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (link.active) c.copy(alpha = 0.6f) else HairlineDivider),
                                    modifier = Modifier.clickable { onOpenModuleLink(link.target, link.argument) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(link.title, color = PureWhite, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        ConnBadge(link.badge, c)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (report.caruspexVinSummary.isNotBlank() || report.caruspexGenTitle.isNotBlank() ||
                report.caruspexEcuCount > 0 || report.caruspexRecallCount > 0 || report.caruspexServiceResets.isNotEmpty()
            ) {
                item {
                    ConnCard("Caruspex Offline Intelligence") {
                        if (report.caruspexVinSummary.isNotBlank()) {
                            Text("VIN Decode: ${report.caruspexVinSummary}", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (report.caruspexGenTitle.isNotBlank()) {
                            Text("Generation: ${report.caruspexGenTitle}${if (report.caruspexBusConnector.isNotBlank()) " · ${report.caruspexBusConnector}" else ""}", color = PureWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (report.caruspexSocketSpot.isNotBlank()) {
                            Text("OBD DLC Socket: ${report.caruspexSocketSpot}", color = TelemetryEmerald, fontSize = 10.sp)
                        }
                        if (report.caruspexEcuCount > 0) {
                            Text("UDS ECUs (${report.caruspexEcuCount}): ${report.caruspexEcuSamples.joinToString(" · ")}", color = SteelSilver, fontSize = 10.sp)
                        }
                        if (report.caruspexRecallCount > 0) {
                            Text(
                                "Recalls (${report.caruspexRecallCount}${if (report.caruspexDoNotDriveCount > 0) ", ${report.caruspexDoNotDriveCount} DO NOT DRIVE" else ""}):",
                                color = if (report.caruspexDoNotDriveCount > 0) CrimsonRedline else AmberWarning,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                            report.caruspexRecallSamples.take(3).forEach { r ->
                                Text("• $r", color = SteelSilver, fontSize = 10.sp)
                            }
                        }
                        if (report.caruspexServiceResets.isNotEmpty()) {
                            Text("Service Resets: ${report.caruspexServiceResets.joinToString(" | ")}", color = GunmetalMuted, fontSize = 10.sp)
                        }
                        val normCaruspexMake = remember(report.make, report.model) {
                            com.example.openobd.domain.connectors.CollatedVehicleIntelligenceEngine
                                .normalizeQueryMakeAndModel(report.make, report.model).first
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { onOpenModuleLink(CollatedModuleTarget.CARUSPEX_VEHICLES, normCaruspexMake) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                                Text("Vehicles", color = OfficialCyan, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = { onOpenModuleLink(CollatedModuleTarget.CARUSPEX_RECALLS, normCaruspexMake) }, border = BorderStroke(1.dp, if (report.caruspexDoNotDriveCount > 0) CrimsonRedline else AmberWarning), shape = RoundedCornerShape(8.dp)) {
                                Text("Recalls (${report.caruspexRecallCount})", color = if (report.caruspexDoNotDriveCount > 0) CrimsonRedline else AmberWarning, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = { onOpenModuleLink(CollatedModuleTarget.CARUSPEX_ECUS, normCaruspexMake) }, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                                Text("ECUs (${report.caruspexEcuCount})", color = TelemetryEmerald, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = { onOpenModuleLink(CollatedModuleTarget.CARUSPEX_SERVICE, normCaruspexMake) }, border = BorderStroke(1.dp, SteelSilver), shape = RoundedCornerShape(8.dp)) {
                                Text("Resets (${report.caruspexServiceResets.size})", color = PureWhite, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            if (report.obdbMatchedRepos.isNotEmpty() || report.opendbcMatchedDbcs.isNotEmpty()) {
                item {
                    ConnCard("OBDb Signalsets & commaai/opendbc Links") {
                        if (report.obdbMatchedRepos.isNotEmpty()) {
                            Text("OBDb Repos: ${report.obdbMatchedRepos.joinToString(", ")}", color = OfficialCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (report.obdbRecommendedPids.isNotEmpty()) {
                            Text("Recommended v3 PIDs: ${report.obdbRecommendedPids.joinToString(" · ")}", color = SteelSilver, fontSize = 10.sp)
                        }
                        if (report.opendbcMatchedDbcs.isNotEmpty()) {
                            Text("opendbc DBCs: ${report.opendbcMatchedDbcs.joinToString(", ")}", color = TelemetryEmerald, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (report.opendbcSampleMessages.isNotEmpty()) {
                            Text("CAN Frames: ${report.opendbcSampleMessages.joinToString(" · ")}", color = GunmetalMuted, fontSize = 10.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onOpenModuleLink(CollatedModuleTarget.OBDB_BROWSER, report.obdbMatchedRepos.firstOrNull().orEmpty()) }, border = BorderStroke(1.dp, OfficialCyan), shape = RoundedCornerShape(8.dp)) {
                                Text("Open OBDb", color = OfficialCyan, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = { onOpenModuleLink(CollatedModuleTarget.OPENDBC, report.opendbcMatchedDbcs.firstOrNull()?.substringBefore(" (").orEmpty()) }, border = BorderStroke(1.dp, TelemetryEmerald), shape = RoundedCornerShape(8.dp)) {
                                Text("Open opendbc", color = TelemetryEmerald, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }

            if (report.hondaMatchedSystemCount > 0 || report.obdexTotalCodes > 0 || report.mechObdiumSummary.isNotBlank()) {
                item {
                    ConnCard("Extended Libraries & History") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (report.hondaMatchedSystemCount > 0) ConnBadge("HDS: ${report.hondaMatchedSystemCount} sys / ${report.hondaCanRuleCount} CAN", TelemetryEmerald)
                            if (report.obdexTotalCodes > 0) ConnBadge("OBDex CC0: ${report.obdexTotalCodes} DTCs", OfficialCyan)
                            if (report.obdexPidOutOfRangeCount > 0) ConnBadge("${report.obdexPidOutOfRangeCount} PID ALERT", CrimsonRedline)
                            if (report.mechObdiumSummary.isNotBlank()) ConnBadge(report.mechObdiumSummary, SteelSilver)
                            if (report.cachedDiyGuideCount > 0) ConnBadge("iFixit: ${report.cachedDiyGuideCount} DIY", TelemetryEmerald)
                            if (report.manualChunkCount > 0) ConnBadge("PDF: ${report.manualChunkCount} chunks", SteelSilver)
                            if (report.vitalTripCount > 0) ConnBadge("Trips: ${report.vitalTripCount}", OfficialCyan)
                            if (report.crankEventCount > 0) ConnBadge("Cranks: ${report.crankEventCount}", AmberWarning)
                        }
                    }
                }
            }

            if (report.telemetryComparisons.isNotEmpty()) {
                item {
                    ConnCard("Live / Profile vs. Factory Benchmarks") {
                        report.telemetryComparisons.forEach { cmp ->
                            SpecComparisonRow(cmp)
                        }
                        report.primaryEngine?.takeIf { it.curbWeightKg != null }?.let { eng ->
                            Button(
                                onClick = { onApplyWeight(eng) },
                                colors = ButtonDefaults.buttonColors(containerColor = TelemetryEmerald, contentColor = Color(0xFF04140D)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Apply ${eng.curbWeightKg} kg & ${eng.drivetrain.ifBlank { "FWD" }} to Virtual Dyno", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            item {
                report.primaryEngine?.let { eng ->
                    ConnCard("Factory Powertrain Match — gor3a (ODbL 1.0)") {
                        Text("${eng.make} ${eng.model} · ${eng.generation} (${eng.yearSpanLabel})", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("${eng.engineLabel} — ${eng.shortSummary}", color = OfficialCyan, fontSize = 11.sp)
                        if (eng.dimensionsLabel.isNotBlank()) Text(eng.dimensionsLabel, color = SteelSilver, fontSize = 10.sp)
                        if (report.engineVariants.size > 1) {
                            Text("${report.engineVariants.size} matched trim(s) — browse all in gor3a Specs tab.", color = GunmetalMuted, fontSize = 10.sp, modifier = Modifier.clickable { onJumpTab(ConnectorTab.GOR3A) })
                        }
                    }
                } ?: ConnCard("Factory Powertrain Match — gor3a (ODbL 1.0)") {
                    Text("No automatic trim match for '${report.vehicleLabel}'. Tap gor3a Specs to search manually (e.g., search parent make like Suzuki or Honda).", color = GunmetalMuted, fontSize = 11.sp, modifier = Modifier.clickable { onJumpTab(ConnectorTab.GOR3A) })
                }
            }

            item {
                report.meterAppMatch?.let { m ->
                    ConnCard("Global Vehicle Registry — MeterApp (ISC)") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${m.makeName} ${m.modelName} (${m.yearSpanLabel})", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            ConnBadge(m.vehicleTypeName, OfficialCyan)
                            if (m.isIndianCatalogListed) ConnBadge("INDIA CAT", TelemetryEmerald)
                        }
                        if (m.regions.isNotEmpty()) Text("Regions: ${m.regions.joinToString(" · ")}", color = SteelSilver, fontSize = 10.sp)
                        Text("Sources (${m.sourceIds.size}): ${m.sourceIds.joinToString(", ")}", color = GunmetalMuted, fontSize = 10.sp)
                    }
                } ?: ConnCard("Global Vehicle Registry — MeterApp (ISC)") {
                    Text("No exact MeterApp entry matched '${report.vehicleLabel}'. Tap MeterApp DB to browse 228K global rows.", color = GunmetalMuted, fontSize = 11.sp, modifier = Modifier.clickable { onJumpTab(ConnectorTab.METERAPP) })
                }
            }

            if (report.collatedDtcs.isNotEmpty()) {
                item {
                    ConnCard("Collated Active DTC Analysis (${report.collatedDtcs.size})") {
                        report.collatedDtcs.forEach { d ->
                            CollatedDtcCard(d, onAnalyzeDtc)
                        }
                    }
                }
            } else {
                item {
                    ConnCard("Collated Active DTC Analysis") {
                        Text("0 active DTCs loaded on this vehicle. Search 18,655 OEM-aware codes in Wal33D DTCs.", color = GunmetalMuted, fontSize = 11.sp, modifier = Modifier.clickable { onJumpTab(ConnectorTab.WAL33D) })
                    }
                }
            }

            if (report.recommendations.isNotEmpty()) {
                item {
                    ConnCard("Recommended Next Steps") {
                        report.recommendations.forEach { rec ->
                            Text("• $rec", color = SteelSilver, fontSize = 11.sp, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                }
            }

            item {
                Text(
                    "Attribution: Wal33D/dtc-database (MIT) · gor3a/vehicle-makes-models data (ODbL 1.0, autoevolution attribution) / code (MIT) · MeterApp/vehicle-db (ISC).",
                    color = GunmetalMuted,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Wal33dTab(
    query: String,
    mfrFilter: String,
    results: List<Wal33dDtcEntry>,
    statsLoaded: Boolean,
    totalRows: Int,
    onQueryChange: (String) -> Unit,
    onMfrChange: (String) -> Unit,
    onAnalyzeDtc: (String) -> Unit,
) {
    val quickMfrs = listOf("ALL", "GENERIC", "HONDA", "ACURA", "VOLKSWAGEN", "FORD", "CHEVY", "GM", "BMW", "MAZDA", "TOYOTA", "KIA", "NISSAN", "MERCEDES", "SUZUKI")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            SearchField(query, "Search $totalRows OEM DTCs (e.g. P1106, P1326, misfire)…", onQueryChange, "wal33d_search")
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quickMfrs.forEach { m ->
                    FilterChip(
                        selected = mfrFilter == m,
                        onClick = { onMfrChange(m) },
                        label = { Text(m, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan),
                    )
                }
            }
        }
        if (!statsLoaded) {
            item { Text("Loading Wal33D DTC database…", color = SteelSilver, fontSize = 11.sp) }
        } else if (results.isEmpty()) {
            item { Text("No DTCs matched '$query' ($mfrFilter).", color = GunmetalMuted, fontSize = 11.sp) }
        } else {
            items(results, key = { "${it.code}_${it.manufacturer}" }) { row ->
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth().clickable { onAnalyzeDtc(row.code) },
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                            Text(row.code, color = OfficialCyan, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                            ConnBadge(row.manufacturer, if (row.isGeneric) TelemetryEmerald else AmberWarning)
                        }
                        Text(row.description, color = PureWhite, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Gor3aTab(
    query: String,
    results: List<Gor3aEngineSpec>,
    totalEngines: Int,
    onQueryChange: (String) -> Unit,
    onApplyWeight: (Gor3aEngineSpec) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            SearchField(query, "Search $totalEngines engines (e.g. Honda Accord, Tata Nexon, Suzuki Swift)…", onQueryChange, "gor3a_search")
        }
        item {
            Text("Dataset: gor3a/vehicle-makes-models (ODbL 1.0 data, factual specs compiled from autoevolution.com).", color = GunmetalMuted, fontSize = 9.sp)
        }
        if (results.isEmpty()) {
            item { Text("No engine specs matched '$query'.", color = GunmetalMuted, fontSize = 11.sp) }
        } else {
            items(results) { eng ->
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${eng.make} ${eng.model} (${eng.yearSpanLabel})", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            eng.powerHp?.let { ConnBadge("$it HP", TelemetryEmerald) }
                        }
                        Text(eng.engineLabel, color = OfficialCyan, fontSize = 11.sp)
                        Text(eng.shortSummary, color = SteelSilver, fontSize = 10.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            eng.zeroTo100Sec?.let { ConnBadge("0-100: ${String.format(Locale.US, "%.1fs", it)}", SteelSilver) }
                            eng.topSpeedKmh?.let { ConnBadge("${it} km/h", SteelSilver) }
                            eng.fuelEconomyCombinedL100?.let { ConnBadge("${String.format(Locale.US, "%.1f", it)} L/100km", SteelSilver) }
                            eng.curbWeightKg?.let { ConnBadge("${it} kg", AmberWarning) }
                        }
                        if (eng.curbWeightKg != null) {
                            OutlinedButton(
                                onClick = { onApplyWeight(eng) },
                                border = BorderStroke(1.dp, TelemetryEmerald),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("Use ${eng.curbWeightKg} kg in Virtual Dyno", color = TelemetryEmerald, fontSize = 10.sp)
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
private fun MeterAppTab(
    query: String,
    typeFilter: String,
    results: List<MeterAppVehicleRecord>,
    totalExpanded: Int,
    totalMakes: Int,
    totalSources: Int,
    onQueryChange: (String) -> Unit,
    onTypeChange: (String) -> Unit,
) {
    val types = listOf("ALL", "Passenger Car", "Multipurpose Passenger Vehicle (MPV)", "Motorcycle", "Truck", "Bus", "Auto Rickshaw")
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            SearchField(query, "Search $totalMakes makes / $totalExpanded model-years ($totalSources sources)…", onQueryChange, "meterapp_search")
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                types.forEach { t ->
                    val short = when {
                        t == "ALL" -> "All"
                        t.startsWith("Multipurpose") -> "MPV"
                        t == "Passenger Car" -> "Car"
                        else -> t
                    }
                    FilterChip(
                        selected = typeFilter == t,
                        onClick = { onTypeChange(t) },
                        label = { Text(short, fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = OfficialCyan.copy(alpha = 0.2f), selectedLabelColor = OfficialCyan),
                    )
                }
            }
        }
        item {
            Text("Dataset: MeterApp/vehicle-db (ISC). Note: India catalogs emphasize recent OEM/sales data; older cars like Swift may appear under SUZUKI.", color = GunmetalMuted, fontSize = 9.sp)
        }
        if (results.isEmpty()) {
            item { Text("No vehicles matched '$query'.", color = GunmetalMuted, fontSize = 11.sp) }
        } else {
            items(results, key = { "${it.makeName}_${it.modelName}_${it.vehicleTypeId}_${it.yearStart}" }) { rec ->
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${rec.makeName} ${rec.modelName}", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            ConnBadge(rec.yearSpanLabel, SteelSilver)
                            ConnBadge(if (rec.vehicleTypeName.startsWith("Multipurpose")) "MPV" else rec.vehicleTypeName, OfficialCyan)
                            if (rec.isIndianCatalogListed) ConnBadge("INDIA", TelemetryEmerald)
                        }
                        if (rec.regions.isNotEmpty()) Text("Regions: ${rec.regions.joinToString(" · ")}", color = SteelSilver, fontSize = 10.sp)
                        Text("Sources: ${rec.sourceIds.joinToString(", ")}", color = GunmetalMuted, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecComparisonRow(cmp: CollatedSpecComparison) {
    val badgeColor = when (cmp.status) {
        SpecComparisonStatus.MATCH -> TelemetryEmerald
        SpecComparisonStatus.DELTA -> AmberWarning
        SpecComparisonStatus.INFO -> OfficialCyan
        SpecComparisonStatus.UNAVAILABLE -> GunmetalMuted
    }
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(cmp.metric, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
            ConnBadge(cmp.status.label, badgeColor)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Factory: ${cmp.factoryValue}", color = SteelSilver, fontSize = 10.sp)
            Text("Actual: ${cmp.liveOrDetectedValue}", color = PureWhite, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(cmp.analysisNote, color = GunmetalMuted, fontSize = 9.sp)
        HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp, modifier = Modifier.padding(top = 4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollatedDtcCard(dtc: CollatedDtcAnalysis, onAnalyzeDtc: (String) -> Unit) {
    val statusColor = when (dtc.agreementStatus) {
        DtcAgreementStatus.CONSENSUS -> TelemetryEmerald
        DtcAgreementStatus.OEM_PRIORITY -> OfficialCyan
        DtcAgreementStatus.CONFLICT_REVIEW -> AmberWarning
        DtcAgreementStatus.SINGLE_SOURCE -> GunmetalMuted
    }
    Surface(
        color = ElevatedPanel,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (dtc.hasOemCollision) AmberWarning.copy(alpha = 0.55f) else HairlineDivider),
        modifier = Modifier.fillMaxWidth().clickable { onAnalyzeDtc(dtc.code) },
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Center) {
                Text(dtc.code, color = OfficialCyan, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                ConnBadge(dtc.agreementStatus.label, statusColor)
                if (dtc.severityLabel.isNotBlank()) ConnBadge(dtc.severityLabel.uppercase(Locale.US), CrimsonRedline)
            }
            Text(dtc.primaryTitle, color = PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            dtc.sourceLines.forEach { l ->
                Text("• ${l.sourceName}${if (l.tag.isNotBlank()) " [${l.tag}]" else ""}: ${l.description}", color = SteelSilver, fontSize = 10.sp)
            }
            if (dtc.collisionNote.isNotBlank()) {
                Text(dtc.collisionNote, color = AmberWarning, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun SearchField(value: String, placeholder: String, onValueChange: (String) -> Unit, tag: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = OfficialCyan, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", tint = SteelSilver, modifier = Modifier.size(16.dp))
                }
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
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun ConnCard(title: String, content: @Composable () -> Unit) {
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
private fun ConnBadge(text: String, color: Color) {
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
