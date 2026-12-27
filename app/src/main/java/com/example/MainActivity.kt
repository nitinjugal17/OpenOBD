package com.example

import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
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
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.BluetoothSearching
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
                LiveCaptureGuideHost(viewModel)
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
    val isCameraOpen by vm.isCameraOpen.collectAsStateWithLifecycle()
    val partScanState by vm.partScanState.collectAsStateWithLifecycle()
    val isDragSuiteOpen by vm.isDragSuiteOpen.collectAsStateWithLifecycle()
    val isDynoOpen by vm.isDynoOpen.collectAsStateWithLifecycle()
    val isGForceOpen by vm.isGForceOpen.collectAsStateWithLifecycle()
    val gForceUiState by vm.gForceUiState.collectAsStateWithLifecycle()
    val gForceLogCount by vm.gForceLogCount.collectAsStateWithLifecycle()
    val isEgtScreenOpen by vm.isEgtScreenOpen.collectAsStateWithLifecycle()
    val egtUiState by vm.egtUiState.collectAsStateWithLifecycle()
    val isAcousticOpen by vm.isAcousticOpen.collectAsStateWithLifecycle()
    val acousticUiState by vm.acousticUiState.collectAsStateWithLifecycle()
    val isCockpitOpen by vm.isCockpitOpen.collectAsStateWithLifecycle()
    val isWiringScreenOpen by vm.isWiringScreenOpen.collectAsStateWithLifecycle()
    val wiringUiState by vm.wiringUiState.collectAsStateWithLifecycle()
    var showTrackExportSheet by remember { mutableStateOf(false) }
    val isFullScanOpen by vm.isFullScanOpen.collectAsStateWithLifecycle()
    val fullScanReport by vm.fullScanReport.collectAsStateWithLifecycle()
    val isAllSensorsOpen by vm.isAllSensorsOpen.collectAsStateWithLifecycle()
    val allSensorsReport by vm.allSensorsReport.collectAsStateWithLifecycle()
    val isDtcDatabaseOpen by vm.isDtcDatabaseOpen.collectAsStateWithLifecycle()
    val dtcDatabaseInitialQuery by vm.dtcDatabaseInitialQuery.collectAsStateWithLifecycle()
    val bookmarkedDtcCodes by vm.bookmarkedDtcCodes.collectAsStateWithLifecycle()
    val dtcAiAdviceMap by vm.dtcAiAdviceMap.collectAsStateWithLifecycle()
    val dtcVerificationMap by vm.dtcVerificationMap.collectAsStateWithLifecycle()
    val specVerificationState by vm.specVerificationState.collectAsStateWithLifecycle()
    val isBatteryTesterOpen by vm.isBatteryTesterOpen.collectAsStateWithLifecycle()
    val isTpmsOpen by vm.isTpmsOpen.collectAsStateWithLifecycle()
    val tpmsUiState by vm.tpmsUiState.collectAsStateWithLifecycle()
    val batteryUiState by vm.batteryUiState.collectAsStateWithLifecycle()
    val savedBatteryTests by vm.savedBatteryTests.collectAsStateWithLifecycle()
    val isEcuScreenOpen by vm.isEcuScreenOpen.collectAsStateWithLifecycle()
    val isDpfScreenOpen by vm.isDpfScreenOpen.collectAsStateWithLifecycle()
    val dpfSnapshot by vm.dpfSnapshot.collectAsStateWithLifecycle()
    val dpfCleanupReport by vm.dpfCleanupReport.collectAsStateWithLifecycle()
    val dpfCleanupSteps by vm.dpfCleanupSteps.collectAsStateWithLifecycle()
    val isBusyDpf by vm.isBusyDpf.collectAsStateWithLifecycle()
    val isProSuiteOpen by vm.isProSuiteOpen.collectAsStateWithLifecycle()
    val isHondaSuiteOpen by vm.isHondaSuiteOpen.collectAsStateWithLifecycle()
    val hondaSuiteInitialQuery by vm.hondaSuiteInitialQuery.collectAsStateWithLifecycle()
    val isProbingHonda by vm.isProbingHonda.collectAsStateWithLifecycle()
    val hondaLiveProbeReport by vm.hondaLiveProbeReport.collectAsStateWithLifecycle()
    val isObdbOpen by vm.isObdbOpen.collectAsStateWithLifecycle()
    val isReadingObdbLive by vm.isReadingObdbLive.collectAsStateWithLifecycle()
    val obdbLiveReadResult by vm.obdbLiveReadResult.collectAsStateWithLifecycle()
    val isOpendbcOpen by vm.isOpendbcOpen.collectAsStateWithLifecycle()
    val opendbcInitialName by vm.opendbcInitialName.collectAsStateWithLifecycle()
    val opendbcInitialMake by vm.opendbcInitialMake.collectAsStateWithLifecycle()
    val opendbcEntries by vm.opendbcEntries.collectAsStateWithLifecycle()
    val activeSnifferDbc by vm.activeSnifferDbc.collectAsStateWithLifecycle()
    val isCaruspexOpen by vm.isCaruspexOpen.collectAsStateWithLifecycle()
    val caruspexInitialTab by vm.caruspexInitialTab.collectAsStateWithLifecycle()
    val caruspexInitialQuery by vm.caruspexInitialQuery.collectAsStateWithLifecycle()
    val caruspexInitialBrand by vm.caruspexInitialBrand.collectAsStateWithLifecycle()
    val isMotorsportDtcOpen by vm.isMotorsportDtcOpen.collectAsStateWithLifecycle()
    val motorsportDtcInitialCode by vm.motorsportDtcInitialCode.collectAsStateWithLifecycle()
    val motorsportDtcReport by vm.motorsportDtcReport.collectAsStateWithLifecycle()
    val isAnalyzingMotorsportDtc by vm.isAnalyzingMotorsportDtc.collectAsStateWithLifecycle()
    val motorsportAiState by vm.motorsportAiState.collectAsStateWithLifecycle()
    val isPerfHubOpen by vm.isPerfHubOpen.collectAsStateWithLifecycle()
    val isScreenLocked by vm.isScreenLocked.collectAsStateWithLifecycle()
    val isVehicle360Open by vm.isVehicle360Open.collectAsStateWithLifecycle()
    val vehicle360InitialTab by vm.vehicle360InitialTab.collectAsStateWithLifecycle()
    val vehicle360FocusDtc by vm.vehicle360FocusDtc.collectAsStateWithLifecycle()
    val vehicle360Dossier by vm.vehicle360Dossier.collectAsStateWithLifecycle()
    val isBuildingVehicle360 by vm.isBuildingVehicle360.collectAsStateWithLifecycle()
    val isOneClickDiagOpen by vm.isOneClickDiagOpen.collectAsStateWithLifecycle()
    val isToolHubOpen by vm.isToolHubOpen.collectAsStateWithLifecycle()
    val dashboardCustomizerRequest by vm.dashboardCustomizerRequest.collectAsStateWithLifecycle()
    val oneClickReport by vm.oneClickReport.collectAsStateWithLifecycle()
    val oneClickExtAiContext by vm.oneClickExtAiContext.collectAsStateWithLifecycle()
    val externalAiDraftText by vm.externalAiDraftText.collectAsStateWithLifecycle()
    val externalAiDraftSourceApp by vm.externalAiDraftSourceApp.collectAsStateWithLifecycle()
    val externalAiDraftParsed by vm.externalAiDraftParsed.collectAsStateWithLifecycle()
    val externalAiDraftError by vm.externalAiDraftError.collectAsStateWithLifecycle()
    val savedExternalAiResults by vm.savedExternalAiResults.collectAsStateWithLifecycle()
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
    val isCustomPidEditorOpen by vm.isCustomPidEditorOpen.collectAsStateWithLifecycle()
    val customPids by vm.customPids.collectAsStateWithLifecycle()
    val customPidReadings by vm.customPidReadings.collectAsStateWithLifecycle()
    val isCustomPidPolling by vm.isCustomPidPolling.collectAsStateWithLifecycle()
    val customPidPollIntervalMs by vm.customPidPollIntervalMs.collectAsStateWithLifecycle()
    val customPidBusyId by vm.customPidBusyId.collectAsStateWithLifecycle()
    val isOilCheckOpen by vm.isOilCheckOpen.collectAsStateWithLifecycle()
    val isProbingOilSensors by vm.isProbingOilSensors.collectAsStateWithLifecycle()
    val oilProbeResult by vm.oilProbeResult.collectAsStateWithLifecycle()
    val oilAssessment by vm.oilAssessment.collectAsStateWithLifecycle()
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
    val candumpLogPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importCandumpLogUri(uri)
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
                    OpenObdNavigationRail(
                        currentTab = currentTab,
                        isPerfHubOpen = isPerfHubOpen,
                        isPaceGuardOpen = isTollOpenRail,
                        anomalyCount = anomalies.size,
                        showRailLabels = showRailLabels,
                        onSelectTab = { tab ->
                            vm.closePerfHub()
                            vm.closeTollMonitor()
                            vm.selectTab(tab)
                        },
                        onOpenPerfHub = {
                            vm.closeTollMonitor()
                            vm.openPerfHub()
                        },
                        onOpenPaceGuard = {
                            vm.closePerfHub()
                            vm.openTollMonitor()
                        },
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
                onExportJson = { run -> shareExportedPair(vm.exportDragRunJsonUri(run), "application/json") },
                onDeleteRun = vm::deleteDragRun,
                onOpenDyno = vm::openDynoScreen,
                onClose = vm::closeDragSuite,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isCockpitOpen) {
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
                onOpenExport = { showTrackExportSheet = true },
                onClose = vm::closeCockpitScreen,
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
                onUpdateEngineDisplacementL = vm::updateEngineDisplacementL,
                onResetLivePowerChart = vm::resetLivePowerChart,
                onExportLiveDyno = { fmt -> shareExportedPair(vm.exportLiveDynoUri(fmt), fmt.mimeType) },
                onExportDrumDynoCsv = { summary, baseline, modeLabel ->
                    shareExportedPair(vm.exportDrumDynoCsvUri(summary, baseline, modeLabel), "text/csv")
                },
                onExportDrumDynoPdf = { summary, baseline, modeLabel ->
                    shareExportedPair(vm.exportDrumDynoPdfUri(summary, baseline, modeLabel), "application/pdf")
                },
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isGForceOpen) {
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
                onExportSession = { fmt -> shareExportedPair(vm.exportGForceSessionUri(fmt), fmt.mimeType) },
                onClose = vm::closeGForceScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isEgtScreenOpen) {
            EgtMonitorScreen(
                uiState = egtUiState,
                unitSystem = settings.unitSystem,
                onSelectFuelType = vm::setEgtFuelType,
                onUpdateTurbineConfig = vm::updateEgtTurbineConfig,
                onToggleSimulation = vm::toggleEgtSimulation,
                onResetPeaks = vm::resetEgtPeaks,
                onExportSession = { fmt -> shareExportedPair(vm.exportEgtSessionUri(fmt), fmt.mimeType) },
                onClose = vm::closeEgtScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isWiringScreenOpen) {
            val activeProtocol = ecuInfo?.protocolName
                ?: connection.initReport?.protocolDescription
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isAcousticOpen) {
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
                    shareExportedPair(vm.exportAcousticReportCsvUri(report), "text/csv")
                },
                onClose = vm::closeAcousticScreen,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isFullScanOpen) {
            val scanProfile by vm.selectedScanProfile.collectAsStateWithLifecycle()
            val clipboardManager = context.getSystemService(android.content.ClipboardManager::class.java)
            FullVehicleScanScreen(
                report = fullScanReport,
                isConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                selectedProfile = scanProfile,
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

        if (isDtcDatabaseOpen) {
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
                onToggleBookmark = vm::toggleDtcBookmark,
                onShareEntry = shareDtcEntry,
                onAskAi = vm::askAiFromWorkbench,
                onCopiedFeedback = vm::showUiMessage,
                onClose = vm::closeDtcDatabase,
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

        if (isHondaSuiteOpen) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isObdbOpen) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isOpendbcOpen) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isCaruspexOpen) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isMotorsportDtcOpen) {
            val vehicleText = listOf(vehicleProfile.year, vehicleProfile.make, vehicleProfile.model)
                .filter { it.isNotBlank() }.joinToString(" ").trim()
                .ifBlank { ecuInfo?.vinInfo?.shortSummary.orEmpty() }
            com.example.openobd.ui.dtc.MotorsportDtcAnalyzerScreen(
                initialCode = motorsportDtcInitialCode,
                initialVehicleLabel = vehicleText,
                activeDtcs = dtcs,
                report = motorsportDtcReport,
                isAnalyzingOffline = isAnalyzingMotorsportDtc,
                aiState = motorsportAiState,
                activeAiBackend = aiState.activeBackend,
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isToolHubOpen) {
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
                onShareReport = { shareReport() },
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
                onClose = vm::closeToolHub,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isOneClickDiagOpen) {
            val navigateFromDiag: (com.example.openobd.domain.intelligence.Vehicle360ToolTarget, String) -> Unit = { target, arg ->
                vm.closeOneClickDiagnosis()
                when (target) {
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.HONDA_HDS -> vm.openHondaSuite(arg)
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.OBDB_BROWSER -> vm.openObdbBrowser()
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.OPENDBC -> vm.openOpendbc(dbcName = arg, makeFilter = vehicleProfile.make)
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_VEHICLES -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES, query = arg, brand = vehicleProfile.make)
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_DTC_SAFETY -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.DTC_SAFETY, query = arg, brand = vehicleProfile.make)
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_RECALLS -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.RECALLS, brand = arg.ifBlank { vehicleProfile.make })
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_ECUS -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.EV_ECUS, brand = arg.ifBlank { vehicleProfile.make })
                    com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_SERVICE -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.SERVICE, brand = arg.ifBlank { vehicleProfile.make })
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
            com.example.openobd.ui.intelligence.OneClickDiagnosisScreen(
                report = oneClickReport,
                isObdConnected = connection.state == com.example.openobd.domain.transport.ConnectionState.CONNECTED,
                isSimulator = connection.activeDevice?.transportType == com.example.openobd.domain.transport.TransportType.SIMULATOR,
                vehicleLabel = vehicleProfile.displayTitle(),
                linkHealth = connection.linkHealth,
                simpleMode = settings.simpleModeEnabled,
                onRunFullDiagnosis = vm::startOneClickDiagnosis,
                onCancelDiagnosis = vm::cancelOneClickDiagnosis,
                onNavigateTool = navigateFromDiag,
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isVehicle360Open) {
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
                    when (target) {
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.HONDA_HDS -> vm.openHondaSuite(arg)
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.OBDB_BROWSER -> vm.openObdbBrowser()
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.OPENDBC -> vm.openOpendbc(dbcName = arg, makeFilter = vehicleProfile.make)
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_VEHICLES -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.VEHICLES, query = arg, brand = vehicleProfile.make)
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_DTC_SAFETY -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.DTC_SAFETY, query = arg, brand = vehicleProfile.make)
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_RECALLS -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.RECALLS, brand = arg.ifBlank { vehicleProfile.make })
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_ECUS -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.EV_ECUS, brand = arg.ifBlank { vehicleProfile.make })
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.CARUSPEX_SERVICE -> vm.openCaruspex(com.example.openobd.ui.caruspex.CaruspexTab.SERVICE, brand = arg.ifBlank { vehicleProfile.make })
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
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.MANUALS -> vm.selectTab(AppTab.MANUALS)
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.WIRING -> vm.openWiringScreen()
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.AI_MECHANIC -> vm.selectTab(AppTab.AI_MECHANIC)
                        com.example.openobd.domain.intelligence.Vehicle360ToolTarget.EXTERNAL_AI -> vm.openVehicle360(
                        tab = com.example.openobd.ui.intelligence.Vehicle360Tab.EXTERNAL_AI,
                        focusDtc = arg,
                        preserveOneClickContext = true,
                    )
                    }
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
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                            }.isSuccess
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
                    shareExportedPair(vm.exportScreenRecordingUri(asJson), if (asJson) "application/json" else "text/csv")
                },
                onProbeCommandInTerminal = vm::probeProCommand,
                onToggleCanSniffer = vm::toggleCanSniffer,
                onClearCanFrames = vm::clearCanFrames,
                onExportCanFrames = { asJson ->
                    shareExportedPair(vm.exportCanFramesUri(asJson), if (asJson) "application/json" else "text/csv")
                },
                onImportCandumpText = vm::importCandumpLogText,
                onPickCandumpFile = { candumpLogPicker.launch(arrayOf("text/plain", "application/octet-stream", "*/*")) },
                onReplayDbcSample = vm::replayDbcSampleFrames,
                onCopyText = { lbl, txt ->
                    val clipboardManager = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboardManager?.setPrimaryClip(android.content.ClipData.newPlainText(lbl, txt))
                    vm.showUiMessage("Copied $lbl")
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
                onOpenCustomPids = {
                    vm.closeTerminal()
                    vm.openCustomPidEditor()
                },
            )
        }

        if (isCustomPidEditorOpen) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isOilCheckOpen) {
            com.example.openobd.ui.oil.OilCheckScreen(
                connectionState = connection.state,
                profile = settings.oilServiceProfile,
                probe = oilProbeResult,
                assessment = oilAssessment,
                isProbing = isProbingOilSensors,
                onRunCheck = vm::runLiveOilSensorCheck,
                onSelectCar = vm::selectCarOilSpec,
                onSaveCustomCar = vm::saveCustomOilCarSpec,
                onChangeDrivingCondition = vm::updateOilDrivingCondition,
                onUpdateOdometers = vm::updateOilOdometers,
                onUpdateLastChangeDate = vm::updateOilLastChangeDate,
                onMarkOilChangedToday = vm::markOilChangedToday,
                onClose = vm::closeOilCheck,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        TollMonitorHost(vm)

        if (isBatteryTesterOpen) {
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
                    shareExportedPair(
                        vm.exportBatteryTestsUri(asJson),
                        if (asJson) "application/json" else "text/csv",
                    )
                },
                onClose = vm::closeBatteryTester,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (showTrackExportSheet) {
            TrackExportSheet(
                dynoSampleCount = livePowerSamples.size,
                dragRunCount = savedDragRuns.size,
                gForceSampleCount = gForceLogCount,
                egtSampleCount = egtUiState.history.size,
                onExportDyno = { fmt ->
                    showTrackExportSheet = false
                    shareExportedPair(vm.exportLiveDynoUri(fmt), fmt.mimeType)
                },
                onExportDragRuns = { fmt ->
                    showTrackExportSheet = false
                    shareExportedPair(vm.exportAllDragRunsUri(fmt), fmt.mimeType)
                },
                onExportGForce = { fmt ->
                    showTrackExportSheet = false
                    shareExportedPair(vm.exportGForceSessionUri(fmt), fmt.mimeType)
                },
                onExportEgt = { fmt ->
                    showTrackExportSheet = false
                    shareExportedPair(vm.exportEgtSessionUri(fmt), fmt.mimeType)
                },
                onExportCombinedBundle = {
                    showTrackExportSheet = false
                    shareExportedPair(vm.exportTrackBundleJsonUri(), "application/json")
                },
                onDismiss = { showTrackExportSheet = false },
            )
        }

        if (isTpmsOpen) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        if (isCameraOpen) {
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
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }

        PerfHubHost(vm)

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
    }
}

@Composable
private fun OpenObdNavigationRail(
    currentTab: AppTab,
    isPerfHubOpen: Boolean,
    isPaceGuardOpen: Boolean,
    anomalyCount: Int,
    showRailLabels: Boolean,
    onSelectTab: (AppTab) -> Unit,
    onOpenPerfHub: () -> Unit,
    onOpenPaceGuard: () -> Unit,
) {
    NavigationRail(
        containerColor = CarbonSurface,
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        navItems.forEach { dest ->
            val selected = currentTab == dest.tab && !isPerfHubOpen && !isPaceGuardOpen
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
    // 1-Page Wall and Safe Pace Guard include built-in header Exit FS / Always-On / Lock controls
    if (!settings.immersiveFullScreen || isScreenLocked || isPerfHubOpen || isTollMonitorOpen) return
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
