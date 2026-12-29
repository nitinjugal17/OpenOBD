package com.example

import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.BluetoothSearching
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.ViewInAr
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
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
import com.example.openobd.ui.acoustics.AcousticAnalyzerScreen
import com.example.openobd.ui.cockpit.DriveCockpitScreen
import com.example.openobd.ui.egt.EgtMonitorScreen
import com.example.openobd.ui.export.TrackExportSheet
import com.example.openobd.ui.gforce.GForceGaugeScreen
import com.example.openobd.ui.alerts.TelemetryAlertScreen
import com.example.openobd.domain.wiring.WiringDiagnosticsEngine
import com.example.openobd.ui.pro.ProEngineeringSuiteScreen
import com.example.openobd.ui.wiring.WiringDiagramsScreen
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
    NavDestination(AppTab.SCANNER, R.string.nav_scanner, Icons.AutoMirrored.Filled.BluetoothSearching, Icons.AutoMirrored.Outlined.BluetoothSearching),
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
        if (viewModel.settings.value.keepScreenAwake) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        handleIncomingShareIntent(intent)
        handleIncomingUsbIntent(intent)
        setContent {
            OpenObdTheme {
                OpenObdAppShell(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
        handleIncomingUsbIntent(intent)
    }

    private fun handleIncomingUsbIntent(intent: Intent?) {
        if (intent?.action == android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            val usbDev: android.hardware.usb.UsbDevice? = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(
                        android.hardware.usb.UsbManager.EXTRA_DEVICE,
                        android.hardware.usb.UsbDevice::class.java,
                    )
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(android.hardware.usb.UsbManager.EXTRA_DEVICE)
                }
            }.getOrNull()
            viewModel.handleUsbDeviceAttached(usbDev?.deviceName)
            intent.action = Intent.ACTION_MAIN
        }
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = runCatching { intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().take(64_000) }.getOrDefault("")
            val subject = runCatching { intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().take(80) }.getOrDefault("")
            if (shared.isNotBlank()) {
                val sourceHint = subject.take(28).ifBlank { "Shared AI Reply" }
                viewModel.handleIncomingSharedText(shared, sourceHint)
                // Consume so configuration changes do not re-import the same share payload
                intent.removeExtra(Intent.EXTRA_TEXT)
                intent.action = Intent.ACTION_MAIN
            }
        } else if (intent?.action == Intent.ACTION_SEND &&
            (intent.type?.startsWith("image/") == true ||
                intent.type == "application/pdf" ||
                intent.type == "application/octet-stream")
        ) {
            val streamUri = runCatching {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }.getOrNull()
            if (streamUri != null) {
                viewModel.importAssetIntoVault(streamUri, sourceSite = "Shared From Browser", openAfter = true)
                intent.removeExtra(Intent.EXTRA_STREAM)
                intent.action = Intent.ACTION_MAIN
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.trimLocalModelMemory(level)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val s = viewModel.settings.value
            val locked = viewModel.isScreenLocked.value
            com.example.openobd.ui.components.applyActivityDisplayFlags(
                activity = this,
                immersiveFullScreen = s.immersiveFullScreen,
                keepScreenAwake = s.keepScreenAwake || locked,
                showOverLockScreen = s.showOverLockScreen,
            )
        }
    }
}

@Composable
private fun OpenObdAppShell(vm: MainDiagnosticViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val currentTab by vm.currentTab.collectAsStateWithLifecycle()
    val isPerfHubOpen by vm.isPerfHubOpen.collectAsStateWithLifecycle()
    val isScreenLocked by vm.isScreenLocked.collectAsStateWithLifecycle()
    val dashboardCustomizerRequest by vm.dashboardCustomizerRequest.collectAsStateWithLifecycle()
    var showTrackExportSheet by remember { mutableStateOf(false) }
    var showStartupSplash by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }

    val gForceUiState by vm.gForceUiState.collectAsStateWithLifecycle()
    val egtUiState by vm.egtUiState.collectAsStateWithLifecycle()
    val acousticUiState by vm.acousticUiState.collectAsStateWithLifecycle()
    val savedBatteryTests by vm.savedBatteryTests.collectAsStateWithLifecycle()
    val allSensorsReport by vm.allSensorsReport.collectAsStateWithLifecycle()
    val dpfSnapshot by vm.dpfSnapshot.collectAsStateWithLifecycle()
    val specVerificationState by vm.specVerificationState.collectAsStateWithLifecycle()
    val activeCustomAlerts by vm.activeCustomAlerts.collectAsStateWithLifecycle()
    val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
    val cleanupReport by vm.cleanupReport.collectAsStateWithLifecycle()
    val lockState by vm.lockState.collectAsStateWithLifecycle()
    val obdLogSizeBytes by vm.obdLogSizeBytes.collectAsStateWithLifecycle()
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
    val integrityReport by vm.integrityReport.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val ecuDbPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importEcuDatabaseUri(uri)
    }
    val candumpLogPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importCandumpLogUri(uri)
    }
    val poFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importPoCatalogUri(uri)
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
        vm.runExportUriInBackground(
            label = "Drag CSV",
            onReady = { uri ->
                shareExportedUri(
                    context = context,
                    uri = uri,
                    mime = "text/csv",
                    subject = "OpenOBD Drag Telemetry Run #${run.id}",
                    chooserTitle = "Export Telemetry CSV",
                )
            },
        ) {
            vm.exportDragRunCsvUri(run)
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
        vm.runExportPairInBackground(
            label = format.label,
            onReady = { (uri, fileName) ->
                shareExportedUri(
                    context = context,
                    uri = uri,
                    mime = format.mimeType,
                    subject = "OpenOBD AI Session Log — $fileName",
                    chooserTitle = "Export ${format.label}",
                )
            },
        ) {
            vm.exportSessionLogUri(format)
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

    val shareDtcEntry: (com.example.openobd.domain.obd.DtcEntry, com.example.openobd.domain.ai.DtcAiRepairAdvice?) -> Unit = { entry, aiAdvice ->
        val body = if (aiAdvice != null) {
            "${entry.buildShareText()}\n\n${aiAdvice.formatSummaryText()}"
        } else {
            entry.buildShareText()
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI DTC ${entry.code} — ${entry.title}")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share ${entry.code} Details"))
        }
    }

    val openExternalUrl: (String) -> Unit = { url ->
        if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            }
        }
    }

    val shareVerificationReport: (com.example.openobd.domain.ai.OfficialVerificationReport) -> Unit = { report ->
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Grounded Verification — ${report.query}")
            putExtra(Intent.EXTRA_TEXT, report.formatShareText())
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share Verification Report"))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 600.dp && !settings.immersiveFullScreen
        val showBottomBar = !useRail && !settings.immersiveFullScreen
        val showRailLabels = maxHeight >= 400.dp

        com.example.openobd.ui.components.DisplayWindowEffect(
            immersiveFullScreen = settings.immersiveFullScreen,
            keepScreenAwake = settings.keepScreenAwake || isScreenLocked,
            showOverLockScreen = settings.showOverLockScreen,
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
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
                    val isTollOpenRail by vm.isTollMonitorOpen.collectAsStateWithLifecycle()
                    val isCarXRayOpenRail by vm.isCarXRayOpen.collectAsStateWithLifecycle()
                    OpenObdNavigationRail(
                        currentTab = currentTab,
                        isPerfHubOpen = isPerfHubOpen,
                        isPaceGuardOpen = isTollOpenRail,
                        isCarXRayOpen = isCarXRayOpenRail,
                        anomalyCount = anomalies.size,
                        showRailLabels = showRailLabels,
                        onSelectTab = { tab ->
                            vm.closePerfHub()
                            vm.closeTollMonitor()
                            vm.closeCarXRay()
                            vm.selectTab(tab)
                        },
                        onOpenPerfHub = {
                            vm.closeTollMonitor()
                            vm.closeCarXRay()
                            vm.openPerfHub()
                        },
                        onOpenPaceGuard = {
                            vm.closePerfHub()
                            vm.closeCarXRay()
                            vm.openTollMonitor()
                        },
                        onOpenCarXRay = {
                            vm.closePerfHub()
                            vm.closeTollMonitor()
                            vm.openCarXRay()
                        },
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    val liveElectrical by vm.liveElectricalSnapshot.collectAsStateWithLifecycle()
                    androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
                        if (liveElectrical.hasLiveVehicle && !settings.immersiveFullScreen) {
                            com.example.openobd.ui.electrical.LiveElectricalPowerBar(
                                snapshot = liveElectrical,
                                onClick = vm::openCrankAmpsScreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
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
                            usbBaudRate = settings.usbBaudRate,
                            usbHostSupported = vm.isUsbHostSupported,
                            onRefreshUsb = { vm.refreshUsbDevices(announce = true) },
                            onSelectUsbBaudRate = vm::setUsbBaudRate,
                            onOpenCaptureGuide = { dev -> vm.openLiveCaptureGuide(dev) },
                            onOpenPerfWall = vm::openPerfHub,
                            onOpenPaceGuard = vm::openTollMonitor,
                            onOpenCarXRay = { vm.openCarXRay() },
                            onOpenFogVision = vm::openFogVision,
                            onOpenAndroidAuto = vm::openAndroidAuto,
                            onOpenMechObdium = { vm.openMechObdium() },
                            onOpenVpicGuides = vm::openVpicGuides,
                            onOpenCharm = vm::openCharm,
                            onOpenStackHub = vm::openStackHub,
                            onOpenVault = vm::openVault,
                            onOpenObscura = vm::openObscura,
                            onOpenConnectorHub = vm::openConnectorHub,
                            onOpenMasterReport = vm::openMasterReport,
                            onOpenAllLibsHub = vm::openAllLibsHub,
                            onOpenVitalSnapshots = vm::openVitalSnapshots,
                            vitalSummaryBadge = run {
                                val cfg = settings.vitalSnapshotConfig
                                if (cfg.autoRecordEnabled) {
                                    "LOG ${com.example.openobd.domain.vitals.VitalLogRetentionConfig.formatIntervalLabel(cfg.intervalSec)}"
                                } else {
                                    "PAUSED"
                                }
                            },
                            onOpenCrankAmps = vm::openCrankAmpsScreen,
                            crankAmpsBadge = if (liveElectrical.hasLiveVehicle) {
                                "${com.example.openobd.domain.electrical.ElectricalPowerAndCrankEngine.formatAmps(liveElectrical.ampsGeneratedA)} GEN"
                            } else {
                                "AMPS"
                            },
                            onStartScan = vm::startScan,
                            onStopScan = vm::stopScan,
                            onConnectDevice = vm::connectToDevice,
                            onDisconnect = vm::disconnect,
                            onConnectWifi = vm::addAndConnectWifi,
                            onStartSimulator = vm::startSimulator,
                            onSelectScenario = vm::setSimulatorScenario,
                            onRetryConnection = vm::retryActiveOrLastDevice,
                            onSwitchBtTransport = vm::switchBtTransportAndConnect,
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
                            onOpenGForceScreen = vm::openGForceScreen,
                            gForcePeakBadge = if (gForceUiState.peaks.maxCombinedG >= 0.05f) {
                                String.format(java.util.Locale.US, "%.2f G", gForceUiState.peaks.maxCombinedG)
                            } else null,
                            onOpenEgtScreen = vm::openEgtScreen,
                            egtPeakBadge = egtUiState.peaks.maxEgtC.takeIf { it > 50.0 }?.let { c ->
                                if (settings.unitSystem == com.example.openobd.domain.anomaly.UnitSystem.METRIC) {
                                    "${c.toInt()} °C"
                                } else {
                                    "${(c * 9.0 / 5.0 + 32.0).toInt()} °F"
                                }
                            },
                            onOpenTrackExportSheet = { showTrackExportSheet = true },
                            onOpenAcousticScreen = vm::openAcousticScreen,
                            onOpenCockpit = vm::openCockpitScreen,
                            onOpenWiringScreen = vm::openWiringScreen,
                            acousticBadge = when {
                                acousticUiState.findings.isNotEmpty() -> "${acousticUiState.findings.size} ISSUES"
                                acousticUiState.totalSamplesLogged > 0 -> "${acousticUiState.zoneSummaries.map { it.zone }.distinct().size}/8 ZONES"
                                else -> null
                            },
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
                            onOpenDtcDatabase = vm::openDtcDatabase,
                            dpfSnapshot = dpfSnapshot,
                            onOpenDpfScreen = vm::openDpfScreen,
                            onOpenBatteryTester = vm::openBatteryTester,
                            onOpenTpmsScreen = vm::openTpmsScreen,
                            batteryBadgeText = savedBatteryTests.firstOrNull()?.let { "${it.sohPct.toInt()}% SOH" },
                            onOpenProSuite = vm::openProSuite,
                            onOpenHondaSuite = vm::openHondaSuite,
                            onOpenObdbBrowser = vm::openObdbBrowser,
                            onOpenOpendbc = { vm.openOpendbc() },
                            onOpenCaruspex = { vm.openCaruspex(brand = vehicleProfile.make, query = vehicleProfile.model) },
                            onOpenMotorsportDtc = { vm.openMotorsportDtcAnalyzer() },
                            onOpenPerfHub = vm::openPerfHub,
                            onOpenVehicle360 = { vm.openVehicle360() },
                            onOpenOneClickDiag = { vm.openOneClickDiagnosis() },
                            simpleMode = settings.simpleModeEnabled,
                            onToggleSimpleMode = vm::toggleSimpleMode,
                            onOpenToolHub = vm::openToolHub,
                            openCustomizerRequestCount = dashboardCustomizerRequest,
                            onOpenCustomizerRequestConsumed = vm::consumeDashboardCustomizerRequest,
                            isFullScreen = settings.immersiveFullScreen,
                            onToggleFullScreen = vm::toggleImmersiveFullScreen,
                            onLockScreen = vm::lockScreen,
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
                            onOpenExternalAi = {
                                vm.openVehicle360(
                                    tab = com.example.openobd.ui.intelligence.Vehicle360Tab.EXTERNAL_AI,
                                    focusDtc = dtcs.firstOrNull()?.code.orEmpty(),
                                )
                            },
                        )
                        AppTab.MANUALS -> ManualsScreen(
                            vehicleProfile = vehicleProfile,
                            documents = manuals,
                            searchResults = manualSearchHits,
                            manualImportStatus = manualImportStatus,
                            scanHistory = scanHistory,
                            activeDtcs = dtcs,
                            specVerificationState = specVerificationState,
                            activeAiBackend = aiState.activeBackend,
                            onVerifySpecOrDtc = vm::verifySpecOrDtcWithGoogleSearch,
                            onShareVerificationReport = shareVerificationReport,
                            onCopiedFeedback = vm::showUiMessage,
                            onOpenAiSettings = vm::openAiSettingsFromManuals,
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
                            onSetSimpleMode = vm::setSimpleModeEnabled,
                            onSetUnitSystem = vm::setUnitSystem,
                            onUpdateProvider = vm::updateCloudProvider,
                            onSaveCloudCredentials = vm::saveCloudCredentials,
                            onClearApiKey = vm::clearApiKey,
                            onTestCloudConnection = vm::testCloudConnection,
                            onSetForceOffline = vm::setForceOffline,
                            onImportLocalModel = vm::importLocalModelUri,
                            onClearLocalModel = vm::clearLocalModel,
                            onSaveWifiDefaults = vm::setWifiDefaults,
                            onSetUsbBaudRate = vm::setUsbBaudRate,
                            onSetImmersiveFullScreen = vm::setImmersiveFullScreen,
                            onSetKeepScreenAwake = vm::setKeepScreenAwake,
                            onSetShowOverLockScreen = vm::setShowOverLockScreen,
                            onSetTouchLockHoldMs = vm::setTouchLockHoldMs,
                            onLockScreenNow = vm::lockScreen,
                            dtcClearLocked = lockState.dtcClearLocked,
                            onSetDtcClearLocked = vm::setDtcClearLocked,
                            obdLogSizeBytes = obdLogSizeBytes,
                            onOpenVitalSnapshots = vm::openVitalSnapshots,
                            onOpenAndroidAuto = vm::openAndroidAuto,
                            integrityReport = integrityReport,
                            onRefreshIntegrity = { vm.refreshIntegrityReport() },
                            onOpenExternalUrl = openExternalUrl,
                            onReadObdLog = { vm.readObdDiagnosticLogTail() },
                            onClearObdLog = vm::clearObdDiagnosticLog,
                            onExportObdLog = {
                                vm.runExportPairInBackground(
                                    label = "OBD Diagnostic Log",
                                    onReady = { exported ->
                                        shareExportedPair(context, exported, "text/plain")
                                    },
                                ) {
                                    vm.exportObdDiagnosticLogUri()
                                }
                            },
                        )
                    }
                        }
                    }
                }
            }
        }

        PerformanceOverlaysHost(
            vm = vm,
            onOpenTrackExportSheet = { showTrackExportSheet = true },
            shareTimeSlip = shareTimeSlip,
            exportDragCsv = exportDragCsv,
            shareDynoSheet = shareDynoSheet,
        )

        DiagnosticsOverlaysHost(
            vm = vm,
            shareFullScanReport = shareFullScanReport,
            shareAllSensorsReport = shareAllSensorsReport,
            shareDtcEntry = shareDtcEntry,
            shareVerificationReport = shareVerificationReport,
            openExternalUrl = openExternalUrl,
        )

        VehicleLibsOverlaysHost(
            vm = vm,
            openExternalUrl = openExternalUrl,
        )

        IntelligenceAndHubHost(
            vm = vm,
            shareReport = shareReport,
        )

        WorkbenchOverlaysHost(
            vm = vm,
            shareTerminalLog = shareTerminalLog,
            onPickEcuDb = { ecuDbPicker.launch(arrayOf("application/zip", "application/xml", "text/xml", "*/*")) },
            onPickCandump = { candumpLogPicker.launch(arrayOf("text/plain", "application/octet-stream", "*/*")) },
            onPickPo = { poFilePicker.launch(arrayOf("text/plain", "text/x-gettext-translation", "*/*")) },
        )

        TollMonitorHost(vm)

        HardwareSuitesOverlaysHost(vm)

        TrackExportSheetHost(
            vm = vm,
            visible = showTrackExportSheet,
            onDismiss = { showTrackExportSheet = false },
        )

        PerfHubHost(vm)

        Car3dXRayOverlayHost(vm)

        FogVisionOverlayHost(vm)

        AndroidAutoOverlayHost(vm)

        MechObdiumOverlayHost(vm)

        VpicGuidesOverlayHost(vm, openExternalUrl)

        OperationCharmOverlayHost(vm, openExternalUrl)

        FederatedStackOverlayHost(vm, openExternalUrl)

        ObscuraOverlayHost(vm, openExternalUrl)

        AssetVaultOverlayHost(vm)

        ConnectorHubOverlayHost(vm)

        MasterReportOverlayHost(vm)

        AllLibsHubOverlayHost(vm, openExternalUrl)

        VitalSnapshotsOverlayHost(vm)

        CrankAndAmpsOverlayHost(vm)

        LiveCaptureGuideHost(vm)

        OverlayBackHandler(
            vm = vm,
            isScreenLocked = isScreenLocked,
            showTrackExportSheet = showTrackExportSheet,
            onDismissTrackExportSheet = { showTrackExportSheet = false },
        )

        FloatingFullScreenPillHost(
            vm = vm,
            isScreenLocked = isScreenLocked,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 14.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        )

        if (isScreenLocked) {
            com.example.openobd.ui.components.ScreenLockOverlay(
                holdDurationMs = settings.touchLockHoldMs,
                onUnlock = vm::unlockScreen,
                onBlockedActionHint = {
                    val sec = String.format(java.util.Locale.US, "%.1fs", settings.touchLockHoldMs / 1000f)
                    vm.showUiMessage("Touch locked — hold the bottom pill $sec to unlock")
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        com.example.openobd.ui.components.OpenObdStartupSplash(
            visible = showStartupSplash,
            onDismiss = { showStartupSplash = false },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun shareExportedPair(
    context: android.content.Context,
    exported: Pair<android.net.Uri, String>,
    mime: String,
) {
    val (uri, fileName) = exported
    shareExportedUri(
        context = context,
        uri = uri,
        mime = mime,
        subject = "OpenOBD AI — $fileName",
        chooserTitle = "Share $fileName",
    )
}

private fun shareExportedUri(
    context: android.content.Context,
    uri: android.net.Uri,
    mime: String,
    subject: String,
    chooserTitle: String,
) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, chooserTitle)) }
}

private fun dispatchVehicle360Target(
    vm: MainDiagnosticViewModel,
    target: com.example.openobd.domain.intelligence.Vehicle360ToolTarget,
    arg: String,
    defaultMake: String,
) {
    when (target) {
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.HONDA_HDS -> vm.openHondaSuite(arg)
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.OBDB_BROWSER -> vm.openObdbBrowser()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.OPENDBC -> vm.openOpendbc(dbcName = arg, makeFilter = defaultMake)
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_VEHICLES -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES, query = arg, brand = defaultMake)
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_DTC_SAFETY -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.DTC_SAFETY, query = arg, brand = defaultMake)
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_RECALLS -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.RECALLS, brand = arg.ifBlank { defaultMake })
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_ECUS -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.EV_ECUS, brand = arg.ifBlank { defaultMake })
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_SERVICE -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.SERVICE, brand = arg.ifBlank { defaultMake })
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.RACE_ENGINEER_DTC -> vm.openMotorsportDtcAnalyzer(arg)
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.PERF_WALL -> vm.openPerfHub()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.DYNO -> vm.openDynoScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.DRAG -> vm.openDragSuite()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.GFORCE -> vm.openGForceScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.EGT -> vm.openEgtScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.ACOUSTICS -> vm.openAcousticScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.BATTERY -> vm.openBatteryTester()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.TPMS -> vm.openTpmsScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.DPF -> vm.openDpfScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.FULL_SCAN -> vm.openFullScanScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.ECU_CONTROLS -> vm.openEcuScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.MANUALS -> vm.selectTab(AppTab.MANUALS)
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.WIRING -> vm.openWiringScreen()
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.AI_MECHANIC -> vm.selectTab(AppTab.AI_MECHANIC)
        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.EXTERNAL_AI -> vm.openVehicle360(
            tab = com.example.openobd.ui.intelligence.Vehicle360Tab.EXTERNAL_AI,
            focusDtc = arg,
            preserveOneClickContext = true,
        )
    }
}

@Composable
private fun PerformanceOverlaysHost(
    vm: MainDiagnosticViewModel,
    onOpenTrackExportSheet: () -> Unit,
    shareTimeSlip: (SavedDragRun) -> Unit,
    exportDragCsv: (SavedDragRun) -> Unit,
    shareDynoSheet: (DynoRunResult) -> Unit,
) {
    val context = LocalContext.current
    val isDragSuiteOpen by vm.isDragSuiteOpen.collectAsStateWithLifecycle()
    val isCockpitOpen by vm.isCockpitOpen.collectAsStateWithLifecycle()
    val isDynoOpen by vm.isDynoOpen.collectAsStateWithLifecycle()
    val isGForceOpen by vm.isGForceOpen.collectAsStateWithLifecycle()
    val isEgtScreenOpen by vm.isEgtScreenOpen.collectAsStateWithLifecycle()
    val isAcousticOpen by vm.isAcousticOpen.collectAsStateWithLifecycle()

    if (isDragSuiteOpen) {
        val dragState by vm.dragState.collectAsStateWithLifecycle()
        val gpsStatus by vm.gpsStatus.collectAsStateWithLifecycle()
        val savedDragRuns by vm.savedDragRuns.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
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
            onExportJson = { run ->
                vm.runExportPairInBackground("Drag JSON", { shareExportedPair(context, it, "application/json") }) {
                    vm.exportDragRunJsonUri(run)
                }
            },
            onDeleteRun = vm::deleteDragRun,
            onOpenDyno = vm::openDynoScreen,
            onClose = vm::closeDragSuite,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isCockpitOpen) {
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val snapshot by vm.snapshot.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val fuelEconomy by vm.fuelEconomy.collectAsStateWithLifecycle()
        val livePowerSamples by vm.livePowerSamples.collectAsStateWithLifecycle()
        val gForceUiState by vm.gForceUiState.collectAsStateWithLifecycle()
        val egtUiState by vm.egtUiState.collectAsStateWithLifecycle()
        val tpmsUiState by vm.tpmsUiState.collectAsStateWithLifecycle()
        val acousticUiState by vm.acousticUiState.collectAsStateWithLifecycle()
        val dpfSnapshot by vm.dpfSnapshot.collectAsStateWithLifecycle()
        val savedBatteryTests by vm.savedBatteryTests.collectAsStateWithLifecycle()
        val dtcs by vm.dtcs.collectAsStateWithLifecycle()
        val anomalies by vm.anomalies.collectAsStateWithLifecycle()
        val sessionPeaks by vm.sessionPeaks.collectAsStateWithLifecycle()
        DriveCockpitScreen(
            connection = connection,
            snapshot = snapshot,
            unitSystem = settings.unitSystem,
            onToggleUnitSystem = {
                val next = if (settings.unitSystem == com.example.openobd.domain.anomaly.UnitSystem.METRIC) {
                    com.example.openobd.domain.anomaly.UnitSystem.IMPERIAL
                } else {
                    com.example.openobd.domain.anomaly.UnitSystem.METRIC
                }
                vm.setUnitSystem(next)
            },
            fuelEconomy = fuelEconomy,
            livePowerSamples = livePowerSamples,
            gForceUiState = gForceUiState,
            egtUiState = egtUiState,
            tpmsUiState = tpmsUiState,
            acousticUiState = acousticUiState,
            dpfSnapshot = dpfSnapshot,
            batterySohPct = savedBatteryTests.firstOrNull()?.sohPct,
            dtcCount = dtcs.size,
            anomalies = anomalies,
            maxRpm = settings.dashboardLayout.maxRpm,
            redlineRpm = settings.dashboardLayout.redlineRpm,
            dashboardLayout = settings.dashboardLayout,
            sessionPeaks = sessionPeaks,
            onOpenDyno = vm::openDynoScreen,
            onOpenDragSuite = vm::openDragSuite,
            onOpenGForce = vm::openGForceScreen,
            onOpenEgt = vm::openEgtScreen,
            onOpenTpms = vm::openTpmsScreen,
            onOpenBattery = vm::openBatteryTester,
            onOpenAcoustics = vm::openAcousticScreen,
            onOpenExport = onOpenTrackExportSheet,
            onClose = vm::closeCockpitScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isDynoOpen) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val savedDragRuns by vm.savedDragRuns.collectAsStateWithLifecycle()
        val dragState by vm.dragState.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val livePowerSamples by vm.livePowerSamples.collectAsStateWithLifecycle()
        val livePowerPeak by vm.livePowerPeak.collectAsStateWithLifecycle()
        val snapshot by vm.snapshot.collectAsStateWithLifecycle()
        val livePowerFuelProfile by vm.livePowerFuelProfile.collectAsStateWithLifecycle()
        val livePowerMode by vm.livePowerMode.collectAsStateWithLifecycle()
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
            onUpdateEngineDisplacementL = vm::updateEngineDisplacementL,
            onResetLivePowerChart = vm::resetLivePowerChart,
            onExportLiveDyno = { fmt ->
                vm.runExportPairInBackground("Live Dyno ${fmt.label}", { shareExportedPair(context, it, fmt.mimeType) }) {
                    vm.exportLiveDynoUri(fmt)
                }
            },
            onExportDrumDynoCsv = { summary, baseline, modeLabel ->
                vm.runExportPairInBackground("Dyno CSV", { shareExportedPair(context, it, "text/csv") }) {
                    vm.exportDrumDynoCsvUri(summary, baseline, modeLabel)
                }
            },
            onExportDrumDynoPdf = { summary, baseline, modeLabel ->
                vm.runExportPairInBackground("Dyno PDF", { shareExportedPair(context, it, "application/pdf") }) {
                    vm.exportDrumDynoPdfUri(summary, baseline, modeLabel)
                }
            },
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isGForceOpen) {
        val gForceUiState by vm.gForceUiState.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val snapshot by vm.snapshot.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val gForceLogCount by vm.gForceLogCount.collectAsStateWithLifecycle()
        GForceGaugeScreen(
            uiState = gForceUiState,
            unitSystem = settings.unitSystem,
            speedKmh = snapshot?.speedKmh,
            rpm = snapshot?.rpm,
            isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            onSelectRange = vm::setGForceRange,
            onSelectMountMode = vm::setGForceMountMode,
            onSelectFilterMode = vm::setGForceFilterMode,
            onTogglePeakPolygon = vm::toggleGForcePeakPolygon,
            onToggleInvertLateral = vm::toggleGForceInvertLateral,
            onCalibrateZero = vm::calibrateGForceZero,
            onResetPeaks = vm::resetGForcePeaks,
            onToggleSimulation = vm::toggleGForceSimulation,
            loggedSampleCount = gForceLogCount,
            onExportSession = { fmt ->
                vm.runExportPairInBackground("G-Force ${fmt.label}", { shareExportedPair(context, it, fmt.mimeType) }) {
                    vm.exportGForceSessionUri(fmt)
                }
            },
            onClose = vm::closeGForceScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isEgtScreenOpen) {
        val egtUiState by vm.egtUiState.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        EgtMonitorScreen(
            uiState = egtUiState,
            unitSystem = settings.unitSystem,
            onSelectFuelType = vm::setEgtFuelType,
            onUpdateTurbineConfig = vm::updateEgtTurbineConfig,
            onToggleSimulation = vm::toggleEgtSimulation,
            onResetPeaks = vm::resetEgtPeaks,
            onExportSession = { fmt ->
                vm.runExportPairInBackground("EGT ${fmt.label}", { shareExportedPair(context, it, fmt.mimeType) }) {
                    vm.exportEgtSessionUri(fmt)
                }
            },
            onClose = vm::closeEgtScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isAcousticOpen) {
        val acousticUiState by vm.acousticUiState.collectAsStateWithLifecycle()
        AcousticAnalyzerScreen(
            uiState = acousticUiState,
            onPermissionGranted = vm::onAcousticPermissionGranted,
            onRefreshMics = vm::refreshAcousticMics,
            onToggleMicSelection = vm::toggleAcousticMicSelection,
            onAssignMicZone = vm::assignAcousticMicZone,
            onSelectZone = vm::selectAcousticZone,
            onSelectDriveCondition = vm::selectAcousticDriveCondition,
            onToggleAutoDriveCondition = vm::toggleAcousticAutoDriveCondition,
            onStartCapture = vm::startAcousticCapture,
            onStopCapture = vm::stopAcousticCapture,
            onToggleSimulation = vm::toggleAcousticSimulation,
            onGenerateReport = vm::generateAcousticReport,
            onResetData = vm::resetAcousticData,
            onShareReport = { report ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Acoustic Noise Report")
                    putExtra(Intent.EXTRA_TEXT, report.buildShareText())
                }
                runCatching {
                    context.startActivity(Intent.createChooser(intent, "Share Acoustic Noise Report"))
                }
            },
            onExportCsv = { report ->
                vm.runExportPairInBackground("Acoustic CSV", { shareExportedPair(context, it, "text/csv") }) {
                    vm.exportAcousticReportCsvUri(report)
                }
            },
            onClose = vm::closeAcousticScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}

@Composable
private fun DiagnosticsOverlaysHost(
    vm: MainDiagnosticViewModel,
    shareFullScanReport: (com.example.openobd.domain.obd.FullVehicleScanReport) -> Unit,
    shareAllSensorsReport: (com.example.openobd.domain.obd.AllUnitsSensorReport) -> Unit,
    shareDtcEntry: (com.example.openobd.domain.obd.DtcEntry, com.example.openobd.domain.ai.DtcAiRepairAdvice?) -> Unit,
    shareVerificationReport: (com.example.openobd.domain.ai.OfficialVerificationReport) -> Unit,
    openExternalUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val isWiringScreenOpen by vm.isWiringScreenOpen.collectAsStateWithLifecycle()
    val isFullScanOpen by vm.isFullScanOpen.collectAsStateWithLifecycle()
    val isAllSensorsOpen by vm.isAllSensorsOpen.collectAsStateWithLifecycle()
    val isDtcDatabaseOpen by vm.isDtcDatabaseOpen.collectAsStateWithLifecycle()
    val isDpfScreenOpen by vm.isDpfScreenOpen.collectAsStateWithLifecycle()

    if (isWiringScreenOpen) {
        val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val snapshot by vm.snapshot.collectAsStateWithLifecycle()
        val dtcs by vm.dtcs.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val wiringUiState by vm.wiringUiState.collectAsStateWithLifecycle()
        val activeProtocol = ecuInfo?.protocolName ?: connection.initReport?.protocolDescription
        val wiringReport = remember(
            snapshot,
            connection.state,
            activeProtocol,
            dtcs,
            vehicleProfile,
            wiringUiState.dmmValues,
        ) {
            WiringDiagnosticsEngine.analyze(
                snapshot = snapshot,
                isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                protocolName = activeProtocol,
                dtcs = dtcs,
                vehicleProfile = vehicleProfile,
                savedDmmValues = wiringUiState.dmmValues,
            )
        }
        WiringDiagramsScreen(
            report = wiringReport,
            uiState = wiringUiState,
            vehicleTitle = vehicleProfile.displayTitle(),
            snapshot = snapshot,
            isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            dtcs = dtcs,
            onSearchDiagrams = vm::searchWiringDiagrams,
            onSaveSearchResult = vm::saveWiringSearchResult,
            onImportLocalImages = vm::importWiringImages,
            onRemoveDiagram = vm::removeWiringDiagram,
            onSaveDmmValue = vm::saveWiringDmmValue,
            onSelectContinuityScenario = vm::setContinuityScenario,
            onSaveContinuityStep = vm::saveContinuityStepReading,
            onSaveContinuityBranch = vm::saveContinuityBranchReading,
            onResetContinuityScenario = vm::resetContinuityScenario,
            onClose = vm::closeWiringScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isFullScanOpen) {
        val fullScanReport by vm.fullScanReport.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val scanProfile by vm.selectedScanProfile.collectAsStateWithLifecycle()
        val lockState by vm.lockState.collectAsStateWithLifecycle()
        val clipboardManager = context.getSystemService(android.content.ClipboardManager::class.java)
        FullVehicleScanScreen(
            report = fullScanReport,
            isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            selectedProfile = scanProfile,
            dtcClearLocked = lockState.dtcClearLocked,
            onClearAllDtcs = vm::clearAllScannedUdsDtcs,
            onClearModuleDtcs = vm::clearUdsModuleDtcs,
            onOpenEcuControls = {
                vm.closeFullScanScreen()
                vm.openEcuScreen()
            },
            onSelectProfile = vm::selectScanProfile,
            onCopyText = { lbl, txt ->
                clipboardManager?.setPrimaryClip(android.content.ClipData.newPlainText(lbl, txt))
                vm.showUiMessage("Copied $lbl commands")
            },
            onShareScript = { subj, body ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, subj)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                runCatching { context.startActivity(Intent.createChooser(sendIntent, subj)) }
            },
            onOpenHondaHds = {
                vm.closeFullScanScreen()
                vm.openHondaSuite()
            },
            onStartScan = vm::startFullVehicleScan,
            onLogToHistory = vm::logFullScanToHistory,
            onShareReport = shareFullScanReport,
            onAskAi = { prompt ->
                vm.closeFullScanScreen()
                vm.askAiFromWorkbench(prompt, "Multi-ECU Scan")
            },
            onClose = vm::closeFullScanScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isAllSensorsOpen) {
        val allSensorsReport by vm.allSensorsReport.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        com.example.openobd.ui.AllSensorsDecoderScreen(
            report = allSensorsReport,
            isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            onStartScan = vm::startAllSensorsScan,
            onExportReport = { asJson ->
                val mime = if (asJson) "application/json" else "text/csv"
                vm.runExportPairInBackground("All Sensors", { shareExportedPair(context, it, mime) }) {
                    vm.exportAllSensorsReportUri(asJson)
                }
            },
            onShareReport = shareAllSensorsReport,
            onInspectInTerminal = vm::inspectSensorInTerminal,
            onAnalyzeWithAi = vm::analyzeSensorWithAi,
            onClose = vm::closeAllSensorsScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isDtcDatabaseOpen) {
        val dtcDatabaseInitialQuery by vm.dtcDatabaseInitialQuery.collectAsStateWithLifecycle()
        val dtcs by vm.dtcs.collectAsStateWithLifecycle()
        val bookmarkedDtcCodes by vm.bookmarkedDtcCodes.collectAsStateWithLifecycle()
        val dtcAiAdviceMap by vm.dtcAiAdviceMap.collectAsStateWithLifecycle()
        val dtcVerificationMap by vm.dtcVerificationMap.collectAsStateWithLifecycle()
        val aiState by vm.aiState.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        com.example.openobd.ui.DtcDatabaseScreen(
            initialQuery = dtcDatabaseInitialQuery,
            activeDtcs = dtcs,
            bookmarkedCodes = bookmarkedDtcCodes,
            aiAdviceMap = dtcAiAdviceMap,
            verificationMap = dtcVerificationMap,
            activeAiBackend = aiState.activeBackend,
            onRequestAiAdviceForEntry = vm::requestDtcAiAdviceForEntry,
            onRequestAiAdviceForStructure = vm::requestDtcAiAdviceForStructure,
            onVerifyEntryOfficial = vm::verifyDtcWithGoogleSearch,
            onVerifyStructureOfficial = vm::verifyStructureWithGoogleSearch,
            onOpenUrl = openExternalUrl,
            onShareVerificationReport = shareVerificationReport,
            onOpenAiSettings = vm::openAiSettingsFromDtcDatabase,
            onOpenHondaSuite = vm::openHondaSuite,
            onOpenCaruspexDtc = { q ->
                vm.closeDtcDatabase()
                vm.openCaruspex(
                    tab = com.example.openobd.ui.caruspex.CaruspexTab.DTC_SAFETY,
                    query = q,
                    brand = vehicleProfile.make,
                )
            },
            onOpenMotorsportDtc = { q -> vm.openMotorsportDtcAnalyzer(q) },
            onOpenMechObdium = { q ->
                vm.closeDtcDatabase()
                vm.openMechObdium(q)
            },
            onToggleBookmark = vm::toggleDtcBookmark,
            onShareEntry = shareDtcEntry,
            onAskAi = vm::askAiFromWorkbench,
            onCopiedFeedback = vm::showUiMessage,
            onClose = vm::closeDtcDatabase,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isDpfScreenOpen) {
        val dpfSnapshot by vm.dpfSnapshot.collectAsStateWithLifecycle()
        val dpfCleanupReport by vm.dpfCleanupReport.collectAsStateWithLifecycle()
        val dpfCleanupSteps by vm.dpfCleanupSteps.collectAsStateWithLifecycle()
        val isBusyDpf by vm.isBusyDpf.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val lockState by vm.lockState.collectAsStateWithLifecycle()
        val snapshot by vm.snapshot.collectAsStateWithLifecycle()
        val dtcs by vm.dtcs.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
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
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}

@Composable
private fun VehicleLibsOverlaysHost(
    vm: MainDiagnosticViewModel,
    openExternalUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val isHondaSuiteOpen by vm.isHondaSuiteOpen.collectAsStateWithLifecycle()
    val isObdbOpen by vm.isObdbOpen.collectAsStateWithLifecycle()
    val isOpendbcOpen by vm.isOpendbcOpen.collectAsStateWithLifecycle()
    val isCaruspexOpen by vm.isCaruspexOpen.collectAsStateWithLifecycle()
    val isMotorsportDtcOpen by vm.isMotorsportDtcOpen.collectAsStateWithLifecycle()

    if (isHondaSuiteOpen) {
        val hondaSuiteInitialQuery by vm.hondaSuiteInitialQuery.collectAsStateWithLifecycle()
        val dtcs by vm.dtcs.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val isProbingHonda by vm.isProbingHonda.collectAsStateWithLifecycle()
        val hondaLiveProbeReport by vm.hondaLiveProbeReport.collectAsStateWithLifecycle()
        com.example.openobd.ui.honda.HondaSuiteScreen(
            store = vm.hondaDatabaseStore,
            initialQuery = hondaSuiteInitialQuery,
            activeDtcs = dtcs,
            isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            isProbingLive = isProbingHonda,
            liveProbeReport = hondaLiveProbeReport,
            onRunLiveProbe = vm::runHondaVcanProbe,
            onOpenHondaDbcs = { vm.openOpendbc(makeFilter = "Honda") },
            onOpenCaruspex = {
                vm.closeHondaSuite()
                vm.openCaruspex(brand = "Honda")
            },
            onShareText = { subject, body ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                runCatching { context.startActivity(Intent.createChooser(intent, subject)) }
            },
            onAskAi = { prompt, topic ->
                vm.closeHondaSuite()
                vm.askAiFromWorkbench(prompt, topic)
            },
            onFeedback = vm::showUiMessage,
            onClose = vm::closeHondaSuite,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isObdbOpen) {
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val isReadingObdbLive by vm.isReadingObdbLive.collectAsStateWithLifecycle()
        val obdbLiveReadResult by vm.obdbLiveReadResult.collectAsStateWithLifecycle()
        com.example.openobd.ui.obdb.ObdbBrowserScreen(
            repository = vm.obdbRepository,
            vehicleHint = "${vehicleProfile.make} ${vehicleProfile.model}".trim(),
            isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            isReadingLive = isReadingObdbLive,
            liveReadResult = obdbLiveReadResult,
            matchingDbcName = { obdbRepo -> vm.findMatchingDbcForObdb(obdbRepo) },
            onOpenMatchingDbc = { dbcName -> vm.openOpendbc(dbcName = dbcName) },
            onOpenCaruspex = { repo ->
                val parts = repo.split('-')
                vm.closeObdbBrowser()
                vm.openCaruspex(
                    tab = com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES,
                    brand = parts.firstOrNull().orEmpty(),
                    query = parts.drop(1).joinToString(" "),
                )
            },
            onReadCommandLive = vm::runObdbLiveRead,
            onFeedback = vm::showUiMessage,
            onClose = vm::closeObdbBrowser,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isOpendbcOpen) {
        val opendbcInitialName by vm.opendbcInitialName.collectAsStateWithLifecycle()
        val opendbcInitialMake by vm.opendbcInitialMake.collectAsStateWithLifecycle()
        val activeSnifferDbc by vm.activeSnifferDbc.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        com.example.openobd.ui.opendbc.OpendbcScreen(
            repository = vm.opendbcRepository,
            initialDbcName = opendbcInitialName,
            initialMakeFilter = opendbcInitialMake,
            activeSnifferDbcName = activeSnifferDbc?.name,
            onAttachToSniffer = vm::attachSnifferDbc,
            onOpenCanSniffer = {
                vm.closeOpendbc()
                vm.openProSuite()
            },
            onOpenHondaSuite = {
                vm.closeOpendbc()
                vm.openHondaSuite()
            },
            onOpenObdbBrowser = {
                vm.closeOpendbc()
                vm.openObdbBrowser()
            },
            onOpenCaruspex = {
                vm.closeOpendbc()
                vm.openCaruspex(brand = vehicleProfile.make, query = vehicleProfile.model)
            },
            onAskAi = { prompt, topic ->
                vm.closeOpendbc()
                vm.askAiFromWorkbench(prompt, topic)
            },
            onFeedback = vm::showUiMessage,
            onClose = vm::closeOpendbc,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isCaruspexOpen) {
        val caruspexInitialTab by vm.caruspexInitialTab.collectAsStateWithLifecycle()
        val caruspexInitialQuery by vm.caruspexInitialQuery.collectAsStateWithLifecycle()
        val caruspexInitialBrand by vm.caruspexInitialBrand.collectAsStateWithLifecycle()
        val dtcs by vm.dtcs.collectAsStateWithLifecycle()
        com.example.openobd.ui.caruspex.CaruspexHubScreen(
            repository = vm.caruspexRepository,
            initialTab = caruspexInitialTab,
            initialQuery = caruspexInitialQuery,
            initialBrand = caruspexInitialBrand,
            activeDtcs = dtcs,
            onOpenHondaSuite = { q ->
                vm.closeCaruspex()
                vm.openHondaSuite(q)
            },
            onOpenObdbBrowser = {
                vm.closeCaruspex()
                vm.openObdbBrowser()
            },
            onOpenOpendbc = { make ->
                vm.closeCaruspex()
                vm.openOpendbc(makeFilter = make)
            },
            onOpenCanSniffer = {
                vm.closeCaruspex()
                vm.openProSuite()
            },
            onOpenUrl = openExternalUrl,
            onAskAi = { prompt, topic ->
                vm.closeCaruspex()
                vm.askAiFromWorkbench(prompt, topic)
            },
            onOpenRaceEngineer = { code -> vm.openMotorsportDtcAnalyzer(code) },
            onClose = vm::closeCaruspex,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isMotorsportDtcOpen) {
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
        val motorsportDtcInitialCode by vm.motorsportDtcInitialCode.collectAsStateWithLifecycle()
        val dtcs by vm.dtcs.collectAsStateWithLifecycle()
        val motorsportDtcReport by vm.motorsportDtcReport.collectAsStateWithLifecycle()
        val isAnalyzingMotorsportDtc by vm.isAnalyzingMotorsportDtc.collectAsStateWithLifecycle()
        val motorsportAiState by vm.motorsportAiState.collectAsStateWithLifecycle()
        val aiState by vm.aiState.collectAsStateWithLifecycle()
        val vehicleText = listOf(vehicleProfile.year, vehicleProfile.make, vehicleProfile.model)
            .filter { it.isNotBlank() }.joinToString(" ").trim()
            .ifBlank { ecuInfo?.vinInfo?.shortSummary.orEmpty() }
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val lockState by vm.lockState.collectAsStateWithLifecycle()
        com.example.openobd.ui.dtc.MotorsportDtcAnalyzerScreen(
            initialCode = motorsportDtcInitialCode,
            initialVehicleLabel = vehicleText,
            activeDtcs = dtcs,
            report = motorsportDtcReport,
            isAnalyzingOffline = isAnalyzingMotorsportDtc,
            aiState = motorsportAiState,
            activeAiBackend = aiState.activeBackend,
            isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            dtcClearLocked = lockState.dtcClearLocked,
            onOpenClearDtcs = {
                vm.closeMotorsportDtcAnalyzer()
                vm.openEcuScreen()
            },
            onAnalyzeOffline = vm::analyzeMotorsportDtcOffline,
            onEnhanceWithAi = vm::enhanceMotorsportDtcWithAi,
            onOpenAiSettings = {
                vm.closeMotorsportDtcAnalyzer()
                vm.openAiSettingsFromDtcDatabase()
            },
            onOpenHondaSuite = { code ->
                vm.closeMotorsportDtcAnalyzer()
                vm.openHondaSuite(code)
            },
            onOpenCaruspex = { code ->
                vm.closeMotorsportDtcAnalyzer()
                vm.openCaruspex(
                    tab = com.example.openobd.ui.caruspex.CaruspexTab.DTC_SAFETY,
                    query = code,
                    brand = vehicleProfile.make,
                )
            },
            onOpenObdbBrowser = {
                vm.closeMotorsportDtcAnalyzer()
                vm.openObdbBrowser()
            },
            onOpenOpendbc = {
                vm.closeMotorsportDtcAnalyzer()
                vm.openOpendbc(makeFilter = vehicleProfile.make)
            },
            onOpenExternalAi = { code ->
                vm.closeMotorsportDtcAnalyzer()
                vm.openVehicle360(
                    tab = com.example.openobd.ui.intelligence.Vehicle360Tab.EXTERNAL_AI,
                    focusDtc = code,
                )
            },
            onShareReport = { body ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Race Engineer Report")
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "Share Race Engineer Report")) }
            },
            onClose = vm::closeMotorsportDtcAnalyzer,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}

@Composable
private fun IntelligenceAndHubHost(
    vm: MainDiagnosticViewModel,
    shareReport: () -> Unit,
) {
    val context = LocalContext.current
    val isToolHubOpen by vm.isToolHubOpen.collectAsStateWithLifecycle()
    val isOneClickDiagOpen by vm.isOneClickDiagOpen.collectAsStateWithLifecycle()
    val isVehicle360Open by vm.isVehicle360Open.collectAsStateWithLifecycle()

    if (isToolHubOpen) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        com.example.openobd.ui.components.ToolHubScreen(
            simpleMode = settings.simpleModeEnabled,
            isMetric = settings.unitSystem == com.example.openobd.domain.anomaly.UnitSystem.METRIC,
            isFullScreen = settings.immersiveFullScreen,
            onToggleSimpleMode = vm::toggleSimpleMode,
            onToggleUnits = {
                val next = if (settings.unitSystem == com.example.openobd.domain.anomaly.UnitSystem.METRIC) {
                    com.example.openobd.domain.anomaly.UnitSystem.IMPERIAL
                } else {
                    com.example.openobd.domain.anomaly.UnitSystem.METRIC
                }
                vm.setUnitSystem(next)
            },
            onToggleFullScreen = vm::toggleImmersiveFullScreen,
            onLockScreen = vm::lockScreen,
            onOpenCustomizer = vm::openDashboardCustomizer,
            onShareReport = shareReport,
            onOpenOneClickDiag = { vm.openOneClickDiagnosis() },
            onOpenFaultCodes = { vm.openMotorsportDtcAnalyzer() },
            onOpenVehicle360 = { vm.openVehicle360() },
            onOpenCockpit = vm::openCockpitScreen,
            onOpenBattery = vm::openBatteryTester,
            onOpenTpms = vm::openTpmsScreen,
            onOpenWiring = vm::openWiringScreen,
            onOpenDpf = vm::openDpfScreen,
            onOpenPartCamera = vm::openPartCamera,
            onOpenAlerts = vm::openAlertsScreen,
            onOpenPerfWall = vm::openPerfHub,
            onOpenDyno = vm::openDynoScreen,
            onOpenDrag = vm::openDragSuite,
            onOpenGForce = vm::openGForceScreen,
            onOpenEgt = vm::openEgtScreen,
            onOpenAcoustics = vm::openAcousticScreen,
            onOpenHondaSuite = { vm.openHondaSuite() },
            onOpenObdb = vm::openObdbBrowser,
            onOpenOpendbc = { vm.openOpendbc() },
            onOpenCaruspex = { vm.openCaruspex(brand = vehicleProfile.make, query = vehicleProfile.model) },
            onOpenFullScan = vm::openFullScanScreen,
            onOpenAllSensors = vm::openAllSensorsScreen,
            onOpenCustomPids = vm::openCustomPidEditor,
            onOpenOilCheck = vm::openOilCheck,
            onOpenTollCheck = vm::openTollMonitor,
            onOpenTerminal = vm::openTerminal,
            onOpenProSuite = vm::openProSuite,
            onOpenCaptureGuide = { vm.openLiveCaptureGuide(connection.activeDevice) },
            onOpenEcuControls = vm::openEcuScreen,
            onOpenCarXRay = { vm.openCarXRay() },
            onOpenFogVision = vm::openFogVision,
            onOpenAndroidAuto = vm::openAndroidAuto,
            onOpenMechObdium = { vm.openMechObdium() },
            onOpenVpicGuides = vm::openVpicGuides,
            onOpenCharm = vm::openCharm,
            onOpenStackHub = vm::openStackHub,
            onOpenVault = vm::openVault,
            onOpenObscura = vm::openObscura,
            onOpenConnectorHub = vm::openConnectorHub,
            onOpenMasterReport = vm::openMasterReport,
            onOpenAllLibsHub = vm::openAllLibsHub,
            onClose = vm::closeToolHub,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isOneClickDiagOpen) {
        val oneClickReport by vm.oneClickReport.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        com.example.openobd.ui.intelligence.OneClickDiagnosisScreen(
            report = oneClickReport,
            isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            isSimulator = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR,
            vehicleLabel = vehicleProfile.displayTitle(),
            linkHealth = connection.linkHealth,
            simpleMode = settings.simpleModeEnabled,
            onRunFullDiagnosis = vm::startOneClickDiagnosis,
            onCancelDiagnosis = vm::cancelOneClickDiagnosis,
            onNavigateTool = { target, arg ->
                vm.closeOneClickDiagnosis()
                dispatchVehicle360Target(vm, target, arg, vehicleProfile.make)
            },
            onSendAllToExternalAi = { rep ->
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("OpenOBD AI 14-Stage Report", rep.buildExternalAiContextBlock()))
                vm.sendOneClickReportToExternalAi(rep)
            },
            onOpenVehicle360 = {
                vm.closeOneClickDiagnosis()
                vm.openVehicle360()
            },
            onShareReport = { rep ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI — 14-Stage Diagnosis (${rep.vehicleLabel})")
                    putExtra(Intent.EXTRA_TEXT, rep.buildShareReport())
                }
                runCatching { context.startActivity(Intent.createChooser(sendIntent, "Share 14-Stage Diagnosis Report")) }
            },
            onClose = vm::closeOneClickDiagnosis,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isVehicle360Open) {
        val vehicle360Dossier by vm.vehicle360Dossier.collectAsStateWithLifecycle()
        val isBuildingVehicle360 by vm.isBuildingVehicle360.collectAsStateWithLifecycle()
        val vehicle360InitialTab by vm.vehicle360InitialTab.collectAsStateWithLifecycle()
        val vehicle360FocusDtc by vm.vehicle360FocusDtc.collectAsStateWithLifecycle()
        val aiState by vm.aiState.collectAsStateWithLifecycle()
        val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val externalAiDraftText by vm.externalAiDraftText.collectAsStateWithLifecycle()
        val externalAiDraftSourceApp by vm.externalAiDraftSourceApp.collectAsStateWithLifecycle()
        val externalAiDraftParsed by vm.externalAiDraftParsed.collectAsStateWithLifecycle()
        val externalAiDraftError by vm.externalAiDraftError.collectAsStateWithLifecycle()
        val savedExternalAiResults by vm.savedExternalAiResults.collectAsStateWithLifecycle()
        val oneClickExtAiContext by vm.oneClickExtAiContext.collectAsStateWithLifecycle()
        val clipboardManager = context.getSystemService(android.content.ClipboardManager::class.java)
        val copyToClipboard: (String, String) -> Unit = { label, text ->
            clipboardManager?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
        }
        com.example.openobd.ui.intelligence.Vehicle360Screen(
            dossier = vehicle360Dossier,
            isBuilding = isBuildingVehicle360,
            initialTab = vehicle360InitialTab,
            initialFocusDtc = vehicle360FocusDtc,
            activeAiBackend = aiState.activeBackend,
            hasLiveEcuVin = ecuInfo?.vinInfo != null,
            externalAiDraftText = externalAiDraftText,
            externalAiDraftSourceApp = externalAiDraftSourceApp,
            externalAiDraftParsed = externalAiDraftParsed,
            externalAiDraftError = externalAiDraftError,
            savedExternalAiResults = savedExternalAiResults,
            extraContextBlock = oneClickExtAiContext,
            onRefreshDossier = vm::refreshVehicle360Dossier,
            onSyncVinToProfile = { vm.syncVinToVehicleProfile(silent = false) },
            onNavigateTool = { target, arg ->
                vm.closeVehicle360()
                dispatchVehicle360Target(vm, target, arg, vehicleProfile.make)
            },
            onDraftTextChange = vm::updateExternalAiDraftText,
            onDraftSourceChange = vm::updateExternalAiDraftSource,
            onParseDraft = vm::parseExternalAiDraft,
            onClearDraft = vm::clearExternalAiDraft,
            onSaveDraftResult = vm::saveExternalAiDraftResult,
            onToggleSavedChecklist = vm::toggleExternalAiChecklist,
            onDeleteSavedResult = vm::deleteExternalAiResult,
            onLaunchExternalAi = { target, fullPrompt, conciseQuery ->
                copyToClipboard("OpenOBD AI Grounded Prompt", fullPrompt)
                if (target == com.example.openobd.domain.ai.ExternalAiTarget.SHARE_SHEET) {
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Vehicle 360° Prompt")
                        putExtra(Intent.EXTRA_TEXT, fullPrompt)
                    }
                    runCatching { context.startActivity(Intent.createChooser(sendIntent, "Send Prompt to AI App")) }
                } else {
                    val url = target.buildLaunchUrl(fullPrompt, conciseQuery)
                    val opened = (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) &&
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }.isSuccess
                    vm.showUiMessage(
                        if (opened) "Full dossier copied! Paste in ${target.displayName} if truncated."
                        else "Full dossier copied — no browser found for ${target.displayName}."
                    )
                }
            },
            onCopyPrompt = { prompt ->
                copyToClipboard("OpenOBD AI Grounded Prompt", prompt)
                vm.showUiMessage("Full grounded prompt copied (${prompt.length} chars)")
            },
            onShareText = { subject, body ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                runCatching { context.startActivity(Intent.createChooser(sendIntent, subject)) }
            },
            onOpenUrl = { url ->
                if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                }
            },
            onShowMessage = vm::showUiMessage,
            onClose = vm::closeVehicle360,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}

@Composable
private fun WorkbenchOverlaysHost(
    vm: MainDiagnosticViewModel,
    shareTerminalLog: () -> Unit,
    onPickEcuDb: () -> Unit,
    onPickCandump: () -> Unit,
    onPickPo: () -> Unit,
) {
    val context = LocalContext.current
    val isProSuiteOpen by vm.isProSuiteOpen.collectAsStateWithLifecycle()
    val isAlertsScreenOpen by vm.isAlertsScreenOpen.collectAsStateWithLifecycle()
    val isEcuScreenOpen by vm.isEcuScreenOpen.collectAsStateWithLifecycle()
    val isTerminalOpen by vm.isTerminalOpen.collectAsStateWithLifecycle()
    val isCustomPidEditorOpen by vm.isCustomPidEditorOpen.collectAsStateWithLifecycle()
    val isOilCheckOpen by vm.isOilCheckOpen.collectAsStateWithLifecycle()

    if (isProSuiteOpen) {
        val i18nCatalogs by vm.i18nCatalogs.collectAsStateWithLifecycle()
        val activeLanguageCode by vm.activeLanguageCode.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val isBusyPro by vm.isBusyPro.collectAsStateWithLifecycle()
        val snapshot by vm.snapshot.collectAsStateWithLifecycle()
        val customScreens by vm.customScreens.collectAsStateWithLifecycle()
        val isRecordingScreen by vm.isRecordingScreen.collectAsStateWithLifecycle()
        val recordedFramesCount by vm.recordedFramesCount.collectAsStateWithLifecycle()
        val lastScreenRecording by vm.lastScreenRecording.collectAsStateWithLifecycle()
        val isSniffingCan by vm.isSniffingCan.collectAsStateWithLifecycle()
        val canFrames by vm.canFrames.collectAsStateWithLifecycle()
        val canStats by vm.canStats.collectAsStateWithLifecycle()
        val activeSnifferDbc by vm.activeSnifferDbc.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val doipStatusText by vm.doipStatusText.collectAsStateWithLifecycle()
        val kwpStatusText by vm.kwpStatusText.collectAsStateWithLifecycle()
        val dbDocuments by vm.dbDocuments.collectAsStateWithLifecycle()
        val dbGraphics by vm.dbGraphics.collectAsStateWithLifecycle()
        val dbStatusText by vm.dbStatusText.collectAsStateWithLifecycle()
        val plugins by vm.plugins.collectAsStateWithLifecycle()
        val lastPluginReport by vm.lastPluginReport.collectAsStateWithLifecycle()
        val pyCliLogs by vm.pyCliLogs.collectAsStateWithLifecycle()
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
            activeSnifferDbc = activeSnifferDbc,
            onOpenOpendbcBrowser = {
                vm.closeProSuite()
                vm.openOpendbc()
            },
            onOpenCaruspexEcus = {
                vm.closeProSuite()
                vm.openCaruspex(
                    tab = com.example.openobd.ui.caruspex.CaruspexTab.EV_ECUS,
                    brand = vehicleProfile.make,
                )
            },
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
                val mime = if (asJson) "application/json" else "text/csv"
                vm.runExportPairInBackground("Screen Recording", { shareExportedPair(context, it, mime) }) {
                    vm.exportScreenRecordingUri(asJson)
                }
            },
            onProbeCommandInTerminal = vm::probeProCommand,
            onToggleCanSniffer = vm::toggleCanSniffer,
            onClearCanFrames = vm::clearCanFrames,
            onExportCanFrames = { asJson ->
                val mime = if (asJson) "application/json" else "text/csv"
                vm.runExportPairInBackground("CAN Frames", { shareExportedPair(context, it, mime) }) {
                    vm.exportCanFramesUri(asJson)
                }
            },
            onImportCandumpText = vm::importCandumpLogText,
            onPickCandumpFile = onPickCandump,
            onReplayDbcSample = vm::replayDbcSampleFrames,
            onCopyText = { lbl, txt ->
                val clipboardManager = context.getSystemService(android.content.ClipboardManager::class.java)
                clipboardManager?.setPrimaryClip(android.content.ClipData.newPlainText(lbl, txt))
                vm.showUiMessage("Copied $lbl")
            },
            onProbeDoipUdp = vm::probeDoipUdp,
            onProbeDoipTcp = vm::probeDoipTcp,
            onRunKwpInit = vm::runKwp2000Init,
            onPickEcuZipOrXml = onPickEcuDb,
            onLoadSampleEcuZip = vm::loadSampleEcuZip,
            onRunPlugin = vm::runDiagnosticPlugin,
            onImportPluginJson = vm::importPluginJson,
            onRunPyScript = vm::runPyCliScript,
            onClearPyLogs = vm::clearPyCliLogs,
            onSelectLanguage = vm::selectLanguageCode,
            onImportPoFile = onPickPo,
            onExportActivePo = {
                vm.runExportPairInBackground("PO Catalog", { shareExportedPair(context, it, "text/plain") }) {
                    vm.exportActivePoCatalogUri()
                }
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
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isAlertsScreenOpen) {
        val settings by vm.settings.collectAsStateWithLifecycle()
        val activeCustomAlerts by vm.activeCustomAlerts.collectAsStateWithLifecycle()
        TelemetryAlertScreen(
            config = settings.alertConfig,
            activeAlerts = activeCustomAlerts,
            unitSystem = settings.unitSystem,
            onUpdateConfig = vm::updateAlertConfig,
            onTestRule = vm::testAlertRule,
            onClose = vm::closeAlertsScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isEcuScreenOpen) {
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
        val isReadingEcu by vm.isReadingEcu.collectAsStateWithLifecycle()
        val cleanupReport by vm.cleanupReport.collectAsStateWithLifecycle()
        val cleanupProgress by vm.cleanupProgress.collectAsStateWithLifecycle()
        val isBusyDtc by vm.isBusyDtc.collectAsStateWithLifecycle()
        val lockState by vm.lockState.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val detectedVehicle by vm.detectedVehicle.collectAsStateWithLifecycle()
        EcuControlsScreen(
            connection = connection,
            ecuInfo = ecuInfo,
            isReadingEcu = isReadingEcu,
            cleanupReport = cleanupReport,
            cleanupProgress = cleanupProgress,
            isBusyCleanup = isBusyDtc,
            lockState = lockState,
            unitSystem = settings.unitSystem,
            detectedVehicle = detectedVehicle,
            onSetManualFuelOverride = vm::setManualFuelOverride,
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
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isTerminalOpen) {
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val snapshot by vm.snapshot.collectAsStateWithLifecycle()
        val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
        val lockState by vm.lockState.collectAsStateWithLifecycle()
        val terminalEntries by vm.terminalEntries.collectAsStateWithLifecycle()
        val terminalHistory by vm.terminalHistory.collectAsStateWithLifecycle()
        val isPollingPausedForTerminal by vm.isPollingPausedForTerminal.collectAsStateWithLifecycle()
        val isRunningTerminalCommand by vm.isRunningTerminalCommand.collectAsStateWithLifecycle()
        val flashState by vm.flashState.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val terminalInitialFlashTab by vm.terminalInitialFlashTab.collectAsStateWithLifecycle()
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
            onToggleDtcClearLock = vm::setDtcClearLocked,
            onLoadFirmwareUri = vm::loadFirmwareFromUri,
            onLoadSampleFirmware = vm::loadSampleFirmwareImage,
            onCaptureFlashBackup = vm::captureFlashBackupId,
            onProbeBootloader = vm::probeBootloaderUds,
            onStartFlashWorkflow = vm::startFlashWorkflow,
            onAskAiAssistant = vm::askAiFromWorkbench,
            onClose = vm::closeTerminal,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            onOpenCustomPids = {
                vm.closeTerminal()
                vm.openCustomPidEditor()
            },
        )
    }

    if (isCustomPidEditorOpen) {
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val customPids by vm.customPids.collectAsStateWithLifecycle()
        val customPidReadings by vm.customPidReadings.collectAsStateWithLifecycle()
        val isCustomPidPolling by vm.isCustomPidPolling.collectAsStateWithLifecycle()
        val customPidPollIntervalMs by vm.customPidPollIntervalMs.collectAsStateWithLifecycle()
        val customPidBusyId by vm.customPidBusyId.collectAsStateWithLifecycle()
        com.example.openobd.ui.custompid.CustomPidEditorScreen(
            connection = connection,
            pids = customPids,
            readings = customPidReadings,
            isPolling = isCustomPidPolling,
            pollIntervalMs = customPidPollIntervalMs,
            busyPidId = customPidBusyId,
            onSetPollInterval = vm::setCustomPidPollIntervalMs,
            onStartPolling = vm::startCustomPidPolling,
            onStopPolling = vm::stopCustomPidPolling,
            onPollAllOnce = vm::pollAllEnabledCustomPidsOnce,
            onTestPidOnce = vm::testCustomPidOnce,
            onSavePid = vm::saveCustomPid,
            onToggleEnabled = vm::toggleCustomPidEnabled,
            onDeletePid = vm::deleteCustomPid,
            onAddPreset = vm::addCustomPidPreset,
            onExportJson = vm::exportCustomPidsJson,
            onImportJson = vm::importCustomPidsJson,
            onClose = vm::closeCustomPidEditor,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isOilCheckOpen) {
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val oilProbeResult by vm.oilProbeResult.collectAsStateWithLifecycle()
        val oilAssessment by vm.oilAssessment.collectAsStateWithLifecycle()
        val isProbingOilSensors by vm.isProbingOilSensors.collectAsStateWithLifecycle()
        val transientOilCarId by vm.transientOilCarId.collectAsStateWithLifecycle()
        val effectiveOilProfile = transientOilCarId?.takeIf { !settings.oilServiceProfile.useCustomCar }
            ?.let { settings.oilServiceProfile.copy(selectedCarId = it, useCustomCar = false) }
            ?: settings.oilServiceProfile
        com.example.openobd.ui.oil.OilCheckScreen(
            connectionState = connection.state,
            profile = effectiveOilProfile,
            probe = oilProbeResult,
            assessment = oilAssessment,
            isProbing = isProbingOilSensors,
            onRunCheck = vm::runLiveOilSensorCheck,
            onAutoFetchCar = vm::resyncAndRunOilCheck,
            onSelectCar = vm::selectCarOilSpec,
            onSaveCustomCar = vm::saveCustomOilCarSpec,
            onChangeDrivingCondition = vm::updateOilDrivingCondition,
            onUpdateOdometers = vm::updateOilOdometers,
            onUpdateLastChangeDate = vm::updateOilLastChangeDate,
            onMarkOilChangedToday = vm::markOilChangedToday,
            onClose = vm::closeOilCheck,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}

@Composable
private fun HardwareSuitesOverlaysHost(vm: MainDiagnosticViewModel) {
    val context = LocalContext.current
    val isBatteryTesterOpen by vm.isBatteryTesterOpen.collectAsStateWithLifecycle()
    val isTpmsOpen by vm.isTpmsOpen.collectAsStateWithLifecycle()
    val isCameraOpen by vm.isCameraOpen.collectAsStateWithLifecycle()

    if (isBatteryTesterOpen) {
        val batteryUiState by vm.batteryUiState.collectAsStateWithLifecycle()
        val savedBatteryTests by vm.savedBatteryTests.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        com.example.openobd.ui.battery.BatteryTesterScreen(
            state = batteryUiState,
            savedTests = savedBatteryTests,
            isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            vehicleTitle = vehicleProfile.displayTitle(),
            onStartBleScan = vm::startBatteryBleScan,
            onStopBleScan = vm::stopBatteryBleScan,
            onConnectBleDevice = vm::connectBatteryBleDevice,
            onStartObdVoltageFeed = vm::startBatteryObdFeed,
            onProbeObdBatteryBms = vm::probeObdBatteryAndBms,
            onStartSimulationMode = vm::startBatterySimulation,
            onDisconnect = vm::disconnectBatteryHardware,
            onUpdateConfig = vm::updateBatteryConfig,
            onRunFullAutoSuite = vm::runFullBatterySuite,
            onRunHealthTest = vm::runBatteryHealthTest,
            onRunCrankingTest = vm::runBatteryCrankingTest,
            onRunChargingTest = vm::runBatteryChargingTest,
            onEvaluateParasiticDraw = vm::evaluateBatteryParasiticDraw,
            onEvaluateCableDrop = vm::evaluateBatteryCableDrop,
            onToggleBmsChecklist = vm::toggleBmsChecklistItem,
            onOpenTpmsScreen = {
                vm.closeBatteryTester()
                vm.openTpmsScreen()
            },
            onSaveCurrentResult = vm::saveCurrentBatteryTest,
            onSendRawCommand = vm::sendBatteryRawCommand,
            onDeleteTest = vm::deleteBatteryTest,
            onShareTest = { test ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Battery Report — ${test.overallVerdict.label}")
                    putExtra(Intent.EXTRA_TEXT, test.formatShareReportText())
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "Share Battery Report")) }
            },
            onExportAll = { asJson ->
                val mime = if (asJson) "application/json" else "text/csv"
                vm.runExportPairInBackground("Battery Tests", { shareExportedPair(context, it, mime) }) {
                    vm.exportBatteryTestsUri(asJson)
                }
            },
            onClose = vm::closeBatteryTester,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isTpmsOpen) {
        val tpmsUiState by vm.tpmsUiState.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val connection by vm.connectionState.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        com.example.openobd.ui.tpms.TpmsAndPressureScreen(
            state = tpmsUiState,
            unitSystem = settings.unitSystem,
            isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
            vehicleTitle = vehicleProfile.displayTitle(),
            onStartBleScan = vm::startTpmsBleScan,
            onStopBleScan = vm::stopTpmsBleScan,
            onConnectReceiver = vm::connectTpmsReceiver,
            onProbeObdTpms = vm::probeObdTpms,
            onStartSimulation = vm::startTpmsSimulation,
            onDisconnect = vm::disconnectTpms,
            onUpdateLoadConfig = vm::updateTireLoadConfig,
            onSwapWheels = vm::swapTpmsWheels,
            onSetShowAllNearbyBle = vm::setTpmsShowAllNearby,
            onSaveSensor = vm::addOrUpdateSavedTpmsSensor,
            onSaveSensorFull = { addr, name, pos, id, isRx, prof, pOff, tOff, notes, enabled, prevAddr, aesKeyHex ->
                vm.addOrUpdateSavedTpmsSensor(
                    address = addr,
                    name = name,
                    position = pos,
                    sensorId = id,
                    isReceiverGatt = isRx,
                    decoderProfile = prof,
                    pressureOffsetPsi = pOff,
                    tempOffsetC = tOff,
                    notes = notes,
                    enabled = enabled,
                    previousAddress = prevAddr,
                    swapIfOccupied = true,
                    aesKeyHex = aesKeyHex,
                )
            },
            onReassignSensor = vm::reassignOrSwapSavedTpmsSensor,
            onToggleSensorEnabled = vm::toggleSavedTpmsSensorEnabled,
            onUpdateMonitoringConfig = vm::updateTpmsMonitoringConfig,
            onExportBackupJson = vm::exportTpmsBackupJson,
            onImportBackupJson = vm::importTpmsBackupJson,
            onRemoveSavedSensor = vm::removeSavedTpmsSensor,
            onRelinkSavedSensors = vm::relinkSavedTpmsSensors,
            vehicleProfile = vehicleProfile,
            onSyncObdVehicleDetails = { vm.syncObdVehicleDetailsForTpms(silent = false) },
            onSaveCarDetails = vm::saveCarDetailsFromTpms,
            onClearDebugPackets = vm::clearTpmsDebugPackets,
            onUsbBtAction = vm::handleUsbBtAction,
            onClose = vm::closeTpmsScreen,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }

    if (isCameraOpen) {
        val manuals by vm.manualDocuments.collectAsStateWithLifecycle()
        val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
        val aiState by vm.aiState.collectAsStateWithLifecycle()
        val partScanState by vm.partScanState.collectAsStateWithLifecycle()
        PartCameraScreen(
            manualCount = manuals.size,
            vehicleTitle = vehicleProfile.displayTitle(),
            activeAiBackend = aiState.activeBackend,
            partScanState = partScanState,
            createTempCameraUri = { vm.imageProcessor.createTempCameraUri() },
            onScanPartWithGemini = vm::scanPartWithGemini,
            onResetPartScan = vm::resetPartScanState,
            onContinueToManualGuide = vm::continuePartToManualGuide,
            onSearchReplacementPart = { suggestion, part ->
                val url = part.buildPartSearchUrl(suggestion, vehicleProfile)
                val scheme = runCatching { android.net.Uri.parse(url).scheme?.lowercase(java.util.Locale.US) }.getOrNull()
                if (scheme == "https" || scheme == "http") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                }
            },
            onSharePartReport = { part ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Part Scan — ${part.partName}")
                    putExtra(Intent.EXTRA_TEXT, part.buildShareReportText(vehicleProfile.displayTitle()))
                }
                runCatching { context.startActivity(Intent.createChooser(intent, "Share Part Scan Report")) }
            },
            onOpenAiSettings = vm::openAiSettingsFromCamera,
            onCopiedFeedback = vm::showUiMessage,
            onClose = vm::closePartCamera,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        )
    }
}

@Composable
private fun TrackExportSheetHost(
    vm: MainDiagnosticViewModel,
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    val context = LocalContext.current
    val livePowerSamples by vm.livePowerSamples.collectAsStateWithLifecycle()
    val savedDragRuns by vm.savedDragRuns.collectAsStateWithLifecycle()
    val gForceLogCount by vm.gForceLogCount.collectAsStateWithLifecycle()
    val egtUiState by vm.egtUiState.collectAsStateWithLifecycle()
    TrackExportSheet(
        dynoSampleCount = livePowerSamples.size,
        dragRunCount = savedDragRuns.size,
        gForceSampleCount = gForceLogCount,
        egtSampleCount = egtUiState.history.size,
        onExportDyno = { fmt ->
            onDismiss()
            vm.runExportPairInBackground("Live Dyno ${fmt.label}", { shareExportedPair(context, it, fmt.mimeType) }) {
                vm.exportLiveDynoUri(fmt)
            }
        },
        onExportDragRuns = { fmt ->
            onDismiss()
            vm.runExportPairInBackground("Drag Runs ${fmt.label}", { shareExportedPair(context, it, fmt.mimeType) }) {
                vm.exportAllDragRunsUri(fmt)
            }
        },
        onExportGForce = { fmt ->
            onDismiss()
            vm.runExportPairInBackground("G-Force ${fmt.label}", { shareExportedPair(context, it, fmt.mimeType) }) {
                vm.exportGForceSessionUri(fmt)
            }
        },
        onExportEgt = { fmt ->
            onDismiss()
            vm.runExportPairInBackground("EGT ${fmt.label}", { shareExportedPair(context, it, fmt.mimeType) }) {
                vm.exportEgtSessionUri(fmt)
            }
        },
        onExportCombinedBundle = {
            onDismiss()
            vm.runExportPairInBackground("Track Bundle JSON", { shareExportedPair(context, it, "application/json") }) {
                vm.exportTrackBundleJsonUri()
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun OpenObdNavigationRail(
    currentTab: AppTab,
    isPerfHubOpen: Boolean,
    isPaceGuardOpen: Boolean,
    anomalyCount: Int,
    showRailLabels: Boolean,
    isCarXRayOpen: Boolean = false,
    onSelectTab: (AppTab) -> Unit,
    onOpenPerfHub: () -> Unit,
    onOpenPaceGuard: () -> Unit,
    onOpenCarXRay: () -> Unit = {},
) {
    NavigationRail(
        containerColor = CarbonSurface,
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        navItems.forEach { dest ->
            val selected = currentTab == dest.tab && !isPerfHubOpen && !isPaceGuardOpen && !isCarXRayOpen
            val alertCount = if (dest.tab == AppTab.DASHBOARD) anomalyCount else 0
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(dest.tab) },
                alwaysShowLabel = showRailLabels,
                icon = {
                    BadgedBox(
                        badge = {
                            if (alertCount > 0) {
                                Badge(containerColor = CrimsonRedline, contentColor = PureWhite) {
                                    Text("$alertCount")
                                }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                            contentDescription = stringResource(dest.labelRes),
                        )
                    }
                },
                label = if (showRailLabels) {
                    { Text(stringResource(dest.labelRes), maxLines = 1) }
                } else null,
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = PureWhite,
                    selectedTextColor = CrimsonRedline,
                    indicatorColor = CrimsonContainer,
                    unselectedIconColor = GunmetalMuted,
                    unselectedTextColor = GunmetalMuted,
                ),
                modifier = Modifier.testTag("rail_${dest.tab.route}"),
            )
        }
        NavigationRailItem(
            selected = isPerfHubOpen,
            onClick = onOpenPerfHub,
            alwaysShowLabel = showRailLabels,
            icon = {
                Icon(
                    imageVector = if (isPerfHubOpen) Icons.Filled.Dashboard else Icons.Outlined.Dashboard,
                    contentDescription = "1-Page Live Wall",
                )
            },
            label = if (showRailLabels) {
                { Text("1-Page", maxLines = 1) }
            } else null,
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = PureWhite,
                selectedTextColor = com.example.ui.theme.TelemetryEmerald,
                indicatorColor = com.example.ui.theme.TelemetryEmerald.copy(alpha = 0.28f),
                unselectedIconColor = GunmetalMuted,
                unselectedTextColor = GunmetalMuted,
            ),
            modifier = Modifier.testTag("rail_perf_wall"),
        )
        NavigationRailItem(
            selected = isPaceGuardOpen,
            onClick = onOpenPaceGuard,
            alwaysShowLabel = showRailLabels,
            icon = {
                Icon(
                    imageVector = if (isPaceGuardOpen) Icons.Filled.Shield else Icons.Outlined.Shield,
                    contentDescription = "Safe Pace Guard",
                )
            },
            label = if (showRailLabels) {
                { Text("Pace", maxLines = 1) }
            } else null,
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = PureWhite,
                selectedTextColor = com.example.ui.theme.OfficialCyan,
                indicatorColor = com.example.ui.theme.OfficialCyan.copy(alpha = 0.28f),
                unselectedIconColor = GunmetalMuted,
                unselectedTextColor = GunmetalMuted,
            ),
            modifier = Modifier.testTag("rail_pace_guard"),
        )
        NavigationRailItem(
            selected = isCarXRayOpen,
            onClick = onOpenCarXRay,
            alwaysShowLabel = showRailLabels,
            icon = {
                Icon(
                    imageVector = if (isCarXRayOpen) Icons.Filled.ViewInAr else Icons.Outlined.ViewInAr,
                    contentDescription = "3D Live Car X-Ray",
                )
            },
            label = if (showRailLabels) {
                { Text("3D Car", maxLines = 1) }
            } else null,
            colors = NavigationRailItemDefaults.colors(
                selectedIconColor = PureWhite,
                selectedTextColor = com.example.ui.theme.OfficialCyan,
                indicatorColor = com.example.ui.theme.OfficialCyan.copy(alpha = 0.28f),
                unselectedIconColor = GunmetalMuted,
                unselectedTextColor = GunmetalMuted,
            ),
            modifier = Modifier.testTag("rail_car_3d"),
        )
    }
}

@Composable
private fun OverlayBackHandler(
    vm: MainDiagnosticViewModel,
    isScreenLocked: Boolean,
    showTrackExportSheet: Boolean,
    onDismissTrackExportSheet: () -> Unit,
) {
    val isLiveCaptureOpen by vm.isLiveCaptureOpen.collectAsStateWithLifecycle()
    val isPerfHubOpen by vm.isPerfHubOpen.collectAsStateWithLifecycle()
    val isCameraOpen by vm.isCameraOpen.collectAsStateWithLifecycle()
    val isTpmsOpen by vm.isTpmsOpen.collectAsStateWithLifecycle()
    val isBatteryTesterOpen by vm.isBatteryTesterOpen.collectAsStateWithLifecycle()
    val isTollMonitorOpen by vm.isTollMonitorOpen.collectAsStateWithLifecycle()
    val isOilCheckOpen by vm.isOilCheckOpen.collectAsStateWithLifecycle()
    val isCustomPidEditorOpen by vm.isCustomPidEditorOpen.collectAsStateWithLifecycle()
    val isTerminalOpen by vm.isTerminalOpen.collectAsStateWithLifecycle()
    val isEcuScreenOpen by vm.isEcuScreenOpen.collectAsStateWithLifecycle()
    val isAlertsScreenOpen by vm.isAlertsScreenOpen.collectAsStateWithLifecycle()
    val isProSuiteOpen by vm.isProSuiteOpen.collectAsStateWithLifecycle()
    val isVehicle360Open by vm.isVehicle360Open.collectAsStateWithLifecycle()
    val isOneClickDiagOpen by vm.isOneClickDiagOpen.collectAsStateWithLifecycle()
    val isToolHubOpen by vm.isToolHubOpen.collectAsStateWithLifecycle()
    val isMotorsportDtcOpen by vm.isMotorsportDtcOpen.collectAsStateWithLifecycle()
    val isCaruspexOpen by vm.isCaruspexOpen.collectAsStateWithLifecycle()
    val isOpendbcOpen by vm.isOpendbcOpen.collectAsStateWithLifecycle()
    val isObdbOpen by vm.isObdbOpen.collectAsStateWithLifecycle()
    val isHondaSuiteOpen by vm.isHondaSuiteOpen.collectAsStateWithLifecycle()
    val isDpfScreenOpen by vm.isDpfScreenOpen.collectAsStateWithLifecycle()
    val isDtcDatabaseOpen by vm.isDtcDatabaseOpen.collectAsStateWithLifecycle()
    val isAllSensorsOpen by vm.isAllSensorsOpen.collectAsStateWithLifecycle()
    val isFullScanOpen by vm.isFullScanOpen.collectAsStateWithLifecycle()
    val isWiringScreenOpen by vm.isWiringScreenOpen.collectAsStateWithLifecycle()
    val isAcousticOpen by vm.isAcousticOpen.collectAsStateWithLifecycle()
    val isCarXRayOpen by vm.isCarXRayOpen.collectAsStateWithLifecycle()
    val isFogVisionOpen by vm.isFogVisionOpen.collectAsStateWithLifecycle()
    val isAndroidAutoOpen by vm.isAndroidAutoOpen.collectAsStateWithLifecycle()
    val isMechObdiumOpen by vm.isMechObdiumOpen.collectAsStateWithLifecycle()
    val isVpicGuidesOpen by vm.isVpicGuidesOpen.collectAsStateWithLifecycle()
    val isCharmOpen by vm.isCharmOpen.collectAsStateWithLifecycle()
    val isStackHubOpen by vm.isStackHubOpen.collectAsStateWithLifecycle()
    val isVaultOpen by vm.isVaultOpen.collectAsStateWithLifecycle()
    val isConnectorHubOpen by vm.isConnectorHubOpen.collectAsStateWithLifecycle()
    val isMasterReportOpen by vm.isMasterReportOpen.collectAsStateWithLifecycle()
    val isAllLibsHubOpen by vm.isAllLibsHubOpen.collectAsStateWithLifecycle()
    val isVitalSnapshotsOpen by vm.isVitalSnapshotsOpen.collectAsStateWithLifecycle()
    val isCrankAmpsOpen by vm.isCrankAmpsOpen.collectAsStateWithLifecycle()
    val isEgtScreenOpen by vm.isEgtScreenOpen.collectAsStateWithLifecycle()
    val isGForceOpen by vm.isGForceOpen.collectAsStateWithLifecycle()
    val isDynoOpen by vm.isDynoOpen.collectAsStateWithLifecycle()
    val isCockpitOpen by vm.isCockpitOpen.collectAsStateWithLifecycle()
    val isDragSuiteOpen by vm.isDragSuiteOpen.collectAsStateWithLifecycle()

    val hasAnyOverlay = isScreenLocked || showTrackExportSheet || isLiveCaptureOpen || isPerfHubOpen ||
        isCameraOpen || isTpmsOpen || isBatteryTesterOpen || isTollMonitorOpen || isOilCheckOpen ||
        isCustomPidEditorOpen || isTerminalOpen || isEcuScreenOpen || isAlertsScreenOpen || isProSuiteOpen ||
        isVehicle360Open || isOneClickDiagOpen || isToolHubOpen || isMotorsportDtcOpen || isCaruspexOpen ||
        isOpendbcOpen || isObdbOpen || isHondaSuiteOpen || isDpfScreenOpen || isDtcDatabaseOpen ||
        isAllSensorsOpen || isFullScanOpen || isWiringScreenOpen || isAcousticOpen || isCarXRayOpen || isFogVisionOpen || isAndroidAutoOpen || isMechObdiumOpen || isVpicGuidesOpen || isCharmOpen || isStackHubOpen || isVaultOpen || isConnectorHubOpen || isMasterReportOpen || isAllLibsHubOpen || isVitalSnapshotsOpen || isCrankAmpsOpen || isEgtScreenOpen ||
        isGForceOpen || isDynoOpen || isCockpitOpen || isDragSuiteOpen

    BackHandler(enabled = hasAnyOverlay) {
        when {
            isScreenLocked -> vm.showUiMessage("Touch locked — hold the bottom pill to unlock")
            isLiveCaptureOpen -> vm.closeLiveCaptureGuide()
            isCrankAmpsOpen -> vm.closeCrankAmpsScreen()
            isVitalSnapshotsOpen -> vm.closeVitalSnapshots()
            isAndroidAutoOpen -> vm.closeAndroidAuto()
            isMechObdiumOpen -> vm.closeMechObdium()
            isVpicGuidesOpen -> vm.closeVpicGuides()
            isCharmOpen -> vm.closeCharm()
            isStackHubOpen -> vm.closeStackHub()
            isVaultOpen -> vm.closeVault()
            isConnectorHubOpen -> vm.closeConnectorHub()
            isMasterReportOpen -> vm.closeMasterReport()
            isAllLibsHubOpen -> vm.closeAllLibsHub()
            isFogVisionOpen -> vm.closeFogVision()
            isCarXRayOpen -> vm.closeCarXRay()
            isPerfHubOpen -> vm.closePerfHub()
            showTrackExportSheet -> onDismissTrackExportSheet()
            isCameraOpen -> vm.closePartCamera()
            isTpmsOpen -> vm.closeTpmsScreen()
            isBatteryTesterOpen -> vm.closeBatteryTester()
            isTollMonitorOpen -> vm.closeTollMonitor()
            isOilCheckOpen -> vm.closeOilCheck()
            isCustomPidEditorOpen -> vm.closeCustomPidEditor()
            isTerminalOpen -> vm.closeTerminal()
            isEcuScreenOpen -> vm.closeEcuScreen()
            isAlertsScreenOpen -> vm.closeAlertsScreen()
            isProSuiteOpen -> vm.closeProSuite()
            isVehicle360Open -> vm.closeVehicle360()
            isOneClickDiagOpen -> vm.closeOneClickDiagnosis()
            isToolHubOpen -> vm.closeToolHub()
            isMotorsportDtcOpen -> vm.closeMotorsportDtcAnalyzer()
            isCaruspexOpen -> vm.closeCaruspex()
            isOpendbcOpen -> vm.closeOpendbc()
            isObdbOpen -> vm.closeObdbBrowser()
            isHondaSuiteOpen -> vm.closeHondaSuite()
            isDpfScreenOpen -> vm.closeDpfScreen()
            isDtcDatabaseOpen -> vm.closeDtcDatabase()
            isAllSensorsOpen -> vm.closeAllSensorsScreen()
            isFullScanOpen -> vm.closeFullScanScreen()
            isWiringScreenOpen -> vm.closeWiringScreen()
            isAcousticOpen -> vm.closeAcousticScreen()
            isEgtScreenOpen -> vm.closeEgtScreen()
            isGForceOpen -> vm.closeGForceScreen()
            isDynoOpen -> vm.closeDynoScreen()
            isCockpitOpen -> vm.closeCockpitScreen()
            isDragSuiteOpen -> vm.closeDragSuite()
        }
    }
}

@Composable
private fun FloatingFullScreenPillHost(
    vm: MainDiagnosticViewModel,
    isScreenLocked: Boolean,
    modifier: Modifier = Modifier,
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val isPerfHubOpen by vm.isPerfHubOpen.collectAsStateWithLifecycle()
    val isTollMonitorOpen by vm.isTollMonitorOpen.collectAsStateWithLifecycle()
    val isFogVisionOpen by vm.isFogVisionOpen.collectAsStateWithLifecycle()
    val isAndroidAutoOpen by vm.isAndroidAutoOpen.collectAsStateWithLifecycle()
    val isMechObdiumOpen by vm.isMechObdiumOpen.collectAsStateWithLifecycle()
    val isVpicGuidesOpen by vm.isVpicGuidesOpen.collectAsStateWithLifecycle()
    val isCharmOpen by vm.isCharmOpen.collectAsStateWithLifecycle()
    val isStackHubOpen by vm.isStackHubOpen.collectAsStateWithLifecycle()
    val isVaultOpen by vm.isVaultOpen.collectAsStateWithLifecycle()
    val isConnectorHubOpen by vm.isConnectorHubOpen.collectAsStateWithLifecycle()
    val isMasterReportOpen by vm.isMasterReportOpen.collectAsStateWithLifecycle()
    val isAllLibsHubOpen by vm.isAllLibsHubOpen.collectAsStateWithLifecycle()
    val isCarXRayOpen by vm.isCarXRayOpen.collectAsStateWithLifecycle()
    val isVitalSnapshotsOpen by vm.isVitalSnapshotsOpen.collectAsStateWithLifecycle()
    val isCrankAmpsOpen by vm.isCrankAmpsOpen.collectAsStateWithLifecycle()
    // Full-screen dedicated overlays provide their own headers/close controls
    if (!settings.immersiveFullScreen || isScreenLocked || isPerfHubOpen || isTollMonitorOpen ||
        isFogVisionOpen || isAndroidAutoOpen || isMechObdiumOpen || isVpicGuidesOpen || isCharmOpen || isStackHubOpen || isVaultOpen || isConnectorHubOpen || isMasterReportOpen || isAllLibsHubOpen || isCarXRayOpen || isVitalSnapshotsOpen || isCrankAmpsOpen
    ) return
    com.example.openobd.ui.components.FloatingFullScreenExitPill(
        onLockTouch = vm::lockScreen,
        onExitFullScreen = { vm.setImmersiveFullScreen(false) },
        modifier = modifier,
    )
}

@Composable
private fun TollMonitorHost(vm: MainDiagnosticViewModel) {
    val isTollMonitorOpen by vm.isTollMonitorOpen.collectAsStateWithLifecycle()
    if (!isTollMonitorOpen) return
    val settings by vm.settings.collectAsStateWithLifecycle()
    val tollMetrics by vm.tollMetrics.collectAsStateWithLifecycle()
    val gpsStatus by vm.gpsStatus.collectAsStateWithLifecycle()
    val tollNotice by vm.tollNotice.collectAsStateWithLifecycle()
    val paceAdvisorState by vm.paceAdvisorState.collectAsStateWithLifecycle()
    com.example.openobd.ui.toll.TollTimeCheckScreen(
        session = settings.tollSessionState,
        customCorridors = settings.customTollCorridors,
        metrics = tollMetrics,
        gpsStatus = gpsStatus,
        noticeMessage = tollNotice,
        onDismissNotice = vm::dismissTollNotice,
        onDismissTripSummary = vm::dismissTollTripSummary,
        onPermissionUpdated = vm::onTollLocationPermissionUpdated,
        onStartAtGateA = vm::startTollSessionAtGateA,
        onStopTrip = { vm.stopTollSession(completedByArrival = false) },
        onSelectCorridor = vm::selectTollCorridor,
        onReverseCorridor = vm::reverseActiveTollCorridor,
        onSaveCustomCorridor = vm::saveCustomTollCorridor,
        onDeleteCustomCorridor = vm::deleteCustomTollCorridor,
        onUpdateSafetyBuffer = vm::updateTollSafetyBuffer,
        onSetAutoCrossGateA = vm::setTollAutoCrossGateA,
        onUpdateCorridorOverrides = vm::updateTollCorridorOverrides,
        onResolveGateLabel = vm::resolveTollGateLabel,
        onClose = vm::closeTollMonitor,
        roadAdvisorState = paceAdvisorState,
        onRoadAction = vm::onPaceGuardAction,
        isFullScreen = settings.immersiveFullScreen,
        isAlwaysOn = settings.keepScreenAwake,
        onToggleFullScreen = vm::toggleImmersiveFullScreen,
        onToggleAlwaysOn = vm::toggleKeepScreenAwake,
        onLockScreen = vm::lockScreen,
        onOpenFogVision = vm::openFogVision,
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun PerfHubHost(vm: MainDiagnosticViewModel) {
    val isPerfHubOpen by vm.isPerfHubOpen.collectAsStateWithLifecycle()
    if (!isPerfHubOpen) return
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val livePowerSamples by vm.livePowerSamples.collectAsStateWithLifecycle()
    val livePowerPeak by vm.livePowerPeak.collectAsStateWithLifecycle()
    val gForceUiState by vm.gForceUiState.collectAsStateWithLifecycle()
    val egtUiState by vm.egtUiState.collectAsStateWithLifecycle()
    val acousticUiState by vm.acousticUiState.collectAsStateWithLifecycle()
    val dragState by vm.dragState.collectAsStateWithLifecycle()
    val fuelEconomy by vm.fuelEconomy.collectAsStateWithLifecycle()
    val tpmsUiState by vm.tpmsUiState.collectAsStateWithLifecycle()
    val savedBatteryTests by vm.savedBatteryTests.collectAsStateWithLifecycle()
    val dpfSnapshot by vm.dpfSnapshot.collectAsStateWithLifecycle()
    val dtcs by vm.dtcs.collectAsStateWithLifecycle()
    val paceAdvisorState by vm.paceAdvisorState.collectAsStateWithLifecycle()
    com.example.openobd.ui.performance.PerformanceOneScreenHub(
        connection = connection,
        snapshot = snapshot,
        unitSystem = settings.unitSystem,
        livePowerSamples = livePowerSamples,
        livePowerPeak = livePowerPeak,
        gForceUiState = gForceUiState,
        egtUiState = egtUiState,
        acousticUiState = acousticUiState,
        dragState = dragState,
        fuelEconomy = fuelEconomy,
        tpmsUiState = tpmsUiState,
        batterySohPct = savedBatteryTests.firstOrNull()?.sohPct,
        dpfSnapshot = dpfSnapshot,
        dtcCount = dtcs.size,
        maxRpm = settings.dashboardLayout.maxRpm,
        redlineRpm = settings.dashboardLayout.redlineRpm,
        isFullScreen = settings.immersiveFullScreen,
        isAlwaysOn = settings.keepScreenAwake,
        safePaceLimitKmh = paceAdvisorState.liveRoadAhead.speedLimitKmh,
        onResetPeaks = vm::resetPerfHubPeaks,
        onToggleMic = vm::togglePerfHubMic,
        onOpenPaceGuard = { vm.closePerfHub(); vm.openTollMonitor() },
        onToggleAlwaysOn = vm::toggleKeepScreenAwake,
        onToggleFullScreen = vm::toggleImmersiveFullScreen,
        onLockScreen = vm::lockScreen,
        onOpenDyno = { vm.closePerfHub(); vm.openDynoScreen() },
        onOpenGForce = { vm.closePerfHub(); vm.openGForceScreen() },
        onOpenEgt = { vm.closePerfHub(); vm.openEgtScreen() },
        onOpenAcoustics = { vm.closePerfHub(); vm.openAcousticScreen() },
        onOpenDrag = { vm.closePerfHub(); vm.openDragSuite() },
        onOpenTpms = { vm.closePerfHub(); vm.openTpmsScreen() },
        onOpenBattery = { vm.closePerfHub(); vm.openBatteryTester() },
        onOpenDpf = { vm.closePerfHub(); vm.openDpfScreen() },
        onOpenRaceEngineer = { vm.closePerfHub(); vm.openMotorsportDtcAnalyzer() },
        onClose = vm::closePerfHub,
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun LiveCaptureGuideHost(vm: MainDiagnosticViewModel) {
    val isLiveCaptureOpen by vm.isLiveCaptureOpen.collectAsStateWithLifecycle()
    if (!isLiveCaptureOpen) return
    val context = LocalContext.current
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val liveCaptureTargetDevice by vm.liveCaptureTargetDevice.collectAsStateWithLifecycle()
    val liveCaptureReport by vm.liveCaptureReport.collectAsStateWithLifecycle()
    val bleDiagnostics by vm.bleDiagnostics.collectAsStateWithLifecycle()

    com.example.openobd.ui.transport.LiveCaptureAndGuideScreen(
        activeDevice = connection.activeDevice,
        targetDevice = liveCaptureTargetDevice,
        isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
        isSimulator = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR,
        bleDiagnostics = bleDiagnostics,
        report = liveCaptureReport,
        onRunLiveCapture = vm::runLiveProtocolCapture,
        onStopLiveCapture = vm::stopLiveProtocolCapture,
        onCopyText = { label, text ->
            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
            vm.showUiMessage("$label copied to clipboard")
        },
        onShareReport = { rep ->
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "OpenOBD AI Live Capture — ${rep.adapterName}")
                putExtra(Intent.EXTRA_TEXT, rep.buildShareReportText())
            }
            runCatching { context.startActivity(Intent.createChooser(intent, "Share Live Capture Report")) }
        },
        onOpenProNetworks = {
            vm.closeLiveCaptureGuide()
            vm.openProSuite()
        },
        onGoToScanner = {
            vm.closeLiveCaptureGuide()
            vm.selectTab(AppTab.SCANNER)
        },
        onClose = vm::closeLiveCaptureGuide,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun Car3dXRayOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isCarXRayOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val vehicleProfile by vm.vehicleProfile.collectAsStateWithLifecycle()
    val detectedVehicle by vm.detectedVehicle.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
    val dtcs by vm.dtcs.collectAsStateWithLifecycle()
    val fullScanReport by vm.fullScanReport.collectAsStateWithLifecycle()
    val allSensorsReport by vm.allSensorsReport.collectAsStateWithLifecycle()
    val dpfSnapshot by vm.dpfSnapshot.collectAsStateWithLifecycle()
    val egtUiState by vm.egtUiState.collectAsStateWithLifecycle()
    val tpmsUiState by vm.tpmsUiState.collectAsStateWithLifecycle()
    val batteryUiState by vm.batteryUiState.collectAsStateWithLifecycle()
    val fuelEconomy by vm.fuelEconomy.collectAsStateWithLifecycle()
    val gForceUiState by vm.gForceUiState.collectAsStateWithLifecycle()
    val livePowerPeak by vm.livePowerPeak.collectAsStateWithLifecycle()
    val acousticUiState by vm.acousticUiState.collectAsStateWithLifecycle()
    val alwaysOnNoise by vm.alwaysOnNoiseMapping.collectAsStateWithLifecycle()
    val noiseEventLog by vm.noiseEventLog.collectAsStateWithLifecycle()
    val selectedPartId by vm.selectedCar3dPartId.collectAsStateWithLifecycle()
    val lockState by vm.lockState.collectAsStateWithLifecycle()
    val accessoryLoads by vm.accessoryLoadState.collectAsStateWithLifecycle()
    val caruspexEngineText by vm.car3dCaruspexEngineText.collectAsStateWithLifecycle()
    val userDisplacementOverride by vm.userDisplacementOverride.collectAsStateWithLifecycle()
    val oneClickReport by vm.oneClickReport.collectAsStateWithLifecycle()
    val wiringUiState by vm.wiringUiState.collectAsStateWithLifecycle()
    val obdbLiveReadResult by vm.obdbLiveReadResult.collectAsStateWithLifecycle()
    val liveElectricalSnapshot by vm.liveElectricalSnapshot.collectAsStateWithLifecycle()

    val isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED
    val isSimulated = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR
    val isRealConnected = isConnected && !isSimulated
    val title = if (isConnected) {
        detectedVehicle.displayTitle.takeUnless { it == "Undetected Vehicle" }
            ?: vehicleProfile.displayTitle().takeIf { it.isNotBlank() && it != "Vehicle not set" }
            ?: connection.activeDevice?.name.orEmpty()
    } else {
        "No Vehicle Connected"
    }

    val effectiveMake = detectedVehicle.make.ifBlank { vehicleProfile.make }
    val matchedDbcName = detectedVehicle.matchedDbcName.orEmpty()
    val isHondaOrAcura = effectiveMake.contains("honda", ignoreCase = true) ||
        effectiveMake.contains("acura", ignoreCase = true) ||
        title.contains("honda", ignoreCase = true)

    var caruspexEcus by remember { mutableStateOf<List<com.example.openobd.domain.caruspex.CaruspexEcuAddress>>(emptyList()) }
    var hondaSystems by remember { mutableStateOf<List<com.example.openobd.domain.honda.HondaSystem>>(emptyList()) }
    var opendbcMessageNames by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(effectiveMake, isHondaOrAcura, matchedDbcName) {
        caruspexEcus = if (effectiveMake.length >= 2) {
            runCatching { vm.caruspexRepository.loadEcusForBrand(effectiveMake) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        hondaSystems = if (isHondaOrAcura) {
            runCatching { vm.hondaDatabaseStore.systems(query = "") }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        opendbcMessageNames = if (matchedDbcName.isNotBlank()) {
            runCatching {
                vm.opendbcRepository.loadDbc(matchedDbcName)?.messagesByAddress?.values
                    ?.map { "${it.addressHex} ${it.name}" }.orEmpty()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }

    val oilCatalogSpec = remember(detectedVehicle.make, detectedVehicle.model, detectedVehicle.engineHint, detectedVehicle.fuelType, detectedVehicle.year, vehicleProfile) {
        val mk = detectedVehicle.make.ifBlank { vehicleProfile.make }
        val md = detectedVehicle.model.ifBlank { vehicleProfile.model }
        val eng = vehicleProfile.engine.ifBlank { detectedVehicle.engineHint }
        val oilFuel = when (detectedVehicle.fuelType) {
            com.example.openobd.domain.obd.DetectedFuelType.DIESEL -> com.example.openobd.domain.oil.OilFuelType.DIESEL
            com.example.openobd.domain.obd.DetectedFuelType.TURBO_PETROL -> com.example.openobd.domain.oil.OilFuelType.TURBO_PETROL
            com.example.openobd.domain.obd.DetectedFuelType.HYBRID_PETROL,
            com.example.openobd.domain.obd.DetectedFuelType.HYBRID_DIESEL,
            com.example.openobd.domain.obd.DetectedFuelType.PHEV,
            -> com.example.openobd.domain.oil.OilFuelType.HYBRID
            com.example.openobd.domain.obd.DetectedFuelType.CNG,
            com.example.openobd.domain.obd.DetectedFuelType.LPG,
            -> com.example.openobd.domain.oil.OilFuelType.CNG
            com.example.openobd.domain.obd.DetectedFuelType.PETROL -> com.example.openobd.domain.oil.OilFuelType.PETROL
            else -> null
        }
        val yr = detectedVehicle.year.ifBlank { vehicleProfile.year }
        com.example.openobd.domain.oil.CarOilCapacityCatalog.findMatchForVehicle(mk, md, eng, oilFuel, year = yr)
    }
    val oilCatalogEngine = oilCatalogSpec?.engine.orEmpty()
    val oilCatalogLabel = oilCatalogSpec?.let { "${it.displayTitle} · ${it.viscosity} · ${it.formatQuantityWithFilter()}" }.orEmpty()

    val engineSpec = remember(
        settings.dynoConfig.engineDisplacementL,
        detectedVehicle,
        vehicleProfile,
        caruspexEngineText,
        oilCatalogEngine,
        ecuInfo,
        userDisplacementOverride,
    ) {
        com.example.openobd.domain.car3d.EngineInternalsCalculator.resolveSpec(
            displacementLitersHint = settings.dynoConfig.engineDisplacementL.takeIf { it in 0.6..8.0 },
            detectedVehicle = detectedVehicle,
            vehicleProfile = vehicleProfile,
            caruspexEngineText = caruspexEngineText,
            oilCatalogEngine = oilCatalogEngine,
            ecuInfo = ecuInfo,
            supportedPids = ecuInfo?.supportedMode01Pids.orEmpty(),
            isUserDisplacementOverride = userDisplacementOverride,
        )
    }

    val scene = remember(
        isConnected, isSimulated, title, settings.unitSystem,
        snapshot, ecuInfo, dtcs, fullScanReport, allSensorsReport,
        dpfSnapshot, egtUiState, tpmsUiState, batteryUiState, fuelEconomy,
        gForceUiState, livePowerPeak, detectedVehicle, acousticUiState, noiseEventLog,
        lockState, accessoryLoads, engineSpec,
        caruspexEcus, hondaSystems, obdbLiveReadResult, opendbcMessageNames, matchedDbcName,
    ) {
        com.example.openobd.domain.car3d.Car3dTelemetryAssembler.assembleScene(
            isConnected = isConnected,
            isSimulated = isSimulated,
            vehicleTitle = title,
            unitSystem = settings.unitSystem,
            snapshot = snapshot,
            ecuInfo = ecuInfo,
            dtcs = dtcs,
            fullScanReport = fullScanReport,
            allSensorsReport = allSensorsReport,
            dpfSnapshot = dpfSnapshot,
            egtUiState = egtUiState,
            tpmsUiState = tpmsUiState,
            batteryUiState = batteryUiState,
            fuelEconomy = fuelEconomy,
            gForceUiState = gForceUiState,
            livePowerPeak = livePowerPeak,
            detectedVehicle = detectedVehicle,
            acousticUiState = acousticUiState,
            noiseEventLog = noiseEventLog,
            lockState = lockState,
            accessoryLoads = accessoryLoads,
            engineSpec = engineSpec,
            caruspexEcus = caruspexEcus,
            hondaSystems = hondaSystems,
            obdbLiveReadings = obdbLiveReadResult?.readings.orEmpty(),
            opendbcMessageNames = opendbcMessageNames,
            matchedDbcName = matchedDbcName,
        )
    }

    val adapterLinkLabel = if (isConnected) {
        when (connection.activeDevice?.transportType) {
            com.example.openobd.domain.transport.TransportType.SIMULATOR -> "SIMULATOR"
            com.example.openobd.domain.transport.TransportType.BLE -> "BLE"
            com.example.openobd.domain.transport.TransportType.SPP -> "BT SPP"
            com.example.openobd.domain.transport.TransportType.USB -> "USB OTG"
            com.example.openobd.domain.transport.TransportType.WIFI -> "Wi-Fi TCP"
            null -> "OBD"
        }
    } else "DISCONNECTED"

    val protocolLabel = ecuInfo?.protocolName
        ?: connection.initReport?.protocolDescription
        ?: if (isConnected) "AUTO" else "NO LINK"

    val electricalTopology = remember(scene, fullScanReport, adapterLinkLabel, protocolLabel, liveElectricalSnapshot) {
        com.example.openobd.domain.car3d.ElectricalCableTopologyBuilder.build(
            scene = scene,
            fullScanReport = fullScanReport,
            adapterLinkLabel = adapterLinkLabel,
            protocolLabel = protocolLabel,
            liveElectricalSnapshot = liveElectricalSnapshot,
        )
    }

    val workflowSteps = remember(scene, ecuInfo, fullScanReport, detectedVehicle, oilCatalogSpec, oneClickReport) {
        com.example.openobd.domain.car3d.Car3dHubGuideEngine.buildWorkflowGuide(
            scene = scene,
            ecuInfo = ecuInfo,
            fullScanReport = fullScanReport,
            detectedVehicle = detectedVehicle,
            oilCatalogMatched = oilCatalogSpec != null,
            oneClickDone = oneClickReport != null && oneClickReport?.isRunning != true,
        )
    }

    val internalLibs = remember(scene, ecuInfo, detectedVehicle, fullScanReport, oilCatalogLabel, wiringUiState, oneClickReport, caruspexEngineText) {
        val oneClickSum = oneClickReport?.takeIf { !it.isRunning }?.let { rep ->
            "${rep.passCount}/${rep.stages.size} checks passed"
        }
        com.example.openobd.domain.car3d.Car3dHubGuideEngine.buildLibraryCards(
            scene = scene,
            ecuInfo = ecuInfo,
            detectedVehicle = detectedVehicle,
            fullScanReport = fullScanReport,
            oilCatalogSpecLabel = oilCatalogLabel,
            wiringMatched = wiringUiState.savedDiagrams.isNotEmpty() || wiringUiState.searchResults.isNotEmpty(),
            oneClickSummary = oneClickSum,
            caruspexEngineText = caruspexEngineText,
        )
    }

    com.example.openobd.ui.car3d.Car3dXRayScreen(
        scene = scene,
        engineSpec = engineSpec,
        electricalTopology = electricalTopology,
        snapshot = snapshot,
        egtUiState = egtUiState,
        detectedVehicle = detectedVehicle,
        dtcs = dtcs,
        selectedPartId = selectedPartId,
        acousticUiState = acousticUiState,
        alwaysOnNoise = alwaysOnNoise,
        isRealVehicleConnected = isRealConnected,
        lockState = lockState,
        workflowSteps = workflowSteps,
        internalLibs = internalLibs,
        onSelectPart = vm::selectCar3dPart,
        onOpenTarget = { target ->
            vm.closeCarXRay()
            when (target) {
                com.example.openobd.domain.car3d.Car3dDetailTarget.DTC_ANALYZER -> vm.openMotorsportDtcAnalyzer()
                com.example.openobd.domain.car3d.Car3dDetailTarget.FULL_SCAN -> vm.openFullScanScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.BATTERY -> vm.openBatteryTester()
                com.example.openobd.domain.car3d.Car3dDetailTarget.TPMS -> vm.openTpmsScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.DPF -> vm.openDpfScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.EGT -> vm.openEgtScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.ACOUSTICS -> vm.openAcousticScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.OIL_CHECK -> vm.openOilCheck()
                com.example.openobd.domain.car3d.Car3dDetailTarget.ECU_CONTROLS -> vm.openEcuScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.VEHICLE_360 -> vm.openVehicle360()
                com.example.openobd.domain.car3d.Car3dDetailTarget.G_FORCE -> vm.openGForceScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.DYNO -> vm.openDynoScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.ONE_CLICK -> vm.openOneClickDiagnosis()
                com.example.openobd.domain.car3d.Car3dDetailTarget.HONDA_HDS -> vm.openHondaSuite()
                com.example.openobd.domain.car3d.Car3dDetailTarget.OBDB_BROWSER -> vm.openObdbBrowser()
                com.example.openobd.domain.car3d.Car3dDetailTarget.OPENDBC -> vm.openOpendbc(dbcName = detectedVehicle.matchedDbcName.orEmpty(), makeFilter = detectedVehicle.make)
                com.example.openobd.domain.car3d.Car3dDetailTarget.CARUSPEX -> vm.openCaruspex(brand = detectedVehicle.make, query = detectedVehicle.model)
                com.example.openobd.domain.car3d.Car3dDetailTarget.WIRING -> vm.openWiringScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.ALL_SENSORS -> vm.openAllSensorsScreen()
                com.example.openobd.domain.car3d.Car3dDetailTarget.TERMINAL -> vm.openTerminal()
                com.example.openobd.domain.car3d.Car3dDetailTarget.PERF_WALL -> vm.openPerfHub()
                com.example.openobd.domain.car3d.Car3dDetailTarget.PART_CAMERA -> vm.openPartCamera()
                com.example.openobd.domain.car3d.Car3dDetailTarget.PACE_GUARD -> vm.openTollMonitor()
                com.example.openobd.domain.car3d.Car3dDetailTarget.FOG_VISION -> vm.openFogVision()
                com.example.openobd.domain.car3d.Car3dDetailTarget.ANDROID_AUTO -> vm.openAndroidAuto()
                com.example.openobd.domain.car3d.Car3dDetailTarget.MECH_OBDIUM -> vm.openMechObdium()
                com.example.openobd.domain.car3d.Car3dDetailTarget.VPIC_REPAIR -> vm.openVpicGuides()
                com.example.openobd.domain.car3d.Car3dDetailTarget.CONNECTOR_REPORT -> vm.openConnectorHub()
                com.example.openobd.domain.car3d.Car3dDetailTarget.MASTER_REPORT -> vm.openMasterReport()
                com.example.openobd.domain.car3d.Car3dDetailTarget.ALL_LIBS_HUB -> vm.openAllLibsHub()
            }
        },
        onAskAiAboutPart = { part ->
            vm.closeCarXRay()
            vm.askAiFromWorkbench(
                "3D Car X-Ray inspect: ${part.title} (${part.group.label}, health=${part.health.label}, " +
                    "power=${part.powerDrawWatts?.toInt() ?: 0}W, noise=${part.noiseDb?.toInt() ?: 0}dB, " +
                    "DTCs=${part.relatedDtcs.joinToString().ifBlank { "none" }}). " +
                    "Explain what these live readings mean and what to check next.",
                part.title,
            )
        },
        onToggleAlwaysOnNoise = { enable -> vm.toggleAlwaysOnNoiseMapping(enable) },
        onMicPermissionGranted = vm::onAcousticPermissionGranted,
        onToggleSimNoise = vm::toggleAcousticSimulation,
        onClearNoiseLog = vm::clearNoiseEventLog,
        onToggleHeadlights = vm::toggleCar3dHeadlights,
        onToggleInteriorLights = vm::toggleCar3dInteriorLights,
        onToggleAc = vm::toggleCar3dAc,
        onCycleAcFan = vm::cycleCar3dAcFan,
        onToggleMultimedia = vm::toggleCar3dMultimedia,
        onToggleRearDefog = vm::toggleCar3dRearDefog,
        onStartDemo = { vm.startSimulator() },
        linkHealth = connection.linkHealth,
        connectionState = connection.state,
        activeDevice = connection.activeDevice,
        initLog = connection.initLog,
        onRetryConnection = vm::retryActiveOrLastDevice,
        onSwitchBtTransport = vm::switchBtTransportAndConnect,
        onCancelConnection = vm::disconnect,
        onOpenScanner = {
            vm.closeCarXRay()
            vm.selectTab(AppTab.SCANNER)
        },
        onSyncAllLibs = {
            if (isConnected) vm.scanDeepEcuInfo(autoSyncProfile = true)
            vm.refreshVehicleAutoDetection(silent = false)
            vm.refreshVehicle360Dossier()
        },
        onClose = vm::closeCarXRay,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun FogVisionOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isFogVisionOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val settings by vm.settings.collectAsStateWithLifecycle()
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val paceAdvisorState by vm.paceAdvisorState.collectAsStateWithLifecycle()
    val gpsStatus by vm.gpsStatus.collectAsStateWithLifecycle()
    val speedKmh = snapshot?.speedKmh ?: gpsStatus.latestFix?.speedKmh
    com.example.openobd.ui.fogvision.FogVisionScreen(
        config = settings.fogVisionConfig,
        liveSpeedKmh = speedKmh,
        safePaceLimitKmh = paceAdvisorState.liveRoadAhead.speedLimitKmh?.toInt(),
        liveRpm = snapshot?.rpm,
        isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
        isFullScreen = settings.immersiveFullScreen,
        onSelectPreset = vm::selectFogVisionPreset,
        onUpdateParam = vm::updateFogVisionParam,
        onUpdateSplit = vm::updateFogVisionSplit,
        onToggleObdHud = vm::toggleFogVisionObdHud,
        onResetParams = vm::resetFogVisionParams,
        onUpdateMount = vm::updateFogVisionMount,
        onSelectCameraId = vm::selectFogVisionCameraId,
        onSaveWifiCamera = vm::saveFogVisionWifiCamera,
        onDeleteWifiCamera = vm::deleteFogVisionWifiCamera,
        onSelectWifiCamera = vm::selectFogVisionWifiCamera,
        onToggleFullScreen = vm::toggleImmersiveFullScreen,
        onClose = vm::closeFogVision,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun AndroidAutoOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isAndroidAutoOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val settings by vm.settings.collectAsStateWithLifecycle()
    val aaState by vm.androidAutoState.collectAsStateWithLifecycle()
    val snapshot by vm.snapshot.collectAsStateWithLifecycle()
    val gpsStatus by vm.gpsStatus.collectAsStateWithLifecycle()
    val connection by vm.connectionState.collectAsStateWithLifecycle()

    LaunchedEffect(snapshot, gpsStatus.latestFix, connection.state) {
        vm.syncAndroidAutoSensors()
    }

    com.example.openobd.ui.androidauto.AndroidAutoHeadUnitScreen(
        state = aaState,
        config = settings.androidAutoConfig,
        onUpdateConfig = vm::updateAndroidAutoConfig,
        onStartUsbAoap = vm.androidAutoController::startUsbAoap,
        onRefreshUsb = { vm.androidAutoController.refreshUsbPhones() },
        onConnectWirelessClient = vm.androidAutoController::connectWirelessClient,
        onToggleWirelessServer = { vm.androidAutoController.toggleWirelessServer() },
        onToggleBtRfcomm = vm.androidAutoController::toggleBtRfcommServer,
        onRunLoopbackTest = vm.androidAutoController::runLoopbackSelfTest,
        onDisconnect = vm.androidAutoController::disconnect,
        onAttachSurface = vm.androidAutoController::attachVideoSurface,
        onDetachSurface = vm.androidAutoController::detachVideoSurface,
        onSurfaceTouch = vm.androidAutoController::sendSurfaceTouch,
        onSendKey = vm.androidAutoController::sendKey,
        onToggleDayNight = vm.androidAutoController::toggleDayNightOverride,
        onToggleReverseCam = vm.androidAutoController::toggleReverseCam,
        onImportCert = { uri, pwd ->
            vm.androidAutoController.importCustomCert(uri, pwd) { res ->
                res.fold(
                    onSuccess = { vm.showUiMessage("Imported AA cert: $it") },
                    onFailure = { vm.showUiMessage("Cert import failed: ${it.message}") },
                )
            }
        },
        onClearCert = vm.androidAutoController::clearCustomCert,
        onClearFrameLog = vm.androidAutoController::clearFrameLog,
        onOpenFogVision = { vm.closeAndroidAuto(); vm.openFogVision() },
        onOpenPaceGuard = { vm.closeAndroidAuto(); vm.openTollMonitor() },
        onOpenCarXRay = { vm.closeAndroidAuto(); vm.openCarXRay() },
        onOpenBattery = { vm.closeAndroidAuto(); vm.openBatteryTester() },
        onOpenTpms = { vm.closeAndroidAuto(); vm.openTpmsScreen() },
        onClose = vm::closeAndroidAuto,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun MechObdiumOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isMechObdiumOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val stats by vm.mechObdiumStats.collectAsStateWithLifecycle()
    val initialQuery by vm.mechObdiumInitialQuery.collectAsStateWithLifecycle()
    com.example.openobd.ui.mechobdium.OpenMechanicObdiumScreen(
        stats = stats,
        searchDtcs = { q, f -> vm.mechObdiumRepository.searchDtcs(q, f) },
        searchModelPids = { q -> vm.mechObdiumRepository.searchModelPids(q) },
        evaluatePidHex = { eq, hex -> vm.mechObdiumRepository.evaluateModelPidHex(eq, hex) },
        searchPidInfos = { q -> vm.mechObdiumRepository.searchPidInfos(q) },
        searchReplay = { q, pfx -> vm.mechObdiumRepository.searchReplayEntries(q, pfx) },
        onImportAllModelPids = vm::importAllObdiumModelPids,
        onImportSingleModelPid = vm::importObdiumModelPid,
        onAnalyzeDtc = { code ->
            vm.closeMechObdium()
            vm.openMotorsportDtcAnalyzer(code)
        },
        onShowMessage = vm::showUiMessage,
        onClose = vm::closeMechObdium,
        initialQuery = initialQuery,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun VpicGuidesOverlayHost(vm: MainDiagnosticViewModel, openExternalUrl: (String) -> Unit) {
    val isOpen by vm.isVpicGuidesOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.vpicGuidesUiState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.vehicleProfile.collectAsStateWithLifecycle()
    val ecuInfo by vm.ecuInfo.collectAsStateWithLifecycle()
    val defaultVin = profile.vin.ifBlank { ecuInfo?.vinInfo?.vin.orEmpty() }
    val defaultLabel = listOf(profile.year, profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ")
    val dtcs by vm.dtcs.collectAsStateWithLifecycle()
    val manualPdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.importManualUri(uri)
    }
    com.example.openobd.ui.vpic.VpicAndRepairGuidesScreen(
        uiState = uiState,
        defaultVin = defaultVin,
        defaultVehicleLabel = defaultLabel,
        defaultMake = profile.make,
        defaultYear = profile.year,
        apiKey = settings.repairGuideApiKey,
        baseUrl = settings.repairGuideBaseUrl,
        onDecodeVin = vm::decodeVpicVin,
        onDecodeWmi = vm::decodeVpicWmi,
        onGetModels = vm::fetchVpicModels,
        onApplyToProfile = vm::applyVpicToVehicleProfile,
        onImportOfflineDb = vm::importVpicOfflineDb,
        onRemoveOfflineDb = vm::removeVpicOfflineDb,
        onClearVpicCache = vm::clearVpicCache,
        onSearchGuides = vm::searchRepairGuides,
        onOpenGuide = vm::openRepairGuideDetail,
        onCloseGuide = vm::closeRepairGuideDetail,
        onClearGuidesCache = vm::clearRepairGuidesCache,
        onSaveApiConfig = vm::saveRepairGuideApiConfig,
        onOpenUrl = openExternalUrl,
        onClose = vm::closeVpicGuides,
        onImportManualPdf = { manualPdfPicker.launch(arrayOf("application/pdf", "text/plain", "*/*")) },
        topDtcCode = dtcs.firstOrNull()?.code.orEmpty(),
        onOpenCharm = vm::openCharm,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun OperationCharmOverlayHost(vm: MainDiagnosticViewModel, openExternalUrl: (String) -> Unit) {
    val isOpen by vm.isCharmOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.charmUiState.collectAsStateWithLifecycle()
    val profile by vm.vehicleProfile.collectAsStateWithLifecycle()
    val detected by vm.detectedVehicle.collectAsStateWithLifecycle()
    val dtcs by vm.dtcs.collectAsStateWithLifecycle()
    val label = detected.displayTitle.takeUnless { it == "Undetected Vehicle" }?.ifBlank { null }
        ?: listOf(profile.year, profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ")
    com.example.openobd.ui.charm.OperationCharmScreen(
        uiState = uiState,
        vehicleLabel = label,
        topDtcCode = dtcs.firstOrNull()?.code.orEmpty(),
        onAutoFetch = vm::autoFetchCharm,
        onSelectMake = vm::selectCharmMake,
        onSelectYear = vm::selectCharmYear,
        onSelectTrim = vm::selectCharmTrim,
        onOpenDocument = vm::openCharmDocument,
        onCloseDocument = vm::closeCharmDocument,
        onSaveDocToManuals = vm::saveCharmDocOffline,
        onClearCache = vm::clearCharmCache,
        onOpenExternalUrl = openExternalUrl,
        onShowMessage = vm::showUiMessage,
        onClose = vm::closeCharm,
        onOpenVault = vm::openVault,
        onOpenImageInVault = vm::openLocalImageInVault,
        onLoadMoreDiagrams = vm::loadMoreCharmDiagrams,
        onSelectArchiveSource = vm::selectCharmArchiveSource,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun FederatedStackOverlayHost(vm: MainDiagnosticViewModel, openExternalUrl: (String) -> Unit) {
    val isOpen by vm.isStackHubOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.stackUiState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    com.example.openobd.ui.stack.FederatedStackScreen(
        uiState = uiState,
        nexarTokenConfigured = settings.nexarAccessToken.isNotBlank(),
        digikeyConfigured = settings.digikeyClientId.isNotBlank() && settings.digikeyAccessToken.isNotBlank(),
        savedNexarToken = settings.nexarAccessToken,
        savedDigikeyClientId = settings.digikeyClientId,
        savedDigikeyToken = settings.digikeyAccessToken,
        onRefreshTrace = { p, ic, m -> vm.refreshFederatedTrace(p, ic, m) },
        onOpenCharmForTwin = vm::openCharmForTwin,
        onOpenCharm = {
            vm.closeStackHub()
            vm.openCharm()
        },
        onOpenVpicGuides = {
            vm.closeStackHub()
            vm.openVpicGuides()
        },
        onOpenOpendbc = {
            vm.closeStackHub()
            vm.openOpendbc()
        },
        onOpenObdb = {
            vm.closeStackHub()
            vm.openObdbBrowser()
        },
        onOpenAllLibsHub = {
            vm.closeStackHub()
            vm.openAllLibsHub()
        },
        onFetchMaterial = vm::fetchPubChemMaterial,
        onClearCache = vm::clearStackCache,
        onLookupNexar = vm::lookupElectronicPartNexar,
        onLookupDigiKey = vm::lookupElectronicPartDigiKey,
        onSaveApiKeys = vm::saveStackApiKeys,
        onOpenExternalUrl = openExternalUrl,
        onShowMessage = vm::showUiMessage,
        onClose = vm::closeStackHub,
        onOpenVault = vm::openVault,
        onOpenImageInVault = vm::openLocalImageInVault,
        onDownloadDatasheetPdf = vm::downloadDatasheetPdfToVault,
        onPullOvcsDbc = vm::pullOvcsIboosterDbc,
        onSelectPriority = vm::selectStackPriority,
        onSyncDb = { vm.refreshFederatedTrace() },
        onExportDb = { vm.exportFederatedSqliteDb() },
        onAddUserOemLink = vm::addUserOemIcLink,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun ObscuraOverlayHost(vm: MainDiagnosticViewModel, openExternalUrl: (String) -> Unit) {
    val isOpen by vm.isObscuraOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.obscuraUiState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.vehicleProfile.collectAsStateWithLifecycle()
    val detected by vm.detectedVehicle.collectAsStateWithLifecycle()
    val dtcs by vm.dtcs.collectAsStateWithLifecycle()
    val label = detected.displayTitle.takeUnless { it == "Undetected Vehicle" }?.ifBlank { null }
        ?: listOf(profile.year, profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ")
    com.example.openobd.ui.obscura.ObscuraAutomationScreen(
        uiState = uiState,
        config = settings.obscuraConfig,
        embeddedConfig = settings.embeddedObscuraConfig,
        embeddedStatus = vm.embeddedObscuraStatus.collectAsStateWithLifecycle().value,
        vehicleLabel = label,
        topDtcCode = dtcs.firstOrNull()?.code.orEmpty(),
        onSaveConfig = vm::saveObscuraConfig,
        onToggleEmbeddedServer = vm::toggleEmbeddedObscuraServer,
        onUpdateEmbeddedConfig = vm::updateEmbeddedObscuraConfig,
        onRotateEmbeddedToken = vm::rotateEmbeddedObscuraToken,
        onProbeServer = vm::probeObscuraServer,
        onRefreshTargets = vm::refreshObscuraTargets,
        onToggleTarget = vm::toggleObscuraTarget,
        onRunCheckAll = vm::runObscuraCheckAll,
        onPullDiscovered = vm::pullObscuraDiscovered,
        onRunSearch = vm::runObscuraSearch,
        onOpenVault = vm::openVault,
        onOpenExternalUrl = openExternalUrl,
        onShowMessage = vm::showUiMessage,
        onClose = vm::closeObscura,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun AssetVaultOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isVaultOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.vaultUiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.importAssetIntoVault(uri, sourceSite = "Imported File", openAfter = true)
    }
    com.example.openobd.ui.vault.OfflineAssetVaultScreen(
        uiState = uiState,
        resolveFile = { vm.assetVaultRepository.resolveAssetFile(it) },
        onSelectAsset = vm::selectVaultAsset,
        onFilterKind = vm::setVaultFilter,
        onImportFile = { picker.launch(arrayOf("application/pdf", "image/*", "text/plain", "application/octet-stream", "*/*")) },
        onShareAsset = { asset ->
            val file = vm.assetVaultRepository.resolveAssetFile(asset)
            if (file.exists()) {
                runCatching {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = asset.mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share ${asset.title}"))
                }.onFailure {
                    vm.showUiMessage("Unable to share: ${it.message}")
                }
            }
        },
        onDeleteAsset = vm::deleteVaultAsset,
        onClearAll = vm::clearVaultAssets,
        onClose = vm::closeVault,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun ConnectorHubOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isConnectorHubOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.collatedReportUiState.collectAsStateWithLifecycle()
    val profile by vm.vehicleProfile.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val defaultQuery = listOf(profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ")
    com.example.openobd.ui.connectors.ConnectorLibsReportScreen(
        uiState = uiState,
        defaultVehicleQuery = defaultQuery,
        onRefreshReport = vm::refreshCollatedReport,
        onSearchWal33d = vm::searchWal33dDtcs,
        onSearchGor3a = vm::searchGor3aEngines,
        onSearchMeterApp = vm::searchMeterAppVehicles,
        onApplyWeightToDyno = vm::applyGor3aWeightToDyno,
        onAnalyzeDtc = { code ->
            vm.closeConnectorHub()
            vm.openMotorsportDtcAnalyzer(code)
        },
        onOpenModuleLink = { target, arg ->
            val qBrand = arg.trim()
            vm.closeConnectorHub()
            when (target) {
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_VEHICLES ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_RECALLS ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.RECALLS, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_ECUS ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.EV_ECUS, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_SERVICE ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.SERVICE, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.OBDB_BROWSER -> vm.openObdbBrowser()
                com.example.openobd.domain.connectors.CollatedModuleTarget.OPENDBC -> vm.openOpendbc(dbcName = arg)
                com.example.openobd.domain.connectors.CollatedModuleTarget.HONDA_HDS -> vm.openHondaSuite(initialQuery = arg)
                com.example.openobd.domain.connectors.CollatedModuleTarget.MECH_OBDIUM -> vm.openMechObdium(initialQuery = arg)
                com.example.openobd.domain.connectors.CollatedModuleTarget.VPIC_GUIDES -> vm.openVpicGuides()
                com.example.openobd.domain.connectors.CollatedModuleTarget.MASTER_REPORT -> vm.openMasterReport()
                com.example.openobd.domain.connectors.CollatedModuleTarget.CAR_3D -> vm.openCarXRay()
                com.example.openobd.domain.connectors.CollatedModuleTarget.VEHICLE_360 -> vm.openVehicle360()
                com.example.openobd.domain.connectors.CollatedModuleTarget.ONE_CLICK -> vm.openOneClickDiagnosis(autoStart = false)
                com.example.openobd.domain.connectors.CollatedModuleTarget.VITAL_SNAPSHOTS -> vm.openVitalSnapshots()
                com.example.openobd.domain.connectors.CollatedModuleTarget.CRANK_AMPS -> vm.openCrankAmpsScreen()
                com.example.openobd.domain.connectors.CollatedModuleTarget.DYNO -> vm.openDynoScreen()
                com.example.openobd.domain.connectors.CollatedModuleTarget.RACE_ENGINEER -> vm.openMotorsportDtcAnalyzer(arg)
            }
        },
        onShareReport = { md ->
            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_SUBJECT, "OpenOBD AI Collated Vehicle Report")
                putExtra(android.content.Intent.EXTRA_TEXT, md)
            }
            runCatching {
                context.startActivity(android.content.Intent.createChooser(sendIntent, "Share Collated Report"))
            }.onFailure {
                vm.showUiMessage("No share app available — use Copy MD instead.")
            }
        },
        onShowMessage = vm::showUiMessage,
        onClose = vm::closeConnectorHub,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun AllLibsHubOverlayHost(vm: MainDiagnosticViewModel, openExternalUrl: (String) -> Unit) {
    val isOpen by vm.isAllLibsHubOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.allLibsHubUiState.collectAsStateWithLifecycle()
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val lockState by vm.lockState.collectAsStateWithLifecycle()
    val profile by vm.vehicleProfile.collectAsStateWithLifecycle()
    val detected by vm.detectedVehicle.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val manualPdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) vm.importManualUri(uri)
    }
    val isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED
    val isSim = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR
    val vehLabel = detected.displayTitle.takeUnless { it == "Undetected Vehicle" }?.ifBlank { null }
        ?: listOf(profile.year, profile.make, profile.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Vehicle" }
    com.example.openobd.ui.unified.AllLibsUnifiedHubScreen(
        uiState = uiState,
        vehicleLabel = vehLabel,
        isConnected = isConnected,
        isSimulator = isSim,
        dtcClearLocked = lockState.dtcClearLocked,
        onToggleLib = vm::toggleUnifiedLib,
        onApplyPreset = vm::applyUnifiedPreset,
        onRunSelected = vm::runAllLibsUnifiedCheck,
        onCancelRun = vm::cancelAllLibsRun,
        onToggleCleanupOption = vm::toggleUnifiedCleanupOption,
        onToggleDtcClearLock = vm::setDtcClearLocked,
        onRunSmartCleanup = vm::runSmartUnifiedCleanup,
        onApplyWeightToDyno = vm::applyGor3aWeightToDyno,
        onSaveBackupReport = vm::saveRepairManualOffline,
        onOpenTarget = { target, arg ->
            val qBrand = arg.trim()
            vm.closeAllLibsHub()
            when (target) {
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_VEHICLES ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_RECALLS ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.RECALLS, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_ECUS ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.EV_ECUS, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.CARUSPEX_SERVICE ->
                    vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.SERVICE, query = qBrand, brand = qBrand)
                com.example.openobd.domain.connectors.CollatedModuleTarget.OBDB_BROWSER -> vm.openObdbBrowser()
                com.example.openobd.domain.connectors.CollatedModuleTarget.OPENDBC -> vm.openOpendbc(dbcName = arg)
                com.example.openobd.domain.connectors.CollatedModuleTarget.HONDA_HDS -> vm.openHondaSuite(initialQuery = arg)
                com.example.openobd.domain.connectors.CollatedModuleTarget.MECH_OBDIUM -> vm.openMechObdium(initialQuery = arg)
                com.example.openobd.domain.connectors.CollatedModuleTarget.VPIC_GUIDES -> vm.openVpicGuides()
                com.example.openobd.domain.connectors.CollatedModuleTarget.MASTER_REPORT -> vm.openMasterReport()
                com.example.openobd.domain.connectors.CollatedModuleTarget.CAR_3D -> vm.openCarXRay()
                com.example.openobd.domain.connectors.CollatedModuleTarget.VEHICLE_360 -> vm.openVehicle360()
                com.example.openobd.domain.connectors.CollatedModuleTarget.ONE_CLICK -> vm.openOneClickDiagnosis(autoStart = false)
                com.example.openobd.domain.connectors.CollatedModuleTarget.VITAL_SNAPSHOTS -> vm.openVitalSnapshots()
                com.example.openobd.domain.connectors.CollatedModuleTarget.CRANK_AMPS -> vm.openCrankAmpsScreen()
                com.example.openobd.domain.connectors.CollatedModuleTarget.DYNO -> vm.openDynoScreen()
                com.example.openobd.domain.connectors.CollatedModuleTarget.RACE_ENGINEER -> vm.openMotorsportDtcAnalyzer(arg)
            }
        },
        onShareMarkdown = { subject, md ->
            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
                putExtra(android.content.Intent.EXTRA_TEXT, md)
            }
            runCatching {
                context.startActivity(android.content.Intent.createChooser(sendIntent, subject))
            }.onFailure {
                vm.showUiMessage("No share app available — use Copy MD instead.")
            }
        },
        onShowMessage = vm::showUiMessage,
        onClose = vm::closeAllLibsHub,
        onOpenExternalUrl = openExternalUrl,
        onImportManualPdf = { manualPdfPicker.launch(arrayOf("application/pdf", "text/plain", "*/*")) },
        onOpenCharm = vm::openCharm,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun MasterReportOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isMasterReportOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val uiState by vm.masterReportUiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    com.example.openobd.ui.masterreport.MasterRegressiveReportScreen(
        uiState = uiState,
        onRefresh = vm::refreshMasterRegressiveReport,
        onFetchDiyGuides = vm::fetchDiyGuidesForManual,
        onSaveManual = vm::saveRepairManualOffline,
        onDeleteManual = vm::deleteSavedRepairManual,
        onSearchObdex = vm::searchObdexDtcs,
        onLoadObdexDetail = vm::loadObdexDetail,
        onOpen3dCar = {
            vm.closeMasterReport()
            vm.openCarXRay()
        },
        onOpenVpicGuides = {
            vm.closeMasterReport()
            vm.openVpicGuides()
        },
        onAnalyzeDtc = { code ->
            vm.closeMasterReport()
            vm.openMotorsportDtcAnalyzer(code)
        },
        onShareMarkdown = { subject, md ->
            val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
                putExtra(android.content.Intent.EXTRA_TEXT, md)
            }
            runCatching {
                context.startActivity(android.content.Intent.createChooser(sendIntent, subject))
            }.onFailure {
                vm.showUiMessage("No share app available — use Copy MD instead.")
            }
        },
        onShowMessage = vm::showUiMessage,
        onClose = vm::closeMasterReport,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun VitalSnapshotsOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isVitalSnapshotsOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val recorderState by vm.vitalRecorderState.collectAsStateWithLifecycle()
    val trips by vm.vitalTrips.collectAsStateWithLifecycle()
    val comparisonReport by vm.vitalComparisonReport.collectAsStateWithLifecycle()
    val isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED
    val isSim = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR

    com.example.openobd.ui.vitals.VitalSnapshotsScreen(
        config = settings.vitalSnapshotConfig,
        recorderState = recorderState,
        trips = trips,
        comparisonReport = comparisonReport,
        isVehicleConnected = isConnected,
        isSimulatedConnection = isSim,
        onUpdateConfig = vm::updateVitalSnapshotConfig,
        onCaptureManual = vm::captureManualVitalSnapshot,
        onCompareTrips = vm::compareVitalTrips,
        onCompareHistory = vm::compareVitalTripAgainstHistory,
        onDeleteTrip = vm::deleteVitalTrip,
        onExportCsv = { tripId ->
            scope.launch {
                val intent = vm.buildVitalExportIntent(tripId = tripId, asJson = false)
                if (intent != null) {
                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Export Vital Snapshots (CSV)")) }
                        .onFailure { android.widget.Toast.makeText(context, "No app available to share CSV.", android.widget.Toast.LENGTH_SHORT).show() }
                } else {
                    android.widget.Toast.makeText(context, "Could not export CSV.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        onExportJson = { tripId ->
            scope.launch {
                val intent = vm.buildVitalExportIntent(tripId = tripId, asJson = true)
                if (intent != null) {
                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Export Vital Snapshots (JSON)")) }
                        .onFailure { android.widget.Toast.makeText(context, "No app available to share JSON.", android.widget.Toast.LENGTH_SHORT).show() }
                } else {
                    android.widget.Toast.makeText(context, "Could not export JSON.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        onExportDiffCsv = { report ->
            scope.launch {
                val intent = vm.buildVitalExportIntent(comparisonReport = report)
                if (intent != null) {
                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Export Trip Diff Report")) }
                        .onFailure { android.widget.Toast.makeText(context, "No app available to share diff CSV.", android.widget.Toast.LENGTH_SHORT).show() }
                } else {
                    android.widget.Toast.makeText(context, "Could not export trip diff.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        onPruneToQuota = vm::pruneVitalSnapshotsToQuota,
        onClearAll = vm::clearAllVitalSnapshots,
        onClose = vm::closeVitalSnapshots,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}

@Composable
private fun CrankAndAmpsOverlayHost(vm: MainDiagnosticViewModel) {
    val isOpen by vm.isCrankAmpsOpen.collectAsStateWithLifecycle()
    if (!isOpen) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val live by vm.liveElectricalSnapshot.collectAsStateWithLifecycle()
    val crankEvents by vm.electricalCrankEvents.collectAsStateWithLifecycle()
    val tripSummaries by vm.electricalTripSummaries.collectAsStateWithLifecycle()
    val connection by vm.connectionState.collectAsStateWithLifecycle()
    val batteryUiState by vm.batteryUiState.collectAsStateWithLifecycle()
    val isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED ||
        batteryUiState.connectionStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.CONNECTED ||
        batteryUiState.connectionStatus == com.example.openobd.domain.battery.BatteryConnectionStatus.SIMULATING

    com.example.openobd.ui.electrical.CrankAndAmpsScreen(
        live = live,
        crankEvents = crankEvents,
        tripSummaries = tripSummaries,
        isVehicleConnected = isConnected,
        isRunningCrankTest = batteryUiState.isRunningTest,
        crankTestProgress = batteryUiState.activeTestProgress,
        onRunCrankTest = vm::triggerCrankAndBreakoutTest,
        onOpenBatteryTester = {
            vm.closeCrankAmpsScreen()
            vm.openBatteryTester()
        },
        onExportCranksCsv = {
            scope.launch {
                val intent = vm.buildElectricalExportIntent(asJson = false, exportTripsCsv = false)
                if (intent != null) {
                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Export Crank Breakouts (CSV)")) }
                        .onFailure { android.widget.Toast.makeText(context, "No app available to share CSV.", android.widget.Toast.LENGTH_SHORT).show() }
                } else {
                    android.widget.Toast.makeText(context, "Could not export crank CSV.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        onExportTripsCsv = {
            scope.launch {
                val intent = vm.buildElectricalExportIntent(asJson = false, exportTripsCsv = true)
                if (intent != null) {
                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Export Amp Trips (CSV)")) }
                        .onFailure { android.widget.Toast.makeText(context, "No app available to share CSV.", android.widget.Toast.LENGTH_SHORT).show() }
                } else {
                    android.widget.Toast.makeText(context, "Could not export trips CSV.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        onExportJson = {
            scope.launch {
                val intent = vm.buildElectricalExportIntent(asJson = true)
                if (intent != null) {
                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Export Crank & Amps (JSON)")) }
                        .onFailure { android.widget.Toast.makeText(context, "No app available to share JSON.", android.widget.Toast.LENGTH_SHORT).show() }
                } else {
                    android.widget.Toast.makeText(context, "Could not export JSON.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        },
        onDeleteCrankEvent = vm::deleteElectricalCrankEvent,
        onDeleteTripSummary = vm::deleteElectricalTripSummary,
        onClearAll = vm::clearAllElectricalLogs,
        onClose = vm::closeCrankAmpsScreen,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    )
}
