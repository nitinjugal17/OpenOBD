package com.example.openobd.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import com.example.openobd.data.local.ChatSessionEntity
import com.example.openobd.data.local.OpenObdDatabase
import com.example.openobd.data.local.OpenObdRepository
import com.example.openobd.data.local.ScanHistoryEntity
import com.example.openobd.data.local.UiChatMessage
import com.example.openobd.data.location.AndroidGpsSpeedTracker
import com.example.openobd.data.location.GpsTrackerStatus
import com.example.openobd.data.media.PartImageProcessor
import com.example.openobd.data.settings.SettingsRepository
import com.example.openobd.data.settings.UserSettings
import com.example.openobd.data.transport.AndroidDeviceScanner
import com.example.openobd.data.transport.BleObdTransport
import com.example.openobd.data.transport.SimulatedElm327Transport
import com.example.openobd.data.transport.SppObdTransport
import com.example.openobd.data.transport.WifiObdTransport
import com.example.openobd.domain.ai.ActiveAiBackend
import com.example.openobd.domain.ai.AiDiagnosticRequest
import com.example.openobd.domain.ai.AiDiagnosticResult
import com.example.openobd.domain.ai.AiDiagnosticRouter
import com.example.openobd.domain.ai.CloudAiEngine
import com.example.openobd.domain.ai.CloudAiProvider
import com.example.openobd.domain.ai.DeviceAiCapabilities
import com.example.openobd.domain.ai.DeviceAiHardwareProbe
import com.example.openobd.domain.ai.LocalLlmBackend
import com.example.openobd.domain.ai.LocalMediaPipeEngine
import com.example.openobd.domain.ai.LocalModelRuntimeStatus
import com.example.openobd.domain.ai.PartImageAttachment
import com.example.openobd.domain.ai.RepairChecklistStep
import com.example.openobd.domain.ai.ReportExporter
import com.example.openobd.domain.alerts.TelemetryAlertConfig
import com.example.openobd.domain.alerts.TelemetryAlertEvaluator
import com.example.openobd.domain.alerts.TelemetryAlertRule
import com.example.openobd.domain.alerts.TriggeredTelemetryAlert
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.ui.alerts.TelemetryAlertNotifier
import com.example.openobd.domain.anomaly.LiveAnomalyDetector
import com.example.openobd.domain.anomaly.RollingTrendBuffer
import com.example.openobd.domain.anomaly.RollingTrendPoint
import com.example.openobd.domain.anomaly.TelemetryTrendSummary
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardPreset
import com.example.openobd.domain.dashboard.GaugeSkinTheme
import com.example.openobd.domain.dashboard.GaugeTileStyle
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.drag.DragRunSnapshot
import com.example.openobd.domain.drag.DragRunState
import com.example.openobd.domain.drag.DragTimingEngine
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.drag.SpeedSourceMode
import com.example.openobd.domain.fuel.FuelEconomyEngine
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.manual.ManualCitation
import com.example.openobd.domain.manual.ManualDocumentInfo
import com.example.openobd.domain.manual.ManualImporter
import com.example.openobd.domain.manual.ManualRetriever
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.DpfCleanupReport
import com.example.openobd.domain.obd.DpfCleanupStep
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.obd.DtcCleanupReport
import com.example.openobd.domain.obd.DtcCleanupStep
import com.example.openobd.domain.obd.DtcRecord
import com.example.openobd.domain.obd.EcuDeepInfo
import com.example.openobd.domain.obd.EcuLockCapability
import com.example.openobd.domain.obd.Elm327ProtocolEngine
import com.example.openobd.domain.obd.ElmInitReport
import com.example.openobd.domain.obd.ElmProtocolOption
import com.example.openobd.domain.obd.FirmwareInspector
import com.example.openobd.domain.obd.FlashSessionOutcome
import com.example.openobd.domain.obd.FlashStage
import com.example.openobd.domain.obd.FlashStageStatus
import com.example.openobd.domain.obd.FlashWorkbenchState
import com.example.openobd.domain.obd.ObdCommandCatalog
import com.example.openobd.domain.obd.TerminalEntryKind
import com.example.openobd.domain.obd.TerminalLogEntry
import com.example.openobd.domain.obd.VehicleLockState
import java.util.concurrent.atomic.AtomicLong
import com.example.openobd.domain.pro.AutomationEngine
import com.example.openobd.domain.pro.CanCaptureStats
import com.example.openobd.domain.pro.CanFrame
import com.example.openobd.domain.pro.CanFrameParser
import com.example.openobd.domain.pro.CustomParameterScreen
import com.example.openobd.domain.pro.CustomScreenCodec
import com.example.openobd.domain.pro.DiagnosticPlugin
import com.example.openobd.domain.pro.DoipProtocolHelper
import com.example.openobd.domain.pro.EcuDatabaseEngine
import com.example.openobd.domain.pro.EcuDbDocument
import com.example.openobd.domain.pro.ExtractedGraphicAsset
import com.example.openobd.domain.pro.I18nCatalogEngine
import com.example.openobd.domain.pro.Kwp2000Helper
import com.example.openobd.domain.pro.LanguageCatalog
import com.example.openobd.domain.pro.ObdScriptBridge
import com.example.openobd.domain.pro.PluginExecutionReport
import com.example.openobd.domain.pro.PyCliLogLine
import com.example.openobd.domain.pro.ScreenRecorderBuffer
import com.example.openobd.domain.pro.ScreenRecordingSession
import com.example.openobd.domain.transport.ConnectionState
import com.example.openobd.domain.transport.ObdDevice
import com.example.openobd.domain.transport.ObdTransport
import com.example.openobd.domain.transport.SimulatorScenario
import com.example.openobd.domain.transport.TransportType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val route: String) {
    SCANNER("scanner"),
    DASHBOARD("dashboard"),
    AI_MECHANIC("ai_mechanic"),
    MANUALS("manuals"),
    SETTINGS("settings"),
}

data class ConnectionUiState(
    val activeDevice: ObdDevice? = null,
    val state: ConnectionState = ConnectionState.DISCONNECTED,
    val initReport: ElmInitReport? = null,
    val initLog: List<String> = emptyList(),
    val lastRawFrame: String = "",
    val errorMessage: String? = null,
    val simulatorScenario: SimulatorScenario = SimulatorScenario.LEAN_VACUUM_LEAK,
)

data class AiUiState(
    val isGenerating: Boolean = false,
    val statusText: String = "",
    val activeBackend: ActiveAiBackend = ActiveAiBackend.UNAVAILABLE,
    val pendingImage: PartImageAttachment? = null,
    val setupPrompt: AiDiagnosticResult.SetupRequired? = null,
    val errorText: String? = null,
    val checkOfficialSources: Boolean = true,
    val searchManuals: Boolean = true,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainDiagnosticViewModel(application: Application) : AndroidViewModel(application) {

    private val db = OpenObdDatabase.getInstance(application)
    private val repository = OpenObdRepository(db.dao())
    val settingsRepository = SettingsRepository(application)
    val scanner = AndroidDeviceScanner(application)
    private val protocolEngine = Elm327ProtocolEngine()
    private val anomalyDetector = LiveAnomalyDetector()
    private val telemetryAlertEvaluator = TelemetryAlertEvaluator()
    private val alertNotifier = TelemetryAlertNotifier(application)
    private val rollingTrendBuffer = RollingTrendBuffer()
    private val livePowerBuffer = com.example.openobd.domain.dyno.LivePowerBuffer()
    private val sessionLogBuffer = com.example.openobd.domain.export.SessionLogBuffer()
    private val fuelEconomyEngine = FuelEconomyEngine()
    val gpsTracker = AndroidGpsSpeedTracker(application)
    private val dragEngine = DragTimingEngine()
    private val manualImporter = ManualImporter(application)
    val imageProcessor = PartImageProcessor(application)

    private val cloudEngine = CloudAiEngine(configProvider = { settingsRepository.settings.value.toCloudAiConfig() })
    private val localEngine = LocalMediaPipeEngine(
        context = application,
        modelPathProvider = { settingsRepository.settings.value.localModelPath },
        backendPreferenceProvider = { settingsRepository.settings.value.localModelBackend },
        maxTokensProvider = { settingsRepository.settings.value.localModelMaxTokens },
    )
    private val aiRouter = AiDiagnosticRouter(application, settingsRepository, cloudEngine, localEngine)

    val localModelStatus: StateFlow<LocalModelRuntimeStatus> = localEngine.runtimeStatus
    private val _deviceAiCapabilities = MutableStateFlow(
        DeviceAiHardwareProbe.probe(
            context = application,
            modelSizeBytes = settingsRepository.settings.value.localModelSizeBytes.takeIf { it > 0L },
        )
    )
    val deviceAiCapabilities: StateFlow<DeviceAiCapabilities> = _deviceAiCapabilities.asStateFlow()

    init {
        localEngine.refreshFileMetadata()
    }

    private var activeTransport: ObdTransport? = null
    private var pollingJob: Job? = null
    private var transportStateJob: Job? = null
    private var dragSimJob: Job? = null

    val settings: StateFlow<UserSettings> = settingsRepository.settings
    val discoveredDevices: StateFlow<List<ObdDevice>> = scanner.devices
    val isScanning: StateFlow<Boolean> = scanner.isScanning
    val scanStatusMessage: StateFlow<String?> = scanner.statusMessage

    val vehicleProfile: StateFlow<VehicleProfile> = repository.vehicleProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VehicleProfile())

    val manualDocuments: StateFlow<List<ManualDocumentInfo>> = repository.manualDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanHistory: StateFlow<List<ScanHistoryEntity>> = repository.scanHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chatSessions: StateFlow<List<ChatSessionEntity>> = repository.chatSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    val activeMessages: StateFlow<List<UiChatMessage>> = _activeSessionId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentTab = MutableStateFlow(AppTab.SCANNER)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _isCameraOpen = MutableStateFlow(false)
    val isCameraOpen: StateFlow<Boolean> = _isCameraOpen.asStateFlow()

    private val _isDragSuiteOpen = MutableStateFlow(false)
    val isDragSuiteOpen: StateFlow<Boolean> = _isDragSuiteOpen.asStateFlow()

    private val _isDynoOpen = MutableStateFlow(false)
    val isDynoOpen: StateFlow<Boolean> = _isDynoOpen.asStateFlow()

    private val _isFullScanOpen = MutableStateFlow(false)
    val isFullScanOpen: StateFlow<Boolean> = _isFullScanOpen.asStateFlow()

    private val _fullScanReport = MutableStateFlow<com.example.openobd.domain.obd.FullVehicleScanReport?>(null)
    val fullScanReport: StateFlow<com.example.openobd.domain.obd.FullVehicleScanReport?> = _fullScanReport.asStateFlow()

    private val _isAllSensorsOpen = MutableStateFlow(false)
    val isAllSensorsOpen: StateFlow<Boolean> = _isAllSensorsOpen.asStateFlow()

    private val _allSensorsReport = MutableStateFlow<com.example.openobd.domain.obd.AllUnitsSensorReport?>(null)
    val allSensorsReport: StateFlow<com.example.openobd.domain.obd.AllUnitsSensorReport?> = _allSensorsReport.asStateFlow()

    private val _isEcuScreenOpen = MutableStateFlow(false)
    val isEcuScreenOpen: StateFlow<Boolean> = _isEcuScreenOpen.asStateFlow()

    private val _isDpfScreenOpen = MutableStateFlow(false)
    val isDpfScreenOpen: StateFlow<Boolean> = _isDpfScreenOpen.asStateFlow()

    private val _dpfSnapshot = MutableStateFlow<DpfSnapshot?>(null)
    val dpfSnapshot: StateFlow<DpfSnapshot?> = _dpfSnapshot.asStateFlow()

    private val _dpfCleanupReport = MutableStateFlow<DpfCleanupReport?>(null)
    val dpfCleanupReport: StateFlow<DpfCleanupReport?> = _dpfCleanupReport.asStateFlow()

    private val _dpfCleanupSteps = MutableStateFlow<List<DpfCleanupStep>>(emptyList())
    val dpfCleanupSteps: StateFlow<List<DpfCleanupStep>> = _dpfCleanupSteps.asStateFlow()

    private val _isBusyDpf = MutableStateFlow(false)
    val isBusyDpf: StateFlow<Boolean> = _isBusyDpf.asStateFlow()

    private val _isAlertsScreenOpen = MutableStateFlow(false)
    val isAlertsScreenOpen: StateFlow<Boolean> = _isAlertsScreenOpen.asStateFlow()

    private val _activeCustomAlerts = MutableStateFlow<List<TriggeredTelemetryAlert>>(emptyList())
    val activeCustomAlerts: StateFlow<List<TriggeredTelemetryAlert>> = _activeCustomAlerts.asStateFlow()

    // --- Pro Engineering Suite (Screens, CAN/DoIP/KWP, ecu.zip DB, Plugins/PyCLI, 15-Lang i18n) ---
    private val _isProSuiteOpen = MutableStateFlow(false)
    val isProSuiteOpen: StateFlow<Boolean> = _isProSuiteOpen.asStateFlow()

    private val _customScreens = MutableStateFlow<List<CustomParameterScreen>>(
        CustomScreenCodec.decodeScreens(settingsRepository.settings.value.customScreensJson)
    )
    val customScreens: StateFlow<List<CustomParameterScreen>> = _customScreens.asStateFlow()

    private val screenRecorderBuffer = ScreenRecorderBuffer()
    private val _isRecordingScreen = MutableStateFlow(false)
    val isRecordingScreen: StateFlow<Boolean> = _isRecordingScreen.asStateFlow()
    private var activeRecordingScreen: CustomParameterScreen? = null
    private val _recordedFramesCount = MutableStateFlow(0)
    val recordedFramesCount: StateFlow<Int> = _recordedFramesCount.asStateFlow()
    private val _lastScreenRecording = MutableStateFlow<ScreenRecordingSession?>(null)
    val lastScreenRecording: StateFlow<ScreenRecordingSession?> = _lastScreenRecording.asStateFlow()

    private var canSnifferJob: Job? = null
    private val _isSniffingCan = MutableStateFlow(false)
    val isSniffingCan: StateFlow<Boolean> = _isSniffingCan.asStateFlow()
    private val _canFrames = MutableStateFlow<List<CanFrame>>(emptyList())
    val canFrames: StateFlow<List<CanFrame>> = _canFrames.asStateFlow()
    private val _canStats = MutableStateFlow(CanCaptureStats())
    val canStats: StateFlow<CanCaptureStats> = _canStats.asStateFlow()
    private val _doipStatusText = MutableStateFlow("")
    val doipStatusText: StateFlow<String> = _doipStatusText.asStateFlow()
    private val _kwpStatusText = MutableStateFlow("")
    val kwpStatusText: StateFlow<String> = _kwpStatusText.asStateFlow()

    private val _dbDocuments = MutableStateFlow<List<EcuDbDocument>>(emptyList())
    val dbDocuments: StateFlow<List<EcuDbDocument>> = _dbDocuments.asStateFlow()
    private val _dbGraphics = MutableStateFlow<List<ExtractedGraphicAsset>>(emptyList())
    val dbGraphics: StateFlow<List<ExtractedGraphicAsset>> = _dbGraphics.asStateFlow()
    private val _dbStatusText = MutableStateFlow("")
    val dbStatusText: StateFlow<String> = _dbStatusText.asStateFlow()

    private val _plugins = MutableStateFlow<List<DiagnosticPlugin>>(AutomationEngine.builtInPlugins)
    val plugins: StateFlow<List<DiagnosticPlugin>> = _plugins.asStateFlow()
    private val _lastPluginReport = MutableStateFlow<PluginExecutionReport?>(null)
    val lastPluginReport: StateFlow<PluginExecutionReport?> = _lastPluginReport.asStateFlow()
    private val _pyCliLogs = MutableStateFlow<List<PyCliLogLine>>(emptyList())
    val pyCliLogs: StateFlow<List<PyCliLogLine>> = _pyCliLogs.asStateFlow()
    private val _isBusyPro = MutableStateFlow(false)
    val isBusyPro: StateFlow<Boolean> = _isBusyPro.asStateFlow()

    private val _i18nCatalogs = MutableStateFlow<List<LanguageCatalog>>(I18nCatalogEngine.builtInCatalogs)
    val i18nCatalogs: StateFlow<List<LanguageCatalog>> = _i18nCatalogs.asStateFlow()
    private val _activeLanguageCode = MutableStateFlow(settingsRepository.settings.value.selectedLanguageCode)
    val activeLanguageCode: StateFlow<String> = _activeLanguageCode.asStateFlow()

    private val _ecuInfo = MutableStateFlow<EcuDeepInfo?>(null)
    val ecuInfo: StateFlow<EcuDeepInfo?> = _ecuInfo.asStateFlow()

    private val _isReadingEcu = MutableStateFlow(false)
    val isReadingEcu: StateFlow<Boolean> = _isReadingEcu.asStateFlow()

    private val _cleanupReport = MutableStateFlow<DtcCleanupReport?>(null)
    val cleanupReport: StateFlow<DtcCleanupReport?> = _cleanupReport.asStateFlow()

    private val _cleanupProgress = MutableStateFlow<List<DtcCleanupStep>>(emptyList())
    val cleanupProgress: StateFlow<List<DtcCleanupStep>> = _cleanupProgress.asStateFlow()

    private val _lockState = MutableStateFlow(VehicleLockState())
    val lockState: StateFlow<VehicleLockState> = _lockState.asStateFlow()

    private val _isTerminalOpen = MutableStateFlow(false)
    val isTerminalOpen: StateFlow<Boolean> = _isTerminalOpen.asStateFlow()

    private val _terminalInitialFlashTab = MutableStateFlow(false)
    val terminalInitialFlashTab: StateFlow<Boolean> = _terminalInitialFlashTab.asStateFlow()

    private val terminalIdSeq = AtomicLong(1L)
    private val _terminalEntries = MutableStateFlow<List<TerminalLogEntry>>(emptyList())
    val terminalEntries: StateFlow<List<TerminalLogEntry>> = _terminalEntries.asStateFlow()

    private val _terminalHistory = MutableStateFlow<List<String>>(emptyList())
    val terminalHistory: StateFlow<List<String>> = _terminalHistory.asStateFlow()

    private val _isPollingPausedForTerminal = MutableStateFlow(false)
    val isPollingPausedForTerminal: StateFlow<Boolean> = _isPollingPausedForTerminal.asStateFlow()

    private val _isRunningTerminalCommand = MutableStateFlow(false)
    val isRunningTerminalCommand: StateFlow<Boolean> = _isRunningTerminalCommand.asStateFlow()

    private val _flashState = MutableStateFlow(FlashWorkbenchState())
    val flashState: StateFlow<FlashWorkbenchState> = _flashState.asStateFlow()

    val gpsStatus: StateFlow<GpsTrackerStatus> = gpsTracker.status

    val savedDragRuns: StateFlow<List<SavedDragRun>> = repository.dragRuns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _dragState = MutableStateFlow(dragEngine.current())
    val dragState: StateFlow<DragRunSnapshot> = _dragState.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionUiState())
    val connectionState: StateFlow<ConnectionUiState> = _connectionState.asStateFlow()

    private val _snapshot = MutableStateFlow<VehicleHealthSnapshot?>(null)
    val snapshot: StateFlow<VehicleHealthSnapshot?> = _snapshot.asStateFlow()

    private val _trendSummary = MutableStateFlow<TelemetryTrendSummary?>(null)
    val trendSummary: StateFlow<TelemetryTrendSummary?> = _trendSummary.asStateFlow()

    private val _anomalies = MutableStateFlow<List<AnomalyAlert>>(emptyList())
    val anomalies: StateFlow<List<AnomalyAlert>> = _anomalies.asStateFlow()

    private val _sessionPeaks = MutableStateFlow<Map<TelemetryMetric, Double>>(emptyMap())
    val sessionPeaks: StateFlow<Map<TelemetryMetric, Double>> = _sessionPeaks.asStateFlow()

    private val _fuelEconomy = MutableStateFlow(FuelEconomySnapshot())
    val fuelEconomy: StateFlow<FuelEconomySnapshot> = _fuelEconomy.asStateFlow()

    private val _rollingTrends = MutableStateFlow<List<RollingTrendPoint>>(emptyList())
    val rollingTrends: StateFlow<List<RollingTrendPoint>> = _rollingTrends.asStateFlow()

    private val _livePowerSamples = MutableStateFlow<List<com.example.openobd.domain.dyno.LivePowerSample>>(emptyList())
    val livePowerSamples: StateFlow<List<com.example.openobd.domain.dyno.LivePowerSample>> = _livePowerSamples.asStateFlow()

    private val _livePowerPeak = MutableStateFlow(com.example.openobd.domain.dyno.LivePowerPeakSummary())
    val livePowerPeak: StateFlow<com.example.openobd.domain.dyno.LivePowerPeakSummary> = _livePowerPeak.asStateFlow()

    private val _livePowerFuelProfile = MutableStateFlow(com.example.openobd.domain.dyno.PowerFuelProfile.GASOLINE)
    val livePowerFuelProfile: StateFlow<com.example.openobd.domain.dyno.PowerFuelProfile> = _livePowerFuelProfile.asStateFlow()

    private val _livePowerMode = MutableStateFlow(com.example.openobd.domain.dyno.PowerEstimationMode.MAF_RPM)
    val livePowerMode: StateFlow<com.example.openobd.domain.dyno.PowerEstimationMode> = _livePowerMode.asStateFlow()

    private val _sessionSampleCount = MutableStateFlow(0)
    val sessionSampleCount: StateFlow<Int> = _sessionSampleCount.asStateFlow()

    private val _dtcs = MutableStateFlow<List<DtcRecord>>(emptyList())
    val dtcs: StateFlow<List<DtcRecord>> = _dtcs.asStateFlow()

    private val _isBusyDtc = MutableStateFlow(false)
    val isBusyDtc: StateFlow<Boolean> = _isBusyDtc.asStateFlow()

    private val _aiState = MutableStateFlow(
        AiUiState(
            activeBackend = aiRouter.resolveActiveBackend(),
            checkOfficialSources = settingsRepository.settings.value.checkOfficialSourcesDefault,
            searchManuals = settingsRepository.settings.value.searchManualsDefault,
        )
    )
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _manualImportStatus = MutableStateFlow<String?>(null)
    val manualImportStatus: StateFlow<String?> = _manualImportStatus.asStateFlow()

    private val _manualSearchResults = MutableStateFlow<List<ManualCitation>>(emptyList())
    val manualSearchResults: StateFlow<List<ManualCitation>> = _manualSearchResults.asStateFlow()

    private val _modelImportStatus = MutableStateFlow<String?>(null)
    val modelImportStatus: StateFlow<String?> = _modelImportStatus.asStateFlow()

    private val _cloudTestStatus = MutableStateFlow<String?>(null)
    val cloudTestStatus: StateFlow<String?> = _cloudTestStatus.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessages = _uiMessages.asSharedFlow()

    init {
        viewModelScope.launch {
            protocolEngine.initStepLog.collect { log ->
                _connectionState.value = _connectionState.value.copy(initLog = log)
            }
        }
        viewModelScope.launch {
            protocolEngine.lastRawFrame.collect { frame ->
                _connectionState.value = _connectionState.value.copy(lastRawFrame = frame)
            }
        }
        viewModelScope.launch {
            settings.collect {
                _aiState.value = _aiState.value.copy(activeBackend = aiRouter.resolveActiveBackend())
            }
        }
        viewModelScope.launch {
            gpsTracker.status.collect { st ->
                val fix = st.latestFix ?: return@collect
                if (dragSimJob?.isActive == true) return@collect
                val prevState = _dragState.value.state
                val updated = dragEngine.ingest(fix.timestampMs, _snapshot.value, fix)
                _dragState.value = updated
                if (prevState == DragRunState.RUNNING && updated.state == DragRunState.FINISHED) {
                    persistCompletedDragRun(updated)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
        if (tab == AppTab.AI_MECHANIC) {
            _aiState.value = _aiState.value.copy(activeBackend = aiRouter.resolveActiveBackend())
        }
    }

    fun startScan() = scanner.startScan()
    fun stopScan() = scanner.stopScan()

    fun addAndConnectWifi(host: String, portText: String) {
        val port = portText.toIntOrNull() ?: WifiObdTransport.DEFAULT_PORT
        settingsRepository.setWifiEndpoint(host, port)
        val device = scanner.addWifiEndpoint(host, port)
        connectToDevice(device)
    }

    fun startSimulator(scenario: SimulatorScenario = _connectionState.value.simulatorScenario) {
        _connectionState.value = _connectionState.value.copy(simulatorScenario = scenario)
        connectToDevice(scanner.getSimulatorDevice())
    }

    fun setSimulatorScenario(scenario: SimulatorScenario) {
        _connectionState.value = _connectionState.value.copy(simulatorScenario = scenario)
        anomalyDetector.reset()
        rollingTrendBuffer.reset()
        _rollingTrends.value = emptyList()
        livePowerBuffer.reset()
        _livePowerSamples.value = emptyList()
        _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerPeakSummary()
        sessionLogBuffer.reset()
        _sessionSampleCount.value = 0
        fuelEconomyEngine.reset()
        _fuelEconomy.value = FuelEconomySnapshot()
        _sessionPeaks.value = emptyMap()
        _dpfSnapshot.value = null
        _dpfCleanupReport.value = null
        _dpfCleanupSteps.value = emptyList()
        anomalyDetector.setSimulatedRuntimeOverride(
            if (scenario == SimulatorScenario.THERMOSTAT_STUCK) 9L * 60L * 1000L else null
        )
        if (_connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR &&
            _connectionState.value.state == ConnectionState.CONNECTED
        ) {
            viewModelScope.launch {
                refreshDtcs(saveToHistory = false)
                if (scenario == SimulatorScenario.DIESEL_DPF_HIGH_SOOT) {
                    refreshDpfStatus(silent = true)
                }
            }
        }
    }

    fun connectToDevice(device: ObdDevice) {
        scanner.stopScan()
        disconnectInternal()

        val transport: ObdTransport = when (device.transportType) {
            TransportType.BLE -> BleObdTransport(scanner.bluetoothAdapter, device, getApplication())
            TransportType.SPP -> SppObdTransport(scanner.bluetoothAdapter, device)
            TransportType.WIFI -> {
                val parts = device.address.split(":")
                val host = parts.getOrNull(0) ?: settings.value.wifiHost
                val port = parts.getOrNull(1)?.toIntOrNull() ?: settings.value.wifiPort
                WifiObdTransport(device, host, port)
            }
            TransportType.SIMULATOR -> SimulatedElm327Transport(
                device = device,
                scenarioProvider = { _connectionState.value.simulatorScenario },
            )
        }

        activeTransport = transport
        anomalyDetector.reset()
        rollingTrendBuffer.reset()
        _rollingTrends.value = emptyList()
        livePowerBuffer.reset()
        _livePowerSamples.value = emptyList()
        _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerPeakSummary()
        sessionLogBuffer.reset()
        _sessionSampleCount.value = 0
        fuelEconomyEngine.reset()
        _fuelEconomy.value = FuelEconomySnapshot()
        _sessionPeaks.value = emptyMap()
        _dpfSnapshot.value = null
        _dpfCleanupReport.value = null
        _dpfCleanupSteps.value = emptyList()
        if (device.transportType == TransportType.SIMULATOR &&
            _connectionState.value.simulatorScenario == SimulatorScenario.THERMOSTAT_STUCK
        ) {
            anomalyDetector.setSimulatedRuntimeOverride(9L * 60L * 1000L)
        }

        _connectionState.value = _connectionState.value.copy(
            activeDevice = device,
            state = ConnectionState.CONNECTING,
            errorMessage = null,
            initReport = null,
            initLog = emptyList(),
        )

        transportStateJob = viewModelScope.launch {
            transport.connectionState.collect { st ->
                if (st == ConnectionState.DISCONNECTED && _connectionState.value.state == ConnectionState.CONNECTED) {
                    _connectionState.value = _connectionState.value.copy(state = ConnectionState.DISCONNECTED)
                }
            }
        }

        viewModelScope.launch {
            try {
                transport.connect()
                _connectionState.value = _connectionState.value.copy(state = ConnectionState.INITIALIZING)
                protocolEngine.attachTransport(transport)
                val report = protocolEngine.initialize()
                _connectionState.value = _connectionState.value.copy(
                    state = ConnectionState.CONNECTED,
                    initReport = report,
                )
                _currentTab.value = AppTab.DASHBOARD
                _lockState.value = _lockState.value.copy(
                    bodyCapability = if (device.transportType == TransportType.SIMULATOR) EcuLockCapability.SIMULATED else EcuLockCapability.NOT_PROBED,
                    doorsLocked = null,
                    lastActionMessage = null,
                )
                refreshDtcs(saveToHistory = false)
                scanDeepEcuInfo(autoSyncProfile = true)
                startPolling(report.supportedPids)
                _uiMessages.tryEmit("Connected to ${device.name}")
            } catch (t: Throwable) {
                disconnectInternal()
                val msg = t.localizedMessage ?: "Connection failed"
                _connectionState.value = _connectionState.value.copy(
                    state = ConnectionState.ERROR,
                    errorMessage = msg,
                )
                _uiMessages.tryEmit("Connection failed: $msg")
            }
        }
    }

    fun disconnect() {
        disconnectInternal()
        _ecuInfo.value = null
        _dpfSnapshot.value = null
        _dpfCleanupReport.value = null
        _dpfCleanupSteps.value = emptyList()
        _cleanupReport.value = null
        _cleanupProgress.value = emptyList()
        _lockState.value = VehicleLockState()
        _connectionState.value = _connectionState.value.copy(
            activeDevice = null,
            state = ConnectionState.DISCONNECTED,
            initReport = null,
        )
        _uiMessages.tryEmit("Disconnected from adapter")
    }

    private fun disconnectInternal() {
        canSnifferJob?.cancel()
        canSnifferJob = null
        _isSniffingCan.value = false
        telemetryAlertEvaluator.reset()
        _activeCustomAlerts.value = emptyList()
        pollingJob?.cancel()
        pollingJob = null
        transportStateJob?.cancel()
        transportStateJob = null
        val t = activeTransport
        activeTransport = null
        protocolEngine.detachTransport()
        if (t != null) {
            viewModelScope.launch(Dispatchers.IO) { runCatching { t.disconnect() } }
        }
    }

    private fun startPolling(supportedPids: Set<Int>) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch(Dispatchers.IO) {
            val isSim = activeTransport?.device?.transportType == TransportType.SIMULATOR
            while (isActive && _connectionState.value.state == ConnectionState.CONNECTED) {
                if (_isPollingPausedForTerminal.value) {
                    delay(300L)
                    continue
                }
                val snap = protocolEngine.pollSnapshot(supportedPids)
                val alerts = anomalyDetector.ingest(snap)
                _snapshot.value = snap
                _anomalies.value = alerts
                _trendSummary.value = anomalyDetector.buildTrendSummary()
                _rollingTrends.value = rollingTrendBuffer.ingest(snap)
                val nextPower = livePowerBuffer.ingest(
                    snapshot = snap,
                    config = settings.value.dynoConfig,
                    fuelProfile = _livePowerFuelProfile.value,
                    mode = _livePowerMode.value,
                )
                _livePowerSamples.value = nextPower
                _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerEstimator.computePeaks(nextPower)
                _sessionSampleCount.value = sessionLogBuffer.ingest(snap)
                _fuelEconomy.value = fuelEconomyEngine.ingest(snap)
                _sessionPeaks.value = updateSessionPeaks(_sessionPeaks.value, snap)
                val alertCfg = settings.value.alertConfig
                val triggered = telemetryAlertEvaluator.evaluate(snap, alertCfg)
                _activeCustomAlerts.value = triggered
                triggered.firstOrNull { it.shouldPlayAudio || it.shouldVibrate }?.let { hit ->
                    alertNotifier.notifyAlert(
                        toneStyle = hit.rule.toneStyle,
                        audioEnabled = hit.shouldPlayAudio,
                        hapticEnabled = hit.shouldVibrate,
                        scope = viewModelScope,
                    )
                }
                if (_isRecordingScreen.value) {
                    activeRecordingScreen?.let { scr ->
                        val values = mutableMapOf<String, Double>()
                        scr.parameters.forEach { p ->
                            p.resolveFromSnapshot(snap)?.let { v -> values[p.name] = v }
                        }
                        _recordedFramesCount.value = screenRecorderBuffer.recordFrame(scr.id, values)
                    }
                }
                if (dragSimJob?.isActive != true) {
                    val prevDragState = _dragState.value.state
                    val nextDrag = dragEngine.ingest(snap.timestampMs, snap, gpsTracker.status.value.latestFix)
                    _dragState.value = nextDrag
                    if (prevDragState == DragRunState.RUNNING && nextDrag.state == DragRunState.FINISHED) {
                        persistCompletedDragRun(nextDrag)
                    }
                }
                delay(if (isSim) 750L else 380L)
            }
        }
    }

    fun refreshDtcs(saveToHistory: Boolean = true) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        viewModelScope.launch {
            _isBusyDtc.value = true
            try {
                val list = withContext(Dispatchers.IO) { protocolEngine.readAllDtcs() }
                _dtcs.value = list
                if (saveToHistory) {
                    saveCurrentScanToHistory()
                    _uiMessages.tryEmit("Scanned & saved ${list.size} DTC(s) to History")
                }
            } finally {
                _isBusyDtc.value = false
            }
        }
    }

    fun openEcuScreen() { _isEcuScreenOpen.value = true }
    fun closeEcuScreen() { _isEcuScreenOpen.value = false }

    // --- Custom Audio/Visual Alert Thresholds ---
    fun openAlertsScreen() { _isAlertsScreenOpen.value = true }
    fun closeAlertsScreen() { _isAlertsScreenOpen.value = false }

    fun updateAlertConfig(config: TelemetryAlertConfig) {
        settingsRepository.updateAlertConfig(config)
        telemetryAlertEvaluator.reset()
        _snapshot.value?.let { snap ->
            _activeCustomAlerts.value = telemetryAlertEvaluator.evaluate(snap, config)
        }
    }

    fun toggleAlertsMasterMute() {
        val current = settings.value.alertConfig
        updateAlertConfig(current.copy(masterMute = !current.masterMute))
    }

    fun testAlertRule(rule: TelemetryAlertRule) {
        alertNotifier.notifyAlert(
            toneStyle = rule.toneStyle,
            audioEnabled = rule.audioEnabled,
            hapticEnabled = rule.hapticEnabled,
            scope = viewModelScope,
        )
        _uiMessages.tryEmit("Testing alert: ${rule.label} (${rule.toneStyle.label})")
    }

    // --- Pro Engineering Suite Controls ---
    fun openProSuite() {
        _isProSuiteOpen.value = true
        viewModelScope.launch(Dispatchers.IO) {
            val (docs, graphics) = EcuDatabaseEngine.loadStoredDatabase(getApplication())
            _dbDocuments.value = docs
            _dbGraphics.value = graphics
        }
    }

    fun closeProSuite() {
        _isProSuiteOpen.value = false
    }

    fun saveCustomScreens(screens: List<CustomParameterScreen>) {
        _customScreens.value = screens
        settingsRepository.saveCustomScreensJson(CustomScreenCodec.encodeScreens(screens))
        _uiMessages.tryEmit("Saved ${screens.size} custom ECU screen(s)")
    }

    fun startScreenRecording(screen: CustomParameterScreen) {
        activeRecordingScreen = screen
        screenRecorderBuffer.start(screen.title)
        _recordedFramesCount.value = 0
        _isRecordingScreen.value = true
        _uiMessages.tryEmit("Recording frames for ${screen.title}")
    }

    fun stopScreenRecording() {
        _isRecordingScreen.value = false
        _lastScreenRecording.value = screenRecorderBuffer.snapshot()
        _uiMessages.tryEmit("Stopped recording (${screenRecorderBuffer.frameCount()} frames)")
    }

    fun exportScreenRecordingUri(asJson: Boolean): Pair<Uri, String>? {
        val session = if (_isRecordingScreen.value) screenRecorderBuffer.snapshot() else _lastScreenRecording.value ?: screenRecorderBuffer.snapshot()
        if (session.frames.isEmpty()) {
            _uiMessages.tryEmit("No recorded screen frames to export yet.")
            return null
        }
        val ext = if (asJson) "json" else "csv"
        val content = if (asJson) session.toJson() else session.toCsv()
        return writeExportCacheFile("screen_recording_${System.currentTimeMillis()}.$ext", content)
    }

    fun probeProCommand(rawCmd: String) {
        openTerminal(startOnFlashTab = false)
        executeTerminalCommand(rawCmd)
    }

    fun toggleCanSniffer(filterId: String) {
        if (_isSniffingCan.value) {
            canSnifferJob?.cancel()
            canSnifferJob = null
            _isSniffingCan.value = false
            return
        }
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
        val startMs = System.currentTimeMillis()
        _isSniffingCan.value = true
        canSnifferJob = viewModelScope.launch(Dispatchers.IO) {
            val latestById = mutableMapOf<String, CanFrame>()
            var total = _canFrames.value.size
            try {
                while (isActive && _isSniffingCan.value && _connectionState.value.state == ConnectionState.CONNECTED) {
                    val sampleLine = if (isSim) {
                        val snap = _snapshot.value
                        val rpmRaw = ((snap?.rpm ?: 850.0) * 4.0).toInt().coerceIn(0, 0xFFFF)
                        val spdRaw = (snap?.speedKmh ?: 0.0).toInt().coerceIn(0, 0xFF)
                        val ectRaw = ((snap?.coolantTempC ?: 88.0) + 40.0).toInt().coerceIn(0, 0xFF)
                        val pick = total % 4
                        when (pick) {
                            0 -> "7E804410C%04X000000".format(rpmRaw)
                            1 -> "7E803410D%02X00000000".format(spdRaw)
                            2 -> "7E8034105%02X00000000".format(ectRaw)
                            else -> "7C80462F01001000000"
                        }
                    } else {
                        val resp = protocolEngine.executeTerminalCommand("ATMA").second
                        resp.lines().firstOrNull { it.trim().length >= 5 }.orEmpty()
                    }
                    val parsed = CanFrameParser.parseMonitorLine(sampleLine, latestById)
                    if (parsed != null) {
                        val f = filterId.trim().uppercase()
                        latestById[parsed.arbId] = parsed
                        if (f.isEmpty() || parsed.arbId.contains(f)) {
                            total++
                            val updated = (_canFrames.value + parsed).takeLast(180)
                            _canFrames.value = updated
                            val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000.0).coerceAtLeast(0.25)
                            _canStats.value = CanCaptureStats(
                                totalFrames = total,
                                uniqueIds = latestById.size,
                                framesPerSec = total / elapsedSec,
                            )
                        }
                    }
                    delay(if (isSim) 240L else 120L)
                }
            } finally {
                _isSniffingCan.value = false
            }
        }
    }

    fun clearCanFrames() {
        _canFrames.value = emptyList()
        _canStats.value = CanCaptureStats()
    }

    fun exportCanFramesUri(asJson: Boolean): Pair<Uri, String>? {
        val list = _canFrames.value
        if (list.isEmpty()) {
            _uiMessages.tryEmit("No CAN frames captured yet.")
            return null
        }
        val ext = if (asJson) "json" else "csv"
        val content = if (asJson) CanFrameParser.exportFramesJson(list) else CanFrameParser.exportFramesCsv(list)
        return writeExportCacheFile("can_capture_${System.currentTimeMillis()}.$ext", content)
    }

    fun probeDoipUdp(targetIp: String) {
        viewModelScope.launch {
            _doipStatusText.value = "Sending UDP 13400 Vehicle ID request to $targetIp…"
            val (_, msg) = DoipProtocolHelper.discoverGateway(targetIp)
            _doipStatusText.value = msg
        }
    }

    fun probeDoipTcp(targetIp: String, sourceAddrHex: String) {
        viewModelScope.launch {
            val sa = sourceAddrHex.toIntOrNull(16) ?: 0x0E80
            _doipStatusText.value = "Opening TCP 13400 routing activation to $targetIp…"
            val (_, msg) = DoipProtocolHelper.testTcpRoutingActivation(targetIp, sourceAddress = sa)
            _doipStatusText.value = msg
        }
    }

    fun runKwp2000Init(mode: Kwp2000Helper.InitMode, ecuAddr: String) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or Simulator first.")
            return
        }
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            try {
                val cmds = Kwp2000Helper.buildSetupCommands(mode, ecuAddr)
                val log = withContext(Dispatchers.IO) {
                    val entries = mutableListOf<String>()
                    for (cmd in cmds) {
                        val (_, rx) = protocolEngine.executeTerminalCommand(cmd)
                        entries.add("$cmd→${rx.trim().take(16)}")
                    }
                    entries.joinToString(" | ")
                }
                _kwpStatusText.value = log
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
            }
        }
    }

    fun importEcuDatabaseUri(uri: Uri) {
        viewModelScope.launch {
            _dbStatusText.value = "Reading archive & converting XML → JSON…"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = getApplication<Application>().contentResolver
                    val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "ecu.zip"
                    val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("Empty file")
                    EcuDatabaseEngine.importArchiveOrXml(getApplication(), bytes, name)
                }
            }
            result.onSuccess { res ->
                val (docs, graphics) = withContext(Dispatchers.IO) { EcuDatabaseEngine.loadStoredDatabase(getApplication()) }
                _dbDocuments.value = docs
                _dbGraphics.value = graphics
                _dbStatusText.value = "Imported ${res.documents.size} ECU(s), ${res.jsonFilesSaved.size} JSON saved, ${res.graphicsExtracted.size} graphic(s) extracted."
            }.onFailure { err ->
                _dbStatusText.value = "Import failed: ${err.message}"
            }
        }
    }

    fun loadSampleEcuZip() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val bytes = EcuDatabaseEngine.buildSampleEcuZipBytes()
                EcuDatabaseEngine.importArchiveOrXml(getApplication(), bytes, "sample_ecu.zip")
            }
            val (docs, graphics) = withContext(Dispatchers.IO) { EcuDatabaseEngine.loadStoredDatabase(getApplication()) }
            _dbDocuments.value = docs
            _dbGraphics.value = graphics
            _dbStatusText.value = "Loaded sample_ecu.zip: ${res.documents.size} ECU XML→JSON, ${res.graphicsExtracted.size} PNG graphic extracted."
        }
    }

    private fun buildScriptBridge(): ObdScriptBridge = object : ObdScriptBridge {
        override suspend fun sendCommand(hexOrAt: String): String {
            if (_connectionState.value.state != ConnectionState.CONNECTED) return "ERROR: NOT CONNECTED"
            return protocolEngine.executeTerminalCommand(hexOrAt).second.trim()
        }

        override suspend fun readDtcsSummary(): String {
            if (_connectionState.value.state != ConnectionState.CONNECTED) return "ERROR: NOT CONNECTED"
            val list = protocolEngine.readAllDtcs()
            _dtcs.value = list
            return if (list.isEmpty()) "0 DTCs" else list.joinToString(", ") { it.code }
        }

        override suspend fun clearDtcsGuarded(): String {
            if (_lockState.value.dtcClearLocked) return "BLOCKED: DTC Clear Lock is ON"
            if (_connectionState.value.state != ConnectionState.CONNECTED) return "ERROR: NOT CONNECTED"
            val (rep, after, _) = protocolEngine.performFullDtcCleanupAndSync(clearLocked = false) {}
            _dtcs.value = after
            return rep.summary
        }

        override suspend fun readEcuInfoSummary(): String {
            val info = _ecuInfo.value
            return info?.vinInfo?.let { "${it.shortSummary} (${it.vin})" }
                ?: info?.protocolName
                ?: "No ECU info yet"
        }
    }

    fun runDiagnosticPlugin(plugin: DiagnosticPlugin) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or Simulator first.")
            return
        }
        if (_isBusyPro.value) return
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _isBusyPro.value = true
            try {
                delay(120L)
                val report = withContext(Dispatchers.IO) {
                    AutomationEngine.runPlugin(plugin, buildScriptBridge())
                }
                _lastPluginReport.value = report
                _uiMessages.tryEmit("Plugin complete: ${report.passedCount}/${report.results.size} passed")
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
                _isBusyPro.value = false
            }
        }
    }

    fun importPluginJson(rawJson: String) {
        AutomationEngine.parsePluginJson(rawJson)
            .onSuccess { plugin ->
                _plugins.value = _plugins.value.filterNot { it.id == plugin.id } + plugin
                _uiMessages.tryEmit("Imported plugin: ${plugin.name}")
            }
            .onFailure { err ->
                _uiMessages.tryEmit("Invalid plugin JSON: ${err.message}")
            }
    }

    fun runPyCliScript(script: String) {
        if (_isBusyPro.value) return
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _isBusyPro.value = true
            try {
                val echoed = PyCliLogLine("> ${script.lines().firstOrNull().orEmpty()}", isInput = true)
                val out = withContext(Dispatchers.IO) {
                    AutomationEngine.executePyScript(script, buildScriptBridge())
                }
                _pyCliLogs.value = (_pyCliLogs.value + echoed + out).takeLast(100)
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
                _isBusyPro.value = false
            }
        }
    }

    fun clearPyCliLogs() { _pyCliLogs.value = emptyList() }

    fun selectLanguageCode(code: String) {
        _activeLanguageCode.value = code
        settingsRepository.setLanguageCode(code)
    }

    fun importPoCatalogUri(uri: Uri) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = getApplication<Application>().contentResolver
                    val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "custom.po"
                    val text = cr.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                    val entries = I18nCatalogEngine.parsePoCatalog(text)
                    val code = name.substringBeforeLast(".").take(5).lowercase().ifBlank { "custom" }
                    LanguageCatalog(code, code.uppercase(), "Imported ($name)", entries = entries)
                }
            }
            imported.onSuccess { cat ->
                _i18nCatalogs.value = _i18nCatalogs.value.filterNot { it.code == cat.code } + cat
                selectLanguageCode(cat.code)
                _uiMessages.tryEmit("Imported ${cat.entries.size} translation strings from .po")
            }.onFailure { err ->
                _uiMessages.tryEmit("Failed to parse .po file: ${err.message}")
            }
        }
    }

    fun exportActivePoCatalogUri(): Pair<Uri, String>? {
        val cat = _i18nCatalogs.value.firstOrNull { it.code == _activeLanguageCode.value }
            ?: I18nCatalogEngine.byCode(_activeLanguageCode.value)
        val poText = I18nCatalogEngine.exportPoCatalog(cat)
        return writeExportCacheFile("openobd_${cat.code}.po", poText)
    }

    private fun writeExportCacheFile(fileName: String, content: String): Pair<Uri, String>? {
        return runCatching {
            val dir = File(getApplication<Application>().cacheDir, "telemetry_exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(getApplication(), "${getApplication<Application>().packageName}.fileprovider", file)
            uri to fileName
        }.getOrNull()
    }

    // --- Diesel DPF Diagnostics, Soot Monitoring & Service Regeneration ---
    fun openDpfScreen() {
        _isEcuScreenOpen.value = false
        _isDpfScreenOpen.value = true
        if (_connectionState.value.state == ConnectionState.CONNECTED && !_isBusyDpf.value) {
            refreshDpfStatus(silent = true)
        }
    }

    fun closeDpfScreen() {
        _isDpfScreenOpen.value = false
    }

    fun refreshDpfStatus(silent: Boolean = false) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            if (!silent) _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        if (_isBusyDpf.value) return
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _isBusyDpf.value = true
            try {
                delay(140L)
                val info = _ecuInfo.value
                val snap = withContext(Dispatchers.IO) {
                    protocolEngine.readDpfSnapshot(
                        knownFuelTypeLabel = info?.fuelTypeLabel,
                        knownCompressionIgnition = info?.milReadiness?.compressionIgnition == true,
                    )
                }
                _dpfSnapshot.value = snap
                if (!silent) {
                    val sootText = snap.sootLoadPct?.let { "${it.toInt()}% soot" } ?: snap.healthLevel.label
                    _uiMessages.tryEmit(
                        if (snap.supported) "DPF updated — $sootText (${snap.healthLevel.label})"
                        else "No DPF / particulate filter detected on this vehicle"
                    )
                }
            } catch (t: Throwable) {
                if (!silent) {
                    _uiMessages.tryEmit("DPF scan failed: ${t.localizedMessage ?: "adapter error"}")
                }
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
                _isBusyDpf.value = false
            }
        }
    }

    fun startDpfRegeneration() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        if (_isBusyDpf.value) return
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _isBusyDpf.value = true
            _dpfCleanupReport.value = null
            _dpfCleanupSteps.value = emptyList()
            try {
                delay(160L)
                val liveSnap = _snapshot.value
                val report = withContext(Dispatchers.IO) {
                    protocolEngine.executeDpfRegeneration(
                        settingsLocked = _lockState.value.ecuSettingsLocked,
                        coolantTempC = liveSnap?.coolantTempC,
                        speedKmh = liveSnap?.speedKmh,
                        batteryVoltageV = liveSnap?.voltageV,
                        activeDtcs = _dtcs.value,
                        onStepProgress = { steps, dpf ->
                            _dpfCleanupSteps.value = steps
                            if (dpf != null) _dpfSnapshot.value = dpf
                        },
                    )
                }
                _dpfCleanupReport.value = report
                // Sync DTCs & live telemetry after cleanup so cleared P2463/P2002 disappear immediately
                val updatedDtcs = withContext(Dispatchers.IO) { protocolEngine.readAllDtcs() }
                _dtcs.value = updatedDtcs
                val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                val freshSnap = withContext(Dispatchers.IO) { protocolEngine.pollSnapshot(supported) }
                _snapshot.value = freshSnap
                _uiMessages.tryEmit(report.summary)
            } catch (t: Throwable) {
                _uiMessages.tryEmit("DPF regen error: ${t.localizedMessage ?: "adapter error"}")
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
                _isBusyDpf.value = false
            }
        }
    }

    fun resetDpfAdaptation() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        if (_lockState.value.ecuSettingsLocked) {
            _uiMessages.tryEmit("ECU Settings Safety Lock is ON — unlock it in ECU Controls first.")
            return
        }
        if (_isBusyDpf.value) return
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _isBusyDpf.value = true
            var ok = false
            try {
                delay(140L)
                val (success, msg) = withContext(Dispatchers.IO) {
                    protocolEngine.executeDpfAdaptationReset()
                }
                ok = success
                _uiMessages.tryEmit(msg)
            } catch (t: Throwable) {
                _uiMessages.tryEmit("DPF reset failed: ${t.localizedMessage ?: "adapter error"}")
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
                _isBusyDpf.value = false
            }
            if (ok) {
                refreshDpfStatus(silent = true)
            }
        }
    }

    // --- Automated Full-Vehicle Multi-ECU DTC Scan ---
    fun openFullScanScreen() {
        _isEcuScreenOpen.value = false
        _isFullScanOpen.value = true
    }

    fun closeFullScanScreen() {
        _isFullScanOpen.value = false
    }

    fun startFullVehicleScan() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        if (_fullScanReport.value?.isScanning == true) return
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _isBusyDtc.value = true
            try {
                delay(180L) // allow active poll frame to drain cleanly
                val vehicleLabel = vehicleProfile.value.displayTitle()
                val protocol = _ecuInfo.value?.protocolName
                    ?: _connectionState.value.initReport?.protocolDescription
                    ?: "AUTO"
                val report = withContext(Dispatchers.IO) {
                    protocolEngine.runFullVehicleDtcScan(
                        vehicleLabel = vehicleLabel,
                        protocolName = protocol,
                        onProgress = { progress ->
                            _fullScanReport.value = progress
                        },
                    )
                }
                _fullScanReport.value = report
                // Sync ECM DTCs back to main dashboard list too
                val ecmDtcs = report.modules
                    .firstOrNull { it.module.id == "ECM" }
                    ?.findings
                    ?.map { it.dtc }
                    .orEmpty()
                _dtcs.value = ecmDtcs
                _uiMessages.tryEmit("Full scan complete: ${report.allFindings.size} fault(s) across ${report.respondingCount} ECUs")
            } catch (t: Throwable) {
                _fullScanReport.value = _fullScanReport.value?.copy(isScanning = false)
                _uiMessages.tryEmit("Full scan failed: ${t.localizedMessage ?: "adapter error"}")
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
                _isBusyDtc.value = false
            }
        }
    }

    fun logFullScanToHistory() {
        val report = _fullScanReport.value ?: return
        if (report.isScanning || report.isLoggedToHistory) return
        viewModelScope.launch {
            val allDtcs = report.allFindings.map { finding ->
                finding.dtc.copy(
                    system = "[${finding.moduleId} · ${finding.severity.label}] ${finding.dtc.system}",
                )
            }
            repository.saveScanSnapshot(
                vehicleLabel = report.vehicleLabel,
                adapterName = _connectionState.value.activeDevice?.name ?: "Disconnected",
                dtcs = allDtcs,
                anomalies = _anomalies.value,
                trends = _trendSummary.value,
                unitSystem = settings.value.unitSystem,
            )
            _fullScanReport.value = report.copy(isLoggedToHistory = true)
            _uiMessages.tryEmit("Full-vehicle scan (${report.allFindings.size} DTCs) saved to history")
        }
    }

    // --- All-Units Comprehensive Sensor Discovery & Decoder ---
    fun openAllSensorsScreen() {
        _isEcuScreenOpen.value = false
        _isAllSensorsOpen.value = true
    }

    fun closeAllSensorsScreen() {
        _isAllSensorsOpen.value = false
    }

    fun startAllSensorsScan() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        if (_allSensorsReport.value?.isScanning == true) return
        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            try {
                delay(180L) // let active polling frame drain cleanly
                val vehicleLabel = vehicleProfile.value.displayTitle()
                val protocol = _ecuInfo.value?.protocolName
                    ?: _connectionState.value.initReport?.protocolDescription
                    ?: "AUTO"
                val report = withContext(Dispatchers.IO) {
                    protocolEngine.scanAllUnitsAndSensors(
                        vehicleLabel = vehicleLabel,
                        protocolName = protocol,
                        unitSystem = settings.value.unitSystem,
                        onProgress = { progress ->
                            _allSensorsReport.value = progress
                        },
                    )
                }
                _allSensorsReport.value = report
                _uiMessages.tryEmit(
                    "Sensor scan complete: ${report.decodedSensors.size} decoded · ${report.undecodedSensors.size} undecoded across ${report.respondingUnits.size} units"
                )
            } catch (t: Throwable) {
                _allSensorsReport.value = _allSensorsReport.value?.copy(isScanning = false)
                _uiMessages.tryEmit("Sensor scan failed: ${t.localizedMessage ?: "bus error"}")
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
            }
        }
    }

    fun exportAllSensorsReportUri(asJson: Boolean): Pair<Uri, String>? {
        val report = _allSensorsReport.value
        if (report == null || report.sensors.isEmpty()) {
            _uiMessages.tryEmit("Run a sensor scan first before exporting.")
            return null
        }
        val ext = if (asJson) "json" else "csv"
        val content = if (asJson) report.buildExportJson() else report.buildExportCsv()
        return writeExportCacheFile("all_sensors_${System.currentTimeMillis()}.$ext", content)
    }

    fun inspectSensorInTerminal(record: com.example.openobd.domain.obd.DiscoveredSensorRecord) {
        _isAllSensorsOpen.value = false
        openTerminal(startOnFlashTab = false)
        val cmd = record.command
        if (record.txHeader.isNotBlank() && record.txHeader != "7DF" && record.sourceType == com.example.openobd.domain.obd.SensorSourceType.UDS_22) {
            appendTerminalEntry(
                kind = TerminalEntryKind.SYSTEM,
                text = "Inspecting ${record.unitId} (TX ${record.txHeader}): run ATSH${record.txHeader} then $cmd",
            )
            executeTerminalCommand("ATSH${record.txHeader}")
        }
        executeTerminalCommand(cmd)
    }

    fun analyzeSensorWithAi(record: com.example.openobd.domain.obd.DiscoveredSensorRecord) {
        val report = _allSensorsReport.value ?: return
        val prompt = report.buildAiAnalysisPrompt(record)
        askAiFromWorkbench(prompt, "Sensor ${record.command}")
    }

    // --- ECU Terminal, Help Assistant & Flash Workbench ---
    fun openTerminal(startOnFlashTab: Boolean = false) {
        _terminalInitialFlashTab.value = startOnFlashTab
        _isTerminalOpen.value = true
    }

    fun closeTerminal() {
        _isTerminalOpen.value = false
        _isPollingPausedForTerminal.value = false
    }

    fun setPollingPausedForTerminal(paused: Boolean) {
        _isPollingPausedForTerminal.value = paused
        appendTerminalEntry(
            kind = TerminalEntryKind.SYSTEM,
            text = if (paused) "Live PID polling paused — exclusive bus access for terminal" else "Live PID polling resumed",
        )
    }

    fun clearTerminalLog() {
        _terminalEntries.value = emptyList()
    }

    private fun appendTerminalEntry(
        kind: TerminalEntryKind,
        text: String,
        decodedHint: String? = null,
        pairedTx: String? = null,
    ) {
        val entry = TerminalLogEntry(
            id = terminalIdSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            kind = kind,
            text = text,
            decodedHint = decodedHint,
            risk = pairedTx?.let { ObdCommandCatalog.classifyCommandRisk(it) }
                ?: ObdCommandCatalog.classifyCommandRisk(text),
            pairedTx = pairedTx,
        )
        _terminalEntries.value = (_terminalEntries.value + entry).takeLast(200)
    }

    fun executeTerminalCommand(rawCommand: String) {
        val cmd = rawCommand.trim().uppercase().replace(Regex("\\s+"), "")
        if (cmd.isEmpty()) return
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            appendTerminalEntry(TerminalEntryKind.WARNING, "Not connected — connect an adapter or launch the Simulator first.")
            return
        }
        viewModelScope.launch {
            _isRunningTerminalCommand.value = true
            _terminalHistory.value = (listOf(cmd) + _terminalHistory.value.filterNot { it == cmd }).take(16)
            appendTerminalEntry(TerminalEntryKind.TX, cmd)
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            try {
                val (tx, rx) = withContext(Dispatchers.IO) {
                    protocolEngine.executeTerminalCommand(cmd)
                }
                val hint = ObdCommandCatalog.decodeResponseAssistant(tx, rx)
                val isErr = rx.isBlank() ||
                    rx.contains("ERROR", ignoreCase = true) ||
                    rx.contains("UNABLE", ignoreCase = true) ||
                    rx.contains("NO DATA", ignoreCase = true) ||
                    rx.replace(" ", "").uppercase().contains("7F")
                appendTerminalEntry(
                    kind = if (isErr) TerminalEntryKind.ERROR else TerminalEntryKind.RX,
                    text = rx.ifBlank { "(no response / timeout)" },
                    decodedHint = hint,
                    pairedTx = tx,
                )
            } catch (e: Exception) {
                appendTerminalEntry(TerminalEntryKind.ERROR, "Command failed: ${e.message ?: "bus error"}", pairedTx = cmd)
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
                _isRunningTerminalCommand.value = false
            }
        }
    }

    fun buildTerminalLogShareText(): String {
        val deviceName = _connectionState.value.activeDevice?.name ?: "Disconnected"
        val header = "OpenOBD AI Terminal Log\nAdapter: $deviceName\nVIN: ${_ecuInfo.value?.vinInfo?.vin ?: "--"}\n---\n"
        val lines = _terminalEntries.value.joinToString("\n") { e ->
            val base = "[${e.kind.name}] ${e.text}"
            if (e.decodedHint.isNullOrBlank()) base else "$base\n    -> ${e.decodedHint}"
        }
        return header + lines
    }

    fun askAiFromWorkbench(prompt: String, badge: String) {
        _isTerminalOpen.value = false
        _isEcuScreenOpen.value = false
        _isAllSensorsOpen.value = false
        _isPollingPausedForTerminal.value = false
        _currentTab.value = AppTab.AI_MECHANIC
        sendAiMessage(prompt, startNewSession = true, badge = badge)
    }

    fun loadFirmwareFromUri(uri: Uri) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val cr = getApplication<Application>().contentResolver
                    val name = cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        } ?: "firmware.bin"
                    val bytes = cr.openInputStream(uri)?.use { stream ->
                        stream.readBytes()
                    } ?: ByteArray(0)
                    // Cap displayed hash check to sane mobile file size (16 MB max)
                    if (bytes.size > 16 * 1024 * 1024) {
                        error("Firmware exceeds 16 MB in-app buffer limit.")
                    }
                    FirmwareInspector.inspect(name, bytes)
                }
            }
            loaded.onSuccess { info ->
                _flashState.value = _flashState.value.copy(
                    firmware = info,
                    outcome = FlashSessionOutcome.IDLE,
                    summary = "Loaded ${info.fileName} (${info.format.label}) — SHA-256 & CRC-32 verified.",
                )
                appendTerminalEntry(
                    TerminalEntryKind.SYSTEM,
                    "Firmware loaded: ${info.fileName} (${info.sizeBytes} B, CRC ${info.crc32Hex})",
                    decodedHint = "SHA-256 ${info.shortSha256}",
                )
                _uiMessages.tryEmit("Firmware loaded & checksum computed")
            }.onFailure { err ->
                _flashState.value = _flashState.value.copy(
                    outcome = FlashSessionOutcome.FAILED,
                    summary = "Failed to load firmware: ${err.message}",
                )
                _uiMessages.tryEmit("Could not read firmware file")
            }
        }
    }

    fun loadSampleFirmwareImage() {
        val samplePayload = "37805-RBB-B010\u0000OPENOBD_SIM_CAL_IMAGE_V2\u0000SAFE_BENCH_TEST_ONLY".toByteArray(Charsets.US_ASCII) +
            ByteArray(192) { (it * 37 and 0xFF).toByte() }
        val info = FirmwareInspector.inspect("sim_ecu_37805-RBB-B010.bin", samplePayload)
        _flashState.value = _flashState.value.copy(
            firmware = info,
            outcome = FlashSessionOutcome.IDLE,
            summary = "Loaded simulator test calibration image (${info.crc32Hex}).",
        )
        appendTerminalEntry(
            TerminalEntryKind.SYSTEM,
            "Sample test firmware loaded: ${info.fileName}",
            decodedHint = "CRC-32 ${info.crc32Hex} · SHA-256 ${info.shortSha256}",
        )
    }

    fun captureFlashBackupId() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        viewModelScope.launch {
            _flashState.value = _flashState.value.copy(isBusy = true, outcome = FlashSessionOutcome.PROBING, summary = "Capturing Mode 09 backup ID…")
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            try {
                val info = withContext(Dispatchers.IO) { protocolEngine.readDeepEcuInfo() }
                _ecuInfo.value = info
                _flashState.value = _flashState.value.copy(
                    isBusy = false,
                    outcome = FlashSessionOutcome.IDLE,
                    backupVin = info.vinInfo?.vin,
                    backupCalId = info.calibrationId,
                    backupCvn = info.cvn,
                    summary = "Backup ID saved — VIN ${info.vinInfo?.vin ?: "--"} · Cal ${info.calibrationId ?: "--"} · CVN ${info.cvn ?: "--"}",
                )
                appendTerminalEntry(
                    TerminalEntryKind.SYSTEM,
                    "ECU Backup ID captured",
                    decodedHint = "VIN=${info.vinInfo?.vin ?: "?"} Cal=${info.calibrationId ?: "?"} CVN=${info.cvn ?: "?"}",
                )
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
            }
        }
    }

    fun probeBootloaderUds() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        viewModelScope.launch {
            _flashState.value = _flashState.value.copy(isBusy = true, outcome = FlashSessionOutcome.PROBING, summary = "Probing ECM UDS bootloader (1003 / 22 / 2701)…")
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            try {
                val probe = withContext(Dispatchers.IO) { protocolEngine.probeUdsBootloader() }
                _flashState.value = _flashState.value.copy(
                    isBusy = false,
                    outcome = FlashSessionOutcome.IDLE,
                    bootloaderProbe = probe,
                    summary = if (probe.extendedSessionOk) "Extended UDS session verified (read-only probe complete)." else "UDS bootloader probe completed (read-only / gateway restricted).",
                )
                appendTerminalEntry(TerminalEntryKind.RX, "UDS Probe", decodedHint = probe.rawSummary, pairedTx = "1003/2701")
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
            }
        }
    }

    fun startFlashWorkflow() {
        val conn = _connectionState.value
        if (conn.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        val isSim = conn.activeDevice?.transportType == TransportType.SIMULATOR
        val fw = _flashState.value.firmware
        val voltage = _snapshot.value?.voltageV ?: _ecuInfo.value?.batteryVoltageV
        val rpm = _snapshot.value?.rpm
        val speed = _snapshot.value?.speedKmh

        if (_lockState.value.ecuSettingsLocked) {
            _flashState.value = _flashState.value.copy(
                outcome = FlashSessionOutcome.BLOCKED_SAFETY_CHECK,
                summary = "Blocked: Unlock 'ECU Write Lock' in the safety checklist first.",
            )
            return
        }
        if (fw == null) {
            _flashState.value = _flashState.value.copy(
                outcome = FlashSessionOutcome.BLOCKED_SAFETY_CHECK,
                summary = "Load a firmware file or tap 'Sample Image' to verify checksum first.",
            )
            return
        }
        if (!isSim && ((voltage != null && voltage < 12.2) || (rpm != null && rpm >= 100.0) || (speed != null && speed >= 1.0))) {
            _flashState.value = _flashState.value.copy(
                outcome = FlashSessionOutcome.BLOCKED_SAFETY_CHECK,
                summary = "Safety halt: Require ignition ON, engine OFF (0 RPM), 0 km/h, and battery >= 12.2V.",
            )
            return
        }

        viewModelScope.launch {
            val prevPaused = _isPollingPausedForTerminal.value
            _isPollingPausedForTerminal.value = true
            _flashState.value = _flashState.value.copy(isBusy = true, progress = 0.05f, outcome = FlashSessionOutcome.FLASHING, stages = emptyList())
            try {
                if (!isSim) {
                    // Honest protection on real vehicles: perform read-only probe, never write blind bytes!
                    val probe = withContext(Dispatchers.IO) { protocolEngine.probeUdsBootloader() }
                    val stages = listOf(
                        FlashStage("Firmware Integrity", "SHA-256", FlashStageStatus.DONE, "Verified CRC ${fw.crc32Hex} (${fw.shortSha256})"),
                        FlashStage("Read-Only UDS Probe", "1003 / 2701", if (probe.extendedSessionOk) FlashStageStatus.DONE else FlashStageStatus.WARNING, probe.rawSummary),
                        FlashStage("Write / Erase Guard", "34 / 36", FlashStageStatus.BLOCKED, "Halted before writing — OEM-signed 0x27 seed-key & 13.2V+ bench power supply required."),
                    )
                    _flashState.value = _flashState.value.copy(
                        isBusy = false,
                        progress = 0.35f,
                        outcome = FlashSessionOutcome.BLOCKED_UNSAFE_GATEWAY,
                        bootloaderProbe = probe,
                        stages = stages,
                        summary = "Real-vehicle write blocked for safety. Checksum verified & bootloader probed read-only.",
                    )
                    appendTerminalEntry(
                        TerminalEntryKind.WARNING,
                        "Real-vehicle flash halted safely before 0x34/0x36 writes",
                        decodedHint = "No bytes written to ECU. Checksum ${fw.crc32Hex} & UDS probe completed safely.",
                    )
                } else {
                    val (ok, postCal, postCvn) = withContext(Dispatchers.IO) {
                        protocolEngine.runSimulatedFlashSequence(fw) { pct, stageList ->
                            _flashState.value = _flashState.value.copy(progress = pct, stages = stageList)
                        }
                    }
                    if (ok) {
                        val refreshed = withContext(Dispatchers.IO) { protocolEngine.readDeepEcuInfo() }
                        _ecuInfo.value = refreshed
                        _flashState.value = _flashState.value.copy(
                            isBusy = false,
                            progress = 1f,
                            outcome = FlashSessionOutcome.SIMULATED_COMPLETE,
                            postCalId = postCal ?: refreshed.calibrationId,
                            postCvn = postCvn ?: refreshed.cvn,
                            summary = "Simulated UDS flash & verification complete! Cal ID updated to ${postCal ?: refreshed.calibrationId}.",
                        )
                        appendTerminalEntry(
                            TerminalEntryKind.RX,
                            "Simulated Flash Verified",
                            decodedHint = "Cal ID=${postCal ?: refreshed.calibrationId} · CVN=${postCvn ?: refreshed.cvn}",
                        )
                    } else {
                        _flashState.value = _flashState.value.copy(
                            isBusy = false,
                            outcome = FlashSessionOutcome.FAILED,
                            summary = "Simulated UDS flash sequence aborted safely; returned to Default Session (1001).",
                        )
                    }
                }
            } finally {
                _isPollingPausedForTerminal.value = prevPaused
            }
        }
    }

    fun scanDeepEcuInfo(autoSyncProfile: Boolean = false) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) {
            _uiMessages.tryEmit("Connect an adapter or start the Simulator first.")
            return
        }
        viewModelScope.launch {
            _isReadingEcu.value = true
            try {
                val info = withContext(Dispatchers.IO) {
                    protocolEngine.readDeepEcuInfo(
                        adapterVersion = _connectionState.value.initReport?.adapterVersion ?: "ELM327",
                        supportedMode01Pids = _connectionState.value.initReport?.supportedPids ?: emptySet(),
                    )
                }
                _ecuInfo.value = info
                val isDiesel = info.milReadiness?.compressionIgnition == true ||
                    info.fuelTypeLabel.orEmpty().contains("diesel", ignoreCase = true)
                if (isDiesel) {
                    refreshDpfStatus(silent = true)
                }
                if (autoSyncProfile && info.vinInfo != null && vehicleProfile.value.vin.isBlank()) {
                    syncVinToVehicleProfile(silent = true)
                } else if (!autoSyncProfile) {
                    _uiMessages.tryEmit(
                        info.vinInfo?.let { "ECU synced — ${it.shortSummary} (${it.vin})" }
                            ?: "ECU settings refreshed (${info.protocolName})"
                    )
                }
            } finally {
                _isReadingEcu.value = false
            }
        }
    }

    fun syncVinToVehicleProfile(silent: Boolean = false) {
        val vin = _ecuInfo.value?.vinInfo ?: return
        val current = vehicleProfile.value
        val updated = current.copy(
            vin = vin.vin,
            make = if (current.make.isBlank()) vin.manufacturer else current.make,
            year = if (current.year.isBlank() && vin.modelYear != null) vin.modelYear else current.year,
            engine = if (current.engine.isBlank() && _ecuInfo.value?.fuelTypeLabel != null) {
                _ecuInfo.value!!.fuelTypeLabel!!
            } else current.engine,
        )
        viewModelScope.launch {
            repository.saveVehicleProfile(updated)
            if (!silent) {
                _uiMessages.tryEmit("Synced VIN & OEM details to Vehicle Profile")
            }
        }
    }

    fun clearDtcsConfirmed() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            _isBusyDtc.value = true
            _cleanupProgress.value = emptyList()
            try {
                val (report, afterDtcs, deepAfter) = withContext(Dispatchers.IO) {
                    protocolEngine.performFullDtcCleanupAndSync(
                        clearLocked = _lockState.value.dtcClearLocked,
                        onProgress = { steps -> _cleanupProgress.value = steps },
                    )
                }
                _cleanupReport.value = report
                _dtcs.value = afterDtcs
                if (deepAfter != null) {
                    _ecuInfo.value = deepAfter
                }
                // Reset stale anomaly state & re-poll fresh ECU telemetry after successful clear
                if (report.outcome == com.example.openobd.domain.obd.DtcCleanupOutcome.VERIFIED_CLEAN ||
                    report.outcome == com.example.openobd.domain.obd.DtcCleanupOutcome.PERMANENT_REMAIN
                ) {
                    anomalyDetector.reset()
                    _anomalies.value = emptyList()
                    _sessionPeaks.value = emptyMap()
                    val supported = _connectionState.value.initReport?.supportedPids ?: emptySet()
                    val freshSnap = withContext(Dispatchers.IO) { protocolEngine.pollSnapshot(supported) }
                    _snapshot.value = freshSnap
                    _anomalies.value = anomalyDetector.ingest(freshSnap)
                }
                _uiMessages.tryEmit(report.summary)
            } finally {
                _isBusyDtc.value = false
            }
        }
    }

    fun setDtcClearLocked(locked: Boolean) {
        _lockState.value = _lockState.value.copy(
            dtcClearLocked = locked,
            lastActionMessage = if (locked) "DTC Clear Lock enabled" else "DTC Clear Lock disabled — Mode 04 clear allowed",
        )
    }

    fun setEcuSettingsLocked(locked: Boolean) {
        _lockState.value = _lockState.value.copy(
            ecuSettingsLocked = locked,
            lastActionMessage = if (locked) "ECU Protocol Write Lock enabled" else "ECU Protocol Write Lock unlocked",
        )
    }

    fun probeBodyControlModule() {
        if (_connectionState.value.state != ConnectionState.CONNECTED) return
        val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
        viewModelScope.launch {
            _lockState.value = _lockState.value.copy(isBusy = true)
            try {
                val (cap, locked) = withContext(Dispatchers.IO) { protocolEngine.probeBodyLockCapability() }
                val effectiveCap = if (isSim && cap == EcuLockCapability.SUPPORTED_LIVE) EcuLockCapability.SIMULATED else cap
                _lockState.value = _lockState.value.copy(
                    bodyCapability = effectiveCap,
                    doorsLocked = locked,
                    isBusy = false,
                    lastActionMessage = when (effectiveCap) {
                        EcuLockCapability.SIMULATED -> "Virtual BCM online — lock/unlock commands active"
                        EcuLockCapability.SUPPORTED_LIVE -> "BCM door lock module responded"
                        else -> "No OBD-II BCM response — door locks are gateway protected (read-only) on this vehicle"
                    },
                )
            } finally {
                _lockState.value = _lockState.value.copy(isBusy = false)
            }
        }
    }

    fun setDoorsLocked(lock: Boolean) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) return
        val isSim = _connectionState.value.activeDevice?.transportType == TransportType.SIMULATOR
        viewModelScope.launch {
            _lockState.value = _lockState.value.copy(isBusy = true)
            try {
                val cmd = if (lock) "2FF0100301" else "2FF0100300"
                val ack = if (lock) "6FF0100301" else "6FF0100300"
                val (ok, raw) = withContext(Dispatchers.IO) { protocolEngine.sendBodyControlCommand(cmd, ack) }
                if (ok) {
                    val label = if (lock) "Doors locked" else "Doors unlocked"
                    _lockState.value = _lockState.value.copy(
                        doorsLocked = lock,
                        bodyCapability = if (isSim) EcuLockCapability.SIMULATED else EcuLockCapability.SUPPORTED_LIVE,
                        lastActionMessage = if (isSim) "$label (Simulated BCM)" else "$label via BCM",
                    )
                    _uiMessages.tryEmit(label)
                } else {
                    _lockState.value = _lockState.value.copy(
                        bodyCapability = EcuLockCapability.GATEWAY_READ_ONLY,
                        lastActionMessage = "Gateway blocked command ($raw). Use physical key fob on this vehicle.",
                    )
                    _uiMessages.tryEmit("Door control blocked by vehicle gateway (read-only)")
                }
            } finally {
                _lockState.value = _lockState.value.copy(isBusy = false)
            }
        }
    }

    fun setAutoLockAtSpeed(enabled: Boolean) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            _lockState.value = _lockState.value.copy(isBusy = true)
            try {
                val cmd = if (enabled) "2EF02001" else "2EF02000"
                val (ok, raw) = withContext(Dispatchers.IO) { protocolEngine.sendBodyControlCommand(cmd, "6EF020") }
                _lockState.value = _lockState.value.copy(
                    autoLockAtSpeed = if (ok) enabled else _lockState.value.autoLockAtSpeed,
                    lastActionMessage = if (ok) "Auto-lock at speed ${if (enabled) "ON" else "OFF"}" else "Auto-lock setting unsupported/blocked ($raw)",
                )
            } finally {
                _lockState.value = _lockState.value.copy(isBusy = false)
            }
        }
    }

    fun setLockHornChirp(enabled: Boolean) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) return
        viewModelScope.launch {
            _lockState.value = _lockState.value.copy(isBusy = true)
            try {
                val cmd = if (enabled) "2EF02101" else "2EF02100"
                val (ok, raw) = withContext(Dispatchers.IO) { protocolEngine.sendBodyControlCommand(cmd, "6EF021") }
                _lockState.value = _lockState.value.copy(
                    lockHornChirp = if (ok) enabled else _lockState.value.lockHornChirp,
                    lastActionMessage = if (ok) "Lock horn chirp ${if (enabled) "ON" else "OFF"}" else "Horn chirp setting unsupported/blocked ($raw)",
                )
            } finally {
                _lockState.value = _lockState.value.copy(isBusy = false)
            }
        }
    }

    fun selectElmProtocol(option: ElmProtocolOption) {
        if (_connectionState.value.state != ConnectionState.CONNECTED) return
        if (_lockState.value.ecuSettingsLocked) {
            _uiMessages.tryEmit("Unlock 'ECU Protocol Write Lock' first.")
            return
        }
        viewModelScope.launch {
            _isReadingEcu.value = true
            try {
                val updated = withContext(Dispatchers.IO) { protocolEngine.setProtocolOption(option) }
                _connectionState.value = _connectionState.value.copy(initReport = updated)
                startPolling(updated.supportedPids)
                val deep = withContext(Dispatchers.IO) {
                    protocolEngine.readDeepEcuInfo(
                        adapterVersion = updated.adapterVersion,
                        supportedMode01Pids = updated.supportedPids,
                    )
                }
                _ecuInfo.value = deep.copy(protocolCode = option.code)
                _uiMessages.tryEmit("Protocol set: ${option.label}")
            } finally {
                _isReadingEcu.value = false
            }
        }
    }

    fun saveCurrentScanToHistory() {
        viewModelScope.launch {
            repository.saveScanSnapshot(
                vehicleLabel = vehicleProfile.value.displayTitle(),
                adapterName = _connectionState.value.activeDevice?.name ?: "Disconnected",
                dtcs = _dtcs.value,
                anomalies = _anomalies.value,
                trends = _trendSummary.value,
                unitSystem = settings.value.unitSystem,
            )
            _uiMessages.tryEmit("Diagnostic scan saved to local history")
        }
    }

    fun deleteScan(id: Long) {
        viewModelScope.launch { repository.deleteScan(id) }
    }

    fun decodeHistoryDtcs(json: String): List<DtcRecord> = repository.decodeDtcs(json)

    // --- Vehicle Profile & Technical Manuals ---
    fun saveVehicleProfile(profile: VehicleProfile) {
        viewModelScope.launch {
            repository.saveVehicleProfile(profile)
            _uiMessages.tryEmit("Vehicle profile saved")
        }
    }

    fun importManualUri(uri: Uri) {
        viewModelScope.launch {
            try {
                _manualImportStatus.value = "Starting import…"
                val payload = manualImporter.importDocument(uri) { progress ->
                    _manualImportStatus.value = progress
                }
                repository.saveImportedManual(payload)
                _manualImportStatus.value = null
                _uiMessages.tryEmit("Indexed ${payload.title} (${payload.pageCount} pages, ${payload.chunks.size} sections)")
            } catch (t: Throwable) {
                _manualImportStatus.value = null
                _uiMessages.tryEmit(t.localizedMessage ?: "Manual import failed")
            }
        }
    }

    fun deleteManual(docId: Long) {
        viewModelScope.launch {
            repository.deleteManual(docId)
            _uiMessages.tryEmit("Manual removed from library")
        }
    }

    fun searchManuals(query: String) {
        if (query.isBlank()) {
            _manualSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val allChunks = repository.getAllManualChunks()
            val hits = ManualRetriever.retrieve(
                query = query,
                dtcCodes = _dtcs.value.map { it.code },
                anomalyTitles = _anomalies.value.map { it.title },
                chunks = allChunks,
                maxResults = 8,
            )
            _manualSearchResults.value = hits
        }
    }

    // --- Broken-Part Camera & Photo Attachments ---
    fun openPartCamera() {
        _isCameraOpen.value = true
    }

    fun closePartCamera() {
        _isCameraOpen.value = false
    }

    fun analyzeCapturedPart(uri: Uri, userNote: String) {
        _isCameraOpen.value = false
        _currentTab.value = AppTab.AI_MECHANIC
        viewModelScope.launch {
            try {
                val attachment = imageProcessor.prepareAttachment(uri, "Camera Part Scan")
                _aiState.value = _aiState.value.copy(pendingImage = attachment, errorText = null)
                val prompt = userNote.ifBlank {
                    "Identify this broken vehicle component, match it and any stamped part number against my official repair manuals, and give verified step-by-step inspection and replacement instructions."
                }
                sendAiMessage(prompt, startNewSession = true, badge = "Part Scan")
            } catch (t: Throwable) {
                _uiMessages.tryEmit(t.localizedMessage ?: "Failed to process captured photo")
            }
        }
    }

    fun attachPhotoFromUri(uri: Uri, label: String = "Part Photo") {
        viewModelScope.launch {
            try {
                val attachment = imageProcessor.prepareAttachment(uri, label)
                _aiState.value = _aiState.value.copy(pendingImage = attachment, errorText = null)
                _uiMessages.tryEmit("Part photo attached — tap Send to identify & guide repair")
            } catch (t: Throwable) {
                _uiMessages.tryEmit(t.localizedMessage ?: "Failed to attach photo")
            }
        }
    }

    fun clearPendingImage() {
        _aiState.value = _aiState.value.copy(pendingImage = null)
    }

    fun setCheckOfficialSources(enabled: Boolean) {
        settingsRepository.setCheckOfficialSourcesDefault(enabled)
        _aiState.value = _aiState.value.copy(checkOfficialSources = enabled)
    }

    fun setSearchManuals(enabled: Boolean) {
        settingsRepository.setSearchManualsDefault(enabled)
        _aiState.value = _aiState.value.copy(searchManuals = enabled)
    }

    // --- AI Diagnosis & Chat History ---
    fun diagnoseAnomalyWithAi(alert: AnomalyAlert) {
        _currentTab.value = AppTab.AI_MECHANIC
        val prompt = "Diagnose anomaly '${alert.title}' (${alert.evidenceReading}). " +
            "Correlate it with our live sensor trends, DTCs, and uploaded manual. " +
            "Give ranked root causes, verified OEM parts/specs, safety warnings, and a step-by-step DIY verification & fix checklist."
        sendAiMessage(prompt, startNewSession = true, badge = alert.title)
    }

    fun startNewChatSession() {
        _activeSessionId.value = null
        _aiState.value = _aiState.value.copy(setupPrompt = null, errorText = null)
    }

    fun openChatSession(sessionId: Long) {
        _activeSessionId.value = sessionId
        _aiState.value = _aiState.value.copy(setupPrompt = null, errorText = null)
    }

    fun deleteChatSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteChatSession(sessionId)
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = null
            }
        }
    }

    fun sendAiMessage(
        userText: String,
        startNewSession: Boolean = false,
        badge: String? = null,
    ) {
        val image = _aiState.value.pendingImage
        val trimmed = userText.trim()
        if (trimmed.isEmpty() && image == null) return

        viewModelScope.launch {
            val promptText = trimmed.ifEmpty {
                "Identify this vehicle component/part from the photo, inspect any visible wear or damage, cross-check my uploaded manual and official sources, and give a safe step-by-step DIY verification & replacement guide."
            }
            val backend = aiRouter.resolveActiveBackend()
            val ctxBadge = badge ?: buildList {
                if (_dtcs.value.isNotEmpty()) add("${_dtcs.value.size} DTC")
                if (_anomalies.value.isNotEmpty()) add("${_anomalies.value.size} Alert")
                if (image != null) add("Photo ID")
                if (manualDocuments.value.isNotEmpty()) add("Manuals")
            }.joinToString(" · ").ifEmpty { "General" }

            val sessionId = if (startNewSession || _activeSessionId.value == null) {
                repository.createChatSession(
                    title = promptText.take(48),
                    vehicleLabel = vehicleProfile.value.displayTitle(),
                    backendLabel = backend.badgeLabel,
                    contextBadge = ctxBadge,
                ).also { _activeSessionId.value = it }
            } else {
                _activeSessionId.value!!
            }

            repository.appendMessage(
                sessionId = sessionId,
                role = "USER",
                content = promptText,
                attachedImagePath = image?.localPath,
            )

            _aiState.value = _aiState.value.copy(
                isGenerating = true,
                statusText = "Searching uploaded technical manuals…",
                pendingImage = null,
                setupPrompt = null,
                errorText = null,
                activeBackend = backend,
            )

            // Two-pass Multimodal Part Identification -> Targeted Manual Matching
            val identifiedPart = if (image != null) {
                _aiState.value = _aiState.value.copy(statusText = "Pass 1: Identifying broken part & visible markings…")
                aiRouter.identifyPartIfAvailable(
                    image = image,
                    vehicleLabel = vehicleProfile.value.displayTitle(),
                    dtcCodes = _dtcs.value.map { it.code },
                    userNote = promptText,
                )
            } else null

            val manualHits = if (_aiState.value.searchManuals) {
                val searchText = identifiedPart?.buildManualQuery(promptText) ?: promptText
                _aiState.value = _aiState.value.copy(
                    statusText = if (identifiedPart != null) {
                        "Pass 2: Matching '${identifiedPart.partName}' in repair manuals…"
                    } else {
                        "Searching uploaded technical manuals…"
                    }
                )
                withContext(Dispatchers.IO) {
                    val chunks = repository.getAllManualChunks()
                    ManualRetriever.retrieve(
                        query = searchText,
                        dtcCodes = _dtcs.value.map { it.code },
                        anomalyTitles = _anomalies.value.map { it.title },
                        chunks = chunks,
                        maxResults = 6,
                    )
                }
            } else emptyList()

            val request = AiDiagnosticRequest(
                userMessage = promptText,
                vehicleProfile = vehicleProfile.value,
                unitSystem = settings.value.unitSystem,
                latestSnapshot = _snapshot.value,
                trendSummary = _trendSummary.value,
                dtcs = _dtcs.value,
                anomalies = _anomalies.value,
                manualCitations = manualHits,
                attachedImage = image,
                identifiedPart = identifiedPart,
                checkOfficialSources = _aiState.value.checkOfficialSources,
            )

            val result = aiRouter.diagnose(request) { status ->
                _aiState.value = _aiState.value.copy(statusText = status)
            }

            when (result) {
                is AiDiagnosticResult.Success -> {
                    repository.appendMessage(
                        sessionId = sessionId,
                        role = "ASSISTANT",
                        content = result.text,
                        backendLabel = result.backend.badgeLabel,
                        manualCitations = result.manualCitations,
                        webCitations = result.webCitations,
                        checklistSteps = result.checklistSteps,
                        partIdentification = result.identifiedPart ?: identifiedPart,
                        warningBanner = result.warningBanner,
                    )
                    _aiState.value = _aiState.value.copy(
                        isGenerating = false,
                        statusText = "",
                        activeBackend = result.backend,
                    )
                }
                is AiDiagnosticResult.SetupRequired -> {
                    _aiState.value = _aiState.value.copy(
                        isGenerating = false,
                        statusText = "",
                        setupPrompt = result,
                        activeBackend = result.backend,
                    )
                }
                is AiDiagnosticResult.Error -> {
                    _aiState.value = _aiState.value.copy(
                        isGenerating = false,
                        statusText = "",
                        errorText = result.message,
                        activeBackend = result.backend,
                    )
                }
            }
        }
    }

    fun toggleChecklistStep(message: UiChatMessage, stepId: String) {
        val updated = message.checklistSteps.map { step ->
            if (step.id == stepId) step.copy(isChecked = !step.isChecked) else step
        }
        viewModelScope.launch {
            repository.updateChecklist(message.id, updated)
        }
    }

    // --- GPS & OBD Drag Timing Suite ---
    fun openDragSuite() {
        _isDynoOpen.value = false
        _isDragSuiteOpen.value = true
        if (gpsTracker.hasLocationPermission()) gpsTracker.startTracking()
    }

    fun closeDragSuite() {
        _isDragSuiteOpen.value = false
        dragSimJob?.cancel()
        dragSimJob = null
        if (!_isDynoOpen.value) gpsTracker.stopTracking()
    }

    // --- Virtual Dynamometer ---
    fun openDynoScreen() {
        _isDragSuiteOpen.value = false
        _isDynoOpen.value = true
        if (gpsTracker.hasLocationPermission()) gpsTracker.startTracking()
    }

    fun closeDynoScreen() {
        _isDynoOpen.value = false
        dragSimJob?.cancel()
        dragSimJob = null
        if (!_isDragSuiteOpen.value) gpsTracker.stopTracking()
    }

    fun updateDynoConfig(config: com.example.openobd.domain.dyno.DynoVehicleConfig) {
        val normalized = config.normalized()
        settingsRepository.updateDynoConfig(normalized)
        recalculateLivePowerSamples(normalized, _livePowerFuelProfile.value, _livePowerMode.value)
    }

    fun updateVehicleTotalWeightKg(totalWeightKg: Double) {
        val current = settings.value.dynoConfig
        val nextCurb = (totalWeightKg - current.occupantCargoKg).coerceIn(450.0, 4000.0)
        val nextCargo = (totalWeightKg - nextCurb).coerceIn(0.0, 600.0)
        updateDynoConfig(current.copy(curbWeightKg = nextCurb, occupantCargoKg = nextCargo))
    }

    fun setLivePowerFuelProfile(profile: com.example.openobd.domain.dyno.PowerFuelProfile) {
        _livePowerFuelProfile.value = profile
        recalculateLivePowerSamples(settings.value.dynoConfig, profile, _livePowerMode.value)
    }

    fun setLivePowerMode(mode: com.example.openobd.domain.dyno.PowerEstimationMode) {
        _livePowerMode.value = mode
        recalculateLivePowerSamples(settings.value.dynoConfig, _livePowerFuelProfile.value, mode)
    }

    fun resetLivePowerChart() {
        livePowerBuffer.reset()
        _livePowerSamples.value = emptyList()
        _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerPeakSummary()
        _uiMessages.tryEmit("Real-time HP & torque chart reset")
    }

    private fun recalculateLivePowerSamples(
        config: com.example.openobd.domain.dyno.DynoVehicleConfig,
        profile: com.example.openobd.domain.dyno.PowerFuelProfile,
        mode: com.example.openobd.domain.dyno.PowerEstimationMode,
    ) {
        val updated = livePowerBuffer.recalculateAll(config, profile, mode)
        _livePowerSamples.value = updated
        _livePowerPeak.value = com.example.openobd.domain.dyno.LivePowerEstimator.computePeaks(updated)
    }

    fun startGpsTracking() = gpsTracker.startTracking()

    fun setDragSourceMode(mode: SpeedSourceMode) {
        dragEngine.setSourceMode(mode)
        _dragState.value = dragEngine.current()
    }

    fun setDragRollout(enabled: Boolean) {
        dragEngine.setUseRollout(enabled)
        _dragState.value = dragEngine.current()
    }

    fun armDragRun() {
        dragSimJob?.cancel()
        dragSimJob = null
        val curSpeed = gpsTracker.status.value.latestFix?.speedKmh ?: _snapshot.value?.speedKmh ?: 0.0
        dragEngine.arm(simulated = false, currentSpeedKmh = curSpeed)
        _dragState.value = dragEngine.current()
    }

    fun stopAndSaveDragRun() {
        dragSimJob?.cancel()
        dragSimJob = null
        val finished = dragEngine.finishEarly()
        _dragState.value = finished
        if (finished.samples.size >= 3) {
            persistCompletedDragRun(finished)
        } else {
            _uiMessages.tryEmit("Run too short to save — at least 3 samples required.")
        }
    }

    fun resetDragRun() {
        dragSimJob?.cancel()
        dragSimJob = null
        dragEngine.disarm()
        _dragState.value = dragEngine.current()
    }

    /**
     * Clearly labeled SAFETY SIMULATION pull for indoor emulator/garage testing.
     * Exercises the exact same DragTimingEngine, split interpolation, and Room telemetry log.
     */
    fun runSafetySimulationPull() {
        dragSimJob?.cancel()
        dragEngine.arm(simulated = true, currentSpeedKmh = 0.0)
        _dragState.value = dragEngine.current()
        dragSimJob = viewModelScope.launch {
            var tMs = System.currentTimeMillis()
            var speedMs = 0.0
            // Launch trigger hold
            val staged = dragEngine.ingest(
                timestampMs = tMs,
                obdSnapshot = VehicleHealthSnapshot(timestampMs = tMs, speedKmh = 0.0, rpm = 2800.0, throttlePercent = 18.0),
                gpsFix = null,
            )
            _dragState.value = staged
            delay(350)

            var step = 0
            while (step < 180 && _dragState.value.state != DragRunState.FINISHED) {
                step++
                tMs += 100L
                val dt = 0.1
                // Realistic sports-sedan acceleration tapering smoothly with aero drag
                val accelMs2 = (6.8 - (speedMs * 0.115)).coerceAtLeast(1.4)
                speedMs += accelMs2 * dt
                val speedKmh = speedMs * 3.6
                val simRpm = (2400.0 + (speedKmh % 48.0) * 86.0).coerceIn(2200.0, 6800.0)
                val snap = VehicleHealthSnapshot(
                    timestampMs = tMs,
                    speedKmh = speedKmh,
                    rpm = simRpm,
                    throttlePercent = if (step % 28 in 26..27) 65.0 else 99.0,
                    coolantTempC = 92.0,
                    intakeAirTempC = 34.0 + step * 0.08,
                    mapKpa = 96.0,
                    mafGramsPerSec = (18.0 + speedKmh * 0.62),
                    stftPercent = 0.8,
                )
                val updated = dragEngine.ingest(tMs, snap, null)
                _dragState.value = updated
                if (updated.state == DragRunState.FINISHED) {
                    persistCompletedDragRun(updated)
                    break
                }
                delay(65)
            }
            dragSimJob = null
        }
    }

    private fun persistCompletedDragRun(run: DragRunSnapshot) {
        if (run.samples.size < 2) return
        viewModelScope.launch {
            repository.saveDragRun(vehicleProfile.value.displayTitle(), run)
            val label = if (run.isSimulated) "Safety simulation run logged" else "Drag run saved to history"
            _uiMessages.tryEmit("$label (${run.samples.size} telemetry samples)")
        }
    }

    fun deleteDragRun(runId: Long) {
        viewModelScope.launch {
            repository.deleteDragRun(runId)
            _uiMessages.tryEmit("Drag run deleted")
        }
    }

    fun exportDragRunCsvUri(run: SavedDragRun): Uri? {
        return runCatching {
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "telemetry_exports").apply { mkdirs() }
            val file = File(dir, "openobd_drag_run_${run.id}.csv")
            file.writeText(run.buildCsv())
            FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        }.getOrNull()
    }

    // --- Customizable Racing Telemetry Layout ---
    fun resetTripFuelEconomy() {
        fuelEconomyEngine.reset()
        _fuelEconomy.value = FuelEconomySnapshot()
        _uiMessages.tryEmit("Trip fuel economy & efficiency score reset")
    }

    fun resetSessionPeaks() {
        _sessionPeaks.value = emptyMap()
        _uiMessages.tryEmit("Session telemetry peaks cleared")
    }

    fun resetRollingTrends() {
        rollingTrendBuffer.reset()
        _rollingTrends.value = emptyList()
        _uiMessages.tryEmit("60-second rolling trend history cleared")
    }

    fun applyDashboardPreset(preset: DashboardPreset) {
        val currentSkin = settings.value.dashboardLayout.skinTheme
        settingsRepository.updateDashboardLayout(preset.config.copy(skinTheme = currentSkin))
        _uiMessages.tryEmit("Layout preset: ${preset.displayName}")
    }

    fun setGaugeSkinTheme(theme: GaugeSkinTheme) {
        settingsRepository.updateDashboardLayout(
            settings.value.dashboardLayout.copy(skinTheme = theme)
        )
        _uiMessages.tryEmit("Gauge skin: ${theme.displayName}")
    }

    fun setHeroMetric(metric: TelemetryMetric) {
        val updated = settings.value.dashboardLayout.promoteToHero(metric)
        settingsRepository.updateDashboardLayout(updated)
    }

    fun setHeroSecondaryLeft(metric: TelemetryMetric) {
        settingsRepository.updateDashboardLayout(
            settings.value.dashboardLayout.copy(heroSecondaryLeft = metric, activePresetId = null)
        )
    }

    fun setHeroSecondaryRight(metric: TelemetryMetric) {
        settingsRepository.updateDashboardLayout(
            settings.value.dashboardLayout.copy(heroSecondaryRight = metric, activePresetId = null)
        )
    }

    fun setGaugeTileStyle(style: GaugeTileStyle) {
        settingsRepository.updateDashboardLayout(
            settings.value.dashboardLayout.copy(tileStyle = style, activePresetId = null)
        )
    }

    fun setShowShiftLights(enabled: Boolean) {
        settingsRepository.updateDashboardLayout(
            settings.value.dashboardLayout.copy(showShiftLights = enabled, activePresetId = null)
        )
    }

    fun setRedlineConfig(maxRpm: Int, redlineRpm: Int) {
        settingsRepository.updateDashboardLayout(
            settings.value.dashboardLayout.copy(
                maxRpm = maxRpm,
                redlineRpm = redlineRpm,
                activePresetId = null,
            )
        )
    }

    fun movePinnedMetric(fromIndex: Int, toIndex: Int) {
        val updated = settings.value.dashboardLayout.movePinned(fromIndex, toIndex)
        settingsRepository.updateDashboardLayout(updated)
    }

    fun togglePinnedMetric(metric: TelemetryMetric) {
        val updated = settings.value.dashboardLayout.togglePinned(metric)
        settingsRepository.updateDashboardLayout(updated)
    }

    fun resetDashboardLayout() {
        settingsRepository.resetDashboardLayout()
        _uiMessages.tryEmit("Dashboard layout reset to Street default")
    }

    private fun updateSessionPeaks(
        current: Map<TelemetryMetric, Double>,
        snapshot: VehicleHealthSnapshot,
    ): Map<TelemetryMetric, Double> {
        var next: MutableMap<TelemetryMetric, Double>? = null
        for (metric in TelemetryMetric.entries) {
            val raw = metric.extractRaw(snapshot) ?: continue
            val existing = current[metric]
            val merged = metric.mergePeak(existing, raw)
            if (existing == null || merged != existing) {
                if (next == null) next = current.toMutableMap()
                next[metric] = merged
            }
        }
        return next ?: current
    }

    // --- Settings & Local Model Sideload ---
    fun updateCloudProvider(provider: CloudAiProvider) = settingsRepository.updateProvider(provider)
    fun saveCloudCredentials(apiKey: String, baseUrl: String, model: String) {
        settingsRepository.updateCloudCredentials(apiKey, baseUrl, model)
        _cloudTestStatus.value = null
        _uiMessages.tryEmit("Cloud AI settings saved securely")
    }
    fun clearApiKey() {
        settingsRepository.clearApiKey()
        _cloudTestStatus.value = null
        _uiMessages.tryEmit("API key removed")
    }
    fun setForceOffline(offline: Boolean) = settingsRepository.setForceOfflineMode(offline)
    fun setUnitSystem(unitSystem: UnitSystem) = settingsRepository.setUnitSystem(unitSystem)
    fun setWifiDefaults(host: String, portText: String) {
        val port = portText.toIntOrNull() ?: WifiObdTransport.DEFAULT_PORT
        settingsRepository.setWifiEndpoint(host, port)
        _uiMessages.tryEmit("Wi-Fi OBD endpoint saved ($host:$port)")
    }

    fun testCloudConnection(apiKey: String, baseUrl: String, model: String) {
        settingsRepository.updateCloudCredentials(apiKey, baseUrl, model)
        viewModelScope.launch {
            _cloudTestStatus.value = "Testing connection…"
            val res = cloudEngine.testConnection()
            _cloudTestStatus.value = res.fold(
                onSuccess = { "OK: $it" },
                onFailure = { "Error: ${it.localizedMessage}" },
            )
        }
    }

    fun refreshDeviceAiCapabilities() {
        val currentSize = settingsRepository.settings.value.localModelSizeBytes.takeIf { it > 0L }
            ?: settingsRepository.settings.value.localModelPath.takeIf { it.isNotBlank() }?.let {
                File(it).takeIf { f -> f.exists() }?.length()
            }
        _deviceAiCapabilities.value = DeviceAiHardwareProbe.probe(getApplication(), currentSize)
        localEngine.refreshFileMetadata()
    }

    fun setLocalModelBackend(backend: LocalLlmBackend) {
        settingsRepository.setLocalModelBackend(backend)
        _uiMessages.tryEmit("Offline AI backend set to ${backend.displayName}")
    }

    fun setLocalModelMaxTokens(maxTokens: Int) {
        settingsRepository.setLocalModelMaxTokens(maxTokens)
        _uiMessages.tryEmit("Offline AI context window set to $maxTokens tokens")
    }

    fun warmUpLocalModel() {
        viewModelScope.launch {
            _modelImportStatus.value = "Verifying & loading model into memory…"
            val status = localEngine.warmUp { msg -> _modelImportStatus.value = msg }
            _modelImportStatus.value = null
            refreshDeviceAiCapabilities()
            if (status.lastError != null) {
                _uiMessages.tryEmit(status.lastError)
            } else {
                val ms = status.lastLoadTimeMs?.let { " in ${it} ms" }.orEmpty()
                _uiMessages.tryEmit("Model ready on ${status.activeBackendLabel}$ms")
            }
        }
    }

    fun unloadLocalModel() {
        localEngine.unload()
        refreshDeviceAiCapabilities()
        _uiMessages.tryEmit("Offline model unloaded from RAM")
    }

    fun trimLocalModelMemory(level: Int) {
        localEngine.onTrimMemory(level)
    }

    fun importLocalModelUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val displayName = resolveFileName(uri)
                if (!DeviceAiHardwareProbe.isValidModelExtension(displayName)) {
                    _uiMessages.tryEmit("Unsupported file '$displayName'. Select a MediaPipe .task or .bin model.")
                    return@launch
                }
                val expectedSize = imageProcessor.queryUriSizeBytes(uri)
                val previousPath = settingsRepository.settings.value.localModelPath
                _modelImportStatus.value = "Checking storage for $displayName…"
                val (path, actualSize) = imageProcessor.copyModelToPrivateStorage(
                    uri = uri,
                    fileName = displayName,
                    expectedSizeBytes = expectedSize,
                ) { msg ->
                    _modelImportStatus.value = msg
                }

                // Safely release the previous engine handle and remove replaced file to reclaim storage.
                localEngine.unload()
                if (previousPath.isNotBlank() && previousPath != path) {
                    imageProcessor.deleteModelFile(previousPath)
                }

                settingsRepository.setLocalModel(path, displayName, actualSize)
                refreshDeviceAiCapabilities()
                _modelImportStatus.value = null
                _uiMessages.tryEmit("Offline model ready: $displayName (${DeviceAiHardwareProbe.formatBytes(actualSize)})")
            } catch (t: Throwable) {
                _modelImportStatus.value = null
                _uiMessages.tryEmit(t.localizedMessage ?: "Model import failed")
            }
        }
    }

    fun clearLocalModel() {
        val oldPath = settingsRepository.settings.value.localModelPath
        localEngine.unload()
        if (oldPath.isNotBlank()) {
            imageProcessor.deleteModelFile(oldPath)
        }
        settingsRepository.clearLocalModel()
        refreshDeviceAiCapabilities()
        _uiMessages.tryEmit("Removed local model and freed storage")
    }

    fun buildShareReportText(): String {
        val lastAssistant = activeMessages.value.lastOrNull { it.role == "ASSISTANT" }
        return ReportExporter.buildPlainTextReport(
            vehicleProfile = vehicleProfile.value,
            adapterLabel = _connectionState.value.activeDevice?.let { "${it.name} (${it.transportType.label})" }
                ?: "No active adapter",
            protocolLabel = _connectionState.value.initReport?.protocolDescription ?: "N/A",
            unitSystem = settings.value.unitSystem,
            dtcs = _dtcs.value,
            anomalies = _anomalies.value,
            trends = _trendSummary.value,
            latestAiSummary = lastAssistant?.content,
            manualCitations = lastAssistant?.manualCitations.orEmpty(),
            webCitations = lastAssistant?.webCitations.orEmpty(),
            checklist = lastAssistant?.checklistSteps.orEmpty(),
        )
    }

    fun exportSessionLogUri(
        format: com.example.openobd.domain.export.SessionExportFormat,
    ): Pair<Uri, String>? {
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val conn = _connectionState.value
            val ecu = _ecuInfo.value
            val vehicleTitle = vehicleProfile.value.displayTitle()
            val payload = com.example.openobd.domain.export.SessionExportPayload(
                exportedAtMs = nowMs,
                sessionStartedAtMs = sessionLogBuffer.sessionStartedAtMs(),
                unitSystem = settings.value.unitSystem,
                vehicleTitle = vehicleTitle,
                vin = ecu?.vinInfo?.vin?.takeIf { it.isNotBlank() } ?: vehicleProfile.value.vin.takeIf { it.isNotBlank() },
                manufacturer = ecu?.vinInfo?.manufacturer,
                protocolName = ecu?.protocolName ?: conn.initReport?.protocolDescription,
                adapterName = conn.activeDevice?.let { "${it.name} (${it.transportType.label})" },
                connectionLabel = conn.state.name,
                samples = sessionLogBuffer.snapshot(),
                dtcs = _dtcs.value,
                anomalies = _anomalies.value,
                cleanupReport = _cleanupReport.value,
            )
            val content = com.example.openobd.domain.export.SessionExportFormatter.format(payload, format)
            val fileName = com.example.openobd.domain.export.SessionExportFormatter.buildFileName(format, vehicleTitle, nowMs)
            val app = getApplication<Application>()
            val dir = File(app.cacheDir, "telemetry_exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            uri to fileName
        }.onFailure {
            _uiMessages.tryEmit("Failed to export session log: ${it.localizedMessage ?: "unknown error"}")
        }.getOrNull()
    }

    private fun resolveFileName(uri: Uri): String {
        var name = "gemma_model.task"
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = c.getString(idx) ?: name
            }
        }
        return name
    }

    override fun onCleared() {
        super.onCleared()
        dragSimJob?.cancel()
        gpsTracker.stopTracking()
        scanner.stopScan()
        disconnectInternal()
        protocolEngine.release()
        aiRouter.release()
    }
}
