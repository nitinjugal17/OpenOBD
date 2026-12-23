package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.ui.AiMechanicScreen
import com.example.openobd.ui.AppTab
import com.example.openobd.ui.DpfControlScreen
import com.example.openobd.ui.DragTimingScreen
import com.example.openobd.ui.EcuControlsScreen
import com.example.openobd.ui.FlashAndTerminalScreen
import com.example.openobd.ui.LiveDashboardScreen
import com.example.openobd.ui.MainDiagnosticViewModel
import com.example.openobd.ui.ManualsScreen
import com.example.openobd.ui.PartCameraScreen
import com.example.openobd.ui.ScannerScreen
import com.example.openobd.domain.dyno.DynoRunResult
import com.example.openobd.domain.pro.I18nCatalogEngine
import com.example.openobd.ui.FullVehicleScanScreen
import com.example.openobd.ui.SettingsScreen
import com.example.openobd.ui.VirtualDynoScreen
import com.example.openobd.ui.alerts.TelemetryAlertScreen
import com.example.openobd.ui.pro.ProEngineeringSuiteScreen
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRedline
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpenObdTheme
import com.example.ui.theme.PureWhite

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
)

private val navItems = listOf(
    NavDestination(AppTab.SCANNER, R.string.nav_scanner, Icons.Filled.BluetoothSearching, Icons.Outlined.BluetoothSearching),
    NavDestination(AppTab.DASHBOARD, R.string.nav_dashboard, Icons.Filled.Speed, Icons.Outlined.Speed),
    NavDestination(AppTab.AI_MECHANIC, R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavDestination(AppTab.MANUALS, R.string.nav_manuals, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    NavDestination(AppTab.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainDiagnosticViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianBlack.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianBlack.toArgb()),
        )
        setContent {
            OpenObdTheme {
                OpenObdAppShell(viewModel)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.trimLocalModelMemory(level)
    }
}

@Composable
private fun OpenObdAppShell(vm: MainDiagnosticViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val currentTab by vm.currentTab.collectAsStateWithLifecycle()
    val isCameraOpen by vm.isCameraOpen.collectAsStateWithLifecycle()
    val isDragSuiteOpen by vm.isDragSuiteOpen.collectAsStateWithLifecycle()
    val isDynoOpen by vm.isDynoOpen.collectAsStateWithLifecycle()
    val isFullScanOpen by vm.isFullScanOpen.collectAsStateWithLifecycle()
    val fullScanReport by vm.fullScanReport.collectAsStateWithLifecycle()
    val isAllSensorsOpen by vm.isAllSensorsOpen.collectAsStateWithLifecycle()
    val allSensorsReport by vm.allSensorsReport.collectAsStateWithLifecycle()
    val isEcuScreenOpen by vm.isEcuScreenOpen.collectAsStateWithLifecycle()
    val isDpfScreenOpen by vm.isDpfScreenOpen.collectAsStateWithLifecycle()
    val dpfSnapshot by vm.dpfSnapshot.collectAsStateWithLifecycle()
    val dpfCleanupReport by vm.dpfCleanupReport.collectAsStateWithLifecycle()
    val dpfCleanupSteps by vm.dpfCleanupSteps.collectAsStateWithLifecycle()
    val isBusyDpf by vm.isBusyDpf.collectAsStateWithLifecycle()
    val isProSuiteOpen by vm.isProSuiteOpen.collectAsStateWithLifecycle()
    val customScreens by vm.customScreens.collectAsStateWithLifecycle()
    val isRecordingScreen by vm.isRecordingScreen.collectAsStateWithLifecycle()
    val recordedFramesCount by vm.recordedFramesCount.collectAsStateWithLifecycle()
    val lastScreenRecording by vm.lastScreenRecording.collectAsStateWithLifecycle()
    val isSniffingCan by vm.isSniffingCan.collectAsStateWithLifecycle()
    val canFrames by vm.canFrames.collectAsStateWithLifecycle()
    val canStats by vm.canStats.collectAsStateWithLifecycle()
    val doipStatusText by vm.doipStatusText.collectAsStateWithLifecycle()
    val kwpStatusText by vm.kwpStatusText.collectAsStateWithLifecycle()
    val dbDocuments by vm.dbDocuments.collectAsStateWithLifecycle()
    val dbGraphics by vm.dbGraphics.collectAsStateWithLifecycle()
    val dbStatusText by vm.dbStatusText.collectAsStateWithLifecycle()
    val plugins by vm.plugins.collectAsStateWithLifecycle()
    val lastPluginReport by vm.lastPluginReport.collectAsStateWithLifecycle()
    val pyCliLogs by vm.pyCliLogs.collectAsStateWithLifecycle()
    val isBusyPro by vm.isBusyPro.collectAsStateWithLifecycle()
    val isAlertsScreenOpen by vm.isAlertsScreenOpen.collectAsStateWithLifecycle()
    val activeCustomAlerts by vm.activeCustomAlerts.collectAsStateWithLifecycle()
    val i18nCatalogs by vm.i18nCatalogs.collectAsStateWithLifecycle()
    val activeLanguageCode by vm.activeLanguageCode.collectAsStateWithLifecycle()
    val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
    val isReadingEcu by vm.isReadingEcu.collectAsStateWithLifecycle()
    val cleanupReport by vm.cleanupReport.collectAsStateWithLifecycle()
    val cleanupProgress by vm.cleanupProgress.collectAsStateWithLifecycle()
    val lockState by vm.lockState.collectAsStateWithLifecycle()
    val isTerminalOpen by vm.isTerminalOpen.collectAsStateWithLifecycle()
    val terminalInitialFlashTab by vm.terminalInitialFlashTab.collectAsStateWithLifecycle()
    val terminalEntries by vm.terminalEntries.collectAsStateWithLifecycle()
    val terminalHistory by vm.terminalHistory.collectAsStateWithLifecycle()
    val isPollingPausedForTerminal by vm.isPollingPausedForTerminal.collectAsStateWithLifecycle()
    val isRunningTerminalCommand by vm.isRunningTerminalCommand.collectAsStateWithLifecycle()
    val flashState by vm.flashState.collectAsStateWithLifecycle()
    val gpsStatus by vm.gpsStatus.collectAsStateWithLifecycle()
    val dragState by vm.dragState.collectAsStateWithLifecycle()
    val savedDragRuns by vm.savedDragRuns.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val devices by vm.discoveredDevices.collectAsStateWithLifecycle()
    val isScanning by vm.isScanning.collectAsStateWithLifecycle()
    val scanStatus by vm.scanStatusMessage.collectAsStateWithLifecycle()
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val anomalies by vm.anomalies.collectAsStateWithLifecycle()
    val sessionPeaks by vm.sessionPeaks.collectAsStateWithLifecycle()
    val fuelEconomy by vm.fuelEconomy.collectAsStateWithLifecycle()
    val rollingTrends by vm.rollingTrends.collectAsStateWithLifecycle()
    val livePowerSamples by vm.livePowerSamples.collectAsStateWithLifecycle()
    val livePowerPeak by vm.livePowerPeak.collectAsStateWithLifecycle()
    val livePowerFuelProfile by vm.livePowerFuelProfile.collectAsStateWithLifecycle()
    val livePowerMode by vm.livePowerMode.collectAsStateWithLifecycle()
    val sessionSampleCount by vm.sessionSampleCount.collectAsStateWithLifecycle()
    val dtcs by vm.dtcs.collectAsStateWithLifecycle()
    val isBusyDtc by vm.isBusyDtc.collectAsStateWithLifecycle()
    val aiState by vm.aiState.collectAsStateWithLifecycle()
    val messages by vm.activeMessages.collectAsStateWithLifecycle()
    val sessions by vm.chatSessions.collectAsStateWithLifecycle()
    val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
    val manuals by vm.manualDocuments.collectAsStateWithLifecycle()
    val manualSearchHits by vm.manualSearchResults.collectAsStateWithLifecycle()
    val manualImportStatus by vm.manualImportStatus.collectAsStateWithLifecycle()
    val scanHistory by vm.scanHistory.collectAsStateWithLifecycle()
    val modelImportStatus by vm.modelImportStatus.collectAsStateWithLifecycle()
    val cloudTestStatus by vm.cloudTestStatus.collectAsStateWithLifecycle()
    val deviceAiCapabilities by vm.deviceAiCapabilities.collectAsStateWithLifecycle()
    val localModelStatus by vm.localModelStatus.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val ecuDbPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importEcuDatabaseUri(uri)
    }
    val poFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importPoCatalogUri(uri)
    }
    val shareExportedPair: (Pair<android.net.Uri, String>?, String) -> Unit = { exported, mime ->
        if (exported != null) {
            val (uri, fileName) = exported
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI — $fileName")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "Share $fileName")) }
        }
    }

    val shareReport: () -> Unit = {
        val text = vm.buildShareReportText()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Diagnostic Report")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Export Diagnostic Report"))
        }
    }

    val shareTerminalLog: () -> Unit = {
        val text = vm.buildTerminalLogShareText()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Terminal Log")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Terminal Log"))
        }
    }

    val shareTimeSlip: (SavedDragRun) -> Unit = { run ->
        val slip = run.buildTimeSlipText(settings.unitSystem)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Drag Time Slip")
            putExtra(Intent.EXTRA_TEXT, slip)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Drag Time Slip"))
        }
    }

    val exportDragCsv: (SavedDragRun) -> Unit = { run ->
        val uri = vm.exportDragRunCsvUri(run)
        if (uri != null) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "OpenOBD Drag Telemetry Run #${run.id}")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(intent, "Export Telemetry CSV"))
            }
        }
    }

    val shareDynoSheet: (DynoRunResult) -> Unit = { result ->
        val sheet = result.buildShareSheetText(settings.unitSystem)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Virtual Dyno Sheet")
            putExtra(Intent.EXTRA_TEXT, sheet)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Virtual Dyno Sheet"))
        }
    }

    val shareSessionFile: (com.example.openobd.domain.export.SessionExportFormat) -> Unit = { format ->
        val exported = vm.exportSessionLogUri(format)
        if (exported != null) {
            val (uri, fileName) = exported
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Session Log — $fileName")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(intent, "Export ${format.label}"))
            }
        }
    }

    val shareFullScanReport: (com.example.openobd.domain.obd.FullVehicleScanReport) -> Unit = { report ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Full-Vehicle Scan Report")
            putExtra(Intent.EXTRA_TEXT, report.buildShareReportText())
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Full-Vehicle Scan"))
        }
    }

    val shareAllSensorsReport: (com.example.openobd.domain.obd.AllUnitsSensorReport) -> Unit = { report ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI All-Units Sensor Report")
            putExtra(Intent.EXTRA_TEXT, report.buildShareReportText())
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Sensor Report"))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = CarbonSurface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        navItems.forEach { dest ->
                            val selected = currentTab == dest.tab
                            val alertCount = if (dest.tab == AppTab.DASHBOARD) anomalies.size else 0
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(dest.tab) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (alertCount > 0) {
                                                Badge(containerColor = CrimsonRedline, contentColor = PureWhite) {
                                                    Text("$alertCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PureWhite,
                                    selectedTextColor = CrimsonRedline,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = GunmetalMuted,
                                    unselectedTextColor = GunmetalMuted,
                                ),
                                modifier = Modifier.testTag("nav_${dest.tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = CarbonSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        navItems.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { vm.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = PureWhite,
                                    selectedTextColor = CrimsonRedline,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = GunmetalMuted,
                                    unselectedTextColor = GunmetalMuted,
                                ),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        AppTab.SCANNER -> ScannerScreen(
                            devices = devices,
                            isScanning = isScanning,
                            scanStatus = scanStatus,
                            connection = connection,
                            defaultWifiHost = settings.wifiHost,
                            defaultWifiPort = settings.wifiPort,
                            onStartScan = vm::startScan,
                            onStopScan = vm::stopScan,
                            onConnectDevice = vm::connectToDevice,
                            onDisconnect = vm::disconnect,
                            onConnectWifi = vm::addAndConnectWifi,
                            onStartSimulator = vm::startSimulator,
                            onSelectScenario = vm::setSimulatorScenario,
                        )
                        AppTab.DASHBOARD -> LiveDashboardScreen(
                            connection = connection,
                            snapshot = snapshot,
                            anomalies = anomalies,
                            dtcs = dtcs,
                            isBusyDtc = isBusyDtc,
                            unitSystem = settings.unitSystem,
                            onSetUnitSystem = vm::setUnitSystem,
                            dashboardLayout = settings.dashboardLayout,
                            sessionPeaks = sessionPeaks,
                            fuelEconomy = fuelEconomy,
                            rollingTrends = rollingTrends,
                            onClearRollingTrends = vm::resetRollingTrends,
                            ecuInfo = ecuInfo,
                            cleanupReport = cleanupReport,
                            dtcClearLocked = lockState.dtcClearLocked,
                            onOpenEcuScreen = vm::openEcuScreen,
                            onOpenTerminal = vm::openTerminal,
                            onResetTripEconomy = vm::resetTripFuelEconomy,
                            onOpenDragSuite = vm::openDragSuite,
                            onOpenDyno = vm::openDynoScreen,
                            livePowerSamples = livePowerSamples,
                            livePowerPeak = livePowerPeak,
                            dynoConfig = settings.dynoConfig,
                            livePowerFuelProfile = livePowerFuelProfile,
                            livePowerMode = livePowerMode,
                            onSelectLivePowerFuelProfile = vm::setLivePowerFuelProfile,
                            onSelectLivePowerMode = vm::setLivePowerMode,
                            onUpdateVehicleWeightKg = vm::updateVehicleTotalWeightKg,
                            onResetLivePowerChart = vm::resetLivePowerChart,
                            onOpenFullScan = vm::openFullScanScreen,
                            allSensorsReport = allSensorsReport,
                            onOpenAllSensors = vm::openAllSensorsScreen,
                            dpfSnapshot = dpfSnapshot,
                            onOpenDpfScreen = vm::openDpfScreen,
                            onOpenProSuite = vm::openProSuite,
                            activeCustomAlerts = activeCustomAlerts,
                            alertMasterMute = settings.alertConfig.masterMute,
                            alertVisualPulse = settings.alertConfig.visualPulseEnabled,
                            onOpenAlertsScreen = vm::openAlertsScreen,
                            onToggleAlertsMute = vm::toggleAlertsMasterMute,
                            onApplyPreset = vm::applyDashboardPreset,
                            onSetHeroMetric = vm::setHeroMetric,
                            onSetSecondaryLeft = vm::setHeroSecondaryLeft,
                            onSetSecondaryRight = vm::setHeroSecondaryRight,
                            onSetTileStyle = vm::setGaugeTileStyle,
                            onSetSkinTheme = vm::setGaugeSkinTheme,
                            onSetShowShiftLights = vm::setShowShiftLights,
                            onSetRedlineConfig = vm::setRedlineConfig,
                            onMovePinnedMetric = vm::movePinnedMetric,
                            onTogglePinnedMetric = vm::togglePinnedMetric,
                            onResetDashboardLayout = vm::resetDashboardLayout,
                            onResetSessionPeaks = vm::resetSessionPeaks,
                            onSelectScenario = vm::setSimulatorScenario,
                            onDiagnoseAnomaly = vm::diagnoseAnomalyWithAi,
                            onRefreshDtcs = { vm.refreshDtcs(saveToHistory = true) },
                            onClearDtcs = vm::clearDtcsConfirmed,
                            onSaveScan = vm::saveCurrentScanToHistory,
                            onShareReport = shareReport,
                            sessionSampleCount = sessionSampleCount,
                            onExportSession = shareSessionFile,
                            onOpenPartCamera = vm::openPartCamera,
                            onGoToScanner = { vm.selectTab(AppTab.SCANNER) },
                            onStartSimulator = { vm.startSimulator() },
                        )
                        AppTab.AI_MECHANIC -> AiMechanicScreen(
                            aiState = aiState,
                            messages = messages,
                            sessions = sessions,
                            vehicleProfile = vehicleProfile,
                            manualCount = manuals.size,
                            dtcCount = dtcs.size,
                            anomalyCount = anomalies.size,
                            onOpenCamera = vm::openPartCamera,
                            onAttachPhoto = vm::attachPhotoFromUri,
                            onClearPhoto = vm::clearPendingImage,
                            onToggleOfficialSources = vm::setCheckOfficialSources,
                            onToggleSearchManuals = vm::setSearchManuals,
                            onSendMessage = { vm.sendAiMessage(it) },
                            onToggleChecklistStep = vm::toggleChecklistStep,
                            onNewChat = vm::startNewChatSession,
                            onOpenSession = vm::openChatSession,
                            onDeleteSession = vm::deleteChatSession,
                            onReScanVehicle = {
                                vm.selectTab(AppTab.DASHBOARD)
                                vm.refreshDtcs(saveToHistory = true)
                            },
                            onShareReport = shareReport,
                            onOpenSettings = { vm.selectTab(AppTab.SETTINGS) },
                            onOpenManuals = { vm.selectTab(AppTab.MANUALS) },
                        )
                        AppTab.MANUALS -> ManualsScreen(
                            vehicleProfile = vehicleProfile,
                            documents = manuals,
                            searchResults = manualSearchHits,
                            manualImportStatus = manualImportStatus,
                            scanHistory = scanHistory,
                            activeDtcs = dtcs,
                            onSaveProfile = vm::saveVehicleProfile,
                            onImportManual = vm::importManualUri,
                            onDeleteManual = vm::deleteManual,
                            onSearchManuals = vm::searchManuals,
                            onDeleteScan = vm::deleteScan,
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            modelImportStatus = modelImportStatus,
                            cloudTestStatus = cloudTestStatus,
                            deviceAiCapabilities = deviceAiCapabilities,
                            localModelStatus = localModelStatus,
                            onRefreshDeviceAiCapabilities = vm::refreshDeviceAiCapabilities,
                            onSetLocalModelBackend = vm::setLocalModelBackend,
                            onSetLocalModelMaxTokens = vm::setLocalModelMaxTokens,
                            onWarmUpLocalModel = vm::warmUpLocalModel,
                            onUnloadLocalModel = vm::unloadLocalModel,
                            onSetUnitSystem = vm::setUnitSystem,
                            onUpdateProvider = vm::updateCloudProvider,
                            onSaveCloudCredentials = vm::saveCloudCredentials,
                            onClearApiKey = vm::clearApiKey,
                            onTestCloudConnection = vm::testCloudConnection,
                            onSetForceOffline = vm::setForceOffline,
                            onImportLocalModel = vm::importLocalModelUri,
                            onClearLocalModel = vm::clearLocalModel,
                            onSaveWifiDefaults = vm::setWifiDefaults,
                        )
                    }
                }
            }
        }

        if (isDragSuiteOpen) {
            DragTimingScreen(
                dragState = dragState,
                gpsStatus = gpsStatus,
                savedRuns = savedDragRuns,
                unitSystem = settings.unitSystem,
                isSimulatorConnected = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR &&
                    connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                onSetSourceMode = vm::setDragSourceMode,
                onToggleRollout = vm::setDragRollout,
                onRequestStartGps = vm::startGpsTracking,
                onArmRun = vm::armDragRun,
                onStopAndSaveRun = vm::stopAndSaveDragRun,
                onResetRun = vm::resetDragRun,
                onRunSafetySimulation = vm::runSafetySimulationPull,
                onShareTimeSlip = shareTimeSlip,
                onExportCsv = exportDragCsv,
                onDeleteRun = vm::deleteDragRun,
                onOpenDyno = vm::openDynoScreen,
                onClose = vm::closeDragSuite,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isDynoOpen) {
            VirtualDynoScreen(
                dynoConfig = settings.dynoConfig,
                savedRuns = savedDragRuns,
                liveDragState = dragState,
                vehicleLabel = vehicleProfile.displayTitle(),
                unitSystem = settings.unitSystem,
                isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                onUpdateDynoConfig = vm::updateDynoConfig,
                onArmLivePull = vm::armDragRun,
                onStopAndSavePull = vm::stopAndSaveDragRun,
                onRunSafetySimPull = vm::runSafetySimulationPull,
                onOpenDragSuite = vm::openDragSuite,
                onShareDynoSheet = shareDynoSheet,
                onClose = vm::closeDynoScreen,
                livePowerSamples = livePowerSamples,
                livePowerPeak = livePowerPeak,
                latestSnapshot = snapshot,
                livePowerFuelProfile = livePowerFuelProfile,
                livePowerMode = livePowerMode,
                isSimulatedConnection = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR,
                onSelectLivePowerFuelProfile = vm::setLivePowerFuelProfile,
                onSelectLivePowerMode = vm::setLivePowerMode,
                onUpdateVehicleWeightKg = vm::updateVehicleTotalWeightKg,
                onResetLivePowerChart = vm::resetLivePowerChart,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isFullScanOpen) {
            FullVehicleScanScreen(
                report = fullScanReport,
                isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                onStartScan = vm::startFullVehicleScan,
                onLogToHistory = vm::logFullScanToHistory,
                onShareReport = shareFullScanReport,
                onAskAi = { prompt -> vm.askAiFromWorkbench(prompt, "Multi-ECU Scan") },
                onClose = vm::closeFullScanScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isAllSensorsOpen) {
            com.example.openobd.ui.AllSensorsDecoderScreen(
                report = allSensorsReport,
                isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                onStartScan = vm::startAllSensorsScan,
                onExportReport = { asJson ->
                    shareExportedPair(
                        vm.exportAllSensorsReportUri(asJson),
                        if (asJson) "application/json" else "text/csv",
                    )
                },
                onShareReport = shareAllSensorsReport,
                onInspectInTerminal = vm::inspectSensorInTerminal,
                onAnalyzeWithAi = vm::analyzeSensorWithAi,
                onClose = vm::closeAllSensorsScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isDpfScreenOpen) {
            DpfControlScreen(
                dpfSnapshot = dpfSnapshot,
                cleanupReport = dpfCleanupReport,
                cleanupSteps = dpfCleanupSteps,
                isBusy = isBusyDpf,
                isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                ecuSettingsLocked = lockState.ecuSettingsLocked,
                coolantTempC = snapshot?.coolantTempC,
                speedKmh = snapshot?.speedKmh,
                batteryVoltageV = snapshot?.voltageV,
                activeDtcs = dtcs,
                unitSystem = settings.unitSystem,
                onRefreshDpf = { vm.refreshDpfStatus(silent = false) },
                onStartRegen = vm::startDpfRegeneration,
                onResetAdaptation = vm::resetDpfAdaptation,
                onOpenEcuControls = {
                    vm.closeDpfScreen()
                    vm.openEcuScreen()
                },
                onClose = vm::closeDpfScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isProSuiteOpen) {
            val activeCat = i18nCatalogs.firstOrNull { it.code.equals(activeLanguageCode, ignoreCase = true) }
                ?: I18nCatalogEngine.byCode(activeLanguageCode)
            ProEngineeringSuiteScreen(
                isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                isBusy = isBusyPro,
                snapshot = snapshot,
                activeCatalog = activeCat,
                allCatalogs = i18nCatalogs,
                customScreens = customScreens,
                isRecordingScreen = isRecordingScreen,
                recordedFramesCount = recordedFramesCount,
                lastRecording = lastScreenRecording,
                isSniffingCan = isSniffingCan,
                canFrames = canFrames,
                canStats = canStats,
                doipStatusText = doipStatusText,
                kwpStatusText = kwpStatusText,
                dbDocuments = dbDocuments,
                dbGraphics = dbGraphics,
                dbStatusText = dbStatusText,
                plugins = plugins,
                lastPluginReport = lastPluginReport,
                pyCliLogs = pyCliLogs,
                onSaveCustomScreens = vm::saveCustomScreens,
                onStartScreenRecording = vm::startScreenRecording,
                onStopScreenRecording = vm::stopScreenRecording,
                onExportScreenRecording = { asJson ->
                    shareExportedPair(vm.exportScreenRecordingUri(asJson), if (asJson) "application/json" else "text/csv")
                },
                onProbeCommandInTerminal = vm::probeProCommand,
                onToggleCanSniffer = vm::toggleCanSniffer,
                onClearCanFrames = vm::clearCanFrames,
                onExportCanFrames = { asJson ->
                    shareExportedPair(vm.exportCanFramesUri(asJson), if (asJson) "application/json" else "text/csv")
                },
                onProbeDoipUdp = vm::probeDoipUdp,
                onProbeDoipTcp = vm::probeDoipTcp,
                onRunKwpInit = vm::runKwp2000Init,
                onPickEcuZipOrXml = { ecuDbPicker.launch(arrayOf("application/zip", "application/xml", "text/xml", "*/*")) },
                onLoadSampleEcuZip = vm::loadSampleEcuZip,
                onRunPlugin = vm::runDiagnosticPlugin,
                onImportPluginJson = vm::importPluginJson,
                onRunPyScript = vm::runPyCliScript,
                onClearPyLogs = vm::clearPyCliLogs,
                onSelectLanguage = vm::selectLanguageCode,
                onImportPoFile = { poFilePicker.launch(arrayOf("text/plain", "text/x-gettext-translation", "*/*")) },
                onExportActivePo = {
                    shareExportedPair(vm.exportActivePoCatalogUri(), "text/plain")
                },
                onOpenFullScan = {
                    vm.closeProSuite()
                    vm.openFullScanScreen()
                },
                onOpenEcuControls = {
                    vm.closeProSuite()
                    vm.openEcuScreen()
                },
                onClose = vm::closeProSuite,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isAlertsScreenOpen) {
            TelemetryAlertScreen(
                config = settings.alertConfig,
                activeAlerts = activeCustomAlerts,
                unitSystem = settings.unitSystem,
                onUpdateConfig = vm::updateAlertConfig,
                onTestRule = vm::testAlertRule,
                onClose = vm::closeAlertsScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isEcuScreenOpen) {
            EcuControlsScreen(
                connection = connection,
                ecuInfo = ecuInfo,
                isReadingEcu = isReadingEcu,
                cleanupReport = cleanupReport,
                cleanupProgress = cleanupProgress,
                isBusyCleanup = isBusyDtc,
                lockState = lockState,
                unitSystem = settings.unitSystem,
                onRescanDeepEcu = { vm.scanDeepEcuInfo(autoSyncProfile = false) },
                onSyncVinToProfile = { vm.syncVinToVehicleProfile(silent = false) },
                onRunFullCleanup = vm::clearDtcsConfirmed,
                onToggleDtcClearLock = vm::setDtcClearLocked,
                onToggleEcuSettingsLock = vm::setEcuSettingsLocked,
                onProbeBodyModule = vm::probeBodyControlModule,
                onSetDoorsLocked = vm::setDoorsLocked,
                onSetAutoLockSetting = vm::setAutoLockAtSpeed,
                onSetHornChirpSetting = vm::setLockHornChirp,
                onSelectProtocol = vm::selectElmProtocol,
                onOpenTerminal = { startFlash -> vm.openTerminal(startFlash) },
                onAskAiAboutEcu = vm::askAiFromWorkbench,
                onClose = vm::closeEcuScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isTerminalOpen) {
            FlashAndTerminalScreen(
                connection = connection,
                snapshot = snapshot,
                ecuInfo = ecuInfo,
                lockState = lockState,
                terminalEntries = terminalEntries,
                terminalHistory = terminalHistory,
                isPollingPausedForTerminal = isPollingPausedForTerminal,
                isRunningTerminalCommand = isRunningTerminalCommand,
                flashState = flashState,
                unitSystem = settings.unitSystem,
                initialFlashTab = terminalInitialFlashTab,
                onExecuteCommand = vm::executeTerminalCommand,
                onClearTerminal = vm::clearTerminalLog,
                onShareTerminalLog = shareTerminalLog,
                onTogglePollingPause = vm::setPollingPausedForTerminal,
                onToggleEcuSettingsLock = vm::setEcuSettingsLocked,
                onLoadFirmwareUri = vm::loadFirmwareFromUri,
                onLoadSampleFirmware = vm::loadSampleFirmwareImage,
                onCaptureFlashBackup = vm::captureFlashBackupId,
                onProbeBootloader = vm::probeBootloaderUds,
                onStartFlashWorkflow = vm::startFlashWorkflow,
                onAskAiAssistant = vm::askAiFromWorkbench,
                onClose = vm::closeTerminal,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isCameraOpen) {
            PartCameraScreen(
                manualCount = manuals.size,
                vehicleTitle = vehicleProfile.displayTitle(),
                createTempCameraUri = { vm.imageProcessor.createTempCameraUri() },
                onAnalyzeCapturedPart = vm::analyzeCapturedPart,
                onClose = vm::closePartCamera,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }
    }
}
