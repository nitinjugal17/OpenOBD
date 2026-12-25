package com.example.openobd.ui.pro

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.pro.CanCaptureStats
import com.example.openobd.domain.pro.CanFrame
import com.example.openobd.domain.pro.CustomParameterScreen
import com.example.openobd.domain.pro.DiagnosticPlugin
import com.example.openobd.domain.pro.EcuDbDocument
import com.example.openobd.domain.pro.ExtractedGraphicAsset
import com.example.openobd.domain.pro.I18nCatalogEngine
import com.example.openobd.domain.pro.Kwp2000Helper
import com.example.openobd.domain.pro.LanguageCatalog
import com.example.openobd.domain.pro.PluginExecutionReport
import com.example.openobd.domain.pro.PyCliLogLine
import com.example.openobd.domain.pro.ScreenRecordingSession
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SteelSilver

enum class ProSuiteTab(val key: String) {
    SCREENS("tab_screens"),
    NETWORKS("tab_networks"),
    DATABASE("tab_database"),
    AUTOMATION("tab_automation"),
    I18N("tab_i18n"),
}

@Composable
fun ProEngineeringSuiteScreen(
    isConnected: Boolean,
    isBusy: Boolean,
    snapshot: VehicleHealthSnapshot?,
    activeCatalog: LanguageCatalog,
    allCatalogs: List<LanguageCatalog>,
    customScreens: List<CustomParameterScreen>,
    isRecordingScreen: Boolean,
    recordedFramesCount: Int,
    lastRecording: ScreenRecordingSession?,
    isSniffingCan: Boolean,
    canFrames: List<CanFrame>,
    canStats: CanCaptureStats,
    activeSnifferDbc: com.example.openobd.domain.opendbc.DbcFile? = null,
    onOpenOpendbcBrowser: () -> Unit = {},
    onOpenCaruspexEcus: () -> Unit = {},
    doipStatusText: String,
    kwpStatusText: String,
    dbDocuments: List<EcuDbDocument>,
    dbGraphics: List<ExtractedGraphicAsset>,
    dbStatusText: String,
    plugins: List<DiagnosticPlugin>,
    lastPluginReport: PluginExecutionReport?,
    pyCliLogs: List<PyCliLogLine>,
    onSaveCustomScreens: (List<CustomParameterScreen>) -> Unit,
    onStartScreenRecording: (CustomParameterScreen) -> Unit,
    onStopScreenRecording: () -> Unit,
    onExportScreenRecording: (asJson: Boolean) -> Unit,
    onProbeCommandInTerminal: (String) -> Unit,
    onToggleCanSniffer: (filterId: String) -> Unit,
    onClearCanFrames: () -> Unit,
    onExportCanFrames: (asJson: Boolean) -> Unit,
    onImportCandumpText: (String) -> Unit = {},
    onPickCandumpFile: () -> Unit = {},
    onReplayDbcSample: () -> Unit = {},
    onCopyText: (String, String) -> Unit = { _, _ -> },
    onProbeDoipUdp: (targetIp: String) -> Unit,
    onProbeDoipTcp: (targetIp: String, sourceAddrHex: String) -> Unit,
    onRunKwpInit: (Kwp2000Helper.InitMode, ecuAddr: String) -> Unit,
    onPickEcuZipOrXml: () -> Unit,
    onLoadSampleEcuZip: () -> Unit,
    onRunPlugin: (DiagnosticPlugin) -> Unit,
    onImportPluginJson: (String) -> Unit,
    onRunPyScript: (String) -> Unit,
    onClearPyLogs: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onImportPoFile: () -> Unit,
    onExportActivePo: () -> Unit,
    onOpenFullScan: () -> Unit,
    onOpenEcuControls: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onClose() }
    var activeTab by remember { mutableStateOf(ProSuiteTab.SCREENS) }
    val layoutDir = if (activeCatalog.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val safetyNote = remember(activeCatalog) {
        I18nCatalogEngine.htmlToAnnotatedString(activeCatalog.tr("html_safety_note"))
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .testTag("pro_engineering_suite_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("pro_suite_close_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeCatalog.tr("suite_title"),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                            color = PureWhite,
                        )
                        Text(
                            text = "Screens · CAN/DoIP/KWP/J2534 · ecu.zip · PyCLI · 15-Lang",
                            style = MaterialTheme.typography.labelSmall,
                            color = GunmetalMuted,
                        )
                    }
                }
            }

            // HTML-aware localized safety banner + quick existing diagnostics links
            item {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineDivider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = safetyNote, style = MaterialTheme.typography.labelSmall, color = SteelSilver)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onOpenFullScan, modifier = Modifier.weight(1f)) {
                                Text(activeCatalog.tr("btn_scan_ecu"), maxLines = 1)
                            }
                            OutlinedButton(onClick = onOpenEcuControls, modifier = Modifier.weight(1f)) {
                                Text(activeCatalog.tr("btn_clear_dtc"), maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Tab Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProSuiteTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        val icon = when (tab) {
                            ProSuiteTab.SCREENS -> Icons.Filled.DashboardCustomize
                            ProSuiteTab.NETWORKS -> Icons.Filled.Router
                            ProSuiteTab.DATABASE -> Icons.Filled.FolderZip
                            ProSuiteTab.AUTOMATION -> Icons.Filled.Code
                            ProSuiteTab.I18N -> Icons.Filled.Language
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { activeTab = tab },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(activeCatalog.tr(tab.key)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OfficialCyan.copy(alpha = 0.24f),
                                selectedLabelColor = OfficialCyan,
                                selectedLeadingIconColor = OfficialCyan,
                                containerColor = CarbonSurface,
                                labelColor = SteelSilver,
                            ),
                            modifier = Modifier.testTag("pro_tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            // Tab Body
            item {
                when (activeTab) {
                    ProSuiteTab.SCREENS -> ProScreensTab(
                        screens = customScreens,
                        snapshot = snapshot,
                        isRecording = isRecordingScreen,
                        recordedFrames = recordedFramesCount,
                        lastRecording = lastRecording,
                        onSaveScreens = onSaveCustomScreens,
                        onStartRecording = onStartScreenRecording,
                        onStopRecording = onStopScreenRecording,
                        onExportRecording = onExportScreenRecording,
                        onProbeDid = onProbeCommandInTerminal,
                    )
                    ProSuiteTab.NETWORKS -> ProNetworksTab(
                        isConnected = isConnected,
                        isSniffingCan = isSniffingCan,
                        canFrames = canFrames,
                        canStats = canStats,
                        activeSnifferDbc = activeSnifferDbc,
                        onOpenOpendbcBrowser = onOpenOpendbcBrowser,
                        onOpenCaruspexEcus = onOpenCaruspexEcus,
                        doipStatusText = doipStatusText,
                        kwpStatusText = kwpStatusText,
                        onToggleCanSniffer = onToggleCanSniffer,
                        onClearCanFrames = onClearCanFrames,
                        onExportCanFrames = onExportCanFrames,
                        onImportCandumpText = onImportCandumpText,
                        onPickCandumpFile = onPickCandumpFile,
                        onReplayDbcSample = onReplayDbcSample,
                        onCopyText = onCopyText,
                        onProbeDoipUdp = onProbeDoipUdp,
                        onProbeDoipTcp = onProbeDoipTcp,
                        onRunKwpInit = onRunKwpInit,
                    )
                    ProSuiteTab.DATABASE -> ProDatabaseTab(
                        documents = dbDocuments,
                        graphics = dbGraphics,
                        statusText = dbStatusText,
                        importLabel = activeCatalog.tr("btn_import_zip"),
                        onPickArchiveOrXml = onPickEcuZipOrXml,
                        onLoadSampleEcuZip = onLoadSampleEcuZip,
                        onRunDbRequest = onProbeCommandInTerminal,
                    )
                    ProSuiteTab.AUTOMATION -> ProAutomationTab(
                        isConnected = isConnected,
                        isBusy = isBusy,
                        plugins = plugins,
                        lastPluginReport = lastPluginReport,
                        pyCliLogs = pyCliLogs,
                        runScriptLabel = activeCatalog.tr("btn_run_script"),
                        onRunPlugin = onRunPlugin,
                        onImportPluginJson = onImportPluginJson,
                        onRunPyScript = onRunPyScript,
                        onClearPyLogs = onClearPyLogs,
                    )
                    ProSuiteTab.I18N -> ProI18nTab(
                        activeCatalog = activeCatalog,
                        catalogs = allCatalogs,
                        onSelectLanguage = onSelectLanguage,
                        onImportPoFile = onImportPoFile,
                        onExportActivePo = onExportActivePo,
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
