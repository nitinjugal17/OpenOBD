package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.example.openobd.ui.AiMechanicScreen
import com.example.openobd.ui.AppTab
import com.example.openobd.ui.LiveDashboardScreen
import com.example.openobd.ui.MainDiagnosticViewModel
import com.example.openobd.ui.ManualsScreen
import com.example.openobd.ui.PartCameraScreen
import com.example.openobd.ui.ScannerScreen
import com.example.openobd.ui.SettingsScreen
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
}

@Composable
private fun OpenObdAppShell(vm: MainDiagnosticViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val currentTab by vm.currentTab.collectAsStateWithLifecycle()
    val isCameraOpen by vm.isCameraOpen.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val devices by vm.discoveredDevices.collectAsStateWithLifecycle()
    val isScanning by vm.isScanning.collectAsStateWithLifecycle()
    val scanStatus by vm.scanStatusMessage.collectAsStateWithLifecycle()
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val anomalies by vm.anomalies.collectAsStateWithLifecycle()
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

    LaunchedEffect(Unit) {
        vm.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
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
                            onSelectScenario = vm::setSimulatorScenario,
                            onDiagnoseAnomaly = vm::diagnoseAnomalyWithAi,
                            onRefreshDtcs = { vm.refreshDtcs(saveToHistory = true) },
                            onClearDtcs = vm::clearDtcsConfirmed,
                            onSaveScan = vm::saveCurrentScanToHistory,
                            onShareReport = shareReport,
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
